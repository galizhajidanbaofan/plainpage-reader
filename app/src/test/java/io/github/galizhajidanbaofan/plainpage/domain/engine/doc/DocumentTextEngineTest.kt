package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 引擎层：验证三种文档格式走的是同一条"字符窗口 + 章节偏移"的阅读链路。
 *
 * 项目没有 kotlinx-coroutines-test 依赖，统一用 `runBlocking`。
 */
class DocumentTextEngineTest {

    private val dir: File = Files.createTempDirectory("doc-engine").toFile()

    private fun book(file: File, format: BookFormat, location: ReadingLocation? = null) = Book(
        id = 1L,
        title = "测试书",
        format = format,
        localPath = file.absolutePath,
        sourceUri = "content://test/${file.name}",
        importedAt = 0L,
        readingLocation = location,
    )

    private fun markdown(name: String = "book.md", body: String): File =
        File(dir, name).apply { writeText(body) }

    @Test
    fun `markdown opens with chapters and text window`() = runBlocking {
        val file = markdown(body = "# 第一章\n\n第一段。\n\n# 第二章\n\n第二段。")
        val engine = DocumentTextEngine()

        val metadata = engine.open(book(file, BookFormat.MARKDOWN))

        assertEquals("测试书", metadata.title)
        assertTrue(engine.charCount > 0)
        assertTrue(engine.readText(0, 8).startsWith("# 第一章") || engine.readText(0, 8).startsWith("第一章"))

        val outline = engine.loadOutline()
        assertEquals(listOf("第一章", "第二章"), outline.map { it.title })
        assertEquals(0, (outline.first().location as ReadingLocation.Txt).charOffset)

        engine.close()
    }

    @Test
    fun `docx opens and exposes headings as outline`() = runBlocking {
        val file = DocxFixtures.standard(File(dir, "book.docx"))
        val engine = DocumentTextEngine()

        val metadata = engine.open(book(file, BookFormat.DOCX))

        assertEquals("测试文档", metadata.title)
        assertEquals("某作者", metadata.author)
        assertEquals(listOf("第一章 起", "第二章 承"), engine.loadOutline().map { it.title })
        assertTrue(engine.readText(0, 5).startsWith("第一章"))

        engine.close()
    }

    @Test
    fun `position of offset maps to chapter and fraction`() = runBlocking {
        val file = markdown(body = "# 第一章\n\n${"正".repeat(50)}\n\n# 第二章\n\n尾。")
        val engine = DocumentTextEngine()
        engine.open(book(file, BookFormat.MARKDOWN))

        val secondChapterStart = engine.loadOutline()[1].location as ReadingLocation.Txt
        val position = engine.positionOf(secondChapterStart.charOffset + 3)

        assertTrue(position != null)
        assertEquals(1, (position as ReadingLocation.Txt).chapterIndex)
        assertTrue(position.fraction > 0f && position.fraction < 1f)

        engine.close()
    }

    @Test
    fun `restore progress clamps saved offset`() = runBlocking {
        val file = markdown(body = "# 第一章\n\n正文。")
        val saved = ReadingLocation.Txt(charOffset = 9_999, chapterIndex = 99, fraction = 2f)
        val engine = DocumentTextEngine()

        engine.open(book(file, BookFormat.MARKDOWN, saved))
        val restored = engine.restoreProgress() as ReadingLocation.Txt

        assertTrue(restored.charOffset <= engine.charCount - 1)
        assertEquals(0, restored.chapterIndex)
        assertEquals(1f, restored.fraction)

        engine.close()
    }

    @Test
    fun `save progress goes through the sink`() = runBlocking {
        var savedLocation: ReadingLocation? = null
        var savedFraction = -1f
        val sink: suspend (ReadingLocation, Float) -> Unit = { location, fraction ->
            savedLocation = location
            savedFraction = fraction
        }
        val engine = DocumentTextEngine(progressSink = sink)
        engine.open(book(markdown(body = "正文。"), BookFormat.MARKDOWN))

        engine.saveProgress(ReadingLocation.Txt(charOffset = 1, chapterIndex = 0, fraction = 0.5f), 0.5f)

        assertEquals(1, (savedLocation as ReadingLocation.Txt).charOffset)
        assertEquals(0.5f, savedFraction)

        engine.close()
    }

    @Test
    fun `missing file is reported as file missing`() = runBlocking {
        val engine = DocumentTextEngine()

        val error = runCatching { engine.open(book(File(dir, "nope.md"), BookFormat.MARKDOWN)) }.exceptionOrNull()

        assertEquals(ReaderException.Reason.FILE_MISSING, (error as ReaderException).reason)
    }

    @Test
    fun `empty document maps to empty content`() = runBlocking {
        val engine = DocumentTextEngine()

        val error = runCatching { engine.open(book(markdown(name = "empty.md", body = " "), BookFormat.MARKDOWN)) }
            .exceptionOrNull()

        assertEquals(ReaderException.Reason.EMPTY_CONTENT, (error as ReaderException).reason)
    }

    @Test
    fun `corrupted docx maps to corrupted`() = runBlocking {
        val file = File(dir, "broken.docx").apply { writeText("not a zip") }
        val engine = DocumentTextEngine()

        val error = runCatching { engine.open(book(file, BookFormat.DOCX)) }.exceptionOrNull()

        assertEquals(ReaderException.Reason.CORRUPTED, (error as ReaderException).reason)
    }

    @Test
    fun `closed engine exposes no content`() = runBlocking {
        val engine = DocumentTextEngine()
        engine.open(book(markdown(body = "正文。"), BookFormat.MARKDOWN))

        engine.close()

        assertEquals(0, engine.charCount)
        assertNull(engine.positionOf(0))
        assertEquals("", engine.readText(0, 10))
    }
}
