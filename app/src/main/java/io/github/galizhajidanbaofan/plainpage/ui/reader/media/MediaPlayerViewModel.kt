package io.github.galizhajidanbaofan.plainpage.ui.reader.media

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.github.galizhajidanbaofan.plainpage.data.cover.CoverStore
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaPlayback
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** 媒体播放页状态。 */
sealed interface MediaUiState {

    data object Loading : MediaUiState

    data class Failed(val reason: ReaderException.Reason) : MediaUiState

    data class Ready(
        val kind: MediaKind,
        val title: String,
        val author: String?,
        val coverPath: String?,
        val durationMs: Long,
        val positionMs: Long,
        val isPlaying: Boolean,
        val speed: Float,
        /** 画面宽高比（宽/高）；音频也留着，UI 用它撑占位高度。 */
        val aspect: Float,
    ) : MediaUiState {

        val fraction: Float get() = MediaPlayback.fraction(positionMs, durationMs)
    }
}

/**
 * 媒体（有声书 / 视频）的播放状态。
 *
 * 与文本阅读页的区别：进度坐标是「毫秒」而不是「字符偏移」，所以这里直接持有
 * ExoPlayer 而不是走 ReaderEngine；共同点是「退出即写库、重进即恢复」这套约定。
 *
 * 线程约定：ExoPlayer 只在主线程创建、操作；读写文件与封面在 IO 线程。
 */
