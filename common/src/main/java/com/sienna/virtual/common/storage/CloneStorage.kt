package com.sienna.virtual.common.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.util.VirtualConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromString
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent storage for [CloneConfig] instances using DataStore + JSON serialization.
 *
 * Clones are stored as a single JSON map keyed by clone id. A second key tracks the
 * next virtual user id so user ids are not reused across restarts.
 */
class CloneStorage(private val context: Context) {

    private val dataStore = context.preferencesDataStore(name = VirtualConstants.PREFS_CLONES)

    private val CLONES_JSON_KEY = stringPreferencesKey("clones_json")
    private val NEXT_USER_ID_KEY = stringPreferencesKey("next_user_id")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * All persisted clones, keyed by clone id. Emits initially and on every change.
     */
    val allClones: Flow<Map<String, CloneConfig>> = dataStore.data.map { prefs ->
        val jsonString = prefs[CLONES_JSON_KEY] ?: ""
        if (jsonString.isBlank()) emptyMap()
        else {
            try {
                json.decodeFromString<Map<String, CloneConfig>>(jsonString)
            } catch (e: Exception) {
                emptyMap()
            }
        }
    }

    /**
     * Read the next virtual user id from storage.
     */
    suspend fun getNextUserId(): Int {
        return dataStore.data.first().let { prefs ->
            prefs[NEXT_USER_ID_KEY] ?: 0
        }
    }

    /**
     * Persist a clone configuration. Returns the (possibly updated) config.
     */
    suspend fun saveClone(config: CloneConfig): CloneConfig {
        dataStore.edit { prefs ->
            val map = loadMap(prefs)
            prefs[CLONES_JSON_KEY] = json.encodeToString(map + (config.id to config))
        }
        return config
    }

    /**
     * Delete a persisted clone by id. Returns true if a clone was removed.
     */
    suspend fun deleteClone(cloneId: String): Boolean {
        var removed = false
        dataStore.edit { prefs ->
            val map = loadMap(prefs)
            if (map.remove(cloneId) != null) {
                removed = true
                prefs[CLONES_JSON_KEY] = json.encodeToString(map)
            }
        }
        return removed
    }

    /**
     * Allocate and persist the next virtual user id, returning it.
     */
    suspend fun allocateUserId(): Int {
        var nextId: Int = 0
        dataStore.edit { prefs ->
            nextId = (prefs[NEXT_USER_ID_KEY] ?: 0)
            prefs[NEXT_USER_ID_KEY] = nextId + 1
        }
        return nextId
    }

    /**
     * Load all clones eagerly (blocking). Useful at engine init time.
     */
    suspend fun loadAll(): Map<String, CloneConfig> {
        return dataStore.data.first().let { prefs ->
            val jsonString = prefs[CLONES_JSON_KEY] ?: ""
            if (jsonString.isBlank()) emptyMap()
            else {
                try {
                    json.decodeFromString<Map<String, CloneConfig>>(jsonString)
                } catch (e: Exception) {
                    emptyMap()
                }
            }
        }
    }

    private fun loadMap(prefs: androidx.datastore.preferences.core.Preferences): Map<String, CloneConfig> {
        val jsonString = prefs[CLONES_JSON_KEY] ?: ""
        if (jsonString.isBlank()) return emptyMap()
        return try {
            json.decodeFromString<Map<String, CloneConfig>>(jsonString)
        } catch (e: Exception) {
            emptyMap()
        }
    }
}

/**
 * Factory for [CloneStorage]. Caches per context to avoid multiple DataStore instances.
 */
object CloneStorageFactory {
    private val cache = ConcurrentHashMap<Context, CloneStorage>()

    fun get(context: Context): CloneStorage {
        return cache.getOrPut(context) {
            CloneStorage(context.applicationContext)
        }
    }
}
