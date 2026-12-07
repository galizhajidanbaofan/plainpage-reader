package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 画出来的正文高度必须 ≤ 容器高度。
 *
 * 这条测试盯的是真机报过两次的那个 bug：一屏最后一行只露出上半截。
 * 分页数学（PageMeasure）和 Compose 真正绘制时用的约束如果差了一点点，
 * 就只会在某些机型上出现——所以这里不测数学，直接把 Text 摆进固定尺寸的容器里量。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PagedTextFitTest {

    @get:Rule
    val compose = createComposeRule()

    private val style = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 17.5.sp,
        lineHeight = 32.9.sp,
        textAlign = TextAlign.Justify,
    )

    @Test
    fun `drawn text never exceeds the container it was measured for`() {
        val raw = (1..40).joinToString("\n") {
            "第 $it 段：那年冬天来得格外早，十月末就落了一场雪，把整条街压得安静下来，连挑担卖豆腐的都不肯出门。"
        }
        var consumed = 0
        var lines = 0
        compose.setContent {
            val measurer = rememberTextMeasurer()
            val widthDp = 360.dp - 24.dp * 2
            val heightDp = 600.dp - 24.dp * 2 - PAGE_VERTICAL_TEST_SAFETY
            val fit = remember(raw) {
                with(compose.density) {
                    PageMeasure.fitPage(
                        measurer = measurer,
                        raw = raw,
                        style = style,
                        widthPx = widthDp.roundToPx(),
                        heightPx = heightDp.roundToPx(),
                    )
                }
            }
            consumed = fit.consumed
            lines = fit.lines
            Column(
                modifier = Modifier
                    .size(360.dp, 600.dp)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .testTag("page"),
            ) {
                Text(
                    text = fit.shown,
                    style = style,
                    maxLines = fit.lines,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.testTag("body"),
                )
            }
        }
        compose.waitForIdle()

        val page = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val body = compose.onNodeWithTag("body").fetchSemanticsNode().boundsInRoot
        assertTrue("必须真的切过页，否则这条测试没意义", consumed in 1 until raw.length)
        assertTrue("行数必须为正", lines > 0)
        assertTrue(
            "正文底边 ${body.bottom} 超出容器底边 ${page.bottom}（行数 $lines，消费 $consumed 字）",
            body.bottom <= page.bottom,
        )
    }

    private companion object {
        val PAGE_VERTICAL_TEST_SAFETY = 12.dp
    }
}
