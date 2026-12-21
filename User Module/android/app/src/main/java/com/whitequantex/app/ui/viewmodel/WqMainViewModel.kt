package com.whitequantex.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.whitequantex.app.data.config.AppSettingsStore
import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.CommunityHub
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.MutualScheme
import com.whitequantex.app.data.model.NetworkMember
import com.whitequantex.app.data.model.OrderItem
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.PortfolioSummary
import com.whitequantex.app.data.model.RegisterRequest
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.data.model.ThreadData
import com.whitequantex.app.data.model.UpcomingCompany
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserDeviceSession
import com.whitequantex.app.data.model.UserProfileData
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.model.UserSessionActivity
import com.whitequantex.app.data.model.WqRecommendation
import com.whitequantex.app.data.model.ConnectionStatus
import com.whitequantex.app.data.model.ConversationItem
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.model.VerifyIntegrityResponse
import com.whitequantex.app.data.repository.WqChatRepository
import com.whitequantex.app.data.repository.WqRepository
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// Screen state
// ─────────────────────────────────────────────────────────────────────────────

data class ExploreUiState(
    val isLoading: Boolean = true,
    val companies: List<CompanyCardItem> = emptyList(),
    val ventures: List<CompanyCardItem> = emptyList(),
    val upcoming: List<UpcomingCompany> = emptyList(),
    val recommendations: List<WqRecommendation> = emptyList(),
    val schemes: List<MutualScheme> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class VenturesUiState(
    val isLoading: Boolean = true,
    val ventures: List<CompanyCardItem> = emptyList(),
    val upcoming: List<UpcomingCompany> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class MarketsUiState(
    val isLoading: Boolean = true,
    val quotes: List<StockQuote> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class HoldingsUiState(
    val isLoading: Boolean = true,
    val summary: PortfolioSummary = PortfolioSummary(),
    val holdings: List<HoldingItem> = emptyList(),
    val orders: List<OrderItem> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class StockDetailUiState(
    val isLoading: Boolean = true,
    val isChartLoading: Boolean = false,
    val symbol: String = "",
    val quote: StockQuote? = null,
    val historyPoints: List<com.whitequantex.app.data.model.StockHistoryPoint> = emptyList(),
    val selectedTimeframe: String = "1M",
    val timeframeDelta: com.whitequantex.app.data.model.StockDetailMath.TimeframeDelta = com.whitequantex.app.data.model.StockDetailMath.TimeframeDelta(0.0, 0.0, 0.0, 0.0, "0.00 (0.00%) 1M", true),
    val chartBounds: com.whitequantex.app.data.model.StockDetailMath.ChartBounds = com.whitequantex.app.data.model.StockDetailMath.calculateChartBounds(emptyList()),
    val marketStrength: com.whitequantex.app.data.model.StockDetailMath.MarketStrength = com.whitequantex.app.data.model.StockDetailMath.calculateMarketStrength(0.0),
    val cashBalance: Double = 850.10,
    val error: String? = null,
    val orderBook: com.whitequantex.app.data.model.OrderBookData = com.whitequantex.app.data.model.OrderBookData(),
)

data class CommunityUiState(
    val isLoading: Boolean = true,
    val posts: List<CommunityPost> = emptyList(),
    val hubs: List<CommunityHub> = emptyList(),
    val members: List<NetworkMember> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class NotificationsUiState(
    val isLoading: Boolean = false,
    val selectedFilter: String = "all",
    val notifications: List<com.whitequantex.app.data.model.NotificationItem> = emptyList(),
    val error: String? = null,
)

enum class AuthMode { SIGN_IN, REGISTER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val username: String = "",
    val role: String = "INVESTOR",
    val isLoading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
)

/** Everything the trade ticket needs to open without another network round trip. */
data class TradeRequest(
    val symbol: String,
    val name: String,
    val logoColor: String,
    val price: Double,
    val side: OrderSide = OrderSide.BUY,
    val isVenture: Boolean = false,
)

/**
 * Single ViewModel shared by every screen in the dual-mode shell.
 *
 * It keeps one immutable state object per product surface, mirrors the
 * repository's offline/demo flags and owns the small amount of UI-only state
 * (auth form, selected company, trade ticket) that screens would otherwise
 * duplicate.
 */
class WqMainViewModel(
    private val repository: WqRepository,
    private val chatRepository: WqChatRepository,
    private val settings: WqSettings,
    initialDarkTheme: Boolean = false,
) : ViewModel() {

    // ─────────────────────────────────────────────────────────────────────────
    // Chat State Flows
    // ─────────────────────────────────────────────────────────────────────────

    val chatConversations: StateFlow<List<ConversationItem>> = chatRepository.conversationsFlow
    val activeChatThread: StateFlow<ThreadData?> = chatRepository.activeThreadFlow
    val chatConnectionStatus: StateFlow<ConnectionStatus> = chatRepository.connectionStatus
    val chatTypingPartnerName: StateFlow<String?> = chatRepository.typingPartnerName
    val isLoadingChatConversations: StateFlow<Boolean> = chatRepository.isLoadingConversations
    val isLoadingChatThread: StateFlow<Boolean> = chatRepository.isLoadingThread

    val unreadChatCount: StateFlow<Int> = chatRepository.conversationsFlow.map { list ->
        list.sumOf { it.unreadCount }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _userProfile = MutableStateFlow<UserProfileData?>(null)
    val userProfile: StateFlow<UserProfileData?> = _userProfile.asStateFlow()

    private val _userSessions = MutableStateFlow<List<UserDeviceSession>>(emptyList())
    val userSessions: StateFlow<List<UserDeviceSession>> = _userSessions.asStateFlow()

    private val _sessionActivities = MutableStateFlow<List<UserSessionActivity>>(emptyList())
    val sessionActivities: StateFlow<List<UserSessionActivity>> = _sessionActivities.asStateFlow()

    private val _isLoadingProfile = MutableStateFlow(false)
    val isLoadingProfile: StateFlow<Boolean> = _isLoadingProfile.asStateFlow()

    private val _explore = MutableStateFlow(ExploreUiState())
    val explore: StateFlow<ExploreUiState> = _explore.asStateFlow()

    val sectionStatus: StateFlow<Map<String, Boolean>> = repository.sectionStatusFlow

    private val _ventures = MutableStateFlow(VenturesUiState())
    val ventures: StateFlow<VenturesUiState> = _ventures.asStateFlow()

    private val _markets = MutableStateFlow(MarketsUiState())
    val markets: StateFlow<MarketsUiState> = _markets.asStateFlow()

    private val _stockDetail = MutableStateFlow(StockDetailUiState())
    val stockDetail: StateFlow<StockDetailUiState> = _stockDetail.asStateFlow()

    private val _holdings = MutableStateFlow(HoldingsUiState())
    val holdings: StateFlow<HoldingsUiState> = _holdings.asStateFlow()

    private val _community = MutableStateFlow(CommunityUiState())
    val community: StateFlow<CommunityUiState> = _community.asStateFlow()

    private val _notifications = MutableStateFlow(NotificationsUiState())
    val notificationsState: StateFlow<NotificationsUiState> = _notifications.asStateFlow()

    val unreadNotificationsCount: StateFlow<Int> = _notifications
        .map { state -> state.notifications.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val communityMembers: StateFlow<List<NetworkMember>> = _community.map { it.members }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _auth = MutableStateFlow(AuthUiState())
    val auth: StateFlow<AuthUiState> = _auth.asStateFlow()

    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    private val _darkTheme = MutableStateFlow(initialDarkTheme)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _springBaseUrl = MutableStateFlow(AppSettingsStore.DEFAULT_SPRING_BASE_URL)
    val springBaseUrl: StateFlow<String> = _springBaseUrl.asStateFlow()

    private val _nodeBaseUrl = MutableStateFlow(AppSettingsStore.DEFAULT_NODE_BASE_URL)
    val nodeBaseUrl: StateFlow<String> = _nodeBaseUrl.asStateFlow()

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _watchlist = MutableStateFlow<Set<String>>(emptySet())
    val watchlist: StateFlow<Set<String>> = _watchlist.asStateFlow()

    private val _recentlyViewed = MutableStateFlow<List<CompanyCardItem>>(emptyList())
    val recentlyViewed: StateFlow<List<CompanyCardItem>> = _recentlyViewed.asStateFlow()

    private val _recentlyViewedStockSymbols = MutableStateFlow<List<String>>(emptyList())
    val recentlyViewedStockSymbols: StateFlow<List<String>> = _recentlyViewedStockSymbols.asStateFlow()

    private val _selectedCompany = MutableStateFlow<CompanyCardItem?>(null)
    val selectedCompany: StateFlow<CompanyCardItem?> = _selectedCompany.asStateFlow()

    private val _tradeRequest = MutableStateFlow<TradeRequest?>(null)
    val tradeRequest: StateFlow<TradeRequest?> = _tradeRequest.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _postCreation = MutableStateFlow<Boolean?>(null)
    val postCreation: StateFlow<Boolean?> = _postCreation.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

    /** Hubs joined locally in this session (the demo API has no join endpoint). */
    private val joinedHubIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.watchlistFlow.collect { _watchlist.value = it }
        }
        viewModelScope.launch {
            repository.recentlyViewedStockSymbolsFlow.collect { _recentlyViewedStockSymbols.value = it }
        }
        viewModelScope.launch {
            repository.isOffline.collect { _isOffline.value = it }
        }
        viewModelScope.launch {
            repository.sessionFlow.collect { _session.value = it }
        }
        viewModelScope.launch {
            val snapshot = runCatching { settings.snapshot() }.getOrNull()
            if (snapshot != null) {
                _springBaseUrl.value = snapshot.springBaseUrl
                _nodeBaseUrl.value = snapshot.nodeBaseUrl
                snapshot.darkMode?.let { _darkTheme.value = it }
            }
            // Keep the loading screen visible until section visibility status is fetched
            runCatching { repository.fetchSectionStatus() }
            _isInitializing.value = false
            loadInitialData(fetchSections = false)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Loading
    // ─────────────────────────────────────────────────────────────────────────

    fun refreshAll() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            loadInitialData()
        }
    }

    private suspend fun loadInitialData(fetchSections: Boolean = true) {
        _isRefreshing.value = true
        coroutineScope {
            if (fetchSections) {
                launch { runCatching { repository.fetchSectionStatus() } }
            }
            launch {
                val session = runCatching { repository.currentSession() }.getOrNull()
                if (session != null && session.hasIdentity) {
                    _session.value = session
                } else if (_session.value == null) {
                    runCatching { repository.demoLogin() }.getOrNull()?.session?.let {
                        _session.value = it
                    }
                }
            }
            launch { loadExploreInternal() }
            launch { loadMarketsInternal() }
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            loadHoldingsInternal()
            loadCommunityInternal()
            loadNotificationsInternal()
        }
        _isRefreshing.value = false
    }

    private suspend fun loadExploreInternal() {
        _explore.update { it.copy(isLoading = true) }
        val snapshot = runCatching { repository.loadExplore() }.getOrNull()
        if (snapshot == null) {
            _explore.update { it.copy(isLoading = false) }
            return
        }
        _explore.value = ExploreUiState(
            isLoading = false,
            companies = snapshot.companies,
            ventures = snapshot.ventures,
            upcoming = snapshot.upcoming,
            recommendations = snapshot.recommendations,
            schemes = snapshot.schemes,
            isOfflineDemo = snapshot.isOfflineDemo,
        )
        _ventures.value = VenturesUiState(
            isLoading = false,
            ventures = snapshot.ventures,
            upcoming = snapshot.upcoming,
            isOfflineDemo = snapshot.isOfflineDemo,
        )
    }

    private suspend fun loadMarketsInternal() {
        _markets.update { it.copy(isLoading = true) }
        val snapshot = runCatching { repository.loadMarkets() }.getOrNull()
        if (snapshot == null) {
            _markets.update { it.copy(isLoading = false) }
            return
        }
        _markets.value = MarketsUiState(
            isLoading = false,
            quotes = snapshot.quotes,
            isOfflineDemo = snapshot.isOfflineDemo,
        )
    }

    private suspend fun loadHoldingsInternal() {
        _holdings.update { it.copy(isLoading = true) }
        val snapshot = runCatching { repository.loadHoldings() }.getOrNull()
        if (snapshot == null) {
            _holdings.update { it.copy(isLoading = false) }
            return
        }
        _holdings.value = HoldingsUiState(
            isLoading = false,
            summary = snapshot.summary,
            holdings = snapshot.holdings,
            orders = snapshot.orders,
            isOfflineDemo = snapshot.isOfflineDemo,
        )
    }

    private suspend fun loadCommunityInternal() {
        _community.update { it.copy(isLoading = true) }
        val snapshot = runCatching { repository.loadCommunity() }.getOrNull()
        if (snapshot == null) {
            _community.update { it.copy(isLoading = false) }
            return
        }
        val hubs = snapshot.hubs.map { hub ->
            if (joinedHubIds.contains(hub.id)) hub.copy(isJoined = true) else hub
        }
        _community.value = CommunityUiState(
            isLoading = false,
            posts = snapshot.posts,
            hubs = hubs,
            members = snapshot.members,
            isOfflineDemo = snapshot.isOfflineDemo,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Selection / trade ticket
    // ─────────────────────────────────────────────────────────────────────────

    fun selectCompany(company: CompanyCardItem?) {
        _selectedCompany.value = company
        if (company != null) {
            val merged = (listOf(company) + _recentlyViewed.value.filter { it.ticker != company.ticker })
                .take(8)
            _recentlyViewed.value = merged
        }
    }

    fun dismissCompany() {
        _selectedCompany.value = null
    }

    fun requestTrade(company: CompanyCardItem) {
        viewModelScope.launch {
            val quote = runCatching { repository.quoteFor(company.ticker) }.getOrNull()
                ?: _markets.value.quotes.firstOrNull {
                    it.symbol.equals(company.ticker, ignoreCase = true)
                }
            val price = quote?.price ?: 0.0
            _selectedCompany.value = null
            _tradeRequest.value = TradeRequest(
                symbol = company.ticker.ifBlank { company.shortName.ifBlank { company.id } },
                name = company.name.ifBlank { company.shortName },
                logoColor = company.logoColor,
                price = price,
                side = OrderSide.BUY,
                isVenture = company.isVenture,
            )
        }
    }

    fun requestTrade(
        symbol: String,
        name: String,
        logoColor: String,
        price: Double,
        side: OrderSide = OrderSide.BUY,
        isVenture: Boolean = false,
    ) {
        if (symbol.isBlank()) return
        _tradeRequest.value = TradeRequest(
            symbol = symbol.trim().uppercase(),
            name = name.ifBlank { symbol },
            logoColor = logoColor,
            price = price,
            side = side,
            isVenture = isVenture,
        )
    }

    fun dismissTrade() {
        _tradeRequest.value = null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Actions
    // ─────────────────────────────────────────────────────────────────────────

    fun recordViewedStock(symbol: String) {
        val clean = symbol.trim().uppercase()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.recordViewedStock(clean)
        }
    }

    fun loadStockDetail(symbol: String, timeframe: String = "1M") {
        if (symbol.isBlank()) return
        recordViewedStock(symbol)
        viewModelScope.launch {
            _stockDetail.update { it.copy(isLoading = true, symbol = symbol, error = null) }
            val cash = runCatching { repository.loadPortfolio().summary.cashBalance }.getOrDefault(850.10)
            val effectiveCash = if (cash > 0.0) cash else 850.10

            val quote = repository.getStockDetail(symbol)
            if (quote == null) {
                _stockDetail.update {
                    it.copy(
                        isLoading = false,
                        error = "Unable to load stock quote for ${symbol.uppercase()}.",
                        cashBalance = effectiveCash,
                    )
                }
                return@launch
            }

            var history = repository.getStockHistory(symbol, timeframe)
            if (history.isEmpty()) {
                history = com.whitequantex.app.data.model.StockDetailMath.generateChartPointsForQuote(quote, timeframe)
            }

            val prices = history.map { it.price }
            val bounds = com.whitequantex.app.data.model.StockDetailMath.calculateChartBounds(prices)
            val delta = com.whitequantex.app.data.model.StockDetailMath.calculateTimeframeDelta(prices, timeframe, quote.price)
            val orderBookLevels = com.whitequantex.app.data.model.StockDetailMath.createDefaultOrderBookLevels(quote.price)
            val orderBook = com.whitequantex.app.data.model.OrderBookData(
                statusText = "MARKET CLOSED / LIVE FEED",
                isMarketClosed = false,
                buyerPercent = if (quote.buyerPercent > 0) quote.buyerPercent else if (quote.isPositive) 58 else 42,
                sellerPercent = if (quote.sellerPercent > 0) quote.sellerPercent else if (quote.isPositive) 42 else 58,
                levels = if (quote.orderBook.isNotEmpty()) quote.orderBook else orderBookLevels,
            )
            val strength = com.whitequantex.app.data.model.StockDetailMath.calculateMarketStrength(quote.changePercent, orderBook)

            _stockDetail.value = StockDetailUiState(
                isLoading = false,
                isChartLoading = false,
                symbol = symbol.uppercase(),
                quote = quote,
                historyPoints = history,
                selectedTimeframe = timeframe,
                timeframeDelta = delta,
                chartBounds = bounds,
                marketStrength = strength,
                cashBalance = effectiveCash,
                orderBook = orderBook,
                error = null,
            )
        }
    }

    fun selectTimeframe(timeframe: String) {
        val current = _stockDetail.value
        if (current.symbol.isBlank()) return
        viewModelScope.launch {
            _stockDetail.update { it.copy(isChartLoading = true, selectedTimeframe = timeframe) }
            val quote = current.quote
            var history = repository.getStockHistory(current.symbol, timeframe)
            if (history.isEmpty() && quote != null) {
                history = com.whitequantex.app.data.model.StockDetailMath.generateChartPointsForQuote(quote, timeframe)
            }
            val prices = history.map { it.price }
            val bounds = com.whitequantex.app.data.model.StockDetailMath.calculateChartBounds(prices)
            val delta = com.whitequantex.app.data.model.StockDetailMath.calculateTimeframeDelta(prices, timeframe, quote?.price ?: 0.0)

            _stockDetail.update {
                it.copy(
                    isChartLoading = false,
                    historyPoints = history,
                    selectedTimeframe = timeframe,
                    timeframeDelta = delta,
                    chartBounds = bounds,
                )
            }
        }
    }

    fun toggleWatchlist(symbol: String) {
        val nowWatched = repository.toggleWatchlist(symbol)
        _watchlist.value = repository.watchlistSymbols()
        _statusMessage.value = if (nowWatched) {
            "${symbol.uppercase()} added to watchlist."
        } else {
            "${symbol.uppercase()} removed from watchlist."
        }
    }

    fun placeOrder(symbol: String, side: OrderSide, quantity: Int, price: Double) {
        if (quantity <= 0) {
            _statusMessage.value = "Quantity must be at least one unit."
            return
        }
        viewModelScope.launch {
            val result = repository.placeOrder(symbol, quantity, side)
            val estimated = if (price > 0.0) price * quantity else result.order?.totalAmount ?: 0.0
            _statusMessage.value = result.message.ifBlank {
                if (result.success) {
                    "${side.name} $quantity × ${symbol.uppercase()} executed (${formatAmount(estimated)})."
                } else {
                    "Order could not be placed."
                }
            }
            if (result.success) {
                _tradeRequest.value = null
                loadHoldingsInternal()
            }
        }
    }

    fun createPost(hubName: String, title: String, body: String) {
        viewModelScope.launch {
            _postCreation.value = null
            val result = repository.createPost(title, body, hubName)
            _statusMessage.value = result.message.ifBlank {
                if (result.success) "Post published." else "Unable to publish this post."
            }
            _postCreation.value = result.success
            if (result.success) {
                loadCommunityInternal()
            }
        }
    }

    fun consumePostCreation() {
        _postCreation.value = null
    }

    fun toggleLike(postId: String) {
        val post = _community.value.posts.firstOrNull { it.id == postId } ?: return
        val optimistic = post.copy(
            isLiked = !post.isLiked,
            likesCount = (post.likesCount + if (post.isLiked) -1 else 1).coerceAtLeast(0),
        )
        _community.update { state ->
            state.copy(posts = state.posts.map { if (it.id == postId) optimistic else it })
        }
        viewModelScope.launch {
            val result = runCatching { repository.toggleLike(post) }.getOrNull()
            val updated = result?.post
            if (updated != null) {
                _community.update { state ->
                    state.copy(posts = state.posts.map { if (it.id == postId) updated else it })
                }
            }
        }
    }

    fun toggleJoinHub(hubId: String) {
        val hub = _community.value.hubs.firstOrNull { it.id == hubId } ?: return
        val join = !hub.isJoined
        if (join) joinedHubIds.add(hubId) else joinedHubIds.remove(hubId)
        _community.update { state ->
            state.copy(
                hubs = state.hubs.map {
                    if (it.id == hubId) it.copy(isJoined = join) else it
                },
            )
        }
        _statusMessage.value = if (join) "Joined ${hub.name}." else "Left ${hub.name}."
    }

    fun toggleFollowMember(member: NetworkMember, onDone: ((Boolean, String?) -> Unit)? = null) {
        if (session.value?.hasIdentity != true) {
            onDone?.invoke(false, "Please sign in to follow members.")
            return
        }
        val target = _community.value.members.firstOrNull {
            it.id == member.id || (it.wqUserId.isNotBlank() && it.wqUserId == member.wqUserId)
        } ?: member
        val newFollowState = !target.isFollowing
        val optimistic = target.copy(isFollowing = newFollowState)

        _community.update { state ->
            state.copy(members = state.members.map {
                if (it.id == target.id || (it.wqUserId.isNotBlank() && it.wqUserId == target.wqUserId)) optimistic else it
            })
        }

        viewModelScope.launch {
            val targetId = target.wqUserId.ifBlank { target.id }
            val ok = repository.toggleFollowMember(targetId, target.isFollowing)
            if (ok) {
                onDone?.invoke(true, null)
            } else {
                _community.update { state ->
                    state.copy(members = state.members.map {
                        if (it.id == target.id || (it.wqUserId.isNotBlank() && it.wqUserId == target.wqUserId)) target else it
                    })
                }
                val action = if (target.isFollowing) "unfollow" else "follow"
                onDone?.invoke(false, "Failed to $action ${target.name}. Server unreachable.")
            }
        }
    }

    fun updateServerUrls(springUrl: String, nodeUrl: String) {
        viewModelScope.launch {
            runCatching { settings.setSpringBaseUrl(springUrl.trim()) }
            runCatching { settings.setNodeBaseUrl(nodeUrl.trim()) }
            val snapshot = runCatching { settings.snapshot() }.getOrNull()
            _springBaseUrl.value = snapshot?.springBaseUrl ?: AppSettingsStore.DEFAULT_SPRING_BASE_URL
            _nodeBaseUrl.value = snapshot?.nodeBaseUrl ?: AppSettingsStore.DEFAULT_NODE_BASE_URL
            _statusMessage.value = "Server URLs saved. Refreshing data from the new endpoints."
            refreshAll()
        }
    }

    fun toggleDarkMode() {
        val next = !_darkTheme.value
        _darkTheme.value = next
        viewModelScope.launch {
            runCatching { settings.setDarkMode(next) }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Profile & Sessions
    // ─────────────────────────────────────────────────────────────────────────

    fun loadUserProfile() {
        viewModelScope.launch {
            _isLoadingProfile.value = true
            val profile = repository.fetchUserProfile()
            if (profile != null) {
                _userProfile.value = profile
            } else if (_session.value != null) {
                val s = _session.value!!
                _userProfile.value = UserProfileData(
                    userId = s.userId,
                    email = s.email,
                    displayName = s.displayName,
                    username = s.username,
                    primaryRole = s.role,
                    accountType = s.accountType,
                    verificationLevel = s.verificationLevel,
                )
            }
            _isLoadingProfile.value = false
        }
    }

    fun updateUserProfile(request: UpdateProfileRequest) {
        viewModelScope.launch {
            _isLoadingProfile.value = true
            val updated = repository.updateProfile(request)
            if (updated != null) {
                _userProfile.value = updated
                _session.value = updated.toUserSession(_session.value?.token)
                _statusMessage.value = "Profile updated successfully."
            } else {
                _statusMessage.value = "Failed to update profile."
            }
            _isLoadingProfile.value = false
        }
    }

    fun loadUserSessions() {
        viewModelScope.launch {
            val sessions = repository.fetchUserSessions()
            _userSessions.value = sessions
        }
    }

    fun revokeUserSession(sessionId: String) {
        viewModelScope.launch {
            val success = repository.revokeSession(sessionId)
            if (success) {
                _userSessions.update { list -> list.filter { it.effectiveSessionId != sessionId } }
                _statusMessage.value = "Device session revoked."
            }
        }
    }

    fun loadSessionActivities() {
        viewModelScope.launch {
            val activities = repository.fetchSessionActivities()
            _sessionActivities.value = activities
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Auth
    // ─────────────────────────────────────────────────────────────────────────

    fun setAuthMode(mode: AuthMode) {
        _auth.update { it.copy(mode = mode, error = null, info = null) }
    }

    fun updateAuthEmail(value: String) = _auth.update { it.copy(email = value, error = null) }

    fun updateAuthPassword(value: String) = _auth.update { it.copy(password = value, error = null) }

    fun updateAuthFirstName(value: String) = _auth.update { it.copy(firstName = value, error = null) }

    fun updateAuthLastName(value: String) = _auth.update { it.copy(lastName = value, error = null) }

    fun updateAuthUsername(value: String) = _auth.update { it.copy(username = value, error = null) }

    fun updateAuthRole(value: String) = _auth.update { it.copy(role = value) }

    fun login() {
        val current = _auth.value
        if (current.isLoading) return
        viewModelScope.launch {
            _auth.update { it.copy(isLoading = true, error = null, info = null) }
            val result = repository.login(current.email, current.password)
            applyAuthResult(result.session, result.message)
        }
    }

    fun register() {
        val current = _auth.value
        if (current.isLoading) return
        viewModelScope.launch {
            _auth.update { it.copy(isLoading = true, error = null, info = null) }
            val request = RegisterRequest(
                firstName = current.firstName,
                lastName = current.lastName,
                email = current.email,
                password = current.password,
                username = current.username.takeIf { it.isNotBlank() },
                role = current.role.takeIf { it.isNotBlank() } ?: "INVESTOR",
                accountType = "INDIVIDUAL",
            )
            val result = repository.register(request)
            applyAuthResult(result.session, result.message)
        }
    }

    fun demoLogin() {
        if (_auth.value.isLoading) return
        viewModelScope.launch {
            _auth.update { it.copy(isLoading = true, error = null, info = null) }
            val result = repository.demoLogin()
            applyAuthResult(result.session, result.message)
        }
    }

    fun signOut() {
        // Clear the in-memory identity first so account-gated screens switch
        // immediately; the persisted session is cleared after the remote call.
        _session.value = null
        _auth.value = AuthUiState()
        _statusMessage.value = "Signed out."
        viewModelScope.launch {
            runCatching { repository.logout() }
        }
    }

    private suspend fun applyAuthResult(
        session: UserSession,
        message: String,
    ) {
        val success = session.hasIdentity
        _auth.update {
            it.copy(
                isLoading = false,
                error = if (success) null else message.ifBlank { "Unable to sign in." },
                info = if (success) message else null,
                password = if (success) "" else it.password,
            )
        }
        if (success) {
            _session.value = session
            loadHoldingsInternal()
            loadCommunityInternal()
        }
    }

    private fun formatAmount(value: Double): String =
        String.format(java.util.Locale.US, "%.2f", value)

    // ─────────────────────────────────────────────────────────────────────────
    // Encrypted Messaging Actions
    // ─────────────────────────────────────────────────────────────────────────

    fun refreshChatConversations() {
        viewModelScope.launch {
            chatRepository.fetchConversations()
        }
    }

    fun startChatConversation(
        targetWqUserId: String,
        targetUsername: String? = null,
        targetName: String? = null,
        onSuccess: ((String) -> Unit)? = null,
        onError: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            try {
                val conv = chatRepository.startConversation(targetWqUserId, targetUsername, targetName)
                if (conv != null && conv.conversationId.isNotBlank()) {
                    onSuccess?.invoke(conv.conversationId)
                } else {
                    onError?.invoke("Failed to start conversation. Server unreachable.")
                }
            } catch (e: Exception) {
                onError?.invoke(e.message ?: "Failed to start conversation. Server unreachable.")
            }
        }
    }

    fun toggleChatPin(conversationId: String) {
        viewModelScope.launch { chatRepository.togglePin(conversationId) }
    }

    fun toggleChatMute(conversationId: String) {
        viewModelScope.launch { chatRepository.toggleMute(conversationId) }
    }

    fun toggleChatArchive(conversationId: String) {
        viewModelScope.launch { chatRepository.toggleArchive(conversationId) }
    }

    fun loadChatThread(conversationId: String, before: String? = null) {
        viewModelScope.launch { chatRepository.loadThread(conversationId, before) }
    }

    fun leaveChatThread() {
        chatRepository.leaveActiveThread()
    }

    fun sendChatMessage(
        conversationId: String,
        recipientWqUserId: String,
        content: String,
        contentType: String = "TEXT",
        replyToMessageId: String? = null,
    ) {
        viewModelScope.launch {
            chatRepository.sendMessage(conversationId, recipientWqUserId, content, contentType, replyToMessageId)
        }
    }

    fun replyChatMessage(conversationId: String, content: String, replyToMessageId: String) {
        viewModelScope.launch {
            chatRepository.replyMessage(conversationId, content, replyToMessageId)
        }
    }

    fun editChatMessage(messageId: String, newContent: String) {
        viewModelScope.launch { chatRepository.editMessage(messageId, newContent) }
    }

    fun deleteChatMessage(messageId: String, mode: String = "everyone") {
        viewModelScope.launch { chatRepository.deleteMessage(messageId, mode) }
    }

    fun addChatReaction(messageId: String, emoji: String) {
        viewModelScope.launch { chatRepository.addReaction(messageId, emoji) }
    }

    fun verifyChatIntegrity(
        ciphertext: String,
        iv: String,
        authTag: String,
        conversationId: String,
        onResult: (VerifyIntegrityResponse?) -> Unit,
    ) {
        viewModelScope.launch {
            val res = chatRepository.verifyIntegrity(ciphertext, iv, authTag, conversationId)
            onResult(res)
        }
    }

    fun sendChatTypingStart(conversationId: String) = chatRepository.sendTypingStart(conversationId)

    fun sendChatTypingStop(conversationId: String) = chatRepository.sendTypingStop(conversationId)

    // ─────────────────────────────────────────────────────────────────────────
    // Notifications
    // ─────────────────────────────────────────────────────────────────────────

    fun loadNotifications(filter: String = _notifications.value.selectedFilter) {
        _notifications.update { it.copy(isLoading = true, selectedFilter = filter, error = null) }
        viewModelScope.launch {
            loadNotificationsInternal(filter)
        }
    }

    private suspend fun loadNotificationsInternal(filter: String = _notifications.value.selectedFilter) {
        val result = repository.fetchNotifications(filter)
        result.fold(
            onSuccess = { list ->
                _notifications.update {
                    it.copy(
                        isLoading = false,
                        notifications = list,
                        error = null,
                    )
                }
            },
            onFailure = { err ->
                _notifications.update {
                    it.copy(
                        isLoading = false,
                        notifications = emptyList(),
                        error = err.message ?: "Unable to fetch notifications.",
                    )
                }
            }
        )
    }

    fun setNotificationFilter(filter: String) {
        if (_notifications.value.selectedFilter == filter) return
        loadNotifications(filter)
    }

    fun markNotificationAsRead(id: String) {
        val previousList = _notifications.value.notifications
        val target = previousList.find { it.id == id } ?: return
        if (target.read) return

        val updatedList = previousList.map { item ->
            if (item.id == id) item.copy(read = true) else item
        }
        _notifications.update { it.copy(notifications = updatedList) }

        viewModelScope.launch {
            val success = repository.markNotificationRead(id)
            if (!success) {
                _notifications.update { it.copy(notifications = previousList) }
            }
        }
    }

    fun markAllNotificationsAsRead() {
        val previousList = _notifications.value.notifications
        if (previousList.none { !it.read }) return

        val updatedList = previousList.map { it.copy(read = true) }
        _notifications.update { it.copy(notifications = updatedList) }

        viewModelScope.launch {
            val success = repository.markAllNotificationsRead()
            if (!success) {
                _notifications.update { it.copy(notifications = previousList) }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Factory
    // ─────────────────────────────────────────────────────────────────────────

    class Factory(
        private val repository: WqRepository,
        private val chatRepository: WqChatRepository,
        private val settings: WqSettings,
        private val initialDarkTheme: Boolean = false,
    ) : ViewModelProvider.Factory {

        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(WqMainViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return WqMainViewModel(repository, chatRepository, settings, initialDarkTheme) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
