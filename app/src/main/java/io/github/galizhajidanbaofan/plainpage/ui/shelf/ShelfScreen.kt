package io.github.galizhajidanbaofan.plainpage.ui.shelf

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.data.importing.SUPPORTED_MIME_TYPES
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter
import io.github.galizhajidanbaofan.plainpage.ui.ShelfLayout
import io.github.galizhajidanbaofan.plainpage.ui.components.IosDialog
import io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons
import io.github.galizhajidanbaofan.plainpage.ui.components.IosLargeTitleHeader
import io.github.galizhajidanbaofan.plainpage.ui.components.IosMenu
import io.github.galizhajidanbaofan.plainpage.ui.components.IosMenuItem
import io.github.galizhajidanbaofan.plainpage.ui.components.IosTextField
import io.github.galizhajidanbaofan.plainpage.ui.components.IosProgressLine
import io.github.galizhajidanbaofan.plainpage.ui.components.IosSegmentedControl
import io.github.galizhajidanbaofan.plainpage.ui.format.DisplayFormats
import io.github.galizhajidanbaofan.plainpage.ui.format.label
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.components.frostedSurface
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.unit.Dp

/**
 * 多选标题栏的高度：等于 IosLargeTitleHeader 的「12dp 上边距 + 34sp 大标题 + 2dp + 副标题」。
 * 换多选时高度不变，列表才不会跳。
 */
private val SELECTION_HEADER_HEIGHT = 84.dp

/** 内容左右留白：iOS 的 insetGrouped 是 16dp，整个外壳共用这一个基准。 */
private val PAGE_MARGIN = 16.dp

/** 列表行里封面缩略图的尺寸；网格里按 0.68 的书封比例铺满列宽。 */
private val THUMB_WIDTH = 44.dp
private val THUMB_HEIGHT = 60.dp
private const val COVER_ASPECT = 0.68f

/** 筛选 chip 的固定高度：中英文混排时用它把每个胶囊拉成同一水平线。 */
private val CHIP_HEIGHT = 30.dp

/**
 * 书架。列表/网格只差渲染结构，数据、点击、导入回调完全相同 —— 布局判断只出现在这里。
 *
 * 视觉按 iOS「分组列表」组织：屏幕底是分组灰，书放在一张白色圆角卡里，
 * 行与行之间从文字起点内缩的发丝线；唯一的彩色是系统蓝（导入、进度、菜单强调）。
 */
