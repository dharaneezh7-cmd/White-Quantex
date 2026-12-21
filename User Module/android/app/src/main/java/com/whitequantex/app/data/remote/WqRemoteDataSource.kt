package com.whitequantex.app.data.remote

import com.whitequantex.app.data.model.AuthResponse
import com.whitequantex.app.data.model.CommunityHub
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.CommunitySnapshot
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.ExploreData
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.LoginRequest
import com.whitequantex.app.data.model.NetworkMember
import com.whitequantex.app.data.model.OrderItem
import com.whitequantex.app.data.model.OrderPlacement
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.PortfolioData
import com.whitequantex.app.data.model.PortfolioMath
import com.whitequantex.app.data.model.RegisterRequest
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserDeviceSession
import com.whitequantex.app.data.model.UserProfileData
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.model.UserSessionActivity
import java.io.IOException
import java.time.Instant

/**
 * Transport-agnostic boundary between [com.whitequantex.app.data.repository.WqRepository]
 * and the two HTTP backends.
 *
 * Everything here maps wire DTOs into the domain models from `Models.kt`, so the
 * repository never touches Retrofit types. Any transport problem surfaces as an
 * [IOException], which is the repository's cue to fall back to demo data. A JVM
 * fake can implement this interface to exercise the repository without Android.
 */
interface WqRemoteSource {

    suspend fun login(request: LoginRequest): AuthResponse

    suspend fun register(request: RegisterRequest): AuthResponse

    suspend fun demoLogin(): AuthResponse

    suspend fun currentUser(): UserSession?

    suspend fun fetchUserProfile(): UserProfileData?

    suspend fun updateProfile(request: UpdateProfileRequest): UserProfileData?

    suspend fun fetchUserSessions(): List<UserDeviceSession>

    suspend fun revokeSession(sessionId: String): Boolean

    suspend fun fetchSessionActivities(limit: Int = 20): List<UserSessionActivity>

    suspend fun logout()

    suspend fun loadSectionStatus(): SectionStatusData?

    suspend fun loadExplore(): ExploreData

    suspend fun loadMarkets(): List<StockQuote>

    suspend fun loadStockDetail(symbol: String): StockQuote?

    suspend fun loadStockHistory(symbol: String, range: String): List<com.whitequantex.app.data.model.StockHistoryPoint>

    suspend fun loadPortfolio(): PortfolioData

    suspend fun loadCommunity(): CommunitySnapshot

    suspend fun placeOrder(symbol: String, quantity: Int, side: OrderSide): OrderPlacement

    suspend fun createPost(request: CreatePostRequest): CommunityPost?

    suspend fun likePost(postId: String, liked: Boolean): CommunityPost?

    suspend fun loadNotifications(filter: String = "all"): List<com.whitequantex.app.data.model.NotificationItem>

    suspend fun markNotificationRead(id: String): Boolean

    suspend fun markAllNotificationsRead(): Boolean

    suspend fun followMember(targetWqUserId: String): Boolean

    suspend fun unfollowMember(targetWqUserId: String): Boolean
}

/**
 * Retrofit-backed implementation. The Spring service serves auth, explore,
 * markets and trading; the Node service serves community.
 */
