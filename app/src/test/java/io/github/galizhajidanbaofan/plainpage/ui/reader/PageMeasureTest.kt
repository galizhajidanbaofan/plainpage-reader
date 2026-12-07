package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 分页逻辑的回归测试：一屏的最后一行必须完整可见。
 *
 * 为什么必须用真实排版器测：这正是曾经出问题的地方——按字符数估算一屏容量，
 * 估出来的字数比实际能排下的多，多出来的半行就被父容器裁掉了。
 * 这里用 Compose 真正的 [TextMeasurer] 在固定宽高下量，才可能复现并锁住这个行为。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PageMeasureTest {

    @get:Rule
    val compose = createComposeRule()

    private val style = TextStyle(fontSize = 17.5.sp, lineHeight = 33.sp, letterSpacing = 0.3.sp)

    private val longText = buildString {
        repeat(40) { index ->
            appendLine("第 ${index + 1} 段：那年冬天来得格外早，十月末就落了一场雪，把整条街压得安静下来。")
            appendLine("他坐在窗边，手里的书翻到第三十七页，却一个字也没读进去——楼上那户人家的收音机又在放同一段戏。")
        }
    }

    @Test
    fun longText_isCutAtACompleteLine() {
        var fit: PageFit? = null
        var truncatedFits: Boolean? = null

        compose.setContent {
            val measurer = rememberTextMeasurer()
            LaunchedEffect(Unit) {
                val measured = PageMeasure.fitPage(measurer, longText, style, WIDTH_PX, HEIGHT_PX)
                fit = measured
                // 关键断言：截断后的这一屏在同样的宽高下必须**不溢出**，
                // 也就是说画出来的最后一行是完整的一行，而不是被裁掉半截。
                truncatedFits = !overflows(measurer, measured.shown, WIDTH_PX, HEIGHT_PX)
            }
        }
        compose.waitForIdle()

        val measured = requireNotNull(fit) { "没有量出分页结果" }
        assertTrue("应该确实截断了，否则这条测试没有意义", measured.consumed in 1 until longText.length)
        assertEquals("截断后这一屏必须刚好装得下", true, truncatedFits)
        assertTrue("显示的内容不该以换行结尾", !measured.shown.endsWith("\n"))
        assertTrue("必须报出这一屏占几行，绘制时要用它兜底", measured.lines > 1)
    }

    @Test
    fun shortText_isNotCut() {
        val short = "第一章 雪夜\n\n那年冬天来得格外早。"
        var fit: PageFit? = null
        compose.setContent {
            val measurer = rememberTextMeasurer()
            LaunchedEffect(Unit) {
                fit = PageMeasure.fitPage(measurer, short, style, WIDTH_PX, HEIGHT_PX)
            }
        }
        compose.waitForIdle()
        val measured = requireNotNull(fit)
        assertEquals(short.length, measured.consumed)
        assertEquals(PageMeasure.indent(short), measured.shown)
    }

    @Test
    fun indent_skipsShortLinesAndKeepsParagraphs() {
        val raw = "第一章 雪夜\n\n那年冬天来得格外早，十月末就落了一场雪，把整条街压得安静下来。\n\n署名"
        val indented = PageMeasure.indent(raw)
        val lines = indented.split("\n")
        assertEquals("标题不缩进", "第一章 雪夜", lines[0])
        assertEquals("空行保留", "", lines[1])
        assertTrue("长段落要缩进", lines[2].startsWith("　　"))
        assertEquals("短行不缩进", "署名", lines[4])
    }

    @Test
    fun indentWithMap_pointsBackIntoRawText() {
        val raw = "第一章 雪夜\n\n那年冬天来得格外早，把整条街压得安静下来，连挑担卖豆腐的都不肯出门。"
        val (indented, map) = PageMeasure.indentWithMap(raw)
        assertEquals("映射表必须和输出等长", indented.length, map.size)
        assertTrue("下标必须单调不减", map.indices.all { it == 0 || map[it] >= map[it - 1] })
        assertTrue("下标不能越界", map.all { it in 0 until raw.length })
        // 段落缩进的那两个字符要落到段首正文上，这样截断在缩进里也不会多吞字。
        val paragraphStart = indented.indexOf("那年")
        assertEquals(raw.indexOf("那年"), map[paragraphStart])
        assertEquals(raw.indexOf("那年"), map[paragraphStart - 1])
    }

    private fun overflows(measurer: TextMeasurer, text: String, width: Int, height: Int): Boolean =
        measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = width, maxHeight = height),
        ).didOverflowHeight

    private companion object {
        /** 411dp 宽、屏高 891dp 减去标题栏与上下留白后的正文区域（粗略值，够真实即可）。 */
        const val WIDTH_PX = 990
        const val HEIGHT_PX = 2_100
    }
}
