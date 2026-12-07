package io.github.galizhajidanbaofan.plainpage.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens

/**
 * iOS 风格的基础零件。规则来自 iOS Human Interface Guidelines，落到本项目的具体尺寸：
 *
 * - 内容左右边距 16dp；分组卡片圆角 12dp（iOS 的 insetGrouped 是 10–12）；
 * - 列表行最小高度 52dp（≥44 的可点区域），分隔线从文字起点内缩；
 * - 大标题 34sp，滚动时才收起；导航栏 44dp 高、底部一条发丝线；
 * - 分段控件：3dp 外内边距 + 白色滑块 + 轻微阴影；
 * - 开关用系统 Switch 的形状，轨道换成 iOS 的绿色。
 */
private val CardShape = RoundedCornerShape(12.dp)
private val SegmentShape = RoundedCornerShape(9.dp)

/** 列表分组的小标题：13sp 次要色，左边距比内容多 4dp，符合 iOS 的分组观感。 */
@Composable
fun IosSectionHeader(text: String, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Text(
        text = text,
        style = styles.sectionHeader,
        color = tokens.textSecondary,
        modifier = modifier.padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 7.dp),
    )
}

/** 分组卡片的说明文字（iOS 的 section footer），比 header 更淡。 */
@Composable
fun IosSectionFooter(text: String, modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Text(
        text = text,
        style = styles.caption,
        color = tokens.textSecondary,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 7.dp),
    )
}

/** 白色（深色下 #1C1C1E）的圆角分组卡。 */
@Composable
fun IosListCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalThemeTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(CardShape)
            .background(tokens.card),
        content = content,
    )
}

/**
 * 分组列表里的一行。
 *
 * [chevron] 为 true 时右侧画「>」，iOS 用它表示「点了会进下一级」；
 * [value] 是右侧的值文字（如「浅色」「12 本」）。
 */
@Composable
fun IosRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    showDivider: Boolean = true,
    titleColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val rowModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Column(modifier = rowModifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 16.dp, end = if (chevron) 8.dp else 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = styles.rowTitle,
                    color = titleColor ?: tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = styles.rowSubtitle,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (value != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = value, style = styles.rowValue, color = tokens.textSecondary)
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
            if (chevron) {
                Icon(
                    imageVector = IosIcons.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textSecondary.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(start = 6.dp, end = 4.dp)
                        .size(15.dp),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = tokens.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(start = if (leading != null) 72.dp else 16.dp),
            )
        }
    }
}

/** 大标题区：iOS 的 Large Title + 可选副标题 + 右侧动作（一般是蓝色文字按钮）。 */
@Composable
fun IosLargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    paintBackground: Boolean = true,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val glass = LocalAppearance.current.glass
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glass && paintBackground) {
                    Modifier.frostedSurface(tokens.card, 0.dp, alpha = 0.90f)
                } else {
                    Modifier
                },
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = styles.largeTitle,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = styles.rowSubtitle,
                color = tokens.textSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp),
            )
        }
    }
}

/** 页内导航栏：44dp 高、左侧返回、居中标题、右侧动作，底部一条发丝线。 */
@Composable
fun IosNavBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val glass = LocalAppearance.current.glass
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                // 导航栏画在 NavHost 内部，而 NavHost 本身是被采样的节点；
                // 在这里再挂 Haze 会变成自采样（画面糊成一片），所以栏一律用磨砂面。
                if (glass) {
                    Modifier.frostedSurface(tokens.card, 0.dp, alpha = 0.86f)
                } else {
                    Modifier.background(tokens.surface)
                },
            )
            .statusBarsPadding(),
    ) {
        // 标题必须相对**整条栏**居中：左右按钮不参与宽度分配，
        // 只叠在两端（之前用 Row + weight(1f) 时，标题会被左边的「返回」推偏）。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 左右各留出按钮的位置，标题过长时先省略，不会压到按钮上。
                    .padding(horizontal = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = styles.navTitle,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = styles.caption,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onBack != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = IosIcons.ChevronRight,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(180f),
                    )
                    if (backLabel != null) {
                        Text(text = backLabel, style = styles.rowTitle, color = tokens.accent)
                    }
                }
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        HorizontalDivider(color = tokens.divider, thickness = 0.5.dp)
    }
}

/** iOS 分段控件：灰底轨道 + 白色滑块 + 轻微阴影。 */
@Composable
fun IosSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(SegmentShape)
            .background(tokens.fill)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (selected) tokens.card else Color.Transparent)
                    .clickable(enabled = !selected) { onSelect(index) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = styles.rowSubtitle,
                    color = tokens.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** iOS 开关：形状用系统 Switch，轨道换绿色。 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = LocalThemeTokens.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFFFFFFFF),
            checkedTrackColor = Color(0xFF34C759),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color(0xFFFFFFFF),
            uncheckedTrackColor = tokens.fill,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

/** 蓝色实心按钮（空状态里的主操作）。 */
@Composable
fun IosButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 是否跟随全局玻璃材质；关掉就是纯色块（用户要求空状态的主按钮保持素色）。 */
    useGlass: Boolean = true,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val glass = useGlass && LocalAppearance.current.glass
    val shape = RoundedCornerShape(12.dp)
    val fill = if (enabled) tokens.accent else tokens.fill
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                // 玻璃开启时按钮也走同一套材质：高光、上缘亮线、边缘折射。
                if (glass) Modifier.frostedSurface(fill, 12.dp, alpha = 0.94f) else Modifier.background(fill),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = styles.rowTitle.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) tokens.onAccent else tokens.textSecondary,
        )
    }
}

/** 细进度条：阅读进度用，圆头。 */
@Composable
fun IosProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Int = 3) {
    val tokens = LocalThemeTokens.current
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(height.dp / 2f))
            .background(tokens.fill),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped.coerceAtLeast(0.001f))
                .height(height.dp)
                .clip(RoundedCornerShape(height.dp / 2f))
                .background(tokens.accent),
        )
    }
}

/** 底部 TabBar 的一项。 */
data class IosTab(val label: String, val icon: ImageVector)

/** 底部 TabBar：图标 + 10sp 标签，选中用 tint 蓝，顶部一条发丝线。 */
@Composable
fun IosTabBar(
    tabs: List<IosTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    glassState: dev.chrisbanes.haze.HazeState? = null,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val glass = LocalAppearance.current.glass
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glass && glassState != null && tokens.card.luminance() >= 0.4f) {
                    Modifier.liquidGlass(glassState, tokens.card, enabled = true)
                } else if (glass && glassState != null) {
                    // 深色主题不走向量模糊，直接高不透明度磨砂（见 GlassScreen 里的说明）。
                    Modifier.frostedSurface(tokens.card, 0.dp, alpha = 0.94f)
                } else if (glass) {
                    Modifier
                        .background(tokens.card.copy(alpha = 0.80f))
                        .liquidOptics()
                } else {
                    Modifier.background(tokens.surface)
                },
            )
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = tokens.divider, thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val tint = if (selected) tokens.accent else tokens.textSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !selected) { onSelect(index) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = tab.label, style = styles.caption, color = tint)
                }
            }
        }
    }
}
