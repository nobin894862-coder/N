package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.Broker
import com.example.core.TimeframeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.signalPulsePrefs by preferencesDataStore(name = "signal_pulse_prefs")

data class SavedUserConfig(
    val broker: Broker = Broker.QUOTEX,
    val timeframe: TimeframeOption = TimeframeOption.M1,
    val bridgeUrl: String = "",
    val bridgeToken: String = "",
    val localBridgeEnabled: Boolean = false,
)

class SignalPreferences(private val context: Context) {
    private val keyBroker = stringPreferencesKey("selected_broker")
    private val keyTimeframe = stringPreferencesKey("selected_timeframe")
    private val keyBridgeUrl = stringPreferencesKey("quotex_bridge_url")
    private val keyBridgeToken = stringPreferencesKey("quotex_bridge_token")
    private val keyLocalBridgeEnabled = booleanPreferencesKey("local_bridge_enabled")

    val configFlow: Flow<SavedUserConfig> = context.signalPulsePrefs.data.map { p ->
        val broker = runCatching { Broker.valueOf(p[keyBroker] ?: Broker.QUOTEX.name) }.getOrDefault(Broker.QUOTEX)
        val tf = runCatching { TimeframeOption.valueOf(p[keyTimeframe] ?: TimeframeOption.M1.name) }.getOrDefault(TimeframeOption.M1)
        val savedToken = p[keyBridgeToken].orEmpty().ifBlank { "" }
        SavedUserConfig(
            broker = broker,
            timeframe = tf,
            bridgeUrl = p[keyBridgeUrl].orEmpty(),
            bridgeToken = savedToken,
            localBridgeEnabled = p[keyLocalBridgeEnabled] ?: false,
        )
    }

    suspend fun ensureLocalToken(): String {
        var result = ""
        context.signalPulsePrefs.edit { p ->
            val existing = p[keyBridgeToken].orEmpty()
            if (existing.isNotBlank()) {
                result = existing
            } else {
                val fresh = "sp_" + UUID.randomUUID().toString().replace("-", "").take(10)
                p[keyBridgeToken] = fresh
                result = fresh
            }
        }
        return result
    }

    suspend fun saveBroker(broker: Broker) {
        context.signalPulsePrefs.edit { it[keyBroker] = broker.name }
    }

    suspend fun saveTimeframe(tf: TimeframeOption) {
        context.signalPulsePrefs.edit { it[keyTimeframe] = tf.name }
    }

    suspend fun saveLocalBridgeEnabled(enabled: Boolean) {
        context.signalPulsePrefs.edit { it[keyLocalBridgeEnabled] = enabled }
    }

    suspend fun saveBridge(url: String, token: String) {
        context.signalPulsePrefs.edit {
            it[keyBridgeUrl] = url.trim()
            it[keyBridgeToken] = token.trim()
        }
    }
}