@Composable
fun ShelfScreen(
    layout: ShelfLayout,
    books: List<Book>,
    modifier: Modifier = Modifier,
    /** 读书脊上的封面图；返回 null 时用占位样式（TXT/PDF、抽图失败的 EPUB）。 */
    loadCover: suspend (Book) -> android.graphics.Bitmap? = { null },
    importing: Boolean,
    onImport: (List<Uri>) -> Unit,
    onOpen: (Book) -> Unit,
    onDelete: (Book) -> Unit,
    onLayoutChange: (ShelfLayout) -> Unit = {},
    /** 可选的筛选项：全部 / 按格式 / 按分类，由 ViewModel 依书架实际内容算出。 */
    filters: List<ShelfFilter> = listOf(ShelfFilter.All),
    activeFilter: ShelfFilter = ShelfFilter.All,
    onFilterSelect: (ShelfFilter) -> Unit = {},
    /** 用户自建的分类（同一个对话框里既是筛选依据也是归类目标）。 */
    categories: List<Category> = emptyList(),
    assignedCategoryIds: (Book) -> Set<Long> = { emptySet() },
    onAssignCategory: (Book, Long, Boolean) -> Unit = { _, _, _ -> },
    onCreateCategory: (String) -> Unit = {},
    categoryDuplicate: Boolean = false,
    onClearCategoryError: () -> Unit = {},
    /** 多选后的批量删除与批量归类。 */
    onDeleteMany: (List<Book>) -> Unit = {},
    onAssignCategoryMany: (List<Book>, Long, Boolean) -> Unit = { _, _, _ -> },
    /** 仅供预览与截图：预先选好几本，直接看多选态。 */
    initialSelection: Set<Long> = emptySet(),
) {
    val context = LocalContext.current
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        // 复制完其实不再需要原文件访问权，但持久授权能让「来源」在重启后仍可校验，
        // 个别 provider 不支持持久授权，失败是正常的，不能让它打断导入。
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        onImport(uris)
    }
    val openPicker: () -> Unit = { picker.launch(SUPPORTED_MIME_TYPES) }

    var pendingDelete by remember { mutableStateOf<Book?>(null) }
    var categoryTarget by remember { mutableStateOf<Book?>(null) }
    // 长按进入多选；选中集合为空即退出多选，不需要额外的布尔开关。
    var selectedIds by remember { mutableStateOf(initialSelection) }
    var batchCategoryOpen by remember { mutableStateOf(false) }
    var pendingDeleteMany by remember { mutableStateOf<List<Book>?>(null) }
    val selectionMode = selectedIds.isNotEmpty()
    val selectedBooks = books.filter { it.id in selectedIds }
    val toggleSelection: (Book) -> Unit = { book ->
        selectedIds = if (book.id in selectedIds) selectedIds - book.id else selectedIds + book.id
    }

    // 标题栏不占布局行：它浮在内容之上，列表从它身下滚过去，玻璃才能真的采样到像素。
    // 多选时只换标题栏内容，高度不变（规则 1）。
    val headerHeight = io.github.galizhajidanbaofan.plainpage.ui.components.glassHeaderPadding(
        SELECTION_HEADER_HEIGHT,
    )
    Surface(color = tokens.paper, modifier = modifier.fillMaxSize()) {
        io.github.galizhajidanbaofan.plainpage.ui.components.GlassScreen(
            header = {
                if (selectionMode) {
                    SelectionHeader(
                        count = selectedIds.size,
                        onCancel = { selectedIds = emptySet() },
                        onCategory = { batchCategoryOpen = true },
                        onDelete = { pendingDeleteMany = selectedBooks },
                        paintBackground = false,
                    )
                } else {
                    IosLargeTitleHeader(
                        title = stringResource(R.string.shelf_title),
                        subtitle = stringResource(R.string.shelf_kicker_count, books.size),
                        paintBackground = false,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (importing) {
                                        stringResource(R.string.shelf_importing)
                                    } else {
                                        stringResource(R.string.shelf_import)
                                    },
                                    style = styles.rowTitle.copy(fontSize = 17.sp),
                                    color = if (importing) tokens.textSecondary else tokens.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !importing, onClick = openPicker)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        },
                    )
                }
            },
            content = { contentModifier ->
                val leading: LazyListScope.() -> Unit = {
                    item(key = "segments") {
                        Column(modifier = Modifier.padding(bottom = 10.dp)) {
                            IosSegmentedControl(
                                options = listOf(
                                    stringResource(R.string.layout_list),
                                    stringResource(R.string.layout_grid),
                                ),
                                selectedIndex = layout.ordinal,
                                onSelect = { index -> onLayoutChange(ShelfLayout.entries[index]) },
                            )
                        }
                    }
                    if (filters.size > 1) {
                        item(key = "filters") {
                            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                                FilterChips(
                                    filters = filters,
                                    active = activeFilter,
                                    onSelect = onFilterSelect,
                                )
                            }
                        }
                    }
                }
                val leadingGrid: LazyGridScope.() -> Unit = {
                    item(key = "segments", span = { GridItemSpan(maxLineSpan) }) {
                        Column(modifier = Modifier.padding(bottom = 10.dp)) {
                            IosSegmentedControl(
                                options = listOf(
                                    stringResource(R.string.layout_list),
                                    stringResource(R.string.layout_grid),
                                ),
                                selectedIndex = layout.ordinal,
                                onSelect = { index -> onLayoutChange(ShelfLayout.entries[index]) },
                            )
                        }
                    }
                    if (filters.size > 1) {
                        item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                                FilterChips(
                                    filters = filters,
                                    active = activeFilter,
                                    onSelect = onFilterSelect,
                                )
                            }
                        }
                    }
                }
                if (books.isEmpty()) {
                    Column(
                        modifier = contentModifier
                            .padding(top = headerHeight)
                            .verticalScroll(rememberScrollState())
                            .fillMaxSize(),
                    ) {
                        Column(modifier = Modifier.padding(bottom = 10.dp)) {
                            IosSegmentedControl(
                                options = listOf(
                                    stringResource(R.string.layout_list),
                                    stringResource(R.string.layout_grid),
                                ),
                                selectedIndex = layout.ordinal,
                                onSelect = { index -> onLayoutChange(ShelfLayout.entries[index]) },
                            )
                        }
                        if (filters.size > 1) {
                            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                                FilterChips(
                                    filters = filters,
                                    active = activeFilter,
                                    onSelect = onFilterSelect,
                                )
                            }
                        }
                        EmptyShelf(
                            onImport = openPicker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 420.dp),
                        )
                    }
                } else {
                    when (layout) {
                        ShelfLayout.LIST -> BookList(
                            books = books,
                            loadCover = loadCover,
                            selectedIds = selectedIds,
                            selectionMode = selectionMode,
                            onOpen = onOpen,
                            onToggleSelection = toggleSelection,
                            onRequestDelete = { pendingDelete = it },
                            onRequestCategory = { categoryTarget = it },
                            modifier = contentModifier,
                            topPadding = headerHeight,
                            leading = leading,
                        )

                        ShelfLayout.GRID -> BookGrid(
                            books = books,
                            loadCover = loadCover,
                            selectedIds = selectedIds,
                            selectionMode = selectionMode,
                            onOpen = onOpen,
                            onToggleSelection = toggleSelection,
                            onRequestDelete = { pendingDelete = it },
                            onRequestCategory = { categoryTarget = it },
                            modifier = contentModifier,
                            topPadding = headerHeight,
                            leading = leadingGrid,
                        )
                    }
                }
            },
        )
    }

    categoryTarget?.let { book ->
        CategoryDialog(
            book = book,
            categories = categories,
            assigned = assignedCategoryIds(book),
            duplicate = categoryDuplicate,
            onDismiss = { categoryTarget = null; onClearCategoryError() },
            onToggle = { categoryId, checked -> onAssignCategory(book, categoryId, checked) },
            onCreate = onCreateCategory,
            onClearError = onClearCategoryError,
        )
    }

    pendingDelete?.let { book ->
        IosDialog(
            title = stringResource(R.string.shelf_delete_title),
            message = stringResource(R.string.shelf_delete_message, book.title),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = { onDelete(book); pendingDelete = null },
            onDismissRequest = { pendingDelete = null },
        )
    }

    pendingDeleteMany?.let { targets ->
        IosDialog(
            title = stringResource(R.string.shelf_delete_many_title, targets.size),
            message = stringResource(R.string.shelf_delete_many_message),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                onDeleteMany(targets)
                selectedIds = emptySet()
                pendingDeleteMany = null
            },
            onDismissRequest = { pendingDeleteMany = null },
        )
    }

    if (batchCategoryOpen && selectedBooks.isNotEmpty()) {
        CategoryDialog(
            book = null,
            count = selectedBooks.size,
            categories = categories,
            assigned = selectedBooks.map { assignedCategoryIds(it) }.reduce { acc, ids -> acc intersect ids },
            duplicate = categoryDuplicate,
            onDismiss = { batchCategoryOpen = false; onClearCategoryError() },
            onToggle = { categoryId, checked ->
                onAssignCategoryMany(selectedBooks, categoryId, checked)
            },
            onCreate = onCreateCategory,
            onClearError = onClearCategoryError,
        )
    }
}

