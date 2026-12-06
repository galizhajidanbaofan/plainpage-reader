package io.github.galizhajidanbaofan.plainpage.ui.reader.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.galizhajidanbaofan.plainpage.data.cover.CoverStore
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaChapter
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaChapters
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaPlayback
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.SleepTimer
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.SubtitleSidecar
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import io.github.galizhajidanbaofan.plainpage.playback.MediaPlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        /** 当前这一帧要显示的字幕（可能多行）；没有就是 null。 */
        val subtitle: String? = null,
        /** 是否有可用字幕轨（外挂或内嵌）；没有就不显示字幕开关。 */
        val hasSubtitles: Boolean = false,
        val subtitlesEnabled: Boolean = true,
        /** 章节表；读不出来就是空列表，UI 不显示「目录」。 */
        val chapters: List<MediaChapter> = emptyList(),
        /** 当前所在章（0 基），没有章节为 -1。 */
        val chapterIndex: Int = -1,
        /** 睡眠定时（分钟）；null = 关闭。 */
        val sleepMinutes: Int? = null,
        /** 睡眠定时剩余毫秒；没设定时为 0。 */
        val sleepRemainingMs: Long = 0L,
    ) : MediaUiState {

        val fraction: Float get() = MediaPlayback.fraction(positionMs, durationMs)
    }
}

/**
 * 媒体（有声书 / 视频）的播放状态。
 *
 * 播放器本身活在 [MediaPlaybackService] 里（这样退出界面还能继续播、锁屏能控制），
 * 这里只持有 `MediaController` 遥控它；进度坐标是「毫秒」，与文本阅读页的字符偏移并行。
 *
 * 线程约定：Controller 在主线程创建与调用；读写文件、封面在 IO。
 */
