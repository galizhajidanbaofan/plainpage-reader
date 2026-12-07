package io.github.galizhajidanbaofan.plainpage.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.ReadingFont
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.ShelfLayout
import io.github.galizhajidanbaofan.plainpage.ui.components.IosIcons
import io.github.galizhajidanbaofan.plainpage.ui.components.IosLargeTitleHeader
import io.github.galizhajidanbaofan.plainpage.ui.components.IosListCard
import io.github.galizhajidanbaofan.plainpage.ui.components.IosRow
import io.github.galizhajidanbaofan.plainpage.ui.components.IosSectionHeader
import io.github.galizhajidanbaofan.plainpage.ui.components.IosSegmentedControl
import io.github.galizhajidanbaofan.plainpage.ui.components.IosSwitch
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingTheme
import io.github.galizhajidanbaofan.plainpage.ui.components.GlassScreen
import io.github.galizhajidanbaofan.plainpage.ui.components.GlassHeaderBlockHeight
import androidx.compose.foundation.layout.padding
import io.github.galizhajidanbaofan.plainpage.ui.components.glassHeaderPadding

/**
 * 设置。按 iOS「设置」的 insets 分组组织：小标题 + 白卡 + 发丝线，
 * 三选一分段控件做主题/翻页/布局，字体是四行带勾选的列表。
 *
 * 所有开关都直接写回 [onAppearanceChange]；持久化在 Repository 那一层，
 * 界面代码不需要知道存哪儿。
 */
private val TAB_BAR_CLEARANCE = 96.dp

