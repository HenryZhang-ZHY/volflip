package zone.shuzhi.volflip

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import zone.shuzhi.volflip.data.PreferenceRepository

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: PreferenceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = PreferenceRepository(this)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        // Button mapping
        val mappingSwitch = findViewById<MaterialSwitch>(R.id.switchButtonMapping)
        mappingSwitch.isChecked = prefs.isButtonMappingFlipped
        mappingSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.isButtonMappingFlipped = checked
        }

        // Keystroke type
        val arrowSwitch = findViewById<MaterialSwitch>(R.id.switchArrowKeys)
        arrowSwitch.isChecked = prefs.useArrowKeys
        arrowSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.useArrowKeys = checked
        }

        // Vibration
        val vibrationSwitch = findViewById<MaterialSwitch>(R.id.switchVibration)
        vibrationSwitch.isChecked = prefs.isVibrationEnabled
        vibrationSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.isVibrationEnabled = checked
        }

        // Device management
        val lastDeviceText = findViewById<TextView>(R.id.lastDeviceText)
        val forgetButton = findViewById<Button>(R.id.btnForgetDevice)
        refreshDeviceInfo(lastDeviceText, forgetButton)
        forgetButton.setOnClickListener {
            prefs.clearLastDevice()
            refreshDeviceInfo(lastDeviceText, forgetButton)
            Toast.makeText(this, R.string.device_forgotten, Toast.LENGTH_SHORT).show()
        }

        // Version
        val versionText = findViewById<TextView>(R.id.versionText)
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            versionText.text = getString(R.string.version_format, info.versionName)
        } catch (_: Exception) {
            versionText.text = getString(R.string.version_format, "1.0")
        }

        // Reset all
        val resetBtn = findViewById<Button>(R.id.btnResetAll)
        resetBtn.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.settings_reset_all)
                .setMessage(R.string.settings_reset_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    prefs.resetAll()
                    Toast.makeText(this, R.string.settings_reset_done, Toast.LENGTH_SHORT).show()
                    recreate()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun refreshDeviceInfo(textView: TextView, button: Button) {
        val address = prefs.lastDeviceAddress
        if (address != null) {
            textView.text = getString(R.string.last_device_format, prefs.lastDeviceName ?: address)
            button.isEnabled = true
        } else {
            textView.text = getString(R.string.no_paired_device)
            button.isEnabled = false
        }
    }
}
