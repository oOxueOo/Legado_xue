package io.legado.app.ui.main

import android.content.Context
import android.view.Menu
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.utils.applyTopBarTint

/**
 * 主页顶栏的日夜切换按钮（书架页放在搜索左边、「我的」页放在问号左边）。
 *
 * 与主题设置页里原来那个菜单项的区别：**图标表示当前状态**——白天是太阳、夜间是月亮，
 * 而不是"点一下会变成什么"；标题同理（当前是日间就写「日间」）。
 */
object ThemeModeMenuHelper {

    /** 给已 inflate 好的菜单补上状态图标；菜单里没有这一项时什么也不做 */
    fun applyState(menu: Menu, context: Context) {
        val item = menu.findItem(R.id.menu_theme_mode) ?: return
        val night = AppConfig.isNightTheme
        item.setIcon(if (night) R.drawable.ic_moon else R.drawable.ic_daytime)
        item.setTitle(if (night) R.string.night else R.string.day)
        // 与同排的搜索/帮助图标同色，避免日夜切换后单独停在白色
        menu.applyTopBarTint(context)
    }

    /** 切换日夜；主题切换会重建 Activity，菜单随之按新状态重建 */
    fun toggle(context: Context) {
        AppConfig.isNightTheme = !AppConfig.isNightTheme
        ThemeConfig.applyDayNight(context)
    }
}