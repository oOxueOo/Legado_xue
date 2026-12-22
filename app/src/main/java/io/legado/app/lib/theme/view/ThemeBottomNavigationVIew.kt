package io.legado.app.lib.theme.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.shape.ShapeAppearanceModel
import io.legado.app.databinding.ViewNavigationBadgeBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.lib.theme.Selector
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getSecondaryTextColor
import io.legado.app.lib.theme.transparentNavBar
import io.legado.app.ui.widget.text.BadgeView
import io.legado.app.utils.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import io.legado.app.lib.theme.elevation

/**
 * 主题化底部导航栏。
 *
 * 继承 BottomNavigationView，在初始化时根据当前主题设置背景色、透明度、
 * 图标/文字着色，并支持应用 NavigationBarConfig 配置与 badge 视图添加。
 */
class ThemeBottomNavigationVIew(context: Context, attrs: AttributeSet) :
    BottomNavigationView(context, attrs) {

    init {
        val transparentNavBar = context.transparentNavBar
        val bgColor = context.bottomBackground
        if (transparentNavBar) {
            setBackgroundColor(Color.TRANSPARENT)
        } else {
            setBackgroundColor(bgColor)
            elevation = context.elevation
        }
        val colorStateList = createThemeColorStateList()
        itemIconTintList = colorStateList
        itemTextColor = colorStateList
        applyMd3ActiveIndicator(bgColor)
        if (transparentNavBar) {
            isItemHorizontalTranslationEnabled = false
            itemBackground = Color.TRANSPARENT.toDrawable()
        }

        ViewCompat.setOnApplyWindowInsetsListener(this, null)
    }

    fun createThemeColorStateList(bgColor: Int = context.bottomBackground): ColorStateList {
        val textIsDark = ColorUtils.isColorLight(bgColor)
        val textColor = context.getSecondaryTextColor(textIsDark)
        return Selector.colorBuild()
            .setDefaultColor(textColor)
            .setSelectedColor(ThemeStore.accentColor(context))
            .setCheckedColor(ThemeStore.accentColor(context))
            .create()
    }

    fun restoreThemeIconTint(bgColor: Int = context.bottomBackground) {
        val colorStateList = createThemeColorStateList(bgColor)
        itemIconTintList = colorStateList
        itemTextColor = colorStateList
        applyMd3ActiveIndicator(bgColor)
    }

    /**
     * MD3 navigation bar active indicator：选中项背后显示 56×32dp 的 tonal 药丸。
     *
     * 颜色由底栏底色向主题强调色混合得到（日间 18% / 夜间 28%），
     * 既保持当前主题色，又形成 MD3 的 secondaryContainer 层级。
     * 透明底栏模式也保留该指示器，避免只靠图标变色不明显。
     */
    private fun applyMd3ActiveIndicator(bgColor: Int = context.bottomBackground) {
        val density = resources.displayMetrics.density
        val accent = ThemeStore.accentColor(context)
        val blended = androidx.core.graphics.ColorUtils.blendARGB(
            bgColor,
            accent,
            if (ColorUtils.isColorLight(bgColor)) 0.18f else 0.28f
        )
        setItemActiveIndicatorShapeAppearance(
            ShapeAppearanceModel.builder()
                .setAllCornerSizes(16f * density)
                .build()
        )
        setItemActiveIndicatorColor(ColorStateList.valueOf(blended))
        setItemActiveIndicatorWidth((56f * density).toInt())
        setItemActiveIndicatorHeight((32f * density).toInt())
        setItemActiveIndicatorMarginHorizontal(0)
        setItemActiveIndicatorEnabled(true)
    }

    /**
     * 应用底栏导航栏配置（NavigationBarConfig）。
     *
     * 根据当前激活的配置项设置底栏背景色/透明度、图标和文字颜色。
     */
    fun applyNavigationBarConfig() {
        val config = NavigationBarConfig.activeConfig(context, AppConfig.isNightTheme)
        val baseColor = context.bottomBackground
        val bgColor = NavigationBarConfig.resolveBottomColor(baseColor, config)
        if (context.transparentNavBar) {
            setBackgroundColor(Color.TRANSPARENT)
        } else {
            setBackgroundColor(bgColor)
            elevation = context.elevation
        }
        restoreThemeIconTint(bgColor)
    }

    fun addBadgeView(index: Int): BadgeView {
        //获取底部菜单view
        val menuView = getChildAt(0) as ViewGroup
        //获取第index个itemView
        val itemView = menuView.getChildAt(index) as ViewGroup
        val badgeBinding = ViewNavigationBadgeBinding.inflate(LayoutInflater.from(context))
        itemView.addView(badgeBinding.root)
        return badgeBinding.viewBadge
    }

}
