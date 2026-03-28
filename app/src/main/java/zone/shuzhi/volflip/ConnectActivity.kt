package zone.shuzhi.volflip

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.*
import android.os.*
import android.util.Log
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar

class ConnectActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_DEVICE_ADDRESS = "device_address"
        private const val TAG = "ConnectActivity"
        private const val SCAN_DURATION_MS = 12_000L
    }

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    private val devices = mutableListOf<BluetoothDevice>()
    private lateinit var listAdapter: ArrayAdapter<String>
    private var bleScanner: BluetoothLeScanner? = null
    private var discoveryReceiverRegistered = false
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var scanProgress: ProgressBar
    private lateinit var scanStatusText: TextView
    private lateinit var rescanBtn: Button

    // ---- BLE Scan Callback (primary discovery) ----

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = device.name ?: return
            if (devices.any { it.address == device.address }) return
            runOnUiThread {
                devices.add(device)
                listAdapter.add(name)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "BLE scan failed: errorCode=$errorCode")
        }
    }

    // ---- Classic BT Discovery Receiver (backup) ----

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_FOUND) {
                val device: BluetoothDevice =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(
                            BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    } ?: return
                val name = device.name ?: return
                if (devices.any { it.address == device.address }) return
                runOnUiThread {
                    devices.add(device)
                    listAdapter.add(name)
                }
            }
        }
    }

    // ---- Lifecycle ----

    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_connect)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        scanProgress = findViewById(R.id.scanProgress)
        scanStatusText = findViewById(R.id.scanStatusText)
        rescanBtn = findViewById(R.id.btnRescan)

        val listView = findViewById<ListView>(R.id.deviceListView)
        val emptyText = findViewById<TextView>(R.id.emptyText)
        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = listAdapter
        listView.emptyView = emptyText

        // Populate bonded devices
        bluetoothAdapter?.bondedDevices?.forEach { device ->
            devices.add(device)
            listAdapter.add("${device.name ?: device.address}  (${getString(R.string.paired)})")
        }

        // Device selection → return result to MainActivity
        listView.setOnItemClickListener { _, _, position, _ ->
            stopScanning()
            setResult(RESULT_OK, Intent().apply {
                putExtra(EXTRA_DEVICE_ADDRESS, devices[position].address)
            })
            finish()
        }

        rescanBtn.setOnClickListener { startScanning() }

        // Auto-start scanning
        startScanning()
    }

    override fun onDestroy() {
        stopScanning()
        super.onDestroy()
    }

    // ---- Scanning ----

    @SuppressLint("MissingPermission")
    private fun startScanning() {
        val adapter = bluetoothAdapter ?: return
        scanProgress.visibility = View.VISIBLE
        scanStatusText.text = getString(R.string.scanning)
        rescanBtn.isEnabled = false

        // Classic BT discovery receiver (backup)
        if (!discoveryReceiverRegistered) {
            val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(discoveryReceiver, filter)
            }
            discoveryReceiverRegistered = true
        }

        // BLE scan (primary — works even with HID profile active)
        bleScanner = adapter.bluetoothLeScanner
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        bleScanner?.startScan(null, settings, bleScanCallback)
        Log.d(TAG, "BLE scan started")

        // Classic BT discovery (backup — may fail, that's OK)
        adapter.startDiscovery()

        // Auto-stop after duration
        handler.postDelayed({ finishScanning() }, SCAN_DURATION_MS)
    }

    private fun finishScanning() {
        scanProgress.visibility = View.GONE
        scanStatusText.text = getString(R.string.scan_complete)
        rescanBtn.isEnabled = true
        stopScanning()
    }

    @SuppressLint("MissingPermission")
    private fun stopScanning() {
        handler.removeCallbacksAndMessages(null)
        try { bleScanner?.stopScan(bleScanCallback) } catch (_: Exception) { }
        bleScanner = null
        try { bluetoothAdapter?.cancelDiscovery() } catch (_: Exception) { }
        if (discoveryReceiverRegistered) {
            try { unregisterReceiver(discoveryReceiver) } catch (_: Exception) { }
            discoveryReceiverRegistered = false
        }
    }
}
