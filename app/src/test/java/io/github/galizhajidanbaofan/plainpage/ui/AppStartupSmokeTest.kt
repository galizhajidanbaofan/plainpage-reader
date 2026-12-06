package io.github.galizhajidanbaofan.plainpage.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsDisplayed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 启动冒烟：整条链（Application → AppContainer → Room → ViewModel → 首屏 Compose）跑一遍。
 * 用户报过「打开瞬间闪退」，单测只覆盖局部逻辑时抓不到，这里抓。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AppStartupSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstScreenShowsShelfTitle() {
        compose.onAllNodesWithText("资料").onFirst().assertIsDisplayed()
    }
}