/** 布局切换：大标题右侧的「▤」按钮，弹出列表/网格两项。 */

/** 多选时封面右上角的勾选标记：未选中是空心圆，选中是蓝底白勾。 */
@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) tokens.accent else tokens.card.copy(alpha = 0.92f))
            .border(1.dp, if (selected) tokens.accent else tokens.divider, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = IosIcons.Checkmark,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** 多选时替换大标题的操作条：取消 / 已选 N 项 / 分类 / 删除。 */
@Composable
private fun SelectionHeader(
    count: Int,
    onCancel: () -> Unit,
    onCategory: () -> Unit,
    onDelete: () -> Unit,
    paintBackground: Boolean = true,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    // 高度/内边距必须和多选外的 IosLargeTitleHeader 一模一样（状态栏内边距 + 75dp），
    // 否则切换多选的一瞬间整页会往上跳一截，下面的列表就被「顶满」到顶部。
    // 标题用 Box 叠在整条栏上居中：左右两侧动作长短不一时它也不会被推歪。
    val glass = LocalAppearance.current.glass
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (glass && paintBackground) {
                    Modifier.frostedSurface(tokens.card, 0.dp, alpha = 0.90f)
                } else {
                    Modifier
                },
            )
            .statusBarsPadding()
            .height(SELECTION_HEADER_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.shelf_selected_count, count),
            style = styles.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            color = tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 96.dp),
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = styles.rowTitle,
                color = tokens.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.shelf_batch_category),
                    style = styles.rowTitle,
                    color = tokens.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCategory)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
                Text(
                    text = stringResource(R.string.action_delete),
                    style = styles.rowTitle,
                    color = Color(0xFFFF3B30),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDelete)
                        .padding(start = 8.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
                )
            }
        }
    }
}

