package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPlaybackTest {

    @Test
    fun `formatClock 分钟以内补零`() {
        assertEquals("0:00", MediaPlayback.formatClock(0L))
        assertEquals("0:07", MediaPlayback.formatClock(7_000L))
        assertEquals("3:05", MediaPlayback.formatClock(185_000L))
    }

    @Test
    fun `formatClock 超过一小时保留小时`() {
        assertEquals("1:00:00", MediaPlayback.formatClock(3_600_000L))
        assertEquals("2:03:04", MediaPlayback.formatClock(7_384_000L))
    }

    @Test
    fun `formatClock 负数按零处理`() {
        assertEquals("0:00", MediaPlayback.formatClock(-5_000L))
    }

    @Test
    fun `clampPosition 夹在 0 与总时长之间`() {
        assertEquals(0L, MediaPlayback.clampPosition(-1_000L, 60_000L))
        assertEquals(60_000L, MediaPlayback.clampPosition(99_000L, 60_000L))
        assertEquals(30_000L, MediaPlayback.clampPosition(30_000L, 60_000L))
    }

    @Test
    fun `clampPosition 总时长未知时只保证非负`() {
        assertEquals(0L, MediaPlayback.clampPosition(-1L, 0L))
        assertEquals(5_000L, MediaPlayback.clampPosition(5_000L, 0L))
    }

    @Test
    fun `fraction 总时长未知时返回零`() {
        assertEquals(0f, MediaPlayback.fraction(10_000L, 0L), 0.0001f)
    }

    @Test
    fun `fraction 夹在 0 到 1`() {
        assertEquals(0.5f, MediaPlayback.fraction(30_000L, 60_000L), 0.0001f)
        assertEquals(1f, MediaPlayback.fraction(120_000L, 60_000L), 0.0001f)
        assertEquals(0f, MediaPlayback.fraction(-1L, 60_000L), 0.0001f)
    }

    @Test
    fun `seekTarget 前后跳都夹紧`() {
        assertEquals(15_000L, MediaPlayback.seekTarget(0L, 15_000L, 60_000L))
        assertEquals(0L, MediaPlayback.seekTarget(5_000L, -15_000L, 60_000L))
        assertEquals(60_000L, MediaPlayback.seekTarget(55_000L, 15_000L, 60_000L))
    }

    @Test
    fun `nextSpeed 循环回一点零倍`() {
        assertEquals(0.75f, MediaPlayback.nextSpeed(2.0f), 0.0001f)
        assertEquals(1.25f, MediaPlayback.nextSpeed(1.0f), 0.0001f)
        assertEquals(2.0f, MediaPlayback.nextSpeed(1.5f), 0.0001f)
    }

    @Test
    fun `speedLabel 整数不带小数点`() {
        assertEquals("1×", MediaPlayback.speedLabel(1.0f))
        assertEquals("2×", MediaPlayback.speedLabel(2.0f))
        assertEquals("1.25×", MediaPlayback.speedLabel(1.25f))
    }

    @Test
    fun `seekStep 是十五秒`() {
        assertEquals(15_000L, MediaPlayback.SEEK_STEP_MS)
    }

    @Test
    fun `spread 里每种倍速互不相同且都大于零`() {
        assertTrue(MediaPlayback.SPEEDS.all { it > 0f })
        assertEquals(MediaPlayback.SPEEDS.size, MediaPlayback.SPEEDS.toSet().size)
    }

    @Test
    fun `竖屏录像按旋转修正宽高比`() {
        // 手机竖屏录制常见写法：容器里 1920x1080 + rotation=90
        assertEquals(1080f / 1920f, MediaPlayback.videoAspect(1920, 1080, 90)!!, 0.0001f)
        assertEquals(1080f / 1920f, MediaPlayback.videoAspect(1920, 1080, 270)!!, 0.0001f)
        assertEquals(1920f / 1080f, MediaPlayback.videoAspect(1920, 1080, 0)!!, 0.0001f)
        assertEquals(1920f / 1080f, MediaPlayback.videoAspect(1920, 1080, 180)!!, 0.0001f)
    }

    @Test
    fun `宽高比脏数据被夹紧或丢弃`() {
        assertNull(MediaPlayback.videoAspect(0, 1080, 0))
        assertNull(MediaPlayback.videoAspect(1920, 0, 0))
        assertEquals(MediaPlayback.MAX_VIDEO_ASPECT, MediaPlayback.videoAspect(10_000, 1, 0)!!, 0.0001f)
        assertEquals(MediaPlayback.MIN_VIDEO_ASPECT, MediaPlayback.videoAspect(1, 10_000, 0)!!, 0.0001f)
    }

    @Test
    fun `画中画宽高比夹到系统允许范围`() {
        assertEquals(9f / 16f, MediaPlayback.pipAspect(9f / 16f), 0.0001f)
        assertEquals(MediaPlayback.PIP_MAX_ASPECT, MediaPlayback.pipAspect(3f), 0.0001f)
        assertEquals(MediaPlayback.PIP_MIN_ASPECT, MediaPlayback.pipAspect(0.1f), 0.0001f)
        assertEquals(16f / 9f, MediaPlayback.pipAspect(Float.NaN), 0.0001f)
    }

    /** 横屏视频在竖屏容器里：宽度铺满，高度按比例缩小，不拉伸。 */
    @Test
    fun landscapeVideoFillsWidthOnly() {
        val (w, h) = MediaPlayback.fittedStage(420f, 1_000f, 16f / 9f)
        assertEquals(420f, w, 0.01f)
        assertEquals(236.25f, h, 0.01f)
    }

    /** 竖屏视频在竖屏容器里：高度铺满，宽度按比例缩小。 */
    @Test
    fun portraitVideoFillsHeightOnly() {
        val (w, h) = MediaPlayback.fittedStage(420f, 600f, 9f / 16f)
        assertEquals(600f, h, 0.01f)
        assertEquals(337.5f, w, 0.01f)
    }

    /** 比例非法或容器为 0 时给 0，调用方会退回兜底比例。 */
    @Test
    fun fittedStageHandlesBadInput() {
        assertEquals(0f to 0f, MediaPlayback.fittedStage(0f, 600f, 1.5f))
        val (w, h) = MediaPlayback.fittedStage(400f, 300f, 0f)
        assertEquals(400f, w, 0.01f)
        assertEquals(225f, h, 0.01f)
    }
}
