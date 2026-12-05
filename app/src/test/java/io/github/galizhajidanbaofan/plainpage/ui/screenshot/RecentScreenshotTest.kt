package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import io.github.galizhajidanbaofan.plainpage.ui.recent.RecentScreen
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「最近」页的离屏截图。
 *
 * 和书架一样只验证渲染：三本书、进度各不相同，看的是 iOS 分组列表的行距与进度线位置。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class RecentScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val now = System.currentTimeMillis()

    private val books = listOf(
        Book(
            id = 1,
            title = "红楼梦",
            format = BookFormat.EPUB,
            localPath = "/data/books/1.epub",
            sourceUri = "content://docs/1",
            byteSize = 2_300_000L,
            importedAt = now - 30L * 86_400_000L,
            lastOpenedAt = now - 15L * 60_000L,
            readingLocation = ReadingLocation.Txt(charOffset = 21_000, chapterIndex = 2, fraction = 0.11f),
        ),
        Book(
            id = 2,
            title = "围城",
            format = BookFormat.TXT,
            localPath = "/data/books/2.txt",
            sourceUri = "content://docs/2",
            byteSize = 780_000L,
            importedAt = now - 20L * 86_400_000L,
            lastOpenedAt = now - 3L * 3_600_000L,
            readingLocation = ReadingLocation.Txt(charOffset = 320_000, chapterIndex = 7, fraction = 0.42f),
        ),
        Book(
            id = 3,
            title = "河流纪事",
            format = BookFormat.MP4,
            localPath = "/data/books/3.mp4",
            sourceUri = "content://docs/3",
            byteSize = 180_000_000L,
            importedAt = now - 4L * 86_400_000L,
            lastOpenedAt = now - 26L * 3_600_000L,
            readingLocation = ReadingLocation.Media(positionMs = 742_000L, durationMs = 1_824_000L),
        ),
    )

    private fun render(tokens: ThemeTokens, file: String) {
        compose.setContent {
            PlainPageTheme(tokens = tokens) {
                RecentScreen(
                    books = books,
                    loadCover = { null },
                    onOpen = {},
                    onDelete = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$file")
    }

    @Test
    fun recentLight() = render(ThemeTokensCatalog.Light, "25-recent-light.png")

    @Test
    fun recentDark() = render(ThemeTokensCatalog.Dark, "26-recent-dark.png")
}
