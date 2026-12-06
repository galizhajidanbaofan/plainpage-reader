package io.github.galizhajidanbaofan.plainpage.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CategoryEntity): Long

    @Query("UPDATE categories SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM book_categories")
    fun observeAssignments(): Flow<List<BookCategoryEntity>>

    @Query("SELECT categoryId FROM book_categories WHERE bookId = :bookId")
    suspend fun categoryIdsOf(bookId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun assign(rows: List<BookCategoryEntity>)

    @Query("DELETE FROM book_categories WHERE bookId = :bookId")
    suspend fun clearAssignments(bookId: Long)
}
