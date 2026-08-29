package zone.shuzhi.volflip.core

sealed interface KeyStrokeCommand {
    class Send(val report: ByteArray) : KeyStrokeCommand {
        override fun equals(other: Any?): Boolean =
            other is Send && report.contentEquals(other.report)

        override fun hashCode(): Int = report.contentHashCode()

        override fun toString(): String = "Send(${report.contentToString()})"
    }

    data class Schedule(val delayMillis: Long) : KeyStrokeCommand
}

class KeyStrokeQueue {
    private enum class Phase { IDLE, PRESSED, GAP }

    private val pending = ArrayDeque<HidUsage>()
    private var phase = Phase.IDLE

    fun enqueue(usage: HidUsage): List<KeyStrokeCommand> {
        pending.addLast(usage)
        return if (phase == Phase.IDLE) startNext() else emptyList()
    }

    fun onTimer(): List<KeyStrokeCommand> = when (phase) {
        Phase.IDLE -> emptyList()
        Phase.PRESSED -> {
            if (pending.isEmpty()) {
                phase = Phase.IDLE
                listOf(KeyStrokeCommand.Send(HidKeyboardReport.keyUp()))
            } else {
                phase = Phase.GAP
                listOf(
                    KeyStrokeCommand.Send(HidKeyboardReport.keyUp()),
                    KeyStrokeCommand.Schedule(INTER_KEY_GAP_MILLIS),
                )
            }
        }

        Phase.GAP -> startNext()
    }

    fun clear(): List<KeyStrokeCommand> {
        pending.clear()
        val commands = if (phase == Phase.PRESSED) {
            listOf(KeyStrokeCommand.Send(HidKeyboardReport.keyUp()))
        } else {
            emptyList()
        }
        phase = Phase.IDLE
        return commands
    }

    private fun startNext(): List<KeyStrokeCommand> {
        val usage = pending.removeFirstOrNull() ?: run {
            phase = Phase.IDLE
            return emptyList()
        }
        phase = Phase.PRESSED
        return listOf(
            KeyStrokeCommand.Send(HidKeyboardReport.keyDown(usage)),
            KeyStrokeCommand.Schedule(KEY_HOLD_MILLIS),
        )
    }

    companion object {
        const val KEY_HOLD_MILLIS = 45L
        const val INTER_KEY_GAP_MILLIS = 25L
    }
}
