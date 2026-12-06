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
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter
import io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilters
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 分类操作成功后的一次性反馈；文案由 UI 层拼，ViewModel 只带名字。 */
sealed interface CategoryNotice {
    data class Created(val name: String) : CategoryNotice
    data class Renamed(val name: String) : CategoryNotice
    data class Deleted(val name: String) : CategoryNotice
}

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

    private val allBooks: Flow<List<Book>> = bookRepository.observeShelf()

    /** 全部分类（用户自建）。 */
    val categories: StateFlow<List<Category>> = bookRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /** 每本书归属的分类 id，与书架一起参与筛选，避免 UI 再查一次库。 */
    val assignments: StateFlow<Map<Long, Set<Long>>> = bookRepository.observeBookCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    private val _filter = MutableStateFlow<ShelfFilter>(ShelfFilter.All)

    /** 当前筛选；默认「全部」，格式与分类是两套并列的筛选项。 */
    val filter: StateFlow<ShelfFilter> = _filter.asStateFlow()

    val filters: StateFlow<List<ShelfFilter>> = combine(allBooks, categories) { books, cats ->
        ShelfFilters.available(books, cats)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), listOf(ShelfFilter.All))

    val shelf: StateFlow<List<Book>> = combine(allBooks, assignments, _filter) { books, assigned, active ->
        ShelfFilters.apply(books, assigned, active)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /** 每个分类下有几本书，分类管理页要显示。 */
    val categoryCounts: StateFlow<Map<Long, Int>> = assignments
        .map { assigned ->
            val counts = mutableMapOf<Long, Int>()
            assigned.values.forEach { ids -> ids.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
            counts
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    private val _categoryDuplicate = MutableStateFlow(false)

    /** 新建分类重名时为 true，UI 在输入框下提示。 */
    val categoryDuplicate: StateFlow<Boolean> = _categoryDuplicate.asStateFlow()

    private val _categoryNotice = MutableStateFlow<CategoryNotice?>(null)

    /** 分类增删改之后的一次性反馈（UI 显示成浮层，读完即清）。 */
    val categoryNotice: StateFlow<CategoryNotice?> = _categoryNotice.asStateFlow()

    fun consumeCategoryNotice() {
        _categoryNotice.value = null
    }

    val recent: StateFlow<List<Book>> = bookRepository.observeRecent(RECENT_LIMIT)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _message = MutableStateFlow<LibraryMessage?>(null)
    val message: StateFlow<LibraryMessage?> = _message.asStateFlow()

    /**
     * 启动时补两件事：给旧书抽封面；把指向已删除分类的筛选退回「全部」。
     *
     * **必须放在所有状态属性之后**：`viewModelScope` 用 Main.immediate 派发，
     * init 里的 `launch` 会同步执行到 `categories.collect`，此时若属性还没赋值就是 null，
     * 表现出来就是「打开应用瞬间闪退」。
     */
    init {
        backfillCovers()
        viewModelScope.launch {
            categories.collect { cats ->
                val active = _filter.value
                if (active is ShelfFilter.ByCategory && cats.none { it.id == active.categoryId }) {
                    _filter.value = ShelfFilter.All
                }
            }
        }
    }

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

    /** 多选批量删除：先删记录，再清封面与私有目录里的文件。 */
    fun deleteBooks(books: List<Book>) {
        if (books.isEmpty()) return
        viewModelScope.launch {
            bookRepository.deleteBooks(books.map { it.id })
            for (book in books) {
                coverStore.deleteFor(book)
                withContext(Dispatchers.IO) {
                    runCatching { File(book.localPath).delete() }
                }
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

    /** 切换筛选条件（全部 / 格式 / 分类）。 */
    fun selectFilter(filter: ShelfFilter) {
        _filter.value = filter
    }

    /** 新建分类；重名不写库并点亮提示，交给用户改名。 */
    fun createCategory(raw: String) {
        val name = ShelfFilters.sanitizeName(raw) ?: return
        if (ShelfFilters.isDuplicate(name, categories.value)) {
            _categoryDuplicate.value = true
            return
        }
        _categoryDuplicate.value = false
        viewModelScope.launch {
            bookRepository.createCategory(name)
            _categoryNotice.value = CategoryNotice.Created(name)
        }
    }

    /** 重命名分类；重名（排除自己）与空名都不写库。 */
    fun renameCategory(id: Long, raw: String) {
        val name = ShelfFilters.sanitizeName(raw) ?: return
        if (ShelfFilters.isDuplicate(name, categories.value, exceptId = id)) {
            _categoryDuplicate.value = true
            return
        }
        _categoryDuplicate.value = false
        viewModelScope.launch {
            bookRepository.renameCategory(id, name)
            _categoryNotice.value = CategoryNotice.Renamed(name)
        }
    }

    /** 删分类。关联表是级联删除，书本身不受影响。 */
    fun deleteCategory(id: Long) {
        val removed = categories.value.firstOrNull { it.id == id }?.name
        viewModelScope.launch {
            bookRepository.deleteCategory(id)
            if (removed != null) _categoryNotice.value = CategoryNotice.Deleted(removed)
            // 当前正按这个分类筛选时退回「全部」，否则列表会突然空掉且无法解释。
            val active = _filter.value
            if (active is ShelfFilter.ByCategory && active.categoryId == id) {
                _filter.value = ShelfFilter.All
            }
        }
    }

    fun clearCategoryError() {
        _categoryDuplicate.value = false
    }

    /** 多选批量归类：对每本书单独求并/差，不覆盖别处刚做的修改。 */
    fun assignCategoryToBooks(books: List<Book>, categoryId: Long, checked: Boolean) {
        if (books.isEmpty()) return
        viewModelScope.launch {
            for (book in books) {
                val current = assignments.value[book.id].orEmpty()
                val next = if (checked) current + categoryId else current - categoryId
                if (next != current) bookRepository.setBookCategories(book.id, next)
            }
        }
    }

    /** 勾/取消某个分类：只改一条关联，避免覆盖别处刚做的修改。 */
    fun assignCategory(book: Book, categoryId: Long, checked: Boolean) {
        val current = assignments.value[book.id].orEmpty()
        val next = if (checked) current + categoryId else current - categoryId
        viewModelScope.launch { bookRepository.setBookCategories(book.id, next) }
    }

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
