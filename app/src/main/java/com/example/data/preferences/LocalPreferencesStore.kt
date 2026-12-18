package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.astrixDataStore: DataStore<Preferences> by preferencesDataStore(name = "astrix_prefs")

class LocalPreferencesStore(private val context: Context) {
    private val darkThemeKey = booleanPreferencesKey("dark_theme")

    val isDarkTheme: Flow<Boolean> = context.astrixDataStore.data.map { prefs ->
        prefs[darkThemeKey] ?: true
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.astrixDataStore.edit { prefs ->
            prefs[darkThemeKey] = isDark
        }
    }

    // Stores optional per-custom-endpoint bearer tokens strictly locally on device (never uploaded to Firestore)
    suspend fun saveCustomEndpointToken(modelId: String, token: String) {
        val key = stringPreferencesKey("endpoint_token_$modelId")
        context.astrixDataStore.edit { prefs ->
            if (token.isBlank()) prefs.remove(key) else prefs[key] = token.trim()
        }
    }

    suspend fun getCustomEndpointToken(modelId: String): String? {
        val key = stringPreferencesKey("endpoint_token_$modelId")
        return context.astrixDataStore.data.map { it[key] }.first()
    }

    // Stores webhook HMAC-SHA256 signing secrets locally on device (Firestore persists only secretHash + secretPrefix)
    suspend fun saveWebhookSecret(webhookId: String, secret: String) {
        val key = stringPreferencesKey("webhook_secret_$webhookId")
        context.astrixDataStore.edit { prefs ->
            if (secret.isBlank()) prefs.remove(key) else prefs[key] = secret.trim()
        }
    }

    suspend fun getWebhookSecret(webhookId: String): String? {
        val key = stringPreferencesKey("webhook_secret_$webhookId")
        return context.astrixDataStore.data.map { it[key] }.first()
    }

    suspend fun deleteWebhookSecret(webhookId: String) {
        val key = stringPreferencesKey("webhook_secret_$webhookId")
        context.astrixDataStore.edit { prefs ->
            prefs.remove(key)
        }
    }

    suspend fun getLastAlertedThreshold(userId: String): Long {
        val key = longPreferencesKey("last_alert_threshold_$userId")
        return context.astrixDataStore.data.map { it[key] ?: -1L }.first()
    }

    suspend fun setLastAlertedThreshold(userId: String, threshold: Long) {
        val key = longPreferencesKey("last_alert_threshold_$userId")
        context.astrixDataStore.edit { prefs ->
            if (threshold < 0L) prefs.remove(key) else prefs[key] = threshold
        }
    }
}
