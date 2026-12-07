package io.github.galizhajidanbaofan.plainpage.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingFonts
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingTypography
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.components.IosNavBar
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints

/**
 * 阅读页入口：只为拿到 ViewModel 与状态，界面本身交给 [ReaderContent]。
 *
 * 这样拆开的好处是截图测试可以喂一个假的 Ready 状态，不需要真的打开文件。
 */
@Composable
fun ReaderScreen(
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: ReaderViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "reader-$bookId",
        factory = ReaderViewModel.factory(bookId, container),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scrollFraction by viewModel.scrollFraction.collectAsStateWithLifecycle()
    ReaderContent(
        state = state,
        onBack = onBack,
        onPrevPage = viewModel::prevPage,
        onNextPage = viewModel::nextPage,
        onChapter = viewModel::goToChapter,
        mode = LocalAppearance.current.readingMode,
        scrollFraction = scrollFraction,
        loadChunk = viewModel::textChunk,
        loadPictures = viewModel::picturesInChunk,
        onScrollPosition = viewModel::onScrollPosition,
        onFlushScroll = viewModel::flushScrollProgress,
        onWindowChange = viewModel::setReadWindow,
        modifier = modifier,
    )
}

/**
 * 阅读页只留三样东西：回到书的入口、当前这一章、以及「读到哪里」。
 * 上下各一条发丝线把正文框住，像纸页的天头地脚；其余全部让给字。
 *
 * 翻页方式由 [mode] 决定：
 * - [ReadingMode.PAGED]：固定字符窗口，左右轻点/左右滑动翻页，不响应上下滑动；
 * - [ReadingMode.SCROLL]：整本连续下滚，没有「上一页/下一页」这种东西。
 * 两种模式共用同一套进度坐标（字符偏移），所以随时切换都能接上。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderContent(
    state: ReaderUiState,
    onBack: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
    mode: ReadingMode = ReadingMode.PAGED,
    scrollFraction: Float = 0f,
    loadChunk: suspend (Int) -> String = { "" },
    loadPictures: suspend (Int) -> List<ReaderPicture> = { emptyList() },
    onScrollPosition: (Int, Int, Boolean) -> Unit = { _, _, _ -> },
    onFlushScroll: (Int, Int, Boolean) -> Unit = { _, _, _ -> },
    onWindowChange: (Int) -> Unit = {},
    onPageMeasured: (Int) -> Unit = {},
) {
    var tocOpen by rememberSaveable { mutableStateOf(false) }
    // 系统返回（手势/按键）也交给导航栈弹出，这样退场动画与应用内返回完全一致，
    // 而不会被系统当成「关掉 Activity」直接切走。
    BackHandler(enabled = true) {
        if (tocOpen) tocOpen = false else onBack()
    }
    val ready = state as? ReaderUiState.Ready
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current

    Surface(color = tokens.page, modifier = modifier.fillMaxSize()) {
        // 边到边模式下正文会一直画到导航条区域：三键导航的机型会用不透明导航条把最下面
        // 那一行盖掉，看起来就是「最后一行被裁了一半」。这里让整页停在导航条之上。
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            ReaderTopBar(
                title = ready?.title.orEmpty(),
                chapter = ready?.chapterTitle.orEmpty(),
                canOpenToc = ready != null && ready.chapters.isNotEmpty(),
                onBack = onBack,
                onOpenToc = { tocOpen = true },
            )
            HorizontalDivider(color = tokens.divider, thickness = 1.dp)
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val appearance = LocalAppearance.current
                val bodyStyle = ReadingTypography.bodyStyle(
                    ReadingFonts.apply(styles.readingBody, appearance.font),
                    appearance,
                )
                val density = LocalDensity.current
                val fontDp = with(density) { bodyStyle.fontSize.toDp().value }
                val lineDp = with(density) {
                    bodyStyle.lineHeightOrFallback().toDp().value
                }
                // 只在翻页模式下量窗口：滚动模式按固定字符块切，与屏幕尺寸无关。
                val horizontalMargin = ReadingTypography.pageMargin(appearance)
                val availableWidthDp = maxWidth.value - horizontalMargin * 2
                val availableHeightDp = maxHeight.value - PAGE_VERTICAL * 2
                LaunchedEffect(mode, availableWidthDp, availableHeightDp, fontDp, lineDp) {
                    // 字号/行距/边距一改，一屏能放的字数就变了，必须重新估窗口。
                    if (mode == ReadingMode.PAGED) {
                        // 估算值只用来决定「一次读多少字」，真正分页由界面实测（见 PageMeasure）。
                        // 读两倍的量，保证一页文字不会读到一半就没了。
                        onWindowChange(
                            PageWindow.estimate(availableWidthDp, availableHeightDp, fontDp, lineDp) * 2,
                        )
                    }
                }
                when (state) {
                    ReaderUiState.Loading -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = tokens.accent,
                    )

                    is ReaderUiState.Failed -> ReaderMessage(
                        text = failureText(state.reason),
                        modifier = Modifier.align(Alignment.Center),
                    )

                    is ReaderUiState.Unsupported -> ReaderMessage(
                        text = stringResource(R.string.reader_unsupported, state.format.name),
                        modifier = Modifier.align(Alignment.Center),
                    )

                    is ReaderUiState.Ready -> when (mode) {
                        ReadingMode.PAGED -> PagedBody(
                            ready = state,
                            onPrevPage = onPrevPage,
                            onNextPage = onNextPage,
                            onPageMeasured = onPageMeasured,
                        )

                        ReadingMode.SCROLL -> ScrollBody(
                            ready = state,
                            loadChunk = loadChunk,
                            loadPictures = loadPictures,
                            onScrollPosition = onScrollPosition,
                            onFlushScroll = onFlushScroll,
                        )
                    }
                }
            }
            if (ready != null) {
                ProgressLine(fraction = if (mode == ReadingMode.SCROLL) scrollFraction else ready.fraction)
            }
        }
    }

    if (tocOpen && ready != null) {
        ModalBottomSheet(
            onDismissRequest = { tocOpen = false },
            sheetState = sheetState,
            containerColor = tokens.card,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.reader_toc),
                        style = styles.tocTitle,
                        color = tokens.textPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.reader_kicker_chapters, ready.chapters.size),
                        style = styles.kicker,
                        color = tokens.textSecondary,
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 22.dp),
                    color = tokens.divider,
                    thickness = 1.dp,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    itemsIndexed(
                        items = ready.chapters,
                        key = { index, _ -> index },
                    ) { index, chapter ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        tocOpen = false
                                        onChapter(index)
                                    }
                                    .padding(horizontal = 22.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = chapter.title,
                                    style = styles.tocChapter,
                                    color = tokens.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val position = if (ready.charCount > 0) {
                                    ((chapter.charStart.toFloat() / ready.charCount) * 100f).roundToInt()
                                } else {
                                    0
                                }
                                Text(
                                    text = stringResource(R.string.reader_toc_percent, position),
                                    style = styles.tocPage,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                            if (index != ready.chapters.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 22.dp),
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
internal fun ReaderTopBar(
    title: String,
    chapter: String,
    canOpenToc: Boolean,
    onBack: () -> Unit,
    onOpenToc: () -> Unit,
) {
    IosNavBar(
        title = title,
        subtitle = chapter.ifEmpty { null },
        onBack = onBack,
        backLabel = stringResource(R.string.action_back),
        trailing = {
            if (canOpenToc) {
                Text(
                    text = stringResource(R.string.reader_toc),
                    style = LocalTextStyles.current.navTitle,
                    color = LocalThemeTokens.current.accent,
                    modifier = Modifier
                        .clickable(onClick = onOpenToc)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    )
}

/**
 * 「读到哪里」只剩一条 2dp 的墨线。
 *
 * 原来这里是「上一页 · 3/12 · 下一页」，但翻页已经交给手势，
 * 页数对读者没有意义——他要知道的是「还剩多少」，一条线的长度正好回答这个。
 */
