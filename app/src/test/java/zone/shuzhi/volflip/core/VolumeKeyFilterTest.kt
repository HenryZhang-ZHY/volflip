package zone.shuzhi.volflip.core

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeKeyFilterTest {
    @Test
    fun `disconnected session never consumes system volume`() {
        assertEquals(
            KeyFilterDecision.PASS_THROUGH,
            VolumeKeyFilter.evaluate(HardwareButton.VOLUME_UP, KeyPhase.DOWN, 0, connected = false),
        )
    }

    @Test
    fun `initial down turns one page and is consumed`() {
        assertEquals(
            KeyFilterDecision(consumed = true, turnPage = HardwareButton.VOLUME_DOWN),
            VolumeKeyFilter.evaluate(HardwareButton.VOLUME_DOWN, KeyPhase.DOWN, 0, connected = true),
        )
    }

    @Test
    fun `repeat down is consumed without turning another page`() {
        assertEquals(
            KeyFilterDecision(consumed = true, turnPage = null),
            VolumeKeyFilter.evaluate(HardwareButton.VOLUME_UP, KeyPhase.DOWN, 2, connected = true),
        )
    }

    @Test
    fun `key up is consumed to keep the stream well formed`() {
        assertEquals(
            KeyFilterDecision(consumed = true, turnPage = null),
            VolumeKeyFilter.evaluate(HardwareButton.VOLUME_UP, KeyPhase.UP, 0, connected = true),
        )
    }
}
