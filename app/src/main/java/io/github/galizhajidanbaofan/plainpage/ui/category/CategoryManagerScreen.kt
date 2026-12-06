package io.github.galizhajidanbaofan.plainpage.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.galizhajidanbaofan.plainpage.ui.components.IosDialog
import io.github.galizhajidanbaofan.plainpage.ui.components.IosTextField
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.ui.components.IosButton
import io.github.galizhajidanbaofan.plainpage.ui.components.IosListCard
import io.github.galizhajidanbaofan.plainpage.ui.components.IosNavBar
import io.github.galizhajidanbaofan.plainpage.ui.components.IosRow
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens

private val DANGER = Color(0xFFFF3B30)

/**
 * 分类管理：改名、删除、新建。
 *
 * 删分类只删分类与关联，书本身不动——确认框里写明这一点，
 * 否则用户会以为删分类等于删书。
 */
@Composable
fun CategoryManagerScreen(
    categories: List<Category>,
    counts: Map<Long, Int>,
    duplicate: Boolean,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onCreate: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalThemeTokens.current

    var renaming by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        IosNavBar(
            title = stringResource(R.string.category_manage_title),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
        )
        // 标题只在导航栏里出现一次（居中）；这里只留一行计数，
        // 并且和下面的列表卡片拉开 12dp，不然小字像贴在卡片边上。
        Text(
            text = stringResource(R.string.category_manage_count, categories.size),
            style = LocalTextStyles.current.rowSubtitle,
            color = LocalThemeTokens.current.textSecondary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            item {
                IosListCard {
                    if (categories.isEmpty()) {
                        IosRow(
                            title = stringResource(R.string.category_manage_empty),
                            showDivider = false,
                        )
                    } else {
                        categories.forEachIndexed { index, category ->
                            IosRow(
                                title = category.name,
                                value = stringResource(R.string.category_manage_books, counts[category.id] ?: 0),
                                showDivider = index != categories.lastIndex,
                                onClick = { renaming = category },
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IosButton(
                        text = stringResource(R.string.category_manage_create),
                        onClick = { creating = true },
                    )
                }
            }
        }
    }
    val current = renaming
    if (current != null) {
        CategoryNameDialog(
            title = stringResource(R.string.category_manage_rename),
            initial = current.name,
            duplicate = duplicate,
            onDismiss = {
                renaming = null
                onClearError()
            },
            onConfirm = { name ->
                onRename(current.id, name)
                renaming = null
                onClearError()
            },
            onDelete = {
                renaming = null
                deleting = current
            },
        )
    }

    if (creating) {
        CategoryNameDialog(
            title = stringResource(R.string.category_manage_create),
            initial = "",
            duplicate = duplicate,
            onDismiss = {
                creating = false
                onClearError()
            },
            onConfirm = { name ->
                onCreate(name)
                creating = false
                onClearError()
            },
        )
    }

    val removing = deleting
    if (removing != null) {
        IosDialog(
            title = stringResource(R.string.category_manage_delete_title, removing.name),
            message = stringResource(R.string.category_manage_delete_message),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                onDelete(removing.id)
                deleting = null
            },
            onDismissRequest = { deleting = null },
        )
    }
}

/**
 * 新建与重命名共用同一个对话框：iOS 风格卡片（居中标题 + 圆角输入框 + 底部分隔线按钮）。
 * 重命名模式下多一条「删除分类」。
 */
@Composable
private fun CategoryNameDialog(
    title: String,
    initial: String,
    duplicate: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    var text by remember(initial) { mutableStateOf(initial) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.card,
            modifier = Modifier
                .width(300.dp)
                .shadow(elevation = 24.dp, shape = RoundedCornerShape(16.dp)),
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
                Text(
                    text = title,
                    style = styles.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(14.dp))
                IosTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = stringResource(R.string.shelf_category_new_hint),
                )
                if (duplicate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.shelf_category_duplicate),
                        style = styles.caption,
                        color = DANGER,
                    )
                }
                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.category_manage_delete),
                        style = styles.rowSubtitle,
                        color = DANGER,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDelete)
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = tokens.divider, thickness = 1.dp)
                Row(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = styles.rowTitle,
                        color = tokens.accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onDismiss)
                            .padding(top = 14.dp),
                    )
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(tokens.divider))
                    Text(
                        text = stringResource(R.string.action_done),
                        style = styles.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                        color = if (text.isBlank()) tokens.textSecondary else tokens.accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = text.isNotBlank()) { onConfirm(text) }
                            .padding(top = 14.dp),
                    )
                }
            }
        }
    }
}