@Composable
internal fun ProgressLine(fraction: Float) {
    val tokens = LocalThemeTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(tokens.divider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(tokens.accent),
        )
    }
}

/**
 * 翻页模式的一屏快照。
 *
 * 为什么要把这一屏的所有内容打成快照再交给 `AnimatedContent`：如果动画里直接读外层的
 * `ready`，翻页动画的两端会一起变成"新的一屏"，退场的那一屏就没了——看起来像硬切。
 */
private data class PageSnapshot(
    val index: Int,
    val text: String,
    val picture: ImageBitmap?,
    val caption: String?,
    val lossyHint: Boolean,
)

/**
 * 翻页模式的正文：一屏一窗口，左右轻点或左右滑动翻页。
 *
 * 上下滑动**故意不接**：这个模式里没有可滚动的内容，
 * 竖向手势留给系统（下拉通知栏、返回手势），比自作主张地"滚半页"更符合直觉。
 *
 * EPUB 里的插图占一整屏，排在它所属正文屏之后：图片不打断字符窗口，
 * 所以不会出现"图把正文挤出屏幕"的情况，代价只是图的上下文要往前翻一屏。
 */
@Composable
private fun PagedBody(
    ready: ReaderUiState.Ready,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onPageMeasured: (Int) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val appearance = LocalAppearance.current
    val bodyStyle = remember(appearance) {
        ReadingTypography.bodyStyle(ReadingFonts.apply(styles.readingBody, appearance.font), appearance)
    }
    val horizontalMargin = ReadingTypography.pageMargin(appearance).dp
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val measurer = rememberTextMeasurer()
    val lossyHint = stringResource(R.string.reader_lossy)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pageTurnGestures(
                swipeThreshold = swipeThreshold,
                onPrev = onPrevPage,
                onNext = onNextPage,
            ),
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { (maxWidth - horizontalMargin * 2).roundToPx() }
        // 底部再让出一点余量：设备的字体度量、行高取整都可能比测量时多出零点几像素，
        // 没有这点余量时最后一行会被屏边啃掉一条。
        val heightPx = with(density) {
            (maxHeight - (PAGE_VERTICAL * 2).dp - BOTTOM_SAFETY).roundToPx()
        }
        // 顶部那行「编码可能有误」提示会吃掉一行高度，量正文前先扣掉。
        val hintPx = remember(lossyHint, widthPx) {
            measurer.measure(
                text = lossyHint,
                style = styles.meta,
                constraints = Constraints(maxWidth = widthPx),
            ).size.height + with(density) { 14.dp.roundToPx() }
        }

        AnimatedContent(
            targetState = PageSnapshot(
                index = ready.pageIndex,
                text = ready.text,
                picture = ready.picture,
                caption = ready.pictureCaption,
                lossyHint = ready.lossyDecoding,
            ),
            transitionSpec = {
                val forward = targetState.index >= initialState.index
                val enter = slideInHorizontally(animationSpec = tween(220)) { width ->
                    if (forward) width / 4 else -width / 4
                } + fadeIn(animationSpec = tween(160))
                val exit = slideOutHorizontally(animationSpec = tween(160)) { width ->
                    if (forward) -width / 4 else width / 4
                } + fadeOut(animationSpec = tween(120))
                enter togetherWith exit
            },
            label = "page-turn",
        ) { page ->
            if (page.picture != null) {
                PicturePage(
                    picture = page.picture,
                    caption = page.caption,
                    style = bodyStyle,
                    color = tokens.textSecondary,
                    horizontalMargin = horizontalMargin,
                )
            } else {
                val textHeight = (heightPx - if (page.lossyHint) hintPx else 0).coerceAtLeast(0)
                // 实测分页：由文本排版器决定这一屏到底能装多少字，装不下的留给下一页。
                val measured = remember(page.text, page.lossyHint, bodyStyle, widthPx, textHeight) {
                    PageMeasure.fitPage(
                        measurer = measurer,
                        raw = page.text,
                        style = bodyStyle,
                        widthPx = widthPx,
                        heightPx = textHeight,
                    )
                }
                LaunchedEffect(page.index, page.text, measured.consumed) {
                    // 只有「当前这一屏」才回报消费字数；动画里正在退场的那屏不参与翻页。
                    if (page.index == ready.pageIndex && measured.consumed > 0) {
                        onPageMeasured(measured.consumed)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalMargin, vertical = PAGE_VERTICAL.dp),
                ) {
                    if (page.lossyHint) {
                        Text(
                            text = lossyHint,
                            style = styles.meta,
                            color = tokens.accent,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    Text(
                        text = measured.shown,
                        style = bodyStyle,
                        color = tokens.textPrimary,
                        modifier = Modifier.testTag("reader-body"),
                        // 双保险：按测量出的行数硬性限制，任何度量误差都只会少画一整行，
                        // 不会出现「最后一行只露出上半截」。
                        maxLines = measured.lines,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

/**
 * 整页插图：等比例缩放到屏内，上下留白居中；底下用图的 alt 当图注（没有就不画）。
 *
 * 为什么不给图加边框：纸黑风格里没有"图片框"这种东西，留白就是框。
 */
@Composable
private fun PicturePage(
    picture: ImageBitmap,
    caption: String?,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
    horizontalMargin: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalMargin, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            bitmap = picture,
            contentDescription = caption,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(picture.width.toFloat() / picture.height.toFloat()),
        )
        if (!caption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = caption, style = style, color = color)
        }
    }
}

/**
 * 一块正文后面可能跟着一两张插图。
 *
 * 只在真正滚到这一块时才去解码（`LaunchedEffect(index)`），没滚到的图不会占内存；
 * 加载失败就什么都不画——插图坏掉不该影响读正文。
 */
@Composable
private fun ChunkPictures(
    index: Int,
    loadPictures: suspend (Int) -> List<ReaderPicture>,
    captionStyle: androidx.compose.ui.text.TextStyle,
    captionColor: androidx.compose.ui.graphics.Color,
) {
    var pictures by remember(index) { mutableStateOf<List<ReaderPicture>>(emptyList()) }
    LaunchedEffect(index) {
        pictures = loadPictures(index)
    }
    if (pictures.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        pictures.forEach { picture ->
            Spacer(modifier = Modifier.height(18.dp))
            Image(
                bitmap = picture.bitmap,
                contentDescription = picture.caption,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(picture.bitmap.width.toFloat() / picture.bitmap.height.toFloat()),
            )
            if (!picture.caption.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = picture.caption, style = captionStyle, color = captionColor)
            }
        }
    }
}

/**
 * 滚动模式的正文：整本切成定长块，`LazyColumn` 只渲染看得见的几块。
 *
 * 进度由「第一块可见的块」换算成字符偏移写回；进来时按上次的偏移滚到对应块。
 */
@Composable
private fun ScrollBody(
    ready: ReaderUiState.Ready,
    loadChunk: suspend (Int) -> String,
    loadPictures: suspend (Int) -> List<ReaderPicture>,
    onScrollPosition: (Int, Int, Boolean) -> Unit,
    onFlushScroll: (Int, Int, Boolean) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val appearance = LocalAppearance.current
    val bodyStyle = remember(appearance) {
        ReadingTypography.bodyStyle(ReadingFonts.apply(styles.readingBody, appearance.font), appearance)
    }
    val horizontalMargin = ReadingTypography.pageMargin(appearance).dp
    val chunkCount = ScrollChunkMath.chunkCount(ready.charCount)
    if (chunkCount == 0) {
        ReaderMessage(text = stringResource(R.string.reader_error_empty))
        return
    }

    val initialChunk = remember(ready.charCount) {
        ScrollChunkMath.chunkOf(ready.anchorChar, ready.charCount)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialChunk)

    // 跳章、切换模式后回到「状态里的锚点」；正常滚动不会改 anchorChar，所以不会被拽回去。
    LaunchedEffect(ready.anchorChar, ready.charCount) {
        val target = ScrollChunkMath.chunkOf(ready.anchorChar, ready.charCount)
        if (listState.firstVisibleItemIndex != target) listState.scrollToItem(target)
    }

    LaunchedEffect(listState, ready.charCount) {
        snapshotFlow { listState.firstVisibleItemIndex to !listState.canScrollForward }
            .collect { (index, atEnd) ->
                onScrollPosition(ScrollChunkMath.charOffsetOf(index), ready.charCount, atEnd)
            }
    }

    DisposableEffect(listState, ready.charCount) {
        onDispose {
            onFlushScroll(
                ScrollChunkMath.charOffsetOf(listState.firstVisibleItemIndex),
                ready.charCount,
                !listState.canScrollForward,
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = horizontalMargin, vertical = 24.dp),
    ) {
        itemsIndexed(
            items = (0 until chunkCount).toList(),
            key = { index, _ -> index },
        ) { index, _ ->
            Column {
                ChunkText(
                    index = index,
                    loadChunk = loadChunk,
                    style = bodyStyle,
                    color = tokens.textPrimary,
                )
                ChunkPictures(
                    index = index,
                    loadPictures = loadPictures,
                    captionStyle = styles.meta,
                    captionColor = tokens.textSecondary,
                )
            }
        }
        item { Spacer(modifier = Modifier.height(40.dp)) }
    }
}

@Composable
private fun ChunkText(
    index: Int,
    loadChunk: suspend (Int) -> String,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
) {
    var text by remember(index) { mutableStateOf<String?>(null) }
    LaunchedEffect(index) { text = loadChunk(index) }
    val loaded = text
    if (loaded.isNullOrEmpty()) {
        // 占位高度约等于一屏，避免加载时列表抖动；空串表示这一块本来就没有内容。
        Spacer(modifier = Modifier.height(if (loaded == null) 240.dp else 0.dp))
    } else {
        Text(text = PageMeasure.indent(loaded), style = style, color = color)
    }
}

/**
 * 翻页手势：左右滑动翻页，轻点左右两侧翻页，中间不动。
 *
 * 为什么手写 `awaitEachGesture` 而不叠两个 `pointerInput`：
 * `detectTapGestures` 与 `detectHorizontalDragGestures` 各自都要拿第一下触摸的所有权，
 * 叠在一起会出现「滑动被当成点击」或「点击被吞掉」；一次手势里自己判断距离最稳。
 */
internal fun Modifier.pageTurnGestures(
    swipeThreshold: Float,
    onPrev: () -> Unit,
    onNext: () -> Unit,
): Modifier = pointerInput(swipeThreshold, onPrev, onNext) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalX = 0f
        var totalY = 0f
        var change: PointerInputChange? = null
        do {
            val event = awaitPointerEvent()
            change = event.changes.firstOrNull { it.id == down.id } ?: break
            totalX += change.positionChange().x
            totalY += change.positionChange().y
            change.consume()
        } while (change.pressed)

        when {
            // 滑动优先：横向位移超过阈值就翻页，方向决定翻过去还是翻回来。
            totalX <= -swipeThreshold -> onNext()
            totalX >= swipeThreshold -> onPrev()
            // 否则按轻点处理，只有左右两侧算数。
            abs(totalX) < 24f && abs(totalY) < 24f -> {
                val x = down.position.x
                when {
                    x < size.width * 0.33f -> onPrev()
                    x > size.width * 0.67f -> onNext()
                }
            }
        }
    }
}

/** 正文区的上下内边距，量窗口时要扣掉（与正文 Column 的 padding 保持一致）；左右来自外观设置。 */
private const val PAGE_VERTICAL = 24f

/** 正文底部再留的安全余量：防设备字体度量与测量差一两个像素时把最后一行啃掉。 */
private val BOTTOM_SAFETY = 12.dp

/** 行高没设时按 1.6 倍字号估，和 [io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTextStyles] 的惯例一致。 */
private fun TextStyle.lineHeightOrFallback(): androidx.compose.ui.unit.TextUnit =
    if (lineHeight.isSp) lineHeight else fontSize * 1.6f

@Composable
internal fun ReaderMessage(text: String, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Column(
        modifier = modifier.padding(34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(1.dp)
                .background(tokens.divider),
        )
        Text(
            text = text,
            style = styles.emptyHint,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun failureText(reason: ReaderException.Reason): String = when (reason) {
    ReaderException.Reason.FILE_MISSING -> stringResource(R.string.reader_error_missing)
    ReaderException.Reason.CORRUPTED -> stringResource(R.string.reader_error_corrupted)
    ReaderException.Reason.UNSUPPORTED_ENCODING -> stringResource(R.string.reader_error_encoding)
    ReaderException.Reason.EMPTY_CONTENT -> stringResource(R.string.reader_error_empty)
    ReaderException.Reason.TOO_LARGE -> stringResource(R.string.reader_error_too_large)
    ReaderException.Reason.UNKNOWN -> stringResource(R.string.reader_error_unknown)
}
