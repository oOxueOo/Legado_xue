package io.legado.app.data.entities.readRecord

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "readRecordSession")
data class ReadRecordSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val deviceId: String = "",
    val bookName: String = "",
    @ColumnInfo(defaultValue = "")
    val bookAuthor: String = "",

    val startTime: Long = 0,
    val endTime: Long = 0,

    val words: Long = 0,
    @ColumnInfo(defaultValue = "")
    val durChapterTitle: String = "",

    /** 来源类型：audio（听书）/ video（视频）/ text（文字）/ manga（漫画），空表示历史记录 */
    @ColumnInfo(defaultValue = "")
    val kind: String = "",

    /** 当时所在的集/章序号（从 0 开始） */
    @ColumnInfo(defaultValue = "0")
    val durChapterIndex: Int = 0,

    /** 音视频播放到的位置（毫秒）；文字/漫画为 0 */
    @ColumnInfo(defaultValue = "0")
    val progressMs: Long = 0,

    /** 视频总集数，用来区分电影（只有 1 集）与电视剧；非视频为 0 */
    @ColumnInfo(defaultValue = "0")
    val totalEpisode: Int = 0
)
