package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import io.github.galizhajidanbaofan.plainpage.ui.ShelfLayout
import io.github.galizhajidanbaofan.plainpage.ui.shelf.ShelfScreen
import io.github.galizhajidanbaofan.plainpage.ui.components.glassSource
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.unit.dp

/**
 * 离屏截图：在 JVM 上用 Robolectric 的原生图形把 Compose 界面真的画成 PNG。
 *
 * 为什么需要它：本机跑不起 Android 模拟器（宿主虚拟化/图形都不满足），但又必须能
 * 「看见」界面长什么样。这套测试不启动模拟器、不联网，`./gradlew :app:testDebugUnitTest`
 * 就会把图写进 `app/build/screenshots/`，可直接当验收物看。
 *
 * 注意：这里只验证**渲染与布局**；点击、返回键、SAF 选择器、Room 落库等行为仍需设备验证。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ShelfScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    // 用真实当前时间，这样「最近阅读」列显示的是 2 小时前/2 天前这类相对时间。
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L
    private val day = 24 * hour

    private val books = listOf(
        Book(
            id = 1,
            title = "红楼梦",
            author = "曹雪芹",
            format = BookFormat.EPUB,
            localPath = "/data/books/1.epub",
            sourceUri = "content://docs/1",
            coverPath = "/data/books/1.cover.jpg",
            byteSize = 2_300_000L,
            importedAt = now - 30 * day,
            lastOpenedAt = now - 2 * hour,
        ),
        Book(
            id = 2,
            title = "围城",
            author = "钱锺书",
            format = BookFormat.TXT,
            localPath = "/data/books/2.txt",
            sourceUri = "content://docs/2",
            byteSize = 780_000L,
            importedAt = now - 20 * day,
            lastOpenedAt = now - 2 * day,
            readingLocation = ReadingLocation.Txt(charOffset = 320_000, chapterIndex = 7, fraction = 0.42f),
        ),
        Book(
            id = 3,
            title = "深度学习",
            format = BookFormat.PDF,
            localPath = "/data/books/3.pdf",
            sourceUri = "content://docs/3",
            byteSize = 52_000_000L,
            importedAt = now - 10 * day,
            lastOpenedAt = now - 9 * day,
        ),
        Book(
            id = 4,
            title = "一个特别特别长的书名用来检查列表里的省略号是否会因为名字太长而把整行挤坏",
            author = "佚名",
            format = BookFormat.TXT,
            localPath = "/data/books/4.txt",
            sourceUri = "content://docs/4",
            byteSize = 120_000L,
            importedAt = now - 3 * day,
            lastOpenedAt = null,
            readingLocation = ReadingLocation.Txt(charOffset = 4_000, chapterIndex = 1, fraction = 0.06f),
        ),
    )

    private fun render(
        layout: ShelfLayout,
        tokens: ThemeTokens,
        sample: List<Book>,
        file: String,
    ) {
        compose.setContent {
            PlainPageTheme(tokens = tokens) {
                ShelfScreen(
                    layout = layout,
                    books = sample,
                    loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                    importing = false,
                    onImport = {},
                    onOpen = {},
                    onDelete = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$file")
    }

    @Test
    fun shelfListLight() = render(ShelfLayout.LIST, ThemeTokensCatalog.Light, books, "01-shelf-list-light.png")

    @Test
    fun shelfGridLight() = render(ShelfLayout.GRID, ThemeTokensCatalog.Light, books, "02-shelf-grid-light.png")

    @Test
    fun shelfListDark() = render(ShelfLayout.LIST, ThemeTokensCatalog.Dark, books, "03-shelf-list-dark.png")

    @Test
    fun shelfGridSepia() = render(ShelfLayout.GRID, ThemeTokensCatalog.Sepia, books, "04-shelf-grid-sepia.png")

    @Test
    fun shelfEmpty() = render(ShelfLayout.LIST, ThemeTokensCatalog.Light, emptyList(), "05-shelf-empty.png")

    /**
     * 筛选 chip 的样子：全部 / 按格式 / 自建分类，当前选中「技术书」。
     * 这里只验版式——分类数据来自 ViewModel，截图测试直接喂假数据。
     */
    @Test
    fun shelfFilters() {
        val categories = listOf(
            io.github.galizhajidanbaofan.plainpage.domain.model.Category(1, "技术书"),
            io.github.galizhajidanbaofan.plainpage.domain.model.Category(2, "通勤读"),
        )
        compose.setContent {
            PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                ShelfScreen(
                    layout = ShelfLayout.LIST,
                    books = books,
                    loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                    importing = false,
                    onImport = {},
                    onOpen = {},
                    onDelete = {},
                    filters = listOf(
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.All,
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.Format(BookFormat.EPUB),
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.Format(BookFormat.TXT),
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.Format(BookFormat.PDF),
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.ByCategory(1, "技术书"),
                        io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.ByCategory(2, "通勤读"),
                    ),
                    activeFilter = io.github.galizhajidanbaofan.plainpage.domain.model.ShelfFilter.ByCategory(1, "技术书"),
                    categories = categories,
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/29-shelf-filters.png")
    }

    /** 文档类格式（DOCX / Markdown / HTML）在书架上的样子：没有封面，回落成纸面首字样张。 */
    @Test
    fun shelfDocuments() {
        val sample = listOf(
            Book(
                id = 11,
                title = "会议纪要 2026",
                format = BookFormat.DOCX,
                localPath = "/data/books/11.docx",
                sourceUri = "content://docs/11",
                byteSize = 96_000L,
                importedAt = now - 3 * day,
                lastOpenedAt = now - 40 * 60_000L,
                readingLocation = ReadingLocation.Txt(charOffset = 1_200, chapterIndex = 2, fraction = 0.18f),
            ),
            Book(
                id = 12,
                title = "Kotlin 笔记",
                format = BookFormat.MARKDOWN,
                localPath = "/data/books/12.md",
                sourceUri = "content://docs/12",
                byteSize = 42_000L,
                importedAt = now - 8 * day,
                lastOpenedAt = now - 3 * day,
                readingLocation = ReadingLocation.Txt(charOffset = 8_400, chapterIndex = 5, fraction = 0.63f),
            ),
            Book(
                id = 13,
                title = "产品说明页",
                format = BookFormat.HTML,
                localPath = "/data/books/13.html",
                sourceUri = "content://docs/13",
                byteSize = 18_000L,
                importedAt = now - 2 * day,
            ),
        )
        render(ShelfLayout.LIST, ThemeTokensCatalog.Light, sample, "13-shelf-documents.png")
    }

    /** 完整外壳：大标题书架 + iOS 标签栏，用来检查外壳与内容的位置关系。 */
    @Test
    fun appShell() {
        compose.setContent {
            PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ShelfScreen(
                        layout = ShelfLayout.LIST,
                        books = books,
                        loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                        importing = false,
                        onImport = {},
                        onOpen = {},
                        onDelete = {},
                        modifier = Modifier.weight(1f),
                    )
                    io.github.galizhajidanbaofan.plainpage.ui.components.IosTabBar(
                        tabs = listOf(
                            io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                label = "书库",
                                icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Books,
                            ),
                            io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                label = "最近",
                                icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Clock,
                            ),
                            io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                label = "设置",
                                icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Sliders,
                            ),
                        ),
                        selectedIndex = 0,
                        onSelect = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/24-ios-shell.png")
    }


    /** 多选态：长按进入后，标题位换成「取消 / 已选 N 项 / 分类 / 删除」。 */
    @Test
    fun shelfSelection() {
        compose.setContent {
            PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                ShelfScreen(
                    layout = ShelfLayout.LIST,
                    books = books,
                    loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                    importing = false,
                    onImport = {},
                    onOpen = {},
                    onDelete = {},
                    initialSelection = setOf(books[0].id, books[1].id),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/31-shelf-selection.png")
    }

    /** 玻璃真正叠在内容上：标签栏浮在列表之上，采样它背后的像素做模糊。 */
    @Test
    fun appShellGlassOverlap() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance provides
                    io.github.galizhajidanbaofan.plainpage.ui.AppearanceState(glass = true),
            ) {
                PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                    val glass = io.github.galizhajidanbaofan.plainpage.ui.components.rememberGlassState()
                    // 让列表足够长、能滚到标签栏背后，才看得见模糊采样。
                    val many = (0 until 14).map { index ->
                        books[index % books.size].copy(id = 100L + index)
                    }
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(Modifier.glassSource(glass, true)),
                    ) {
                        ShelfScreen(
                            layout = ShelfLayout.LIST,
                            books = many,
                            loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                            importing = false,
                            onImport = {},
                            onOpen = {},
                            onDelete = {},
                            modifier = Modifier.fillMaxSize(),
                        )
                        io.github.galizhajidanbaofan.plainpage.ui.components.IosTabBar(
                            tabs = listOf(
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "资料",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Books,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "最近",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Clock,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "设置",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Sliders,
                                ),
                            ),
                            selectedIndex = 0,
                            onSelect = {},
                            glassState = glass,
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/32-glass-overlap.png")
    }

    /** 玻璃铺到全套界面件：大标题栏、列表卡、按钮、Toast、标签栏。 */
    @Test
    fun glassChrome() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance provides
                    io.github.galizhajidanbaofan.plainpage.ui.AppearanceState(glass = true),
            ) {
                PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                    val glass = io.github.galizhajidanbaofan.plainpage.ui.components.rememberGlassState()
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(Modifier.glassSource(glass, true)),
                    ) {
                        ShelfScreen(
                            layout = ShelfLayout.LIST,
                            books = books,
                            loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                            importing = false,
                            onImport = {},
                            onOpen = {},
                            onDelete = {},
                            modifier = Modifier.fillMaxSize(),
                        )
                        io.github.galizhajidanbaofan.plainpage.ui.components.IosToast(
                            message = "已新建分类：技术书",
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomCenter)
                                .padding(bottom = 96.dp),
                        )
                        io.github.galizhajidanbaofan.plainpage.ui.components.IosTabBar(
                            tabs = listOf(
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "资料",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Books,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "最近",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Clock,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "设置",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Sliders,
                                ),
                            ),
                            selectedIndex = 0,
                            onSelect = {},
                            glassState = glass,
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/33-glass-chrome.png")
    }

    /**
     * 画一张「封面」冒充从 EPUB 里抽出来的图。
     *
     * 这里能画出中文，是因为 Robolectric NATIVE 图形会真的调系统字体；
     * 早先用 Paint 量文字宽度时它返回 0，所以别在这个类里断言文字尺寸，只画不量。
     */
    private fun fakeCover(title: String): android.graphics.Bitmap {
        val width = 600
        val height = 810
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFF23343C.toInt())

        val ink = android.graphics.Paint().apply {
            color = 0xFFEFE6D3.toInt()
            isAntiAlias = true
        }
        val glyph = title.take(1)
        ink.textSize = 190f
        canvas.drawText(glyph, 68f, 420f, ink)

        ink.textSize = 40f
        ink.letterSpacing = 0.2f
        canvas.drawText(title.take(8), 68f, 520f, ink)

        val rule = android.graphics.Paint().apply {
            color = 0xFFB9A88A.toInt()
            strokeWidth = 3f
        }
        canvas.drawRect(68f, 96f, width - 68f, 99f, rule)
        return bitmap
    }

    /**
     * 玻璃效果外壳：标签栏切到半透明材质。只是材质层的变化，
     * 所以和 [appShell] 摆同一份数据，方便左右对比。
     */
    @Test
    fun appShellGlass() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance provides
                    io.github.galizhajidanbaofan.plainpage.ui.AppearanceState(glass = true),
            ) {
                PlainPageTheme(tokens = ThemeTokensCatalog.Light) {
                    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
                        ShelfScreen(
                            layout = ShelfLayout.LIST,
                            books = books,
                            loadCover = { book -> if (book.coverPath != null) fakeCover(book.title) else null },
                            importing = false,
                            onImport = {},
                            onOpen = {},
                            onDelete = {},
                            modifier = Modifier.weight(1f),
                        )
                        io.github.galizhajidanbaofan.plainpage.ui.components.IosTabBar(
                            tabs = listOf(
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "资料",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Books,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "最近",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Clock,
                                ),
                                io.github.galizhajidanbaofan.plainpage.ui.components.IosTab(
                                    label = "设置",
                                    icon = io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons.Sliders,
                                ),
                            ),
                            selectedIndex = 0,
                            onSelect = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/27-ios-shell-glass.png")
    }
}
