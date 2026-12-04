package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.EpubFormatException
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.EpubXml
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.attribute
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.childElement
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.elements
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * DOCX → 纯文本。
 *
 * 只认 `word/document.xml` 里的段落与文字：`<w:p>` 一段一行，`<w:t>` 拼接，
 * `<w:tab>` 是制表、`<w:br>`/`<w:cr>` 是换行。段落样式是 `Heading1..6`（或中文版 Word 的 `1`..`6`）时算章节标题。
 *
 * 明确不做（P0 的取舍）：表格按单元格文字顺序平铺、图片丢弃、批注/脚注/页眉页脚不进正文、
 * 样式（字号颜色居中）不保留——正文最终走“统一排版”的阅读页。
 *
 * XML 复用 EPUB 那套加固过的解析器（关闭 DTD 与外部实体），
 * 而不是再开一个 XML 入口：多一个解析器就多一个 XXE 面。
 */
internal object DocxTextExtractor {

    private const val DOCUMENT_ENTRY = "word/document.xml"
    private const val CORE_ENTRY = "docProps/core.xml"

    private val HEADING_STYLE = Regex("^(?:heading|head|h)?[1-6]$")

    fun extract(file: File): DocumentText {
        val zip = try {
            ZipFile(file)
        } catch (error: Exception) {
            throw DocumentTextException(DocumentTextException.Kind.CORRUPTED, "DOCX 打不开（不是有效的 ZIP）", error)
        }
        return zip.use { archive ->
            val entry = archive.getEntry(DOCUMENT_ENTRY)
                ?: throw DocumentTextException(
                    DocumentTextException.Kind.CORRUPTED,
                    "DOCX 里找不到 $DOCUMENT_ENTRY",
                )
            if (entry.size > DocumentLimits.MAX_XML_BYTES) {
                throw DocumentTextException(DocumentTextException.Kind.TOO_LARGE, "DOCX 正文过大")
            }
            val root = parseXml(readEntry(archive, entry))

            val title = coreValue(archive, "title")
            val author = coreValue(archive, "creator")

            val text = StringBuilder()
            val chapters = ArrayList<DocumentChapter>()
            var truncated = false

            for (paragraph in root.elements("p")) {
                val style = paragraph.childElement("pPr")
                    ?.childElement("pStyle")
                    ?.attribute("val")
                val content = paragraphText(paragraph).trim()
                if (content.isEmpty()) {
                    // 空段落在 Word 里是行距，不是空行；只保留一个换行，避免正文出现大段空白。
                    if (text.isNotEmpty() && text.last() != '\n') text.append('\n')
                    continue
                }
                if (isHeading(style) && content.length <= MAX_HEADING_CHARS) {
                    chapters.add(DocumentChapter(title = content, charStart = text.length))
                }
                text.append(content).append('\n')
                if (text.length >= DocumentLimits.MAX_CHARS) {
                    truncated = true
                    break
                }
            }

            val body = text.toString().trimEnd()
            if (body.isBlank()) {
                throw DocumentTextException(DocumentTextException.Kind.EMPTY, "DOCX 里没有可读文字")
            }
            DocumentText(
                title = title,
                author = author,
                text = body,
                chapters = chapters.ifEmpty {
                    listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0))
                }.let(::ensureStartsWithZero),
                truncated = truncated,
            )
        }
    }

    /** 段落里的可见文字：`<w:t>` 文本 + 制表 + 换行；跳过域代码等噪声。 */
    private fun paragraphText(paragraph: Element): String {
        val out = StringBuilder()
        fun walk(node: Node) {
            when (node.nodeType) {
                Node.TEXT_NODE -> out.append(node.nodeValue.orEmpty())
                Node.ELEMENT_NODE -> {
                    val element = node as Element
                    when (element.tagName.substringAfter(':')) {
                        "tab" -> out.append('\t')
                        "br", "cr" -> out.append('\n')
                        "instrText", "delText", "commentReference" -> Unit
                        else -> {
                            val children = element.childNodes
                            for (index in 0 until children.length) walk(children.item(index))
                        }
                    }
                }
            }
        }
        walk(paragraph)
        return out.toString()
    }

    private fun isHeading(style: String?): Boolean {
        val normalized = style?.trim()?.lowercase() ?: return false
        return normalized == "title" || HEADING_STYLE.matches(normalized)
    }

    /** 目录第一项必须从 0 开始（章节标题在正文里紧跟着就出现，前面没有内容）。 */
    private fun ensureStartsWithZero(chapters: List<DocumentChapter>): List<DocumentChapter> {
        if (chapters.isEmpty()) return listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0))
        if (chapters.first().charStart == 0) return chapters
        return listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0)) + chapters
    }

    private fun coreValue(archive: ZipFile, tag: String): String? {
        val entry = archive.getEntry(CORE_ENTRY) ?: return null
        val root = runCatching { parseXml(readEntry(archive, entry)) }.getOrNull() ?: return null
        return root.elements(tag).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun readEntry(archive: ZipFile, entry: ZipEntry): ByteArray =
        archive.getInputStream(entry).use { it.readBytes() }

    private fun parseXml(bytes: ByteArray) = try {
        EpubXml.parse(bytes)
    } catch (error: EpubFormatException) {
        throw DocumentTextException(DocumentTextException.Kind.CORRUPTED, "DOCX 内的 XML 结构损坏", error)
    }

    /** 标题超过这个长度多半是误判（正文首行恰好用了标题样式）。 */
    private const val MAX_HEADING_CHARS = 80
}