class WqRemoteDataSource(
    private val networkClient: WqNetworkClient,
) : WqRemoteSource {

    private suspend fun spring(): WqApiService = networkClient.springService()

    private suspend fun node(): WqApiService = networkClient.nodeService()

    // ── Auth ─────────────────────────────────────────────────────────────────

    override suspend fun login(request: LoginRequest): AuthResponse =
        authResponse(spring().login(request))

    override suspend fun register(request: RegisterRequest): AuthResponse =
        authResponse(spring().register(request))

    override suspend fun demoLogin(): AuthResponse =
        authResponse(spring().demoLogin())

    override suspend fun currentUser(): UserSession? {
        val envelope = spring().currentUser()
        if (envelope.success == false) return null
        return envelope.data?.takeIf { it.hasIdentity }
    }

    override suspend fun fetchUserProfile(): UserProfileData? {
        val envelope = runCatching { spring().fetchUserProfile() }.getOrNull()
        return envelope?.data
    }

    override suspend fun updateProfile(request: UpdateProfileRequest): UserProfileData? {
        val envelope = runCatching { spring().updateProfile(request) }.getOrNull()
        return envelope?.data
    }

    override suspend fun fetchUserSessions(): List<UserDeviceSession> {
        val envelope = runCatching { spring().fetchUserSessions() }.getOrNull()
        return envelope?.data.orEmpty()
    }

    override suspend fun revokeSession(sessionId: String): Boolean {
        val envelope = runCatching { spring().revokeSession(sessionId) }.getOrNull()
        return envelope?.success == true
    }

    override suspend fun fetchSessionActivities(limit: Int): List<UserSessionActivity> {
        val envelope = runCatching { spring().fetchSessionActivities(limit) }.getOrNull()
        return envelope?.data.orEmpty()
    }

    override suspend fun logout() {
        runCatching { spring().logout() }
    }

    override suspend fun loadSectionStatus(): SectionStatusData? {
        val envelope = runCatching { spring().sectionStatus() }.getOrNull()
        return envelope?.data
    }

    private fun authResponse(envelope: com.whitequantex.app.data.model.ApiEnvelope<UserSession>): AuthResponse {
        val user = envelope.data
        if (envelope.success == false || user == null) {
            return AuthResponse(user = null, message = envelope.message ?: "Unable to complete authentication.")
        }
        val session = user.copy(
            userId = user.effectiveUserId,
            displayName = user.effectiveDisplayName,
            role = user.effectiveRole,
        )
        return AuthResponse(user = session, message = envelope.message, token = session.token)
    }

    // ── Explore ──────────────────────────────────────────────────────────────

    override suspend fun loadExplore(): ExploreData {
        val service = spring()
        val companies = service.companies(PAGE_INDEX, PAGE_SIZE).requireData("companies")
            .content.orEmpty()
            .map { it.toCard(isVenture = false) }
        val ventures = service.ventures(PAGE_INDEX, PAGE_SIZE).requireData("ventures")
            .content.orEmpty()
            .map { it.toCard(isVenture = true) }
        val upcoming = service.upcoming().requireData("upcoming companies")
        val recommendations = service.recommendations().requireData("recommendations")
        val schemes = service.schemes().requireData("mutual schemes")

        return ExploreData(
            companies = companies,
            ventures = ventures,
            upcoming = upcoming,
            recommendations = recommendations,
            schemes = schemes,
        )
    }

    // ── Markets ──────────────────────────────────────────────────────────────

    override suspend fun loadMarkets(): List<StockQuote> {
        val payload = spring().stocks(PAGE_INDEX + 1, MARKET_PAGE_SIZE)
        if (payload.success == false) {
            throw IOException(payload.message ?: "Market data unavailable.")
        }
        return payload.data.orEmpty().map { it.normalized() }
    }

    override suspend fun loadStockDetail(symbol: String): StockQuote? {
        val service = spring()
        val baseQuote = try {
            val res = service.stockDetail(symbol)
            res.data?.normalized()
        } catch (_: Exception) {
            val all = runCatching { loadMarkets() }.getOrDefault(emptyList())
            all.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
        } ?: return null

        val stats = runCatching { service.marketStatistics(symbol).data }.getOrNull()

        val exploreCompanies = runCatching { service.companies(0, 50).data?.content.orEmpty() }.getOrDefault(emptyList())
        val exploreVentures = runCatching { service.ventures(0, 50).data?.content.orEmpty() }.getOrDefault(emptyList())
        val matchedCompany = (exploreCompanies + exploreVentures).firstOrNull {
            it.ticker.equals(symbol, ignoreCase = true) || it.id.equals(symbol, ignoreCase = true)
        }

        return baseQuote.copy(
            open = stats?.dayOpen ?: baseQuote.open,
            high = stats?.dayHigh ?: baseQuote.high,
            low = stats?.dayLow ?: baseQuote.low,
            previousClose = stats?.prevClose ?: baseQuote.previousClose,
            volume = stats?.volume ?: baseQuote.volume,
            high52w = stats?.high52w ?: baseQuote.high52w,
            low52w = stats?.low52w ?: baseQuote.low52w,
            marketCap = stats?.marketCap ?: matchedCompany?.valuation ?: baseQuote.marketCap,
            peRatio = stats?.peRatio ?: baseQuote.peRatio,
            eps = stats?.eps ?: baseQuote.eps,
            beta = stats?.beta ?: baseQuote.beta,
            dividendYield = stats?.dividendYield ?: baseQuote.dividendYield,
            avgVolume = stats?.avgVolume ?: baseQuote.avgVolume,
            companyDescription = matchedCompany?.description ?: baseQuote.companyDescription,
            legalEntity = matchedCompany?.legalEntity ?: baseQuote.legalEntity,
            cik = matchedCompany?.cik ?: baseQuote.cik,
            ceo = matchedCompany?.ceo ?: matchedCompany?.founderName ?: baseQuote.ceo,
            headquarters = matchedCompany?.headquarters ?: baseQuote.headquarters,
        )
    }

    override suspend fun loadStockHistory(symbol: String, range: String): List<com.whitequantex.app.data.model.StockHistoryPoint> {
        val service = spring()
        return try {
            val res = service.stockHistory(symbol, range.uppercase())
            res.points.orEmpty().mapNotNull { pt ->
                val p = pt.price ?: return@mapNotNull null
                if (p <= 0.0) return@mapNotNull null
                val rawTs = pt.timestamp.orEmpty()
                val tsMillis = parseHistoryTimestampMillis(rawTs)
                com.whitequantex.app.data.model.StockHistoryPoint(
                    timestamp = tsMillis,
                    timeLabel = rawTs,
                    price = p,
                    volume = pt.volume ?: 0L,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseHistoryTimestampMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toLongOrNull()?.let { numeric ->
            return if (numeric < 10_000_000_000L) numeric * 1000L else numeric
        }
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching {
                java.time.LocalDateTime.parse(raw.replace(" ", "T"))
                    .toInstant(java.time.ZoneOffset.UTC)
                    .toEpochMilli()
            }
            .recoverCatching {
                java.time.LocalDate.parse(raw)
                    .atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }
            .getOrDefault(0L)
    }

    // ── Portfolio ────────────────────────────────────────────────────────────

    override suspend fun loadPortfolio(): PortfolioData {
        val service = spring()
        val wallet = service.tradingWallet().requireData("trading wallet")
        val cash = wallet.wallet?.cashBalance ?: 0.0
        val holdings = wallet.holdings.orEmpty().map { it.toHolding() }
        val orders = try {
            service.tradingOrders().data.orEmpty().map { it.normalized() }
        } catch (_: Exception) {
            emptyList()
        }
        return PortfolioData(
            summary = PortfolioMath.summarize(holdings, cash),
            holdings = holdings,
            orders = orders,
        )
    }

    override suspend fun placeOrder(symbol: String, quantity: Int, side: OrderSide): OrderPlacement {
        val request = TradeRequest(symbol = symbol, quantity = quantity)
        val service = spring()
        val envelope = when (side) {
            OrderSide.BUY -> service.buy(request)
            OrderSide.SELL -> service.sell(request)
        }
        if (envelope.success == false) {
            throw IOException(envelope.message ?: "The trading engine rejected this order.")
        }
        val order = OrderItem(
            id = "live-${side.name.lowercase()}-${Instant.now().toEpochMilli()}",
            symbol = symbol,
            name = symbol,
            side = side.name,
            quantity = quantity,
            price = 0.0,
            totalAmount = 0.0,
            status = "SUBMITTED",
            timestamp = Instant.now().toString(),
        )
        return OrderPlacement(
            order = order,
            message = envelope.message?.takeIf { it.isNotBlank() }
                ?: "$symbol order sent to the live trading engine.",
        )
    }

    // ── Community ────────────────────────────────────────────────────────────

    override suspend fun loadCommunity(): CommunitySnapshot {
        val service = node()
        val posts = try {
            val res = service.posts(PAGE_INDEX, PAGE_SIZE)
            val rawPosts = res.data?.content ?: res.data?.items ?: emptyList()
            rawPosts.map { it.toDomain() }
        } catch (e: Exception) {
            android.util.Log.e("WqRemoteDataSource", "Error loading community posts: ${e.message}", e)
            emptyList()
        }

        val hubs = try {
            service.communities().data.orEmpty().map { it.toDomain() }
        } catch (_: Exception) {
            emptyList()
        }

        val members = try {
            service.members(PAGE_INDEX, PAGE_SIZE).data.orEmpty().map { it.toDomain() }
        } catch (_: Exception) {
            emptyList()
        }

        return CommunitySnapshot(
            posts = posts,
            hubs = hubs,
            members = members,
            isOfflineDemo = false,
        )
    }

    override suspend fun createPost(request: CreatePostRequest): CommunityPost? {
        val envelope = node().createPost(request)
        if (envelope.success == false) {
            throw IOException(envelope.message ?: "Unable to publish this post.")
        }
        return envelope.data?.toDomain()
            ?: throw IOException(envelope.message ?: "The server did not return the published post.")
    }

    override suspend fun likePost(postId: String, liked: Boolean): CommunityPost? {
        val service = node()
        val envelope = if (liked) service.likePost(postId) else service.unlikePost(postId)
        if (envelope.success == false) {
            throw IOException(envelope.message ?: "Unable to update this reaction.")
        }
        return envelope.data?.toDomain()
            ?: throw IOException(envelope.message ?: "The server did not return the updated post.")
    }



    // ── Notifications ────────────────────────────────────────────────────────

    override suspend fun loadNotifications(filter: String): List<com.whitequantex.app.data.model.NotificationItem> {
        val service = node()
        val queryFilter = if (filter == "all") null else filter
        val envelope = service.notifications(queryFilter)
        val socialNotifications = if (envelope.success != false) {
            envelope.data.orEmpty()
        } else {
            emptyList()
        }

        if (filter == "all" || filter == "orders") {
            val financialAlerts = fetchFinancialAlerts()
            return (socialNotifications + financialAlerts)
        }
        return socialNotifications
    }

    private suspend fun fetchFinancialAlerts(): List<com.whitequantex.app.data.model.NotificationItem> {
        val alerts = mutableListOf<com.whitequantex.app.data.model.NotificationItem>()
        runCatching {
            val ordersEnvelope = spring().tradingOrders()
            if (ordersEnvelope.success != false) {
                ordersEnvelope.data.orEmpty().forEach { order ->
                    alerts.add(
                        com.whitequantex.app.data.model.NotificationItem(
                            id = "order-${order.id}",
                            type = "ORDER",
                            actor = com.whitequantex.app.data.model.NotificationActor(
                                name = "White Quantex Trading",
                                avatar = "",
                                role = "SYSTEM",
                            ),
                            message = "Order ${order.side} ${order.quantity} x ${order.symbol} executed at ₹${order.price}. Status: ${order.status}",
                            targetId = order.symbol,
                            time = order.timestamp.ifBlank { "Recent" },
                            read = true,
                        )
                    )
                }
            }
        }
        runCatching {
            val userEnvelope = spring().currentUser()
            val user = userEnvelope.data
            if (userEnvelope.success != false && user != null && user.verificationLevel.isNotBlank()) {
                alerts.add(
                    com.whitequantex.app.data.model.NotificationItem(
                        id = "kyc-user-${user.effectiveUserId}",
                        type = "KYC",
                        actor = com.whitequantex.app.data.model.NotificationActor(
                            name = "Compliance Desk",
                            avatar = "",
                            role = "SYSTEM",
                        ),
                        message = "Account Verification Level: ${user.verificationLevel}. Account status is active.",
                        targetId = null,
                        time = "System",
                        read = true,
                    )
                )
            }
        }
        return alerts
    }

    override suspend fun markNotificationRead(id: String): Boolean {
        if (id.startsWith("order-") || id.startsWith("kyc-")) return true
        val envelope = node().markNotificationRead(id)
        return envelope.success != false
    }

    override suspend fun markAllNotificationsRead(): Boolean {
        val envelope = node().markAllNotificationsRead()
        return envelope.success != false
    }

    // ── DTO → domain mapping ─────────────────────────────────────────────────

    private fun <T> com.whitequantex.app.data.model.ApiEnvelope<T>.requireData(what: String): T =
        data ?: throw IOException(message ?: "Empty $what response from the server.")

    private fun CompanySummaryDto.toCard(isVenture: Boolean): CompanyCardItem {
        val resolvedTicker = ticker.orEmpty()
        val resolvedName = name ?: shortName ?: resolvedTicker
        return CompanyCardItem(
            id = id ?: resolvedTicker.ifBlank { resolvedName.lowercase().replace(" ", "-") },
            ticker = resolvedTicker,
            shortName = shortName ?: resolvedName,
            name = resolvedName,
            sector = sector.orEmpty(),
            tier = tier ?: exchangeTier.orEmpty(),
            valuation = valuation.orEmpty(),
            changePercent = changePercent ?: 0.0,
            isPositive = isPositive ?: ((changePercent ?: 0.0) >= 0.0),
            logoColor = logoColor ?: "#00D09C",
            metricLabel = metricLabel.orEmpty(),
            isVenture = isVenture,
            description = description.orEmpty(),
            founderName = founderName ?: ceo.orEmpty(),
            ceo = ceo ?: founderName.orEmpty(),
            legalEntity = legalEntity.orEmpty(),
            headquarters = headquarters.orEmpty(),
            cik = cik.orEmpty(),
        )
    }

    private fun StockQuote.normalized(): StockQuote {
        val close = previousClose
        val delta = if (change != 0.0) change else price - close
        val percent = if (changePercent != 0.0) {
            changePercent
        } else if (close > 0.0) {
            (delta / close) * 100.0
        } else {
            0.0
        }
        return copy(
            change = delta,
            changePercent = percent,
            isPositive = delta >= 0.0,
        )
    }

    private fun StockHoldingDto.toHolding(): HoldingItem {
        val qty = quantity ?: 0
        val avg = avgPrice ?: buyPrice ?: 0.0
        val current = currentPrice ?: avg
        val invested = investedAmount ?: (avg * qty)
        val value = currentValue ?: (current * qty)
        val pnl = value - invested
        val symbolValue = symbol.orEmpty()
        return HoldingItem(
            id = id ?: "holding-${symbolValue.lowercase()}",
            symbol = symbolValue,
            name = name ?: symbolValue,
            sector = sector.orEmpty(),
            quantity = qty,
            avgPrice = avg,
            currentPrice = current,
            investedAmount = invested,
            currentValue = value,
            pnl = pnl,
            pnlPercent = if (invested > 0.0) (pnl / invested) * 100.0 else 0.0,
            logoColor = logoColor ?: "#00D09C",
            assetType = "STOCK",
        )
    }

    private fun OrderItem.normalized(): OrderItem = copy(
        side = side.uppercase(),
        status = status.ifBlank { "EXECUTED" },
    )

    private fun CommunityPostDto.toDomain(): CommunityPost {
        val postId = id ?: rawId ?: "post-${createdAt.orEmpty().hashCode()}"
        val resolvedAuthorName = author?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: authorName?.takeIf { it.isNotBlank() }
            ?: author?.username?.takeIf { it.isNotBlank() }
            ?: authorUsername?.takeIf { it.isNotBlank() }
            ?: "WQ Member"

        val rawHandle = author?.username
            ?.takeIf { it.isNotBlank() }
            ?: authorUsername?.takeIf { it.isNotBlank() }
            ?: "user"

        val handle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
        val resolvedRole = author?.role ?: authorRole ?: "INVESTOR"
        val resolvedVerification = author?.verificationLevel ?: authorVerificationLevel ?: "NONE"
        val resolvedHub = communityName ?: hubName ?: "General"
        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: content?.take(50)?.let { if (it.length >= 50) "$it..." else it }
            ?: "Community Post"
        val resolvedBody = content?.takeIf { it.isNotBlank() } ?: body.orEmpty()
        val calculatedTime = timeAgo ?: calculateTimeAgo(createdAt)

        return CommunityPost(
            id = postId,
            authorName = resolvedAuthorName,
            authorHandle = handle,
            authorRole = resolvedRole,
            verificationLevel = resolvedVerification,
            hubName = resolvedHub,
            title = resolvedTitle,
            body = resolvedBody,
            mediaUrls = mediaUrls.orEmpty().filter { it.isNotBlank() },
            videoUrl = videoUrl?.takeIf { it.isNotBlank() },
            postType = postType?.takeIf { it.isNotBlank() } ?: "TEXT",
            likesCount = likesCount,
            commentsCount = commentsCount,
            timeAgo = calculatedTime,
            isLiked = isLiked,
        )
    }

    private fun calculateTimeAgo(createdAt: String?): String {
        if (createdAt.isNullOrBlank()) return "recently"
        return runCatching {
            val instant = Instant.parse(createdAt)
            val seconds = Instant.now().epochSecond - instant.epochSecond
            when {
                seconds < 60 -> "just now"
                seconds < 3600 -> "${seconds / 60}m ago"
                seconds < 86400 -> "${seconds / 3600}h ago"
                else -> "${seconds / 86400}d ago"
            }
        }.getOrDefault("recently")
    }

    private fun CommunityHubDto.toDomain(): CommunityHub = CommunityHub(
        id = id ?: name.orEmpty().lowercase().replace(" ", "-"),
        name = name.orEmpty(),
        category = categories?.firstOrNull() ?: "Markets",
        memberCount = memberCount ?: membersCount ?: 0,
        description = description.orEmpty(),
        isJoined = isJoined ?: isMember ?: false,
    )

    override suspend fun followMember(targetWqUserId: String): Boolean {
        val service = node()
        val req = FollowRequest(
            targetWqUserId = targetWqUserId,
            targetUserId = targetWqUserId,
            targetId = targetWqUserId,
            followingId = targetWqUserId,
        )
        return try {
            val res = service.followUser(req)
            res.success == true
        } catch (e: Exception) {
            try {
                val res = service.followUserPath(targetWqUserId)
                res.success == true
            } catch (e2: Exception) {
                android.util.Log.e("WqRemoteDataSource", "Error following member $targetWqUserId: ${e2.message}", e2)
                false
            }
        }
    }

    override suspend fun unfollowMember(targetWqUserId: String): Boolean {
        val service = node()
        return try {
            val res = service.unfollowUser(targetWqUserId)
            res.success == true
        } catch (e: Exception) {
            try {
                val req = FollowRequest(
                    targetWqUserId = targetWqUserId,
                    targetUserId = targetWqUserId,
                    targetId = targetWqUserId,
                    followingId = targetWqUserId,
                )
                val res = service.unfollowUserBody(req)
                res.success == true
            } catch (e2: Exception) {
                android.util.Log.e("WqRemoteDataSource", "Error unfollowing member $targetWqUserId: ${e2.message}", e2)
                false
            }
        }
    }

    private fun NetworkMemberDto.toDomain(): NetworkMember {
        val rawId = id ?: wqUserId ?: username ?: name.orEmpty()
        val resolvedWqUserId = wqUserId ?: id ?: rawId
        val rawHandle = username?.takeIf { it.isNotBlank() } ?: ""
        val formattedHandle = if (rawHandle.isBlank()) "" else if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
        return NetworkMember(
            id = rawId,
            wqUserId = resolvedWqUserId,
            name = name ?: username ?: "WQ Member",
            handle = formattedHandle,
            role = role ?: "INVESTOR",
            company = company ?: portfolioOrVenture ?: headline.orEmpty(),
            verificationLevel = verificationLevel ?: "NONE",
            isFollowing = isFollowing ?: isFollowed ?: following ?: false,
        )
    }

    private companion object {
        const val PAGE_INDEX = 0
        const val PAGE_SIZE = 20
        const val MARKET_PAGE_SIZE = 50
    }
}
