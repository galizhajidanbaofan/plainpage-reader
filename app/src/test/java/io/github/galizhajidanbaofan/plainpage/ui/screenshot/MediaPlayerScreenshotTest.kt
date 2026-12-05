package io.github.galizhajidanbaofan.plainpage.ui.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galizhajidanbaofan.plainpage.domain.model.MediaKind
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.LocalAppearance
import io.github.galizhajidanbaofan.plainpage.ui.reader.media.MediaPlayerContent
import io.github.galizhajidanbaofan.plainpage.ui.reader.media.MediaUiState
import io.github.galizhajidanbaofan.plainpage.ui.theme.PlainPageTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokensCatalog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 媒体播放页的离屏截图。
 *
 * JVM 里没有 ExoPlayer，`player` 传 null：音频版式不依赖播放器，视频只验控制条与黑框，
 * 画面本身在真机上才解出来。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MediaPlayerScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** 一张"有声书封面"：深墨底 + 大首字 + 书名，与书架占位同一套语言。 */
    private fun fakeCover(): Bitmap {
        val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(0x1F, 0x2B, 0x2A))
        val ink = Paint().apply {
            color = Color.rgb(0xD9, 0xC9, 0xA8)
            textSize = 220f
            isAntiAlias = true
        }
        val small = Paint().apply {
            color = Color.rgb(0xC9, 0xC6, 0xBC)
            textSize = 46f
            isAntiAlias = true
        }
        canvas.drawText("冬", 226f, 320f, ink)
        canvas.drawText("冬夜札记", 96f, 470f, small)
        return bitmap
    }

    private fun render(
        state: MediaUiState,
        cover: Bitmap?,
        name: String,
        tokens: io.github.galizhajidanbaofan.plainpage.ui.theme.ThemeTokens = ThemeTokensCatalog.Light,
    ) {
        compose.setContent {
            PlainPageTheme(tokens = tokens) {
                CompositionLocalProvider(
                    LocalAppearance provides AppearanceState(),
                ) {
                    MediaPlayerContent(
                        state = state,
                        player = null,
                        cover = cover?.asImageBitmap(),
                        onBack = {},
                        onTogglePlay = {},
                        onSeekTo = {},
                        onSeekBy = {},
                        onCycleSpeed = {},
                        onToggleSubtitles = {},
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    fun audioPlayer() {
        render(
            state = MediaUiState.Ready(
                kind = MediaKind.AUDIO,
                title = "冬夜札记 · 有声版",
                author = "朗读：林闽",
                coverPath = "/data/books/1.cover.jpg",
                durationMs = 8_412_000L,
                positionMs = 2_149_000L,
                isPlaying = true,
                speed = 1.25f,
                aspect = 1f,
            ),
            cover = fakeCover(),
            name = "18-media-audio",
        )
    }

    @Test
    fun audioPlayerWithoutCover() {
        render(
            state = MediaUiState.Ready(
                kind = MediaKind.AUDIO,
                title = "冬夜札记",
                author = null,
                coverPath = null,
                durationMs = 8_412_000L,
                positionMs = 0L,
                isPlaying = false,
                speed = 1.0f,
                aspect = 1f,
            ),
            cover = null,
            name = "19-media-audio-nocover",
        )
    }

    @Test
    fun videoPlayerWithSubtitles() {
        render(
            state = MediaUiState.Ready(
                kind = MediaKind.VIDEO,
                title = "河流纪事",
                author = "第一集 · 上游",
                coverPath = null,
                durationMs = 1_824_000L,
                positionMs = 742_000L,
                isPlaying = true,
                speed = 1.0f,
                aspect = 16f / 9f,
                subtitle = "洪水来的时候，他正蹲在河滩上捡石头。",
                hasSubtitles = true,
                subtitlesEnabled = true,
            ),
            cover = null,
            name = "21-media-video-subtitle",
        )
    }

    @Test
    fun videoPlayer() {
        render(
            state = MediaUiState.Ready(
                kind = MediaKind.VIDEO,
                title = "河流纪事",
                author = "第一集 · 上游",
                coverPath = null,
                durationMs = 1_824_000L,
                positionMs = 742_000L,
                isPlaying = false,
                speed = 1.0f,
                aspect = 16f / 9f,
            ),
            cover = null,
            name = "20-media-video",
        )
    }
}
