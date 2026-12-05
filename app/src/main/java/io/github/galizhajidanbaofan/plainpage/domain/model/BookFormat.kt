package io.github.galizhajidanbaofan.plainpage.domain.model

/**
 * 阅读器支持的格式。
 *
 * 分三类：
 * - **版式格式**（EPUB / PDF / CBZ）：版面是文件自己决定的，引擎负责按原样还原；
 * - **文本格式**（TXT / DOCX / ODT / RTF / MARKDOWN / HTML）：抽成纯文本后由阅读页统一排版；
 * - **媒体格式**（音频 / 视频）：交给 Media3 播放，进度按播放位置（毫秒）记忆。
 *
 * 扩展名匹配不区分大小写，也认几个常见别名（.markdown / .htm / .xhtml / .m4b）；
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

    // 音频：有声书/音乐
    MP3("mp3", "audio/mpeg"),
    M4A("m4a", "audio/mp4"),
    FLAC("flac", "audio/flac"),
    OGG("ogg", "audio/ogg"),
    WAV("wav", "audio/wav"),

    // 视频：课程录像/纪录片
    MP4("mp4", "video/mp4"),
    WEBM("webm", "video/webm"),
    MKV("mkv", "video/x-matroska"),
    MOV("mov", "video/quicktime"),
    TS("ts", "video/mp2t"),
    FLV("flv", "video/x-flv"),
    ;

    /** 是否需要先抽成纯文本再阅读（决定 UI 上显示"文档"还是"版式"的措辞）。 */
    val isDocument: Boolean
        get() = this == DOCX || this == MARKDOWN || this == HTML || this == ODT || this == RTF

    /**
     * 媒体条目的种类；不是媒体返回 null。
     *
     * 按格式而不是按 MIME 判定，因为导入时最可靠的信息就是扩展名
     * （部分文件管理器给 .mkv 报 `application/octet-stream`）。
     */
    val mediaKind: MediaKind?
        get() = when (this) {
            MP3, M4A, FLAC, OGG, WAV -> MediaKind.AUDIO
            MP4, WEBM, MKV, MOV, TS, FLV -> MediaKind.VIDEO
            else -> null
        }

    val isMedia: Boolean
        get() = mediaKind != null

    companion object {

        /** 同一格式的其它常见扩展名，导入时不至于因为写全名而拒收。 */
        private val ALIASES: Map<String, BookFormat> = mapOf(
            "markdown" to MARKDOWN,
            "mdtext" to MARKDOWN,
            "htm" to HTML,
            "xhtml" to HTML,
            "fodt" to ODT,
            "comicbook" to CBZ,
            "m4b" to M4A,
            "m4v" to MP4,
            "mka" to MKV,
            "oga" to OGG,
            "m2ts" to TS,
        )

        fun fromFileName(fileName: String): BookFormat? {
            val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            if (ext.isEmpty()) return null
            return entries.firstOrNull { it.extension == ext } ?: ALIASES[ext]
        }
    }
}
