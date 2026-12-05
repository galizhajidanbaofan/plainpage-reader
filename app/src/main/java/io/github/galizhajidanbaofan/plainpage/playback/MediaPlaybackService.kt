package io.github.galizhajidanbaofan.plainpage.playback

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.content.Intent

/**
 * 后台播放的宿主服务。
 *
 * 播放器放在 Service 里而不是 ViewModel 里：只有 Service 能在界面退出后继续持有
 * 播放器并让系统显示媒体通知（前台服务类型 `mediaPlayback`）。界面通过
 * `MediaController` 连上来遥控它，两边共享同一份播放状态。
 */
class MediaPlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    // 有声书是「讲话」内容，系统会据此决定是否和音乐抢焦点
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * 用户从最近任务里划掉应用：如果已经不在播，就把服务停掉，
     * 免得留一个空通知；还在播则继续（这就是「后台有声书」）。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
