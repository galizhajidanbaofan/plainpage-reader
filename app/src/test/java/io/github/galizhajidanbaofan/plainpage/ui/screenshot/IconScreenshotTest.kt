package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 应用图标的离屏预览：把自适应图标的「背景色 + 前景矢量」按系统的方式叠起来画一遍。
 *
 * 只验证图形本身（配色、安全区、缩放后是否糊）；真正的整圆/圆角裁剪、主题图标着色
 * 由启动器决定，这里用圆角与圆形各画一次做近似。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class IconScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun appIcon() {
        compose.setContent {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF2F2F7)),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(round = false)
                IconBadge(round = true)
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/28-app-icon.png")
    }

    /** 按启动器的方式把「背景色 + 前景矢量」叠一层，圆角与圆形各来一次。 */
    @androidx.compose.runtime.Composable
    private fun IconBadge(round: Boolean) {
        Box(
            modifier = Modifier
                .size(170.dp)
                .clip(if (round) CircleShape else RoundedCornerShape(38.dp))
                .background(colorResource(R.color.ic_launcher_background)),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
