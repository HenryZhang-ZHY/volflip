package zone.shuzhi.volflip.core

object HidKeyboardReport {
    const val REPORT_ID = 1
    const val REPORT_SIZE = 8

    fun keyDown(usage: HidUsage): ByteArray = ByteArray(REPORT_SIZE).apply {
        this[2] = usage.code
    }

    fun keyUp(): ByteArray = ByteArray(REPORT_SIZE)
}
