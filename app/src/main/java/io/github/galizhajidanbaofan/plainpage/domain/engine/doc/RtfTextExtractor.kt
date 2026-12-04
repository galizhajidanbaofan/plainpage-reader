package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset

/**
 * RTF（Rich Text Format）→ 纯文本。
 *
 * RTF 是一棵用 `{}` 分组的控制字树：`\par` 是换行、`\'hh` 是按代码页编码的单字节、
 * `\uN` 是 Unicode 码点、`\*` 开头的是"不认识就整组跳过"的目的地。
 *
 * 实现取舍：
 * - 只保留"要读的字"，字体表（`fonttbl`）、颜色表（`colortbl`）、样式表（`stylesheet`）、
 *   图片（`pict`）、页眉页脚、脚注、批注、域代码（`fldinst`）整组丢弃；
 * - 域结果（`fldrslt`）保留，那是 Word 里实际显示的文字；
 * - 粗体/斜体/字号/颜色不保留（与 DOCX 同样的取舍：正文走统一排版）；
 * - 编码按 `\ansicpgN` 决定，缺省按 Windows-1252；`\'hh` 字节攒够一段再按该编码解码，
 *   `\uN` 直接转字符，两者混排也不会串码。
 *
 * 章节用 TXT 那套标题规则切（RTF 没有可靠的层级信息）。
 */
internal object RtfTextExtractor {

    /** RTF 用单字节转义，按 ISO-8859-1 逐字节读最省事（一个字节刚好一个 char）。 */
    private val BYTE_VIEW: Charset = Charsets.ISO_8859_1

