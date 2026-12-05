package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxTextExtractorTest {

    private val dir: File = Files.createTempDirectory("docx-extract").toFile()

    @Test
    fun `paragraphs become lines and headings become chapters`() {
        val file = DocxFixtures.standard(File(dir, "standard.docx"))

        val document = DocxTextExtractor.extract(file)

        assertEquals("测试文档", document.title)
        assertEquals("某作者", document.author)
        assertTrue(document.text.startsWith("第一章 起"))
        assertTrue(document.text.contains("第一段正文，带一个 & 和 <尖括号>。"))
        assertEquals(listOf("第一章 起", "第二章 承"), document.chapters.map { it.title })
        // 章节起点必须指向正文里那行标题的真实下标，否则目录跳转会错位。
        document.chapters.forEach { chapter ->
            assertTrue(document.text.startsWith(chapter.title, chapter.charStart))
        }
        assertTrue(document.chapters[0].charStart < document.chapters[1].charStart)
        assertFalse(document.truncated)
    }

    @Test
    fun `table cells are flattened row by row`() {
        val body = DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "报名表"))) +
            DocxFixtures.table(listOf("姓名", "张三"), listOf("学号", "2026001")) +
            DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "以上信息确认无误。")))
        val file = DocxFixtures.buildBody(File(dir, "table.docx"), body)

        val document = DocxTextExtractor.extract(file)

        assertTrue(document.text.contains("姓名\t张三"))
        assertTrue(document.text.contains("学号\t2026001"))
        assertTrue(document.text.contains("以上信息确认无误。"))
    }

    @Test
    fun `text box content is kept`() {
        val body = DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "通知"))) +
            DocxFixtures.textBoxParagraph("请于本周五前提交纸质版") +
            DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "教学办公室")))
        val file = DocxFixtures.buildBody(File(dir, "textbox.docx"), body)

        val document = DocxTextExtractor.extract(file)

        assertTrue(document.text.contains("请于本周五前提交纸质版"))
        assertTrue(document.text.contains("教学办公室"))
    }

    @Test
    fun `content control paragraphs are kept`() {
        val body = DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "表头"))) +
            DocxFixtures.sdtParagraph("控件里的正文") +
            DocxFixtures.bodyXml(listOf(DocxFixtures.Paragraph(null, "表尾")))
        val file = DocxFixtures.buildBody(File(dir, "sdt.docx"), body)

        val document = DocxTextExtractor.extract(file)

        assertTrue(document.text.contains("控件里的正文"))
        assertTrue(document.text.contains("表尾"))
    }

    @Test
    fun `missing document xml is reported as corrupted`() {
        val file = File(dir, "no-document.docx")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write("<Types/>".toByteArray())
            zip.closeEntry()
        }

        val error = runCatching { DocxTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.CORRUPTED, (error as DocumentTextException).kind)
    }

    @Test
    fun `not a zip is reported as corrupted`() {
        val file = File(dir, "plain.docx").apply { writeText("这不是一个 ZIP") }

        val error = runCatching { DocxTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.CORRUPTED, (error as DocumentTextException).kind)
    }

    @Test
    fun `document without text is reported as empty`() {
        val file = DocxFixtures.build(
            file = File(dir, "empty.docx"),
            paragraphs = listOf(
                DocxFixtures.Paragraph(style = null, text = ""),
                DocxFixtures.Paragraph(style = null, text = "   "),
            ),
        )

        val error = runCatching { DocxTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.EMPTY, (error as DocumentTextException).kind)
    }

    @Test
    fun `no heading styles still yields one fallback chapter`() {
        val file = DocxFixtures.build(
            file = File(dir, "no-heading.docx"),
            paragraphs = listOf(
                DocxFixtures.Paragraph(style = null, text = "只有正文，没有标题样式。"),
                DocxFixtures.Paragraph(style = null, text = "再来一段。"),
            ),
        )

        val document = DocxTextExtractor.extract(file)

        assertEquals(1, document.chapters.size)
        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.single().title)
        assertEquals(0, document.chapters.single().charStart)
    }

    @Test
    fun `numeric heading style from chinese word is recognised`() {
        val file = DocxFixtures.build(
            file = File(dir, "numeric.docx"),
            paragraphs = listOf(
                DocxFixtures.Paragraph(style = "1", text = "第一章"),
                DocxFixtures.Paragraph(style = null, text = "正文。"),
            ),
        )

        val document = DocxTextExtractor.extract(file)

        assertEquals("第一章", document.chapters.first().title)
    }

    @Test
    fun `overlong heading styled paragraph is not treated as chapter`() {
        val file = DocxFixtures.build(
            file = File(dir, "long-heading.docx"),
            paragraphs = listOf(
                DocxFixtures.Paragraph(style = "Heading1", text = "字".repeat(200)),
                DocxFixtures.Paragraph(style = null, text = "正文。"),
            ),
        )

        val document = DocxTextExtractor.extract(file)

        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.single().title)
    }

    @Test
    fun `chapters list always starts at offset zero`() {
        val file = DocxFixtures.build(
            file = File(dir, "preface.docx"),
            paragraphs = listOf(
                DocxFixtures.Paragraph(style = null, text = "序言正文。"),
                DocxFixtures.Paragraph(style = "Heading1", text = "第一章"),
                DocxFixtures.Paragraph(style = null, text = "正文。"),
            ),
        )

        val document = DocxTextExtractor.extract(file)

        assertEquals(0, document.chapters.first().charStart)
        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.first().title)
        assertEquals("第一章", document.chapters.last().title)
    }
}
