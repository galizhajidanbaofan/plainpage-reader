package io.github.galizhajidanbaofan.plainpage.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * iOS 26 那种「液态玻璃」：栏体不是半透明白块，而是真的把身后的内容模糊后画上来，
 * 再叠一层色偏与顶部高光。底层由 Haze（Apache-2.0）完成，自己实现不了真正的背景模糊。
 *
 * 用法两步：
 * 1. 滚动内容加 [glassSource]，给玻璃栏提供可采样的图层；
 * 2. 叠在内容之上的栏加 [glassOverlay]。
 */
@Composable
fun rememberGlassState(): HazeState = rememberHazeState()

/** 标记「这里画出来的像素可以被采样」。关掉玻璃时不挂任何节点，零开销。 */
fun Modifier.glassSource(state: HazeState, enabled: Boolean): Modifier =
    if (enabled) hazeSource(state) else this

/** 玻璃栏本体。`tintColor` 取纸白/墨黑，让模糊层有底色而不发灰。 */
fun Modifier.glassOverlay(
    state: HazeState,
    tintColor: Color,
    enabled: Boolean,
): Modifier = if (!enabled) {
    this
} else {
    hazeGlass(
        input = HazeInput.Sources(state),
        style = GlassStyle.regular.then {
            tint(tintColor)
            shape(RoundedCornerShape(0.dp))
        },
    )
}
