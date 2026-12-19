package com.whitequantex.app.data.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.whitequantex.app.data.model.UserSession
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Immutable view of everything the network + repository layers need from disk.
 */
data class AppSettingsSnapshot(
    val springBaseUrl: String = AppSettingsStore.DEFAULT_SPRING_BASE_URL,
    val nodeBaseUrl: String = AppSettingsStore.DEFAULT_NODE_BASE_URL,
    val darkMode: Boolean? = null,
    val session: UserSession? = null,
    val token: String? = null,
    val isOfflineDemo: Boolean = false,
    val recentlyViewedStockSymbols: List<String> = emptyList(),
)

/**
 * Small abstraction over [AppSettingsStore] so the repository can be exercised
 * by plain JVM JUnit tests without an Android Context or DataStore instance.
 */
interface WqSettings {
    val sessionFlow: Flow<UserSession?>
    val offlineDemoFlow: Flow<Boolean>
    val recentlyViewedStockSymbolsFlow: Flow<List<String>>

    suspend fun snapshot(): AppSettingsSnapshot
    suspend fun saveSession(session: UserSession, token: String? = session.token)
    suspend fun clearSession()
    suspend fun setDarkMode(enabled: Boolean?)
    suspend fun setSpringBaseUrl(url: String)
    suspend fun setNodeBaseUrl(url: String)
    suspend fun setOfflineDemo(enabled: Boolean)
    suspend fun saveRecentlyViewedStockSymbols(symbols: List<String>)
}

private val Context.wqAppSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wq_app_settings",
)

/**
 * Persists runtime configuration and the signed-in identity.
 *
 * Mirrors the web client's `wq_user_session` localStorage entry so header
 * injection stays identical across platforms.
 */
class AppSettingsStore(
    context: Context,
    private val gson: Gson = Gson(),
) : WqSettings {

    private val dataStore = context.applicationContext.wqAppSettingsDataStore

    private val prefs: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val springBaseUrl: Flow<String> = prefs.map { p ->
        p[KEY_SPRING_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_SPRING_BASE_URL
    }

    val nodeBaseUrl: Flow<String> = prefs.map { p ->
        p[KEY_NODE_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_NODE_BASE_URL
    }

    val darkMode: Flow<Boolean?> = prefs.map { p -> p[KEY_DARK_MODE] }

    val savedSessionJson: Flow<String?> = prefs.map { p -> p[KEY_SESSION_JSON] }

    val token: Flow<String?> = prefs.map { p -> p[KEY_TOKEN] }

    override val sessionFlow: Flow<UserSession?> = savedSessionJson.map { json ->
        json?.let(::decodeSession)
    }

    override val offlineDemoFlow: Flow<Boolean> = prefs.map { p -> p[KEY_OFFLINE_DEMO] ?: false }

    val savedRecentlyViewedStockSymbolsJson: Flow<String?> = prefs.map { p -> p[KEY_RECENTLY_VIEWED_STOCKS] }

    override val recentlyViewedStockSymbolsFlow: Flow<List<String>> = savedRecentlyViewedStockSymbolsJson.map { json ->
        json?.let(::decodeStockSymbols).orEmpty()
    }

    @Volatile
    private var cachedSnapshot: AppSettingsSnapshot = AppSettingsSnapshot()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            prefs.collect { p ->
                val json = p[KEY_SESSION_JSON]
                val stocksJson = p[KEY_RECENTLY_VIEWED_STOCKS]
                cachedSnapshot = AppSettingsSnapshot(
                    springBaseUrl = p[KEY_SPRING_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_SPRING_BASE_URL,
                    nodeBaseUrl = p[KEY_NODE_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_NODE_BASE_URL,
                    darkMode = p[KEY_DARK_MODE],
                    session = json?.let(::decodeSession),
                    token = p[KEY_TOKEN],
                    isOfflineDemo = p[KEY_OFFLINE_DEMO] ?: false,
                    recentlyViewedStockSymbols = stocksJson?.let(::decodeStockSymbols).orEmpty(),
                )
            }
        }
    }

    override suspend fun snapshot(): AppSettingsSnapshot {
        return cachedSnapshot
    }

    override suspend fun saveRecentlyViewedStockSymbols(symbols: List<String>) {
        dataStore.edit { p ->
            if (symbols.isEmpty()) {
                p.remove(KEY_RECENTLY_VIEWED_STOCKS)
            } else {
                p[KEY_RECENTLY_VIEWED_STOCKS] = gson.toJson(symbols.take(8))
            }
        }
    }

    override suspend fun saveSession(session: UserSession, token: String?) {
        dataStore.edit { p ->
            p[KEY_SESSION_JSON] = gson.toJson(session)
            val effectiveToken = token ?: session.token
            if (effectiveToken.isNullOrBlank()) {
                p.remove(KEY_TOKEN)
            } else {
                p[KEY_TOKEN] = effectiveToken
            }
        }
    }

    override suspend fun clearSession() {
        dataStore.edit { p ->
            p.remove(KEY_SESSION_JSON)
            p.remove(KEY_TOKEN)
        }
    }

    override suspend fun setDarkMode(enabled: Boolean?) {
        dataStore.edit { p ->
            if (enabled == null) {
                p.remove(KEY_DARK_MODE)
            } else {
                p[KEY_DARK_MODE] = enabled
            }
        }
    }

    override suspend fun setSpringBaseUrl(url: String) {
        dataStore.edit { p ->
            if (url.isBlank()) p.remove(KEY_SPRING_BASE_URL) else p[KEY_SPRING_BASE_URL] = url.trim()
        }
    }

    override suspend fun setNodeBaseUrl(url: String) {
        dataStore.edit { p ->
            if (url.isBlank()) p.remove(KEY_NODE_BASE_URL) else p[KEY_NODE_BASE_URL] = url.trim()
        }
    }

    override suspend fun setOfflineDemo(enabled: Boolean) {
        dataStore.edit { p ->
            if ((p[KEY_OFFLINE_DEMO] ?: false) != enabled) {
                p[KEY_OFFLINE_DEMO] = enabled
            }
        }
    }

    private fun decodeSession(json: String): UserSession? =
        runCatching { gson.fromJson(json, UserSession::class.java) }.getOrNull()

    private fun decodeStockSymbols(json: String): List<String> =
        runCatching { gson.fromJson(json, Array<String>::class.java).toList() }.getOrDefault(emptyList())

    companion object {
        const val DEFAULT_SPRING_BASE_URL = "https://w3fg1q6d-8080.inc1.devtunnels.ms/api/"
        const val DEFAULT_NODE_BASE_URL = "https://w3fg1q6d-3001.inc1.devtunnels.ms/api/"

        private val KEY_SPRING_BASE_URL = stringPreferencesKey("spring_base_url")
        private val KEY_NODE_BASE_URL = stringPreferencesKey("node_base_url")
        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        private val KEY_SESSION_JSON = stringPreferencesKey("wq_user_session")
        private val KEY_TOKEN = stringPreferencesKey("wq_user_token")
        private val KEY_OFFLINE_DEMO = booleanPreferencesKey("offline_demo_mode")
        private val KEY_RECENTLY_VIEWED_STOCKS = stringPreferencesKey("recently_viewed_stock_symbols")
    }
}
