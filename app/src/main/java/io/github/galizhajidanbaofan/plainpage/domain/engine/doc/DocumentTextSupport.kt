package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import io.github.galizhajidanbaofan.plainpage.domain.engine.txt.splitTxtChapters

/**
 * 各文档抽取器共用的收尾逻辑。
 *
 * 抽出来的章节表有两个共同要求：
 * - 第一项必须从 0 开始（否则目录第一项点不进书首，进度条也换算不出 0%）；
 * - 抽不到任何标题时要有兜底章节，不能让目录空着。
 */
internal object DocumentTextSupport {

    /** 目录第一项补到 0：标题在正文里出现之前可能还有一段前言。 */
    fun ensureStartsWithZero(chapters: List<DocumentChapter>): List<DocumentChapter> {
        if (chapters.isEmpty()) return listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0))
        if (chapters.first().charStart <= 0) return chapters
        return listOf(DocumentChapter(DocumentLimits.FALLBACK_CHAPTER, 0)) + chapters
    }

    /**
     * 没有结构信息的纯文本（RTF、CHM 的正文流）用 TXT 那套标题规则切章。
     *
     * 复用 [splitTxtChapters] 而不是另写一套正则：同一本书存成 TXT 与存成 RTF，
     * 目录理应长得一样，用户不会因为格式不同而认不出章节。
     */
    fun chaptersFromPlainText(text: String): List<DocumentChapter> {
        val split = runCatching { splitTxtChapters(text) }.getOrDefault(emptyList())
        return ensureStartsWithZero(
            split.map { DocumentChapter(title = it.title, charStart = it.charStart) },
        )
    }
}
