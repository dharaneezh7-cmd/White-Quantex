package com.whitequantex.app.data.remote

import com.google.gson.Gson
import com.whitequantex.app.data.config.AppSettingsSnapshot
import com.whitequantex.app.data.config.AppSettingsStore
import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.UserSession
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Owns the OkHttp/Retrofit stack for both backends.
 *
 * Base URLs are runtime-configurable: whenever [WqSettings.snapshot] reports a
 * different URL, a fresh Retrofit instance is built. Timeouts are intentionally
 * short so the offline demo fallback activates quickly when local servers are
 * not running.
 */
class WqNetworkClient(
    private val settings: WqSettings,
    gson: Gson = Gson(),
) {

    @Volatile
    private var snapshot: AppSettingsSnapshot = AppSettingsSnapshot()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(WqHeaderInterceptor { snapshot })
        .build()

    private val retrofitBuilder: Retrofit.Builder = Retrofit.Builder()
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))

    @Volatile
    private var springService: WqApiService? = null

    @Volatile
    private var springBaseUrl: String? = null

    @Volatile
    private var nodeService: WqApiService? = null

    @Volatile
    private var nodeBaseUrl: String? = null

    /** Latest configuration observed from disk, useful for header injection. */
    fun currentSnapshot(): AppSettingsSnapshot = snapshot

    /** Immediately reflect a freshly saved session before the next request. */
    fun updateSession(session: UserSession?, token: String? = session?.token) {
        snapshot = snapshot.copy(session = session, token = token)
    }

    suspend fun springService(): WqApiService {
        val fresh = loadSnapshot()
        val base = normalize(fresh.springBaseUrl, AppSettingsStore.DEFAULT_SPRING_BASE_URL)
        springService?.let { cached ->
            if (springBaseUrl == base) return cached
        }
        return synchronized(this) {
            val existing = springService
            if (existing != null && springBaseUrl == base) {
                existing
            } else {
                val service = retrofitBuilder.baseUrl(base).build().create(WqApiService::class.java)
                springService = service
                springBaseUrl = base
                service
            }
        }
    }

    suspend fun nodeService(): WqApiService {
        val fresh = loadSnapshot()
        val base = normalize(fresh.nodeBaseUrl, AppSettingsStore.DEFAULT_NODE_BASE_URL)
        nodeService?.let { cached ->
            if (nodeBaseUrl == base) return cached
        }
        return synchronized(this) {
            val existing = nodeService
            if (existing != null && nodeBaseUrl == base) {
                existing
            } else {
                val service = retrofitBuilder.baseUrl(base).build().create(WqApiService::class.java)
                nodeService = service
                nodeBaseUrl = base
                service
            }
        }
    }

    @Volatile
    private var chatService: WqChatApiService? = null

    suspend fun chatService(): WqChatApiService {
        val fresh = loadSnapshot()
        val base = normalize(fresh.nodeBaseUrl, AppSettingsStore.DEFAULT_NODE_BASE_URL)
        chatService?.let { cached ->
            if (nodeBaseUrl == base) return cached
        }
        return synchronized(this) {
            val existing = chatService
            if (existing != null && nodeBaseUrl == base) {
                existing
            } else {
                val service = retrofitBuilder.baseUrl(base).build().create(WqChatApiService::class.java)
                chatService = service
                service
            }
        }
    }

    private suspend fun loadSnapshot(): AppSettingsSnapshot {
        val fresh = runCatching { settings.snapshot() }.getOrNull() ?: snapshot
        snapshot = fresh
        return fresh
    }

    private fun normalize(url: String, fallback: String): String {
        val candidate = url.trim().ifBlank { fallback }
        return if (candidate.endsWith("/")) candidate else "$candidate/"
    }

    /**
     * Header set is identical to the web `attachUserContext` interceptor in
     * `frontend/src/services/api/client.ts`.
     */
    private class WqHeaderInterceptor(
        private val snapshotProvider: () -> AppSettingsSnapshot,
    ) : Interceptor {

        override fun intercept(chain: Interceptor.Chain): Response {
            val builder = chain.request().newBuilder()
                .header("Content-Type", "application/json")

            val session = snapshotProvider().session
            if (session != null && session.userId.isNotBlank()) {
                builder.header("X-WQ-User-Id", session.userId)

                if (session.email.isNotBlank()) {
                    builder.header("X-WQ-User-Email", session.email)
                }

                val name = session.displayName
                    .takeIf { it.isNotBlank() }
                    ?: session.username.takeIf { it.isNotBlank() }
                    ?: "Verified Member"
                builder.header("X-WQ-User-Name", name)

                if (session.username.isNotBlank()) {
                    builder.header("X-WQ-User-Username", session.username)
                }

                builder.header(
                    "X-WQ-User-Role",
                    session.role.takeIf { it.isNotBlank() } ?: "FOUNDER",
                )
                builder.header(
                    "X-WQ-User-Account-Type",
                    session.accountType.takeIf { it.isNotBlank() } ?: "INDIVIDUAL",
                )
                builder.header(
                    "X-WQ-User-Verification",
                    session.verificationLevel.takeIf { it.isNotBlank() } ?: "NONE",
                )
            }

            return chain.proceed(builder.build())
        }
    }
}
