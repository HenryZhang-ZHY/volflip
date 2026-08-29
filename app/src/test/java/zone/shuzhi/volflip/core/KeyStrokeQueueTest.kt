package zone.shuzhi.volflip.core

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyStrokeQueueTest {
    @Test
    fun `first key starts immediately and schedules a release`() {
        val queue = KeyStrokeQueue()

        assertEquals(
            listOf(
                KeyStrokeCommand.Send(HidKeyboardReport.keyDown(HidUsage.PAGE_DOWN)),
                KeyStrokeCommand.Schedule(KeyStrokeQueue.KEY_HOLD_MILLIS),
            ),
            queue.enqueue(HidUsage.PAGE_DOWN),
        )
    }

    @Test
    fun `rapid keys wait until the active key is released`() {
        val queue = KeyStrokeQueue()
        queue.enqueue(HidUsage.PAGE_DOWN)

        assertEquals(emptyList<KeyStrokeCommand>(), queue.enqueue(HidUsage.PAGE_UP))
        assertEquals(
            listOf(
                KeyStrokeCommand.Send(HidKeyboardReport.keyUp()),
                KeyStrokeCommand.Schedule(KeyStrokeQueue.INTER_KEY_GAP_MILLIS),
            ),
            queue.onTimer(),
        )
        assertEquals(
            listOf(
                KeyStrokeCommand.Send(HidKeyboardReport.keyDown(HidUsage.PAGE_UP)),
                KeyStrokeCommand.Schedule(KeyStrokeQueue.KEY_HOLD_MILLIS),
            ),
            queue.onTimer(),
        )
    }

    @Test
    fun `queue returns to idle after releasing the final key`() {
        val queue = KeyStrokeQueue()
        queue.enqueue(HidUsage.ARROW_RIGHT)

        assertEquals(
            listOf(KeyStrokeCommand.Send(HidKeyboardReport.keyUp())),
            queue.onTimer(),
        )
        assertEquals(
            listOf(
                KeyStrokeCommand.Send(HidKeyboardReport.keyDown(HidUsage.ARROW_LEFT)),
                KeyStrokeCommand.Schedule(KeyStrokeQueue.KEY_HOLD_MILLIS),
            ),
            queue.enqueue(HidUsage.ARROW_LEFT),
        )
    }

    @Test
    fun `clear releases an active key and drops pending input`() {
        val queue = KeyStrokeQueue()
        queue.enqueue(HidUsage.PAGE_DOWN)
        queue.enqueue(HidUsage.PAGE_UP)

        assertEquals(
            listOf(KeyStrokeCommand.Send(HidKeyboardReport.keyUp())),
            queue.clear(),
        )
        assertEquals(emptyList<KeyStrokeCommand>(), queue.onTimer())
    }
}
