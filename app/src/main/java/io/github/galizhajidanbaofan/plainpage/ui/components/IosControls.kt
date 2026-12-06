package io.github.galizhajidanbaofan.plainpage.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens

/**
 * iOS 风格的输入框：不带边框的浅灰圆角块，16sp，聚焦时只靠光标提示。
 *
 * 用 [BasicTextField] 而不是 Material 的 TextField —— 后者自带 label/下划线/水波纹，
 * 要做成 iOS 观感反而要一条条关掉。
 */
@Composable
fun IosTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusRequester: FocusRequester? = null,
    onSubmit: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val focusManager = LocalFocusManager.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(tokens.fill, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, style = styles.rowTitle, color = tokens.textSecondary)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = styles.rowTitle.copy(color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    onSubmit?.invoke()
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        )
    }
}

/**
 * iOS 的上下文菜单：14dp 圆角白卡、行高 44dp、分隔线内缩、破坏性动作红色。
 *
 * Compose 的 [DropdownMenu] 已经处理了定位与返回键，这里只换皮。
 */
@Composable
fun IosMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalThemeTokens.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = tokens.paper,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.width(200.dp)) { content() }
    }
}

/** 菜单项；`destructive` 用 iOS 的红色，右侧不再画箭头。 */
@Composable
fun IosMenuItem(
    text: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
    showDivider: Boolean = false,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text,
                style = styles.rowTitle,
                color = when {
                    !enabled -> tokens.textSecondary.copy(alpha = 0.5f)
                    destructive -> Color(0xFFFF3B30)
                    else -> tokens.textPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = tokens.divider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

/**
 * iOS 风格确认框：居中标题 + 说明 + 一条横向分隔线 + 左右两个等宽按钮。
 *
 * 和 Material 的 AlertDialog 差别在「按钮横排等宽、无圆角悬浮块」，
 * 这也是 iOS 上删除/确认时最容易被认出来的那一点。
 */
@Composable
fun IosDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    dismissText: String,
    destructive: Boolean = false,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val glass = LocalAppearance.current.glass
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (glass) Color.Transparent else tokens.card,
            modifier = Modifier
                .width(280.dp)
                .shadow(elevation = 24.dp, shape = RoundedCornerShape(14.dp))
                .then(
                    // 弹窗也是「浮在内容之上」的材质，玻璃开启时给同样的高光与边缘折射。
                    if (glass) Modifier.frostedSurface(tokens.card, 14.dp, alpha = 0.94f) else Modifier,
                ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = title,
                    style = styles.rowTitle.copy(fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = styles.rowSubtitle,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = tokens.divider, thickness = 0.5.dp)
                Row(modifier = Modifier.fillMaxWidth()) {
                    DialogButton(
                        text = dismissText,
                        color = tokens.accent,
                        modifier = Modifier.weight(1f),
                        onClick = onDismissRequest,
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(44.dp)
                            .background(tokens.divider),
                    )
                    DialogButton(
                        text = confirmText,
                        color = if (destructive) Color(0xFFFF3B30) else tokens.accent,
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogButton(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val styles = LocalTextStyles.current
    Box(
        modifier = modifier
            .height(44.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = styles.rowTitle,
            color = color,
            maxLines = 1,
        )
    }
}

/** 轻量反馈：居中的深色胶囊，用来告诉用户「已新建 / 已删除」这类一次性结果。 */
@Composable
fun IosToast(message: String, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val glass = LocalAppearance.current.glass
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        modifier = modifier
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(50))
            .then(
                if (glass) {
                    Modifier.frostedSurface(tokens.textPrimary, 50.dp, alpha = 0.82f)
                } else {
                    Modifier.background(tokens.textPrimary.copy(alpha = 0.88f), RoundedCornerShape(50))
                },
            ),
    ) {
        Text(
            text = message,
            style = styles.rowSubtitle.copy(fontSize = 14.sp),
            color = tokens.paper,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}
