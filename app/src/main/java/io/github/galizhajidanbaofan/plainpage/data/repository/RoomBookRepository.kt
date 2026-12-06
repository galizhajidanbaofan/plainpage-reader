package io.github.galizhajidanbaofan.plainpage.data.repository

import io.github.galizhajidanbaofan.plainpage.data.local.BookCategoryEntity
import io.github.galizhajidanbaofan.plainpage.data.local.BookDao
import io.github.galizhajidanbaofan.plainpage.data.local.CategoryDao
import io.github.galizhajidanbaofan.plainpage.data.local.CategoryEntity
import io.github.galizhajidanbaofan.plainpage.data.local.toDomain
import io.github.galizhajidanbaofan.plainpage.data.local.toEntity
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.Category
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocation
import io.github.galizhajidanbaofan.plainpage.domain.model.ReadingLocationCodec
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room 实现。所有映射都走 `toDomain()`：遇到无法识别的格式名会返回 null 并被过滤掉，
 * 这样一条脏数据最多让一本书消失，而不是让整个书架崩掉。
 */
class RoomBookRepository(private val dao: BookDao, private val categoryDao: CategoryDao) : BookRepository {

    override fun observeShelf(): Flow<List<Book>> =
        dao.observeShelf().map { entities -> entities.mapNotNull { it.toDomain() } }

    override fun observeRecent(limit: Int): Flow<List<Book>> =
        dao.observeRecent(limit).map { entities -> entities.mapNotNull { it.toDomain() } }

    override suspend fun find(id: Long): Book? = dao.findById(id)?.toDomain()

    override fun observeBook(id: Long): Flow<Book?> = dao.observeById(id).map { it?.toDomain() }

    override suspend fun insert(book: Book): Long = dao.insert(book.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun deleteBooks(ids: Collection<Long>) = dao.deleteByIds(ids)

    override suspend fun markOpened(id: Long, atMillis: Long) = dao.updateLastOpened(id, atMillis)

    override suspend fun saveLocation(id: Long, location: ReadingLocation?) =
        dao.updateReadingLocation(id, location?.let(ReadingLocationCodec::encode))

    override suspend fun setMetadata(id: Long, title: String, author: String?) =
        dao.updateMetadata(id, title, author)

    override suspend fun setCover(id: Long, coverPath: String?) = dao.updateCover(id, coverPath)

    override fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { entities -> entities.map { Category(it.id, it.name) } }

    override fun observeBookCategories(): Flow<Map<Long, Set<Long>>> =
        categoryDao.observeAssignments().map { rows ->
            rows.groupBy({ it.bookId }, { it.categoryId }).mapValues { it.value.toSet() }
        }

    override suspend fun createCategory(name: String): Long =
        categoryDao.insert(CategoryEntity(name = name, createdAt = System.currentTimeMillis()))

    override suspend fun renameCategory(id: Long, name: String) = categoryDao.rename(id, name)

    override suspend fun deleteCategory(id: Long) = categoryDao.deleteById(id)

    override suspend fun setBookCategories(bookId: Long, categoryIds: Set<Long>) {
        categoryDao.clearAssignments(bookId)
        if (categoryIds.isEmpty()) return
        categoryDao.assign(categoryIds.map { BookCategoryEntity(bookId = bookId, categoryId = it) })
    }
}
