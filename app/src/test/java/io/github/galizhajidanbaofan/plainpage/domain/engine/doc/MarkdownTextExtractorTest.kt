package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MarkdownTextExtractorTest {

    private val dir: File = Files.createTempDirectory("markdown-extract").toFile()

    private fun write(name: String, body: String): File =
        File(dir, name).apply { writeText(body) }

    @Test
    fun `headings become chapters and markers are stripped`() {
        val file = write(
            "book.md",
            """
            # 第一章 起

            这是**加粗**与*斜体*，还有 `行内代码`。

            ## 第一节

            - 列表项一
            - 列表项二

            > 引用的话。

            1. 有序项
            """.trimIndent(),
        )

        val document = MarkdownTextExtractor.extract(file)

        assertEquals(listOf("第一章 起", "第一节"), document.chapters.map { it.title })
        assertTrue(document.text.contains("这是加粗与斜体，还有 行内代码。"))
        assertTrue(document.text.contains("列表项一"))
        assertFalse(document.text.contains("**"))
        assertFalse(document.text.contains("- "))
        assertFalse(document.text.contains("> "))
        assertFalse(document.text.contains("1. "))
    }

    @Test
    fun `links keep text and images keep alt`() {
        val file = write(
            "links.md",
            "看图 ![插图说明](a.png)，访问 [简页](https://example.com) 或 <https://example.com/auto>。",
        )

        val text = MarkdownTextExtractor.extract(file).text

        assertTrue(text.contains("看图 插图说明"))
        assertTrue(text.contains("访问 简页"))
        assertTrue(text.contains("https://example.com/auto"))
        assertFalse(text.contains("](a.png)"))
    }

    @Test
    fun `fenced code keeps content but drops the fence`() {
        val file = write(
            "code.md",
            """
            # 代码

            ```kotlin
            fun main() = println("hi")
            ```
            """.trimIndent(),
        )

        val text = MarkdownTextExtractor.extract(file).text

        assertTrue(text.contains("""fun main() = println("hi")"""))
        assertFalse(text.contains("```"))
        // 围栏内的 # 不能被当成标题
        assertEquals(listOf("代码"), MarkdownTextExtractor.extract(file).chapters.map { it.title })
    }

    @Test
    fun `heading inside fence is not a chapter`() {
        val file = write("fence.md", "# 真标题\n\n```\n# 假标题\n```\n")

        val document = MarkdownTextExtractor.extract(file)

        assertEquals(listOf("真标题"), document.chapters.map { it.title })
        assertTrue(document.text.contains("# 假标题"))
    }

    @Test
    fun `gb18030 markdown is decoded`() {
        val file = File(dir, "gbk.md").apply {
            writeBytes("# 第一章\n\n中文正文，用 GB18030 保存。".toByteArray(charset("GB18030")))
        }

        val document = MarkdownTextExtractor.extract(file)

        assertEquals("第一章", document.chapters.single().title)
        assertTrue(document.text.contains("中文正文"))
        assertFalse(document.truncated)
    }

    @Test
    fun `empty markdown is reported as empty`() {
        val file = write("empty.md", "   \n\n  \n")

        val error = runCatching { MarkdownTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.EMPTY, (error as DocumentTextException).kind)
    }

    @Test
    fun `document without headings gets one fallback chapter`() {
        val file = write("plain.md", "没有标题的一段话。\n\n第二段。")

        val document = MarkdownTextExtractor.extract(file)

        assertEquals(1, document.chapters.size)
        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.single().title)
        assertEquals(0, document.chapters.single().charStart)
    }

    @Test
    fun `chapters start with zero offset when text precedes first heading`() {
        val file = write("preface.md", "前言正文。\n\n# 第一章\n\n正文。")

        val document = MarkdownTextExtractor.extract(file)

        assertEquals(DocumentLimits.FALLBACK_CHAPTER, document.chapters.first().title)
        assertEquals(0, document.chapters.first().charStart)
        assertEquals("第一章", document.chapters.last().title)
    }
}
