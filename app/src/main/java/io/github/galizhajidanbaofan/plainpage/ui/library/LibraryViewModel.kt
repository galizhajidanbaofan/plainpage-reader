package io.github.galizhajidanbaofan.plainpage.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.galizhajidanbaofan.plainpage.data.cover.CoverStore
import io.github.galizhajidanbaofan.plainpage.data.importing.BookImporter
import io.github.galizhajidanbaofan.plainpage.data.importing.ImportRejection
import io.github.galizhajidanbaofan.plainpage.data.importing.ImportResult
import io.github.galizhajidanbaofan.plainpage.data.media.MediaMetadataReader
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 导入完成/失败后给用户看的一句话。用枚举而不是字符串，UI 层负责取资源文案。 */
sealed interface LibraryMessage {
    data class Imported(val count: Int) : LibraryMessage
    data class ImportFailed(val reason: ImportRejection, val count: Int) : LibraryMessage
}

/**
 * 书架与最近阅读共用的状态持有者。
 *
 * 只做三件事：把仓库的 Flow 变成 UI 状态、发起导入、发起删除/打开记录。
 * 任何文件 IO 都在 [BookImporter] 里完成（它自己切 IO 线程），这里不碰 File API。
 */
class LibraryViewModel(
    private val bookRepository: BookRepository,
    private val bookImporter: BookImporter,
    private val coverStore: CoverStore,
) : ViewModel() {

    init {
        backfillCovers()
    }

    val shelf: StateFlow<List<Book>> = bookRepository.observeShelf()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val recent: StateFlow<List<Book>> = bookRepository.observeRecent(RECENT_LIMIT)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _message = MutableStateFlow<LibraryMessage?>(null)
    val message: StateFlow<LibraryMessage?> = _message.asStateFlow()

    /**
     * 导入一批 URI。逐个处理，失败不中断其余文件：
     * 用户选 5 本书，坏掉 1 本不该让另外 4 本也不进来。
     */
    fun import(uris: List<Uri>) {
        if (uris.isEmpty() || _importing.value) return
        viewModelScope.launch {
            _importing.value = true
            var imported = 0
            var lastFailure: ImportRejection? = null
            var failed = 0
            for (uri in uris) {
                when (val result = bookImporter.import(uri)) {
                    is ImportResult.Success -> {
                        val id = bookRepository.insert(result.book)
                        storeCover(id, result.book)
                        imported++
                    }

                    is ImportResult.Rejected -> {
                        failed++
                        lastFailure = result.reason
                    }
                }
            }
            _importing.value = false
            _message.value = when {
                failed == 0 -> LibraryMessage.Imported(imported)
                imported == 0 && lastFailure != null -> LibraryMessage.ImportFailed(lastFailure, failed)
                // 部分成功：仍然报「导入了几本」，失败细节留给后续的错误面板
                else -> LibraryMessage.Imported(imported)
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    /**
     * 移出书架：先删数据库记录（UI 立刻响应），再删私有目录副本。
     * 用户的原文件在 SAF 来源里，**永远不动**。
     */
    fun delete(book: Book) {
        viewModelScope.launch {
            bookRepository.delete(book.id)
            coverStore.deleteFor(book)
            withContext(Dispatchers.IO) {
                runCatching { File(book.localPath).delete() }
            }
        }
    }

    /**
     * 导入后立刻抽封面。失败只是没有封面，不影响这本书能读，
     * 所以这里既不重试也不报错——书架会自然回退到占位样式。
     */
    private suspend fun storeCover(bookId: Long, book: Book) {
        val file = File(book.localPath)
        if (book.format.isMedia) backfillMediaMetadata(bookId, book, file)
        val coverPath = when {
            book.format == BookFormat.EPUB -> coverStore.extractFromEpub(file)
            // 媒体封面：音频取内嵌图，视频抽第一帧
            book.format.isMedia ->
                coverStore.extractFromMedia(file, isVideo = book.format.mediaKind == MediaKind.VIDEO)
            else -> null
        } ?: return
        bookRepository.setCover(bookId, coverPath)
    }

    /**
     * 有声书的文件名常是「01 - 第一章.mp3」这种，真正的书名在标签里。
     * 只有标签值非空且与当前值不同才写库，避免每本书都白写一次。
     */
    private suspend fun backfillMediaMetadata(bookId: Long, book: Book, file: File) {
        if (!file.isFile) return
        val metadata = MediaMetadataReader.read(file)
        val title = metadata.title?.trim()?.takeIf { it.isNotEmpty() }
        val author = metadata.artist?.trim()?.takeIf { it.isNotEmpty() }
        val newTitle = title ?: book.title
        val newAuthor = author ?: book.author
        if (newTitle == book.title && newAuthor == book.author) return
        bookRepository.setMetadata(bookId, newTitle, newAuthor)
    }

    /**
     * 老数据的封面补齐：封面功能比导入功能晚上线，早期导入的书 `coverPath` 是空的。
     * 只在启动时跑一轮，已经有封面或抽不到的直接跳过。
     */
    private fun backfillCovers() {
        viewModelScope.launch {
            val shelf = bookRepository.observeShelf().first()
            for (book in shelf) {
                val needCover = book.format == BookFormat.EPUB || book.format.isMedia
                if (!needCover || book.coverPath != null) continue
                storeCover(book.id, book)
            }
        }
    }

    /** 打开一本书时立刻记一笔「最近阅读」，书架排序与最近列表都依赖它。 */
    fun markOpened(bookId: Long) {
        viewModelScope.launch {
            bookRepository.markOpened(bookId, System.currentTimeMillis())
        }
    }

    fun observeBook(bookId: Long) = bookRepository.observeBook(bookId)

    companion object {
        private const val RECENT_LIMIT = 20
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(container.bookRepository, container.bookImporter, container.coverStore)
            }
        }
    }
}
