package io.github.galizhajidanbaofan.plainpage.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import androidx.compose.foundation.layout.height

/**
 * 液态玻璃（liquid glass）。
 *
 * 观感配方参考了「纯 CSS 液态玻璃」那类做法的**视觉结构**：
 * 低不透明度的本体 + 对角高光 + 上缘亮线 + 下缘暗沿 + 轻微的内缩边缘，
 * 让人读成「一块有厚度的玻璃」，而不是一层灰白蒙版。
 *
 * 实现分两层：
 * 1. Haze（Apache-2.0）做真正的**背景模糊**，这一层 Compose 自己做不到；
 * 2. 本文件的 [liquidOptics] 用 Canvas 画高光/暗沿/边缘折射，纯绘制、零额外图层。
 *
 * 关于抄袭边界：参考仓库是 GPL-2.0，这里没有拷贝任何一行它的代码或资源，
 * 只按公开的视觉原理重画；坐标、比例、透明度都是按字宽/栏高重新算的。
 */
@Composable
fun rememberGlassState(): HazeState = rememberHazeState()

/**
 * 全局玻璃作用域。
 *
 * `PlainPageApp` 在 `Box` 里放一份，任何子组件都能拿到同一个 [HazeState]，
 * 不用再把 `glassState` 参数一层层往下传；玻璃关掉时这里给 null，调用方自动退回实心材质。
 */
internal data class GlassScope(val state: HazeState, val enabled: Boolean)

internal val LocalGlassScope = androidx.compose.runtime.staticCompositionLocalOf<GlassScope?> { null }

/** 当前是否开着玻璃；配合 [LocalGlassScope] 用。 */
@Composable
fun rememberCurrentGlassState(): HazeState? = LocalGlassScope.current?.let { if (it.enabled) it.state else null }

/**
 * 内容层里的「磨砂面」：**不采样背景**，只用半透明填充 + 光学层。
 *
 * 为什么不直接用 Haze：这些组件都画在 NavHost 内部，而 NavHost 正是被采样的那个节点，
 * 组件再去采样自己所在的那棵树会变成自采样（画面会糊成一片或干脆不更新）。
 * 所以内容层统一用这个「假磨砂」——观感和栏上的真玻璃一致，成本却只是一次绘制。
 */
fun Modifier.frostedSurface(
    tint: Color,
    cornerRadius: Dp,
    alpha: Float = 0.72f,
): Modifier = this
    .background(color = tint.copy(alpha = tint.alpha * alpha), shape = RoundedCornerShape(cornerRadius))
    .liquidOptics(cornerRadius, sheenScale = sheenScaleFor(tint))

/** 标记「这里画出来的像素可以被采样」。关掉玻璃时不挂任何节点，零开销。 */
fun Modifier.glassSource(state: HazeState, enabled: Boolean): Modifier =
    if (enabled) hazeSource(state) else this

/**
 * 玻璃栏本体。
 *
 * @param tintColor 玻璃底色（纸白/墨黑），压在模糊层上，避免模糊后发灰。
 * @param cornerRadius 圆角；通栏的栏传 0，悬浮卡片传 16.dp 之类。
 */
fun Modifier.liquidGlass(
    state: HazeState,
    tintColor: Color,
    enabled: Boolean,
    cornerRadius: Dp = 0.dp,
    tintAlpha: Float = 0.38f,
    fallbackAlpha: Float = 0.16f,
): Modifier = if (!enabled) {
    this
} else {
    // 兜底层只留很薄的一层（默认 0.16）：Haze 拿不到模糊时它保证文字还能读，
    // 但它绝不能厚到把模糊盖住——之前用 0.88 的实底，结果栏里就只剩一坨白色。
    this.background(
        color = tintColor.copy(alpha = tintColor.alpha * fallbackAlpha),
        shape = RoundedCornerShape(cornerRadius),
    )
        .hazeGlass(
            input = HazeInput.Sources(state),
            style = GlassStyle.regular.then {
                // 玻璃本体靠 tintAlpha 上色，和兜底层叠起来大约是 0.4 的观感，
                // 背景越花越能看出层次，这正是液态玻璃想要的效果。
                tint(tintColor.copy(alpha = tintAlpha))
                // GlassStyle.regular 自带一层偏白的底，深色主题下会把栏托成灰白色（实测）。
                // 这里用当前主题的底色覆盖掉，玻璃才跟着纸黑走。
                backgroundColor(tintColor.copy(alpha = 0.10f))
                shape(RoundedCornerShape(cornerRadius))
                // 参考稿的观感来自「高饱和 + 微增益对比」：模糊后的背景不能发灰。
                // 之前 1.40 + contrast(0.05) 会把浅色底压成灰调，标签栏看起来「脏」。
                // 现在只保留一点点饱和度，颜色交给后面的 tint 和白高光。
                chromaMultiplier(1.12f)
            },
        ).liquidOptics(cornerRadius, sheenScale = sheenScaleFor(tintColor))
}

/**
 * 高光强度按底色明暗缩放。
 *
 * 光学层全是白色高光：纸白底上看是「玻璃反光」，墨黑底上却会糊成一层灰罩
 * （实测深色主题的标题栏会变成浅灰）。深色底只保留约三成高光，边缘暗线相应减弱。
 */
