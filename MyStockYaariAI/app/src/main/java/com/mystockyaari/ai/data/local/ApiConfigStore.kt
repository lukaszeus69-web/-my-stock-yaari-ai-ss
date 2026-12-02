package com.mystockyaari.ai.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.mystockyaari.ai.data.model.DataProviderType

class ApiConfigStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "secure_api_config",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (error: Exception) {
        // Never fall back to plaintext preferences for broker credentials.
        throw IllegalStateException(
            "Encrypted credential storage is unavailable; refusing to store broker credentials in plaintext.",
            error
        )
    }

    var providerType: DataProviderType
        get() = DataProviderType.entries.find { it.name == prefs.getString("provider_type", null) }
            ?: DataProviderType.YAHOO_DELAYED
        set(value) = prefs.edit().putString("provider_type", value.name).apply()

    var kotakBaseUrl: String
        get() = prefs.getString("kotak_base_url", "") ?: ""
        set(value) = prefs.edit().putString("kotak_base_url", value.trim().trimEnd('/')).apply()

    var fallbackProviderType: DataProviderType
        get() = DataProviderType.entries.find { it.name == prefs.getString("fallback_provider_type", null) }
            ?: DataProviderType.UPSTOX
        set(value) = prefs.edit().putString("fallback_provider_type", value.name).apply()

    var autoFailoverEnabled: Boolean
        get() = prefs.getBoolean("auto_failover_enabled", true)
        set(value) = prefs.edit().putBoolean("auto_failover_enabled", value).apply()

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var accessToken: String
        get() = prefs.getString("access_token", "") ?: ""
        set(value) = prefs.edit().putString("access_token", value.trim()).apply()

    var clientCode: String
        get() = prefs.getString("client_code", "") ?: ""
        set(value) = prefs.edit().putString("client_code", value.trim()).apply()

    var scanIntervalMinutes: Int
        get() = prefs.getInt("scan_interval_min", 15).coerceIn(15, 60)
        set(value) = prefs.edit().putInt("scan_interval_min", value.coerceIn(15, 60)).apply()

    var capitalInr: Double
        get() = prefs.getFloat("capital_inr", 100000f).toDouble()
        set(value) = prefs.edit().putFloat("capital_inr", value.toFloat()).apply()

    var maxRiskPct: Double
        get() = prefs.getFloat("max_risk_pct", 0.01f).toDouble()
        set(value) = prefs.edit().putFloat("max_risk_pct", value.toFloat()).apply()

    var notifyConfirmedSignals: Boolean
        get() = prefs.getBoolean("notify_signals", true)
        set(value) = prefs.edit().putBoolean("notify_signals", value).apply()

    var notifyTargetsAndSl: Boolean
        get() = prefs.getBoolean("notify_targets_sl", true)
        set(value) = prefs.edit().putBoolean("notify_targets_sl", value).apply()

    var notifyWatchlistBreakouts: Boolean
        get() = prefs.getBoolean("notify_watchlist", true)
        set(value) = prefs.edit().putBoolean("notify_watchlist", value).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean("sound_enabled", true)
        set(value) = prefs.edit().putBoolean("sound_enabled", value).apply()
}
