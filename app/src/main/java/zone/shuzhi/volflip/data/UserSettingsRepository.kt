package zone.shuzhi.volflip.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import zone.shuzhi.volflip.core.KeyMode

private val Context.userSettingsDataStore by preferencesDataStore(name = "user_settings")

data class UserSettings(
    val mappingFlipped: Boolean = false,
    val keyMode: KeyMode = KeyMode.PAGE_KEYS,
    val hapticsEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
    val onboardingComplete: Boolean = false,
    val lastHostAddress: String? = null,
    val lastHostName: String? = null,
)

class UserSettingsRepository(private val context: Context) {
    val settings: Flow<UserSettings> = context.userSettingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(::toUserSettings)

    suspend fun setMappingFlipped(value: Boolean) = update(Keys.mappingFlipped, value)

    suspend fun setKeyMode(value: KeyMode) = update(Keys.keyMode, value.name)

    suspend fun setHapticsEnabled(value: Boolean) = update(Keys.hapticsEnabled, value)

    suspend fun setAutoReconnect(value: Boolean) = update(Keys.autoReconnect, value)

    suspend fun setOnboardingComplete(value: Boolean) = update(Keys.onboardingComplete, value)

    suspend fun rememberHost(address: String, name: String) {
        context.userSettingsDataStore.edit { preferences ->
            preferences[Keys.lastHostAddress] = address
            preferences[Keys.lastHostName] = name
        }
    }

    suspend fun forgetHost() {
        context.userSettingsDataStore.edit { preferences ->
            preferences.remove(Keys.lastHostAddress)
            preferences.remove(Keys.lastHostName)
        }
    }

    private suspend fun <T> update(key: Preferences.Key<T>, value: T) {
        context.userSettingsDataStore.edit { preferences -> preferences[key] = value }
    }

    private fun toUserSettings(preferences: Preferences): UserSettings = UserSettings(
        mappingFlipped = preferences[Keys.mappingFlipped] ?: false,
        keyMode = preferences[Keys.keyMode]
            ?.let { stored -> KeyMode.entries.firstOrNull { it.name == stored } }
            ?: KeyMode.PAGE_KEYS,
        hapticsEnabled = preferences[Keys.hapticsEnabled] ?: true,
        autoReconnect = preferences[Keys.autoReconnect] ?: true,
        onboardingComplete = preferences[Keys.onboardingComplete] ?: false,
        lastHostAddress = preferences[Keys.lastHostAddress],
        lastHostName = preferences[Keys.lastHostName],
    )

    private object Keys {
        val mappingFlipped = booleanPreferencesKey("mapping_flipped")
        val keyMode = stringPreferencesKey("key_mode")
        val hapticsEnabled = booleanPreferencesKey("haptics_enabled")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")
        val onboardingComplete = booleanPreferencesKey("onboarding_complete")
        val lastHostAddress = stringPreferencesKey("last_host_address")
        val lastHostName = stringPreferencesKey("last_host_name")
    }
}
