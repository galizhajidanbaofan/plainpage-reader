package io.github.galizhajidanbaofan.plainpage.ui.reader

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.engine.PaginatedEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.PictureRef
import io.github.galizhajidanbaofan.plainpage.domain.engine.PictureSource
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 目录项：标题 + 在正文里的字符起点（EPUB 以后换成 href）。 */
data class ReaderChapter(val title: String, val charStart: Int)

/** 一屏里的插图：已经解码好、可以直接画。 */
data class ReaderPicture(val bitmap: ImageBitmap, val caption: String?)

sealed interface ReaderUiState {

    data object Loading : ReaderUiState

    data class Failed(val reason: ReaderException.Reason) : ReaderUiState

    /** 该格式的引擎还没接（当前 EPUB/PDF）。 */
    data class Unsupported(val format: BookFormat) : ReaderUiState

    data class Ready(
        val title: String,
        val chapterTitle: String,
        val chapters: List<ReaderChapter>,
        val text: String,
        val pageIndex: Int,
        val pageCount: Int,
        val fraction: Float,
        val canPrev: Boolean,
        val canNext: Boolean,
        val lossyDecoding: Boolean,
        /** 这一屏是整页插图（EPUB 里的图）；此时 [text] 为空，内容看 [picture]。 */
        val picture: ImageBitmap? = null,
        val pictureCaption: String? = null,
        /** 全文字符数；滚动模式据此切块。 */
        val charCount: Int = 0,
        /**
         * 当前这一屏（翻页模式为窗口起点，滚动模式为可见块起点）在全书中字符偏移。
         * 滚动模式用它决定「进来时滚到哪」「跳章后滚到哪」。
         */
        val anchorChar: Int = 0,
    ) : ReaderUiState
}

