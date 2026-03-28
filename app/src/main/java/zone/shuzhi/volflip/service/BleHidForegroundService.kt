package zone.shuzhi.volflip.service

import android.annotation.SuppressLint
import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import zone.shuzhi.volflip.MainActivity
import zone.shuzhi.volflip.R
import zone.shuzhi.volflip.ble.BleHidPeripheral
import zone.shuzhi.volflip.data.PreferenceRepository

class BleHidForegroundService : Service() {

    companion object {
        private const val TAG = "BleHidService"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "ble_hid_service"
    }

    private lateinit var peripheral: BleHidPeripheral
    private lateinit var prefs: PreferenceRepository
    private val binder = LocalBinder()

    // External listener set by the Activity
    var stateListener: BleHidPeripheral.StateListener? = null

    inner class LocalBinder : Binder() {
        fun getService(): BleHidForegroundService = this@BleHidForegroundService
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        prefs = PreferenceRepository(this)
        peripheral = BleHidPeripheral(this)

        // Internal listener: updates notification + saves device + forwards to Activity
        peripheral.stateListener = object : BleHidPeripheral.StateListener {
            override fun onStateChanged(state: BleHidPeripheral.State) {
                updateNotificationForState(state)
                stateListener?.onStateChanged(state)
            }

            override fun onDeviceConnected(deviceName: String?, deviceAddress: String) {
                prefs.lastDeviceAddress = deviceAddress
                prefs.lastDeviceName = deviceName
                stateListener?.onDeviceConnected(deviceName, deviceAddress)
            }

            override fun onDeviceDisconnected() {
                stateListener?.onDeviceDisconnected()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.notification_idle)))
        peripheral.init()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed")
        peripheral.stop()
        super.onDestroy()
    }

    // ---- Public API (called by Activity via Binder) ----

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        peripheral.connect(device)
    }

    fun disconnect() {
        peripheral.disconnect()
    }

    fun sendVolumeUpAction() {
        val flipped = prefs.isButtonMappingFlipped
        val arrows = prefs.useArrowKeys
        val key = if (!flipped) {
            if (arrows) BleHidPeripheral.KEY_RIGHT_ARROW else BleHidPeripheral.KEY_PAGE_DOWN
        } else {
            if (arrows) BleHidPeripheral.KEY_LEFT_ARROW else BleHidPeripheral.KEY_PAGE_UP
        }
        peripheral.sendKeyPress(key)
    }

    fun sendVolumeDownAction() {
        val flipped = prefs.isButtonMappingFlipped
        val arrows = prefs.useArrowKeys
        val key = if (!flipped) {
            if (arrows) BleHidPeripheral.KEY_LEFT_ARROW else BleHidPeripheral.KEY_PAGE_UP
        } else {
            if (arrows) BleHidPeripheral.KEY_RIGHT_ARROW else BleHidPeripheral.KEY_PAGE_DOWN
        }
        peripheral.sendKeyPress(key)
    }

    fun isConnected(): Boolean = peripheral.isConnected()
    fun isReady(): Boolean = peripheral.isReady()
    fun getCurrentState(): BleHidPeripheral.State = peripheral.currentState
    fun getConnectedDeviceName(): String? = peripheral.getConnectedDeviceName()
    fun getConnectedDeviceAddress(): String? = peripheral.getConnectedDeviceAddress()

    // ---- Notification ----

    private fun updateNotificationForState(state: BleHidPeripheral.State) {
        val text = when (state) {
            BleHidPeripheral.State.IDLE -> getString(R.string.notification_idle)
            BleHidPeripheral.State.READY -> getString(R.string.notification_ready)
            BleHidPeripheral.State.CONNECTING -> getString(R.string.notification_connecting)
            BleHidPeripheral.State.CONNECTED -> {
                val name = peripheral.getConnectedDeviceName()
                    ?: peripheral.getConnectedDeviceAddress() ?: ""
                getString(R.string.notification_connected, name)
            }
        }
        updateNotification(text)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(content: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    fun updateNotification(content: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(content))
    }
}
