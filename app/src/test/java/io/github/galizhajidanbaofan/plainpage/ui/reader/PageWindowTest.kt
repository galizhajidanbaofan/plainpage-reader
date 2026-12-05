package io.github.galizhajidanbaofan.plainpage.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一屏容量的估算：只要算术错了，翻页就会丢字或一页只有两三行。
 */
class PageWindowTest {

    /** 411dp 宽、17.5sp 正文、33dp 行高：约 20 列 × 22 行 ≈ 400 字。 */
    @Test
    fun phoneSizedPageStaysAroundFourHundredChars() {
        val chars = PageWindow.estimate(
            widthDp = 411f - 52f,
            heightDp = 891f - 48f - 200f,
            fontSizeDp = 17.5f,
            lineHeightDp = 33f,
        )
        assertTrue("估算偏小：$chars", chars >= 300)
        assertTrue("估算偏大：$chars", chars <= 700)
    }

    /** 窗口必须随字号变大而变小：字号翻倍，一页能放的字大约只剩四分之一。 */
    @Test
    fun largerFontShrinksTheWindow() {
        val normal = PageWindow.estimate(360f, 620f, 17.5f, 33f)
        val large = PageWindow.estimate(360f, 620f, 35f, 66f)
        assertTrue("字号变大后容量没有下降：$normal -> $large", large < normal)
        assertTrue(large >= PageWindow.MIN_CHARS)
    }

    /** 屏幕变大，一页能放更多字。 */
    @Test
    fun biggerScreenHoldsMore() {
        val small = PageWindow.estimate(360f, 560f, 17.5f, 33f)
        val big = PageWindow.estimate(720f, 1_120f, 17.5f, 33f)
        assertTrue(big > small)
    }

    /** 非法尺寸不该算出 0 或负数，否则分页会崩。 */
    @Test
    fun invalidSizesFallBackToMinimum() {
        assertEquals(PageWindow.MIN_CHARS, PageWindow.estimate(0f, 0f, 17.5f, 33f))
        assertEquals(PageWindow.MIN_CHARS, PageWindow.estimate(360f, 560f, 0f, 33f))
        assertEquals(PageWindow.MIN_CHARS, PageWindow.estimate(-10f, 560f, 17.5f, 33f))
    }

    /** 行高缺失时按 1.6 倍字号估，不该抛异常也不该给 0。 */
    @Test
    fun missingLineHeightFallsBackToFontSize() {
        val withLine = PageWindow.estimate(360f, 600f, 17.5f, 20f)
        val withoutLine = PageWindow.estimate(360f, 600f, 17.5f, 0f)
        assertTrue(withoutLine > 0)
        assertTrue("缺行高时应当按 1.6 倍字号估，容量应更小：$withoutLine vs $withLine", withoutLine < withLine)
    }

    /** 上限：超长屏/超大字号也不该把上千字挤成一页。 */
    @Test
    fun windowIsClampedToMaximum() {
        val chars = PageWindow.estimate(2_000f, 4_000f, 10f, 12f)
        assertEquals(PageWindow.MAX_CHARS, chars)
    }
}
