package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

/**
 * 已经抽成纯文本的文档（DOCX / Markdown / HTML / ODT / RTF）。
 *
 * 这几种格式的共同点：**文字量有限、可以整篇放进内存**，所以不需要像 EPUB 那样压平整个 ZIP，
 * 也不需要像 TXT 那样边解码边取窗口。抽出文本后即可复用阅读页那套「字符窗口翻页」。
 *
 * [chapters] 的 [DocumentChapter.charStart] 是本章标题在 [text] 里的字符下标；
 * 第一个章节的 charStart 永远是 0，这样目录跳转与进度换算都只按字符偏移走。
 */
data class DocumentText(
    val title: String?,
    val author: String?,
    val text: String,
    val chapters: List<DocumentChapter>,
    /** 超过 [DocumentLimits.MAX_CHARS] 被截断时为 true，界面提示「可能不完整」。 */
    val truncated: Boolean = false,
)

data class DocumentChapter(
    val title: String,
    val charStart: Int,
)

object DocumentLimits {

    /**
     * 单文档正文字符上限。
     *
     * 200 万字约 4MB UTF-16，加上页面缓存与 Compose 文本测量，中端机仍在可控范围；
     * 再大多半是「把整本 PDF 转成 DOCX」这类产物，继续读下去只会拖慢翻页。
     */
    const val MAX_CHARS: Int = 2_000_000

    /** 解析用 XML 的体积上限：word/document.xml 超过这个数直接报损坏，不进 DOM。 */
    const val MAX_XML_BYTES: Int = 32 * 1024 * 1024

    /** 抽不出任何章节时的兜底章节名。 */
    const val FALLBACK_CHAPTER: String = "正文"
}
