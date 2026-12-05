package io.github.galizhajidanbaofan.plainpage.domain.engine.media

/**
 * 媒体播放的纯算术与格式化。不碰 Android API，方便单测。
 *
 * 播放本身由 Media3 负责；这里只放那些「算错了会显示成负数时长/进度条倒退」
 * 的小逻辑，把它们从 Composable 和 ViewModel 里拿出来单独验证。
 */
object MediaPlayback {

    /** 可选倍速。1.0 在中间，两端都能用一次点击走到。 */
    val SPEEDS: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    const val SEEK_STEP_MS: Long = 15_000L

    /**
     * 把毫秒格式化成 `m:ss` 或 `h:mm:ss`。
     *
     * 负数、NaN 一律按 0 处理：ExoPlayer 在 `prepare()` 之前 `duration` 是
     * `C.TIME_UNSET`（约 -9.2e18），直接取余会显示成 `-157:-20` 这种鬼东西。
     */
    fun formatClock(ms: Long): String {
        val safe = if (ms <= 0L) 0L else ms
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        } else {
            "$minutes:${seconds.toString().padStart(2, '0')}"
        }
    }

    /**
     * 位置夹到 `0..duration`。
     *
     * `duration <= 0`（未知时长）时只保证非负——直播流或损坏文件会走到这条分支。
     */
    fun clampPosition(positionMs: Long, durationMs: Long): Long {
        if (positionMs <= 0L) return 0L
        if (durationMs <= 0L) return positionMs
        return positionMs.coerceAtMost(durationMs)
    }

    /** 进度比例 0f..1f；时长未知返回 0f（书架画不出进度条，也不该画成 100%）。 */
    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (clampPosition(positionMs, durationMs).toDouble() / durationMs).toFloat().coerceIn(0f, 1f)
    }

    /** 快进/快退的目标位置，越界夹紧。 */
    fun seekTarget(positionMs: Long, deltaMs: Long, durationMs: Long): Long =
        clampPosition(positionMs + deltaMs, durationMs)

    /** 循环切换倍速：1.0 之后是 1.25……2.0 之后回到 0.75。 */
    fun nextSpeed(current: Float): Float {
        val index = SPEEDS.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
        if (index < 0) return 1.0f
        return SPEEDS[(index + 1) % SPEEDS.size]
    }

    /** 倍速标签：`1.0×`、`1.25×`。 */
    fun speedLabel(speed: Float): String {
        val rounded = (speed * 100).toInt() / 100.0
        val text = if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            rounded.toString().trimEnd('0').trimEnd('.')
        }
        return "$text×"
    }
}
