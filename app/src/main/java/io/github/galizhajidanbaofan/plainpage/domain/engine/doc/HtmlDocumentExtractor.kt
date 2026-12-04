package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.HtmlTextExtractor
import io.github.galizhajidanbaofan.plainpage.domain.engine.txt.TextEncodingDetector
import java.io.File

/**
 * HTML / XHTML → 纯文本。
 *
 * 正文提取直接复用 EPUB 的 [HtmlTextExtractor]（同一套标签跳过与实体解码规则），
 * 章节靠 `<h1>` / `<h2>` 切分：这两级是"章"的通用写法，`<h3>` 及以下当正文。
 *
 * 明确不做：CSS 布局还原、`<table>` 排成表格、脚本生成的内容（脚本本来就被跳过）。
 * 编码按 BOM → 严格 UTF-8 → GB18030 的顺序探测，不读 `<meta charset>`（真实网页里它经常是错的）。
 */
internal object HtmlDocumentExtractor {

    private val TITLE = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HEADING = Regex(
        "<h([12])\\b[^>]*>(.*?)</h\\1\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun extract(file: File): DocumentText {
        val bytes = file.readBytes()
        if (bytes.size > DocumentLimits.MAX_XML_BYTES) {
            throw DocumentTextException(DocumentTextException.Kind.TOO_LARGE, "HTML 文件过大")
        }
        val detected = TextEncodingDetector.detect(bytes)
        val raw = String(bytes, detected.bomLength, bytes.size - detected.bomLength, detected.encoding.charset)

        val title = TITLE.find(raw)?.groupValues?.get(1)
            ?.let { stripTags(it) }
            ?.takeIf { it.isNotBlank() }

        val text = StringBuilder()
        val chapters = ArrayList<DocumentChapter>()
        var truncated = false

        val headings = HEADING.findAll(raw).toList()
        val boundaries = buildList {
            add(0)
            headings.forEach { add(it.range.first) }
            add(raw.length)
        }

        boundaries.zipWithNext().forEachIndexed { index, (start, end) ->
            if (truncated) return@forEachIndexed
            val segment = raw.substring(start, end)
            val body = HtmlTextExtractor.extract(segment).text.trim()
            if (body.isEmpty()) return@forEachIndexed
            if (index == 0 && headings.isNotEmpty() && body.length < MIN_PREFACE_CHARS) return@forEachIndexed

            val heading = headings.getOrNull(index - 1)
            if (heading != null) {
                val chapterTitle = stripTags(heading.groupValues[2]).trim()
                    .takeIf { it.isNotEmpty() }
                    ?: DocumentLimits.FALLBACK_CHAPTER
                chapters.add(DocumentChapter(title = chapterTitle, charStart = text.length))
            } else if (chapters.isEmpty()) {
                chapters.add(DocumentChapter(title = DocumentLimits.FALLBACK_CHAPTER, charStart = 0))
            }
            if (text.isNotEmpty()) text.append('\n')
            text.append(body).append('\n')
            if (text.length >= DocumentLimits.MAX_CHARS) {
                truncated = true
                text.setLength(DocumentLimits.MAX_CHARS)
            }
        }

        val body = text.toString().trimEnd()
        if (body.isBlank()) {
            throw DocumentTextException(DocumentTextException.Kind.EMPTY, "HTML 里没有可读文字")
        }
        return DocumentText(
            title = title,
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

    private fun stripTags(value: String): String =
        HtmlTextExtractor.extract(value).text.replace(Regex("\\s+"), " ").trim()

    /** 第一个标题之前的文字如果只有导航/版权声明，不值得单独占一章。 */
    private const val MIN_PREFACE_CHARS = 40
}
