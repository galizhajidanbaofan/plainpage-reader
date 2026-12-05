package io.github.galizhajidanbaofan.plainpage.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 几个自绘的线条图标（24×24 画布、1.9 线宽、圆头圆角），风格对齐 iOS 的 SF Symbols。
 *
 * 为什么不引 `material-icons-extended`：那套图标是填充式、笔画重，和这里的细线语言不搭，
 * 而且会给包体和 R8 增加无谓负担。这里只有底部导航和列表需要的 6 个图标。
 */
object IosIcons {

    private fun icon(
        name: String,
        strokeWidth: Float = 1.9f,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    /** 实心图标：播放/暂停这种「面」而不是「线」的形状。 */
    private fun solidIcon(
        name: String,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathBuilder = block,
        )
    }.build()

    /** 播放：实心三角。 */
    val Play: ImageVector = solidIcon("IosPlay") {
        moveTo(8.4f, 5.4f)
        lineTo(19.2f, 12f)
        lineTo(8.4f, 18.6f)
        close()
    }

    /** 暂停：两条实心竖条。 */
    val Pause: ImageVector = solidIcon("IosPause") {
        moveTo(8.2f, 5.6f)
        horizontalLineToRelative(2.9f)
        verticalLineToRelative(12.8f)
        horizontalLineToRelative(-2.9f)
        close()
        moveTo(12.9f, 5.6f)
        horizontalLineToRelative(2.9f)
        verticalLineToRelative(12.8f)
        horizontalLineToRelative(-2.9f)
        close()
    }

    /** 书架：两本并排立着的书。 */
    val Books: ImageVector = icon("IosBooks") {
        // 两本立着的书：左边一本稍矮、右边一本稍高，贴底对齐，读起来像书架而不是两根竖线。
        moveTo(4.2f, 6.4f)
        horizontalLineToRelative(6.1f)
        verticalLineToRelative(12.6f)
        horizontalLineToRelative(-6.1f)
        close()
        moveTo(13.7f, 4.2f)
        horizontalLineToRelative(6.1f)
        verticalLineToRelative(14.8f)
        horizontalLineToRelative(-6.1f)
        close()
        // 书脊上的一小段横线，给「书」一点细节。
        moveTo(6.1f, 10.2f)
        horizontalLineToRelative(2.3f)
    }

    /** 最近：时钟。 */
    val Clock: ImageVector = icon("IosClock") {
        moveTo(12f, 3.2f)
        arcToRelative(8.8f, 8.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 0f, 17.6f)
        arcToRelative(8.8f, 8.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 0f, -17.6f)
        close()
        moveTo(12f, 7.4f)
        verticalLineToRelative(4.9f)
        lineTo(15.4f, 14.3f)
    }

    /** 设置：三条滑杆（比齿轮更好画，也更贴近 iOS 的「控制」语义）。 */
    val Sliders: ImageVector = icon("IosSliders") {
        moveTo(3.6f, 7.2f)
        horizontalLineTo(20.4f)
        moveTo(3.6f, 12f)
        horizontalLineTo(20.4f)
        moveTo(3.6f, 16.8f)
        horizontalLineTo(20.4f)
        // 三根滑杆的把手：短竖线比小圆点更好画，也更接近 iOS 控制中心的观感。
        moveTo(15.4f, 5.2f)
        verticalLineTo(9.2f)
        moveTo(8.6f, 10f)
        verticalLineTo(14f)
        moveTo(13.6f, 14.8f)
        verticalLineTo(18.8f)
    }

    /** 加号：导入。 */
    val Plus: ImageVector = icon("IosPlus", strokeWidth = 2.1f) {
        moveTo(12f, 5f)
        verticalLineTo(19f)
        moveTo(5f, 12f)
        horizontalLineTo(19f)
    }

    /** 列表右侧的 chevron。 */
    val ChevronRight: ImageVector = icon("IosChevronRight", strokeWidth = 2.2f) {
        moveTo(9.2f, 5.2f)
        lineTo(15.6f, 12f)
        lineTo(9.2f, 18.8f)
    }

    /** 选中标记。 */
    val Checkmark: ImageVector = icon("IosCheckmark", strokeWidth = 2.3f) {
        moveTo(4.4f, 12.8f)
        lineTo(9.6f, 18f)
        lineTo(19.8f, 6.2f)
    }
}
