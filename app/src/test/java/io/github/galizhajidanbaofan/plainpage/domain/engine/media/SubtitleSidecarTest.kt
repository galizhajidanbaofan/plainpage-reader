package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SubtitleSidecarTest {

    private fun tempDir(): File = Files.createTempDirectory("subtitle-sidecar").toFile()

    private fun touch(dir: File, name: String): File =
        File(dir, name).apply {
            writeText("1\n00:00:01,000 --> 00:00:02,000\n测试\n")
        }

    @Test
    fun `同名字幕被找到并带对 MIME`() {
        val dir = tempDir()
        val media = touch(dir, "片子.mp4")
        touch(dir, "片子.srt")

        val found = SubtitleSidecar.findFor(media)
        assertEquals(1, found.size)
        assertEquals("片子.srt", found.first().file.name)
        assertEquals("application/x-subrip", found.first().mimeType)
        assertEquals("", found.first().language)
    }

    @Test
    fun `语言后缀被识别成小写标签`() {
        val dir = tempDir()
        val media = touch(dir, "movie.mkv")
        touch(dir, "movie.zh_CN.ass")

        val found = SubtitleSidecar.findFor(media).single()
        assertEquals("text/x-ssa", found.mimeType)
        assertEquals("zh-cn", found.language)
    }

    @Test
    fun `无语言后缀的排在前面`() {
        val dir = tempDir()
        val media = touch(dir, "movie.mp4")
        touch(dir, "movie.en.vtt")
        touch(dir, "movie.srt")

        val names = SubtitleSidecar.findFor(media).map { it.file.name }
        assertEquals(listOf("movie.srt", "movie.en.vtt"), names)
    }

    @Test
    fun `不相关文件与不支持的扩展名被忽略`() {
        val dir = tempDir()
        val media = touch(dir, "movie.mp4")
        touch(dir, "other.srt")
        touch(dir, "movie.txt")
        touch(dir, "movie.spoiler.srt")

        assertTrue(SubtitleSidecar.findFor(media).isEmpty())
    }

    @Test
    fun `大小写混写也能认`() {
        val dir = tempDir()
        val media = touch(dir, "Movie.MP4")
        touch(dir, "MOVIE.SRT")

        val found = SubtitleSidecar.findFor(media).single()
        assertEquals("MOVIE.SRT", found.file.name)
    }

    @Test
    fun `四种扩展名各自映射到对应 MIME`() {
        val dir = tempDir()
        val media = touch(dir, "clip.mkv")
        touch(dir, "clip.srt")
        touch(dir, "clip.vtt")
        touch(dir, "clip.ass")
        touch(dir, "clip.ssa")

        val byName = SubtitleSidecar.findFor(media).associate { it.file.name to it.mimeType }
        assertEquals("application/x-subrip", byName["clip.srt"])
        assertEquals("text/vtt", byName["clip.vtt"])
        assertEquals("text/x-ssa", byName["clip.ass"])
        assertEquals("text/x-ssa", byName["clip.ssa"])
    }

    @Test
    fun `没有父目录时不崩`() {
        assertTrue(SubtitleSidecar.findFor(File("no-such-dir/movie.mp4")).isEmpty())
    }
}
