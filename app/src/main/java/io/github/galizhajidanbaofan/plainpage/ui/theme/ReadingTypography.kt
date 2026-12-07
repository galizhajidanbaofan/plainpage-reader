package io.github.galizhajidanbaofan.plainpage.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState

/**
 * 阅读排版的三个档位表。
 *
 * 档位用「索引 + 常量表」而不是直接存 dp/sp：
 * 一来分段控件天然按下标选，二来数值集中在这里，将来想换更细的档位
 * （比如按 0.5sp 步进）只改这一张表，不影响存储和 UI。
 */
object ReadingTypography {

    /** 字号（sp）。默认 17.5 与设计稿一致，最小 15.5 仍然可读，最大 23 适合视力不佳的读者。 */
    val fontSizes = listOf(15.5f, 17.5f, 20f, 23f)

    /** 行距倍数。1.60 偏密（信息密度优先），1.88 是默认，2.20 适合长时间阅读。 */
    val lineFactors = listOf(1.60f, 1.88f, 2.20f)

    /** 页边距（dp）。窄边距能多放字，宽边距更像纸书。 */
    val pageMargins = listOf(16, 24, 32)

    fun fontSize(appearance: AppearanceState): Float =
        fontSizes[appearance.fontSizeIndex.coerceIn(fontSizes.indices)]

    fun lineFactor(appearance: AppearanceState): Float =
        lineFactors[appearance.lineSpacingIndex.coerceIn(lineFactors.indices)]

    fun pageMargin(appearance: AppearanceState): Int =
        pageMargins[appearance.pageMarginIndex.coerceIn(pageMargins.indices)]

    /**
     * 把外观设置里的字体、字号、行距、对齐叠到基础正文样式上。
     *
     * 行距用「字号 × 倍数」算，而不是固定 sp：字号调大时行距必须跟着长，
     * 否则大字会挤在一起。
     */
    fun bodyStyle(base: TextStyle, appearance: AppearanceState): TextStyle {
        val size = fontSize(appearance)
        return base.copy(
            fontSize = size.sp,
            lineHeight = (size * lineFactor(appearance)).sp,
            textAlign = if (appearance.justify) TextAlign.Justify else TextAlign.Start,
        )
    }
}
