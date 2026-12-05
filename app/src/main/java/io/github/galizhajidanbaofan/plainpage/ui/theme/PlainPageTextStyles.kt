package io.github.galizhajidanbaofan.plainpage.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 一套排版尺度，按 iOS 的字阶做：
 *
 * - 大标题 34 / 粗，行高贴近字号（iOS 的 Large Title）；
 * - 导航标题 17 / 半粗；
 * - 列表行标题 17 / 常规，副标题 13 / 次要色；
 * - 分组小标题 13 / 次要色。
 *
 * 中文观感靠字距和层级对比，而不是加粗：这套里只有大标题、导航标题、章节标题用粗度，
 * 正文一律常规，避免整屏都在「喊」。
 *
 * 所有界面只从 [LocalTextStyles] 取样式，不写裸 sp。
 */
data class PlainPageTextStyles(
    /** iOS Large Title（34）。书架/最近/设置的大标题。 */
    val largeTitle: TextStyle,
    /** iOS 导航栏标题（17 半粗）。 */
    val navTitle: TextStyle,
    /** 列表行标题（17 常规）。 */
    val rowTitle: TextStyle,
    /** 列表行右侧的值（17 常规，次要色由调用方给）。 */
    val rowValue: TextStyle,
    /** 列表行副标题（13）。 */
    val rowSubtitle: TextStyle,
    /** 分组小标题（13，次要色）。 */
    val sectionHeader: TextStyle,
    /** 更小的注脚（12）。 */
    val caption: TextStyle,
    /** 品牌字：简页（等同大标题）。 */
    val brand: TextStyle,
    /** 栏目标签。 */
    val kicker: TextStyle,
    /** 页面标题（底部导航等）。 */
    val screenTitle: TextStyle,
    /** 列表里的书名（17）。 */
    val bookTitle: TextStyle,
    /** 网格里的书名（15）。 */
    val bookTitleCompact: TextStyle,
    val meta: TextStyle,
    /** 进度文字，强调色。 */
    val progress: TextStyle,
    /** 正文：衬线、大行高、两端对齐，首行缩进由 [readingIndent] 给。 */
    val readingBody: TextStyle,
    val readingIndent: TextUnit,
    /** 阅读页底部的页码行。 */
    val pageFooter: TextStyle,
    val tocTitle: TextStyle,
    val tocChapter: TextStyle,
    val tocPage: TextStyle,
    val emptyTitle: TextStyle,
    val emptyHint: TextStyle,
)

val LocalTextStyles = staticCompositionLocalOf { PlainPageTextStylesCatalog.Default }

object PlainPageTextStylesCatalog {

    private val sans = FontFamily.SansSerif
    private val serif = FontFamily.Serif

    /** 中文的避头尾与标点挤压交给系统排版器；关掉旧版字形放大保持字重一致。 */
    private val cjkPlatformStyle = PlatformTextStyle(includeFontPadding = false)

    private fun sansStyle(
        size: Int,
        weight: FontWeight = FontWeight.Normal,
        letterSpacing: Float = 0f,
        lineHeight: Int = 0,
    ): TextStyle = TextStyle(
        fontFamily = sans,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = if (lineHeight > 0) lineHeight.sp else TextUnit.Unspecified,
        letterSpacing = letterSpacing.sp,
        platformStyle = cjkPlatformStyle,
    )

    private val largeTitle = sansStyle(34, FontWeight.Bold, letterSpacing = -0.4f, lineHeight = 41)
    private val navTitle = sansStyle(17, FontWeight.SemiBold, letterSpacing = 0.1f, lineHeight = 22)
    private val rowTitle = sansStyle(17, FontWeight.Normal, letterSpacing = 0.1f, lineHeight = 22)
    private val rowValue = sansStyle(17, FontWeight.Normal, lineHeight = 22)
    private val rowSubtitle = sansStyle(13, FontWeight.Normal, lineHeight = 18)
    private val sectionHeader = sansStyle(13, FontWeight.Normal, letterSpacing = 0.3f)
    private val caption = sansStyle(12, FontWeight.Normal, lineHeight = 16)

    /** 中文正文的避头尾与标点挤压交给系统排版器；关掉旧版字形放大保持字重一致。 */
    val Default = PlainPageTextStyles(
        largeTitle = largeTitle,
        navTitle = navTitle,
        rowTitle = rowTitle,
        rowValue = rowValue,
        rowSubtitle = rowSubtitle,
        sectionHeader = sectionHeader,
        caption = caption,
        brand = largeTitle.copy(letterSpacing = 2.sp),
        kicker = sansStyle(12, FontWeight.Medium, letterSpacing = 0.8f),
        screenTitle = navTitle,
        bookTitle = rowTitle,
        bookTitleCompact = sansStyle(15, FontWeight.Normal, letterSpacing = 0.1f, lineHeight = 20),
        meta = rowSubtitle,
        progress = sansStyle(12, FontWeight.Medium, letterSpacing = 0.2f),
        readingBody = TextStyle(
            fontFamily = serif,
            fontSize = 17.5.sp,
            lineHeight = 33.sp,
            letterSpacing = 0.3.sp,
            textAlign = TextAlign.Justify,
            lineBreak = LineBreak.Paragraph,
            platformStyle = cjkPlatformStyle,
        ),
        readingIndent = 35.sp,
        pageFooter = sansStyle(12, letterSpacing = 0.6f),
        tocTitle = sansStyle(17, FontWeight.SemiBold, letterSpacing = 0.2f, lineHeight = 22),
        tocChapter = rowTitle,
        tocPage = sansStyle(13),
        emptyTitle = sansStyle(22, FontWeight.SemiBold, letterSpacing = 0.2f, lineHeight = 28),
        emptyHint = sansStyle(15, FontWeight.Normal, lineHeight = 22),
    )
}
