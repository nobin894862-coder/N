package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.Broker
import com.example.core.TimeframeOption
import com.example.overlay.ChartRoiBounds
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
    val accountBalance: Double = 100.0,
    val riskPct: Double = 2.0,
    val minPayoutPct: Int = 80,
    val cooldownUntilMs: Long = 0L,
    val chartRoi: ChartRoiBounds = ChartRoiBounds.PHONE_DEFAULT,
)

class SignalPreferences(private val context: Context) {
    private val keyBroker = stringPreferencesKey("selected_broker")
    private val keyTimeframe = stringPreferencesKey("selected_timeframe")
    private val keyBridgeUrl = stringPreferencesKey("quotex_bridge_url")
    private val keyBridgeToken = stringPreferencesKey("quotex_bridge_token")
    private val keyLocalBridgeEnabled = booleanPreferencesKey("local_bridge_enabled")
    private val keyAccountBalance = doublePreferencesKey("account_balance")
    private val keyRiskPct = doublePreferencesKey("risk_pct")
    private val keyMinPayoutPct = intPreferencesKey("min_payout_pct")
    private val keyCooldownUntilMs = longPreferencesKey("cooldown_until_ms")
    private val keyRoiLeft = floatPreferencesKey("chart_roi_left")
    private val keyRoiTop = floatPreferencesKey("chart_roi_top")
    private val keyRoiRight = floatPreferencesKey("chart_roi_right")
    private val keyRoiBottom = floatPreferencesKey("chart_roi_bottom")

    val configFlow: Flow<SavedUserConfig> = context.signalPulsePrefs.data.map { p ->
        val broker = runCatching { Broker.valueOf(p[keyBroker] ?: Broker.QUOTEX.name) }.getOrDefault(Broker.QUOTEX)
        val tf = runCatching { TimeframeOption.valueOf(p[keyTimeframe] ?: TimeframeOption.M1.name) }.getOrDefault(TimeframeOption.M1)
        val savedToken = p[keyBridgeToken].orEmpty().ifBlank { "" }
        val roi = ChartRoiBounds(
            left = p[keyRoiLeft] ?: ChartRoiBounds.DEFAULT_LEFT,
            top = p[keyRoiTop] ?: ChartRoiBounds.DEFAULT_TOP,
            right = p[keyRoiRight] ?: ChartRoiBounds.DEFAULT_RIGHT,
            bottom = p[keyRoiBottom] ?: ChartRoiBounds.DEFAULT_BOTTOM,
        ).clamped()
        SavedUserConfig(
            broker = broker,
            timeframe = tf,
            bridgeUrl = p[keyBridgeUrl].orEmpty(),
            bridgeToken = savedToken,
            localBridgeEnabled = p[keyLocalBridgeEnabled] ?: false,
            accountBalance = (p[keyAccountBalance] ?: 100.0).coerceAtLeast(1.0),
            riskPct = (p[keyRiskPct] ?: 2.0).coerceIn(0.5, 5.0),
            minPayoutPct = (p[keyMinPayoutPct] ?: 80).coerceIn(60, 95),
            cooldownUntilMs = p[keyCooldownUntilMs] ?: 0L,
            chartRoi = roi,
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

    suspend fun saveRiskProfile(balance: Double, riskPct: Double, minPayoutPct: Int) {
        context.signalPulsePrefs.edit {
            it[keyAccountBalance] = balance.coerceAtLeast(1.0)
            it[keyRiskPct] = riskPct.coerceIn(0.5, 5.0)
            it[keyMinPayoutPct] = minPayoutPct.coerceIn(60, 95)
        }
    }

    suspend fun saveCooldownUntil(epochMs: Long) {
        context.signalPulsePrefs.edit {
            it[keyCooldownUntilMs] = epochMs
        }
    }

    suspend fun saveChartRoi(bounds: ChartRoiBounds) {
        val safe = bounds.clamped()
        context.signalPulsePrefs.edit {
            it[keyRoiLeft] = safe.left
            it[keyRoiTop] = safe.top
            it[keyRoiRight] = safe.right
            it[keyRoiBottom] = safe.bottom
        }
    }
}
