package io.github.galizhajidanbaofan.plainpage.data.settings

import android.content.Context
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.ReadingFont
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.ShelfLayout
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 外观设置的落盘。
 *
 * 覆盖三件事：写进去能读回来、文件不存在时回落默认值、文件被写坏时也不崩（返回默认值）。
 * 第三条最容易被忽略——`Properties.load` 对半截文件不会抛异常，而是读出残缺的键值，
 * 所以每条都单独回落到默认值，而不是整体判空。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppearanceStoreTest {

    private lateinit var context: Context
    private lateinit var store: AppearanceStore
    private lateinit var settingsDir: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        settingsDir = File(context.filesDir, "settings")
        settingsDir.deleteRecursively()
        store = AppearanceStore(context)
    }

    @After
    fun tearDown() {
        settingsDir.deleteRecursively()
    }

    @Test
    fun `文件不存在时返回默认值`() {
        assertEquals(AppearanceState(), store.load())
    }

    @Test
    fun `写进去的设置能原样读回来`() {
        val state = AppearanceState(
            theme = ReadingTheme.SEPIA,
            shelfLayout = ShelfLayout.GRID,
            readingMode = ReadingMode.SCROLL,
            font = ReadingFont.KAI,
            fontSizeIndex = 3,
            lineSpacingIndex = 0,
            pageMarginIndex = 2,
            justify = false,
            glass = false,
        )
        runBlocking { store.save(state) }

        assertEquals(state, store.load())
    }

    @Test
    fun `文件被写坏时逐项回落默认值`() {
        assertTrue(settingsDir.mkdirs())
        File(settingsDir, "appearance.properties").writeText(
            """
            theme=NOT_A_THEME
            fontSizeIndex=99
            justify=maybe
            glass=true
            """.trimIndent(),
        )

        val loaded = store.load()

        assertEquals(ReadingTheme.LIGHT, loaded.theme)
        assertEquals(1, loaded.fontSizeIndex)
        assertEquals(true, loaded.justify)
        // 这一项本身是合法的，坏的只有别的键，不应该被一起丢掉。
        assertEquals(true, loaded.glass)
    }
}