class MediaPlayerViewModel(
    private val bookId: Long,
    private val repository: BookRepository,
    private val appContext: Context,
    private val coverStore: CoverStore,
) : ViewModel() {

    private val _state = MutableStateFlow<MediaUiState>(MediaUiState.Loading)
    val state: StateFlow<MediaUiState> = _state.asStateFlow()

    /** 视频画面用。连接成功前为 null。 */
    var player: Player? = null
        private set

    private var controller: MediaController? = null
    private var durationMs = 0L
    private var lastSavedPosition = -1L
    private var lastSavedAt = 0L
    private var speed = 1.0f
    private var subtitlesEnabled = true
    private var subtitleText: String? = null
    private var chapters: List<MediaChapter> = emptyList()
    private var sleepMinutes: Int? = null
    private var sleepEndsAtMs: Long? = null
    private var ticker: Job? = null

    init {
        viewModelScope.launch { open() }
    }

    private suspend fun open() {
        val book = repository.find(bookId)
        if (book == null) {
            fail(ReaderException.Reason.FILE_MISSING)
            return
        }
        repository.markOpened(bookId, System.currentTimeMillis())
        val file = File(book.localPath)
        if (!file.isFile) {
            fail(ReaderException.Reason.FILE_MISSING)
            return
        }
        val kind = book.format.mediaKind
        if (kind == null) {
            fail(ReaderException.Reason.UNKNOWN)
            return
        }

        viewModelScope.launch { ensureCover(book, kind) }
        chapters = withContext(Dispatchers.IO) { MediaChapters.read(file) }

        val sidecars = SubtitleSidecar.findFor(file)
        val mediaItem = buildMediaItem(file, sidecars.map { it.file }, book)

        val token = SessionToken(appContext, ComponentName(appContext, MediaPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                val created = runCatching { future.get() }.getOrNull()
                if (created == null) {
                    fail(ReaderException.Reason.CORRUPTED)
                    return@addListener
                }
                attach(created, mediaItem, book, kind)
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun buildMediaItem(file: File, subtitles: List<File>, book: Book): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(book.title)
                    .setArtist(book.author ?: "")
                    .build(),
            )
        if (subtitles.isNotEmpty()) {
            builder.setSubtitleConfigurations(
                subtitles.map { subtitle ->
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subtitle))
                        .setMimeType(mimeTypeOf(subtitle))
                        .setLanguage(languageOf(subtitle))
                        .setLabel(subtitle.name)
                        .build()
                },
            )
        }
        return builder.build()
    }

    private fun attach(created: MediaController, mediaItem: MediaItem, book: Book, kind: MediaKind) {
        controller = created
        player = created
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = publish(created, book, kind)

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = created.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
                    // 画面按真实比例缩放、多余部分补黑边：竖屏视频不再被拉扁。
                    applySubtitleSelection(created)
                }
                if (playbackState == Player.STATE_ENDED) {
                    subtitleText = null
                    savePosition(created.duration)
                }
                publish(created, book, kind)
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) = publish(created, book, kind)

            override fun onCues(cueGroup: CueGroup) {
                subtitleText = cueText(cueGroup).takeIf { subtitlesEnabled }
                publish(created, book, kind)
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.value = MediaUiState.Failed(ReaderException.Reason.CORRUPTED)
            }
        })

        created.setMediaItem(mediaItem)
        created.setPlaybackSpeed(speed)
        created.prepare()

        // 恢复进度：夹在旧记录的上界内，文件被换成更短的版本也不越界。
        val restored = (book.readingLocation as? ReadingLocation.Media)
            ?.let { MediaPlayback.clampPosition(it.positionMs, it.durationMs) }
            ?: 0L
        if (restored > 0L) created.seekTo(restored)
        lastSavedPosition = restored

        publish(created, book, kind, book.coverPath)
        startTicker(created, book, kind)
    }

    /** 字幕轨只在「用户开启」时打开；关掉时彻底禁用文本轨，省一次排版。 */
    private fun applySubtitleSelection(created: MediaController) {
        runCatching {
            created.trackSelectionParameters = created.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                .build()
        }
    }

    /** 当前选中的视频轨旋转角（Media3 把未旋转的宽高给 `videoSize`，旋转角度在 Format 里）。 */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun rotationDegreesOf(player: Player): Int {
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (index in 0 until group.length) {
                val rotation = group.getTrackFormat(index).rotationDegrees
                if (rotation != 0) return rotation
            }
        }
        return 0
    }

    private fun cueText(cueGroup: CueGroup): String? {
        val lines = cueGroup.cues.mapNotNull { cue -> cue.text?.toString()?.trim() }
            .filter { it.isNotEmpty() }
        return if (lines.isEmpty()) null else lines.joinToString("\n")
    }

    private fun publish(
        created: Player,
        book: Book,
        kind: MediaKind,
        coverPath: String? = book.coverPath,
    ) {
        val duration = created.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
        if (duration > 0L) durationMs = duration
        val position = MediaPlayback.clampPosition(created.currentPosition, durationMs)
        val aspect = if (kind == MediaKind.VIDEO) {
            // 竖屏录像常见「1920×1080 + rotation=90」，必须按旋转后的宽高比算，
            // 否则画面被塞进 16:9 扁框，看着就像竖屏视频放不出来。
            val size = created.videoSize
            MediaPlayback.videoAspect(size.width, size.height, rotationDegreesOf(created))
                ?: DEFAULT_VIDEO_ASPECT
        } else {
            COVER_ASPECT
        }
        val hasSubtitles = created.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
        val remaining = sleepEndsAtMs?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) } ?: 0L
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
            subtitle = subtitleText.takeIf { subtitlesEnabled },
            hasSubtitles = hasSubtitles,
            subtitlesEnabled = subtitlesEnabled,
            chapters = chapters,
            chapterIndex = MediaChapters.indexAt(chapters, position),
            sleepMinutes = sleepMinutes,
            sleepRemainingMs = remaining,
        )
    }

    private fun startTicker(created: Player, book: Book, kind: MediaKind) {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                if (controller == null) break
                publish(created, book, kind)
                if (created.isPlaying) maybeSave(created.currentPosition)
                val endsAt = sleepEndsAtMs
                if (endsAt != null && SystemClock.elapsedRealtime() >= endsAt) {
                    sleepEndsAtMs = null
                    sleepMinutes = null
                    if (created.isPlaying) created.pause()
                    publish(created, book, kind)
                }
            }
        }
    }

    fun togglePlay() {
        val created = controller ?: return
        if (created.isPlaying) created.pause() else created.play()
    }

    fun seekTo(positionMs: Long) {
        val created = controller ?: return
        val target = MediaPlayback.clampPosition(positionMs, durationMs)
        created.seekTo(target)
        savePosition(target)
    }

    fun seekBy(deltaMs: Long) {
        val created = controller ?: return
        seekTo(MediaPlayback.seekTarget(created.currentPosition, deltaMs, durationMs))
    }

    /** 跳到第 [index] 章（0 基）；越界忽略。 */
    fun seekToChapter(index: Int) {
        val chapter = chapters.getOrNull(index) ?: return
        seekTo(if (index == 0) 0L else chapter.startMs)
    }

    /**
     * 睡眠定时：关 → 15 → 30 → 45 → 60 → 关。
     * 到点由 ticker 暂停并清掉定时；切章节/快进不影响它，用户改主意再点一次即可。
     */
    fun cycleSleepTimer() {
        sleepMinutes = SleepTimer.next(sleepMinutes)
        sleepEndsAtMs = sleepMinutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
        val current = _state.value
        if (current is MediaUiState.Ready) {
            _state.value = current.copy(
                sleepMinutes = sleepMinutes,
                sleepRemainingMs = sleepEndsAtMs?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }
                    ?: 0L,
            )
        }
    }

    fun cycleSpeed() {
        speed = MediaPlayback.nextSpeed(speed)
        controller?.setPlaybackSpeed(speed)
        val current = _state.value
        if (current is MediaUiState.Ready) {
            _state.value = current.copy(speed = speed)
        }
    }

    /** 字幕开关；关掉时把已显示的字幕清空，不等下一帧 cue 事件。 */
    fun toggleSubtitles() {
        subtitlesEnabled = !subtitlesEnabled
        if (!subtitlesEnabled) subtitleText = null
        controller?.let(::applySubtitleSelection)
        val current = _state.value
        if (current is MediaUiState.Ready) {
            _state.value = current.copy(
                subtitlesEnabled = subtitlesEnabled,
                subtitle = subtitleText.takeIf { subtitlesEnabled },
            )
        }
    }

    /** 每隔几秒落一次库，避免频繁写盘，也不会因进程被杀丢太多进度。 */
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
        savePosition(controller?.currentPosition ?: return)
    }

    /** 封面在导入时已抽好；这里只在缺失时补一次。 */
    private suspend fun ensureCover(book: Book, kind: MediaKind) {
        if (!book.coverPath.isNullOrBlank()) return
        val file = File(book.localPath)
        if (!file.isFile) return
        val path = coverStore.extractFromMedia(file, isVideo = kind == MediaKind.VIDEO) ?: return
        repository.setCover(book.id, path)
    }

    private fun fail(reason: ReaderException.Reason) {
        _state.value = MediaUiState.Failed(reason)
    }

    override fun onCleared() {
        flushProgress()
        ticker?.cancel()
        controller?.release()
        controller = null
        player = null
    }

    companion object {
        private const val TICK_MS = 500L
        private const val SAVE_INTERVAL_MS = 5_000L
        private const val DEFAULT_VIDEO_ASPECT = 16f / 9f

        /** 音频封面按方形，占位高度用。 */
        const val COVER_ASPECT = 1f

        private val MIME_BY_EXTENSION = mapOf(
            "srt" to "application/x-subrip",
            "vtt" to "text/vtt",
            "ass" to "text/x-ssa",
            "ssa" to "text/x-ssa",
        )

        private fun mimeTypeOf(file: File): String =
            MIME_BY_EXTENSION[file.extension.lowercase()] ?: "application/x-subrip"

        private fun languageOf(file: File): String =
            file.nameWithoutExtension.substringAfterLast('.', "").lowercase()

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
