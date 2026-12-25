package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ContactCardProfile
import com.example.data.model.PosterStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nameDropDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "namedrop_prefs"
)

data class LocalNameDropSettings(
    val serviceEnabled: Boolean = false,
    val rssiThresholdDbm: Int = -55,
    val strictTopEdgeSensor: Boolean = false,
    val cachedDisplayName: String = "NameDrop User",
    val cachedPhone: String = "",
    val cachedEmail: String = "",
    val cachedSocial: String = "",
    val cachedTagline: String = "",
    val cachedShareToken: String = "ND0001",
    val cachedPosterStyle: PosterStyle = PosterStyle.AURORA
)

class LocalPrefsRepository(private val context: Context) {
    private val dataStore = context.applicationContext.nameDropDataStore

    private object Keys {
        val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        val RSSI_THRESHOLD_DBM = intPreferencesKey("rssi_threshold_dbm")
        val STRICT_TOP_EDGE_SENSOR = booleanPreferencesKey("strict_top_edge_sensor")
        val CACHED_DISPLAY_NAME = stringPreferencesKey("cached_display_name")
        val CACHED_PHONE = stringPreferencesKey("cached_phone")
        val CACHED_EMAIL = stringPreferencesKey("cached_email")
        val CACHED_SOCIAL = stringPreferencesKey("cached_social")
        val CACHED_TAGLINE = stringPreferencesKey("cached_tagline")
        val CACHED_SHARE_TOKEN = stringPreferencesKey("cached_share_token")
        val CACHED_POSTER_STYLE = stringPreferencesKey("cached_poster_style")
    }

    val settingsFlow: Flow<LocalNameDropSettings> = dataStore.data.map { prefs ->
        LocalNameDropSettings(
            serviceEnabled = prefs[Keys.SERVICE_ENABLED] ?: false,
            rssiThresholdDbm = (prefs[Keys.RSSI_THRESHOLD_DBM] ?: -55).coerceIn(-70, -30),
            strictTopEdgeSensor = prefs[Keys.STRICT_TOP_EDGE_SENSOR] ?: false,
            cachedDisplayName = prefs[Keys.CACHED_DISPLAY_NAME] ?: "NameDrop User",
            cachedPhone = prefs[Keys.CACHED_PHONE] ?: "",
            cachedEmail = prefs[Keys.CACHED_EMAIL] ?: "",
            cachedSocial = prefs[Keys.CACHED_SOCIAL] ?: "",
            cachedTagline = prefs[Keys.CACHED_TAGLINE] ?: "",
            cachedShareToken = prefs[Keys.CACHED_SHARE_TOKEN] ?: "ND0001",
            cachedPosterStyle = PosterStyle.fromRaw(prefs[Keys.CACHED_POSTER_STYLE])
        )
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SERVICE_ENABLED] = enabled }
    }

    suspend fun setRssiThreshold(dbm: Int) {
        dataStore.edit { it[Keys.RSSI_THRESHOLD_DBM] = dbm.coerceIn(-70, -30) }
    }

    suspend fun setStrictTopEdgeSensor(strict: Boolean) {
        dataStore.edit { it[Keys.STRICT_TOP_EDGE_SENSOR] = strict }
    }

    suspend fun cacheCardSummary(profile: ContactCardProfile) {
        dataStore.edit { prefs ->
            prefs[Keys.CACHED_DISPLAY_NAME] = profile.displayName.ifBlank { "NameDrop User" }
            prefs[Keys.CACHED_PHONE] = profile.phoneNumber
            prefs[Keys.CACHED_EMAIL] = profile.email
            prefs[Keys.CACHED_SOCIAL] = profile.socialHandle
            prefs[Keys.CACHED_TAGLINE] = profile.tagline
            prefs[Keys.CACHED_SHARE_TOKEN] = profile.shareToken.ifBlank { "ND0001" }
            prefs[Keys.CACHED_POSTER_STYLE] = profile.posterEnum.name
        }
    }
}
