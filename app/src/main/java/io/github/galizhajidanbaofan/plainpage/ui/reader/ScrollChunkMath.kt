package io.github.galizhajidanbaofan.plainpage.ui.reader

/**
 * 滚动模式把整本书切成若干块，每块独立取文、独立渲染。
 *
 * 为什么不在滚动模式下把全文一次读进来：100 MB 级的 TXT 会直接吃掉几百 MB 堆内存，
 * 而且用户只看得到眼前两屏。分块后 `LazyColumn` 只为可见的块持有文本，
 * 引擎的字符偏移坐标仍然是唯一的进度真源——翻页模式与滚动模式因此可以互相接续。
 *
 * 这里只放纯算术，好让单测不需要 Android。
 */
object ScrollChunkMath {

    /**
     * 一块多少字符。取值偏大（约等于两屏正文）：
     * 块越小滚动越顺滑，但边界切在段中间的机会越多、取文次数也越多。
     */
    const val CHUNK_CHARS: Int = 1_500

    /** 空书返回 0（而不是 1）：界面上不该出现一个空块。 */
    fun chunkCount(charCount: Int, chunkChars: Int = CHUNK_CHARS): Int {
        if (charCount <= 0 || chunkChars <= 0) return 0
        return (charCount + chunkChars - 1) / chunkChars
    }

    /** 字符偏移落在第几块；越界夹紧到首块/末块。 */
    fun chunkOf(charOffset: Int, charCount: Int, chunkChars: Int = CHUNK_CHARS): Int {
        val count = chunkCount(charCount, chunkChars)
        if (count == 0) return 0
        val offset = charOffset.coerceIn(0, maxOf(0, charCount - 1))
        return (offset / chunkChars).coerceIn(0, count - 1)
    }

    fun charOffsetOf(chunk: Int, chunkChars: Int = CHUNK_CHARS): Int {
        if (chunk <= 0) return 0
        return chunk * chunkChars
    }

    /**
     * 进度比例。
     *
     * [atEnd] 表示列表已经滚到底：此时必须给 100%，而不是「最后一块的起点 / 全文长度」——
     * 最后一块的起点永远小于全长，用户滑到最底却看到 92%，会以为没读完。
     */
    /**
     * 翻页模式的进度：最后一屏直接算 100%。
     *
     * 末屏的起点永远小于全文长度，按起点除会停在一个不到 1 的值（如 87%），
     * 读者已经看到最后一页了却显示没读完——所以这里显式收口。
     */
    fun pageFraction(fraction: Float, isLastPage: Boolean): Float =
        if (isLastPage) 1f else fraction.coerceIn(0f, 1f)

    fun fraction(charOffset: Int, charCount: Int, atEnd: Boolean = false): Float {
        if (charCount <= 0) return 0f
        if (atEnd) return 1f
        return (charOffset.coerceIn(0, charCount).toFloat() / charCount.toFloat()).coerceIn(0f, 1f)
    }
}
