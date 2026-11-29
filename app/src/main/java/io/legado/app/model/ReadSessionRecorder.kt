package io.legado.app.model

import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.readRecord.ReadRecordSession
import io.legado.app.data.repository.ReadRecordRepository
import io.legado.app.help.globalExecutor

/**
 * 阅读会话缓冲器（单例）。
 *
 * 背景：旧实现每次翻页/暂停都立即写一条 ReadRecordSession，高频翻页会产生海量碎片
 * （重度使用一个月可达数万条）。本类在内存中维护一条"打开中的会话"，只在会话结束
 * （暂停/退出/换书）或跨度过长时才落库，从源头消除碎片。
 *
 * 线程模型：tick/flush 由主线程调用（synchronized 保护），
 * 实际写库投递到 globalExecutor 串行执行，保证多条会话按时间顺序入库。
 */
object ReadSessionRecorder {

    /**
     * 单条会话的最大跨度。超过后立即落库并从当前结束点续开新会话：
     * 1. 限制进程异常退出时的最大丢失时长；
     * 2. 会话章节名跟随"最后读到的章节"，限长可让时间线上的章节名保持粒度。
     */
    private const val MAX_SESSION_SPAN = 10 * 60 * 1000L
    private val repository by lazy { ReadRecordRepository(appDb.readRecordDao) }

    private var openSession: ReadRecordSession? = null

    /**
     * 阅读开始/恢复。同一本书已有未落库会话时延续它（落库失败重试场景），
     * 否则开启新会话。
     */
    @Synchronized
    fun onReadStart(
        deviceId: String,
        bookName: String,
        bookAuthor: String,
        chapterTitle: String,
        now: Long = System.currentTimeMillis(),
        kind: String = "",
        durChapterIndex: Int = 0,
        progressMs: Long = 0,
        totalEpisode: Int = 0
    ) {
        val open = openSession
        if (open != null && isSameBook(open, deviceId, bookName, bookAuthor)) {
            openSession = open.withProgress(kind, durChapterIndex, progressMs, totalEpisode)
            return
        }
        if (open != null) {
            saveLocked(open)
        }
        openSession = ReadRecordSession(
            deviceId = deviceId,
            bookName = bookName,
            bookAuthor = bookAuthor,
            startTime = now,
            endTime = now,
            durChapterTitle = chapterTitle,
            kind = kind,
            durChapterIndex = durChapterIndex,
            progressMs = progressMs,
            totalEpisode = totalEpisode
        )
    }

    /**
     * 阅读进行中（翻页/章节切换等）：延长当前会话并刷新章节名。
     * 会话跨度过长时先落库，再从旧会话结束点续开新会话（保持墙钟时间连续，不丢翻页间隙）。
     */
    @Synchronized
    fun onReadTick(
        deviceId: String,
        bookName: String,
        bookAuthor: String,
        chapterTitle: String,
        now: Long = System.currentTimeMillis(),
        kind: String = "",
        durChapterIndex: Int = 0,
        progressMs: Long = 0,
        totalEpisode: Int = 0
    ) {
        var open = openSession
        if (open == null || !isSameBook(open, deviceId, bookName, bookAuthor)) {
            if (open != null) {
                saveLocked(open)
            }
            open = ReadRecordSession(
                deviceId = deviceId,
                bookName = bookName,
                bookAuthor = bookAuthor,
                startTime = now,
                endTime = now,
                durChapterTitle = chapterTitle,
                kind = kind,
                durChapterIndex = durChapterIndex,
                progressMs = progressMs,
                totalEpisode = totalEpisode
            )
            openSession = open
        }
        if (now - open.startTime >= MAX_SESSION_SPAN) {
            saveLocked(open)
            open = open.copy(id = 0, startTime = open.endTime, endTime = open.endTime)
            openSession = open
        }
        openSession = open.copy(
            endTime = maxOf(open.endTime, now),
            durChapterTitle = chapterTitle.ifBlank { open.durChapterTitle }
        ).withProgress(kind, durChapterIndex, progressMs, totalEpisode)
    }

    /** 阅读暂停/退出/换书：落库当前会话。 */
    @Synchronized
    fun flush() {
        val open = openSession ?: return
        openSession = null
        saveLocked(open)
    }
    /**
     * 带兜底的收口：正常情况下落库内存里的会话；
     * 若内存里没有会话（服务重启过、或开始播放时没开成会话），就用 [startTime] 补一条，
     * 保证「暂停/退出」一定留下记录，不会出现听了却没记上。
     */
    @Synchronized
    fun flushSince(
        deviceId: String,
        bookName: String,
        bookAuthor: String,
        chapterTitle: String,
        startTime: Long,
        now: Long = System.currentTimeMillis(),
        kind: String = "",
        durChapterIndex: Int = 0,
        progressMs: Long = 0,
        totalEpisode: Int = 0
    ) {
        val open = openSession
        openSession = null
        if (open != null && !isSameBook(open, deviceId, bookName, bookAuthor)) {
            saveLocked(open)
        }
        if (open != null && isSameBook(open, deviceId, bookName, bookAuthor)) {
            saveLocked(
                open.copy(
                    endTime = maxOf(open.endTime, now),
                    durChapterTitle = chapterTitle.ifBlank { open.durChapterTitle }
                ).withProgress(kind, durChapterIndex, progressMs, totalEpisode)
            )
            return
        }
        val begin = if (startTime > 0L) startTime else now
        if (now - begin <= 0L) return
        saveLocked(
            ReadRecordSession(
                deviceId = deviceId,
                bookName = bookName,
                bookAuthor = bookAuthor,
                startTime = begin,
                endTime = now,
                durChapterTitle = chapterTitle,
                kind = kind,
                durChapterIndex = durChapterIndex,
                progressMs = progressMs,
                totalEpisode = totalEpisode
            )
        )
    }


    /** 位置信息跟在最新的一次 tick 上（同一会话内不断刷新，取最后一次读到的位置） */
    private fun ReadRecordSession.withProgress(
        kind: String,
        durChapterIndex: Int,
        progressMs: Long,
        totalEpisode: Int
    ): ReadRecordSession = copy(
        kind = kind.ifBlank { this.kind },
        durChapterIndex = durChapterIndex,
        progressMs = progressMs,
        totalEpisode = if (totalEpisode > 0) totalEpisode else this.totalEpisode
    )

    private fun isSameBook(
        session: ReadRecordSession,
        deviceId: String,
        bookName: String,
        bookAuthor: String
    ): Boolean {
        return session.deviceId == deviceId &&
            session.bookName == bookName &&
            session.bookAuthor == bookAuthor
    }

    private fun saveLocked(session: ReadRecordSession) {
        // 无有效时长的空会话直接丢弃，避免产生 0 秒碎片
        if (session.endTime - session.startTime <= 0L && session.words <= 0L) {
            return
        }
        globalExecutor.execute {
            try {
                kotlinx.coroutines.runBlocking {
                    repository.saveReadSession(session)
                }
            } catch (e: Exception) {
                AppLog.put("保存阅读会话失败", e, true)
            }
        }
    }
}
