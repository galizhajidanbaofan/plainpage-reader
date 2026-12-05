package io.github.galizhajidanbaofan.plainpage.ui.format

import io.github.galizhajidanbaofan.plainpage.domain.model.BookFormat

/**
 * 封面上那个小方角标签用的短名。
 *
 * 一律用大写、不超过 4 个字符，因为它要挤在 44dp 宽的封面下沿；
 * 文档类用常见缩写（Markdown → MD），媒体直接用扩展名大写。
 */
val BookFormat.label: String
    get() = when (this) {
        BookFormat.EPUB -> "EPUB"
        BookFormat.TXT -> "TXT"
        BookFormat.PDF -> "PDF"
        BookFormat.DOCX -> "DOCX"
        BookFormat.MARKDOWN -> "MD"
        BookFormat.HTML -> "HTML"
        BookFormat.ODT -> "ODT"
        BookFormat.RTF -> "RTF"
        BookFormat.CBZ -> "CBZ"
        BookFormat.MP3 -> "MP3"
        BookFormat.M4A -> "M4A"
        BookFormat.FLAC -> "FLAC"
        BookFormat.OGG -> "OGG"
        BookFormat.WAV -> "WAV"
        BookFormat.MP4 -> "MP4"
        BookFormat.WEBM -> "WEBM"
        BookFormat.MKV -> "MKV"
        BookFormat.MOV -> "MOV"
        BookFormat.TS -> "TS"
        BookFormat.FLV -> "FLV"
    }
