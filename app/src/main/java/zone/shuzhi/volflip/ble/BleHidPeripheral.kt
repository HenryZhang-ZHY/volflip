package zone.shuzhi.volflip.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

@SuppressLint("MissingPermission")
class BleHidPeripheral(private val context: Context) {

    companion object {
        private const val TAG = "BleHidPeripheral"

        // HID Key codes (USB HID Usage Table — Keyboard/Keypad page 0x07)
        const val KEY_PAGE_UP: Byte = 0x4B
        const val KEY_PAGE_DOWN: Byte = 0x4E
        const val KEY_RIGHT_ARROW: Byte = 0x4F
        const val KEY_LEFT_ARROW: Byte = 0x50

        private const val REPORT_ID: Int = 1
        private const val CONNECTION_SETTLE_MS: Long = 500
    }

    enum class State { IDLE, READY, CONNECTING, CONNECTED }

    interface StateListener {
        fun onStateChanged(state: State)
        fun onDeviceConnected(deviceName: String?, deviceAddress: String)
        fun onDeviceDisconnected()
    }

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val handler = Handler(Looper.getMainLooper())

    private var hidDevice: BluetoothHidDevice? = null
    private var hostDevice: BluetoothDevice? = null

    var stateListener: StateListener? = null
    var currentState: State = State.IDLE
        private set

    // HID Report Map — keyboard with Report ID 1, includes Output report for LED status
    // Input report (ID 1): 8 bytes = 1 modifier + 1 reserved + 6 key codes
    // Output report (ID 1): 1 byte = LED indicators (required by many HID hosts)
    private val reportMapData = byteArrayOf(
        0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
        0x09.toByte(), 0x06.toByte(), // Usage (Keyboard)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)
        0x85.toByte(), 0x01.toByte(), //   Report ID (1)
        // --- Modifier keys (1 byte) ---
        0x05.toByte(), 0x07.toByte(), //   Usage Page (Keyboard/Keypad)
        0x19.toByte(), 0xE0.toByte(), //   Usage Minimum (Left Control = 224)
        0x29.toByte(), 0xE7.toByte(), //   Usage Maximum (Right GUI = 231)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), //   Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x95.toByte(), 0x08.toByte(), //   Report Count (8)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute)
        // --- Reserved byte (1 byte) ---
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x81.toByte(), 0x01.toByte(), //   Input (Constant)
        // --- Key array (6 bytes) ---
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x95.toByte(), 0x06.toByte(), //   Report Count (6)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x65.toByte(), //   Logical Maximum (101)
        0x05.toByte(), 0x07.toByte(), //   Usage Page (Keyboard/Keypad)
        0x19.toByte(), 0x00.toByte(), //   Usage Minimum (0)
        0x29.toByte(), 0x65.toByte(), //   Usage Maximum (101)
        0x81.toByte(), 0x00.toByte(), //   Input (Data, Array)
        // --- LED output report (1 byte) ---
        0x95.toByte(), 0x05.toByte(), //   Report Count (5)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x05.toByte(), 0x08.toByte(), //   Usage Page (LEDs)
        0x19.toByte(), 0x01.toByte(), //   Usage Minimum (Num Lock)
        0x29.toByte(), 0x05.toByte(), //   Usage Maximum (Kana)
        0x91.toByte(), 0x02.toByte(), //   Output (Data, Variable, Absolute)
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x75.toByte(), 0x03.toByte(), //   Report Size (3)
        0x91.toByte(), 0x01.toByte(), //   Output (Constant) — padding
        0xC0.toByte()                 // End Collection
    )

    private val sdpSettings by lazy {
        BluetoothHidDeviceAppSdpSettings(
            "VolFlip",
            "Bluetooth Page Turner",
            "Android",
            BluetoothHidDevice.SUBCLASS1_KEYBOARD,
            reportMapData
        )
    }

    // ---- BluetoothHidDevice Callback ----

