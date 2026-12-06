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

        /**
         * `books` 在 v2 的规范列。
         *
         * 手上有开发期的老安装时，v1 库里的 `books` 可能比这里少列或多列（比如中途加过 `coverPath`
         * 又没升 version）。Room 迁移后会拿整个库的结构跟编译期 schema 逐列比对，差一列就直接抛
         * `IllegalStateException`，表现成「打开就闪退」且每次启动都闪。所以这里先做一次结构对齐。
         */
        private val BOOK_COLUMNS = listOf(
            "id", "title", "author", "format", "localPath", "sourceUri",
            "coverPath", "byteSize", "importedAt", "lastOpenedAt", "readingLocation",
        )

        private const val CREATE_BOOKS =
            "CREATE TABLE IF NOT EXISTS `books` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`author` TEXT, " +
                "`format` TEXT NOT NULL, " +
                "`localPath` TEXT NOT NULL, " +
                "`sourceUri` TEXT NOT NULL, " +
                "`coverPath` TEXT, " +
                "`byteSize` INTEGER NOT NULL, " +
                "`importedAt` INTEGER NOT NULL, " +
                "`lastOpenedAt` INTEGER, " +
                "`readingLocation` TEXT)"

        /** 结构不一致时按「建新表 → 拷交集列 → 换名」重建，多列少列都能对齐，书还在。 */
        private fun alignBooksTable(db: SupportSQLiteDatabase) {
            val actual = db.query("PRAGMA table_info(`books`)").use { cursor ->
                buildList {
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) add(cursor.getString(nameIndex))
                }
            }
            if (actual.toSet() == BOOK_COLUMNS.toSet()) return

            db.execSQL("ALTER TABLE `books` RENAME TO `books_v1_legacy`")
            db.execSQL(CREATE_BOOKS)
            val shared = BOOK_COLUMNS.filter { it in actual }
            if (shared.isNotEmpty()) {
                val columns = shared.joinToString(", ") { "`$it`" }
                db.execSQL("INSERT INTO `books` ($columns) SELECT $columns FROM `books_v1_legacy`")
            }
            db.execSQL("DROP TABLE `books_v1_legacy`")
        }

        /** v1 只有 books；v2 新增 categories 与 book_categories，并把 books 对齐到 v2 结构。 */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 先对齐 books，再建带外键的关联表，避免重命名时牵动外键。
                alignBooksTable(db)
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
