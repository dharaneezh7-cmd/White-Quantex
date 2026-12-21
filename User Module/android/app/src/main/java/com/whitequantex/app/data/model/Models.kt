package com.whitequantex.app.data.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

// ─────────────────────────────────────────────────────────────────────────────
// Generic API envelopes (matches the web ApiResponse / PagedResponse shapes)
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class ApiEnvelope<T>(
    val success: Boolean? = null,
    val message: String? = null,
    val data: T? = null,
)

@Immutable
data class PagedPayload<T>(
    val content: List<T>? = null,
    val items: List<T>? = null,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val size: Int = 0,
    val number: Int = 0,
    val first: Boolean = true,
    val last: Boolean = true,
)

// ─────────────────────────────────────────────────────────────────────────────
// Auth
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class UserSession(
    val id: String? = null,
    val userId: String = "",
    val email: String = "",
    val firstName: String? = null,
    val lastName: String? = null,
    val displayName: String = "",
    val username: String = "",
    val primaryRole: String? = null,
    val role: String = "INVESTOR",
    val accountType: String = "INDIVIDUAL",
    val verificationLevel: String = "NONE",
    val token: String? = null,
) {
    val effectiveUserId: String
        get() = userId.ifBlank { id.orEmpty() }

    val effectiveDisplayName: String
        get() = displayName.ifBlank {
            val full = listOfNotNull(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            full.ifBlank { username.ifBlank { email.split("@").firstOrNull().orEmpty() } }
        }

    val effectiveRole: String
        get() = role.ifBlank { primaryRole.orEmpty() }.ifBlank { "INVESTOR" }

    val hasIdentity: Boolean
        get() = effectiveUserId.isNotBlank()
}

data class LoginRequest(
    val email: String = "",
    val password: String = "",
)

data class RegisterRequest(
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val password: String = "",
    val username: String? = null,
    val role: String? = null,
    val accountType: String? = null,
) {
    val fullName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")

    val name: String
        get() = fullName
}

data class AuthResponse(
    val user: UserSession? = null,
    val message: String? = null,
    val token: String? = null,
)

// ─────────────────────────────────────────────────────────────────────────────
// Explore / companies / ventures / schemes
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class CompanyCardItem(
    val id: String = "",
    val ticker: String = "",
    val shortName: String = "",
    val name: String = "",
    val sector: String = "",
    val tier: String = "",
    val valuation: String = "",
    val changePercent: Double = 0.0,
    val isPositive: Boolean = true,
    val logoColor: String = "#00D09C",
    val metricLabel: String = "",
    val isVenture: Boolean = false,
    val description: String = "",
    val founderName: String = "",
    val ceo: String = "",
    val legalEntity: String = "",
    val headquarters: String = "",
    val cik: String = "",
)

@Immutable
data class UpcomingCompany(
    val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val ticker: String = "",
    val sector: String = "",
    val targetValuation: String = "",
    val expectedDate: String = "",
    val readiness: String = "",
    val trustScore: Int = 0,
    val description: String = "",
    @SerializedName("logoBg")
    val logoColor: String = "#00D09C",
    val legalEntity: String = "",
    val headquarters: String = "",
    val ceo: String = "",
)

@Immutable
data class WqRecommendation(
    val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val ticker: String = "",
    val sector: String = "",
    val rating: String = "",
    val upside: String = "",
    val quantScore: Int = 0,
    val valuation: String = "",
    val annualRevenue: String = "",
    val thesis: String = "",
    @SerializedName("logoBg")
    val logoColor: String = "#00D09C",
    val legalEntity: String = "",
    val ceo: String = "",
)

@Immutable
data class MutualScheme(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val strategy: String = "",
    val nav: String = "",
    val oneYearReturn: String = "",
    val minInvestment: String = "",
    val aum: String = "",
    val riskLevel: String = "",
    val manager: String = "",
    val topHoldings: List<String> = emptyList(),
    val description: String = "",
    val benchmark: String = "",
    val expenseRatio: String = "",
)

// ─────────────────────────────────────────────────────────────────────────────
// Markets & Stock Detail
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class OrderBookLevel(
    val bidPrice: Double = 0.0,
    val bidQty: Int = 0,
    val askPrice: Double = 0.0,
    val askQty: Int = 0,
)

@Immutable
data class OrderBookData(
    val statusText: String = "LIVE FEED",
    val isMarketClosed: Boolean = false,
    val buyerPercent: Int = 55,
    val sellerPercent: Int = 45,
    val levels: List<OrderBookLevel> = emptyList(),
)

@Immutable
data class StockHistoryPoint(
    val timestamp: Long = 0L,
    val timeLabel: String = "",
    val price: Double = 0.0,
    val open: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val volume: Long = 0L,
)

@Immutable
data class StockQuote(
    val symbol: String = "",
    val displaySymbol: String = "",
    val name: String = "",
    val exchange: String = "",
    val sector: String = "",
    val currency: String = "INR",
    val price: Double = 0.0,
    val previousClose: Double = 0.0,
    val change: Double = 0.0,
    val changePercent: Double = 0.0,
    val open: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val volume: Long = 0L,
    val isPositive: Boolean = true,
    val provider: String = "Yahoo Finance",
    val sentiment: String = "",
    val buyerPercent: Int = 0,
    val sellerPercent: Int = 0,
    val orderBook: List<OrderBookLevel> = emptyList(),
    val high52w: Double = 0.0,
    val low52w: Double = 0.0,
    val marketCap: String? = null,
    val peRatio: String? = null,
    val eps: String? = null,
    val beta: String? = null,
    val dividendYield: String? = null,
    val avgVolume: Long = 0L,
    val companyDescription: String? = null,
    val legalEntity: String? = null,
    val cik: String? = null,
    val ceo: String? = null,
    val headquarters: String? = null,
)

// ─────────────────────────────────────────────────────────────────────────────
// Holdings / orders
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class PortfolioSummary(
    val totalValue: Double = 0.0,
    val investedAmount: Double = 0.0,
    val totalReturn: Double = 0.0,
    val returnPercent: Double = 0.0,
    val cashBalance: Double = 0.0,
    val dayReturn: Double = 0.0,
    val dayReturnPercent: Double = 0.0,
    val monthReturn: Double = 0.0,
    val monthReturnPercent: Double = 0.0,
    val totalShares: Long = 0L,
    val activePositionsCount: Int = 0,
)

enum class OrderSide { BUY, SELL }

@Immutable
data class HoldingItem(
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val sector: String = "",
    val quantity: Int = 0,
    val avgPrice: Double = 0.0,
    val currentPrice: Double = 0.0,
    val investedAmount: Double = 0.0,
    val currentValue: Double = 0.0,
    val pnl: Double = 0.0,
    val pnlPercent: Double = 0.0,
    val logoColor: String = "#00D09C",
    val assetType: String = "STOCK",
    val dayChangeAmount: Double = 0.0,
    val monthReturnAmount: Double = 0.0,
) {
    val costBasis: Double get() = investedAmount
    val shares: Int get() = quantity
    val unrealizedPl: Double get() = pnl
    val unrealizedPlPercent: Double get() = pnlPercent
}

@Immutable
data class OrderItem(
    @SerializedName("_id")
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val side: String = "BUY",
    val quantity: Int = 0,
    val price: Double = 0.0,
    val totalAmount: Double = 0.0,
    val status: String = "EXECUTED",
    val timestamp: String = "",
)

// ─────────────────────────────────────────────────────────────────────────────
// Community
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class CommunityPost(
    val id: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorRole: String = "INVESTOR",
    val verificationLevel: String = "NONE",
    val hubName: String = "",
    val title: String = "",
    val body: String = "",
    val mediaUrls: List<String> = emptyList(),
    val videoUrl: String? = null,
    val postType: String = "TEXT",
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val timeAgo: String = "just now",
    val isLiked: Boolean = false,
)

@Immutable
data class CommunityHub(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val memberCount: Int = 0,
    val description: String = "",
    val isJoined: Boolean = false,
)

@Immutable
data class NetworkMember(
    val id: String = "",
    val wqUserId: String = id,
    val name: String = "",
    val handle: String = "",
    val role: String = "INVESTOR",
    val company: String = "",
    val verificationLevel: String = "NONE",
    val isFollowing: Boolean = false,
)

// ─────────────────────────────────────────────────────────────────────────────
// Repository responses (each carries the offline/demo indicator for the UI)
// ─────────────────────────────────────────────────────────────────────────────

data class ExploreSnapshot(
    val companies: List<CompanyCardItem> = emptyList(),
    val ventures: List<CompanyCardItem> = emptyList(),
    val upcoming: List<UpcomingCompany> = emptyList(),
    val recommendations: List<WqRecommendation> = emptyList(),
    val schemes: List<MutualScheme> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class MarketSnapshot(
    val quotes: List<StockQuote> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class HoldingsSnapshot(
    val summary: PortfolioSummary = PortfolioSummary(),
    val holdings: List<HoldingItem> = emptyList(),
    val orders: List<OrderItem> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class CommunitySnapshot(
    val posts: List<CommunityPost> = emptyList(),
    val hubs: List<CommunityHub> = emptyList(),
    val members: List<NetworkMember> = emptyList(),
    val isOfflineDemo: Boolean = false,
)

data class AuthResult(
    val session: UserSession,
    val isOfflineDemo: Boolean = false,
    val message: String = "",
)

data class OrderResult(
    val success: Boolean,
    val order: OrderItem? = null,
    val message: String = "",
    val isOfflineDemo: Boolean = false,
)

data class PostActionResult(
    val success: Boolean,
    val post: CommunityPost? = null,
    val isOfflineDemo: Boolean = false,
    val message: String = "",
)

// Internal, transport-agnostic payloads exchanged with WqRemoteDataSource.
data class ExploreData(
    val companies: List<CompanyCardItem> = emptyList(),
    val ventures: List<CompanyCardItem> = emptyList(),
    val upcoming: List<UpcomingCompany> = emptyList(),
    val recommendations: List<WqRecommendation> = emptyList(),
    val schemes: List<MutualScheme> = emptyList(),
)

data class PortfolioData(
    val summary: PortfolioSummary = PortfolioSummary(),
    val holdings: List<HoldingItem> = emptyList(),
    val orders: List<OrderItem> = emptyList(),
)

data class OrderPlacement(
    val order: OrderItem? = null,
    val message: String = "",
)

// ─────────────────────────────────────────────────────────────────────────────
// Portfolio math — pure so it is trivially unit-testable.
// ─────────────────────────────────────────────────────────────────────────────

object PortfolioMath {

    fun summarize(holdings: List<HoldingItem>, cashBalance: Double = 0.0): PortfolioSummary {
        val totalValue = holdings.sumOf { it.currentValue }
        val invested = holdings.sumOf { it.investedAmount }
        val pnl = totalValue - invested
        val percent = if (invested > 0.0) (pnl / invested) * 100.0 else 0.0
        val dayReturn = holdings.sumOf { it.dayChangeAmount }
        val dayReturnPct = if (invested > 0.0) (dayReturn / invested) * 100.0 else 0.0
        val monthReturn = holdings.sumOf { it.monthReturnAmount }
        val monthReturnPct = if (invested > 0.0) (monthReturn / invested) * 100.0 else 0.0
        val totalShares = holdings.sumOf { it.quantity.toLong() }
        return PortfolioSummary(
            totalValue = totalValue,
            investedAmount = invested,
            totalReturn = pnl,
            returnPercent = percent,
            cashBalance = cashBalance,
            dayReturn = dayReturn,
            dayReturnPercent = dayReturnPct,
            monthReturn = monthReturn,
            monthReturnPercent = monthReturnPct,
            totalShares = totalShares,
            activePositionsCount = holdings.size,
        )
    }

    fun holding(
        symbol: String,
        name: String,
        sector: String,
        quantity: Int,
        avgPrice: Double,
        currentPrice: Double,
        logoColor: String,
        assetType: String = "STOCK",
        id: String = "holding-${symbol.lowercase()}",
        dayChangeAmount: Double = 0.0,
        monthReturnAmount: Double = 0.0,
    ): HoldingItem {
        val invested = avgPrice * quantity
        val current = currentPrice * quantity
        val pnl = current - invested
        return HoldingItem(
            id = id,
            symbol = symbol,
            name = name,
            sector = sector,
            quantity = quantity,
            avgPrice = avgPrice,
            currentPrice = currentPrice,
            investedAmount = invested,
            currentValue = current,
            pnl = pnl,
            pnlPercent = if (invested > 0.0) (pnl / invested) * 100.0 else 0.0,
            logoColor = logoColor,
            assetType = assetType,
            dayChangeAmount = dayChangeAmount,
            monthReturnAmount = monthReturnAmount,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Notifications
// ─────────────────────────────────────────────────────────────────────────────

data class NotificationActor(
    val name: String = "",
    val avatar: String = "",
    val role: String = "",
)

data class NotificationItem(
    val id: String = "",
    val type: String = "", // "LIKE" | "COMMENT" | "FOLLOW" | "VENTURE" | "ORDER" | "KYC"
    val actor: NotificationActor = NotificationActor(),
    val message: String = "",
    val targetId: String? = null,
    val time: String = "",
    @SerializedName("read", alternate = ["isRead"])
    val read: Boolean = false,
)

