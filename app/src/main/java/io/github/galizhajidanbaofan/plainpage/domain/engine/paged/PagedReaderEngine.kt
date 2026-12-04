package io.github.galizhajidanbaofan.plainpage.domain.engine.paged

import androidx.compose.ui.graphics.ImageBitmap
import io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderEngine

/**
 * "一页一张位图"的阅读器接口。
 *
 * PDF 与 CBZ（漫画包）在阅读页上的需求完全一样：知道总页数、知道每页高宽比（用来占位）、
 * 按屏幕宽度渲染一页。差别只在位图从哪来（`PdfRenderer` 画出来 / ZIP 里解码出来），
 * 所以把「取页」这件事抽成接口，阅读页的 ViewModel 与 UI 一份就够。
 *
 * 进度、目录、打开/关闭仍走 [ReaderEngine]，复用字符阅读之外的那半套契约。
 */
interface PagedReaderEngine : ReaderEngine {

    /** 总页数；未打开时为 0。 */
    val pageCount: Int

    /** 该页的高宽比（宽/高）；读不到时返回 null，UI 用默认比例占位。 */
    suspend fun aspectOf(index: Int): Float?

    /** 把第 [index] 页渲染成位图；宽度由调用方按屏幕宽度给（px）。失败返回 null，不抛。 */
    suspend fun pageImage(index: Int, targetWidthPx: Int): ImageBitmap?
}