private fun sheenScaleFor(tint: Color): Float =
    if (tint.luminance() < 0.4f) 0.32f else 1f

/**
 * 玻璃的光学层：对角高光、上缘亮线、下缘暗沿、左右边缘折射。
 *
 * 全部是普通的 Rect/Path 绘制，不额外开图层、不做离屏模糊，滚动时不会掉帧。
 */
fun Modifier.liquidOptics(cornerRadius: Dp = 0.dp, sheenScale: Float = 1f): Modifier = drawWithCache {
    val radiusPx = cornerRadius.toPx()
    val sheenAmount = sheenScale.coerceIn(0f, 1f)
    val corner = CornerRadius(radiusPx, radiusPx)
    val outline = Path().apply {
        addRoundRect(RoundRect(Rect(Offset.Zero, size), corner))
    }
    // 45° 对角高光：两端亮、中间透明（CSS 里 rgba(255,255,255,.8) → transparent → rgba(255,255,255,.8)）。
    val sheen = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.30f * sheenAmount),
        0.16f to Color.White.copy(alpha = 0.02f * sheenAmount),
        0.5f to Color.Transparent,
        0.84f to Color.White.copy(alpha = 0.02f * sheenAmount),
        1f to Color.White.copy(alpha = 0.26f * sheenAmount),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    // 上缘的亮带：玻璃表面迎着光的那一条。
    val topGlow = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.55f * sheenAmount),
        1f to Color.Transparent,
        startY = 0f,
        endY = size.height.coerceAtMost(14.dp.toPx()),
    )
    // 左右边缘的折射带：向内 6dp 迅速消失。
    val edge = 6.dp.toPx()
    val leftRefraction = Brush.horizontalGradient(
        0f to Color.White.copy(alpha = 0.16f * sheenAmount),
        1f to Color.Transparent,
        startX = 0f,
        endX = edge,
    )
    val rightRefraction = Brush.horizontalGradient(
        0f to Color.Transparent,
        1f to Color.White.copy(alpha = 0.12f * sheenAmount),
        startX = size.width - edge,
        endX = size.width,
    )
    onDrawWithContent {
        drawContent()
        clipPath(outline) {
            drawRect(brush = sheen)
            drawRect(brush = topGlow, size = Size(size.width, 14.dp.toPx()))
            drawRect(brush = leftRefraction, size = Size(edge, size.height))
            drawRect(
                brush = rightRefraction,
                topLeft = Offset(size.width - edge, 0f),
                size = Size(edge, size.height),
            )
            // 上缘亮线 / 下缘暗沿：一像素级别的「厚度」。
            drawLine(
                color = Color.White.copy(alpha = 0.65f * sheenAmount),
                start = Offset(0f, 0.75f),
                end = Offset(size.width, 0.75f),
                strokeWidth = 1.5f,
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.06f * (2f - sheenAmount)),
                start = Offset(0f, size.height - 0.75f),
                end = Offset(size.width, size.height - 0.75f),
                strokeWidth = 1.5f,
            )
            // 内缩一圈的极淡暗环，读起来像玻璃边缘的折射。
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.03f * (2f - sheenAmount)),
                topLeft = Offset(1.5f, 1.5f),
                size = Size(size.width - 3f, size.height - 3f),
                cornerRadius = CornerRadius(
                    (radiusPx - 1.5f).coerceAtLeast(0f),
                    (radiusPx - 1.5f).coerceAtLeast(0f),
                ),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
            )
        }
    }
}

/**
 * 顶部「玻璃标题栏 + 内容从下面滑过」的页面骨架。
 *
 * [content] 拿到的是**被采样的**修饰符：把它贴在滚动容器上，标题栏就能真的采样到
 * 从自己身下滑过的列表像素。标题栏本身不放进采样节点，避免自采样。
 * 内容容器记得自己留出 [headerHeight] 的顶部内边距，否则第一行会被标题栏压住。
 */
@Composable
fun GlassScreen(
    header: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit,
    headerBlockHeight: Dp = GlassHeaderBlockHeight,
) {
    val glassOn = LocalAppearance.current.glass
    val state = rememberGlassState()
    val tokens = LocalThemeTokens.current
    Box(modifier = Modifier.fillMaxSize()) {
        content(Modifier.fillMaxSize().glassSource(state, glassOn))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(glassHeaderPadding(headerBlockHeight))
                .then(
                    when {
                        !glassOn -> Modifier.background(tokens.card)
                        // 深色主题：haze-glass 的浅色底会把墨黑栏托成灰白（实测），
                        // 改用高不透明度的磨砂面，观感接近 iOS 深色材质，且不会泛灰。
                        tokens.card.luminance() < 0.4f ->
                            Modifier.frostedSurface(tokens.card, 0.dp, alpha = 0.94f)

                        else -> Modifier.liquidGlass(state, tokens.card, true)
                    },
                ),
        ) {
            header()
        }
    }
}

/** 大标题栏（大标题 + 副标题）的块高度，不含状态栏；与书架的选择栏对齐。 */
val GlassHeaderBlockHeight: Dp = 84.dp

@Composable
fun glassHeaderPadding(headerHeight: Dp): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + headerHeight
