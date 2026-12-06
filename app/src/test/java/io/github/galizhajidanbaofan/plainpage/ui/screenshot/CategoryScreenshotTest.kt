package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.ui.category.CategoryManagerScreen
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 分类管理页的离屏截图。
 *
 * 只验证版式：列表行、每类书数、底部新建入口。
 * 对话框不在这里截图（AlertDialog 在 Robolectric 里挂的是独立 window，
 * `onRoot()` 抓不到，需要 `onAllNodes(isDialog())` 那一套，性价比不高）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CategoryScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun categoryManagerLight() {
        render(ThemeTokensCatalog.Light, "30-category-manager.png")
    }

    private fun render(tokens: io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokens, name: String) {
        val categories = listOf(
            Category(id = 1, name = "技术书"),
            Category(id = 2, name = "2026 待读"),
            Category(id = 3, name = "通勤读"),
            Category(id = 4, name = "参考资料"),
        )
        val counts = mapOf(1L to 12, 2L to 5, 3L to 3, 4L to 1)

        compose.setContent {
            PlainPageTheme(tokens = tokens) {
                CategoryManagerScreen(
                    categories = categories,
                    counts = counts,
                    duplicate = false,
                    onRename = { _, _ -> },
                    onDelete = { },
                    onCreate = { },
                    onClearError = { },
                    onBack = { },
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name")
    }
}
