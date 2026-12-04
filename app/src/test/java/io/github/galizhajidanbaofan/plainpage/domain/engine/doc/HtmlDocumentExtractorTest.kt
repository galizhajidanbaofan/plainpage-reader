package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HtmlDocumentExtractorTest {

    private val dir: File = Files.createTempDirectory("html-extract").toFile()

    private fun write(name: String, body: String): File =
        File(dir, name).apply { writeText(body) }

    @Test
    fun `title comes from head and headings split chapters`() {
        val file = write(
            "book.html",
            """
            <!doctype html>
            <html><head><title>测试网页</title>
            <style>body { color: red }</style>
            <script>console.log('不该出现')</script>
            </head>
            <body>
            <h1>第一章 起</h1>
            <p>第一段正文。</p>
            <h2>第一节</h2>
            <p>第二段正文。</p>
            </body></html>
            """.trimIndent(),
        )

        val document = HtmlDocumentExtractor.extract(file)

        assertEquals("测试网页", document.title)
        assertEquals(listOf("第一章 起", "第一节"), document.chapters.map { it.title })
        assertTrue(document.text.contains("第一段正文。"))
        assertTrue(document.text.contains("第二段正文。"))
        assertFalse(document.text.contains("console.log"))
        assertFalse(document.text.contains("color: red"))
        assertFalse(document.text.contains("<h1>"))
    }

    @Test
    fun `entities are decoded`() {
        val file = write("entities.html", "<html><body><h1>章</h1><p>A &amp; B &lt;C&gt; &#39;D&#39;</p></body></html>")

        val text = HtmlDocumentExtractor.extract(file).text

        assertTrue(text.contains("A & B <C> 'D'"))
    }

    @Test
    fun `short nav text before first heading is dropped`() {
        val file = write(
            "nav.html",
            "<html><body><nav>目录 上一页 下一页</nav><h1>第一章</h1><p>正文。</p></body></html>",
        )

        val document = HtmlDocumentExtractor.extract(file)

        assertEquals(listOf("第一章"), document.chapters.map { it.title })
        assertFalse(document.text.contains("上一页"))
    }

    @Test
    fun `html without headings gets one fallback chapter`() {
        val file = write("plain.html", "<html><body><p>只有正文，没有标题。</p></body></html>")

        val document = HtmlDocumentExtractor.extract(file)

        assertEquals(1, document.chapters.size)
        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.single().title)
        assertEquals(0, document.chapters.single().charStart)
    }

    @Test
    fun `gb18030 html is decoded`() {
        val file = File(dir, "gbk.html").apply {
            writeBytes("<html><body><h1>第一章</h1><p>中文正文。</p></body></html>".toByteArray(charset("GB18030")))
        }

        val document = HtmlDocumentExtractor.extract(file)

        assertEquals("第一章", document.chapters.single().title)
        assertTrue(document.text.contains("中文正文"))
    }

    @Test
    fun `empty html is reported as empty`() {
        val file = write("empty.html", "<html><body><script>var a = 1</script></body></html>")

        val error = runCatching { HtmlDocumentExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.EMPTY, (error as DocumentTextException).kind)
    }

    @Test
    fun `chapters start at zero when preface is long enough`() {
        val file = write(
            "preface.html",
            "<html><body><p>${"前言".repeat(60)}</p><h1>第一章</h1><p>正文。</p></body></html>",
        )

        val document = HtmlDocumentExtractor.extract(file)

        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.first().title)
        assertEquals(0, document.chapters.first().charStart)
        assertEquals("第一章", document.chapters.last().title)
    }
}
