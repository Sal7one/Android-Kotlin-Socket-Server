package com.sal7one.serversocket.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.io.IOException

private const val STORE_NAME = "network_options"

private val Context.networkOptions by preferencesDataStore(
    name = STORE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceMigrations = { listOf(SharedPreferencesMigration(it, STORE_NAME)) }
)

/** Only the last reachable endpoint is persisted. Pairing credentials stay in memory. */
internal class EndpointStore(private val context: Context) {
    private val hostKey = stringPreferencesKey("ip_address")
    private val portKey = intPreferencesKey("port_address")

    suspend fun load(): Endpoint? {
        val stored = try {
            context.networkOptions.data.first().asMap()
        } catch (_: IOException) {
            return null
        }
        val host = stored[hostKey] as? String ?: return null
        val port = stored[portKey] as? Int ?: return null
        return Endpoint(host, port).takeIf { isValidHost(host) && port in 1..65535 }
    }

    suspend fun save(endpoint: Endpoint) {
        try {
            context.networkOptions.edit {
                it[hostKey] = endpoint.host
                it[portKey] = endpoint.port
            }
        } catch (_: IOException) {
            // A full or read-only disk shouldn't interrupt an active stream.
        }
    }
}
