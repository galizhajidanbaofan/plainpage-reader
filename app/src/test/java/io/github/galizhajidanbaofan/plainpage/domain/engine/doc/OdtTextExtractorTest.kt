package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OdtTextExtractorTest {

    private val dir: File = Files.createTempDirectory("odt-extract").toFile()

    @Test
    fun `headings become chapters and paragraphs become lines`() {
        val file = OdtFixtures.standard(File(dir, "standard.odt"))

        val document = OdtTextExtractor.extract(file)

        assertEquals("测试文档", document.title)
        assertEquals("某作者", document.author)
        assertTrue(document.text.startsWith("第一章 起"))
        assertEquals(listOf("第一章 起", "第二章 承"), document.chapters.map { it.title })
        // 章节起点要落在正文里那行标题上，否则目录跳转会错位。
        document.chapters.forEach { chapter ->
            assertTrue(document.text.startsWith(chapter.title, chapter.charStart))
        }
        assertFalse(document.truncated)
    }

    @Test
    fun `repeated spaces tab and line break are restored`() {
        val file = OdtFixtures.standard(File(dir, "marks.odt"))

        val text = OdtTextExtractor.extract(file).text

        assertTrue(text.contains("第一段正文，   三个空格后接行内文字。"))
        assertTrue(text.contains("制表\t分隔"))
        assertTrue(text.contains("分隔\n软换行"))
    }

    @Test
    fun `table rows are flattened with tab separated cells`() {
        val file = OdtFixtures.build(
            file = File(dir, "table.odt"),
            body = """
      <text:p>表前说明</text:p>
      <table:table table:name="T1">
        <table:table-column table:number-columns-repeated="2"/>
        <table:table-row>
          <table:table-cell><text:p>单元格 A</text:p></table:table-cell>
          <table:table-cell><text:p>单元格 B</text:p></table:table-cell>
        </table:table-row>
        <table:table-row>
          <table:table-cell><text:p>1</text:p></table:table-cell>
          <table:table-cell><text:p>2</text:p></table:table-cell>
        </table:table-row>
      </table:table>
""",
        )

        val text = OdtTextExtractor.extract(file).text

        assertTrue(text.contains("单元格 A\t单元格 B"))
        assertTrue(text.contains("\n1\t2"))
    }

    @Test
    fun `footnotes and annotations are dropped`() {
        val file = OdtFixtures.build(
            file = File(dir, "notes.odt"),
            body = """
      <text:p>正文里有一处脚注<text:note text:id="n1"><text:note-body><text:p>脚注内容</text:p></text:note-body></text:note>。</text:p>
      <text:p>还有批注<office:annotation><text:p>批注内容</text:p></office:annotation>。</text:p>
""",
        )

        val text = OdtTextExtractor.extract(file).text

        assertTrue(text.contains("正文里有一处脚注。"))
        assertFalse(text.contains("脚注内容"))
        assertFalse(text.contains("批注内容"))
    }

    @Test
    fun `missing content xml is reported as corrupted`() {
        val file = OdtFixtures.build(File(dir, "no-content.odt"), body = "", includeContent = false)

        val error = runCatching { OdtTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.CORRUPTED, (error as DocumentTextException).kind)
    }

    @Test
    fun `not a zip is reported as corrupted`() {
        val file = File(dir, "plain.odt").apply { writeText("这不是一个 ZIP") }

        val error = runCatching { OdtTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.CORRUPTED, (error as DocumentTextException).kind)
    }

    @Test
    fun `document without readable text is reported as empty`() {
        val file = File(dir, "empty.odt")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("content.xml"))
            zip.write(
                """
<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
  <office:body><office:text><text:p>   </text:p></office:text></office:body>
</office:document-content>
""".trimIndent().toByteArray(),
            )
            zip.closeEntry()
        }

        val error = runCatching { OdtTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.EMPTY, (error as DocumentTextException).kind)
    }

    @Test
    fun `chapters without any heading fall back to a single chapter`() {
        val file = OdtFixtures.build(
            file = File(dir, "no-heading.odt"),
            body = "<text:p>只有正文，没有标题样式。</text:p>",
        )

        val document = OdtTextExtractor.extract(file)

        assertEquals(listOf(DocumentLimits.FALLBACK_CHAPTER), document.chapters.map { it.title })
        assertEquals(0, document.chapters.single().charStart)
    }
}
