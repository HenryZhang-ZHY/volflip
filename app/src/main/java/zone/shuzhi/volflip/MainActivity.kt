package zone.shuzhi.volflip

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import zone.shuzhi.volflip.core.ConnectionState
import zone.shuzhi.volflip.core.HardwareButton
import zone.shuzhi.volflip.core.HostDevice
import zone.shuzhi.volflip.data.UserSettingsRepository
import zone.shuzhi.volflip.service.PageTurnService
import zone.shuzhi.volflip.session.PageTurnSession
import zone.shuzhi.volflip.ui.VolflipApp
import zone.shuzhi.volflip.ui.theme.VolflipTheme

class MainActivity : ComponentActivity() {
    private lateinit var settingsRepository: UserSettingsRepository
    private var afterBluetoothPermissionGranted: (() -> Unit)? = null
    private var afterNotificationPermission: (() -> Unit)? = null
    private var afterBluetoothEnabled: (() -> Unit)? = null
    private var reconnectAttempted = false

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        getSystemService(BluetoothManager::class.java)?.adapter
    }

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val action = afterBluetoothPermissionGranted
        afterBluetoothPermissionGranted = null
        if (grants.values.all { it }) {
            action?.invoke()
        } else {
            PageTurnSession.setUnavailable(zone.shuzhi.volflip.core.UnavailableReason.PERMISSION_REQUIRED)
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        val action = afterNotificationPermission
        afterNotificationPermission = null
        action?.invoke()
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val action = afterBluetoothEnabled
        afterBluetoothEnabled = null
        if (bluetoothAdapter?.isEnabled == true) action?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settingsRepository = UserSettingsRepository(applicationContext)
        collectPageTurnHaptics()

        setContent {
            VolflipTheme {
                VolflipApp(
                    settingsRepository = settingsRepository,
                    sessionState = PageTurnSession.state,
                    pageActions = PageTurnSession.actions,
                    onRequestHosts = { continuation ->
                        withBluetoothReady { continuation(pairedHosts()) }
                    },
                    onOpenBluetoothSettings = {
                        startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    },
                    onConnect = ::connect,
                    onDisconnect = ::disconnect,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onFocusModeChanged = ::setFocusMode,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        maybeAutoReconnect()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val button = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> HardwareButton.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> HardwareButton.VOLUME_DOWN
            else -> return super.onKeyDown(keyCode, event)
        }
        if (event.repeatCount == 0 && PageTurnSession.turnPage(button)) return true
        return if (PageTurnSession.state.value is ConnectionState.Connected) true
        else super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val isVolumeKey = keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        return if (isVolumeKey && PageTurnSession.state.value is ConnectionState.Connected) true
        else super.onKeyUp(keyCode, event)
    }

    private fun connect(host: HostDevice) = withBluetoothReady {
        ContextCompat.startForegroundService(
            this,
            Intent(this, PageTurnService::class.java)
                .setAction(PageTurnService.ACTION_CONNECT)
                .putExtra(PageTurnService.EXTRA_HOST_ADDRESS, host.address),
        )
    }

    private fun disconnect() {
        startService(
            Intent(this, PageTurnService::class.java)
                .setAction(PageTurnService.ACTION_DISCONNECT),
        )
    }

    private fun withBluetoothReady(action: () -> Unit) {
        val missing = bluetoothPermissions().filter { permission ->
            ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            afterBluetoothPermissionGranted = { withBluetoothReady(action) }
            bluetoothPermissionLauncher.launch(missing.toTypedArray())
            return
        }
        if (bluetoothAdapter?.isEnabled != true) {
            afterBluetoothEnabled = action
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            return
        }
        withOptionalNotificationPermission(action)
    }

    @Suppress("MissingPermission")
    private fun pairedHosts(): List<HostDevice> = bluetoothAdapter?.bondedDevices
        .orEmpty()
        .map { device ->
            HostDevice(
                address = device.address,
                name = device.name?.takeIf(String::isNotBlank) ?: getString(R.string.unnamed_device),
            )
        }
        .sortedBy { it.name.lowercase() }

    private fun bluetoothPermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun withOptionalNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            afterNotificationPermission = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    private fun maybeAutoReconnect() {
        if (reconnectAttempted) return
        lifecycleScope.launch {
            val settings = settingsRepository.settings.first()
            if (!settings.onboardingComplete) return@launch
            reconnectAttempted = true
            val address = settings.lastHostAddress ?: return@launch
            if (!settings.autoReconnect || bluetoothAdapter?.isEnabled != true) return@launch
            if (bluetoothPermissions().any {
                    ContextCompat.checkSelfPermission(this@MainActivity, it) !=
                        PackageManager.PERMISSION_GRANTED
                }
            ) return@launch
            connect(HostDevice(address, settings.lastHostName ?: getString(R.string.unnamed_device)))
        }
    }

    private fun collectPageTurnHaptics() {
        lifecycleScope.launch {
            PageTurnSession.actions.collect {
                if (settingsRepository.settings.first().hapticsEnabled) {
                    window.decorView.performHapticFeedback(
                        android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                    )
                }
            }
        }
    }

    private fun setFocusMode(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = 0.02f }
            WindowCompat.getInsetsController(window, window.decorView).hide(
                androidx.core.view.WindowInsetsCompat.Type.systemBars(),
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            WindowCompat.getInsetsController(window, window.decorView).show(
                androidx.core.view.WindowInsetsCompat.Type.systemBars(),
            )
        }
    }
}
