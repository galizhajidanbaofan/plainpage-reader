package io.github.galizhajidanbaofan.plainpage.di

import android.content.Context
import io.github.galizhajidanbaofan.plainpage.data.cover.CoverStore
import io.github.galizhajidanbaofan.plainpage.data.importing.BookImporter
import io.github.galizhajidanbaofan.plainpage.data.importing.booksDirectory
import io.github.galizhajidanbaofan.plainpage.data.local.PlainPageDatabase
import io.github.galizhajidanbaofan.plainpage.data.repository.RoomBookRepository
import io.github.galizhajidanbaofan.plainpage.data.settings.AppearanceStore
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.doc.DocumentTextEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.epub.EpubReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.comic.ComicReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.pdf.PdfReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.engine.txt.TxtReaderEngine
import io.github.galizhajidanbaofan.plainpage.domain.model.Book
import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat
import io.github.galizhajidanbaofan.plainpage.domain.repository.BookRepository

/**
 * 手写组合根。
 *
 * 为什么不上 Hilt/Koin：P0 的依赖图只有「数据库 → 仓库 → 导入器」这几个对象，
 * 引入 DI 框架的收益（编译期注解放任、作用域管理）远小于代价（KSP 复杂度、启动成本、可读性）。
 * 等依赖图真的复杂起来再迁移，接口边界（BookRepository）已经留好了。
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** 播放器需要在主线程持有 Application Context 构造 ExoPlayer。 */
    val applicationContext: Context get() = appContext

    private val database: PlainPageDatabase by lazy { PlainPageDatabase.build(appContext) }

    val bookRepository: BookRepository by lazy { RoomBookRepository(database.bookDao(), database.categoryDao()) }

    /** 外观设置（主题/字体/排版/玻璃）的落盘，UI 首帧同步读一次，之后每次改动异步写。 */
    val appearanceStore: AppearanceStore by lazy { AppearanceStore(appContext) }

    /**
     * 按格式造引擎。还没有实现的格式返回 null，由 UI 显示「还没接入」而不是假装打开成功。
     *
     * 进度写回在这里注入：引擎不认识 Room，只把位置交给这个 lambda。
     */
    fun createEngine(book: Book): ReaderEngine? = when (book.format) {
        BookFormat.TXT -> TxtReaderEngine(
            progressSink = { location, _ -> bookRepository.saveLocation(book.id, location) },
        )
        BookFormat.EPUB -> EpubReaderEngine(
            progressSink = { location, _ -> bookRepository.saveLocation(book.id, location) },
        )
        BookFormat.PDF -> PdfReaderEngine(
            progressSink = { location, _ -> bookRepository.saveLocation(book.id, location) },
        )
        BookFormat.CBZ -> ComicReaderEngine(
            progressSink = { location, _ -> bookRepository.saveLocation(book.id, location) },
        )
        BookFormat.DOCX,
        BookFormat.MARKDOWN,
        BookFormat.HTML,
        BookFormat.ODT,
        BookFormat.RTF,
        -> DocumentTextEngine(
            progressSink = { location, _ -> bookRepository.saveLocation(book.id, location) },
        )
        // 媒体条目不走 ReaderEngine：播放由 MediaPlayerViewModel 直接驱动 ExoPlayer。
        BookFormat.MP3,
        BookFormat.M4A,
        BookFormat.FLAC,
        BookFormat.OGG,
        BookFormat.WAV,
        BookFormat.MP4,
        BookFormat.WEBM,
        BookFormat.MKV,
        BookFormat.MOV,
        BookFormat.TS,
        BookFormat.FLV,
        -> null
    }

    /** 书架封面缓存：导入时从 EPUB 抽封面，书架只读缩略图。 */
    val coverStore: CoverStore by lazy { CoverStore(appContext.filesDir) }

    val bookImporter: BookImporter by lazy {
        BookImporter(
            contentResolver = appContext.contentResolver,
            booksDir = booksDirectory(appContext.filesDir),
        )
    }
}
