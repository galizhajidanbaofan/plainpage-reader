package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import java.io.File
import java.util.Locale

/**
 * 外挂字幕（sidecar）发现。
 *
 * 约定与桌面播放器一致：字幕放在视频旁边，文件名相同、扩展名不同
 * （`片子.mp4` → `片子.srt`），或者带语言后缀（`片子.zh.srt`、`片子.en.vtt`）。
 * 这里只做「找文件 + 定 MIME」，解析交给 Media3。
 */
object SubtitleSidecar {

    /** 支持的扩展名 → Media3 需要的 MIME。ASS/SSA 走 `text/x-ssa`（Media3 自带解析器）。 */
    private val MIME_BY_EXTENSION: Map<String, String> = mapOf(
        "srt" to "application/x-subrip",
        "vtt" to "text/vtt",
        "ass" to "text/x-ssa",
        "ssa" to "text/x-ssa",
    )

    /** BCP-47 的常见子集：2–3 字母主标签 + 可选 `-` 子标签。 */
    private val LANGUAGE_TAG = Regex("^[A-Za-z]{2,3}([_-][A-Za-z0-9]{2,8})*$")

    data class Sidecar(
        val file: File,
        /** 语言标签：从 `片子.zh.srt` 里取 `zh`；没有就是空串。 */
        val language: String,
        val mimeType: String,
    )

    /**
     * 找 [mediaFile] 的同名字幕。
     *
     * 只接受 `base.ext` 与 `base.<tag>.ext` 两种形态，避免把 `片子.spoiler.srt`
     * 之类无关文件吃进来；结果按「无语言后缀优先，其次语言名升序」排序，
     * 保证每次打开顺序稳定。
     */
    fun findFor(mediaFile: File): List<Sidecar> {
        val dir = mediaFile.parentFile ?: return emptyList()
        val base = mediaFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val entries = dir.listFiles() ?: return emptyList()
        return entries
            .asSequence()
            .filter { it.isFile }
            .mapNotNull { candidate -> toSidecar(candidate, base) }
            .sortedWith(compareBy({ it.language.isNotEmpty() }, { it.language }, { it.file.name }))
            .toList()
    }

    private fun toSidecar(candidate: File, base: String): Sidecar? {
        val name = candidate.name.lowercase(Locale.ROOT)
        val extension = name.substringAfterLast('.', "")
        val mimeType = MIME_BY_EXTENSION[extension] ?: return null
        val stem = name.removeSuffix(".$extension")
        if (stem == base) {
            return Sidecar(candidate, language = "", mimeType = mimeType)
        }
        if (!stem.startsWith("$base.")) return null
        val tag = stem.removePrefix("$base.").trim()
        // 只认语言标签（zh / en / zh-CN / pt-BR）。像 `movie.spoiler.srt` 这种
        // 多出来的点或长单词不是语言，直接忽略，避免把无关文件当字幕挂上去。
        if (!LANGUAGE_TAG.matches(tag)) return null
        return Sidecar(candidate, language = normalizeLanguage(tag), mimeType = mimeType)
    }

    /** Media3 认 BCP-47；把 `zh_CN`、`chs` 这类写法收成小写短标签。 */
    private fun normalizeLanguage(tag: String): String =
        tag.replace('_', '-').lowercase(Locale.ROOT)
}
