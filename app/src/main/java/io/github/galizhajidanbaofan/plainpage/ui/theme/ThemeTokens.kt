package io.github.galizhajidanbaofan.plainpage.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 阅读主题。与 Material 的 ColorScheme 解耦：这里的主题决定整屏配色，
 * 阅读页、书架、设置都读同一套 token，切换主题时不会有一半界面没跟上。
 */
enum class ReadingTheme { LIGHT, DARK, SEPIA }

/**
 * 一套语义配色，取向是 iOS 的系统色板：
 *
 * - `paper` 是**分组背景**（iOS 的 systemGroupedBackground），列表之外的空白都用它；
 * - `card` 是**内容底**（列表行、设置分组、阅读页纸面）；
 * - `surface` 给导航栏、底部 TabBar 这类「器具」；
 * - `fill` 给分段控件轨道、搜索框这类次要填充；
 * - `accent` 是 iOS 的 tint（浅色 #007AFF、深色 #0A84FF）。
 *
 * 业务代码只依赖这些语义名，不写死色值，也不判断「当前是不是深色」。
 */
data class ThemeTokens(
    val theme: ReadingTheme,
    /** 分组背景：屏幕底色、书架空白处。 */
    val paper: Color,
    /** 内容底：列表行、设置分组、阅读页纸面。 */
    val card: Color,
    /** 器具底：导航栏、TabBar。 */
    val surface: Color,
    /** 次要填充：分段控件轨道、占位条。 */
    val fill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    /** 发丝分隔线，只负责暗示结构。 */
    val divider: Color,
    /** 封面占位底纹。 */
    val coverWash: Color,
) {
    val isDark: Boolean get() = theme == ReadingTheme.DARK

    /** 落在强调色上的字（蓝色按钮、选中段）。iOS 的 tint 上一律用白色字。 */
    val onAccent: Color get() = Color(0xFFFFFFFF)

    /** 正文纸面：阅读页单独用一档，浅色主题下是纯白而不是分组灰。 */
    val page: Color get() = card
}

/** WCAG 相对亮度。 */
fun Color.relativeLuminance(): Double {
    fun linear(channel: Float): Double {
        val v = channel.toDouble()
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
}

/** WCAG 对比度，1.0 ~ 21.0。正文目标 ≥ 4.5，本项目按 ≥ 7.0 设计正文、≥ 4.5 设计次要文字。 */
fun contrastRatio(a: Color, b: Color): Double {
    val la = a.relativeLuminance()
    val lb = b.relativeLuminance()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** 三种阅读主题的实际色值。改动这里必须同步跑 ThemeTokensTest。 */
object ThemeTokensCatalog {

    /** 浅色：iOS systemGroupedBackground + 纯白行底 + 系统蓝。 */
    val Light = ThemeTokens(
        theme = ReadingTheme.LIGHT,
        paper = Color(0xFFF2F2F7),
        card = Color(0xFFFFFFFF),
        surface = Color(0xFFF9F9FB),
        fill = Color(0xFFE9E9EF),
        textPrimary = Color(0xFF000000),
        textSecondary = Color(0xFF636366),
        accent = Color(0xFF007AFF),
        divider = Color(0xFFD9D9DF),
        coverWash = Color(0xFFE5E5EA),
    )

    /** 深色：iOS 纯黑分组背景 + #1C1C1E 内容底 + 提亮蓝。 */
    val Dark = ThemeTokens(
        theme = ReadingTheme.DARK,
        paper = Color(0xFF000000),
        card = Color(0xFF1C1C1E),
        surface = Color(0xFF161618),
        fill = Color(0xFF2C2C2E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9A9AA0),
        accent = Color(0xFF0A84FF),
        divider = Color(0xFF38383A),
        coverWash = Color(0xFF2C2C2E),
    )

    /** 护眼：暖纸底 + 焦糖色 tint，深色主题之外唯一带色调的一套。 */
    val Sepia = ThemeTokens(
        theme = ReadingTheme.SEPIA,
        paper = Color(0xFFF2EBDC),
        card = Color(0xFFFBF4E4),
        surface = Color(0xFFEFE6D3),
        fill = Color(0xFFE5D8BE),
        textPrimary = Color(0xFF33291B),
        textSecondary = Color(0xFF6A5942),
        accent = Color(0xFF9A5B1C),
        divider = Color(0xFFD8C9A9),
        coverWash = Color(0xFFEADFC4),
    )

    val all: List<ThemeTokens> = listOf(Light, Dark, Sepia)

    fun of(theme: ReadingTheme): ThemeTokens = when (theme) {
        ReadingTheme.LIGHT -> Light
        ReadingTheme.DARK -> Dark
        ReadingTheme.SEPIA -> Sepia
    }
}
