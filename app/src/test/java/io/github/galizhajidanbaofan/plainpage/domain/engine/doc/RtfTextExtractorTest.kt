package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * RTF 抽取器测试。
 *
 * 注意：RTF 里的非 ASCII 文字**必须**用 `\'hh` 或 `\uN` 转义，直接写 UTF-8 中文会被当成
 * 单字节代码页解析成乱码——所以这里的样本统一用 [escape] 把中文转成 `\uN?`。
 */
class RtfTextExtractorTest {

    private val dir: File = Files.createTempDirectory("rtf-extract").toFile()

    /** 把普通字符串转成 RTF 正文：转义 `\ { }`，非 ASCII 转 `\uN?`。 */
    private fun escape(text: String): String = buildString {
        for (char in text) {
            when {
                char == '\\' -> append("\\\\")
                char == '{' -> append("\\{")
                char == '}' -> append("\\}")
                char.code in 32..126 -> append(char)
                else -> append("\\u").append(char.code).append('?')
            }
        }
    }

    private fun write(name: String, body: String): File =
        File(dir, name).apply { writeText(body, Charsets.ISO_8859_1) }

    private fun rtf(body: String): File =
        write("book.rtf", "{\\rtf1\\ansi\\ansicpg1252\\deff0$body}")

    @Test
    fun `paragraphs and escaped braces become plain text`() {
        val file = rtf(escape("第一章 起") + "\\par " + escape("正文带 {大括号} 与 \\ 反斜杠。") + "\\par")

        val document = RtfTextExtractor.extract(file)

        assertTrue(document.text.contains("第一章 起"))
        assertTrue(document.text, document.text.contains("正文带 {大括号} 与 \\ 反斜杠。"))
    }

    @Test
    fun `font table stylesheet and picture are dropped`() {
        val file = rtf(
            "{\\fonttbl{\\f0 Arial;}{\\f1 SimSun;}}{\\colortbl;\\red255\\green0\\blue0;}"
                + "{\\stylesheet{\\s0 Normal;}}"
                + "{\\pict\\pngblip 89504e470d0a1a0a}"
                + "\\f0 " + escape("只有这句该留下。") + "\\par",
        )

        val text = RtfTextExtractor.extract(file).text

        assertEquals("只有这句该留下。", text)
    }

    @Test
    fun `title and author are read from the info group`() {
        val file = rtf(
            "{\\info{\\title " + escape("测试文档") + "}{\\author " + escape("某作者") + "}}"
                + "\\f0 " + escape("正文。") + "\\par",
        )

        val document = RtfTextExtractor.extract(file)

        assertEquals("测试文档", document.title)
        assertEquals("某作者", document.author)
        // 元信息不能混进正文。
        assertEquals("正文。", document.text)
    }

    @Test
    fun `unicode escapes skip their fallback characters`() {
        val file = rtf("\\f0 \\u20013?\\u25991?\\par")

        val text = RtfTextExtractor.extract(file).text

        assertTrue(text.contains("中文"))
        assertFalse(text.contains("?"))
    }

    @Test
    fun `hex escapes are decoded with the declared code page`() {
        // GBK：中=\D6\D0，文=\CE\C4
        val file = write("gbk.rtf", "{\\rtf1\\ansi\\ansicpg936\\f0 \\'d6\\'d0\\'ce\\'c4\\par}")

        val text = RtfTextExtractor.extract(file).text

        assertTrue(text.contains("中文"))
    }

    @Test
    fun `tab and cell become tabs`() {
        val file = rtf("\\f0 甲\\tab 乙\\cell 丙\\par".let { "\\f0 A\\tab B\\cell C\\par" })

        val text = RtfTextExtractor.extract(file).text

        assertTrue(text.contains("A\tB\tC"))
    }

    @Test
    fun `chapters are split from body text`() {
        val file = rtf(
            escape("第一章 起") + "\\par " + escape("第一段。") + "\\par "
                + escape("第二章 承") + "\\par " + escape("第二段。") + "\\par",
        )

        val document = RtfTextExtractor.extract(file)

        assertEquals(listOf("第一章 起", "第二章 承"), document.chapters.map { it.title })
        document.chapters.forEach { chapter ->
            assertTrue(document.text.startsWith(chapter.title, chapter.charStart))
        }
    }

    @Test
    fun `not an rtf file is reported as corrupted`() {
        val file = write("plain.rtf", "这不是 RTF")

        val error = runCatching { RtfTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.CORRUPTED, (error as DocumentTextException).kind)
    }

    @Test
    fun `document without text is reported as empty`() {
        val file = rtf("\\f0 \\par\\par")

        val error = runCatching { RtfTextExtractor.extract(file) }.exceptionOrNull()

        assertEquals(DocumentTextException.Kind.EMPTY, (error as DocumentTextException).kind)
    }
}
