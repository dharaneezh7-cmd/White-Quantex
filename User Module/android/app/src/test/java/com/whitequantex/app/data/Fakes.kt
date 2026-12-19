package com.whitequantex.app.data

import com.whitequantex.app.data.config.AppSettingsSnapshot
import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.AuthResponse
import com.whitequantex.app.data.model.CommunityHub
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.CommunitySnapshot
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.ExploreData
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.LoginRequest
import com.whitequantex.app.data.model.MutualScheme
import com.whitequantex.app.data.model.NetworkMember
import com.whitequantex.app.data.model.NotificationActor
import com.whitequantex.app.data.model.NotificationItem
import com.whitequantex.app.data.model.OrderItem
import com.whitequantex.app.data.model.OrderPlacement
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.PortfolioData
import com.whitequantex.app.data.model.PortfolioMath
import com.whitequantex.app.data.model.RegisterRequest
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.data.model.UpcomingCompany
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserDeviceSession
import com.whitequantex.app.data.model.UserProfileData
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.model.UserSessionActivity
import com.whitequantex.app.data.model.WqRecommendation
import com.whitequantex.app.data.remote.CreatePostRequest
import com.whitequantex.app.data.remote.SectionStatusData
import com.whitequantex.app.data.remote.WqRemoteSource
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [WqSettings] so JVM tests need neither Android nor DataStore. */
class FakeWqSettings(
    initialSpringBaseUrl: String = "http://127.0.0.1:1/api/",
    initialNodeBaseUrl: String = "http://127.0.0.1:1/api/",
    offlineDemo: Boolean = false,
) : WqSettings {

    var springBaseUrl: String = initialSpringBaseUrl
    var nodeBaseUrl: String = initialNodeBaseUrl
    var darkMode: Boolean? = null

    private val sessionState = MutableStateFlow<UserSession?>(null)
    private val offlineState = MutableStateFlow(offlineDemo)
    private val recentlyViewedStockSymbolsState = MutableStateFlow<List<String>>(emptyList())

    var savedToken: String? = null
        private set

    val currentSession: UserSession?
        get() = sessionState.value

    override val sessionFlow: Flow<UserSession?> = sessionState
    override val offlineDemoFlow: MutableStateFlow<Boolean> = offlineState
    override val recentlyViewedStockSymbolsFlow: Flow<List<String>> = recentlyViewedStockSymbolsState

    override suspend fun snapshot(): AppSettingsSnapshot = AppSettingsSnapshot(
        springBaseUrl = springBaseUrl,
        nodeBaseUrl = nodeBaseUrl,
        darkMode = darkMode,
        session = sessionState.value,
        token = savedToken,
        isOfflineDemo = offlineState.value,
        recentlyViewedStockSymbols = recentlyViewedStockSymbolsState.value,
    )

    override suspend fun saveSession(session: UserSession, token: String?) {
        sessionState.value = session
        savedToken = token ?: session.token
    }

    override suspend fun saveRecentlyViewedStockSymbols(symbols: List<String>) {
        recentlyViewedStockSymbolsState.value = symbols.take(8)
    }

    override suspend fun clearSession() {
        sessionState.value = null
        savedToken = null
    }

    override suspend fun setDarkMode(enabled: Boolean?) {
        darkMode = enabled
    }

    override suspend fun setSpringBaseUrl(url: String) {
        springBaseUrl = url
    }

    override suspend fun setNodeBaseUrl(url: String) {
        nodeBaseUrl = url
    }

    override suspend fun setOfflineDemo(enabled: Boolean) {
        offlineState.value = enabled
    }
}

/**
 * Deterministic remote stand-in. Toggle [online] to simulate the backend going
 * down between calls, which is exactly the scenario the repository fallback is
 * designed for.
 */
class FakeWqRemoteSource(var online: Boolean = false) : WqRemoteSource {

