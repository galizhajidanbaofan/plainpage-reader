package io.github.galizhajidanbaofan.plainpage.ui.reader.media

import java.util.concurrent.CopyOnWriteArraySet

/**
 * 「用户把应用切到后台」的回调桥。
 *
 * Compose 里拿不到 `onUserLeaveHint`（`androidx.activity` 的 `OnUserLeaveHintProvider` 在本项目
 * 的依赖版本里没有），所以由 [io.github.galizhajidanbaofan.plainpage.ui.MainActivity] 转发进来。
 * 视频页据此在滑回桌面时自动进画中画。
 */
object AppLeaveHooks {

    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    /** 注册回调；返回的 [AutoCloseable] 关掉即注销（在 `DisposableEffect` 里用）。 */
    fun add(listener: () -> Unit): AutoCloseable {
        listeners.add(listener)
        return AutoCloseable { listeners.remove(listener) }
    }

    /** 由 Activity 调用，通知所有订阅者「用户正要离开应用」。 */
    fun notifyUserLeaveHint() {
        listeners.toList().forEach { listener ->
            runCatching { listener() }
        }
    }
}
