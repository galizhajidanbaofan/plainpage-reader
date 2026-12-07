package io.github.galizhajidanbaofan.plainpage.ui.recent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galizhajidanbaofan.plainpage.R
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.ui.components.IosLargeTitleHeader
import io.github.galizhajidanbaofan.plainpage.ui.components.IosProgressLine
import io.github.galizhajidanbaofan.plainpage.ui.format.DisplayFormats
import io.github.galizhajidanbaofan.plainpage.ui.format.label
import io.github.galizhajidanbaofan.plainpage.ui.shelf.BookCover
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalTextStyles
import io.github.galizhajidanbaofan.plainpage.ui.theme.LocalThemeTokens
import io.github.galizhajidanbaofan.plainpage.ui.components.GlassScreen
import io.github.galizhajidanbaofan.plainpage.ui.components.GlassHeaderBlockHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.galizhajidanbaofan.plainpage.ui.components.glassHeaderPadding

/**
 * 最近阅读。按最近打开时间倒序，点一行就接着上次的位置读。
 *
 * 布局沿用 iOS 的分组列表：一张圆角白卡装所有行，行间发丝线从文字起点内缩。
 */
@Composable
fun RecentScreen(
    books: List<Book>,
    modifier: Modifier = Modifier,
    loadCover: suspend (Book) -> android.graphics.Bitmap? = { null },
    onOpen: (Book) -> Unit,
    onDelete: (Book) -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val headerHeight = glassHeaderPadding(GlassHeaderBlockHeight)
    Surface(color = tokens.paper, modifier = modifier.fillMaxSize()) {
        GlassScreen(
            header = {
                IosLargeTitleHeader(
                    title = stringResource(R.string.nav_recent),
                    subtitle = if (books.isEmpty()) {
                        null
                    } else {
                        stringResource(R.string.recent_kicker, books.size)
                    },
                    paintBackground = false,
                )
            },
            content = { contentModifier ->
            if (books.isEmpty()) {
                EmptyRecent(
                    modifier = contentModifier
                        .padding(top = headerHeight)
                        .verticalScroll(rememberScrollState()),
                )
            } else {
                LazyColumn(
                    modifier = contentModifier,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = headerHeight + 14.dp,
                        end = 16.dp,
                        bottom = 96.dp,
                    ),
                ) {
                    items(books, key = { it.id }) { book ->
                        val index = books.indexOf(book)
                        val top = if (index == 0) 12.dp else 0.dp
                        val bottom = if (index == books.lastIndex) 12.dp else 0.dp
                        RecentRow(
                            book = book,
                            loadCover = loadCover,
                            shape = RoundedCornerShape(
                                topStart = top,
                                topEnd = top,
                                bottomStart = bottom,
                                bottomEnd = bottom,
                            ),
                            showDivider = index != books.lastIndex,
                            onOpen = { onOpen(book) },
                            onDelete = { onDelete(book) },
                        )
                    }
                }
            }
            },
        )
    }
}

@Composable
private fun RecentRow(
    book: Book,
    loadCover: suspend (Book) -> android.graphics.Bitmap?,
    shape: RoundedCornerShape,
    showDivider: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    val fraction = DisplayFormats.barFraction(book.readingLocation)
    val summary = DisplayFormats.progressSummary(book.readingLocation)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(
                book = book,
                loadCover = loadCover,
                modifier = Modifier
                    .width(44.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(5.dp)),
                showFormatLabel = true,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = styles.rowTitle,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.shelf_meta,
                        book.format.label,
                        DisplayFormats.bytes(book.byteSize),
                        DisplayFormats.lastRead(book.lastOpenedAt),
                    ),
                    style = styles.rowSubtitle,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (fraction != null) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IosProgressLine(
                            fraction = fraction,
                            modifier = Modifier.weight(1f),
                            height = 3,
                        )
                        if (summary != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = summary, style = styles.caption, color = tokens.textSecondary)
                        }
                    }
                }
            }
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                Text(
                    text = "•••",
                    style = styles.rowSubtitle,
                    color = tokens.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { menuOpen = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.action_delete), color = Color(0xFFFF3B30)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = tokens.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(start = 68.dp),
            )
        }
    }
}

@Composable
private fun EmptyRecent(modifier: Modifier = Modifier) {
    val tokens = LocalThemeTokens.current
    val styles = LocalTextStyles.current
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.recent_empty_title),
            style = styles.emptyTitle,
            color = tokens.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.recent_empty_hint),
            style = styles.emptyHint,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
