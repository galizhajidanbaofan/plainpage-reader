package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.ui.components.glassSource
import io.github.galizhajidanbaofan.plainpage.ui.components.liquidGlass
import io.github.galizhajidanbaofan.plainpage.ui.components.rememberGlassState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 玻璃探针：只为了回答一个问题——离屏渲染里 Haze 到底有没有把背景糊掉。
 *
 * 画三条纹背景，再在上面叠三种不同透明度的玻璃条，对比纹理的清晰程度。
 * 如果三条都还能数清条纹，说明模糊在软件渲染下没生效，截图不能用来判断玻璃质量。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class GlassProbeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Stripes() {
        Column(modifier = Modifier.fillMaxSize()) {
            repeat(40) { index ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(if (index % 2 == 0) Color(0xFF1E88E5) else Color(0xFFE53935)),
                )
            }
        }
    }

    @Composable
    private fun ProbeBar(alpha: Float, label: String, glass: dev.chrisbanes.haze.HazeState) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .liquidGlass(glass, Color.White.copy(alpha = alpha), enabled = true),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Text(text = label, fontSize = 18.sp, color = Color.Black)
        }
    }

    @Test
    fun glassProbe() {
        compose.setContent {
            val glass = rememberGlassState()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize().glassSource(glass, true)) {
                    Stripes()
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(0.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Spacer(Modifier.height(80.dp))
                    ProbeBar(0.25f, "alpha 0.25", glass)
                    ProbeBar(0.55f, "alpha 0.55", glass)
                    ProbeBar(0.85f, "alpha 0.85", glass)
                    Spacer(Modifier.height(80.dp))
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/99-glass-probe.png")
    }
}
