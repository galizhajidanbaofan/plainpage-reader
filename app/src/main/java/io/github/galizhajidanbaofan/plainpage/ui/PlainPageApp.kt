package io.github.galizhajidanbaofan.plainpage.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import androidx.navigation.navArgument
import io.github.galizhajidanbaofan.plainpage.PlainPageApplication
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.data.importing.ImportRejection
import io.github.galizhajidanbaofan.plainpage.di.AppContainer
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.ui.library.CategoryNotice
import io.github.galizhajidanbaofan.plainpage.ui.library.LibraryMessage
import io.github.galizhajidanbaofan.plainpage.ui.category.CategoryManagerScreen
import io.github.galizhajidanbaofan.plainpage.ui.library.LibraryViewModel
import io.github.galizhajidanbaofan.plainpage.ui.reader.ReaderScreen
import io.github.galizhajidanbaofan.plainpage.ui.reader.media.MediaPlayerScreen
import io.github.galizhajidanbaofan.plainpage.ui.reader.pdf.PdfReaderScreen
import io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons
import io.github.galizhajidanbaofan.plainpage.ui.components.IosTab
import androidx.compose.foundation.layout.WindowInsets
import io.github.galizhajidanbaofan.plainpage.ui.components.glassSource
import io.github.galizhajidanbaofan.plainpage.ui.components.rememberGlassState
import io.github.galizhajidanbaofan.plainpage.ui.components.IosTabBar
import io.github.galizhajidanbaofan.plainpage.ui.components.IosToast
import io.github.galizhajidanbaofan.plainpage.ui.recent.RecentScreen
import io.github.galizhajidanbaofan.plainpage.ui.settings.SettingsScreen
import io.github.galizhajidanbaofan.plainpage.ui.shelf.ShelfScreen
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog

private enum class Destination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    SHELF("shelf", R.string.nav_shelf, IosIcons.Books),
    RECENT("recent", R.string.nav_recent, IosIcons.Clock),
    SETTINGS("settings", R.string.nav_settings, IosIcons.Sliders),
}

private const val ROUTE_READER = "reader"
private const val ARG_BOOK_ID = "bookId"
private const val ROUTE_READER_PATTERN = "$ROUTE_READER/{$ARG_BOOK_ID}"

private fun readerRoute(bookId: Long) = "$ROUTE_READER/$bookId"

private const val ROUTE_CATEGORIES = "categories"

