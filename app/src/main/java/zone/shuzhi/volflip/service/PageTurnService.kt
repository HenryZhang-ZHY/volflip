package zone.shuzhi.volflip.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import zone.shuzhi.volflip.MainActivity
import zone.shuzhi.volflip.R
import zone.shuzhi.volflip.bluetooth.HidDeviceController
import zone.shuzhi.volflip.core.ConnectionEvent
import zone.shuzhi.volflip.core.ConnectionState
import zone.shuzhi.volflip.core.HardwareButton
import zone.shuzhi.volflip.core.KeyStrokeCommand
import zone.shuzhi.volflip.core.KeyStrokeQueue
import zone.shuzhi.volflip.core.PageTurnMapping
import zone.shuzhi.volflip.core.UnavailableReason
import zone.shuzhi.volflip.data.UserSettings
import zone.shuzhi.volflip.data.UserSettingsRepository
import zone.shuzhi.volflip.session.PageTurnSession

class PageTurnService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val keyQueue = KeyStrokeQueue()
    private val started = AtomicBoolean(false)

    private lateinit var settingsRepository: UserSettingsRepository
    private lateinit var controller: HidDeviceController
    private var settings = UserSettings()
    private val connectionTimeout = Runnable {
        if (PageTurnSession.state.value is ConnectionState.Connecting) {
            PageTurnSession.dispatch(ConnectionEvent.ConnectionFailed("connection_timeout"))
            controller.disconnect()
            updateNotification(PageTurnSession.state.value)
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = UserSettingsRepository(this)
        controller = HidDeviceController(this, ::handleConnectionEvent)
        createNotificationChannel()
        PageTurnSession.installKeyHandler(::handleHardwareButton)
        scope.launch {
            settingsRepository.settings.collectLatest { settings = it }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification(PageTurnSession.state.value))
        when (intent?.action) {
            ACTION_CONNECT -> connect(intent.getStringExtra(EXTRA_HOST_ADDRESS))
            ACTION_DISCONNECT -> {
                controller.disconnect()
                stopSelf()
            }
            ACTION_STOP -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        processCommands(keyQueue.clear())
        PageTurnSession.installKeyHandler(null)
        controller.close()
        scope.cancel()
        started.set(false)
        super.onDestroy()
    }

    private fun connect(address: String?) {
        if (address.isNullOrBlank()) {
            PageTurnSession.dispatch(ConnectionEvent.ConnectionFailed("missing_host"))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            PageTurnSession.setUnavailable(UnavailableReason.PERMISSION_REQUIRED)
            return
        }
        if (!controller.isBluetoothAvailable) {
            PageTurnSession.setUnavailable(UnavailableReason.PROFILE_UNAVAILABLE)
            return
        }
        if (!controller.isBluetoothEnabled) {
            PageTurnSession.setUnavailable(UnavailableReason.BLUETOOTH_OFF)
            return
        }
        if (started.compareAndSet(false, true) && !controller.start()) {
            started.set(false)
            PageTurnSession.setUnavailable(UnavailableReason.PROFILE_UNAVAILABLE)
            return
        }
        if (!controller.connect(address)) {
            PageTurnSession.dispatch(ConnectionEvent.ConnectionFailed("host_not_paired"))
        }
    }

    private fun handleHardwareButton(button: HardwareButton): Boolean {
        if (PageTurnSession.state.value !is ConnectionState.Connected) return false
        val action = PageTurnMapping.resolve(button, settings.mappingFlipped)
        val usage = PageTurnMapping.usage(action, settings.keyMode)
        processCommands(keyQueue.enqueue(usage))
        PageTurnSession.publishAction(action)
        return true
    }

    private fun processCommands(commands: List<KeyStrokeCommand>) {
        commands.forEach { command ->
            when (command) {
                is KeyStrokeCommand.Send -> controller.sendReport(command.report)
                is KeyStrokeCommand.Schedule -> handler.postDelayed(
                    { processCommands(keyQueue.onTimer()) },
                    command.delayMillis,
                )
            }
        }
    }

    private fun handleConnectionEvent(event: ConnectionEvent) {
        PageTurnSession.dispatch(event)
        val state = PageTurnSession.state.value
        if (event is ConnectionEvent.ConnectRequested) {
            handler.removeCallbacks(connectionTimeout)
            handler.postDelayed(connectionTimeout, CONNECTION_TIMEOUT_MILLIS)
        } else if (event is ConnectionEvent.HostConnected ||
            event == ConnectionEvent.HostDisconnected ||
            event is ConnectionEvent.ConnectionFailed ||
            event == ConnectionEvent.ProfileLost
        ) {
            handler.removeCallbacks(connectionTimeout)
        }
        if (state is ConnectionState.Connected) {
            scope.launch { settingsRepository.rememberHost(state.host.address, state.host.name) }
        }
        if (event == ConnectionEvent.HostDisconnected || event == ConnectionEvent.ProfileLost) {
            handler.removeCallbacksAndMessages(null)
            processCommands(keyQueue.clear())
        }
        updateNotification(state)
    }

    private fun updateNotification(state: ConnectionState) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: ConnectionState): Notification {
        val content = when (state) {
            is ConnectionState.Connected -> getString(R.string.notification_connected, state.host.name)
            is ConnectionState.Connecting -> getString(R.string.notification_connecting)
            else -> getString(R.string.notification_ready)
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PageTurnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(content)
            .setContentIntent(contentIntent)
            .setOngoing(state is ConnectionState.Connected || state is ConnectionState.Connecting)
            .setOnlyAlertOnce(true)
        if (state is ConnectionState.Connected || state is ConnectionState.Connecting) {
            builder.addAction(0, getString(R.string.btn_disconnect), disconnectIntent)
        }
        return builder.build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_CONNECT = "zone.shuzhi.volflip.action.CONNECT"
        const val ACTION_DISCONNECT = "zone.shuzhi.volflip.action.DISCONNECT"
        const val ACTION_STOP = "zone.shuzhi.volflip.action.STOP"
        const val EXTRA_HOST_ADDRESS = "host_address"

        private const val CHANNEL_ID = "page_turn_session"
        private const val NOTIFICATION_ID = 41
        private const val CONNECTION_TIMEOUT_MILLIS = 12_000L
    }
}
