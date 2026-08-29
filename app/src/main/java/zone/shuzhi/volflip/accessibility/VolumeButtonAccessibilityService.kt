package zone.shuzhi.volflip.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import zone.shuzhi.volflip.core.ConnectionState
import zone.shuzhi.volflip.core.HardwareButton
import zone.shuzhi.volflip.core.KeyPhase
import zone.shuzhi.volflip.core.VolumeKeyFilter
import zone.shuzhi.volflip.session.PageTurnSession

class VolumeButtonAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val button = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> HardwareButton.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> HardwareButton.VOLUME_DOWN
            else -> return false
        }
        val phase = if (event.action == KeyEvent.ACTION_DOWN) KeyPhase.DOWN else KeyPhase.UP
        val decision = VolumeKeyFilter.evaluate(
            button = button,
            phase = phase,
            repeatCount = event.repeatCount,
            connected = PageTurnSession.state.value is ConnectionState.Connected,
        )
        decision.turnPage?.let(PageTurnSession::turnPage)
        return decision.consumed
    }
}
