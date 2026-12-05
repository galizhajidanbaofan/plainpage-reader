package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 测试用的最小 DOCX 生成器。
 *
 * 只写 WordprocessingML 里阅读器真正会读的部分（`word/document.xml` 的段落、样式、
 * `docProps/core.xml` 的标题作者），不追求能被 Word 打开——测试验的是抽取，不是 OOXML 合规性。
 */
internal object DocxFixtures {

    data class Paragraph(val style: String?, val text: String)

    fun build(
        file: File,
        paragraphs: List<Paragraph>,
        title: String? = null,
        author: String? = null,
        extraEntries: Map<String, String> = emptyMap(),
    ): File = buildBody(file, bodyXml(paragraphs), title, author, extraEntries)

    /** 直接给 body 里的 XML：表格、文本框、内容控件这些结构用它造。 */
    fun buildBody(
        file: File,
        body: String,
        title: String? = null,
        author: String? = null,
        extraEntries: Map<String, String> = emptyMap(),
    ): File {
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="xml" ContentType="application/xml"/>
                </Types>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml(body).toByteArray())
            zip.closeEntry()

            val metadata = listOfNotNull(
                title?.let { "<dc:title>${escape(it)}</dc:title>" },
                author?.let { "<dc:creator>${escape(it)}</dc:creator>" },
            )
            if (metadata.isNotEmpty()) {
                zip.putNextEntry(ZipEntry("docProps/core.xml"))
                // 根元素不带前缀：带未声明前缀的 cp:coreProperties 会让命名空间感知的解析器直接失败
                // （真实 Word 文件对 cp 和 dc 都有声明，这里刻意只声明 dc）。
                zip.write(
                    """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <coreProperties xmlns:dc="http://purl.org/dc/elements/1.1/">${metadata.joinToString("")}</coreProperties>
                    """.trimIndent().toByteArray(),
                )
                zip.closeEntry()
            }

            extraEntries.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    private fun documentXml(body: String): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""" + "\"")
        append(""" xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"><w:body>""")
        append(body)
        append("</w:body></w:document>")
    }

    fun bodyXml(paragraphs: List<Paragraph>): String = buildString {
        paragraphs.forEach { paragraph ->
            append("<w:p>")
            if (paragraph.style != null) {
                append("""<w:pPr><w:pStyle w:val="${paragraph.style}"/></w:pPr>""")
            }
            append("""<w:r><w:t xml:space="preserve">${escape(paragraph.text)}</w:t></w:r>""")
            append("</w:p>")
        }
    }

    /** 表格：每格一个段落，单元格文字用制表符拼、行用换行。 */
    fun table(vararg rows: List<String>): String = buildString {
        append("<w:tbl>")
        rows.forEach { cells ->
            append("<w:tr>")
            cells.forEach { cell ->
                append("<w:tc><w:p><w:r><w:t>")
                append(escape(cell))
                append("</w:t></w:r></w:p></w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    /** 一个装着文字的文本框（`w:drawing` → `wps:txbx` → `w:txbxContent`）。 */
    fun textBoxParagraph(text: String): String =
        """<w:p><w:r><w:drawing><wps:txbx><w:txbxContent>""" +
            """<w:p><w:r><w:t>${escape(text)}</w:t></w:r></w:p>""" +
            """</w:txbxContent></wps:txbx></w:drawing></w:r></w:p>"""

    /** 内容控件包裹的一段文字。 */
    fun sdtParagraph(text: String): String =
        """<w:sdt><w:sdtContent><w:p><w:r><w:t>${escape(text)}</w:t></w:r></w:p></w:sdtContent></w:sdt>"""

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    /** 一个两章、带标题作者的标准样本。 */
    fun standard(file: File): File = build(
        file = file,
        title = "测试文档",
        author = "某作者",
        paragraphs = listOf(
            Paragraph(style = "Heading1", text = "第一章 起"),
            Paragraph(style = null, text = "第一段正文，带一个 & 和 <尖括号>。"),
            Paragraph(style = null, text = ""),
            Paragraph(style = null, text = "第二段正文。"),
            Paragraph(style = "Heading2", text = "第二章 承"),
            Paragraph(style = null, text = "第三章之前的最后一段。"),
        ),
    )
}