    var loginCalls = 0
        private set
    var exploreCalls = 0
        private set
    var marketCalls = 0
        private set
    var portfolioCalls = 0
        private set
    var communityCalls = 0
        private set
    var orderCalls = 0
        private set
    var createPostCalls = 0
        private set
    var notificationsCalls = 0
        private set
    var markReadCalls = 0
        private set
    var markAllReadCalls = 0
        private set

    var notificationsList: List<NotificationItem> = emptyList()

    var exploreData: ExploreData = ExploreData(
        companies = listOf(
            CompanyCardItem(
                id = "live-cmp-1",
                ticker = "LIVE",
                shortName = "Live Co",
                name = "Live Co Ltd",
                sector = "Technology",
                tier = "LIVE",
                valuation = "₹1.0L Cr",
                changePercent = 1.5,
                isPositive = true,
                logoColor = "#123456",
                metricLabel = "Live metric",
                description = "Live company from the API.",
                founderName = "Live Founder",
            ),
        ),
        ventures = listOf(
            CompanyCardItem(
                id = "live-vnt-1",
                ticker = "LIVEV",
                shortName = "Live Venture",
                name = "Live Venture Pvt Ltd",
                sector = "Fintech",
                tier = "SERIES A",
                valuation = "$250M",
                isVenture = true,
            ),
        ),
        upcoming = listOf(
            UpcomingCompany(
                id = "live-up-1",
                name = "Live Upcoming Ltd",
                ticker = "LIVEUP",
                sector = "Fintech",
                targetValuation = "$1B",
                expectedDate = "Q1 FY27",
                readiness = "DRHP FILED",
                trustScore = 88,
            ),
        ),
        recommendations = listOf(
            WqRecommendation(
                id = "live-rec-1",
                name = "Live Co Ltd",
                ticker = "LIVE",
                rating = "BUY",
                upside = "+12.0%",
                quantScore = 80,
            ),
        ),
        schemes = listOf(
            MutualScheme(
                id = "live-sch-1",
                code = "LIVEFUND",
                name = "Live Fund",
                strategy = "Flexi Cap",
                nav = "₹10.00",
            ),
        ),
    )

    var marketQuotes: List<StockQuote> = listOf(
        StockQuote(
            symbol = "LIVE",
            displaySymbol = "LIVE.NS",
            name = "Live Co Ltd",
            exchange = "NSE",
            sector = "Technology",
            price = 1200.0,
            previousClose = 1180.0,
            change = 20.0,
            changePercent = 1.69,
            high = 1210.0,
            low = 1175.0,
            volume = 10_000L,
            isPositive = true,
        ),
    )

    var liveHoldings: List<HoldingItem> = listOf(
        PortfolioMath.holding(
            symbol = "LIVE",
            name = "Live Co Ltd",
            sector = "Technology",
            quantity = 100,
            avgPrice = 1000.0,
            currentPrice = 1200.0,
            logoColor = "#123456",
            id = "live-hold-1",
        ),
    )

    var liveOrders: List<OrderItem> = listOf(
        OrderItem(
            id = "live-order-0",
            symbol = "LIVE",
            name = "Live Co Ltd",
            side = "BUY",
            quantity = 100,
            price = 1000.0,
            totalAmount = 100_000.0,
            status = "EXECUTED",
            timestamp = "2026-12-01T09:15:00Z",
        ),
    )

    var liveCommunity: CommunitySnapshot = CommunitySnapshot(
        posts = listOf(
            CommunityPost(
                id = "live-post-1",
                authorName = "Live Member",
                authorHandle = "@live.member",
                title = "Live post",
                body = "Posted by the Node backend.",
                likesCount = 2,
            ),
        ),
        hubs = listOf(
            CommunityHub(
                id = "live-hub-1",
                name = "Live Hub",
                category = "Research",
                memberCount = 10,
            ),
        ),
        members = listOf(
            NetworkMember(
                id = "live-member-1",
                name = "Live Member",
                handle = "@live.member",
            ),
        ),
    )

