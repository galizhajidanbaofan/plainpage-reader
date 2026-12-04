package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.EpubFormatException
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.EpubXml
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.attribute
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.elements
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.childElement
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * ODT（OpenDocument Text）→ 纯文本。
 *
 * ODT 就是个 ZIP：正文在 `content.xml` 的 `office:body/office:text` 下，
 * 元信息在 `meta.xml` 的 `office:meta` 下（`dc:title` / `dc:creator`）。
 *
 * 结构映射刻意保守：
 * - `text:h` 当章节标题（这是 ODT 唯一可靠的层级信息，`text:outline-level` 只是层级数）；
 * - `text:p` 一段一行；
 * - 列表按条目逐行；表格按单元格用制表符拼接、一行一条；
 * - `text:s`（连续空格）、`text:tab`、`text:line-break` 按语义还原；
 * - 脚注/批注、图片、文本框丢弃，样式（字号颜色）不保留——与 DOCX 同样的取舍。
 *
 * 复用 EPUB 那套加固过的 XML 解析器（关 DTD、关外部实体），不新开解析入口。
 */
internal object OdtTextExtractor {

    private const val CONTENT_ENTRY = "content.xml"
    private const val META_ENTRY = "meta.xml"

    /** 标题超过这个长度多半是正文误用了标题样式。 */
    private const val MAX_HEADING_CHARS = 80

    /** 这些块的子节点是正文块，需要递归进去（分节、清单、表格之外还有 div 式容器）。 */
    private val CONTAINER_TAGS = setOf("section", "text", "body", "list", "list-item", "table", "table-row")

    fun extract(file: File): DocumentText {
        val archive = try {
            ZipFile(file)
        } catch (error: Exception) {
            throw DocumentTextException(
                DocumentTextException.Kind.CORRUPTED,
                "ODT 打不开（不是有效的 ZIP）",
                error,
            )
        }
        return archive.use { zip ->
            val entry = zip.getEntry(CONTENT_ENTRY)
                ?: throw DocumentTextException(
                    DocumentTextException.Kind.CORRUPTED,
                    "ODT 里找不到 $CONTENT_ENTRY",
                )
            if (entry.size > DocumentLimits.MAX_XML_BYTES) {
                throw DocumentTextException(DocumentTextException.Kind.TOO_LARGE, "ODT 正文过大")
            }
            val root = parseXml(readEntry(zip, entry))
            val body = root.elements("text").firstOrNull()
                ?: throw DocumentTextException(
                    DocumentTextException.Kind.CORRUPTED,
                    "ODT 的 content.xml 里没有 office:text",
                )

            val text = StringBuilder()
            val chapters = ArrayList<DocumentChapter>()
            var truncated = false

            fun emitParagraph(content: String, heading: Boolean) {
                val trimmed = content.trim()
                if (trimmed.isEmpty()) {
                    if (text.isNotEmpty() && text.last() != '\n') text.append('\n')
                    return
                }
                if (heading && trimmed.length <= MAX_HEADING_CHARS) {
                    chapters.add(DocumentChapter(title = trimmed, charStart = text.length))
                }
                text.append(trimmed).append('\n')
                if (text.length >= DocumentLimits.MAX_CHARS) truncated = true
            }

            fun walkBlock(element: Element) {
                if (truncated) return
                when (element.tagName.substringAfter(':')) {
                    "p" -> emitParagraph(blockText(element), heading = false)
                    "h" -> emitParagraph(blockText(element), heading = true)
                    "table" -> forEachRow(element) { cells ->
                        emitParagraph(cells.joinToString("\t"), heading = false)
                    }
                    else -> forEachChildElement(element) { child ->
                        if (child.tagName.substringAfter(':') in CONTAINER_TAGS) walkBlock(child)
                        else walkBlock(child)
                    }
                }
            }

            if (!truncated) forEachChildElement(body) { walkBlock(it) }

            val content = text.toString().trimEnd()
            if (content.isBlank()) {
                throw DocumentTextException(DocumentTextException.Kind.EMPTY, "ODT 里没有可读文字")
            }
            DocumentText(
                title = metaValue(zip, "title"),
                author = metaValue(zip, "creator"),
                text = content,
                chapters = DocumentTextSupport.ensureStartsWithZero(chapters),
                truncated = truncated,
            )
        }
    }

    /** 段落/标题里的可见文字；`text:s` 的重复空格按 `text:c` 展开。 */
    private fun blockText(element: Element): String {
        val out = StringBuilder()
        fun walk(node: Node) {
            when (node.nodeType) {
                Node.TEXT_NODE -> out.append(node.nodeValue.orEmpty())
                Node.ELEMENT_NODE -> {
                    val child = node as Element
                    when (child.tagName.substringAfter(':')) {
                        "s" -> {
                            val count = child.attribute("c")?.toIntOrNull() ?: 1
                            repeat(count.coerceIn(1, 64)) { out.append(' ') }
                        }
                        "tab" -> out.append('\t')
                        "line-break" -> out.append('\n')
                        // 脚注与批注的正文不属于正文流，丢掉；它们在页面里是旁注。
                        "note", "annotation" -> Unit
                        else -> forEachChildNode(child) { walk(it) }
                    }
                }
            }
        }
        walk(element)
        return out.toString()
    }

    /** 表格逐行取单元格文字；跨行跨列的复杂表格只按"一格一值"平铺。 */
    private fun forEachRow(table: Element, action: (List<String>) -> Unit) {
        rowsOf(table).forEach { row ->
            val cells = ArrayList<String>()
            forEachChildElement(row) { cell ->
                if (cell.tagName.substringAfter(':') == "table-cell") {
                    cells.add(blockText(cell).trim().replace('\n', ' '))
                }
            }
            if (cells.isNotEmpty()) action(cells)
        }
    }


    /** `Element` 上没有命名空间查询的便捷封装，这里自己走一遍直接子元素。 */
    private fun rowsOf(table: Element): List<Element> {
        val rows = ArrayList<Element>()
        fun walk(element: Element, depth: Int) {
            forEachChildElement(element) { child ->
                when (child.tagName.substringAfter(':')) {
                    "table-row" -> rows.add(child)
                    // 表格可能被 table-header-rows / table-rows 包一层，往里走一层就够。
                    "table-header-rows", "table-rows", "table-row-group" -> if (depth < 2) walk(child, depth + 1)
                }
            }
        }
        walk(table, 0)
        return rows
    }

    private fun metaValue(archive: ZipFile, tag: String): String? {
        val entry = archive.getEntry(META_ENTRY) ?: return null
        val root = runCatching { parseXml(readEntry(archive, entry)) }.getOrNull() ?: return null
        return root.elements(tag).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun forEachChildElement(element: Element, action: (Element) -> Unit) {
        val children = element.childNodes
        for (index in 0 until children.length) {
            (children.item(index) as? Element)?.let(action)
        }
    }

    private fun forEachChildNode(element: Element, action: (Node) -> Unit) {
        val children = element.childNodes
        for (index in 0 until children.length) action(children.item(index))
    }

    private fun readEntry(archive: ZipFile, entry: ZipEntry): ByteArray =
        archive.getInputStream(entry).use { it.readBytes() }

    @Suppress("TooGenericExceptionCaught")
    private fun parseXml(bytes: ByteArray) = try {
        EpubXml.parse(bytes)
    } catch (error: EpubFormatException) {
        throw DocumentTextException(
            DocumentTextException.Kind.CORRUPTED,
            "ODT 内的 XML 结构损坏",
            error,
        )
    }
}
