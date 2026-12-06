package io.github.galizhajidanbaofan.plainpage.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {

    /**
     * 用户按 Home / 手势滑回桌面时会被调用。视频页订阅它来进画中画——
     * 「离开应用」不等于「结束播放」。
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        io.github.galizhajidanbaofan.plainpage.ui.reader.media.AppLeaveHooks.notifyUserLeaveHint()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlainPageApp()
        }
    }
}
