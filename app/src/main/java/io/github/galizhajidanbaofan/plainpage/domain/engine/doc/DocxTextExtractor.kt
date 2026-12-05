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
 * 走 `word/document.xml` 的 body 块序列：段落 `<w:p>` 一段一行、表格 `<w:tbl>` 一行一行平铺
 * （单元格之间用制表符，行与行用换行），`<w:sdt>`（内容控件）钻进 `<w:sdtContent>` 继续走。
 * 段落内部：`<w:t>` 拼文字、`<w:tab>` 制表、`<w:br>`/`<w:cr>` 换行；
 * 文本框（`<w:txbxContent>`，常见于「文本框/形状」排版的通知、模板）也收，否则那类文档会只剩标题。
 * 段落样式是 `Heading1..6`（或中文版 Word 的 `1`..`6`）时算章节标题。
 *
 * 明确不做（P0 的取舍）：图片丢弃、批注/脚注/页眉页脚不进正文、样式（字号颜色居中）不保留——
 * 正文最终走「统一排版」的阅读页。
 *
 * XML 复用 EPUB 那套加固过的解析器（关闭 DTD 与外部实体），
 * 而不是再开一个 XML 入口：多一个解析器就多一个 XXE 面。
 */
internal object DocxTextExtractor {

    private const val DOCUMENT_ENTRY = "word/document.xml"
    private const val CORE_ENTRY = "docProps/core.xml"

    private val HEADING_STYLE = Regex("^(?:heading|head|h)?[1-6]$")

    /** 段落里这些子树是噪声：域代码、修订删除的文字、批注锚点、脚注锚点。 */
    private val SKIP_ELEMENTS = setOf(
        "instrText",
        "delText",
        "commentReference",
        "footnoteReference",
        "endnoteReference",
        "pPr",
        "rPr",
    )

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

            fun emitParagraph(paragraph: Element) {
                val style = paragraph.childElement("pPr")
                    ?.childElement("pStyle")
                    ?.attribute("val")
                val content = paragraphText(paragraph).trim()
                if (content.isEmpty()) {
                    // 空段落在 Word 里是行距，不是空行；只保留一个换行，避免正文出现大段空白。
                    if (text.isNotEmpty() && text.last() != '\n') text.append('\n')
                    return
                }
                if (isHeading(style) && content.length <= MAX_HEADING_CHARS) {
                    chapters.add(DocumentChapter(title = content, charStart = text.length))
                }
                text.append(content).append('\n')
                if (text.length >= DocumentLimits.MAX_CHARS) truncated = true
            }

            fun emitTable(table: Element) {
                for (row in descendants(table, "tr")) {
                    val cells = children(row).filter { it.localName() == "tc" }.map { cell ->
                        val parts = children(cell).mapNotNull { child ->
                            when (child.localName()) {
                                "p" -> paragraphText(child).trim().takeIf { it.isNotEmpty() }
                                "tbl" -> null
                                "sdt" -> child.childElement("sdtContent")
                                    ?.let { paragraphText(it).trim() }
                                    ?.takeIf { it.isNotEmpty() }
                                else -> null
                            }
                        }
                        parts.joinToString(" ").trim()
                    }.filter { it.isNotEmpty() }
                    if (cells.isEmpty()) continue
                    text.append(cells.joinToString("\t")).append('\n')
                    if (text.length >= DocumentLimits.MAX_CHARS) {
                        truncated = true
                        return
                    }
                }
            }

            fun emitBlock(element: Element) {
                if (truncated) return
                when (element.localName()) {
                    "p" -> emitParagraph(element)
                    "tbl" -> emitTable(element)
                    "sdt" -> element.childElement("sdtContent")?.let(::emitBlock)
                    "sectPr" -> Unit
                    else -> children(element).forEach(::emitBlock)
                }
            }

            // root 是 Document；先拿到 document 根元素，再往下找 body。
            val documentElement: Element = root.documentElement
                ?: throw DocumentTextException(
                    DocumentTextException.Kind.CORRUPTED,
                    "DOCX 的 document.xml 没有根元素",
                )
            val body = children(documentElement).firstOrNull { it.localName() == "body" }
                ?: documentElement
            children(body).forEach(::emitBlock)

            val plain = text.toString().trimEnd()
            if (plain.isBlank()) {
                throw DocumentTextException(DocumentTextException.Kind.EMPTY, "DOCX 里没有可读文字")
            }
            DocumentText(
                title = title,
                author = author,
                text = plain,
                chapters = chapters.ifEmpty {
                    listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0))
                }.let(DocumentTextSupport::ensureStartsWithZero),
                truncated = truncated,
            )
        }
    }

    /** 段落里的可见文字：`<w:t>` 文本 + 制表 + 换行 + 文本框；跳过域代码等噪声。 */
    private fun paragraphText(paragraph: Element): String {
        val out = StringBuilder()
        fun walk(node: Node) {
            when (node.nodeType) {
                Node.TEXT_NODE -> out.append(node.nodeValue.orEmpty())
                Node.ELEMENT_NODE -> {
                    val element = node as Element
                    when (val name = element.localName()) {
                        "tab" -> out.append('\t')
                        "br", "cr" -> out.append('\n')
                        // 文本框/形状里的文字是独立段落，拼到同一行用空格隔开。
                        "txbxContent" -> {
                            val inner = children(element)
                                .filter { it.localName() == "p" }
                                .map { paragraphText(it).trim() }
                                .filter { it.isNotEmpty() }
                            if (inner.isNotEmpty()) {
                                out.append(' ').append(inner.joinToString(" ")).append(' ')
                            }
                        }

                        in SKIP_ELEMENTS -> Unit
                        else -> {
                            if (name.isEmpty()) return
                            val nodes = element.childNodes
                            for (index in 0 until nodes.length) walk(nodes.item(index))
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
        throw DocumentTextException(DocumentTextException.Kind.CORRUPTED, "DOCX 内的 XML 结构损坏：${error.cause?.message}", error)
    }

    /** `w:p` / `p` 两种写法都见过（DOM 是否带前缀取决于源文件），统一取冒号后半段。 */
    private fun Element.localName(): String = tagName.substringAfterLast(':')

    private fun children(element: Element): List<Element> {
        val nodes = element.childNodes
        val out = ArrayList<Element>(nodes.length)
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node is Element) out.add(node)
        }
        return out
    }

    /** 递归找某类子元素（表格的 `tr` 可能裹在 `w:sdt`/`w:customXml` 里）。 */
    private fun descendants(element: Element, name: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(node: Element) {
            for (child in children(node)) {
                if (child.localName() == name) out.add(child) else walk(child)
            }
        }
        walk(element)
        return out
    }

    /** 标题超过这个长度多半是误判（正文首行恰好用了标题样式）。 */
    private const val MAX_HEADING_CHARS = 80
}
