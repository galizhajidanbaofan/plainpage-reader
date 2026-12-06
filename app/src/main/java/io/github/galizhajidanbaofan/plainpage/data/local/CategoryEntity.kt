package io.github.galizhajidanbaofan.plainpage.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 用户自建的分类（不是格式，格式是文件属性，分类是人的意志）。
 *
 * 多对多：一本书可以同时在「2026 技术书」和「通勤读」里，
 * 所以真正的归属关系在 [BookCategoryEntity] 里。
 */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long,
)

/** 书籍与分类的关联表。删分类时靠外键级联清掉关联，不留孤儿行。 */
@Entity(
    tableName = "book_categories",
    primaryKeys = ["bookId", "categoryId"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("categoryId")],
)
data class BookCategoryEntity(
    val bookId: Long,
    val categoryId: Long,
)
