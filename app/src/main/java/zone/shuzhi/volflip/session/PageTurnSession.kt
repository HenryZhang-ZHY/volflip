package zone.shuzhi.volflip.session

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import zone.shuzhi.volflip.core.ConnectionEvent
import zone.shuzhi.volflip.core.ConnectionReducer
import zone.shuzhi.volflip.core.ConnectionState
import zone.shuzhi.volflip.core.HardwareButton
import zone.shuzhi.volflip.core.PageAction
import zone.shuzhi.volflip.core.UnavailableReason

object PageTurnSession {
    private val mutableState = MutableStateFlow<ConnectionState>(
        ConnectionState.Unavailable(UnavailableReason.INITIALIZING),
    )
    private val mutableActions = MutableSharedFlow<PageAction>(extraBufferCapacity = 8)

    val state: StateFlow<ConnectionState> = mutableState.asStateFlow()
    val actions: SharedFlow<PageAction> = mutableActions.asSharedFlow()

    @Volatile
    private var keyHandler: ((HardwareButton) -> Boolean)? = null

    fun turnPage(button: HardwareButton): Boolean = keyHandler?.invoke(button) == true

    internal fun dispatch(event: ConnectionEvent) {
        mutableState.value = ConnectionReducer.reduce(mutableState.value, event)
    }

    internal fun setUnavailable(reason: UnavailableReason) {
        mutableState.value = ConnectionState.Unavailable(reason)
    }

    internal fun publishAction(action: PageAction) {
        mutableActions.tryEmit(action)
    }

    internal fun installKeyHandler(handler: ((HardwareButton) -> Boolean)?) {
        keyHandler = handler
    }
}
