package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

/**
 * 一屏正文的**实测分页**。
 *
 * 旧做法是按屏幕尺寸估算「一屏多少字」（[PageWindow]），估多了就会让最后一行被父容器裁掉一半——
 * 用户看到的就是「页面最后一行只显示上半截」。估算永远不可能精确：中文断行、段首缩进、
 * 行末标点、字号与行高的取整，每一样都会让实际容量偏离估算值。
 *
 * 这里改成：把这一屏**真正要画的那段字**交给 Compose 的文本排版器，在同样的宽度/高度约束下
 * 量一次，直接取「最后一条完整可见的行」结束在哪个字符，多出来的字留给下一页。
 * 排版器怎么断行，我们就怎么截断——所以屏幕上的最后一行永远是完整的一行。
 *
 * 代价是每页多一次文本测量（几十微秒级），换来的是不再裁字、也不丢字。
 */
internal object PageMeasure {

    /** 短于此长度的行按章节标题处理，不做段首缩进。 */
    const val HEADING_MAX_CHARS = 24

    /** 缩进用的两个全角空格：和正文同宽，排版器会按正常字形处理。 */
    private const val INDENT = "　　"

    /** 中文排版的段首缩进（不缩章节标题、署名、诗句这类短行）。 */
    fun indent(text: String): String = text.lineSequence().joinToString("\n") { line ->
        when {
            line.isBlank() -> line
            line.trim().length <= HEADING_MAX_CHARS -> line.trimStart()
            else -> INDENT + line.trimStart()
        }
    }

    /**
     * 缩进，同时记录「缩进后的第 i 个字符」对应原文里的下标。
     *
     * 为什么需要这张表：缩进会往每段开头塞两个合成字符，测量出来的可见字符数没法直接
     * 当作原文偏移用。有了下标表，`visibleEnd → 原文消费字数` 就是一次数组查询。
     */
    fun indentWithMap(raw: String): Pair<String, IntArray> {
        if (raw.isEmpty()) return "" to IntArray(0)
        val out = StringBuilder(raw.length + 32)
        val map = ArrayList<Int>(raw.length + 32)

        fun emit(text: CharSequence, rawIndex: Int) {
            for (char in text) {
                out.append(char)
                map.add(rawIndex)
            }
        }

        var start = 0
        while (true) {
            val newline = raw.indexOf('\n', start)
            val end = if (newline < 0) raw.length else newline
            val line = raw.substring(start, end)
            val firstContent = line.indexOfFirst { !it.isWhitespace() }
            when {
                line.isBlank() -> {
                    // 空行原样保留：它本身就是段落之间的呼吸。
                    for (k in line.indices) {
                        out.append(line[k])
                        map.add(start + k)
                    }
                }

                line.trim().length <= HEADING_MAX_CHARS -> {
                    // 短行当标题：去掉行首空白，不缩进。
                    val contentStart = if (firstContent < 0) 0 else firstContent
                    for (k in contentStart until line.length) {
                        out.append(line[k])
                        map.add(start + k)
                    }
                }

                else -> {
                    val contentStart = if (firstContent < 0) 0 else firstContent
                    // 缩进字符没有对应的原文，映射到段首第一个正文字符上：
                    // 即使截断正好落在缩进里，消费字数也会指向段首，不会多吞一个字。
                    repeat(INDENT.length) {
                        out.append(INDENT[it])
                        map.add(start + contentStart)
                    }
                    for (k in contentStart until line.length) {
                        out.append(line[k])
                        map.add(start + k)
                    }
                }
            }
            if (newline < 0) break
            out.append('\n')
            map.add(end)
            start = end + 1
        }
        return out.toString() to map.toIntArray()
    }

    /**
     * 量出这一屏能装下的部分。
     *
     * @param raw 这一屏**原文**（未缩进、未截断）
     * @return [PageFit.shown] 是要画的字符串（已缩进、已截到最后一条完整行），
     *         [PageFit.consumed] 是它在原文里消费掉的字数（下一页从这里继续）。
     */
    fun fitPage(
        measurer: TextMeasurer,
        raw: String,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
    ): PageFit {
        if (raw.isEmpty() || widthPx <= 0 || heightPx <= 0) return PageFit("", 0, 0)
        val (shown, map) = indentWithMap(raw)
        val layout: TextLayoutResult = measurer.measure(
            text = shown,
            style = style,
            overflow = TextOverflow.Clip,
            softWrap = true,
            constraints = Constraints(maxWidth = widthPx, maxHeight = heightPx),
        )
        // 整段都放得下：不用截。行数照样报回去——绘制时按这个行数兜底。
        if (!layout.didOverflowHeight) {
            return PageFit(shown, raw.length, layout.lineCount)
        }
        // 溢出时不能用 getLineEnd(visibleEnd = true)：在 Robolectric 的 TextLayoutResult 上
        // 它并不按高度裁剪，会直接把最后一行算到整段末尾，等于没截。改成按行的竖直位置判断：
        // 取「底边仍在可视高度之内」的最后一行，那一行必然完整。
        val lastVisible = (0 until layout.lineCount).lastOrNull { line ->
            layout.getLineBottom(line) <= heightPx
        } ?: return PageFit("", 0, 0)
        val visibleEnd = layout.getLineEnd(lastVisible, visibleEnd = false)
        if (visibleEnd <= 0) return PageFit("", 0, 0)
        val consumed = map[visibleEnd - 1] + 1
        val trimmed = shown.substring(0, visibleEnd).trimEnd('\n')
        return PageFit(trimmed, consumed.coerceIn(0, raw.length), lastVisible + 1)
    }
}

/**
 * 一屏的实测结果。
 *
 * @param shown 要画的字符串（已缩进，且只到最后一条完整可显示的行）
 * @param consumed 它在原文里消费掉的字符数（下一页从这里继续）
 * @param lines 这一屏实际占了几行。绘制时用 `maxLines = lines` 兜底：
 *              即使设备字体度量与测量时差了一个像素，也只会少画最后一整行，
 *              而不会画出半截字。
 */
internal data class PageFit(val shown: String, val consumed: Int, val lines: Int)
