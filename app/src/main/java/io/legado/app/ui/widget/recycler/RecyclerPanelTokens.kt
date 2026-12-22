package io.legado.app.ui.widget.recycler

import android.content.Context
import androidx.core.graphics.ColorUtils
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.utils.ColorUtils as AppColorUtils

/**
 * View 体系里复刻「我的」页（Compose `AppSettingsPanel`）那套面板配色的取色口径。
 *
 * Compose 侧的取色链路是 `LegadoTheme.buildLegadoColorScheme`：
 * `bgColor = ThemeStore.backgroundColor`、`onBackground = ThemeStore.textColorPrimary`，
 * 因此这里必须用同一对值——用 `android.R.attr.colorBackground` 取到的是应用主题里
 * 没被覆盖的底色（偏白），算出来的面板会比「我的」页浅一档、描边也淡，实机上就是
 * 「底色还是不一样」。
 *
 * - 面板填充 = MD3 tonal surfaceContainerLow（背景混入前景，白天 4% / 夜间 7%，不透明）
 * - 行分隔线 = outlineVariant（背景混入前景，白天 10% / 夜间 20%，不透明）
 */
object RecyclerPanelTokens {

    /** 面板填充色：MD3 surfaceContainerLow（不透明 tonal 表面） */
    fun fillColor(context: Context): Int {
        val background = ThemeStore.backgroundColor(context)
        val onBackground = ThemeStore.textColorPrimary(context)
        return ColorUtils.blendARGB(
            background,
            onBackground,
            if (isLight(background)) 0.04f else 0.07f
        )
    }

    /** 行分隔线色：outlineVariant（不透明） */
    fun outlineColor(context: Context): Int {
        val background = ThemeStore.backgroundColor(context)
        val onBackground = ThemeStore.textColorPrimary(context)
        return ColorUtils.blendARGB(
            background,
            onBackground,
            if (isLight(background)) 0.10f else 0.20f
        )
    }

    private fun isLight(background: Int): Boolean {
        return !AppConfig.isNightTheme && AppColorUtils.isColorLight(background)
    }
}
