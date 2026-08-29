package zone.shuzhi.volflip.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class HidKeyboardReportTest {
    @Test
    fun `key down report places usage in first key slot`() {
        val report = HidKeyboardReport.keyDown(HidUsage.PAGE_DOWN)

        assertEquals(HidKeyboardReport.REPORT_SIZE, report.size)
        assertArrayEquals(
            byteArrayOf(0, 0, 0x4E, 0, 0, 0, 0, 0),
            report,
        )
    }

    @Test
    fun `key up report clears every slot`() {
        assertArrayEquals(ByteArray(8), HidKeyboardReport.keyUp())
    }

    @Test
    fun `reports are fresh arrays so callers cannot corrupt later sends`() {
        val first = HidKeyboardReport.keyDown(HidUsage.PAGE_UP)
        first[2] = 0

        assertEquals(0x4B.toByte(), HidKeyboardReport.keyDown(HidUsage.PAGE_UP)[2])
    }
}
