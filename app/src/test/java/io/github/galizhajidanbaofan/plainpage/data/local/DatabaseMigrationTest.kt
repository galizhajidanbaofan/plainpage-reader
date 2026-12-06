package io.github.galizhajidanbaofan.plainpage.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1 → v2 迁移的真实回归：先用 v1 的建表语句手造一个库、塞一条书，
 * 再用带迁移的 Room 打开——Room 打开时会校验磁盘结构是否等于当前实体结构，
 * 迁移写错会在这里直接抛 `IllegalStateException`（就是用户看到的启动闪退）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val dbName = "migration-test.db"

    @Before
    fun clean() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun v1ToV2KeepsBooksAndAddsCategories() {
        createV1DatabaseWithOneBook()

        val database = Room.databaseBuilder(context, PlainPageDatabase::class.java, dbName)
            .addMigrations(PlainPageDatabase.MIGRATION_1_2)
            .build()

        val books = runBlocking { database.bookDao().observeShelf().first() }
        assertEquals(1, books.size)
        assertEquals("围城", books.first().title)

        val id = runBlocking {
            database.categoryDao().insert(CategoryEntity(name = "技术书", createdAt = 1L))
        }
        runBlocking { database.categoryDao().assign(listOf(BookCategoryEntity(books.first().id, id))) }
        val assigned = runBlocking { database.categoryDao().categoryIdsOf(books.first().id) }
        assertEquals(listOf(id), assigned)
        assertNotNull(runBlocking { database.categoryDao().observeAll().first() })

        database.close()
    }

    private fun createV1DatabaseWithOneBook() {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `books` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`author` TEXT, `format` TEXT NOT NULL, `localPath` TEXT NOT NULL, " +
                "`sourceUri` TEXT NOT NULL, `coverPath` TEXT, `byteSize` INTEGER NOT NULL, " +
                "`importedAt` INTEGER NOT NULL, `lastOpenedAt` INTEGER, `readingLocation` TEXT)",
        )
        db.execSQL(
            "INSERT INTO books (title, format, localPath, sourceUri, byteSize, importedAt) " +
                "VALUES ('围城', 'TXT', '/data/books/1.txt', 'content://demo/1', 1024, 0)",
        )
        db.version = 1
        db.close()
    }

    /**
     * 开发期老安装的库：v1 的 books 比现在少 `coverPath` / `lastOpenedAt`，还多一个 `note` 列。
     * Room 迁移后要做全库结构校验，差列就抛 IllegalStateException（启动闪退），
     * 所以迁移里必须把 books 结构对齐，同时把能认得的列都搬过去。
     */
    @Test
    fun legacyBooksColumnsAreAligned() {
        createLegacyV1Database()

        val database = Room.databaseBuilder(context, PlainPageDatabase::class.java, dbName)
            .addMigrations(PlainPageDatabase.MIGRATION_1_2)
            .build()

        val books = runBlocking { database.bookDao().observeShelf().first() }
        assertEquals(1, books.size)
        assertEquals("红楼梦", books.first().title)
        assertEquals("EPUB", books.first().format)
        assertEquals(2048, books.first().byteSize)
        // 老库没有的列按默认值落地，不炸。
        assertEquals(null, books.first().coverPath)
        database.close()
    }

    private fun createLegacyV1Database() {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `books` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`format` TEXT NOT NULL, `localPath` TEXT NOT NULL, `sourceUri` TEXT NOT NULL, " +
                "`byteSize` INTEGER NOT NULL, `importedAt` INTEGER NOT NULL, `note` TEXT)",
        )
        db.execSQL(
            "INSERT INTO books (title, format, localPath, sourceUri, byteSize, importedAt, note) " +
                "VALUES ('红楼梦', 'EPUB', '/data/books/9.epub', 'content://demo/9', 2048, 0, '旧备注')",
        )
        db.version = 1
        db.close()
    }
}
