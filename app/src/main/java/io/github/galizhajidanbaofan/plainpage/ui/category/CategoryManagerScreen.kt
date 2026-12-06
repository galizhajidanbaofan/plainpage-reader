package io.github.galizhajidanbaofan.plainpage.ui.category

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.galizhajidanbaofan.plainpage.ui.components.IosLargeTitleHeader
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
        IosLargeTitleHeader(
            title = stringResource(R.string.category_manage_title),
            subtitle = stringResource(R.string.category_manage_count, categories.size),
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
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = tokens.card,
            title = { Text(text = stringResource(R.string.category_manage_delete_title, removing.name)) },
            text = { Text(text = stringResource(R.string.category_manage_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(removing.id)
                    deleting = null
                }) {
                    Text(text = stringResource(R.string.action_delete), color = DANGER)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(text = stringResource(R.string.action_cancel), color = tokens.accent)
                }
            },
        )
    }
}

/** 新建与重命名共用同一个输入框对话框；重命名模式下多一条删除入口。 */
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
    var text by remember(initial) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.card,
        title = { Text(text = title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = duplicate,
                    placeholder = { Text(text = stringResource(R.string.shelf_category_new_hint)) },
                )
                if (duplicate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.shelf_category_duplicate),
                        color = DANGER,
                        fontSize = 13.sp,
                    )
                }
                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = DANGER,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .clickable(onClick = onDelete)
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) {
                Text(
                    text = stringResource(R.string.action_done),
                    color = if (text.isBlank()) tokens.textSecondary else tokens.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel), color = tokens.accent)
            }
        },
    )
}
