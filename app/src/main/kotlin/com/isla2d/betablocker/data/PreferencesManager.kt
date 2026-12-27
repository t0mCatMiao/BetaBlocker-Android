package com.isla2d.betablocker.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "beta_blocker_prefs")

data class CensorSettings(
    val censorStyle: String = "pixelate",
    val sensitivity: Float = 50f,
    val detectionEnabled: Boolean = false,
    val censorColor: Int = 0xFF000000.toInt()
)

class PreferencesManager(context: Context) {
    companion object {
        private val CENSOR_STYLE = stringPreferencesKey("censor_style")
        private val SENSITIVITY = floatPreferencesKey("sensitivity")
        private val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        private val CENSOR_COLOR = intPreferencesKey("censor_color")
        private val DETECTION_ENABLED = booleanPreferencesKey("detection_enabled")
    }

    private val dataStore = context.dataStore

    val settingsFlow: Flow<CensorSettings> = dataStore.data.map { prefs ->
        CensorSettings(
            censorStyle = prefs[CENSOR_STYLE] ?: "pixelate",
            sensitivity = prefs[SENSITIVITY] ?: 50f,
            detectionEnabled = prefs[DETECTION_ENABLED] ?: false,
            censorColor = prefs[CENSOR_COLOR] ?: 0xFF000000.toInt()
        )
    }

    val censorStyleFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[CENSOR_STYLE] ?: "pixelate"
    }

    val sensitivityFlow: Flow<Float> = dataStore.data.map { prefs ->
        prefs[SENSITIVITY] ?: 50f
    }

    val serviceEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[SERVICE_ENABLED] ?: false
    }

    val censorColorFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[CENSOR_COLOR] ?: 0xFF000000.toInt()
    }

    suspend fun setCensorStyle(style: String) {
        dataStore.edit { prefs ->
            prefs[CENSOR_STYLE] = style
        }
    }

    suspend fun setSensitivity(value: Float) {
        dataStore.edit { prefs ->
            prefs[SENSITIVITY] = value
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[SERVICE_ENABLED] = enabled
        }
    }

    suspend fun setCensorColor(color: Int) {
        dataStore.edit { prefs ->
            prefs[CENSOR_COLOR] = color
        }
    }

    suspend fun setDetectionEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[DETECTION_ENABLED] = enabled
        }
    }
}
