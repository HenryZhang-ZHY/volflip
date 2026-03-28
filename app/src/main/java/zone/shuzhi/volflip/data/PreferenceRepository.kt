package zone.shuzhi.volflip.data

import android.content.Context
import android.content.SharedPreferences

class PreferenceRepository(context: Context) {

    companion object {
        private const val PREF_NAME = "ble_hid_pager_prefs"
        private const val KEY_BUTTON_MAPPING_FLIPPED = "button_mapping_flipped"
        private const val KEY_USE_ARROW_KEYS = "use_arrow_keys"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_LAST_DEVICE_ADDRESS = "last_device_address"
        private const val KEY_LAST_DEVICE_NAME = "last_device_name"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var isButtonMappingFlipped: Boolean
        get() = prefs.getBoolean(KEY_BUTTON_MAPPING_FLIPPED, false)
        set(value) = prefs.edit().putBoolean(KEY_BUTTON_MAPPING_FLIPPED, value).apply()

    var useArrowKeys: Boolean
        get() = prefs.getBoolean(KEY_USE_ARROW_KEYS, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_ARROW_KEYS, value).apply()

    var isVibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, value).apply()

    var lastDeviceAddress: String?
        get() = prefs.getString(KEY_LAST_DEVICE_ADDRESS, null)
        set(value) = prefs.edit().putString(KEY_LAST_DEVICE_ADDRESS, value).apply()

    var lastDeviceName: String?
        get() = prefs.getString(KEY_LAST_DEVICE_NAME, null)
        set(value) = prefs.edit().putString(KEY_LAST_DEVICE_NAME, value).apply()

    fun clearLastDevice() {
        prefs.edit()
            .remove(KEY_LAST_DEVICE_ADDRESS)
            .remove(KEY_LAST_DEVICE_NAME)
            .apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }
}
