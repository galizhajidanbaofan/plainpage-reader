package io.github.galizhajidanbaofan.plainpage.domain.engine.comic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * CBZ 引擎测试。
 *
 * 需要 Robolectric 的 native 图形（`Bitmap`/`BitmapFactory` 在纯 JVM 里是桩）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ComicReaderEngineTest {

    private val dir: File = Files.createTempDirectory("comic-engine").toFile()

    private fun book(file: File, location: ReadingLocation? = null) = Book(
        id = 1L,
        title = "测试漫画",
        format = BookFormat.CBZ,
        localPath = file.absolutePath,
        sourceUri = "content://test/${file.name}",
        importedAt = 0L,
        readingLocation = location,
    )

    /** 造一张纯色 PNG 字节。 */
    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = createBitmap(width, height)
        Canvas(bitmap).drawColor(Color.RED)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun cbz(name: String, pages: Map<String, ByteArray>): File {
        val file = File(dir, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            pages.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun `pages follow natural filename order`() = runBlocking {
        // p10 的宽度和 p2 不同，用 aspectOf 反查顺序：字节序会把 p10 排到 p2 前面。
        val file = cbz(
            "order.cbz",
            mapOf(
                "p10.png" to png(400, 400),
                "p2.png" to png(200, 400),
                "p1.png" to png(100, 400),
            ),
        )
        val engine = ComicReaderEngine()

        val metadata = engine.open(book(file))

        assertEquals(3, metadata.pageCount)
        assertEquals(0.25f, engine.aspectOf(0)!!, 0.001f) // p1: 100/400
        assertEquals(0.5f, engine.aspectOf(1)!!, 0.001f) // p2: 200/400
        assertEquals(1.0f, engine.aspectOf(2)!!, 0.001f) // p10: 400/400
        engine.close()
    }

    @Test
    fun `non image entries are ignored`() = runBlocking {
        val file = cbz(
            "mixed.cbz",
            mapOf(
                "readme.txt" to "hello".toByteArray(),
                "pages/01.png" to png(50, 50),
                "pages/02.jpg" to png(50, 50),
            ),
        )
        val engine = ComicReaderEngine()

        val metadata = engine.open(book(file))

        assertEquals(2, metadata.pageCount)
        engine.close()
    }

    @Test
    fun `page image is decoded and downscaled to the requested width`() = runBlocking {
        val file = cbz("scale.cbz", mapOf("p1.png" to png(1200, 1800)))
        val engine = ComicReaderEngine()
        engine.open(book(file))

        val image = engine.pageImage(0, targetWidthPx = 300)

        assertNotNull(image)
        assertEquals(300, image!!.width)
        assertEquals(450, image.height)
        engine.close()
    }

    @Test
    fun `restore progress clamps the saved page`() = runBlocking {
        val file = cbz("progress.cbz", mapOf("p1.png" to png(10, 10), "p2.png" to png(10, 10)))
        val engine = ComicReaderEngine()
        engine.open(book(file, ReadingLocation.Pdf(pageIndex = 99, fractionInPage = 2f)))

        val restored = engine.restoreProgress() as ReadingLocation.Pdf

        assertEquals(1, restored.pageIndex)
        assertEquals(1f, restored.fractionInPage, 0.001f)
        engine.close()
    }

    @Test
    fun `outline lists one entry per page`() = runBlocking {
        val file = cbz("outline.cbz", mapOf("a.png" to png(10, 10), "b.png" to png(10, 10)))
        val engine = ComicReaderEngine()
        engine.open(book(file))

        val outline = engine.loadOutline()

        assertEquals(listOf("第 1 页", "第 2 页"), outline.map { it.title })
        assertTrue(outline.all { it.location is ReadingLocation.Pdf })
        engine.close()
    }

    @Test
    fun `zip without images is reported as empty`() = runBlocking {
        val file = cbz("empty.cbz", mapOf("readme.txt" to "x".toByteArray()))
        val engine = ComicReaderEngine()

        val error = runCatching { engine.open(book(file)) }.exceptionOrNull()

        assertEquals(ReaderException.Reason.EMPTY_CONTENT, (error as ReaderException).reason)
    }

    @Test
    fun `not a zip is reported as corrupted`() = runBlocking {
        val file = File(dir, "plain.cbz").apply { writeText("这不是 ZIP") }
        val engine = ComicReaderEngine()

        val error = runCatching { engine.open(book(file)) }.exceptionOrNull()

        assertEquals(ReaderException.Reason.CORRUPTED, (error as ReaderException).reason)
    }

    @Test
    fun `missing file is reported as missing`() = runBlocking {
        val engine = ComicReaderEngine()

        val error = runCatching { engine.open(book(File(dir, "nope.cbz"))) }.exceptionOrNull()

        assertEquals(ReaderException.Reason.FILE_MISSING, (error as ReaderException).reason)
    }
}