    private var orderSeq = 1

    private fun requireOnline() {
        if (!online) throw IOException("Simulated backend outage")
    }

    override suspend fun login(request: LoginRequest): AuthResponse {
        requireOnline()
        loginCalls += 1
        return AuthResponse(
            user = UserSession(
                userId = "live-user-1",
                email = request.email,
                displayName = "Live Investor",
                username = "live.investor",
                token = "live-token",
            ),
            message = "Signed in live.",
            token = "live-token",
        )
    }

    override suspend fun register(request: RegisterRequest): AuthResponse {
        requireOnline()
        return AuthResponse(
            user = UserSession(
                userId = "live-user-2",
                email = request.email,
                displayName = request.fullName,
                username = request.username ?: "live.investor",
                token = "live-token",
            ),
            message = "Account created live.",
        )
    }

    override suspend fun demoLogin(): AuthResponse {
        requireOnline()
        return AuthResponse(
            user = UserSession(
                userId = "live-demo-user",
                email = "demo@whitequantex.com",
                displayName = "Live Demo",
                username = "live.demo",
                token = "live-token",
            ),
            message = "Live demo session ready.",
        )
    }

    override suspend fun currentUser(): UserSession? {
        requireOnline()
        return UserSession(
            userId = "live-user-1",
            email = "live@whitequantex.com",
            displayName = "Live Investor",
            username = "live.investor",
        )
    }

    override suspend fun fetchUserProfile(): UserProfileData? {
        requireOnline()
        return UserProfileData(
            userId = "live-user-1",
            email = "live@whitequantex.com",
            displayName = "Live Investor",
            username = "live.investor",
            headline = "Quantitative Private Equity Investor",
            bio = "Investing in early-stage fintech, AI and deeptech startups.",
            specializations = "Fintech, AI & ML, Quant",
            location = "Delaware, USA",
            trustScore = 85,
            kycStatus = "APPROVED",
        )
    }

    override suspend fun updateProfile(request: UpdateProfileRequest): UserProfileData? {
        requireOnline()
        return UserProfileData(
            userId = "live-user-1",
            email = "live@whitequantex.com",
            displayName = request.displayName ?: "Live Investor",
            username = request.username ?: "live.investor",
            headline = request.headline ?: "Quantitative Private Equity Investor",
            bio = request.bio ?: "Investing in early-stage fintech, AI and deeptech startups.",
            specializations = request.specializations ?: "Fintech, AI & ML, Quant",
            location = request.location ?: "Delaware, USA",
            trustScore = 85,
            kycStatus = "APPROVED",
        )
    }

    override suspend fun fetchUserSessions(): List<UserDeviceSession> {
        requireOnline()
        return listOf(
            UserDeviceSession(
                id = "sess-1",
                sessionId = "sess-1",
                deviceName = "Android App (Current)",
                ipAddress = "127.0.0.1",
                lastActiveAt = "Just now",
                isCurrent = true,
            )
        )
    }

    override suspend fun revokeSession(sessionId: String): Boolean {
        requireOnline()
        return true
    }

    override suspend fun fetchSessionActivities(limit: Int): List<UserSessionActivity> {
        requireOnline()
        return listOf(
            UserSessionActivity(
                id = "act-1",
                action = "SIGN_IN",
                ipAddress = "127.0.0.1",
                userAgent = "Android App",
                createdAt = "Just now",
            )
        )
    }

    override suspend fun logout() {
        requireOnline()
    }

    override suspend fun loadSectionStatus(): SectionStatusData? {
        if (!online) return null
        return SectionStatusData(
            sections = mapOf(
                "explore" to true,
                "venture" to true,
                "market" to true,
                "holding" to true,
                "community" to true,
            ),
            userBanned = false,
        )
    }

