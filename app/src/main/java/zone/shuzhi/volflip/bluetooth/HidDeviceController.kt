package zone.shuzhi.volflip.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import zone.shuzhi.volflip.core.ConnectionEvent
import zone.shuzhi.volflip.core.HidKeyboardReport
import zone.shuzhi.volflip.core.HostDevice

@SuppressLint("MissingPermission")
class HidDeviceController(
    context: Context,
    private val onEvent: (ConnectionEvent) -> Unit,
) {
    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedDevice: BluetoothDevice? = null
    private var pendingAddress: String? = null
    private var registered = false

    val isBluetoothAvailable: Boolean get() = adapter != null
    val isBluetoothEnabled: Boolean get() = adapter?.isEnabled == true

    fun pairedHosts(): List<HostDevice> = adapter?.bondedDevices
        .orEmpty()
        .filter { it.bondState == BluetoothDevice.BOND_BONDED }
        .map { it.toHostDevice() }
        .sortedBy { it.name.lowercase() }

    fun start(): Boolean {
        val bluetoothAdapter = adapter ?: return false
        if (!bluetoothAdapter.isEnabled) return false
        return bluetoothAdapter.getProfileProxy(
            appContext,
            profileListener,
            BluetoothProfile.HID_DEVICE,
        )
    }

    fun connect(address: String): Boolean {
        val bluetoothAdapter = adapter ?: return false
        val device = runCatching { bluetoothAdapter.getRemoteDevice(address) }.getOrNull()
            ?: return false
        if (device.bondState != BluetoothDevice.BOND_BONDED) return false

        pendingAddress = address
        if (!registered) return true
        return connectPendingDevice(device)
    }

    fun disconnect(): Boolean {
        pendingAddress = null
        val device = connectedDevice ?: return true
        return hidDevice?.disconnect(device) == true
    }

    fun sendReport(report: ByteArray): Boolean {
        val device = connectedDevice ?: return false
        val hid = hidDevice ?: return false
        return registered && hid.sendReport(device, HidKeyboardReport.REPORT_ID, report)
    }

    fun close() {
        pendingAddress = null
        connectedDevice?.let { hidDevice?.disconnect(it) }
        connectedDevice = null
        if (registered) hidDevice?.unregisterApp()
        registered = false
        hidDevice?.let { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
        hidDevice = null
    }

    private fun connectPendingDevice(device: BluetoothDevice? = null): Boolean {
        val address = pendingAddress ?: return false
        val target = device ?: runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
            ?: return false
        val host = target.toHostDevice()
        onEvent(ConnectionEvent.ConnectRequested(host))
        val accepted = hidDevice?.connect(target) == true
        if (!accepted) onEvent(ConnectionEvent.ConnectionFailed("connection_rejected"))
        return accepted
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val hid = proxy as? BluetoothHidDevice ?: run {
                onEvent(ConnectionEvent.ProfileLost)
                return
            }
            hidDevice = hid
            val accepted = hid.registerApp(
                SDP_SETTINGS,
                null,
                null,
                appContext.mainExecutor,
                hidCallback,
            )
            if (!accepted) onEvent(ConnectionEvent.ConnectionFailed("registration_rejected"))
        }

        override fun onServiceDisconnected(profile: Int) {
            registered = false
            connectedDevice = null
            hidDevice = null
            onEvent(ConnectionEvent.ProfileLost)
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            registered = isRegistered
            if (!isRegistered) {
                connectedDevice = null
                onEvent(ConnectionEvent.ProfileLost)
                return
            }
            onEvent(ConnectionEvent.ProfileRegistered)
            if (pendingAddress != null) connectPendingDevice()
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.d(TAG, "HID host ${device.address} changed to state $state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevice = device
                    pendingAddress = null
                    onEvent(ConnectionEvent.HostConnected(device.toHostDevice()))
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedDevice = null
                    onEvent(ConnectionEvent.HostDisconnected)
                }
            }
        }

        override fun onGetReport(
            device: BluetoothDevice?,
            type: Byte,
            id: Byte,
            bufferSize: Int,
        ) {
            val response = when (type) {
                BluetoothHidDevice.REPORT_TYPE_INPUT -> ByteArray(HidKeyboardReport.REPORT_SIZE)
                BluetoothHidDevice.REPORT_TYPE_OUTPUT -> ByteArray(1)
                else -> null
            }
            if (response == null) {
                hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
            } else {
                hidDevice?.replyReport(device, type, id, response)
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }
    }

    private fun BluetoothDevice.toHostDevice(): HostDevice = HostDevice(
        address = address,
        name = name?.takeIf(String::isNotBlank) ?: "Bluetooth device",
    )

    companion object {
        private const val TAG = "HidDeviceController"

        private val REPORT_DESCRIPTOR = byteArrayOf(
            0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01, 0x85.toByte(), 0x01,
            0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(), 0x15, 0x00,
            0x25, 0x01, 0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
            0x75, 0x08, 0x95.toByte(), 0x01, 0x81.toByte(), 0x01,
            0x75, 0x08, 0x95.toByte(), 0x06, 0x15, 0x00, 0x25, 0x65,
            0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00,
            0x95.toByte(), 0x05, 0x75, 0x01, 0x05, 0x08, 0x19, 0x01,
            0x29, 0x05, 0x91.toByte(), 0x02, 0x95.toByte(), 0x01, 0x75, 0x03,
            0x91.toByte(), 0x01, 0xC0.toByte(),
        )

        private val SDP_SETTINGS = BluetoothHidDeviceAppSdpSettings(
            "VolFlip",
            "Accessible Bluetooth page turner",
            "VolFlip",
            BluetoothHidDevice.SUBCLASS1_KEYBOARD,
            REPORT_DESCRIPTOR,
        )
    }
}