@Composable
fun PlainPageApp() {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as PlainPageApplication).container
    }
    // 首帧同步读一次落盘设置（只读 9 个标量，代价可以忽略），避免先闪一下默认配色；
    // rememberSaveable 仍然保留，配置变更/进程内重建时不需要再碰文件。
    var appearance by rememberSaveable(stateSaver = AppearanceSaver) {
        mutableStateOf(container.appearanceStore.load())
    }
    // 每次改动异步写回，写盘失败不影响当前界面（下次启动回到默认值，不会崩）。
    LaunchedEffect(appearance) { container.appearanceStore.save(appearance) }
    val tokens = ThemeTokensCatalog.of(appearance.theme)
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val shelf by libraryViewModel.shelf.collectAsStateWithLifecycle()
    val recent by libraryViewModel.recent.collectAsStateWithLifecycle()
    val importing by libraryViewModel.importing.collectAsStateWithLifecycle()
    val message by libraryViewModel.message.collectAsStateWithLifecycle()
    val filters by libraryViewModel.filters.collectAsStateWithLifecycle()
    val activeFilter by libraryViewModel.filter.collectAsStateWithLifecycle()
    val categories by libraryViewModel.categories.collectAsStateWithLifecycle()
    val assignments by libraryViewModel.assignments.collectAsStateWithLifecycle()
    val categoryDuplicate by libraryViewModel.categoryDuplicate.collectAsStateWithLifecycle()
    val categoryNotice by libraryViewModel.categoryNotice.collectAsStateWithLifecycle()
    val categoryNoticeText = categoryNotice?.let { notice ->
        when (notice) {
            is CategoryNotice.Created -> stringResource(R.string.category_created, notice.name)
            is CategoryNotice.Renamed -> stringResource(R.string.category_renamed, notice.name)
            is CategoryNotice.Deleted -> stringResource(R.string.category_deleted, notice.name)
        }
    }
    // 分类管理页要显示「每类几本」，从书-分类关联反算，避免再加一个 DAO 查询。
    val categoryCounts = remember(assignments) {
        val counts = mutableMapOf<Long, Int>()
        assignments.values.forEach { ids -> ids.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        counts
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = message?.let { libraryMessageText(it) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            libraryViewModel.consumeMessage()
        }
    }

    // 「最近阅读」的写入只由阅读页负责，避免同一次打开写两遍。
    val openBook: (Book) -> Unit = { book -> navController.navigate(readerRoute(book.id)) }

    PlainPageTheme(tokens = tokens) {
        CompositionLocalProvider(LocalAppearance provides appearance) {
            // 分类操作的轻提示：iOS 风格浮层，1.6 秒后自动消失。
            LaunchedEffect(categoryNoticeText) {
                if (categoryNoticeText != null) {
                    delay(1_600)
                    libraryViewModel.consumeCategoryNotice()
                }
            }
            val backStackEntry by navController.currentBackStackEntryAsState()
            val route = backStackEntry?.destination?.route
            // 阅读页全屏，不显示底部导航
            val showTabBar = route?.startsWith(ROUTE_READER) != true && route != ROUTE_CATEGORIES
            // 玻璃要「采样身后的内容」，所以标签栏必须叠在内容之上，而不是占一行布局。
            val glassState = rememberGlassState()
            val glassOn = appearance.glass && showTabBar

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    PlainPageNavHost(
                        navController = navController,
                        container = container,
                        appearance = appearance,
                        onAppearanceChange = { appearance = it },
                        libraryViewModel = libraryViewModel,
                        shelf = shelf,
                        recent = recent,
                        importing = importing,
                        onOpenBook = openBook,
                        filters = filters,
                        activeFilter = activeFilter,
                        categories = categories,
                        assignments = assignments,
                        categoryDuplicate = categoryDuplicate,
                        categoryCounts = categoryCounts,
                        onManageCategories = { navController.navigate(ROUTE_CATEGORIES) },
                        onDeleteBooks = libraryViewModel::deleteBooks,
                        onAssignCategoryMany = libraryViewModel::assignCategoryToBooks,
                        modifier = Modifier
                            .fillMaxSize()
                            .glassSource(glassState, glassOn),
                    )
                    if (categoryNoticeText != null) {
                        IosToast(
                            message = categoryNoticeText,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 96.dp),
                        )
                    }
                    if (showTabBar) {
                        PlainPageBottomBar(
                            navController = navController,
                            currentRoute = route,
                            glassState = if (glassOn) glassState else null,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}

/** 把导入结果映射成一句人话；资源文案在这里取，ViewModel 不碰 Android 资源。 */
@Composable
private fun libraryMessageText(message: LibraryMessage): String = when (message) {
    is LibraryMessage.Imported -> stringResource(R.string.import_done, message.count)
    is LibraryMessage.ImportFailed ->
        stringResource(R.string.import_failed, importRejectionText(message.reason))
}

@Composable
private fun importRejectionText(reason: ImportRejection): String = when (reason) {
    ImportRejection.SOURCE_UNAVAILABLE -> stringResource(R.string.import_reason_unavailable)
    ImportRejection.UNSUPPORTED_FORMAT -> stringResource(R.string.import_reason_unsupported)
    ImportRejection.TOO_LARGE -> stringResource(R.string.import_reason_too_large)
    ImportRejection.EMPTY_FILE -> stringResource(R.string.import_reason_empty)
    ImportRejection.IO_ERROR -> stringResource(R.string.import_reason_io)
}

/**
 * 底部导航用 iOS 标签栏的语汇：图标 + 小字，选中态只换强调色。
 * 三个去处的语义足够清楚，不需要额外的墨线或抬升块。
 */
@Composable
private fun PlainPageBottomBar(
    navController: NavHostController,
    currentRoute: String?,
    glassState: dev.chrisbanes.haze.HazeState?,
    modifier: Modifier = Modifier,
) {
    val tabs = Destination.entries.map { IosTab(label = stringResource(it.labelRes), icon = it.icon) }
    val selectedIndex = Destination.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    IosTabBar(
        tabs = tabs,
        selectedIndex = selectedIndex,
        modifier = modifier,
        glassState = glassState,
        onSelect = { index ->
            val destination = Destination.entries[index]
            if (destination.route != currentRoute) {
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
    )
}

@Composable
private fun PlainPageNavHost(
    navController: NavHostController,
    container: AppContainer,
    appearance: AppearanceState,
    onAppearanceChange: (AppearanceState) -> Unit,
    libraryViewModel: LibraryViewModel,
    shelf: List<Book>,
    recent: List<Book>,
    importing: Boolean,
    onOpenBook: (Book) -> Unit,
    filters: List<ShelfFilter>,
    activeFilter: ShelfFilter,
    categories: List<Category>,
    assignments: Map<Long, Set<Long>>,
    categoryDuplicate: Boolean,
    categoryCounts: Map<Long, Int>,
    onManageCategories: () -> Unit,
    onDeleteBooks: (List<Book>) -> Unit,
    onAssignCategoryMany: (List<Book>, Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 底部导航之间的切换：短促淡入淡出。不设这些默认值的话，
    // navigation-compose 会用 700ms 的超长淡入，点一下像卡了一下。
    val tabEnter = fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
    val tabExit = fadeOut(animationSpec = tween(durationMillis = 160))

    NavHost(
        navController = navController,
        startDestination = Destination.SHELF.route,
        modifier = modifier,
        enterTransition = { tabEnter },
        exitTransition = { tabExit },
        popEnterTransition = { tabEnter },
        popExitTransition = { tabExit },
    ) {
        composable(Destination.SHELF.route) {
            ShelfScreen(
                layout = appearance.shelfLayout,
                books = shelf,
                loadCover = { book -> container.coverStore.load(book.coverPath) },
                importing = importing,
                onImport = libraryViewModel::import,
                onOpen = onOpenBook,
                onDelete = libraryViewModel::delete,
                onLayoutChange = { layout ->
                    onAppearanceChange(appearance.copy(shelfLayout = layout))
                },
                filters = filters,
                activeFilter = activeFilter,
                onFilterSelect = libraryViewModel::selectFilter,
                categories = categories,
                assignedCategoryIds = { book -> assignments[book.id].orEmpty() },
                onAssignCategory = libraryViewModel::assignCategory,
                onCreateCategory = libraryViewModel::createCategory,
                categoryDuplicate = categoryDuplicate,
                onClearCategoryError = libraryViewModel::clearCategoryError,
                onDeleteMany = onDeleteBooks,
                onAssignCategoryMany = onAssignCategoryMany,
            )
        }
        composable(Destination.RECENT.route) {
            RecentScreen(
                books = recent,
                loadCover = { book -> container.coverStore.load(book.coverPath) },
                onOpen = onOpenBook,
                onDelete = libraryViewModel::delete,
            )
        }
        composable(Destination.SETTINGS.route) {
            SettingsScreen(
                categoryCount = categories.size,
                onManageCategories = onManageCategories,
                appearance = appearance,
                onAppearanceChange = onAppearanceChange,
            )
        }
        composable(
            route = ROUTE_CATEGORIES,
            // 二级页统一：进场从右往左压进来一点，手势/返回时整页向右滑走。
            enterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    initialOffsetX = { width -> width / 4 },
                ) + fadeIn(animationSpec = tween(durationMillis = 200))
            },
            popExitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    targetOffsetX = { width -> width },
                )
            },
            exitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 200),
                    targetOffsetX = { width -> -width / 12 },
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            },
        ) {
            CategoryManagerScreen(
                categories = categories,
                counts = categoryCounts,
                duplicate = categoryDuplicate,
                onRename = libraryViewModel::renameCategory,
                onDelete = libraryViewModel::deleteCategory,
                onCreate = libraryViewModel::createCategory,
                onClearError = libraryViewModel::clearCategoryError,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = ROUTE_READER_PATTERN,
            arguments = listOf(navArgument(ARG_BOOK_ID) { type = NavType.LongType }),
            // 进出阅读页的转场。
            // 进场：纸页从右侧轻轻压上来（位移只给 1/8 屏宽，不整屏横扫）；
            // 退场：整页缩到 0.96 再淡掉，同时向右带一点点——像把书合上放回书架。
            // 这里刻意让淡出的透明度先动、位移后到（位移时间更长），
            // 所以眼睛看到的是「页子暗下去再滑走」，而不是一边糊一边飞。
            enterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    initialOffsetX = { width -> width / 8 },
                ) + fadeIn(animationSpec = tween(durationMillis = 240))
            },
            exitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 200),
                    targetOffsetX = { width -> -width / 12 },
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            },
            popEnterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 260, easing = LinearOutSlowInEasing),
                    initialOffsetX = { width -> -width / 14 },
                ) + fadeIn(animationSpec = tween(durationMillis = 220))
            },
            // 退场只做「向右滑出」：整页顺着手感方向走完整屏，不再缩放。
            // 缩放会在纸页边缘露出书架，看起来像画面被压扁；纯位移才像把这一页推回右边。
            // 退场只做滑动、不叠淡出：淡出会让「页面后退」看起来像「整页消失」，
            // 用户的直觉是 iOS 那种「整页跟着手指滑走」。
            popExitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    targetOffsetX = { width -> width },
                )
            },
        ) { entry ->
            val bookId = entry.arguments?.getLong(ARG_BOOK_ID) ?: return@composable
            ReaderRoute(
                bookId = bookId,
                container = container,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

/**
 * 按格式选阅读页。
 *
 * PDF 与 TXT/EPUB 的状态机不同（整页位图 vs 字符窗口），所以入口在这里分岔；
 * 深链接进来时格式要先查一次库，查之前那一帧只铺纸白，不做加载动画——快得看不见。
 */
@Composable
private fun ReaderRoute(
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
) {
    var format by remember(bookId) { mutableStateOf<BookFormat?>(null) }
    LaunchedEffect(bookId) {
        format = container.bookRepository.find(bookId)?.format
    }
    when (format) {
        null -> Surface(
            color = LocalThemeTokens.current.paper,
            modifier = Modifier.fillMaxSize(),
        ) {}
        BookFormat.PDF,
        BookFormat.CBZ,
        -> PdfReaderScreen(bookId = bookId, container = container, onBack = onBack)
        BookFormat.MP3,
        BookFormat.M4A,
        BookFormat.FLAC,
        BookFormat.OGG,
        BookFormat.WAV,
        BookFormat.MP4,
        BookFormat.WEBM,
        BookFormat.MKV,
        BookFormat.MOV,
        BookFormat.TS,
        BookFormat.FLV,
        -> MediaPlayerScreen(bookId = bookId, container = container, onBack = onBack)
        else -> ReaderScreen(bookId = bookId, container = container, onBack = onBack)
    }
}
