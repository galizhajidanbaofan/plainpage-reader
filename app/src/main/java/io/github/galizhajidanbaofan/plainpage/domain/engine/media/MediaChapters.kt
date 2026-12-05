package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 有声书里的一章：起始时间（毫秒）+ 标题。 */
data class MediaChapter(val startMs: Long, val title: String)

/**
 * 从媒体文件里读章节表。
 *
 * 只做两件最常用的事，读不出来就老实返回空列表（UI 不显示「目录」按钮）：
 * - MP4 系（m4b / m4a / mp4）：`moov/udta/chpl` 章节 atom（Nero 约定，FFmpeg 也这么写）；
 * - MP3：ID3v2 的 `CHAP` 帧（`CHAP` 里再嵌一个 `TIT2` 存标题）。
 *
 * 应用场景：有声书一章一个 CHAP/chpl 条目，进度条上想跳章时用。
 * 解析出章节后还会做一次基本校验（起始时间严格递增、首章为 0），
 * 不合格就整份丢弃——宁可不显示目录，也不能给出乱跳的章节。
 */
object MediaChapters {

    fun read(file: File): List<MediaChapter> {
        if (!file.isFile) return emptyList()
        val chapters = runCatching {
            when (file.extension.lowercase()) {
                "mp3" -> readId3Chapters(file)
                "m4b", "m4a", "mp4", "mov", "m4v" -> readMp4Chapters(file)
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
        return chapters.takeIf(::isSane) ?: emptyList()
    }

    /** 当前播放位置落在第几章（0 基）；没有章节返回 -1。 */
    fun indexAt(chapters: List<MediaChapter>, positionMs: Long): Int {
        if (chapters.isEmpty()) return -1
        var low = 0
        var high = chapters.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (chapters[mid].startMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    private fun isSane(chapters: List<MediaChapter>): Boolean {
        if (chapters.size < 2) return false
        if (chapters.first().startMs != 0L) return false
        for (i in 1 until chapters.size) {
            if (chapters[i].startMs <= chapters[i - 1].startMs) return false
        }
        return chapters.all { it.title.isNotBlank() }
    }

    // ---- MP4：moov/udta/chpl -------------------------------------------------

    private fun readMp4Chapters(file: File): List<MediaChapter> = RandomAccessFile(file, "r").use { raf ->
        val length = raf.length()
        val chpl = findChpl(raf, 0L, length) ?: return emptyList()
        parseChpl(raf, chpl.first, chpl.second)
    }

    /**
     * 在 [start, end) 区间里找 `chpl`，返回（内容起点, 内容长度）。
     * 只递归 `moov` / `udta` / `trak` 这类容器，遇到 `mdat` 直接跳过——
     * 视频文件的 `mdat` 可能有几百 MB，绝不能逐字节扫。
     */
    private fun findChpl(raf: RandomAccessFile, start: Long, end: Long): Pair<Long, Long>? {
        var position = start
        while (position + HEADER_BYTES <= end) {
            raf.seek(position)
            val header = ByteArray(HEADER_BYTES)
            if (raf.read(header) != HEADER_BYTES) return null
            val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
            var size = buffer.int.toLong() and 0xFFFFFFFFL
            val type = String(header, 4, 4, Charsets.US_ASCII)
            var headerSize = HEADER_BYTES.toLong()
            if (size == 1L) {
                // 64 位长度：紧跟在 type 后面
                raf.seek(position + 8)
                val extended = ByteArray(8)
                if (raf.read(extended) != 8) return null
                size = ByteBuffer.wrap(extended).order(ByteOrder.BIG_ENDIAN).long
                headerSize = 16L
            } else if (size == 0L) {
                // 0 表示「一直到文件结尾」
                size = end - position
            }
            if (size < headerSize) return null
            val contentStart = position + headerSize
            val contentEnd = (position + size).coerceAtMost(end)
            when (type) {
                "chpl" -> return contentStart to (contentEnd - contentStart)
                "moov", "udta", "trak" ->
                    findChpl(raf, contentStart, contentEnd)?.let { return it }
            }
            position += size
        }
        return null
    }

    /**
     * Nero `chpl`：`version(1) flags(3)` + 4 字节保留 + 1 字节条目数，
     * 每条 `start(8, 100ns) + titleLen(1) + title(UTF-8)`。
     * 也有实现把条目数写成 4 字节，这里两种都试，取能对齐的那一种。
     */
    private fun parseChpl(raf: RandomAccessFile, start: Long, length: Long): List<MediaChapter> {
        if (length < 8) return emptyList()
        raf.seek(start)
        val head = ByteArray(8)
        if (raf.read(head) != 8) return emptyList()
        val version = head[0].toInt() and 0xFF
        if (version != 1 && version != 0) return emptyList()
        val body = ByteArray((length - 8).toInt().coerceAtMost(MAX_CHPL_BYTES))
        raf.seek(start + 8)
        val read = raf.read(body)
        if (read <= 0) return emptyList()

        parseChplBody(body, read, countBytes = 1, version = version)?.let { return it }
        return parseChplBody(body, read, countBytes = 4, version = version) ?: emptyList()
    }

    private fun parseChplBody(
        body: ByteArray,
        length: Int,
        countBytes: Int,
        version: Int,
    ): List<MediaChapter>? {
        if (length < countBytes) return null
        val count = when (countBytes) {
            1 -> body[0].toInt() and 0xFF
            else -> ByteBuffer.wrap(body, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        }
        if (count <= 0 || count > MAX_CHAPTERS) return null
        var cursor = countBytes
        val chapters = ArrayList<MediaChapter>(count)
        repeat(count) {
            if (cursor + 8 > length) return null
            val raw = ByteBuffer.wrap(body, cursor, 8).order(ByteOrder.BIG_ENDIAN).long
            cursor += 8
            if (cursor >= length) return null
            val titleLength = body[cursor].toInt() and 0xFF
            cursor += 1
            if (cursor + titleLength > length) return null
            val title = String(body, cursor, titleLength, Charsets.UTF_8)
            cursor += titleLength
            // version 1 的单位是 100ns（10^7 分之一秒），version 0 是毫秒。
            val startMs = if (version == 1) raw / 10_000L else raw
            chapters += MediaChapter(startMs = startMs, title = title.trim())
        }
        return chapters
    }

    // ---- MP3：ID3v2 CHAP ----------------------------------------------------

    private fun readId3Chapters(file: File): List<MediaChapter> = RandomAccessFile(file, "r").use { raf ->
        val header = ByteArray(ID3_HEADER_BYTES)
        raf.seek(0)
        if (raf.read(header) != ID3_HEADER_BYTES) return emptyList()
        if (!header.startsWithId3()) return emptyList()
        val major = header[3].toInt() and 0xFF
        if (major != 3 && major != 4) return emptyList()
        val flags = header[5].toInt() and 0xFF
        val size = synchsafe(header, 6)
        if (size <= 0 || size > MAX_ID3_BYTES) return emptyList()

        var offset = ID3_HEADER_BYTES.toLong()
        // 2.3 的扩展头长度是 4 字节「不含自身」，2.4 的是 synchsafe 长度「含自身」。
        if (flags and 0x40 != 0) {
            val ext = ByteArray(4)
            raf.seek(offset)
            if (raf.read(ext) != 4) return emptyList()
            offset += if (major == 4) {
                (synchsafe(ext, 0)).toLong()
            } else {
                (ByteBuffer.wrap(ext).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL) + 4
            }
            if (offset < 0 || offset >= size) return emptyList()
        }

        val frameHeader = ByteArray(10)
        val chapters = ArrayList<MediaChapter>()
        while (offset + 10 <= size) {
            raf.seek(offset)
            if (raf.read(frameHeader) != 10) break
            val id = String(frameHeader, 0, 4, Charsets.US_ASCII)
            if (!ID_PATTERN.matches(id)) break
            val frameSize = if (major == 4) {
                synchsafe(frameHeader, 4)
            } else {
                ByteBuffer.wrap(frameHeader, 4, 4).order(ByteOrder.BIG_ENDIAN).int
            }
            if (frameSize <= 0 || frameSize > MAX_FRAME_BYTES) break
            offset += 10
            if (id == "CHAP") {
                val payload = ByteArray(frameSize)
                raf.seek(offset)
                if (raf.read(payload) == frameSize) {
                    readChapFrame(payload)?.let { chapters += it }
                }
            }
            offset += frameSize
        }
        chapters
    }

    /** CHAP 帧：elementId(\0) + start(4) + end(4) + startOffset(4) + endOffset(4) + 子帧。 */
    private fun readChapFrame(payload: ByteArray): MediaChapter? {
        val idEnd = payload.indexOf(0)
        if (idEnd < 0) return null
        var cursor = idEnd + 1
        if (cursor + 16 > payload.size) return null
        val start = ByteBuffer.wrap(payload, cursor, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
        // start 只读指针不动，后面还有 end / startOffset / endOffset 共 12 字节，合计 16 字节时间字段
        cursor += 16
        // 子帧里找 TIT2（2.3/2.4 的帧头结构一致，只差大小端写法）
        while (cursor + 10 <= payload.size) {
            val id = String(payload, cursor, 4, Charsets.US_ASCII)
            if (!ID_PATTERN.matches(id)) break
            val size = ByteBuffer.wrap(payload, cursor + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            cursor += 10
            if (size <= 0 || cursor + size > payload.size) break
            if (id == "TIT2") {
                val text = decodeTextFrame(payload, cursor, size)
                return text?.takeIf { it.isNotBlank() }?.let { MediaChapter(startMs = start, title = it) }
            }
            cursor += size
        }
        return null
    }

    /** 文本帧：首字节是编码（0=ISO-8859-1，1=UTF-16 BOM，2=UTF-16BE，3=UTF-8）。 */
    private fun decodeTextFrame(payload: ByteArray, offset: Int, size: Int): String? {
        if (size < 1) return null
        val encoding = payload[offset].toInt()
        val start = offset + 1
        val length = size - 1
        if (length <= 0) return null
        val charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        return runCatching { String(payload, start, length, charset) }
            .getOrNull()
            ?.trim('\u0000', ' ', '\n', '\r')
    }

    private fun synchsafe(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun ByteArray.startsWithId3(): Boolean =
        size >= 3 && this[0] == 'I'.code.toByte() &&
            this[1] == 'D'.code.toByte() && this[2] == '3'.code.toByte()

    private const val HEADER_BYTES = 8
    private const val ID3_HEADER_BYTES = 10
    private const val MAX_CHAPTERS = 500
    private const val MAX_CHPL_BYTES = 256 * 1024
    private const val MAX_ID3_BYTES = 4 * 1024 * 1024
    private const val MAX_FRAME_BYTES = 1024 * 1024

    private val ID_PATTERN = Regex("^[A-Z0-9]{4}$")
}