class ReaderViewModel(
    private val bookId: Long,
    private val repository: BookRepository,
    private val engineFactory: (Book) -> ReaderEngine?,
) : ViewModel() {

    private val _state = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    private val renderLock = Mutex()

    private var engine: ReaderEngine? = null
    /** 当前书的插图锚点（按字符偏移升序）；TXT 为空。 */
    private var pictures: List<PictureRef> = emptyList()
    /** 全文长度：进度的分母，也决定「还有没有下一页」。 */
    private var charCount: Int = 0
    /**
     * 一次交给界面去量的字数量。
     *
     * 必须**大于**一屏真实容量，否则一页还没量到结尾字就没了；界面按估算容量的两倍设置。
     */
    private var readWindow: Int = ReaderPager.DEFAULT_WINDOW_CHARS
    /** 当前页在全文里的起点。翻页就是拿它当锚点往前走。 */
    private var pageStart: Int = 0
    /** 当前页还没被截断的原文，界面量完回报实际消费了多少。 */
    private var pageText: String = ""
    /** 当前页实测消费的原文长度；0 表示界面还没量。 */
    private var pageConsumed: Int = 0
    /** 翻过的页起点，往回翻时直接取，不必重新量。 */
    private val pageStarts = ArrayList<Int>()
    private var pageIndex: Int = 0
    /** 当前页正文里有一张图还没展示：下一屏先给图，再接着往后走。 */
    private var pendingPicture: PictureRef? = null
    private val shownPictures = HashSet<Int>()
    /** 插图解码缓存：按路径存，容量很小——同时只可能看到一两张。 */
    private val pictureCache = object : LinkedHashMap<String, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>): Boolean =
            size > MAX_CACHED_PICTURES
    }
    private var chapters: List<ReaderChapter> = emptyList()
    private var title: String = ""

    /** 滚动模式顶部的细进度线；翻页模式不读它。 */
    private val _scrollFraction = MutableStateFlow(0f)
    val scrollFraction: StateFlow<Float> = _scrollFraction.asStateFlow()

    /**
     * 滚动模式的块缓存。访问顺序链表，超过上限就丢最久没用的一块——
     * 来回滚动时不至于每次都去读磁盘。
     */
    private val chunkCache = object : LinkedHashMap<Int, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>): Boolean =
            size > MAX_CACHED_CHUNKS
    }
    private val chunkLock = Mutex()
    private var pendingSave: Job? = null

    init {
        viewModelScope.launch { open() }
    }

    private suspend fun open() {
        _state.value = ReaderUiState.Loading
        val book = repository.find(bookId)
        if (book == null) {
            _state.value = ReaderUiState.Failed(ReaderException.Reason.FILE_MISSING)
            return
        }
        title = book.title
        repository.markOpened(bookId, System.currentTimeMillis())

        val created = engineFactory(book)
        if (created == null) {
            _state.value = ReaderUiState.Unsupported(book.format)
            return
        }
        engine = created

        try {
            created.open(book)
        } catch (error: ReaderException) {
            _state.value = ReaderUiState.Failed(error.reason)
            return
        }

        val paginated = created as? PaginatedEngine
        if (paginated == null) {
            _state.value = ReaderUiState.Unsupported(book.format)
            return
        }

        chapters = created.loadOutline().mapNotNull { item ->
            // 目录项的位置可能是 Txt 偏移，也可能是 Epub 的 href：统一由引擎换算成全书偏移。
            val offset = paginated.charOffsetOf(item.location) ?: return@mapNotNull null
            ReaderChapter(title = item.title, charStart = offset)
        }
        if (chapters.isEmpty()) {
            _state.value = ReaderUiState.Failed(ReaderException.Reason.EMPTY_CONTENT)
            return
        }
        charCount = paginated.charCount
        pictures = (paginated as? PictureSource)?.pictures.orEmpty()
        val restored = created.restoreProgress()?.let(paginated::charOffsetOf) ?: 0
        pageStart = restored.coerceIn(0, maxOf(0, charCount - 1))
        pageStarts.clear()
        pageIndex = 0
        pendingPicture = null
        shownPictures.clear()
        render()
    }

    /** 重新读一次当前窗口；翻页、跳章、初次打开都走这里。 */
    private suspend fun render() = renderLock.withLock {
        val paginated = engine as? PaginatedEngine ?: return@withLock
        val text = paginated.readText(pageStart, readWindow)
        pageText = text
        pageConsumed = 0
        pendingPicture = null
        val chapter = chapters.lastOrNull { it.charStart <= pageStart } ?: chapters.firstOrNull()
        val atEnd = pageStart + text.length >= charCount
        val fraction = ScrollChunkMath.pageFraction(fraction = startFraction(), isLastPage = atEnd)
        paginated.positionOf(pageStart)?.let { paginated.saveProgress(it, fraction) }

        _state.value = ReaderUiState.Ready(
            title = title,
            chapterTitle = chapter?.title.orEmpty(),
            chapters = chapters,
            text = text,
            pageIndex = pageIndex,
            pageCount = estimatedPageCount(),
            fraction = fraction,
            canPrev = pageIndex > 0,
            canNext = !atEnd,
            lossyDecoding = paginated.lossyDecoding,
            charCount = charCount,
            anchorChar = pageStart,
        )
        _scrollFraction.value = fraction
    }

    private fun startFraction(): Float =
        if (charCount <= 0) 0f else (pageStart.toFloat() / charCount).coerceIn(0f, 1f)

    private fun estimatedPageCount(): Int =
        if (charCount <= 0) 0 else (charCount + readWindow - 1) / readWindow

    /**
     * 界面量完一屏后回报：这一页在原文里实际消费了多少字。
     *
     * 分页的真正依据是「文本排版器排出来多少」，不是估算。界面量完才知道下一页从哪开始，
     * 所以这里除了记账，还要顺手决定「这一页里有没有插图要单独占一屏」。
     */
    fun onPageMeasured(consumed: Int) {
        if (consumed <= 0) return
        pageConsumed = consumed.coerceAtMost(pageText.length)
        val ready = _state.value as? ReaderUiState.Ready ?: return
        val picture = pictures.firstOrNull {
            it.at >= pageStart && it.at < pageStart + pageConsumed && it.at !in shownPictures
        }
        pendingPicture = picture
        val hasMoreText = pageStart + pageConsumed < charCount
        // 总页数没法在打开时算准（要排完整个文件），但拿「刚量出来的这页字数」估计，
        // 比拿读取窗口估要贴近真实——读取窗口是两屏的量，用它算会把页数报成一半。
        val pages = if (pageConsumed > 0) {
            ((charCount + pageConsumed - 1) / pageConsumed).coerceAtLeast(1)
        } else {
            ready.pageCount
        }
        _state.value = ready.copy(
            pageIndex = pageIndex,
            pageCount = pages,
            canNext = hasMoreText || picture != null,
            fraction = ScrollChunkMath.pageFraction(
                fraction = startFraction(),
                isLastPage = !hasMoreText,
            ),
        )
    }

    /**
     * 界面按当前字号/行距/边距算出的读取窗口（要比一屏容量大）。
     * 字号变大时窗口跟着变小，早读的正文才不至于白读；变了就补一次读取。
     */
    fun setReadWindow(chars: Int) {
        val next = chars.coerceIn(MIN_READ_WINDOW, MAX_READ_WINDOW)
        if (next == readWindow) return
        readWindow = next
        if (pageText.length < next && pageStart + pageText.length < charCount) {
            viewModelScope.launch { render() }
        }
    }

    fun nextPage() {
        val ready = _state.value as? ReaderUiState.Ready ?: return
        // 已经在插图屏上：再点「下一页」由 UI 的左右手势决定回正文，这里不重复推进。
        if (ready.picture != null) return
        pendingPicture?.let { ref ->
            shownPictures.add(ref.at)
            pendingPicture = null
            viewModelScope.launch { showPicture(ref) }
            return
        }
        val consumed = if (pageConsumed > 0) pageConsumed else pageText.length
        if (consumed <= 0 || pageStart + consumed >= charCount) return
        pageStarts.add(pageStart)
        pageIndex++
        pageStart += consumed
        viewModelScope.launch { render() }
    }

    fun prevPage() {
        val ready = _state.value as? ReaderUiState.Ready ?: return
        if (ready.picture != null) {
            // 从插图屏退回它所属的那一页正文。
            viewModelScope.launch { render() }
            return
        }
        when {
            pageStarts.isNotEmpty() -> {
                pageStart = pageStarts.removeAt(pageStarts.lastIndex)
                if (pageIndex > 0) pageIndex--
            }

            pageStart > 0 -> {
                // 没走过的页可退：按读取窗口往回退一格。宁可多看到一点已读内容，也绝不跳字。
                pageStart = (pageStart - readWindow).coerceAtLeast(0)
                pageIndex = 0
            }

            else -> return
        }
        viewModelScope.launch { render() }
    }

    fun goToChapter(index: Int) {
        val target = chapters.getOrNull(index) ?: return
        pageStart = target.charStart.coerceIn(0, maxOf(0, charCount - 1))
        pageStarts.clear()
        pageIndex = 0
        viewModelScope.launch { render() }
    }

    /** 正文里夹着的插图：单独占一屏，位置在它所属正文页之后。 */
    private suspend fun showPicture(ref: PictureRef) {
        val picture = decodePicture(ref)
        if (picture == null) {
            // 图解不出来就跳过，别留一屏空白。
            render()
            return
        }
        val paginated = engine as? PaginatedEngine ?: return
        val fraction = if (charCount <= 0) 0f else (ref.at.toFloat() / charCount).coerceIn(0f, 1f)
        paginated.positionOf(ref.at)?.let { paginated.saveProgress(it, fraction) }
        _state.value = ReaderUiState.Ready(
            title = title,
            chapterTitle = chapters.lastOrNull { it.charStart <= ref.at }?.title.orEmpty(),
            chapters = chapters,
            text = "",
            pageIndex = pageIndex,
            pageCount = estimatedPageCount(),
            fraction = fraction,
            canPrev = true,
            canNext = pageStart + pageConsumed < charCount,
            lossyDecoding = paginated.lossyDecoding,
            picture = picture.bitmap,
            pictureCaption = picture.caption,
            charCount = charCount,
            anchorChar = ref.at,
        )
        _scrollFraction.value = fraction
    }

    /** 解一张插图：命中缓存就不碰磁盘；解码按最长边降采样，别让一张 4000px 的图吃掉几十兆。 */
    private suspend fun decodePicture(ref: PictureRef): ReaderPicture? {
        pictureCache[ref.path]?.let { return ReaderPicture(it, ref.alt) }
        val source = engine as? PictureSource ?: return null
        val bytes = source.pictureBytes(ref.path) ?: return null
        val bitmap = withContext(Dispatchers.Default) { decodeScaled(bytes) } ?: return null
        pictureCache[ref.path] = bitmap
        return ReaderPicture(bitmap, ref.alt)
    }

    /** 滚动模式：取出落在这一块里的插图并解码，供块内渲染。 */
    suspend fun picturesInChunk(
        chunkIndex: Int,
        chunkChars: Int = ScrollChunkMath.CHUNK_CHARS,
    ): List<ReaderPicture> {
        if (pictures.isEmpty()) return emptyList()
        val start = chunkIndex * chunkChars
        val end = start + chunkChars
        val hits = pictures.filter { it.at >= start && it.at < end }
        if (hits.isEmpty()) return emptyList()
        return hits.mapNotNull { decodePicture(it) }
    }

    /**
     * 滚动模式取一块正文。命中缓存直接返回，否则让引擎读一次并缓存。
     *
     * 这里不在锁里做 IO：同一块被两个 item 同时请求时最多重复读一次，
     * 而阻塞住整张缓存表的代价要大得多。
     */
    suspend fun textChunk(index: Int, chunkChars: Int = ScrollChunkMath.CHUNK_CHARS): String {
        chunkLock.withLock { chunkCache[index] }?.let { return it }
        val paginated = engine as? PaginatedEngine ?: return ""
        val text = paginated.readText(index * chunkChars, chunkChars)
        chunkLock.withLock { chunkCache[index] = text }
        return text
    }

    /**
     * 滚动时汇报可见位置的字符偏移：更新进度线，并防抖写库。
     *
     * 为什么要防抖：滚动会连着触发几十次，每次都写一次 Room 既浪费也不必要；
     * 用户停下 300ms 之后写一次，退出时 ViewModel 被清掉之前还会再落一次。
     */
    fun onScrollPosition(charOffset: Int, charCount: Int, atEnd: Boolean = false) {
        val fraction = ScrollChunkMath.fraction(charOffset, maxOf(charCount, this.charCount), atEnd)
        _scrollFraction.value = fraction
        val paginated = engine as? PaginatedEngine ?: return
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            paginated.positionOf(charOffset)?.let { paginated.saveProgress(it, fraction) }
        }
    }

    /** 退出阅读页时立刻落一次，不等防抖。 */
    fun flushScrollProgress(charOffset: Int, charCount: Int, atEnd: Boolean = false) {
        val paginated = engine as? PaginatedEngine ?: return
        pendingSave?.cancel()
        val fraction = ScrollChunkMath.fraction(charOffset, charCount, atEnd)
        viewModelScope.launch {
            paginated.positionOf(charOffset)?.let { paginated.saveProgress(it, fraction) }
        }
    }

    /** 一屏的种类。 */
    companion object {
        private const val MAX_CACHED_CHUNKS = 24

        /** 一次读取量的上下限：太小会一页读两次，太大会把长文按秒级复制。 */
        private const val MIN_READ_WINDOW = 400
        private const val MAX_READ_WINDOW = 6_000
        private const val MAX_CACHED_PICTURES = 6
        private const val SAVE_DEBOUNCE_MS = 300L

        /** 插图解码后的最长边上限：约合 1600px，够满屏显示，又不至于把内存吃穿。 */
        private const val MAX_PICTURE_EDGE_PX = 1600

        /** 按最长边做 2 的幂降采样。解码器只认 2 的幂，给别的值会向下取整。 */
        private fun decodeScaled(bytes: ByteArray): ImageBitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_PICTURE_EDGE_PX ||
                bounds.outHeight / sample > MAX_PICTURE_EDGE_PX
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            return runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }.getOrNull()
        }


        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    repository = container.bookRepository,
                    engineFactory = container::createEngine,
                )
            }
        }
    }

    override fun onCleared() {
        engine?.close()
        engine = null
    }
}
