package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 在真的阅读页里量「正文最后一行有没有超出屏幕」。
 *
 * 这条测试是给真机两次都复现的那个 bug 兜底的：分页数学（[PageMeasure]）自己是对的，
 * 但页面结构里只要多减/少减一层高度，最后一行就会被屏幕边缘啃掉一条。
 * 直接量语义节点，比看截图更早发现问题。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReaderBodyBoundsTest {

    @get:Rule
    val compose = createComposeRule()

    private val longText = buildString {
        repeat(12) { index ->
            appendLine("第 ${index + 1} 段：那年冬天来得格外早，十月末就落了一场雪，把整条街压得安静下来，连挑担卖豆腐的都不肯出门。")
        }
    }

    private fun state() = ReaderUiState.Ready(
        title = "冬夜札记",
        chapterTitle = "第一章 雪夜",
        chapters = listOf(ReaderChapter("第一章 雪夜", 0)),
        text = longText,
        pageIndex = 0,
        pageCount = 4,
        fraction = 0f,
        canPrev = false,
        canNext = true,
        lossyDecoding = false,
        charCount = longText.length,
        anchorChar = 0,
    )

    @Test
    fun `reader body stays inside the screen`() {
        compose.setContent {
            CompositionLocalProvider(
                LocalAppearance provides AppearanceState(readingMode = ReadingMode.PAGED),
            ) {
                PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                    ReaderContent(
                        state = state(),
                        onBack = {},
                        onPrevPage = {},
                        onNextPage = {},
                        onChapter = {},
                        mode = ReadingMode.PAGED,
                        scrollFraction = 0f,
                        loadChunk = { "" },
                    )
                }
            }
        }
        compose.waitForIdle()

        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val body = compose.onNodeWithTag("reader-body").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "正文底边 ${body.bottom} 超出屏幕 ${root.bottom}（正文高 ${body.height}）",
            body.bottom <= root.bottom,
        )
    }
}
