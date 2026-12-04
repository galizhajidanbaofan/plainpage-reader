package io.github.galizhajidanbaofan.plainpage.domain.engine.comic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import io.github.galizhajidanbaofan.plainpage.domain.engine.BookMetadata
import io.github.galizhajidanbaofan.plainpage.domain.engine.OutlineItem
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.ImageHeaders
import io.github.galizhajidanbaofan.plainpage.domain.engine.paged.PagedReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * CBZ 漫画引擎：一个 ZIP，里面每张图就是一页。
 *
 * 实现取舍：
 * - **只支持 CBZ，不做 CBR/CB7**：CBR 是 RAR，解码器（unRAR）许可证需要单独核实；
 *   CB7 要 7z 解码器。两者都不值得为 P0 引入依赖。
 * - 页面顺序按文件名做**自然排序**（`p2.jpg` 排在 `p10.jpg` 前面），这是漫画包的实际约定；
 *   直接按字节序排会把第 10 页排到第 2 页前面。
 * - 位图按屏幕宽度降采样解码（`inSampleSize` 到一半以内再缩放），单页像素数有上限，
 *   免得一张 8000×12000 的扫描图直接把内存打爆。
 * - 进度复用 [ReadingLocation.Pdf] 的「页码 + 页内比例」：对读者来说翻漫画和翻 PDF 是一回事。
 *
 * 线程约定：`ZipFile` 的输入流不是线程安全的，所有读取都串在 [lock] 上；解码在 `Dispatchers.IO`。
 */