/** 分组卡片的圆角：只有首行圆上角、末行圆下角，中间接缝是直角。 */
private fun cardShape(index: Int, lastIndex: Int): RoundedCornerShape {
    val top = if (index == 0) 12.dp else 0.dp
    val bottom = if (index == lastIndex) 12.dp else 0.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun BookList(
    books: List<Book>,
    loadCover: suspend (Book) -> android.graphics.Bitmap?,
    selectedIds: Set<Long>,
    selectionMode: Boolean,
    onOpen: (Book) -> Unit,
    onToggleSelection: (Book) -> Unit,
    onRequestDelete: (Book) -> Unit,
    onRequestCategory: (Book) -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    leading: LazyListScope.() -> Unit = {},
) {
    val tokens = LocalThemeTokens.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PAGE_MARGIN,
            top = topPadding + 8.dp,
            end = PAGE_MARGIN,
            bottom = 96.dp,
        ),
    ) {
        leading()
        items(books, key = { it.id }) { book ->
            val index = books.indexOf(book)
            BookListRow(
                book = book,
                shape = cardShape(index, books.lastIndex),
                showDivider = index != books.lastIndex,
                loadCover = loadCover,
                selected = book.id in selectedIds,
                selectionMode = selectionMode,
                onOpen = { if (selectionMode) onToggleSelection(book) else onOpen(book) },
                onToggleSelection = { onToggleSelection(book) },
                onRequestDelete = { onRequestDelete(book) },
                onRequestCategory = { onRequestCategory(book) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookListRow(
    book: Book,
    shape: RoundedCornerShape,
    showDivider: Boolean,
    loadCover: suspend (Book) -> android.graphics.Bitmap?,
    selected: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onToggleSelection: () -> Unit,
    onRequestDelete: () -> Unit,
    onRequestCategory: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    var menuOpen by remember { mutableStateOf(false) }
    val fraction = DisplayFormats.barFraction(book.readingLocation)
    val summary = DisplayFormats.progressSummary(book.readingLocation)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) tokens.accent.copy(alpha = 0.10f) else tokens.card)
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelection() else onOpen() },
                onLongClick = { if (!selectionMode) onToggleSelection() },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                BookCover(
                    book = book,
                    loadCover = loadCover,
                    modifier = Modifier
                        .width(THUMB_WIDTH)
                        .height(THUMB_HEIGHT)
                        .clip(RoundedCornerShape(5.dp)),
                    showFormatLabel = true,
                )
                if (selectionMode) {
                    SelectionMark(
                        selected = selected,
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = styles.rowTitle,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.shelf_meta,
                        book.format.label,
                        DisplayFormats.bytes(book.byteSize),
                        DisplayFormats.lastRead(book.lastOpenedAt),
                    ),
                    style = styles.rowSubtitle,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (fraction != null) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IosProgressLine(
                            fraction = fraction,
                            modifier = Modifier.weight(1f),
                            height = 3,
                        )
                        if (summary != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = summary, style = styles.caption, color = tokens.textSecondary)
                        }
                    }
                }
            }
            if (!selectionMode) {
                Box {
                    Text(
                        text = "•••",
                        style = styles.rowSubtitle,
                        color = tokens.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { menuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    )
                    IosMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        IosMenuItem(
                            text = stringResource(R.string.shelf_categories_assign),
                            onClick = { menuOpen = false; onRequestCategory() },
                            showDivider = true,
                        )
                        IosMenuItem(
                            text = stringResource(R.string.action_delete),
                            onClick = { menuOpen = false; onRequestDelete() },
                            destructive = true,
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = tokens.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(start = 12.dp + THUMB_WIDTH + 12.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGrid(
    books: List<Book>,
    loadCover: suspend (Book) -> android.graphics.Bitmap?,
    selectedIds: Set<Long>,
    selectionMode: Boolean,
    onOpen: (Book) -> Unit,
    onToggleSelection: (Book) -> Unit,
    onRequestDelete: (Book) -> Unit,
    onRequestCategory: (Book) -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    leading: LazyGridScope.() -> Unit = {},
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PAGE_MARGIN,
            top = topPadding + 8.dp,
            end = PAGE_MARGIN,
            bottom = 96.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        leading()
        items(books, key = { it.id }) { book ->
            var menuOpen by remember { mutableStateOf(false) }
            val selected = book.id in selectedIds
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggleSelection(book) else onOpen(book) },
                        onLongClick = { if (!selectionMode) onToggleSelection(book) },
                    ),
            ) {
                Box {
                    BookCover(
                        book = book,
                        loadCover = loadCover,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(COVER_ASPECT)
                            .clip(RoundedCornerShape(8.dp)),
                        showFormatLabel = true,
                    )
                    if (selectionMode) {
                        SelectionMark(
                            selected = selected,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                        )
                    }
                    if (!selectionMode) Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp),
                    ) {
                        Text(
                            text = "•••",
                            style = styles.caption,
                            color = Color(0xFF3A3A3C),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.85f))
                                .clickable { menuOpen = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        IosMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            IosMenuItem(
                                text = stringResource(R.string.shelf_categories_assign),
                                onClick = { menuOpen = false; onRequestCategory(book) },
                                showDivider = true,
                            )
                            IosMenuItem(
                                text = stringResource(R.string.action_delete),
                                onClick = { menuOpen = false; onRequestDelete(book) },
                                destructive = true,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = book.title,
                    style = styles.bookTitleCompact,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = DisplayFormats.lastRead(book.lastOpenedAt),
                    style = styles.caption,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

            }
        }
    }
}

/** 封面：有图用图，没图画一张纸面占位（首字 + 格式标签）。 */
/** 一排横向滚动的筛选 chip：全部 / 格式 / 分类。选中态用系统蓝实心。 */
@Composable
private fun FilterChips(
    filters: List<ShelfFilter>,
    active: ShelfFilter,
    onSelect: (ShelfFilter) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PAGE_MARGIN),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // 中英文混排时基线不同，靠垂直居中 + 固定高度把每个 chip 拉齐。
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEach { filter ->
            val selected = filter == active
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(CHIP_HEIGHT)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) tokens.accent else tokens.fill)
                    .clickable { onSelect(filter) }
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = filterLabel(filter),
                    style = styles.caption.copy(fontSize = 13.sp, lineHeight = 16.sp),
                    color = if (selected) Color.White else tokens.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun filterLabel(filter: ShelfFilter): String = when (filter) {
    ShelfFilter.All -> stringResource(R.string.shelf_filter_all)
    is ShelfFilter.Format -> filter.format.label
    is ShelfFilter.ByCategory -> filter.name
}

/**
 * 分类归属对话框：勾选立即写入，新建分类就地输入。
 *
 * 批量（`book == null`）时 `assigned` 传「所有选中书的交集」——
 * 只有全部选中的分类才显示勾，点一下等于对这批书统一开/关。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryDialog(
    book: Book?,
    categories: List<Category>,
    assigned: Set<Long>,
    duplicate: Boolean,
    onDismiss: () -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onCreate: (String) -> Unit,
    onClearError: () -> Unit,
    count: Int = 1,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    var draft by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.card,
            modifier = Modifier
                .width(320.dp)
                .heightIn(max = 520.dp)
                .shadow(elevation = 24.dp, shape = RoundedCornerShape(16.dp)),
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
                Text(
                    text = if (book != null) {
                        book.title
                    } else {
                        stringResource(R.string.shelf_categories_batch_title, count)
                    },
                    style = styles.rowTitle.copy(
                        fontSize = 17.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    ),
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    categories.forEach { category ->
                        val checked = category.id in assigned
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggle(category.id, !checked) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                text = category.name,
                                style = styles.rowTitle,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) tokens.accent else tokens.fill),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = IosIcons.Checkmark,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                IosTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (duplicate) onClearError()
                    },
                    placeholder = stringResource(R.string.shelf_category_new_hint),
                    onSubmit = {
                        if (draft.isNotBlank()) {
                            onCreate(draft)
                            draft = ""
                        }
                    },
                )
                if (duplicate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.shelf_category_duplicate),
                        style = styles.caption,
                        color = Color(0xFFFF3B30),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.shelf_category_create),
                        style = styles.rowTitle,
                        color = if (draft.isBlank()) tokens.textSecondary else tokens.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = draft.isNotBlank()) {
                                onCreate(draft)
                                draft = ""
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.action_done),
                        style = styles.rowTitle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = tokens.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BookCover(
    book: Book,
    loadCover: suspend (Book) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    showFormatLabel: Boolean = false,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val cover by produceState<ImageBitmap?>(initialValue = null, book.id, book.coverPath) {
        value = runCatching { loadCover(book) }.getOrNull()?.asImageBitmap()
    }
    val bitmap = cover
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = book.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(tokens.coverWash),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = book.title.take(1),
                style = styles.emptyTitle.copy(fontSize = 18.sp),
                color = tokens.textSecondary.copy(alpha = 0.75f),
            )
            if (showFormatLabel) {
                Text(
                    text = book.format.label,
                    style = styles.caption.copy(fontSize = 10.sp),
                    color = tokens.textSecondary,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 4.dp, bottom = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyShelf(onImport: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.shelf_empty_title),
            style = styles.emptyTitle,
            color = tokens.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.shelf_empty_hint),
            style = styles.emptyHint,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        io.github.galizhajidanbaofan.plainpage.ui.components.IosButton(
            text = stringResource(R.string.shelf_import_cta),
            onClick = onImport,
            useGlass = false,
        )
    }
}
