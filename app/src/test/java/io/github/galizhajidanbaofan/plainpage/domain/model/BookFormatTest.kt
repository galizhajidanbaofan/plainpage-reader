package io.github.galizhajidanbaofan.plainpage.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookFormatTest {

    @Test
    fun `recognises supported extensions regardless of case`() {
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("三体.epub"))
        assertEquals(BookFormat.TXT, BookFormat.fromFileName("NOTES.TXT"))
        assertEquals(BookFormat.PDF, BookFormat.fromFileName("paper.Pdf"))
    }

    @Test
    fun `keeps dots inside the name`() {
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("v1.2.final.epub"))
    }

    @Test
    fun `rejects unknown or missing extension`() {
        assertNull(BookFormat.fromFileName("book.mobi"))
        assertNull(BookFormat.fromFileName("book"))
        assertNull(BookFormat.fromFileName(""))
        assertNull(BookFormat.fromFileName("archive.tar.gz"))
    }

    @Test
    fun `media formats carry a kind and non-media formats do not`() {
        assertEquals(MediaKind.AUDIO, BookFormat.MP3.mediaKind)
        assertEquals(MediaKind.AUDIO, BookFormat.M4A.mediaKind)
        assertEquals(MediaKind.AUDIO, BookFormat.FLAC.mediaKind)
        assertEquals(MediaKind.AUDIO, BookFormat.OGG.mediaKind)
        assertEquals(MediaKind.AUDIO, BookFormat.WAV.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.MP4.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.WEBM.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.MKV.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.MOV.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.TS.mediaKind)
        assertEquals(MediaKind.VIDEO, BookFormat.FLV.mediaKind)
        assertNull(BookFormat.EPUB.mediaKind)
        assertNull(BookFormat.PDF.mediaKind)
        assertNull(BookFormat.TXT.mediaKind)
    }

    @Test
    fun `isMedia is true only for audio and video`() {
        assertEquals(true, BookFormat.MP3.isMedia)
        assertEquals(true, BookFormat.MKV.isMedia)
        assertEquals(false, BookFormat.EPUB.isMedia)
        assertEquals(false, BookFormat.CBZ.isMedia)
        assertEquals(false, BookFormat.DOCX.isMedia)
    }

    @Test
    fun `media extensions and aliases resolve`() {
        assertEquals(BookFormat.MP3, BookFormat.fromFileName("chapter-01.mp3"))
        assertEquals(BookFormat.M4A, BookFormat.fromFileName("有声书.m4b"))
        assertEquals(BookFormat.MKV, BookFormat.fromFileName("lecture.mka"))
        assertEquals(BookFormat.TS, BookFormat.fromFileName("recording.m2ts"))
        assertEquals(BookFormat.WEBM, BookFormat.fromFileName("clip.WebM"))
    }
}
