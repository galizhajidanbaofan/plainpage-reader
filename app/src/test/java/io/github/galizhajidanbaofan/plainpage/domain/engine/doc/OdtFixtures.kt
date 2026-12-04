package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 现场造最小 ODT：`content.xml` 只放需要被测的那几种块，`meta.xml` 放标题/作者。
 *
 * 真实的 Writer 文件还会带 `styles.xml`、`settings.xml`、`META-INF/manifest.xml`，
 * 但抽取器只读 `content.xml` 与 `meta.xml`，多余的条目不影响被测行为。
 */
internal object OdtFixtures {

    private const val CONTENT_HEAD = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content
    xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
    xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
    office:version="1.2">
  <office:body>
    <office:text>
"""

    private const val CONTENT_TAIL = """
    </office:text>
  </office:body>
</office:document-content>
"""

    fun build(
        file: File,
        body: String,
        title: String? = null,
        author: String? = null,
        includeContent: Boolean = true,
    ): File {
        ZipOutputStream(file.outputStream()).use { zip ->
            if (includeContent) {
                zip.putNextEntry(ZipEntry("mimetype"))
                zip.write("application/vnd.oasis.opendocument.text".toByteArray())
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("content.xml"))
                zip.write((CONTENT_HEAD + body + CONTENT_TAIL).toByteArray())
                zip.closeEntry()
            }
            if (title != null || author != null) {
                zip.putNextEntry(ZipEntry("meta.xml"))
                zip.write(metaXml(title, author).toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    /** 两章 + 段首空格 + 制表符 + 软换行，覆盖块级与行内标记。 */
    fun standard(file: File): File = build(
        file = file,
        title = "测试文档",
        author = "某作者",
        body = """
      <text:h text:outline-level="1">第一章 起</text:h>
      <text:p>第一段正文，<text:s text:c="3"/>三个空格后接<text:span>行内</text:span>文字。</text:p>
      <text:p>制表<text:tab/>分隔<text:line-break/>软换行</text:p>
      <text:h text:outline-level="1">第二章 承</text:h>
      <text:p>第二段正文。</text:p>
""",
    )

    private fun metaXml(title: String?, author: String?): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<office:document-meta\n")
        append("    xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\"\n")
        append("    xmlns:dc=\"http://purl.org/dc/elements/1.1/\"\n")
        append("    office:version=\"1.2\">\n")
        append("  <office:meta>\n")
        title?.let { append("    <dc:title>").append(it).append("</dc:title>\n") }
        author?.let { append("    <dc:creator>").append(it).append("</dc:creator>\n") }
        append("  </office:meta>\n")
        append("</office:document-meta>\n")
    }
}
