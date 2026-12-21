package io.legado.app.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils as AndroidColorUtils
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.utils.ColorUtils

/**
 * Legado 自定义 Compose 主题。
 *
 * 根据当前主题配置（日间/夜间、主色、背景色等）构建 Material3 [ColorScheme]，
 * 并通过 [MaterialTheme] 提供给子组件使用；排版档位经 [rememberAppTypography] 注入，
 * 正文/标签跟随用户「界面字体」设置。
 *
 * ## 主题响应机制
 * 颜色取自 [ThemeStore] 的普通值，本身没有可观察源，因此这里读取 [ThemeStateStore.version]：
 * [io.legado.app.help.config.ThemeConfig.applyTheme] 改完色板会递增该版本号，
 * 读到它的组合立刻重组，不再依赖 Activity `recreate()` 把整棵树重建
 * （重建窗口内、重建请求被回声判定吞掉时都不会再停在旧配色）。
 *
 * ## 使用方式
 * ```kotlin
 * setLegadoContent {
 *     LegadoTheme {
 *         // 你的 Compose 内容
 *     }
 * }
 * ```
 *
 * @param content 子组件内容，可在其中通过 MaterialTheme.colorScheme 获取主题色
 */
@Composable
fun LegadoTheme(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    val isNightTheme = AppConfig.isNightTheme
    val primaryColorValue = ThemeStore.primaryColor(context)
    val accentColor = ThemeStore.accentColor(context)
    val bgColor = ThemeStore.backgroundColor(context)
    val textPrimaryColor = ThemeStore.textColorPrimary(context)
    val textSecondaryColor = ThemeStore.textColorSecondary(context)

    // 色板版本号既建立重组依赖（见类注释），也作为色板对象的缓存键：
    // 输入没变时不必每次重组都重建整个 ColorScheme
    val colorScheme = remember(
        ThemeStateStore.version,
        isNightTheme,
        primaryColorValue,
        accentColor,
        bgColor,
        textPrimaryColor,
        textSecondaryColor,
    ) {
        buildLegadoColorScheme(
            isNightTheme = isNightTheme,
            primaryColorValue = primaryColorValue,
            accentColor = accentColor,
            bgColor = bgColor,
            textPrimaryColor = textPrimaryColor,
            textSecondaryColor = textSecondaryColor,
        )
    }

    // P2：M3 AlertDialog 默认取 shapes.extraLarge；统一改成 24dp，与 AppAdaptiveDialog / XML 弹窗一致
    val dialogShape = composeDialogShape()
    val shapes = remember(dialogShape) { Shapes(extraLarge = dialogShape) }

    MaterialTheme(colorScheme = colorScheme, typography = rememberAppTypography(), shapes = shapes) {
        // propagateMinConstraints：统一内容容器不改变子内容的最小测量约束。
        Box(
            modifier = Modifier,
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}

/** 由主题配置推导 Material3 色板。非 Composable：纯计算，便于被 `remember` 缓存 */
private fun buildLegadoColorScheme(
    isNightTheme: Boolean,
    primaryColorValue: Int,
    accentColor: Int,
    bgColor: Int,
    textPrimaryColor: Int,
    textSecondaryColor: Int,
): ColorScheme {
    val isLight = !isNightTheme && ColorUtils.isColorLight(bgColor)
    val background = Color(bgColor)
    val primary = Color(accentColor)
    val secondary = Color(primaryColorValue)
    // 现有视觉体系里 tertiary 与 secondary 同源，P1 只补齐角色，不另起第三品牌色
    val tertiary = secondary
    val onBackground = Color(textPrimaryColor)
    val onBackgroundVariant = Color(textSecondaryColor)
    val onPrimary = if (ColorUtils.isColorLight(accentColor)) Color.Black else Color.White
    val onSecondary = if (ColorUtils.isColorLight(primaryColorValue)) Color.Black else Color.White

    // 表面层级：以 background 为 0 层，表面容器朝正文色方向逐级抬升。
    // 浅色主题容器逐级压深、深色主题逐级提亮（与 M3 tonal elevation 一致），避免深色弹层反而更黑。
    val surface = if (isLight) {
        lerp(background, Color.White, 0.04f)
    } else {
        lerp(background, onBackground, 0.06f)
    }
    val surfaceVariant = lerp(background, onBackground, if (isLight) 0.08f else 0.14f)
    val surfaceContainerLowest = background
    val surfaceContainerLow = lerp(background, onBackground, if (isLight) 0.025f else 0.03f)
    val surfaceContainer = lerp(background, onBackground, if (isLight) 0.045f else 0.06f)
    val surfaceContainerHigh = lerp(background, onBackground, if (isLight) 0.065f else 0.10f)
    val surfaceContainerHighest = lerp(background, onBackground, if (isLight) 0.085f else 0.14f)
    val surfaceDim = if (isLight) {
        lerp(background, onBackground, 0.10f)
    } else {
        lerp(background, Color.Black, 0.25f)
    }
    val surfaceBright = lerp(background, Color.White, if (isLight) 0.35f else 0.22f)

    // 容器角色：在表层底色上叠一层角色色，避免退回 M3 默认的紫色容器。
    // 浅色取 16% 淡彩；深色先把角色色向白提亮，再叠 30% 到底色上，兼顾彩度与浮起层级。
    val containerBase = if (isLight) background else surfaceContainerHigh
    val primaryContainer = tonalContainer(primary, containerBase, isLight)
    val secondaryContainer = tonalContainer(secondary, containerBase, isLight)
    val tertiaryContainer = tonalContainer(tertiary, containerBase, isLight)

    val outline = lerp(background, onBackground, if (isLight) 0.12f else 0.24f)
    val outlineVariant = lerp(background, onBackground, if (isLight) 0.09f else 0.18f)

    val error = if (isLight) Color(0xFFE53935) else Color(0xFFFF5252)
    val onError = if (isLight) Color.White else Color.Black
    val errorContainer = tonalContainer(error, containerBase, isLight)

    val inverseSurface = lerp(onBackground, background, 0.08f)
    val inverseOnSurface = background
    val inversePrimary = if (isLight) {
        lerp(primary, Color.White, 0.62f)
    } else {
        lerp(primary, Color.Black, 0.55f)
    }

    val baseScheme = if (isLight) lightColorScheme() else darkColorScheme()
    return baseScheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = containerContentColor(primary, primaryContainer),
        inversePrimary = inversePrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = containerContentColor(secondary, secondaryContainer),
        tertiary = tertiary,
        onTertiary = onSecondary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = containerContentColor(tertiary, tertiaryContainer),
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onBackgroundVariant,
        surfaceTint = primary,
        inverseSurface = inverseSurface,
        inverseOnSurface = inverseOnSurface,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = containerContentColor(error, errorContainer),
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = Color.Black,
        surfaceBright = surfaceBright,
        surfaceDim = surfaceDim,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
    )
}

/** 容器底色：浅色在背景上叠淡彩，深色先把角色色提亮再叠加，避免黑色/深色角色容器沉进背景 */
private fun tonalContainer(
    role: Color,
    base: Color,
    isLight: Boolean,
): Color {
    val source = if (isLight) role else lerp(role, Color.White, 0.28f)
    return lerp(base, source, if (isLight) 0.16f else 0.30f)
}

/**
 * 容器上的前景色：按容器相对亮度选择深色/浅色版本，并保留角色色相。
 * 阈值 0.179 对应黑白文字与底色对比度持平的 WCAG 分界，避免中等亮度底色配错深浅字。
 */
private fun containerContentColor(
    role: Color,
    container: Color,
): Color {
    val containerLuminance = AndroidColorUtils.calculateLuminance(container.toArgb())
    return if (containerLuminance >= 0.179) {
        lerp(role, Color.Black, 0.86f)
    } else {
        lerp(role, Color.White, 0.86f)
    }
}
