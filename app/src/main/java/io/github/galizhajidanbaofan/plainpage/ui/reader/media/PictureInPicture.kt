package io.github.galizhajidanbaofan.plainpage.ui.reader.media

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import io.github.galizhajidanbaofan.plainpage.domain.engine.media.MediaPlayback
import kotlin.math.roundToInt

/**
 * 画中画的小工具。
 *
 * Compose 里拿到的 `LocalContext` 常常是 `ContextThemeWrapper`，直接 `as Activity` 会抛
 * `ClassCastException`（或者被 `is` 判成 false 后静默不生效），所以要顺着 `baseContext` 挖。
 */
internal fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

internal fun canEnterPictureInPicture(context: Context): Boolean =
    context.findActivity()?.packageManager
        ?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true

/**
 * 按视频宽高比进画中画。返回是否真的进去了（设备/权限不支持时安静地返回 false）。
 *
 * API 31 起额外打开 `setAutoEnterEnabled`：用户用手势滑回桌面时系统会直接接管成小窗，
 * 不必等 `onUserLeaveHint` 再补一次（那条路径在低版本上仍然是主要途径）。
 */
internal fun enterPictureInPicture(context: Context, aspect: Float): Boolean {
    val activity = context.findActivity() ?: return false
    if (activity.isInPictureInPictureMode) return false
    val pip = MediaPlayback.pipAspect(aspect)
    val ratio = if (pip >= 1f) {
        Rational((pip * 100).roundToInt(), 100)
    } else {
        Rational(100, (100 / pip).roundToInt())
    }
    val builder = PictureInPictureParams.Builder().setAspectRatio(ratio)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(true)
    }
    return runCatching { activity.enterPictureInPictureMode(builder.build()) }.getOrDefault(false)
}
