package com.cybercity.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cybercity.app.model.SaveSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.cyberDataStore by preferencesDataStore(name = "cybercity_save_store")

class SaveStateManager(private val context: Context) {

    private val saveKey = stringPreferencesKey("cybercity_save_v1")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun loadSnapshot(): SaveSnapshot {
        return try {
            val prefs = context.cyberDataStore.data.first()
            val raw = prefs[saveKey] ?: return SaveSnapshot()
            json.decodeFromString<SaveSnapshot>(raw)
        } catch (_: Exception) {
            SaveSnapshot()
        }
    }

    suspend fun saveSnapshot(snapshot: SaveSnapshot) {
        try {
            val encoded = json.encodeToString(snapshot)
            context.cyberDataStore.edit { prefs ->
                prefs[saveKey] = encoded
            }
        } catch (_: Exception) {
            // Keep game responsive if storage write is interrupted
        }
    }
}
