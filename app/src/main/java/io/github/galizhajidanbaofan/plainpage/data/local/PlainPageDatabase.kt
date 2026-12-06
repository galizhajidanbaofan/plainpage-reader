package io.github.galizhajidanbaofan.plainpage.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BookEntity::class, CategoryEntity::class, BookCategoryEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class PlainPageDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

    abstract fun categoryDao(): CategoryDao

    companion object {
        private const val NAME = "plainpage.db"

        fun build(context: Context): PlainPageDatabase =
            Room.databaseBuilder(context.applicationContext, PlainPageDatabase::class.java, NAME)
                // v1 → v2：加分类表与关联表。只建表、不动 books，用户的进度与封面都留着。
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v1 只有 books；v2 新增 categories 与 book_categories。 */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `categories` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_categories` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `categoryId`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_book_categories_categoryId` " +
                        "ON `book_categories` (`categoryId`)",
                )
            }
        }
    }
}