    override suspend fun loadExplore(): ExploreData {
        requireOnline()
        exploreCalls += 1
        return exploreData
    }

    override suspend fun loadMarkets(): List<StockQuote> {
        requireOnline()
        marketCalls += 1
        return marketQuotes
    }

    override suspend fun loadStockDetail(symbol: String): StockQuote? {
        requireOnline()
        return marketQuotes.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
            ?: StockQuote(symbol = symbol, name = "$symbol Ltd", price = 1000.0)
    }

    override suspend fun loadStockHistory(symbol: String, range: String): List<com.whitequantex.app.data.model.StockHistoryPoint> {
        requireOnline()
        return listOf(
            com.whitequantex.app.data.model.StockHistoryPoint(timestamp = 1000L, price = 950.0),
            com.whitequantex.app.data.model.StockHistoryPoint(timestamp = 2000L, price = 1000.0),
        )
    }

    override suspend fun loadPortfolio(): PortfolioData {
        requireOnline()
        portfolioCalls += 1
        return PortfolioData(
            summary = PortfolioMath.summarize(liveHoldings, cashBalance = 500_000.0),
            holdings = liveHoldings,
            orders = liveOrders,
        )
    }

    override suspend fun loadCommunity(): CommunitySnapshot {
        requireOnline()
        communityCalls += 1
        return liveCommunity
    }

    override suspend fun placeOrder(symbol: String, quantity: Int, side: OrderSide): OrderPlacement {
        requireOnline()
        orderCalls += 1
        val price = marketQuotes.firstOrNull { it.symbol == symbol }?.price ?: 0.0
        return OrderPlacement(
            order = OrderItem(
                id = "live-order-${orderSeq++}",
                symbol = symbol,
                name = symbol,
                side = side.name,
                quantity = quantity,
                price = price,
                totalAmount = price * quantity,
                status = "EXECUTED",
                timestamp = "2026-12-12T10:00:00Z",
            ),
            message = "Live order accepted.",
        )
    }

    override suspend fun createPost(request: CreatePostRequest): CommunityPost? {
        requireOnline()
        createPostCalls += 1
        return CommunityPost(
            id = "live-post-new",
            authorName = "Live Investor",
            authorHandle = "@live.investor",
            hubName = request.communityName.orEmpty(),
            title = request.title,
            body = request.content,
            likesCount = 0,
            commentsCount = 0,
            timeAgo = "just now",
        )
    }

    override suspend fun likePost(postId: String, liked: Boolean): CommunityPost? {
        requireOnline()
        val base = liveCommunity.posts.firstOrNull { it.id == postId }
            ?: CommunityPost(id = postId)
        return base.copy(
            isLiked = liked,
            likesCount = (base.likesCount + if (liked) 1 else -1).coerceAtLeast(0),
        )
    }

    override suspend fun loadNotifications(filter: String): List<NotificationItem> {
        requireOnline()
        notificationsCalls += 1
        return when (filter.lowercase()) {
            "activity" -> notificationsList.filter { it.type in setOf("LIKE", "FOLLOW", "VENTURE") }
            "mentions" -> notificationsList.filter { it.type == "COMMENT" }
            "orders" -> notificationsList.filter { it.type in setOf("ORDER", "KYC") }
            else -> notificationsList
        }
    }

    override suspend fun markNotificationRead(id: String): Boolean {
        requireOnline()
        markReadCalls += 1
        notificationsList = notificationsList.map {
            if (it.id == id) it.copy(read = true) else it
        }
        return true
    }

    override suspend fun markAllNotificationsRead(): Boolean {
        requireOnline()
        markAllReadCalls += 1
        notificationsList = notificationsList.map { it.copy(read = true) }
        return true
    }

    override suspend fun followMember(targetWqUserId: String): Boolean {
        requireOnline()
        return true
    }

    override suspend fun unfollowMember(targetWqUserId: String): Boolean {
        requireOnline()
        return true
    }
}
