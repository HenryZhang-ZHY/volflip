package zone.shuzhi.volflip.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTurnMappingTest {
    @Test
    fun `default mapping treats volume up as next page`() {
        assertEquals(
            PageAction.NEXT,
            PageTurnMapping.resolve(HardwareButton.VOLUME_UP, flipped = false),
        )
    }

    @Test
    fun `default mapping treats volume down as previous page`() {
        assertEquals(
            PageAction.PREVIOUS,
            PageTurnMapping.resolve(HardwareButton.VOLUME_DOWN, flipped = false),
        )
    }

    @Test
    fun `flipped mapping reverses both buttons`() {
        assertEquals(
            PageAction.PREVIOUS,
            PageTurnMapping.resolve(HardwareButton.VOLUME_UP, flipped = true),
        )
        assertEquals(
            PageAction.NEXT,
            PageTurnMapping.resolve(HardwareButton.VOLUME_DOWN, flipped = true),
        )
    }

    @Test
    fun `page and arrow modes choose the correct HID usages`() {
        assertEquals(HidUsage.PAGE_DOWN, PageTurnMapping.usage(PageAction.NEXT, KeyMode.PAGE_KEYS))
        assertEquals(HidUsage.PAGE_UP, PageTurnMapping.usage(PageAction.PREVIOUS, KeyMode.PAGE_KEYS))
        assertEquals(HidUsage.ARROW_RIGHT, PageTurnMapping.usage(PageAction.NEXT, KeyMode.ARROW_KEYS))
        assertEquals(HidUsage.ARROW_LEFT, PageTurnMapping.usage(PageAction.PREVIOUS, KeyMode.ARROW_KEYS))
    }
}
