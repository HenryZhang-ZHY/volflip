package zone.shuzhi.volflip

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import zone.shuzhi.volflip.ble.BleHidPeripheral
import zone.shuzhi.volflip.data.PreferenceRepository
import zone.shuzhi.volflip.service.BleHidForegroundService

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PreferenceRepository

    private var service: BleHidForegroundService? = null
    private var bound = false

    private lateinit var statusIcon: ImageView
    private lateinit var statusText: TextView
    private lateinit var deviceNameText: TextView
    private lateinit var connectButton: MaterialButton
    private lateinit var feedbackText: TextView
    private lateinit var connectIconButton: ImageButton
    private lateinit var settingsButton: ImageButton
    private lateinit var lockButton: MaterialButton
    private lateinit var lockOverlay: FrameLayout
    private lateinit var unlockThumb: View
    private lateinit var unlockTrack: View
    private lateinit var unlockHintText: TextView
    private var isLocked = false

    private val handler = Handler(Looper.getMainLooper())
    private var feedbackRunnable: Runnable? = null
    private var autoReconnectAttempted = false

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // Screen is locked — consume back press
        }
    }

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    // ---- Connect Activity Result ----

    private val connectActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val address = result.data?.getStringExtra(ConnectActivity.EXTRA_DEVICE_ADDRESS)
                ?: return@registerForActivityResult
            if (service?.isConnected() == true) {
                service?.disconnect()
            }
            try {
                val device = bluetoothAdapter?.getRemoteDevice(address)
                    ?: return@registerForActivityResult
                service?.connect(device)
            } catch (_: Exception) {
                Toast.makeText(this, R.string.connection_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---- Service Connection ----

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as BleHidForegroundService.LocalBinder).getService()
            bound = true
            service?.stateListener = stateListener
            val state = service?.getCurrentState() ?: BleHidPeripheral.State.IDLE
            updateUI(state)

            if (state == BleHidPeripheral.State.READY && !autoReconnectAttempted
                && prefs.lastDeviceAddress != null
            ) {
                tryAutoReconnect()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    // ---- State Listener ----

    private val stateListener = object : BleHidPeripheral.StateListener {
        override fun onStateChanged(state: BleHidPeripheral.State) {
            runOnUiThread {
                updateUI(state)
                if (state == BleHidPeripheral.State.READY && !autoReconnectAttempted
                    && prefs.lastDeviceAddress != null
                ) {
                    tryAutoReconnect()
                }
            }
        }

        override fun onDeviceConnected(deviceName: String?, deviceAddress: String) {}
        override fun onDeviceDisconnected() {}
    }

    // ---- Permissions ----

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            startAndBindService()
        } else {
            Toast.makeText(this, R.string.permissions_required, Toast.LENGTH_LONG).show()
        }
    }

    // ---- Lifecycle ----

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        prefs = PreferenceRepository(this)

        statusIcon = findViewById(R.id.statusIcon)
        statusText = findViewById(R.id.statusText)
        deviceNameText = findViewById(R.id.deviceNameText)
        connectButton = findViewById(R.id.connectButton)
        feedbackText = findViewById(R.id.feedbackText)
        connectIconButton = findViewById(R.id.connectIconButton)
        settingsButton = findViewById(R.id.settingsButton)

        connectButton.setOnClickListener { handleConnectButton() }
        connectIconButton.setOnClickListener { openConnectActivity() }
        settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Lock screen setup
        lockOverlay = findViewById(R.id.lockOverlay)
        lockButton = findViewById(R.id.lockButton)
        unlockThumb = findViewById(R.id.unlockThumb)
        unlockTrack = findViewById(R.id.unlockTrack)
        unlockHintText = findViewById(R.id.unlockHintText)
        lockButton.setOnClickListener { lockScreen() }
        setupUnlockSlider()
        onBackPressedDispatcher.addCallback(this, backCallback)
        if (savedInstanceState?.getBoolean(KEY_IS_LOCKED) == true) {
            lockScreen()
        }

        checkPermissionsAndStart()
    }

    override fun onDestroy() {
        if (bound) {
            service?.stateListener = null
            unbindService(serviceConnection)
            bound = false
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_IS_LOCKED, isLocked)
    }

    // Intercept volume keys when connected
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (service?.isConnected() == true) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    service?.sendVolumeUpAction()
                    showFeedback(
                        if (!prefs.isButtonMappingFlipped) getString(R.string.feedback_next_page)
                        else getString(R.string.feedback_prev_page)
                    )
                    vibrateIfEnabled()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    service?.sendVolumeDownAction()
                    showFeedback(
                        if (!prefs.isButtonMappingFlipped) getString(R.string.feedback_prev_page)
                        else getString(R.string.feedback_next_page)
                    )
                    vibrateIfEnabled()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (service?.isConnected() == true) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    // ---- Private ----

    private fun checkPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.BLUETOOTH_CONNECT)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                != PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) startAndBindService()
        else permissionLauncher.launch(needed.toTypedArray())
    }

    private fun startAndBindService() {
        val intent = Intent(this, BleHidForegroundService::class.java)
        startForegroundService(intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    private fun handleConnectButton() {
        val svc = service ?: return
        when (svc.getCurrentState()) {
            BleHidPeripheral.State.IDLE,
            BleHidPeripheral.State.READY -> openConnectActivity()
            BleHidPeripheral.State.CONNECTING,
            BleHidPeripheral.State.CONNECTED -> svc.disconnect()
        }
    }

    private fun openConnectActivity() {
        connectActivityLauncher.launch(Intent(this, ConnectActivity::class.java))
    }

    @SuppressLint("MissingPermission")
    private fun tryAutoReconnect() {
        if (autoReconnectAttempted) return
        autoReconnectAttempted = true
        val address = prefs.lastDeviceAddress ?: return
        try {
            val device = bluetoothAdapter?.getRemoteDevice(address) ?: return
            service?.connect(device)
        } catch (_: Exception) {
            prefs.clearLastDevice()
        }
    }

    // ---- UI ----

    private fun updateUI(state: BleHidPeripheral.State) {
        when (state) {
            BleHidPeripheral.State.IDLE -> {
                statusIcon.setImageResource(R.drawable.ic_bluetooth_disabled)
                statusText.text = getString(R.string.status_disconnected)
                deviceNameText.visibility = View.GONE
                connectButton.text = getString(R.string.btn_select_device)
                connectButton.isEnabled = false
            }
            BleHidPeripheral.State.READY -> {
                statusIcon.setImageResource(R.drawable.ic_bluetooth_disabled)
                statusText.text = getString(R.string.status_ready)
                deviceNameText.visibility = View.GONE
                connectButton.text = getString(R.string.btn_select_device)
                connectButton.isEnabled = true
            }
            BleHidPeripheral.State.CONNECTING -> {
                statusIcon.setImageResource(R.drawable.ic_bluetooth_searching)
                statusText.text = getString(R.string.status_connecting)
                deviceNameText.visibility = View.GONE
                connectButton.text = getString(R.string.btn_cancel)
                connectButton.isEnabled = true
            }
            BleHidPeripheral.State.CONNECTED -> {
                statusIcon.setImageResource(R.drawable.ic_bluetooth_connected)
                statusText.text = getString(R.string.status_connected)
                deviceNameText.text = service?.getConnectedDeviceName()
                    ?: service?.getConnectedDeviceAddress() ?: ""
                deviceNameText.visibility = View.VISIBLE
                connectButton.text = getString(R.string.btn_disconnect)
                connectButton.isEnabled = true
            }
        }
    }

    private fun showFeedback(text: String) {
        feedbackText.text = text
        feedbackText.visibility = View.VISIBLE
        feedbackText.alpha = 1f
        feedbackRunnable?.let { handler.removeCallbacks(it) }
        feedbackRunnable = Runnable {
            feedbackText.animate().alpha(0f).setDuration(300).withEndAction {
                feedbackText.visibility = View.INVISIBLE
            }.start()
        }
        handler.postDelayed(feedbackRunnable!!, 500)
    }

    private fun vibrateIfEnabled() {
        if (!prefs.isVibrationEnabled) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---- Lock Screen ----

    private fun lockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        lp.screenBrightness = 0.01f
        window.attributes = lp
        // Sticky immersive — hides system bars, requires double-swipe for gestures
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        lockOverlay.visibility = View.VISIBLE
        isLocked = true
        backCallback.isEnabled = true
    }

    private fun unlockScreen() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        // Restore system bars
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
        lockOverlay.visibility = View.GONE
        isLocked = false
        backCallback.isEnabled = false
        unlockThumb.translationX = 0f
        unlockHintText.alpha = 1f
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupUnlockSlider() {
        var startRawX = 0f
        var thumbStartX = 0f

        unlockThumb.setOnTouchListener { v, event ->
            val trackWidth = unlockTrack.width.toFloat()
            val thumbWidth = v.width.toFloat()
            val maxTranslation = trackWidth - thumbWidth
            if (maxTranslation <= 0f) return@setOnTouchListener false

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    thumbStartX = v.translationX
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val newX = (thumbStartX + dx).coerceIn(0f, maxTranslation)
                    v.translationX = newX
                    unlockHintText.alpha = 1f - (newX / maxTranslation)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (v.translationX >= maxTranslation * 0.8f) {
                        unlockScreen()
                    } else {
                        v.animate().translationX(0f).setDuration(200).start()
                        unlockHintText.animate().alpha(1f).setDuration(200).start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    companion object {
        private const val KEY_IS_LOCKED = "isLocked"
    }
}
