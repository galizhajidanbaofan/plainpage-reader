package io.github.galizhajidanbaofan.plainpage.domain.model

/**
 * 阅读器支持的格式。
 *
 * 分两类：
 * - **版式格式**（EPUB / PDF / CBZ）：版面是文件自己决定的，引擎负责按原样还原；
 * - **文本格式**（TXT / DOCX / ODT / RTF / MARKDOWN / HTML）：抽成纯文本后由阅读页统一排版。
 *
 * 扩展名匹配不区分大小写，也认几个常见别名（.markdown / .htm / .xhtml）；
 * 未知扩展名返回 null，由导入层提示用户，绝不猜测。
 */
enum class BookFormat(
    val extension: String,
    val mimeType: String,
) {
    EPUB("epub", "application/epub+zip"),
    TXT("txt", "text/plain"),
    PDF("pdf", "application/pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    MARKDOWN("md", "text/markdown"),
    HTML("html", "text/html"),
    ODT("odt", "application/vnd.oasis.opendocument.text"),
    RTF("rtf", "application/rtf"),
    CBZ("cbz", "application/vnd.comicbook+zip"),
    ;

    /** 是否需要先抽成纯文本再阅读（决定 UI 上显示"文档"还是"版式"的措辞）。 */
    val isDocument: Boolean
        get() = this == DOCX || this == MARKDOWN || this == HTML || this == ODT || this == RTF

    companion object {

        /** 同一格式的其它常见扩展名，导入时不至于因为写全名而拒收。 */
        private val ALIASES: Map<String, BookFormat> = mapOf(
            "markdown" to MARKDOWN,
            "mdtext" to MARKDOWN,
            "htm" to HTML,
            "xhtml" to HTML,
            "fodt" to ODT,
            "comicbook" to CBZ,
        )

        fun fromFileName(fileName: String): BookFormat? {
            val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            if (ext.isEmpty()) return null
            return entries.firstOrNull { it.extension == ext } ?: ALIASES[ext]
        }
    }
}
