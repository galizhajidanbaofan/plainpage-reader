package io.github.galizhajidanbaofan.plainpage.domain.engine.media

/**
 * 睡眠定时器的纯算术部分。
 *
 * 选「到点暂停」而不是「淡出」：解耦在 ViewModel 的 ticker 里做，淡出会让
 * 音量与用户手动调音量打架，收益也不明显。
 */
object SleepTimer {

    /** 可选的时长（分钟），点一下按顺序循环，最后回到「关闭」。 */
    val OPTIONS_MINUTES = listOf(15, 30, 45, 60)

    /** 下一次点按时该选哪个：关闭 → 15 → 30 → 45 → 60 → 关闭。 */
    fun next(currentMinutes: Int?): Int? {
        if (currentMinutes == null) return OPTIONS_MINUTES.first()
        val index = OPTIONS_MINUTES.indexOf(currentMinutes)
        // 非法值（不是可选档位）当作「从关闭开始」，回到第一档而不是结束。
        if (index < 0) return OPTIONS_MINUTES.first()
        return if (index == OPTIONS_MINUTES.lastIndex) null else OPTIONS_MINUTES[index + 1]
    }

    /** 按钮上的文案：关闭 / 定时 30 分。 */
    fun label(minutes: Int?): String =
        if (minutes == null) "定时 · 关" else "定时 · $minutes 分"

    /** 剩余时间的粗粒度文案：`29:59`、`1:00:00`。 */
    fun remainingLabel(remainingMs: Long): String = MediaPlayback.formatClock(remainingMs)
}