    /** 整组跳过的目的地。 */
    private val SKIP_DESTINATIONS = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "objdata",
        "header", "headerl", "headerr", "headerf", "footer", "footerl", "footerr", "footerf",
        "footnote", "annotation", "fldinst", "listtable", "listoverridetable",
        "rsidtbl", "generator", "themedata", "colorschememapping", "datastore", "latentstyles",
        "xmlnstbl", "mmathPr", "wgrffmtfilter", "panose", "falt", "filetbl", "revtbl",
    )

    /** 需要单独收集文字的元信息目的地。 */
    private const val DEST_TITLE = "title"
    private const val DEST_AUTHOR = "author"

    fun extract(file: File): DocumentText {
        val bytes = readCapped(file)
        val source = String(bytes, BYTE_VIEW)
        if (!source.trimStart().startsWith("{\\rtf")) {
            throw DocumentTextException(DocumentTextException.Kind.CORRUPTED, "不是有效的 RTF 文件")
        }

        val text = StringBuilder()
        val title = StringBuilder()
        val author = StringBuilder()
        val pending = ByteArrayOutputStream()

        var charset: Charset = Charset.forName("windows-1252")
        var depth = 0
        var skipDepth = Int.MAX_VALUE
        var capture: String? = null
        var captureDepth = Int.MAX_VALUE
        var unicodeSkip = 1

        fun effectiveSkip() = skipDepth <= depth

        fun appendDirect(chunk: String) {
            // 元信息目的地（`\info` 里的 `\title` / `\author`）整体被 SKIP_DESTINATIONS 跳过，
            // 所以先判捕获、再判跳过，否则标题永远收不到。
            if (capture == DEST_TITLE) {
                title.append(chunk)
                return
            }
            if (capture == DEST_AUTHOR) {
                author.append(chunk)
                return
            }
            if (effectiveSkip()) return
            if (text.length >= DocumentLimits.MAX_CHARS) return
            text.append(chunk)
        }

        fun flushPending() {
            if (pending.size() == 0) return
            val decoded = runCatching { pending.toString(charset.name()) }.getOrDefault("")
            pending.reset()
            appendDirect(decoded)
        }

        /**
         * 普通文字先进 [pending]（要按代码页整段解码），而 `\par` / `\uN` 这类记号是直接写的。
         * 直接写之前必须先把 pending 吐出去，否则 `带 {大括号}` 这种「文字 + 转义花括号 + 文字」
         * 会变成 `带{ 大括号}`——顺序被换掉的典型 bug。
         */
        fun append(chunk: String) {
            flushPending()
            appendDirect(chunk)
        }

        var index = 0
        while (index < source.length) {
            val char = source[index]
            when {
                char == '{' -> {
                    depth++
                    index++
                }

                char == '}' -> {
                    if (skipDepth == depth) skipDepth = Int.MAX_VALUE
                    if (captureDepth == depth) {
                        capture = null
                        captureDepth = Int.MAX_VALUE
                    }
                    depth = (depth - 1).coerceAtLeast(0)
                    index++
                }

                char == '\\' -> {
                    val next = source.getOrNull(index + 1)
                    when {
                        next == null -> index++
                        next == '\'' -> {
                            val hex = source.substring(index + 2, (index + 4).coerceAtMost(source.length))
                            val value = hex.toIntOrNull(16)
                            if (value != null && (capture != null || !effectiveSkip())) pending.write(value)
                            index += 4
                        }

                        next == '\\' || next == '{' || next == '}' -> {
                            append(next.toString())
                            index += 2
                        }

                        next == '~' -> {
                            append("\u00A0")
                            index += 2
                        }

                        next == '_' -> {
                            append("-")
                            index += 2
                        }

                        next == '-' -> index += 2

                        next == '*' -> {
                            // 「不认识就跳过这一组」——最保险的处理就是跳过。
                            skipDepth = minOf(skipDepth, depth)
                            index += 2
                        }

                        next == '\n' || next == '\r' -> {
                            append("\n")
                            index += 2
                        }

                        next.isLetter() -> {
                            var cursor = index + 1
                            while (cursor < source.length && source[cursor].isLetter()) cursor++
                            val word = source.substring(index + 1, cursor)
                            val (parameter, afterNumber) = readNumber(source, cursor)
                            index = if (source.getOrNull(afterNumber) == ' ') afterNumber + 1 else afterNumber
                            flushPending()
                            when (word) {
                                "par", "line", "sect", "page", "row" -> append("\n")
                                "tab", "cell" -> append("\t")
                                "uc" -> unicodeSkip = (parameter ?: 1).coerceIn(0, 4)
                                "ansicpg" -> {
                                    parameter?.let { codePage ->
                                        charset = runCatching { Charset.forName(codepageName(codePage)) }
                                            .getOrDefault(charset)
                                    }
                                }

                                "u" -> {
                                    val code = parameter ?: 0
                                    val value = if (code < 0) code + 65536 else code
                                    append(value.toChar().toString())
                                    // \uN 后面跟着 \ucN 个占位字符，跳过它们。
                                    var skip = unicodeSkip
                                    var position = index
                                    while (skip > 0 && position < source.length) {
                                        if (source[position] == '\\' && source.getOrNull(position + 1) == '\'') {
                                            position += 4
                                        } else if (source[position] != '{' && source[position] != '}') {
                                            position++
                                        } else {
                                            break
                                        }
                                        skip--
                                    }
                                    index = position
                                }

                                "emdash" -> append("\u2014")
                                "endash" -> append("\u2013")
                                "bullet" -> append("\u2022")
                                "lquote" -> append("\u2018")
                                "rquote" -> append("\u2019")
                                "ldblquote" -> append("\u201C")
                                "rdblquote" -> append("\u201D")
                                DEST_TITLE, DEST_AUTHOR -> {
                                    capture = word
                                    captureDepth = depth
                                }

                                in SKIP_DESTINATIONS -> skipDepth = minOf(skipDepth, depth)
                                else -> Unit
                            }
                        }

                        else -> index += 2
                    }
                }

                char == '\r' || char == '\n' -> index++

                else -> {
                    if (capture != null || !effectiveSkip()) {
                        pending.write(char.code and 0xFF)
                        // 每积累一段就解码，避免整段文本都压在 pending 里。
                        if (pending.size() >= FLUSH_THRESHOLD) flushPending()
                    }
                    index++
                }
            }
            if (text.length >= DocumentLimits.MAX_CHARS) break
        }
        flushPending()

        val body = text.toString()
            .replace('\u0000'.toString(), "")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .trim()
        if (body.isBlank()) {
            throw DocumentTextException(DocumentTextException.Kind.EMPTY, "RTF 里没有可读文字")
        }
        val truncated = body.length >= DocumentLimits.MAX_CHARS
        val content = if (truncated) body.substring(0, DocumentLimits.MAX_CHARS) else body

        return DocumentText(
            title = title.toString().trim().takeIf { it.isNotEmpty() },
            author = author.toString().trim().takeIf { it.isNotEmpty() },
            text = content,
            chapters = DocumentTextSupport.chaptersFromPlainText(content),
            truncated = truncated,
        )
    }

    /** 读文件，超过上限直接判「过大」——RTF 撑到 32MB 已经不是给人读的文档。 */
    private fun readCapped(file: File): ByteArray {
        if (file.length() > DocumentLimits.MAX_XML_BYTES) {
            throw DocumentTextException(DocumentTextException.Kind.TOO_LARGE, "RTF 文件过大")
        }
        return file.readBytes()
    }

    /** 读控制字后面的数字参数（可带负号），返回参数与"参数之后的游标"。 */
    private fun readNumber(source: String, start: Int): Pair<Int?, Int> {
        var cursor = start
        val negative = source.getOrNull(cursor) == '-'
        if (negative) cursor++
        val digitsStart = cursor
        while (cursor < source.length && source[cursor].isDigit()) cursor++
        if (cursor == digitsStart) return null to start
        val value = source.substring(digitsStart, cursor).toIntOrNull()
        return (if (negative) value?.let { -it } else value) to cursor
    }

    /** RTF 的 `\ansicpgN` 用的是 Windows 代码页编号，个别编号（如 936）与 Java 名不同。 */
    private fun codepageName(codePage: Int): String = when (codePage) {
        65001 -> "UTF-8"
        936 -> "GBK"
        950 -> "Big5"
        932 -> "Shift_JIS"
        949 -> "EUC-KR"
        1250, 1251, 1252, 1253, 1254, 1255, 1256, 1257, 1258 -> "windows-$codePage"
        else -> "windows-1252"
    }

    /** 攒够这么多字节就先解码一次，避免超长段落把 pending 撑成整本书大小。 */
    private const val FLUSH_THRESHOLD = 4096
}
