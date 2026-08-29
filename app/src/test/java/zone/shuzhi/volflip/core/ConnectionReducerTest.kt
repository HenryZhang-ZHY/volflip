package zone.shuzhi.volflip.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionReducerTest {
    private val host = HostDevice(address = "AA:BB:CC:DD:EE:FF", name = "Reading tablet")

    @Test
    fun `registration moves unavailable session to ready`() {
        val state = ConnectionReducer.reduce(
            ConnectionState.Unavailable(UnavailableReason.INITIALIZING),
            ConnectionEvent.ProfileRegistered,
        )

        assertEquals(ConnectionState.Ready, state)
    }

    @Test
    fun `connect request is only accepted from ready`() {
        assertEquals(
            ConnectionState.Connecting(host),
            ConnectionReducer.reduce(ConnectionState.Ready, ConnectionEvent.ConnectRequested(host)),
        )
        assertEquals(
            ConnectionState.Unavailable(UnavailableReason.BLUETOOTH_OFF),
            ConnectionReducer.reduce(
                ConnectionState.Unavailable(UnavailableReason.BLUETOOTH_OFF),
                ConnectionEvent.ConnectRequested(host),
            ),
        )
    }

    @Test
    fun `only the requested host may complete a connection`() {
        val other = HostDevice(address = "11:22:33:44:55:66", name = "Other")
        val connecting = ConnectionState.Connecting(host)

        assertEquals(
            ConnectionState.Connected(host),
            ConnectionReducer.reduce(connecting, ConnectionEvent.HostConnected(host)),
        )
        assertEquals(
            connecting,
            ConnectionReducer.reduce(connecting, ConnectionEvent.HostConnected(other)),
        )
    }

    @Test
    fun `disconnect returns a registered session to ready`() {
        assertEquals(
            ConnectionState.Ready,
            ConnectionReducer.reduce(ConnectionState.Connected(host), ConnectionEvent.HostDisconnected),
        )
    }

    @Test
    fun `profile loss always wins over an in flight operation`() {
        assertEquals(
            ConnectionState.Unavailable(UnavailableReason.PROFILE_UNAVAILABLE),
            ConnectionReducer.reduce(
                ConnectionState.Connecting(host),
                ConnectionEvent.ProfileLost,
            ),
        )
    }

    @Test
    fun `connection failure leaves an actionable failed state`() {
        assertEquals(
            ConnectionState.Failed("connection_timeout"),
            ConnectionReducer.reduce(
                ConnectionState.Connecting(host),
                ConnectionEvent.ConnectionFailed("connection_timeout"),
            ),
        )
    }

    @Test
    fun `late disconnect does not erase a connection failure`() {
        val failed = ConnectionState.Failed("connection_timeout")

        assertEquals(
            failed,
            ConnectionReducer.reduce(failed, ConnectionEvent.HostDisconnected),
        )
    }
}
