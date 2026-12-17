package com.jiafenle.bta.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiafenle.bta.priv.PrivilegeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "bta_settings")

data class AppSettings(
    val privilegeMode: PrivilegeMode = PrivilegeMode.NONE,
    val adbHost: String = "127.0.0.1",
    val adbPort: Int = 5555,
    val cacheRoot: String = "",
    val defaultEncode: String = "COPY",
    val deleteSourceAfterExport: Boolean = false,
    val autoScan: Boolean = true,
    val lastScanAt: Long = 0,
)

class SettingsStore(private val context: Context) {

    companion object {
        private val KEY_MODE = stringPreferencesKey("privilege_mode")
        private val KEY_ADB_HOST = stringPreferencesKey("adb_host")
        private val KEY_ADB_PORT = intPreferencesKey("adb_port")
        private val KEY_CACHE_ROOT = stringPreferencesKey("cache_root")
        private val KEY_DEFAULT_ENCODE = stringPreferencesKey("default_encode")
        private val KEY_DELETE_SOURCE = booleanPreferencesKey("delete_source")
        private val KEY_AUTO_SCAN = booleanPreferencesKey("auto_scan")
        private val KEY_LAST_SCAN = longPreferencesKey("last_scan_at")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            privilegeMode = PrivilegeMode.fromName(prefs[KEY_MODE]),
            adbHost = prefs[KEY_ADB_HOST] ?: "127.0.0.1",
            adbPort = prefs[KEY_ADB_PORT] ?: 5555,
            cacheRoot = prefs[KEY_CACHE_ROOT] ?: "",
            defaultEncode = prefs[KEY_DEFAULT_ENCODE] ?: "COPY",
            deleteSourceAfterExport = prefs[KEY_DELETE_SOURCE] ?: false,
            autoScan = prefs[KEY_AUTO_SCAN] ?: true,
            lastScanAt = prefs[KEY_LAST_SCAN] ?: 0,
        )
    }

    suspend fun setPrivilegeMode(mode: PrivilegeMode) = edit { it[KEY_MODE] = mode.name }

    suspend fun setAdb(host: String, port: Int) = edit {
        it[KEY_ADB_HOST] = host
        it[KEY_ADB_PORT] = port
    }

    suspend fun setCacheRoot(path: String) = edit { it[KEY_CACHE_ROOT] = path }

    suspend fun setDefaultEncode(encode: String) = edit { it[KEY_DEFAULT_ENCODE] = encode }

    suspend fun setDeleteSource(value: Boolean) = edit { it[KEY_DELETE_SOURCE] = value }

    suspend fun setAutoScan(value: Boolean) = edit { it[KEY_AUTO_SCAN] = value }

    suspend fun setLastScan(at: Long) = edit { it[KEY_LAST_SCAN] = at }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