@Composable
fun SettingsScreen(
    categoryCount: Int,
    onManageCategories: () -> Unit,
    appearance: AppearanceState,
    onAppearanceChange: (AppearanceState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "—"
    }

    Surface(color = tokens.paper, modifier = modifier.fillMaxSize()) {
        GlassScreen(
            header = {
                IosLargeTitleHeader(
                    title = stringResource(R.string.nav_settings),
                    paintBackground = false,
                )
            },
            content = { contentModifier ->
        Column(
            modifier = contentModifier
                .verticalScroll(rememberScrollState())
                .padding(top = glassHeaderPadding(GlassHeaderBlockHeight)),
        ) {

            IosSectionHeader(text = stringResource(R.string.settings_reading_theme))
            IosSegmentedControl(
                options = listOf(
                    stringResource(R.string.theme_light),
                    stringResource(R.string.theme_dark),
                    stringResource(R.string.theme_sepia),
                ),
                selectedIndex = ReadingTheme.entries.indexOf(appearance.theme),
                onSelect = { index ->
                    onAppearanceChange(appearance.copy(theme = ReadingTheme.entries[index]))
                },
            )

            IosSectionHeader(text = stringResource(R.string.settings_font))
            IosListCard {
                FontRows(
                    selected = appearance.font,
                    onSelect = { onAppearanceChange(appearance.copy(font = it)) },
                )
            }

            IosSectionHeader(text = stringResource(R.string.settings_typography))
            TypographyRow(
                label = stringResource(R.string.settings_font_size),
                options = listOf(
                    stringResource(R.string.settings_font_size_small),
                    stringResource(R.string.settings_font_size_normal),
                    stringResource(R.string.settings_font_size_large),
                    stringResource(R.string.settings_font_size_xlarge),
                ),
                selectedIndex = appearance.fontSizeIndex,
                onSelect = { index -> onAppearanceChange(appearance.copy(fontSizeIndex = index)) },
            )
            TypographyRow(
                label = stringResource(R.string.settings_line_spacing),
                options = listOf(
                    stringResource(R.string.settings_line_spacing_tight),
                    stringResource(R.string.settings_line_spacing_normal),
                    stringResource(R.string.settings_line_spacing_loose),
                ),
                selectedIndex = appearance.lineSpacingIndex,
                onSelect = { index -> onAppearanceChange(appearance.copy(lineSpacingIndex = index)) },
            )
            TypographyRow(
                label = stringResource(R.string.settings_page_margin),
                options = listOf(
                    stringResource(R.string.settings_page_margin_narrow),
                    stringResource(R.string.settings_page_margin_normal),
                    stringResource(R.string.settings_page_margin_wide),
                ),
                selectedIndex = appearance.pageMarginIndex,
                onSelect = { index -> onAppearanceChange(appearance.copy(pageMarginIndex = index)) },
            )
            TypographyRow(
                label = stringResource(R.string.settings_align),
                options = listOf(
                    stringResource(R.string.settings_align_justify),
                    stringResource(R.string.settings_align_start),
                ),
                selectedIndex = if (appearance.justify) 0 else 1,
                onSelect = { index -> onAppearanceChange(appearance.copy(justify = index == 0)) },
            )

            IosSectionHeader(text = stringResource(R.string.settings_reading_mode))
            IosSegmentedControl(
                options = listOf(
                    stringResource(R.string.mode_paged),
                    stringResource(R.string.mode_scroll),
                ),
                selectedIndex = ReadingMode.entries.indexOf(appearance.readingMode),
                onSelect = { index ->
                    onAppearanceChange(appearance.copy(readingMode = ReadingMode.entries[index]))
                },
            )

            IosSectionHeader(text = stringResource(R.string.settings_shelf_layout))
            IosSegmentedControl(
                options = listOf(
                    stringResource(R.string.layout_list),
                    stringResource(R.string.layout_grid),
                ),
                selectedIndex = ShelfLayout.entries.indexOf(appearance.shelfLayout),
                onSelect = { index ->
                    onAppearanceChange(appearance.copy(shelfLayout = ShelfLayout.entries[index]))
                },
            )

            IosSectionHeader(text = stringResource(R.string.settings_library))
            IosListCard {
                IosRow(
                    title = stringResource(R.string.category_manage_title),
                    value = stringResource(R.string.category_manage_count, categoryCount),
                    chevron = true,
                    onClick = onManageCategories,
                )
            }

            IosSectionHeader(text = stringResource(R.string.settings_interface))
            IosListCard {
                IosRow(
                    title = stringResource(R.string.settings_glass),
                    trailing = {
                        IosSwitch(
                            checked = appearance.glass,
                            onCheckedChange = { onAppearanceChange(appearance.copy(glass = it)) },
                        )
                    },
                )
            }

            IosSectionHeader(text = stringResource(R.string.settings_about))
            IosListCard {
                IosRow(
                    title = stringResource(R.string.settings_version_label),
                    value = versionName,
                    showDivider = true,
                )
                IosRow(
                    title = stringResource(R.string.settings_license_label),
                    value = stringResource(R.string.settings_license_value),
                    showDivider = false,
                )
            }

            // 玻璃标签栏是浮在内容之上的，末尾留出它的高度，最后一条才不会被挡住。
            Spacer(modifier = Modifier.height(TAB_BAR_CLEARANCE))
        }
            },
        )
    }
}

/**
 * 「标签 + 分段控件」一行。
 *
 * 四个控件直接摞在一起会糊成一整块（每块都有圆角底色，中间没有呼吸），
 * 所以统一加上小标题与间距：标签到控件 6dp、控件到下一行 14dp（AGENTS.md 第 5 条）。
 */
@Composable
private fun TypographyRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Column(modifier = Modifier.padding(bottom = 14.dp)) {
        Text(
            text = label,
            style = styles.rowSubtitle,
            color = tokens.textSecondary,
            modifier = Modifier.padding(start = 32.dp, bottom = 6.dp),
        )
        IosSegmentedControl(
            options = options,
            selectedIndex = selectedIndex.coerceIn(options.indices),
            onSelect = onSelect,
        )
    }
}

@Composable
private fun FontRows(selected: ReadingFont, onSelect: (ReadingFont) -> Unit) {
    val tokens = LocalThemeTokens.current
    val options = listOf(
        ReadingFont.SYSTEM to R.string.font_system,
        ReadingFont.SONG to R.string.font_song,
        ReadingFont.KAI to R.string.font_kai,
        ReadingFont.DENG to R.string.font_deng,
    )
    options.forEachIndexed { index, (font, labelRes) ->
        IosRow(
            title = stringResource(labelRes),
            showDivider = index != options.lastIndex,
            onClick = { onSelect(font) },
            trailing = if (font == selected) {
                {
                    Icon(
                        imageVector = IosIcons.Checkmark,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
            } else {
                null
            },
        )
    }
}
