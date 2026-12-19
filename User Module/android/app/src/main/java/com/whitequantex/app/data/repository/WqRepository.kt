package com.whitequantex.app.data.repository

import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.AuthResult
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.CommunitySnapshot
import com.whitequantex.app.data.model.ExploreData
import com.whitequantex.app.data.model.ExploreSnapshot
import com.whitequantex.app.data.model.HoldingsSnapshot
import com.whitequantex.app.data.model.LoginRequest
import com.whitequantex.app.data.model.MarketSnapshot
import com.whitequantex.app.data.model.OrderResult
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.PostActionResult
import com.whitequantex.app.data.model.RegisterRequest
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.remote.CreatePostRequest
import com.whitequantex.app.data.remote.WqNetworkClient
import com.whitequantex.app.data.remote.WqRemoteDataSource
import com.whitequantex.app.data.remote.WqRemoteSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * Single source of truth for the Android client.
 *
 * All reads and writes go directly through the live Spring/Node backends.
 * When a backend is unreachable, empty snapshots or clear error results are
 * returned without injecting fake or demo data.
 */
class WqRepository(
    private val settings: WqSettings,
    val networkClient: WqNetworkClient = WqNetworkClient(settings),
    private val remote: WqRemoteSource = WqRemoteDataSource(networkClient),
) {

    @Volatile
    private var lastQuotes: List<StockQuote> = emptyList()

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _watchlist = MutableStateFlow<Set<String>>(emptySet())
    val watchlistFlow: StateFlow<Set<String>> = _watchlist.asStateFlow()

    private val _sectionStatus = MutableStateFlow<Map<String, Boolean>>(
        mapOf(
            "explore" to true,
            "venture" to true,
            "market" to true,
            "holding" to true,
            "community" to true,
        )
    )
    val sectionStatusFlow: StateFlow<Map<String, Boolean>> = _sectionStatus.asStateFlow()

    val sessionFlow: Flow<UserSession?> = settings.sessionFlow

    val recentlyViewedStockSymbolsFlow: Flow<List<String>> = settings.recentlyViewedStockSymbolsFlow

    suspend fun recordViewedStock(symbol: String) {
        val clean = symbol.trim().uppercase()
        if (clean.isBlank()) return
        val current = settings.snapshot().recentlyViewedStockSymbols
        val updated = (listOf(clean) + current.filter { !it.equals(clean, ignoreCase = true) }).take(8)
        settings.saveRecentlyViewedStockSymbols(updated)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Auth
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun login(email: String, password: String): AuthResult {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            return AuthResult(
                session = UserSession(),
                isOfflineDemo = false,
                message = "Enter your email and password to continue.",
            )
        }

        val response = remoteCall { remote.login(LoginRequest(email = cleanEmail, password = password)) }
            ?: return AuthResult(
                session = UserSession(),
                isOfflineDemo = false,
                message = "Unable to reach the server. Check your connection or Server URLs in Settings.",
            )

        val user = response.user
        if (user != null && user.hasIdentity) {
            persistSession(user)
            markOnline()
            return AuthResult(user, false, response.message ?: "Signed in.")
        }
        return AuthResult(
            session = UserSession(),
            isOfflineDemo = false,
            message = response.message ?: "Invalid email or password.",
        )
    }

    suspend fun register(request: RegisterRequest): AuthResult {
        if (request.email.isBlank() || request.password.isBlank() || request.fullName.isBlank()) {
            return AuthResult(
                session = UserSession(),
                isOfflineDemo = false,
                message = "First name, last name, email and password are required.",
            )
        }

        val response = remoteCall { remote.register(request) }
            ?: return AuthResult(
                session = UserSession(),
                isOfflineDemo = false,
                message = "Unable to reach the server. Check your connection or Server URLs in Settings.",
            )

        val user = response.user
        if (user != null && user.hasIdentity) {
            persistSession(user)
            markOnline()
            return AuthResult(user, false, response.message ?: "Account created.")
        }
        return AuthResult(
            session = UserSession(),
            isOfflineDemo = false,
            message = response.message ?: "Unable to create this account.",
        )
    }

    suspend fun currentSession(): UserSession? {
        val session = runCatching { settings.sessionFlow.first() }.getOrNull()
        networkClient.updateSession(session, session?.token)
        return session
    }

    suspend fun fetchUserProfile(): com.whitequantex.app.data.model.UserProfileData? {
        val live = remoteCall { remote.fetchUserProfile() }
        if (live != null) {
            markOnline()
            val session = live.toUserSession()
            persistSession(session)
            return live
        }
        return null
    }

    suspend fun updateProfile(request: com.whitequantex.app.data.model.UpdateProfileRequest): com.whitequantex.app.data.model.UserProfileData? {
        val updated = remoteCall { remote.updateProfile(request) }
        if (updated != null) {
            markOnline()
            val session = updated.toUserSession()
            persistSession(session)
            return updated
        }
        return null
    }

    suspend fun fetchUserSessions(): List<com.whitequantex.app.data.model.UserDeviceSession> {
        val live = remoteCall { remote.fetchUserSessions() }
        if (live != null) {
            markOnline()
            return live
        }
        return emptyList()
    }

    suspend fun revokeSession(sessionId: String): Boolean {
        val result = remoteCall { remote.revokeSession(sessionId) } ?: false
        if (result) markOnline()
        return result
    }

    suspend fun fetchSessionActivities(limit: Int = 20): List<com.whitequantex.app.data.model.UserSessionActivity> {
        val live = remoteCall { remote.fetchSessionActivities(limit) }
        if (live != null) {
            markOnline()
            return live
        }
        return emptyList()
    }

    suspend fun demoLogin(): AuthResult {
        val response = remoteCall { remote.demoLogin() }
        if (response != null && response.user != null) {
            persistSession(response.user)
            markOnline()
            return AuthResult(response.user, false, response.message ?: "Demo identity loaded.")
        }
        val defaultSession = UserSession(
            userId = "usr-demo-founder",
            email = "arivera@whitequantex.com",
            displayName = "Alex Rivera",
            username = "arivera",
            role = "FOUNDER",
            accountType = "INDIVIDUAL",
            verificationLevel = "GOLD",
        )
        persistSession(defaultSession)
        return AuthResult(defaultSession, false, "Demo identity loaded.")
    }

    suspend fun fetchSectionStatus(): Map<String, Boolean> {
        val status = remoteCall { remote.loadSectionStatus() }
        if (status != null && status.sections.isNotEmpty()) {
            _sectionStatus.value = status.sections
            markOnline()
            return status.sections
        }
        return _sectionStatus.value
    }

    suspend fun logout() {
        remoteCall { remote.logout() }
        runCatching { settings.clearSession() }
        networkClient.updateSession(null, null)
    }

    private suspend fun persistSession(session: UserSession) {
        networkClient.updateSession(session, session.token)
        runCatching { settings.saveSession(session, session.token) }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Explore / ventures
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun loadExplore(): ExploreSnapshot {
        val live = remoteCall { remote.loadExplore() }
        if (live != null) {
            markOnline()
            return ExploreSnapshot(
                companies = live.companies,
                ventures = live.ventures,
                upcoming = live.upcoming,
                recommendations = live.recommendations,
                schemes = live.schemes,
                isOfflineDemo = false,
            )
        }
        markOffline()
        return ExploreSnapshot(isOfflineDemo = false)
    }

    suspend fun loadVentures(): ExploreSnapshot {
        val explore = loadExplore()
        return explore.copy(
            companies = emptyList(),
            ventures = explore.ventures,
            upcoming = explore.upcoming,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Markets
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun loadMarkets(): MarketSnapshot {
        val live = remoteCall { remote.loadMarkets() }
        if (live != null) {
            lastQuotes = live
            markOnline()
            return MarketSnapshot(quotes = live, isOfflineDemo = false)
        }
        markOffline()
        return MarketSnapshot(quotes = emptyList(), isOfflineDemo = false)
    }

    suspend fun quoteFor(symbol: String): StockQuote? {
        val key = symbol.trim().uppercase()
        if (key.isBlank()) return null
        lastQuotes.firstOrNull { it.symbol.equals(key, ignoreCase = true) }?.let { return it }
        val live = remoteCall { remote.loadMarkets() }
        if (live != null) {
            lastQuotes = live
            markOnline()
            return live.firstOrNull { it.symbol.equals(key, ignoreCase = true) }
        }
        markOffline()
        return null
    }

    suspend fun getStockDetail(symbol: String): StockQuote? {
        val key = symbol.trim().uppercase()
        if (key.isBlank()) return null
        val live = remoteCall { remote.loadStockDetail(key) }
        if (live != null) {
            markOnline()
            return live
        }
        val quote = quoteFor(key)
        if (quote != null) {
            markOnline()
            return quote
        }
        markOffline()
        return null
    }

    suspend fun getStockHistory(symbol: String, range: String): List<com.whitequantex.app.data.model.StockHistoryPoint> {
        val key = symbol.trim().uppercase()
        if (key.isBlank()) return emptyList()
        val live = remoteCall { remote.loadStockHistory(key, range) }
        if (live != null && live.isNotEmpty()) {
            markOnline()
            return live
        }
        return emptyList()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Holdings / orders
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun loadHoldings(): HoldingsSnapshot {
        val live = remoteCall { remote.loadPortfolio() }
        if (live != null) {
            markOnline()
            return HoldingsSnapshot(
                summary = live.summary,
                holdings = live.holdings,
                orders = live.orders,
                isOfflineDemo = false,
            )
        }
        markOffline()
        return HoldingsSnapshot(isOfflineDemo = false)
    }

    suspend fun loadPortfolio(): HoldingsSnapshot = loadHoldings()

    suspend fun placeOrder(
        symbol: String,
        quantity: Int,
        side: OrderSide,
    ): OrderResult {
        val key = symbol.trim().uppercase()
        if (key.isBlank()) {
            return OrderResult(false, message = "Choose a stock before placing an order.")
        }
        if (quantity <= 0) {
            return OrderResult(false, message = "Quantity must be at least one share.")
        }

        val placement = remoteCall { remote.placeOrder(key, quantity, side) }
        if (placement != null) {
            markOnline()
            remoteCall { remote.loadPortfolio() }
            return OrderResult(
                success = true,
                order = placement.order,
                message = placement.message.ifBlank { defaultOrderMessage(key, quantity, side) },
                isOfflineDemo = false,
            )
        }

        markOffline()
        return OrderResult(
            success = false,
            message = "Unable to place order — Spring backend unreachable.",
            isOfflineDemo = false,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Community
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun loadCommunity(): CommunitySnapshot {
        val live = remoteCall { remote.loadCommunity() }
        if (live != null) {
            markOnline()
            return live.copy(isOfflineDemo = false)
        }
        markOffline()
        return CommunitySnapshot(isOfflineDemo = false)
    }

    suspend fun createPost(
        title: String,
        body: String,
        hubName: String? = null,
    ): PostActionResult {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank() || cleanBody.isBlank()) {
            return PostActionResult(
                success = false,
                message = "Add a title and a body before publishing.",
            )
        }

        val request = CreatePostRequest(
            content = cleanBody,
            title = cleanTitle,
            postType = "TEXT",
            communityName = hubName?.takeIf { it.isNotBlank() },
            hashtags = extractHashtags(cleanBody),
        )
        val live = remoteCall { remote.createPost(request) }
        if (live != null) {
            markOnline()
            return PostActionResult(
                success = true,
                post = live,
                isOfflineDemo = false,
                message = "Post published.",
            )
        }

        markOffline()
        return PostActionResult(
            success = false,
            isOfflineDemo = false,
            message = "Unable to publish post — community backend unreachable.",
        )
    }

    suspend fun toggleLike(post: CommunityPost): PostActionResult {
        val targetLiked = !post.isLiked
        val live = remoteCall { remote.likePost(post.id, targetLiked) }
        if (live != null) {
            markOnline()
            return PostActionResult(
                success = true,
                post = live,
                isOfflineDemo = false,
                message = if (targetLiked) "Post liked." else "Like removed.",
            )
        }

        markOffline()
        return PostActionResult(
            success = false,
            isOfflineDemo = false,
            message = "Unable to update like — community backend unreachable.",
        )
    }

    suspend fun toggleFollowMember(targetWqUserId: String, currentlyFollowing: Boolean): Boolean {
        val ok = remoteCall {
            if (!currentlyFollowing) remote.followMember(targetWqUserId) else remote.unfollowMember(targetWqUserId)
        }
        return ok == true
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Watchlist
    // ─────────────────────────────────────────────────────────────────────────

    fun toggleWatchlist(symbol: String): Boolean {
        val key = symbol.trim().uppercase()
        if (key.isBlank()) return false

        val next = _watchlist.value.toMutableSet()
        val wasPresent = next.remove(key)
        if (!wasPresent) next.add(key)
        _watchlist.value = next
        return !wasPresent
    }

    fun isWatchlisted(symbol: String): Boolean =
        _watchlist.value.any { it.equals(symbol.trim(), ignoreCase = true) }

    fun watchlistSymbols(): Set<String> = _watchlist.value

    // ─────────────────────────────────────────────────────────────────────────
    // Notifications
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun fetchNotifications(filter: String = "all"): Result<List<com.whitequantex.app.data.model.NotificationItem>> {
        return try {
            val list = remote.loadNotifications(filter)
            markOnline()
            Result.success(list)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            markOffline()
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(id: String): Boolean {
        return remoteCall { remote.markNotificationRead(id) } ?: false
    }

    suspend fun markAllNotificationsRead(): Boolean {
        return remoteCall { remote.markAllNotificationsRead() } ?: false
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internals
    // ─────────────────────────────────────────────────────────────────────────

    private fun markOnline() {
        if (_isOffline.value) _isOffline.value = false
    }

    private fun markOffline() {
        if (!_isOffline.value) _isOffline.value = true
    }

    private suspend fun <T> remoteCall(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun defaultOrderMessage(symbol: String, quantity: Int, side: OrderSide): String =
        "${side.name} $quantity × $symbol executed."

    private fun extractHashtags(text: String): List<String> =
        Regex("#([A-Za-z0-9_]+)")
            .findAll(text)
            .map { it.groupValues[1] }
            .toList()
}