class ComicReaderEngine(
    private val progressSink: (suspend (ReadingLocation, Float) -> Unit)? = null,
) : PagedReaderEngine {

    private var archive: ZipFile? = null
    private var entries: List<ZipEntry> = emptyList()
    private var book: Book? = null

    private val lock = Mutex()

    /** 每页的像素尺寸缓存，占位与渲染都要用。 */
    private val sizes = HashMap<Int, PagePixelSize>()

    private val bitmapCache = object : LinkedHashMap<Int, ImageBitmap>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>): Boolean =
            size > CACHE_SIZE
    }

    override val pageCount: Int
        get() = entries.size

    override suspend fun open(book: Book): BookMetadata = withContext(Dispatchers.IO) {
        close()

        val file = File(book.localPath)
        if (!file.isFile) {
            throw ReaderException(ReaderException.Reason.FILE_MISSING, "文件不在了：${book.localPath}")
        }
        val zip = runCatching { ZipFile(file) }.getOrElse {
            throw ReaderException(ReaderException.Reason.CORRUPTED, "CBZ 打不开（不是有效的 ZIP）", it)
        }
        val pages = zip.entries().asSequence()
            .filter { !it.isDirectory }
            .filter { it.size in 1..MAX_PAGE_BYTES }
            .filter { it.name.substringAfterLast('.', "").lowercase() in PAGE_EXTENSIONS }
            .sortedWith(NATURAL_ORDER)
            .take(MAX_PAGES)
            .toList()

        if (pages.isEmpty()) {
            runCatching { zip.close() }
            throw ReaderException(ReaderException.Reason.EMPTY_CONTENT, "这个 CBZ 里没有图片")
        }

        this@ComicReaderEngine.book = book
        archive = zip
        entries = pages
        sizes.clear()
        bitmapCache.clear()

        BookMetadata(title = null, author = null, pageCount = pages.size)
    }

    override suspend fun loadOutline(): List<OutlineItem> {
        val count = pageCount
        if (count <= 0) return emptyList()
        return (0 until count).map { index ->
            OutlineItem(
                id = "page-$index",
                title = "第 ${index + 1} 页",
                level = 0,
                location = ReadingLocation.Pdf(pageIndex = index, fractionInPage = 0f),
            )
        }
    }

    override suspend fun restoreProgress(): ReadingLocation? {
        val saved = book?.readingLocation as? ReadingLocation.Pdf ?: return null
        if (pageCount <= 0) return null
        return ReadingLocation.Pdf(
            pageIndex = saved.pageIndex.coerceIn(0, pageCount - 1),
            fractionInPage = saved.fractionInPage.coerceIn(0f, 1f),
        )
    }

    override suspend fun saveProgress(location: ReadingLocation, fraction: Float) {
        progressSink?.invoke(location, fraction)
    }

    override fun close() {
        bitmapCache.clear()
        sizes.clear()
        runCatching { archive?.close() }
        archive = null
        entries = emptyList()
        book = null
    }

    override suspend fun aspectOf(index: Int): Float? = withContext(Dispatchers.IO) {
        val size = sizeOf(index) ?: return@withContext null
        size.width.toFloat() / size.height
    }

    override suspend fun pageImage(index: Int, targetWidthPx: Int): ImageBitmap? = lock.withLock {
        val zip = archive ?: return@withLock null
        if (index !in entries.indices) return@withLock null
        bitmapCache[index]?.let { return@withLock it }

        val entry = entries[index]
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = readBounds(zip, entry) ?: return@runCatching null
                sizes[index] = PagePixelSize(bounds.first, bounds.second)
                val target = if (targetWidthPx > 0) targetWidthPx else FALLBACK_WIDTH_PX
                val sample = sampleSizeFor(bounds.first, target)
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bitmap = zip.getInputStream(entry).use {
                    BitmapFactory.decodeStream(it, null, options)
                } ?: return@runCatching null
                val scaled = if (bitmap.width > target) {
                    val height = (bitmap.height.toLong() * target / bitmap.width).toInt().coerceAtLeast(1)
                    bitmap.scale(target, height).also { if (it !== bitmap) bitmap.recycle() }
                } else {
                    bitmap
                }
                scaled.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) bitmapCache[index] = decoded
        decoded
    }

    private suspend fun sizeOf(index: Int): PagePixelSize? = lock.withLock {
        val zip = archive ?: return@withLock null
        if (index !in entries.indices) return@withLock null
        sizes[index]?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val bounds = runCatching { readBounds(zip, entries[index]) }.getOrNull() ?: return@withContext null
            PagePixelSize(bounds.first, bounds.second).also { sizes[index] = it }
        }
    }

    /** 先读文件头拿尺寸（`ImageHeaders` 认 PNG/JPEG/GIF/WebP），认不出再退回 `BitmapFactory` 的 bounds 解码。 */
    private fun readBounds(zip: ZipFile, entry: ZipEntry): Pair<Int, Int>? {
        val head = runCatching {
            zip.getInputStream(entry).use { readAtMost(it, HEADER_BYTES) }
        }.getOrNull()
        if (head != null) {
            ImageHeaders.sizeOf(head)?.let { return it }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { zip.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, options) } }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }


    /** `InputStream.readNBytes` 要 API 33，这里自己读够上限就停（minSdk 26）。 */
    private fun readAtMost(stream: java.io.InputStream, limit: Int): ByteArray {
        val buffer = ByteArray(limit)
        var filled = 0
        while (filled < limit) {
            val read = stream.read(buffer, filled, limit - filled)
            if (read <= 0) break
            filled += read
        }
        return if (filled == limit) buffer else buffer.copyOf(filled)
    }

    private fun sampleSizeFor(width: Int, targetWidthPx: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= targetWidthPx) sample *= 2
        return sample
    }

    private data class PagePixelSize(val width: Int, val height: Int)

    private companion object {
        const val CACHE_SIZE = 3
        const val MAX_PAGES = 5_000
        const val MAX_PAGE_BYTES = 16L * 1024 * 1024
        const val HEADER_BYTES = 64 * 1024
        const val FALLBACK_WIDTH_PX = 1_080

        val PAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        /** 自然序：数字段按数值比较，其余按字典序；`p2.jpg` 排在 `p10.jpg` 前。 */
        val NATURAL_ORDER: Comparator<ZipEntry> = Comparator { left, right ->
            val a = left.name
            val b = right.name
            var i = 0
            var j = 0
            while (i < a.length && j < b.length) {
                val ca = a[i]
                val cb = b[j]
                if (ca.isDigit() && cb.isDigit()) {
                    var endA = i
                    while (endA < a.length && a[endA].isDigit()) endA++
                    var endB = j
                    while (endB < b.length && b[endB].isDigit()) endB++
                    val numberA = a.substring(i, endA).toLongOrNull() ?: 0L
                    val numberB = b.substring(i, endB).toLongOrNull() ?: 0L
                    if (numberA != numberB) return@Comparator numberA.compareTo(numberB)
                    i = endA
                    j = endB
                } else {
                    if (ca != cb) return@Comparator ca.compareTo(cb)
                    i++
                    j++
                }
            }
            (a.length - i).compareTo(b.length - j)
        }
    }
}
