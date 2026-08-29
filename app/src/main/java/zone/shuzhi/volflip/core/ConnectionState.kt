package zone.shuzhi.volflip.core

data class HostDevice(
    val address: String,
    val name: String,
)

enum class UnavailableReason {
    INITIALIZING,
    PERMISSION_REQUIRED,
    BLUETOOTH_OFF,
    PROFILE_UNAVAILABLE,
}

sealed interface ConnectionState {
    data class Unavailable(val reason: UnavailableReason) : ConnectionState
    data object Ready : ConnectionState
    data class Connecting(val host: HostDevice) : ConnectionState
    data class Connected(val host: HostDevice) : ConnectionState
    data class Failed(val message: String) : ConnectionState
}

sealed interface ConnectionEvent {
    data object ProfileRegistered : ConnectionEvent
    data object ProfileLost : ConnectionEvent
    data class ConnectRequested(val host: HostDevice) : ConnectionEvent
    data class HostConnected(val host: HostDevice) : ConnectionEvent
    data object HostDisconnected : ConnectionEvent
    data class ConnectionFailed(val message: String) : ConnectionEvent
}

object ConnectionReducer {
    fun reduce(state: ConnectionState, event: ConnectionEvent): ConnectionState {
        if (event is ConnectionEvent.ProfileLost) {
            return ConnectionState.Unavailable(UnavailableReason.PROFILE_UNAVAILABLE)
        }

        return when (event) {
            ConnectionEvent.ProfileRegistered -> ConnectionState.Ready
            is ConnectionEvent.ConnectRequested -> {
                if (state == ConnectionState.Ready) ConnectionState.Connecting(event.host) else state
            }

            is ConnectionEvent.HostConnected -> {
                if (state is ConnectionState.Connecting && state.host.address == event.host.address) {
                    ConnectionState.Connected(event.host)
                } else {
                    state
                }
            }

            ConnectionEvent.HostDisconnected -> when (state) {
                is ConnectionState.Connecting,
                is ConnectionState.Connected,
                is ConnectionState.Failed,
                -> ConnectionState.Ready

                else -> state
            }

            is ConnectionEvent.ConnectionFailed -> ConnectionState.Failed(event.message)
            ConnectionEvent.ProfileLost -> error("Handled above")
        }
    }
}
