package io.github.galizhajidanbaofan.plainpage.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfFiltersTest {

    private fun book(id: Long, title: String, format: BookFormat) = Book(
        id = id,
        title = title,
        format = format,
        localPath = "books/$id.bin",
        sourceUri = "content://test/$id",
        byteSize = 1024L,
        importedAt = 0L,
        lastOpenedAt = null,
    )

    private val books = listOf(
        book(1, "红楼梦", BookFormat.EPUB),
        book(2, "围城", BookFormat.TXT),
        book(3, "深度学习", BookFormat.PDF),
        book(4, "会议纪要", BookFormat.DOCX),
    )

    @Test
    fun sanitizeNameTrimsAndCollapsesNewlines() {
        assertEquals("技术 书", ShelfFilters.sanitizeName("  技术\n书  "))
        assertNull(ShelfFilters.sanitizeName("   "))
    }

    @Test
    fun sanitizeNameCapsLength() {
        val long = "书".repeat(ShelfFilters.MAX_NAME_LENGTH + 10)
        assertEquals(ShelfFilters.MAX_NAME_LENGTH, ShelfFilters.sanitizeName(long)?.length)
    }

    @Test
    fun duplicateDetectionIgnoresCaseAndSpacing() {
        val existing = listOf(Category(1, "Tech"), Category(2, "通勤读"))
        assertTrue(ShelfFilters.isDuplicate(" tech ", existing))
        assertTrue(ShelfFilters.isDuplicate("通勤读", existing))
        assertTrue(!ShelfFilters.isDuplicate("Tech", existing, exceptId = 1))
    }

    @Test
    fun formatFilterKeepsOnlyThatFormat() {
        val filtered = ShelfFilters.apply(books, emptyMap(), ShelfFilter.Format(BookFormat.TXT))
        assertEquals(listOf("围城"), filtered.map { it.title })
    }

    @Test
    fun categoryFilterNeedsAtLeastOneMembership() {
        val assignments = mapOf(1L to setOf(7L, 8L), 3L to setOf(8L))
        val filtered = ShelfFilters.apply(
            books,
            assignments,
            ShelfFilter.ByCategory(categoryId = 8L, name = "经典"),
        )
        assertEquals(listOf("红楼梦", "深度学习"), filtered.map { it.title })
    }

    @Test
    fun allFilterKeepsOrder() {
        assertEquals(books, ShelfFilters.apply(books, emptyMap(), ShelfFilter.All))
    }

    @Test
    fun availableListsAllThenFormatsThenCategories() {
        val available = ShelfFilters.available(
            books = books,
            categories = listOf(Category(2, "通勤读"), Category(1, "技术书")),
        )
        assertEquals(ShelfFilter.All, available.first())
        val formats = available.filterIsInstance<ShelfFilter.Format>().map { it.format }
        assertEquals(listOf(BookFormat.EPUB, BookFormat.TXT, BookFormat.PDF, BookFormat.DOCX), formats)
        val names = available.filterIsInstance<ShelfFilter.ByCategory>().map { it.name }
        assertEquals(listOf("技术书", "通勤读"), names)
    }

    @Test
    fun availableSkipsFormatsMissingFromShelf() {
        val onlyText = listOf(book(9, "围城", BookFormat.TXT))
        val available = ShelfFilters.available(onlyText, emptyList())
        assertEquals(
            listOf(ShelfFilter.All, ShelfFilter.Format(BookFormat.TXT)),
            available,
        )
    }
}