    private val hidCallback = object : BluetoothHidDevice.Callback() {

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.d(TAG, "App registered=$registered, pluggedDevice=${pluggedDevice?.address}")
            if (registered) {
                updateState(State.READY)
                // Note: pluggedDevice may be non-null if the host auto-reconnected,
                // but we intentionally do NOT auto-accept it here.
                // The user should always choose which device to connect to.
            } else {
                updateState(State.IDLE)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.d(TAG, "Connection state: ${device.address}, state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    hostDevice = device
                    // Delay state transition to let HID interrupt channel fully establish
                    handler.postDelayed({
                        if (hostDevice?.address == device.address) {
                            updateState(State.CONNECTED)
                            handler.post { stateListener?.onDeviceConnected(device.name, device.address) }
                        }
                    }, CONNECTION_SETTLE_MS)
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    updateState(State.CONNECTING)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    hostDevice = null
                    updateState(State.READY)
                    handler.post { stateListener?.onDeviceDisconnected() }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            Log.d(TAG, "onGetReport type=$type id=$id bufferSize=$bufferSize")
            when (type) {
                BluetoothHidDevice.REPORT_TYPE_INPUT ->
                    hidDevice?.replyReport(device, type, id, ByteArray(8))
                BluetoothHidDevice.REPORT_TYPE_OUTPUT ->
                    hidDevice?.replyReport(device, type, id, ByteArray(1))
                else ->
                    hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_UNKNOWN)
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            Log.d(TAG, "onSetReport type=$type id=$id")
            hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }

        override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
            Log.d(TAG, "onInterruptData reportId=$reportId")
        }
    }

    // ---- Profile Proxy Listener ----

    private val profileListener = object : BluetoothProfile.ServiceListener {

        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            Log.d(TAG, "HID Device profile proxy connected")
            hidDevice = proxy as BluetoothHidDevice
            hidDevice?.registerApp(sdpSettings, null, null, context.mainExecutor, hidCallback)
        }

        override fun onServiceDisconnected(profile: Int) {
            Log.d(TAG, "HID Device profile proxy disconnected")
            hidDevice = null
            hostDevice = null
            updateState(State.IDLE)
        }
    }

    // ---- Public API ----

    fun init() {
        val adapter = bluetoothAdapter ?: run {
            Log.e(TAG, "Bluetooth not available")
            return
        }
        if (!adapter.isEnabled) {
            Log.e(TAG, "Bluetooth not enabled")
            return
        }
        adapter.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)
    }

    fun connect(device: BluetoothDevice) {
        val hid = hidDevice ?: run {
            Log.e(TAG, "HID profile not ready")
            return
        }
        Log.d(TAG, "Connecting to ${device.name} [${device.address}]")
        updateState(State.CONNECTING)
        hid.connect(device)
    }

    fun disconnect() {
        hostDevice?.let { hidDevice?.disconnect(it) }
        hostDevice = null
        if (hidDevice != null) updateState(State.READY) else updateState(State.IDLE)
    }

    fun stop() {
        hostDevice?.let { hidDevice?.disconnect(it) }
        hostDevice = null
        hidDevice?.unregisterApp()
        bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        hidDevice = null
        updateState(State.IDLE)
    }

    fun sendKeyPress(keyCode: Byte) {
        val device = hostDevice ?: return
        val hid = hidDevice ?: return
        if (currentState != State.CONNECTED) return

        Log.d(TAG, "Sending key: 0x${String.format("%02X", keyCode)}")

        // Key down
        val keyDown = ByteArray(8)
        keyDown[2] = keyCode
        val pressOk = hid.sendReport(device, REPORT_ID, keyDown)
        Log.d(TAG, "Key down sent, success=$pressOk")

        // Key up after delay (gives the host time to process the press)
        handler.postDelayed({
            val releaseOk = hid.sendReport(device, REPORT_ID, ByteArray(8))
            Log.d(TAG, "Key up sent, success=$releaseOk")
        }, 100)
    }

    fun isConnected(): Boolean = currentState == State.CONNECTED && hostDevice != null
    fun isReady(): Boolean = hidDevice != null &&
        (currentState == State.READY || currentState == State.CONNECTED)
    fun getConnectedDeviceName(): String? = hostDevice?.name
    fun getConnectedDeviceAddress(): String? = hostDevice?.address

    private fun updateState(newState: State) {
        currentState = newState
        handler.post { stateListener?.onStateChanged(newState) }
    }
}
