package io.legado.app.ui.widget.components.dialog

/**
 * 全应用弹窗 / 浮层统一的动效时长基准（对齐播放页下载/离线缓存弹窗的节奏）。
 * 只统一时长与缓动，不改各弹窗自身的样式、位置和内容。
 */
object DialogMotion {
    const val ENTER_MS = 220L
    const val EXIT_MS = 180L
}
