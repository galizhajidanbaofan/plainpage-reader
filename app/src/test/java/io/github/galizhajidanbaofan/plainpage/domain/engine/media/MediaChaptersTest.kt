package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class MediaChaptersTest {

    private fun tempFile(name: String): File {
        val dir = Files.createTempDirectory("media-chapters").toFile()
        return File(dir, name)
    }

    // ---- fakes -------------------------------------------------------------

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size + 8).array())
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    /** Nero `chpl`：version 1、100ns 单位、1 字节条目数。 */
    private fun chplPayload(chapters: List<Pair<Long, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(1, 0, 0, 0)) // version 1 + flags
        out.write(byteArrayOf(0, 0, 0, 0)) // 保留
        out.write(chapters.size)
        chapters.forEach { (startMs, title) ->
            val bytes = title.toByteArray(Charsets.UTF_8)
            out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(startMs * 10_000L).array())
            out.write(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun mp4With(chapters: List<Pair<Long, String>>): ByteArray =
        box("moov", box("udta", box("chpl", chplPayload(chapters))) + box("free", byteArrayOf(0)))

    private fun synchsafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    /** CHAP 里的 TIT2 子帧（只含子帧本身，时间字段由 mp3With 写）。 */
    private fun tit2Frame(title: String): ByteArray {
        val tit2 = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x03)) // UTF-8
            write(title.toByteArray(Charsets.UTF_8))
        }.toByteArray()
        val frame = ByteArrayOutputStream()
        frame.write("TIT2".toByteArray(Charsets.US_ASCII))
        frame.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(tit2.size).array())
        frame.write(byteArrayOf(0, 0))
        frame.write(tit2)
        return frame.toByteArray()
    }

    private fun mp3With(chapters: List<Pair<Long, String>>, major: Int = 3): ByteArray {
        val frames = ByteArrayOutputStream()
        chapters.forEachIndexed { index, (startMs, title) ->
            val body = ByteArrayOutputStream()
            body.write("ch$index".toByteArray(Charsets.US_ASCII))
            body.write(0)
            val startBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(startMs.toInt()).array()
            body.write(startBytes)
            body.write(startBytes) // end（随便给一个）
            body.write(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            body.write(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            body.write(tit2Frame(title))
            val payload = body.toByteArray()
            frames.write("CHAP".toByteArray(Charsets.US_ASCII))
            frames.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
            frames.write(byteArrayOf(0, 0))
            frames.write(payload)
        }
        val body = frames.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(major.toByte(), 0, 0))
        out.write(synchsafe(body.size))
        out.write(body)
        return out.toByteArray()
    }

    // ---- MP4 ---------------------------------------------------------------

    @Test
    fun `m4b 的 chpl 章节被读出`() {
        val file = tempFile("book.m4b")
        file.writeBytes(
            mp4With(listOf(0L to "第一章", 600_000L to "第二章", 1_800_000L to "第三章")),
        )

        val chapters = MediaChapters.read(file)
        assertEquals(listOf("第一章", "第二章", "第三章"), chapters.map { it.title })
        assertEquals(listOf(0L, 600_000L, 1_800_000L), chapters.map { it.startMs })
    }

    @Test
    fun `chpl 之前有 mdat 也能找到`() {
        val file = tempFile("big.m4a")
        // mdat 里塞垃圾，验证解析器按 size 跳过去而不是逐字节扫
        val mdat = box("mdat", ByteArray(4_096) { 0x41 })
        file.writeBytes(mdat + mp4With(listOf(0L to "开场", 120_000L to "继续")))
        assertEquals(2, MediaChapters.read(file).size)
    }

    @Test
    fun `章节不从 0 开始时整份丢弃`() {
        val file = tempFile("broken.m4b")
        file.writeBytes(mp4With(listOf(30_000L to "一", 60_000L to "二")))
        assertTrue(MediaChapters.read(file).isEmpty())
    }

    @Test
    fun `只有一个章节不显示目录`() {
        val file = tempFile("single.m4b")
        file.writeBytes(mp4With(listOf(0L to "全部")))
        assertTrue(MediaChapters.read(file).isEmpty())
    }

    // ---- MP3 ---------------------------------------------------------------

    @Test
    fun `mp3 的 CHAP 帧被读出`() {
        val file = tempFile("audiobook.mp3")
        file.writeBytes(mp3With(listOf(0L to "第一章", 240_000L to "第二章")))

        val chapters = MediaChapters.read(file)
        assertEquals(listOf("第一章", "第二章"), chapters.map { it.title })
        assertEquals(listOf(0L, 240_000L), chapters.map { it.startMs })
    }

    @Test
    fun `没有 ID3 或 CHAP 的 mp3 返回空`() {
        val noId3 = tempFile("plain.mp3")
        noId3.writeBytes(ByteArray(64) { 0x55 })
        assertTrue(MediaChapters.read(noId3).isEmpty())

        val id3NoChap = tempFile("tags.mp3")
        id3NoChap.writeBytes(mp3With(emptyList()))
        assertTrue(MediaChapters.read(id3NoChap).isEmpty())
    }

    // ---- 工具方法 -----------------------------------------------------------

    @Test
    fun `indexAt 定位当前章`() {
        val chapters = listOf(
            MediaChapter(0L, "一"),
            MediaChapter(600_000L, "二"),
            MediaChapter(1_800_000L, "三"),
        )
        assertEquals(0, MediaChapters.indexAt(chapters, 0L))
        assertEquals(0, MediaChapters.indexAt(chapters, 599_999L))
        assertEquals(1, MediaChapters.indexAt(chapters, 600_000L))
        assertEquals(2, MediaChapters.indexAt(chapters, 9_999_999L))
        assertEquals(-1, MediaChapters.indexAt(emptyList(), 1_000L))
    }

    @Test
    fun `文件不存在返回空`() {
        assertTrue(MediaChapters.read(File("no-such-file.m4b")).isEmpty())
    }
}
