package io.github.galizhajidanbaofan.plainpage.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 字号/行距/边距档位的换算。
 *
 * 重点不是「常量等于多少」，而是三件容易出错的事：
 * 越界索引要夹紧（旧存档/手改文件都可能给越界值）、行距必须跟着字号走、对齐要真的切换。
 */
class ReadingTypographyTest {

    private val base = TextStyle(fontSize = 17.5.sp, lineHeight = 33.sp, textAlign = TextAlign.Justify)

    @Test
    fun `字号档位映射到对应的 sp`() {
        assertEquals(15.5f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = 0)))
        assertEquals(17.5f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = 1)))
        assertEquals(20f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = 2)))
        assertEquals(23f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = 3)))
    }

    @Test
    fun `越界索引被夹到两端而不是崩掉`() {
        assertEquals(23f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = 99)))
        assertEquals(15.5f, ReadingTypography.fontSize(AppearanceState(fontSizeIndex = -3)))
        assertEquals(32, ReadingTypography.pageMargin(AppearanceState(pageMarginIndex = 7)))
    }

    @Test
    fun `行距跟着字号走`() {
        val large = ReadingTypography.bodyStyle(base, AppearanceState(fontSizeIndex = 3, lineSpacingIndex = 2))
        assertEquals(23f, large.fontSize.value)
        // 23 × 2.20 = 50.6，字号变大时行高必须一起变大，否则大字号会挤成一团。
        assertEquals(50.6f, large.lineHeight.value, 0.01f)

        val tight = ReadingTypography.bodyStyle(base, AppearanceState(fontSizeIndex = 0, lineSpacingIndex = 0))
        assertEquals(15.5f, tight.fontSize.value)
        assertEquals(24.8f, tight.lineHeight.value, 0.01f)
    }

    @Test
    fun `关掉两端对齐就是左对齐`() {
        assertEquals(TextAlign.Start, ReadingTypography.bodyStyle(base, AppearanceState(justify = false)).textAlign)
        assertEquals(TextAlign.Justify, ReadingTypography.bodyStyle(base, AppearanceState(justify = true)).textAlign)
    }
}
