package io.github.galizhajidanbaofan.plainpage.ui.reader

import kotlin.math.floor

/**
 * 一屏能放多少字的估算。
 *
 * 翻页模式是「固定字符窗口」：窗口大于一屏，屏幕外的字会被裁掉，翻页时就整段丢失——
 * 这正是「DOCX 只能翻第一页、第二页空白」的成因（窗口 1200 字，实际一屏只有 400 多字）。
 * 所以窗口必须由**真实可用尺寸**算出来，而不是写死一个数字。
 *
 * 中文正文的字符宽度约等于字号（全角），行高由样式的 `lineHeight` 给定，于是
 * 「列数 × 行数」就是这一屏的容量。乘一个安全系数吃掉换行取整与标点，宁可少排两行，
 * 也不让每页最后一行被裁。
 *
 * 纯算术，不碰 Android，单测可以直接打穿。
 */
object PageWindow {

    /** 下限：避免在极小窗口或异常尺寸下算出个位数的字符数。 */
    const val MIN_CHARS: Int = 160

    /** 上限：屏幕再大也不该把一两千字挤成一页。 */
    const val MAX_CHARS: Int = 2_400

    /** 安全系数：换行取整、行末标点、行高与字号的取整误差。 */
    private const val SAFETY = 0.94f

    /**
     * @param widthDp 正文区可用宽度（已扣掉左右内边距）
     * @param heightDp 正文区可用高度（已扣掉上下内边距）
     * @param fontSizeDp 正文字号（sp 换算成 dp，含系统字体缩放）
     * @param lineHeightDp 行高（同上）；为非正数时退回 `fontSizeDp * 1.6`
     */
    fun estimate(
        widthDp: Float,
        heightDp: Float,
        fontSizeDp: Float,
        lineHeightDp: Float,
    ): Int {
        if (widthDp <= 0f || heightDp <= 0f || fontSizeDp <= 0f) return MIN_CHARS
        val line = if (lineHeightDp > 0f) lineHeightDp else fontSizeDp * 1.6f
        val columns = floor(widthDp / fontSizeDp).toInt()
        val lines = floor(heightDp / line).toInt()
        if (columns <= 0 || lines <= 0) return MIN_CHARS
        val chars = (columns * lines * SAFETY).toInt()
        return chars.coerceIn(MIN_CHARS, MAX_CHARS)
    }
}
