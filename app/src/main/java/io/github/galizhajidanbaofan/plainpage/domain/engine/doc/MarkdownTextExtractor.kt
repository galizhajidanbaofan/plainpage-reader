package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.txt.TextEncodingDetector
import java.io.File

/**
 * Markdown → 纯文本。
 *
 * 目标是「能顺着读」，不是「还原渲染效果」：标题变章节、强调与行内代码去掉记号、
 * 链接只留文字、图片只留 alt、围栏代码块保留内容但去掉 ``` 行。
 *
 * 不做：表格对齐、引用缩进层级、HTML 块渲染、脚注编号重排。
 */
internal object MarkdownTextExtractor {

    private val ATX_HEADING = Regex("^\\s{0,3}(#{1,6})\\s+(.+?)\\s*#*\\s*$")
    private val FENCE = Regex("^\\s{0,3}(```+|~~~+).*$")
    /** 行首引用、列表、任务框只保留内容，符号本身对阅读没意义。 */
    private val BLOCK_PREFIX = Regex("^\\s{0,3}(?:>|[-*+]\\s|\\d+[.)]\\s|\\[[ xX]]\\s)+")

    fun extract(file: File): DocumentText {
        val bytes = file.readBytes()
        if (bytes.size > DocumentLimits.MAX_XML_BYTES) {
            throw DocumentTextException(DocumentTextException.Kind.TOO_LARGE, "Markdown 文件过大")
        }
        val detected = TextEncodingDetector.detect(bytes)
        val raw = String(bytes, detected.bomLength, bytes.size - detected.bomLength, detected.encoding.charset)

        val text = StringBuilder()
        val chapters = ArrayList<DocumentChapter>()
        var truncated = false
        var inFence = false

        for (line in raw.lineSequence()) {
            if (FENCE.matches(line)) {
                inFence = !inFence
                continue
            }
            if (inFence) {
                text.append(line.trimEnd()).append('\n')
                if (text.length >= DocumentLimits.MAX_CHARS) {
                    truncated = true
                    break
                }
                continue
            }

            val heading = ATX_HEADING.find(line)
            if (heading != null) {
                val title = stripInline(heading.groupValues[2]).trim()
                if (title.isNotEmpty()) {
                    chapters.add(DocumentChapter(title = title, charStart = text.length))
                    text.append(title).append('\n')
                }
                if (text.length >= DocumentLimits.MAX_CHARS) {
                    truncated = true
                    break
                }
                continue
            }

            val plain = stripInline(BLOCK_PREFIX.replace(line, "")).trim()
            if (plain.isEmpty()) {
                if (text.isNotEmpty() && text.last() != '\n') text.append('\n')
                continue
            }
            text.append(plain).append('\n')
            if (text.length >= DocumentLimits.MAX_CHARS) {
                truncated = true
                break
            }
        }

        val body = text.toString().trimEnd()
        if (body.isBlank()) {
            throw DocumentTextException(DocumentTextException.Kind.EMPTY, "Markdown 里没有可读文字")
        }
        return DocumentText(
            title = null,
            author = null,
            text = body,
            chapters = if (chapters.isEmpty()) {
                listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0))
            } else if (chapters.first().charStart == 0) {
                chapters
            } else {
                listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0)) + chapters
            },
            truncated = truncated || detected.lossy,
        )
    }

    /** 去掉行内记号：图片留 alt、链接留文字、强调与行内代码去符号、残留 HTML 标签丢弃。 */
    private fun stripInline(line: String): String {
        var value = line
        value = IMAGE.replace(value) { it.groupValues[1] }
        value = LINK.replace(value) { it.groupValues[1] }
        value = AUTO_LINK.replace(value) { it.groupValues[1] }
        value = HTML_TAG.replace(value, "")
        value = EMPHASIS.replace(value, "")
        value = CODE_SPAN.replace(value) { it.groupValues[1] }
        return value.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    }

    private val IMAGE = Regex("!\\[([^]]*)]\\([^)]*\\)")
    private val LINK = Regex("\\[([^]]*)]\\([^)]*\\)")
    private val AUTO_LINK = Regex("<(https?://[^>]+)>")
    private val HTML_TAG = Regex("</?[A-Za-z][^>]*>")
    private val EMPHASIS = Regex("(\\*\\*|__|\\*|_|~~)")
    private val CODE_SPAN = Regex("`([^`]*)`")
}
