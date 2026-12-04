package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.BookMetadata
import io.github.galizhajidanbaofan.plainpage.domain.engine.OutlineItem
import io.github.galizhajidanbaofan.plainpage.domain.engine.PaginatedEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

/**
 * DOCX / Markdown / HTML / ODT / RTF 的阅读引擎。
 *
 * 这几种格式共享同一条路径：**打开时整篇抽成纯文本**（[DocumentText]），之后按字符窗口取正文，
 * 与 TXT 的阅读页完全同构——所以目录跳转、翻页、滚动、进度保存都不用为它们写第二套。
 *
 * 与 TXT 的差别只在"正文从哪来"：TXT 边解码边取窗口（文件可以很大），这里一次性抽完放内存
 * （[DocumentLimits.MAX_CHARS] 封顶，超出截断并标记 [lossyDecoding]）。
 *
 * 选择"打开时抽完"而不是"每次翻页都解析 Office XML"：DOCX 的 XML 解析一次要几百毫秒，
 * 翻页时重解析会让每一页都卡一下；整篇文本 200 万字也就 4MB，换来稳定的翻页手感。
 */
class DocumentTextEngine(
    private val progressSink: (suspend (ReadingLocation, Float) -> Unit)? = null,
) : PaginatedEngine {

    private var book: Book? = null
    private var document: DocumentText? = null

    override val charCount: Int get() = document?.text?.length ?: 0

    /** 内容被截断时复用"正文可能不完整"的提示位，与 TXT 的编码问题共用同一条 UI 通道。 */
    override val lossyDecoding: Boolean get() = document?.truncated == true

    override suspend fun open(book: Book): BookMetadata {
        close()
        val file = File(book.localPath)
        if (!file.isFile) {
            throw ReaderException(
                ReaderException.Reason.FILE_MISSING,
                "文件不存在或已被删除",
                FileNotFoundException(book.localPath),
            )
        }
        val extracted = try {
            withContext(Dispatchers.IO) { extract(book.format, file) }
        } catch (error: DocumentTextException) {
            throw error.toReaderException()
        }
        this.book = book
        this.document = extracted
        return BookMetadata(title = extracted.title ?: book.title, author = extracted.author)
    }

    override suspend fun loadOutline(): List<OutlineItem> {
        val current = document ?: return emptyList()
        val total = current.text.length
        return current.chapters.mapIndexed { position, chapter ->
            OutlineItem(
                id = "$OUTLINE_ID_PREFIX$position",
                title = chapter.title,
                level = 0,
                location = ReadingLocation.Txt(
                    charOffset = chapter.charStart.coerceIn(0, maxOf(0, total - 1)),
                    chapterIndex = position,
                    fraction = if (total == 0) 0f else chapter.charStart.toFloat() / total.toFloat(),
                ),
            )
        }
    }

    override suspend fun restoreProgress(): ReadingLocation? {
        val current = document ?: return null
        val saved = book?.readingLocation as? ReadingLocation.Txt ?: return null
        if (current.text.isEmpty()) return null
        return ReadingLocation.Txt(
            charOffset = saved.charOffset.coerceIn(0, current.text.length - 1),
            chapterIndex = saved.chapterIndex.coerceIn(0, current.chapters.lastIndex.coerceAtLeast(0)),
            fraction = saved.fraction.coerceIn(0f, 1f),
        )
    }

    override suspend fun saveProgress(location: ReadingLocation, fraction: Float) {
        progressSink?.invoke(location, fraction)
    }

    override fun close() {
        document = null
        book = null
    }

    override suspend fun readText(startChar: Int, count: Int): String {
        val text = document?.text ?: return ""
        if (text.isEmpty() || count <= 0) return ""
        val start = startChar.coerceIn(0, text.length)
        val end = (start + count).coerceAtMost(text.length)
        return text.substring(start, end)
    }

    override fun positionOf(charOffset: Int): ReadingLocation? {
        val current = document ?: return null
        val total = current.text.length
        if (total == 0) return null
        val offset = charOffset.coerceIn(0, total - 1)
        val chapterIndex = current.chapters.indexOfLast { it.charStart <= offset }.coerceAtLeast(0)
        return ReadingLocation.Txt(
            charOffset = offset,
            chapterIndex = chapterIndex,
            fraction = offset.toFloat() / total.toFloat(),
        )
    }

    private fun extract(format: BookFormat, file: File): DocumentText = when (format) {
        BookFormat.DOCX -> DocxTextExtractor.extract(file)
        BookFormat.MARKDOWN -> MarkdownTextExtractor.extract(file)
        BookFormat.HTML -> HtmlDocumentExtractor.extract(file)
        BookFormat.ODT -> OdtTextExtractor.extract(file)
        BookFormat.RTF -> RtfTextExtractor.extract(file)
        else -> throw DocumentTextException(
            DocumentTextException.Kind.CORRUPTED,
            "不是文档格式：${format.extension}",
        )
    }

    private fun DocumentTextException.toReaderException(): ReaderException = when (kind) {
        DocumentTextException.Kind.CORRUPTED -> ReaderException(ReaderException.Reason.CORRUPTED, message ?: "文件已损坏", this)
        DocumentTextException.Kind.EMPTY -> ReaderException(ReaderException.Reason.EMPTY_CONTENT, message ?: "没有可读内容", this)
        DocumentTextException.Kind.TOO_LARGE -> ReaderException(ReaderException.Reason.TOO_LARGE, message ?: "文件过大", this)
    }

    private companion object {
        const val OUTLINE_ID_PREFIX = "doc-chapter-"
    }
}
