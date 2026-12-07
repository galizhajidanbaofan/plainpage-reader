package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 翻页窗口必须由界面实测尺寸决定。
 *
 * 回归目标：曾经写死 1200 字一页，而 411dp 宽的手机一屏只放得下四百多字，
 * 屏幕外的字被 `Text` 裁掉，DOCX 那种短文档于是「翻到第二页就空白」。
 * 现在窗口还兼「一次读多少字」：给的是估算容量的两倍，保证一页的字一定读得全；
 * 真正的分页由 `PageMeasure` 在排版器上实测（见 PageMeasureTest），这里只守住「别写死」这条线。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReaderWindowTest {

    @get:Rule
    val compose = createComposeRule()

    private val state = ReaderUiState.Ready(
        title = "操作手册",
        chapterTitle = "第一章",
        chapters = listOf(ReaderChapter("第一章", 0)),
        text = "第一章\n" + "正文一段。".repeat(120),
        pageIndex = 0,
        pageCount = 1,
        fraction = 0f,
        canPrev = false,
        canNext = false,
        lossyDecoding = false,
        charCount = 5 + 1200,
        anchorChar = 0,
    )

    private fun content(
        mode: ReadingMode,
        onWindow: (Int) -> Unit,
    ): @androidx.compose.runtime.Composable () -> Unit = {
        PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
            CompositionLocalProvider(LocalAppearance provides AppearanceState(readingMode = mode)) {
            ReaderContent(
                state = state,
                onBack = {},
                onPrevPage = {},
                onNextPage = {},
                onChapter = {},
                mode = mode,
                scrollFraction = 0f,
                loadChunk = { start -> state.text.substring(start, (start + 400).coerceAtMost(state.text.length)) },
                onWindowChange = onWindow,
            )
            }
        }
    }

    /** 411dp 宽的手机上，翻页窗口应当是「几百字」，绝不是写死的 1200。 */
    @Test
    fun pagedModeReportsScreenSizedWindow() {
        var reported = -1
        compose.setContent(content(ReadingMode.PAGED) { reported = it })
        compose.waitForIdle()
        assertTrue("没有回调窗口大小", reported > 0)
        // 读两屏的量：上限按「两倍估算」放宽，但仍必须与屏幕尺寸挂钩，不能回到写死的 1200+。
        assertTrue("窗口过大（说明没按屏幕尺寸算）：$reported", reported <= 1_800)
        assertTrue("窗口过小（一页放不下正文）：$reported", reported >= PageWindow.MIN_CHARS)
    }

    /** 滚动模式按固定字符块切，与屏幕尺寸无关，因此不该触发窗口测量。 */
    @Test
    fun scrollModeDoesNotMeasureWindow() {
        var reported = -1
        compose.setContent(content(ReadingMode.SCROLL) { reported = it })
        compose.waitForIdle()
        assertEquals(-1, reported)
    }
}
