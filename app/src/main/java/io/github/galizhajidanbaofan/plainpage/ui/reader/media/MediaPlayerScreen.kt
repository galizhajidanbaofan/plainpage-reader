package io.github.galizhajidanbaofan.plainpage.ui.reader.media

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaChapter
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaPlayback
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.SleepTimer
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.ui.format.label
import io.github.galizhajidanbaofan.plainpage.ui.components.IosNavBar
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

private val PAGE_MARGIN = 22.dp

/**
 * 媒体播放页（有声书 / 视频）。
 *
 * 布局沿用纸黑那套：没有图标、没有卡片投影，只有字、发丝线和一个强调色。
 * 音频是「封面 + 时间 + 一条细进度线 + 三个文字按钮」；视频把画面放进 16:9 的框，
 * 同一个控制条叠在下面。
 */
@Composable
fun MediaPlayerScreen(
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: MediaPlayerViewModel = viewModel(
        key = "media-player-$bookId",
        factory = MediaPlayerViewModel.factory(bookId, container),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    // 后台播放的媒体通知在 Android 13+ 需要运行时授权；不给也能播，只是没有通知。
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            val granted = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val coverPath = (state as? MediaUiState.Ready)?.coverPath
    val cover by produceState<ImageBitmap?>(initialValue = null, coverPath) {
        value = coverPath?.let { path ->
            container.coverStore.load(path)?.asImageBitmap()
        }
    }

    MediaPlayerContent(
        state = state,
        player = viewModel.player,
        cover = cover,
        onBack = onBack,
        onTogglePlay = viewModel::togglePlay,
        onSeekTo = viewModel::seekTo,
        onSeekBy = viewModel::seekBy,
        onCycleSpeed = viewModel::cycleSpeed,
        onToggleSubtitles = viewModel::toggleSubtitles,
        onChapter = viewModel::seekToChapter,
        onCycleSleepTimer = viewModel::cycleSleepTimer,
        modifier = modifier,
    )
}

/**
 * 纯展示层：不建播放器、不读数据库，只吃一个状态。
 * 截图测试与 UI 测试都直接调它，不需要真的解码音频。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPlayerContent(
    state: MediaUiState,
    player: Player?,
    cover: ImageBitmap?,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onChapter: (Int) -> Unit,
    onCycleSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
    /** 仅供预览/截图：直接展开目录面板。运行时永远从关闭开始。 */
    chaptersInitiallyOpen: Boolean = false,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var chaptersOpen by rememberSaveable { mutableStateOf(chaptersInitiallyOpen) }

    Surface(color = tokens.paper, modifier = modifier.fillMaxSize()) {
        // 同阅读页：边到边时内容会画进导航条，三键导航的机型会被整条盖住。
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            MediaHeader(
                state = state,
                onBack = onBack,
                onCycleSpeed = onCycleSpeed,
            )
            HorizontalDivider(thickness = 1.dp, color = tokens.divider)
            when (state) {
                MediaUiState.Loading -> CenteredMessage(stringResource(R.string.media_preparing))
                is MediaUiState.Failed -> CenteredMessage(state.reason.message())
                is MediaUiState.Ready -> {
                    if (state.kind == MediaKind.VIDEO) {
                        VideoBody(
                            state, player, onTogglePlay, onSeekTo, onSeekBy, onToggleSubtitles,
                            onOpenChapters = { chaptersOpen = true },
                            onCycleSleepTimer = onCycleSleepTimer,
                        )
                    } else {
                        AudioBody(
                            state, cover, onTogglePlay, onSeekTo, onSeekBy, onToggleSubtitles,
                            onOpenChapters = { chaptersOpen = true },
                            onCycleSleepTimer = onCycleSleepTimer,
                        )
                    }
                }
            }
        }
    }

    if (chaptersOpen) {
        val chapters = (state as? MediaUiState.Ready)?.chapters.orEmpty()
        ModalBottomSheet(
            onDismissRequest = { chaptersOpen = false },
            sheetState = sheetState,
            containerColor = tokens.paper,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.reader_toc),
                        style = styles.tocTitle,
                        color = tokens.textPrimary,
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = stringResource(R.string.reader_kicker_chapters, chapters.size),
                        style = styles.kicker,
                        color = tokens.textSecondary,
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = PAGE_MARGIN),
                    color = tokens.divider,
                    thickness = 1.dp,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    itemsIndexed(items = chapters, key = { index, _ -> index }) { index, chapter ->
                        val current = (state as? MediaUiState.Ready)?.chapterIndex == index
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        chaptersOpen = false
                                        onChapter(index)
                                    }
                                    .padding(horizontal = PAGE_MARGIN, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = chapter.title,
                                    style = styles.tocChapter,
                                    color = if (current) tokens.accent else tokens.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = MediaPlayback.formatClock(chapter.startMs),
                                    style = styles.tocPage,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                            if (index != chapters.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = PAGE_MARGIN),
                                    color = tokens.divider,
                                    thickness = 1.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaHeader(
    state: MediaUiState,
    onBack: () -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val ready = state as? MediaUiState.Ready
    val title = ready?.title ?: stringResource(R.string.app_name)
    val subtitle = ready?.author ?: when (ready?.kind) {
        MediaKind.VIDEO -> stringResource(R.string.media_kicker_video)
        MediaKind.AUDIO -> stringResource(R.string.media_kicker_audio)
        null -> null
    }

    IosNavBar(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
        backLabel = stringResource(R.string.action_back),
        trailing = {
            Text(
                text = MediaPlayback.speedLabel(ready?.speed ?: 1.0f),
                style = styles.navTitle,
                color = tokens.accent,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(min = 56.dp)
                    .clickable(onClick = onCycleSpeed)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
    )
}

@Composable
private fun AudioBody(
    state: MediaUiState.Ready,
    cover: ImageBitmap?,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleSubtitles: () -> Unit,
    onOpenChapters: () -> Unit,
    onCycleSleepTimer: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val shape = RoundedCornerShape(3.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = PAGE_MARGIN),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(48.dp))
        Box(
            modifier = Modifier
                .size(240.dp)
                .clip(shape)
                .background(tokens.coverWash)
                .border(1.dp, tokens.divider, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                Image(
                    bitmap = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 没有内嵌封面时退回首字：与书架占位同一套视觉语言。
                Text(
                    text = state.title.take(2),
                    style = styles.emptyTitle,
                    color = tokens.accent,
                )
            }
        }
        Spacer(modifier = Modifier.height(30.dp))
        Text(
            text = state.title,
            style = styles.screenTitle,
            color = tokens.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (!state.author.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.author,
                style = styles.meta,
                color = tokens.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(44.dp))
        MediaControls(
            state = state,
            onTogglePlay = onTogglePlay,
            onSeekTo = onSeekTo,
            onSeekBy = onSeekBy,
        )
        SubtitleToggle(state, onToggleSubtitles)
        MediaExtras(state, onOpenChapters, onCycleSleepTimer)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoBody(
    state: MediaUiState.Ready,
    player: Player?,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleSubtitles: () -> Unit,
    onOpenChapters: () -> Unit,
    onCycleSleepTimer: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val context = LocalContext.current

    // 返回键与返回手势走同一条路：视频先进画中画（不影响播放），再按一次才退出阅读页。
    BackHandler(enabled = canEnterPictureInPicture(context)) {
        enterPictureInPicture(context, state.aspect)
    }

    // 用户把应用切到桌面/后台（手势上滑回主屏、按 Home）时自动进画中画：
    // 「离开应用」不等于「结束播放」，视频应该继续在小窗里走。
    val latestAspect by rememberUpdatedState(state.aspect)
    val isVideo = state.kind == MediaKind.VIDEO
    DisposableEffect(context, isVideo) {
        if (!isVideo) {
            onDispose { }
        } else {
            val handle = AppLeaveHooks.add { enterPictureInPicture(context, latestAspect) }
            onDispose { handle.close() }
        }
    }


    Column(modifier = Modifier.fillMaxSize()) {
        // 舞台占满「控制条之外」的全部空间，背景纯黑；按视频真实宽高比居中 fit。
        // 居中 letterbox。不自己算舞台尺寸：容器元数据不可靠（竖屏录像常写成
        // 1920×1080 + rotation=90），算错就会把画面拉扁或裁掉，正是之前竖屏播放比例不对的原因。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (player != null) {
                // 用官方的 PlayerView + RESIZE_MODE_FIT：解码尺寸、旋转角、非方像素都由它自己算，
                // 画面按原始比例居中、多余部分留黑边。之前用 PlayerSurface 直接铺满，
                // Surface 多大画面就拉成多大，横竖视频都会被拉伸（用户实测）。
                AndroidView(
                    factory = { context ->
                        PlayerView(context).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            setBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { view -> view.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!state.subtitle.isNullOrBlank()) {
                Text(
                    text = state.subtitle,
                    style = styles.meta,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PAGE_MARGIN, vertical = 28.dp),
        ) {
            MediaControls(
                state = state,
                onTogglePlay = onTogglePlay,
                onSeekTo = onSeekTo,
                onSeekBy = onSeekBy,
            )
            SubtitleToggle(state, onToggleSubtitles)
            MediaExtras(state, onOpenChapters, onCycleSleepTimer)
        }
        Spacer(modifier = Modifier.weight(1f, fill = true))
        Box(modifier = Modifier.height(2.dp).fillMaxWidth().background(tokens.divider))
    }
}

/**
 * 控制条下面的一行「附加功能」：目录（有章节才出现）与睡眠定时。
 * 和字幕开关放在一起，都是文字按钮，没有图标。
 */
@Composable
private fun MediaExtras(
    state: MediaUiState.Ready,
    onOpenChapters: () -> Unit,
    onCycleSleepTimer: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.chapters.isNotEmpty()) {
            Text(
                text = stringResource(R.string.reader_toc),
                style = styles.meta,
                color = tokens.accent,
                modifier = Modifier.pointerInput(Unit) { detectTapGestures { onOpenChapters() } },
            )
        }
        Text(
            text = SleepTimer.label(state.sleepMinutes),
            style = styles.meta,
            color = if (state.sleepMinutes != null) tokens.accent else tokens.textSecondary,
            modifier = Modifier.pointerInput(Unit) { detectTapGestures { onCycleSleepTimer() } },
        )
        if (state.sleepMinutes != null && state.sleepRemainingMs > 0L) {
            Text(
                text = SleepTimer.remainingLabel(state.sleepRemainingMs),
                style = styles.meta,
                color = tokens.textSecondary,
            )
        }
    }
}

/** 有字幕轨时才出现的一行开关；关掉后 Media3 直接禁用文本轨。 */
@Composable
private fun SubtitleToggle(
    state: MediaUiState.Ready,
    onToggleSubtitles: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    if (!state.hasSubtitles) return
    Text(
        text = if (state.subtitlesEnabled) {
            stringResource(R.string.media_subtitles_on)
        } else {
            stringResource(R.string.media_subtitles_off)
        },
        style = styles.meta,
        color = tokens.textSecondary,
        modifier = Modifier
            .padding(top = 18.dp)
            .pointerInput(Unit) { detectTapGestures { onToggleSubtitles() } },
    )
}

@Composable
private fun MediaControls(
    state: MediaUiState.Ready,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val density = LocalDensity.current

    Column(modifier = Modifier.fillMaxWidth()) {
        val chapter = state.chapters.getOrNull(state.chapterIndex)
        if (chapter != null) {
            Text(
                text =chapter.title,
                style = styles.kicker,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Text(
            text = stringResource(
                R.string.media_time_of,
                MediaPlayback.formatClock(state.positionMs),
                MediaPlayback.formatClock(state.durationMs),
            ),
            style = styles.meta,
            color = tokens.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SeekLine(
            fraction = state.fraction,
            onSeekToFraction = { fraction -> onSeekTo(seekTargetOf(fraction, state.durationMs)) },
        )
        Spacer(modifier = Modifier.height(26.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlLabel(stringResource(R.string.media_back15)) { onSeekBy(-MediaPlayback.SEEK_STEP_MS) }
            Icon(
                imageVector = if (state.isPlaying) IosIcons.Pause else IosIcons.Play,
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.media_pause else R.string.media_play,
                ),
                tint = tokens.accent,
                modifier = Modifier
                    .size(34.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(onClick = onTogglePlay)
                    .padding(4.dp),
            )
            ControlLabel(stringResource(R.string.media_forward15)) { onSeekBy(MediaPlayback.SEEK_STEP_MS) }
        }
        Spacer(modifier = Modifier.height(density.density.dp))
    }
}

private fun seekTargetOf(fraction: Float, durationMs: Long): Long {
    if (durationMs <= 0L) return 0L
    return MediaPlayback.clampPosition((durationMs * fraction.coerceIn(0f, 1f)).toLong(), durationMs)
}

/** 2dp 的进度线：点哪跳哪，横向拖动连续跳。 */
@Composable
private fun SeekLine(
    fraction: Float,
    onSeekToFraction: (Float) -> Unit,
) {
    val tokens = LocalThemeTokens.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .pointerInput(Unit) {
                // PointerInputScope.size 是布局后的实测尺寸，比 remember 一个变量更可靠
                detectTapGestures { offset ->
                    onSeekToFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onSeekToFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        onSeekToFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        HorizontalDivider(thickness = 2.dp, color = tokens.divider)
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(2.dp)
                .background(tokens.accent),
        )
    }
}

@Composable
private fun ControlLabel(
    text: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Text(
        text = text,
        style = if (accent) styles.screenTitle else styles.meta,
        color = if (accent) tokens.accent else tokens.textPrimary,
        modifier = Modifier
            .padding(vertical = 6.dp)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
    )
}

@Composable
private fun CenteredMessage(text: String) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = styles.meta,
            color = tokens.textSecondary,
            modifier = Modifier.padding(horizontal = PAGE_MARGIN),
        )
    }
}

private fun ReaderException.Reason.message(): String = when (this) {
    ReaderException.Reason.FILE_MISSING -> "文件不在了：可能被系统清理，或读取权限已失效"
    ReaderException.Reason.CORRUPTED -> "文件损坏或编码不受支持，播不了"
    ReaderException.Reason.UNSUPPORTED_ENCODING -> "编码不受支持"
    ReaderException.Reason.EMPTY_CONTENT -> "这个文件里没有可播放的内容"
    ReaderException.Reason.TOO_LARGE -> "文件太大，暂时打不开"
    ReaderException.Reason.UNKNOWN -> "打开失败：未知错误"
}
