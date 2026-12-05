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

    /** 视频宽高比的合理区间：超出这个范围的元数据当脏数据处理。 */
    const val MIN_VIDEO_ASPECT: Float = 0.2f
    const val MAX_VIDEO_ASPECT: Float = 5f

    /** 拿不到画面尺寸时用的宽高比。 */
    const val DEFAULT_VIDEO_ASPECT: Float = 16f / 9f

    /** 画中画允许的宽高比范围（Android 要求 1/2.39 ~ 2.39）。 */
    const val PIP_MIN_ASPECT: Float = 0.42f
    const val PIP_MAX_ASPECT: Float = 2.39f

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

    /**
     * 视频画面的宽高比（宽 / 高），已把旋转算进去。
     *
     * 手机竖屏录制的视频通常是「1920×1080 + rotation=90」这样存的：容器里的
     * 宽高是横的，实际显示是竖的。只看 width/height 会算成 16:9，画面被塞进
     * 一个扁框里，看起来就像「竖屏视频放不出来」。旋转 90/270 时交换宽高。
     */
    fun videoAspect(width: Int, height: Int, rotationDegrees: Int = 0): Float? {
        if (width <= 0 || height <= 0) return null
        val turned = rotationDegrees % 180 != 0
        val w = if (turned) height else width
        val h = if (turned) width else height
        val aspect = w.toFloat() / h.toFloat()
        if (!aspect.isFinite() || aspect <= 0f) return null
        return aspect.coerceIn(MIN_VIDEO_ASPECT, MAX_VIDEO_ASPECT)
    }


    /** 画中画要求的宽高比范围（超出会被系统拒绝）。 */
    fun pipAspect(aspect: Float): Float {
        val safe = if (aspect.isFinite() && aspect > 0f) aspect else DEFAULT_VIDEO_ASPECT
        return safe.coerceIn(PIP_MIN_ASPECT, PIP_MAX_ASPECT)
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

    /**
     * 在给定可用区域里求「保持视频宽高比的最大内接矩形」。
     *
     * 为什么要自己算：播放器把画面铺满容器时，一遇到与容器比例不同的视频就会拉伸
     * （横屏视频被压扁、竖屏被拉宽）。让舞台本身贴合视频比例，画面就不会变形，
     * 多出来的空间交给页面底色，看起来反而干净。
     */
    fun fittedStage(
        containerWidth: Float,
        containerHeight: Float,
        aspect: Float,
    ): Pair<Float, Float> {
        if (containerWidth <= 0f || containerHeight <= 0f) return 0f to 0f
        val safeAspect = if (aspect.isFinite() && aspect > 0f) aspect else DEFAULT_ASPECT
        val byWidth = containerWidth / safeAspect
        return if (byWidth <= containerHeight) {
            containerWidth to byWidth
        } else {
            containerHeight * safeAspect to containerHeight
        }
    }

    /** 比例缺失时的兜底：16:9。 */
    const val DEFAULT_ASPECT: Float = 16f / 9f
}
