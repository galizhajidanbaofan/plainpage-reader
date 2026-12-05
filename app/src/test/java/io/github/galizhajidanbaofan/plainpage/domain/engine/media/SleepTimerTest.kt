package io.github.galizhajidanbaofan.plainpage.domain.engine.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepTimerTest {

    @Test
    fun `按顺序循环，最后回到关闭`() {
        assertEquals(15, SleepTimer.next(null))
        assertEquals(30, SleepTimer.next(15))
        assertEquals(45, SleepTimer.next(30))
        assertEquals(60, SleepTimer.next(45))
        assertNull(SleepTimer.next(60))
    }

    @Test
    fun `非法值重新从第一档开始`() {
        assertEquals(15, SleepTimer.next(7))
        assertEquals(15, SleepTimer.next(-1))
    }

    @Test
    fun `按钮文案`() {
        assertEquals("定时 · 关", SleepTimer.label(null))
        assertEquals("定时 · 30 分", SleepTimer.label(30))
    }

    @Test
    fun `剩余时间用时钟格式`() {
        assertEquals("29:59", SleepTimer.remainingLabel(1_799_000L))
        assertEquals("1:00:00", SleepTimer.remainingLabel(3_600_000L))
        assertEquals("0:00", SleepTimer.remainingLabel(0L))
    }
}