class MediaPlayerViewModel(
    private val bookId: Long,
    private val repository: BookRepository,
    private val appContext: Context,
    private val coverStore: CoverStore,
) : ViewModel() {

    private val _state = MutableStateFlow<MediaUiState>(MediaUiState.Loading)
    val state: StateFlow<MediaUiState> = _state.asStateFlow()

    /** 视频画面用。音频时为 null（不挂 Surface，省一份渲染开销）。 */
    var player: ExoPlayer? = null
        private set

    private var durationMs = 0L
    private var lastSavedPosition = -1L
    private var lastSavedAt = 0L
    private var speed = 1.0f
    private var ticker: Job? = null

    init {
        viewModelScope.launch { open() }
    }

    private suspend fun open() {
        val book = repository.find(bookId)
        if (book == null) {
            _state.value = MediaUiState.Failed(ReaderException.Reason.FILE_MISSING)
            return
        }
        repository.markOpened(bookId, System.currentTimeMillis())
        val file = File(book.localPath)
        if (!file.isFile) {
            _state.value = MediaUiState.Failed(ReaderException.Reason.FILE_MISSING)
            return
        }
        val kind = book.format.mediaKind
        if (kind == null) {
            _state.value = MediaUiState.Failed(ReaderException.Reason.UNKNOWN)
            return
        }

        // 播放器必须建在主线程；viewModelScope 默认就是 Main.immediate。
        val created = ExoPlayer.Builder(appContext).build().apply {
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
        }
        player = created
        viewModelScope.launch { ensureCover(book, kind) }
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                publish(created, kind, book)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // 时长要等 READY 才准：有些容器要解析完索引才有 duration。
                if (playbackState == Player.STATE_READY) {
                    durationMs = created.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
                }
                if (playbackState == Player.STATE_ENDED) {
                    savePosition(created.duration)
                }
                publish(created, kind, book)
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.value = MediaUiState.Failed(ReaderException.Reason.CORRUPTED)
            }
        })

        // 恢复进度：只在旧记录的上界内夹紧（文件被替换成更短的版本时不越界）。
        val restored = (book.readingLocation as? ReadingLocation.Media)
            ?.let { MediaPlayback.clampPosition(it.positionMs, it.durationMs) }
            ?: 0L
        if (restored > 0L) {
            created.seekTo(restored)
        }
        lastSavedPosition = restored

        publish(created, kind, book, book.coverPath)
        startTicker(created, kind, book)
    }

    private fun publish(
        created: ExoPlayer,
        kind: MediaKind,
        book: Book,
        coverPath: String? = (book.coverPath),
    ) {
        val duration = created.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
        if (duration > 0L) durationMs = duration
        val position = MediaPlayback.clampPosition(created.currentPosition, durationMs)
        val aspect = if (kind == MediaKind.VIDEO) {
            val size = created.videoSize
            if (size.width > 0 && size.height > 0) {
                size.width.toFloat() / size.height.toFloat()
            } else {
                DEFAULT_VIDEO_ASPECT
            }
        } else {
            COVER_ASPECT
        }
        _state.value = MediaUiState.Ready(
            kind = kind,
            title = book.title,
            author = book.author,
            coverPath = coverPath,
            durationMs = durationMs,
            positionMs = position,
            isPlaying = created.isPlaying,
            speed = speed,
            aspect = aspect,
        )
    }

    private fun startTicker(created: ExoPlayer, kind: MediaKind, book: Book) {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                if (player == null) break
                publish(created, kind, book)
                if (created.isPlaying) {
                    maybeSave(created.currentPosition)
                }
            }
        }
    }

    fun togglePlay() {
        val created = player ?: return
        if (created.isPlaying) created.pause() else created.play()
    }

    fun seekTo(positionMs: Long) {
        val created = player ?: return
        val target = MediaPlayback.clampPosition(positionMs, durationMs)
        created.seekTo(target)
        savePosition(target)
    }

    fun seekBy(deltaMs: Long) {
        val created = player ?: return
        seekTo(MediaPlayback.seekTarget(created.currentPosition, deltaMs, durationMs))
    }

    fun cycleSpeed() {
        speed = MediaPlayback.nextSpeed(speed)
        player?.setPlaybackSpeed(speed)
        val current = _state.value
        if (current is MediaUiState.Ready) {
            _state.value = current.copy(speed = speed)
        }
    }

    /** 每隔几秒落一次库，避免频繁写磁盘，又不会因为进程被杀丢太多进度。 */
    private fun maybeSave(positionMs: Long) {
        if (positionMs <= 0L) return
        val now = System.currentTimeMillis()
        if (now - lastSavedAt < SAVE_INTERVAL_MS) return
        savePosition(positionMs)
    }

    private fun savePosition(positionMs: Long) {
        if (durationMs <= 0L) return
        val clamped = MediaPlayback.clampPosition(positionMs, durationMs)
        if (clamped == lastSavedPosition) return
        lastSavedPosition = clamped
        lastSavedAt = System.currentTimeMillis()
        viewModelScope.launch {
            repository.saveLocation(bookId, ReadingLocation.Media(clamped, durationMs))
        }
    }

    /** 退出时立刻落库（不等 5 秒间隔）。 */
    fun flushProgress() {
        val created = player ?: return
        savePosition(created.currentPosition)
    }

    /** 封面在导入时已抽好；这里只在缺失时补一次（老数据或导入时失败的书）。 */
    private suspend fun ensureCover(book: Book, kind: MediaKind) {
        if (!book.coverPath.isNullOrBlank()) return
        val file = File(book.localPath)
        if (!file.isFile) return
        val path = coverStore.extractFromMedia(file, isVideo = kind == MediaKind.VIDEO) ?: return
        repository.setCover(book.id, path)
    }

    override fun onCleared() {
        flushProgress()
        ticker?.cancel()
        player?.release()
        player = null
    }

    companion object {
        private const val TICK_MS = 500L
        private const val SAVE_INTERVAL_MS = 5_000L
        private const val DEFAULT_VIDEO_ASPECT = 16f / 9f

        /** 音频封面按方形，占位高度用。 */
        const val COVER_ASPECT = 1f

        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MediaPlayerViewModel(
                        bookId = bookId,
                        repository = container.bookRepository,
                        appContext = container.applicationContext,
                        coverStore = container.coverStore,
                    )
                }
            }
    }
}
