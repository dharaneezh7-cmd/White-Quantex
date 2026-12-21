package com.whitequantex.app.data.remote

import com.google.gson.annotations.SerializedName
import com.whitequantex.app.data.model.ApiEnvelope
import com.whitequantex.app.data.model.MutualScheme
import com.whitequantex.app.data.model.PagedPayload
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.data.model.UpcomingCompany
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserDeviceSession
import com.whitequantex.app.data.model.UserProfileData
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.model.UserSessionActivity
import com.whitequantex.app.data.model.WqRecommendation
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract mirroring the web frontend services.
 *
 * The same interface is served by two Retrofit instances: one rooted at the
 * Spring Boot base URL and one rooted at the Node.js base URL.
 */
interface WqApiService {

    // ── Auth (Spring) ────────────────────────────────────────────────────────
    @POST("auth/login")
    suspend fun login(@Body request: com.whitequantex.app.data.model.LoginRequest): ApiEnvelope<UserSession>

    @POST("auth/register")
    suspend fun register(@Body request: com.whitequantex.app.data.model.RegisterRequest): ApiEnvelope<UserSession>

    @POST("auth/demo-login")
    suspend fun demoLogin(): ApiEnvelope<UserSession>

    @GET("auth/me")
    suspend fun currentUser(): ApiEnvelope<UserSession>

    @GET("auth/me")
    suspend fun fetchUserProfile(): ApiEnvelope<UserProfileData>

    @PUT("auth/profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): ApiEnvelope<UserProfileData>

    @GET("auth/sessions")
    suspend fun fetchUserSessions(): ApiEnvelope<List<UserDeviceSession>>

    @DELETE("auth/sessions/{sessionId}")
    suspend fun revokeSession(@Path("sessionId") sessionId: String): ApiEnvelope<Any>

    @GET("auth/session/activities")
    suspend fun fetchSessionActivities(@Query("limit") limit: Int = 20): ApiEnvelope<List<UserSessionActivity>>

    @POST("auth/logout")
    suspend fun logout(): ApiEnvelope<Any>

    // ── Platform Section Control (Spring) ──────────────────────────────────
    @GET("sections/status")
    suspend fun sectionStatus(): ApiEnvelope<SectionStatusData>

    // ── Explore (Spring) ─────────────────────────────────────────────────────
    @GET("explore/companies")
    suspend fun companies(
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): ApiEnvelope<PagedPayload<CompanySummaryDto>>

    @GET("explore/ventures")
    suspend fun ventures(
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): ApiEnvelope<PagedPayload<CompanySummaryDto>>

    @GET("explore/upcoming")
    suspend fun upcoming(): ApiEnvelope<List<UpcomingCompany>>

    @GET("explore/recommendations")
    suspend fun recommendations(): ApiEnvelope<List<WqRecommendation>>

    @GET("explore/schemes")
    suspend fun schemes(): ApiEnvelope<List<MutualScheme>>

    // ── Markets (Spring) ─────────────────────────────────────────────────────
    @GET("stocks")
    suspend fun stocks(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): StockListPayload

    @GET("stocks/search")
    suspend fun searchStocks(@Query("q") query: String): ApiEnvelope<List<StockQuote>>

    @GET("stocks/{symbol}")
    suspend fun stockDetail(@Path("symbol") symbol: String): ApiEnvelope<StockQuote>

    @GET("stocks/history")
    suspend fun stockHistory(
        @Query("symbol") symbol: String,
        @Query("range") range: String = "1M",
    ): StockHistoryResponse

    @GET("market-data/instruments/{symbol}/statistics")
    suspend fun marketStatistics(@Path("symbol") symbol: String): ApiEnvelope<MarketStatisticsDto>

    @GET("market-data/instruments/{symbol}/status")
    suspend fun marketStatus(@Path("symbol") symbol: String): ApiEnvelope<MarketDataStatusDto>

    // ── Trading / holdings / orders (Spring) ─────────────────────────────────
    @GET("trading/wallet")
    suspend fun tradingWallet(): ApiEnvelope<TradingWalletPayload>

    @GET("trading/orders")
    suspend fun tradingOrders(): ApiEnvelope<List<com.whitequantex.app.data.model.OrderItem>>

    @POST("trading/buy")
    suspend fun buy(@Body request: TradeRequest): ApiEnvelope<Any>

    @POST("trading/sell")
    suspend fun sell(@Body request: TradeRequest): ApiEnvelope<Any>

    // ── Community (Node) ─────────────────────────────────────────────────────
    @GET("posts")
    suspend fun posts(
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): ApiEnvelope<PagedPayload<CommunityPostDto>>

    @POST("posts")
    suspend fun createPost(@Body request: CreatePostRequest): ApiEnvelope<CommunityPostDto>

    @POST("posts/{postId}/like")
    suspend fun likePost(@Path("postId") postId: String): ApiEnvelope<CommunityPostDto>

    @DELETE("posts/{postId}/like")
    suspend fun unlikePost(@Path("postId") postId: String): ApiEnvelope<CommunityPostDto>

    @GET("communities")
    suspend fun communities(): ApiEnvelope<List<CommunityHubDto>>

    @GET("members")
    suspend fun members(
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): ApiEnvelope<List<NetworkMemberDto>>

    // ── Follows (Node) ────────────────────────────────────────────────────────
    @POST("follows")
    suspend fun followUser(@Body request: FollowRequest): ApiEnvelope<Any>

    @POST("follows/{targetWqUserId}")
    suspend fun followUserPath(@Path("targetWqUserId") targetWqUserId: String): ApiEnvelope<Any>

    @DELETE("follows/{targetWqUserId}")
    suspend fun unfollowUser(@Path("targetWqUserId") targetWqUserId: String): ApiEnvelope<Any>

    @POST("follows/unfollow")
    suspend fun unfollowUserBody(@Body request: FollowRequest): ApiEnvelope<Any>

    // ── Notifications (Node) ─────────────────────────────────────────────────
    @GET("notifications")
    suspend fun notifications(
        @Query("filter") filter: String? = null,
    ): ApiEnvelope<List<com.whitequantex.app.data.model.NotificationItem>>

    @PATCH("notifications/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: String,
    ): ApiEnvelope<Any>

    @POST("notifications/read-all")
    suspend fun markAllNotificationsRead(): ApiEnvelope<Any>
}

// ─────────────────────────────────────────────────────────────────────────────
// Wire DTOs (kept deliberately tolerant: every field is optional)
// ─────────────────────────────────────────────────────────────────────────────

data class StockListPayload(
    val success: Boolean? = null,
    val message: String? = null,
    val data: List<StockQuote>? = null,
    val provider: String? = null,
    val page: Int = 1,
    val limit: Int = 0,
    val total: Int = 0,
    val totalPages: Int = 1,
    val timestamp: String? = null,
)

data class CompanySummaryDto(
    val id: String? = null,
    val ticker: String? = null,
    val name: String? = null,
    val shortName: String? = null,
    val sector: String? = null,
    val exchangeTier: String? = null,
    val tier: String? = null,
    val verificationLevel: String? = null,
    val valuation: String? = null,
    val changePercent: Double? = null,
    val isPositive: Boolean? = null,
    val logoColor: String? = null,
    val metricLabel: String? = null,
    val description: String? = null,
    val ceo: String? = null,
    val founderName: String? = null,
    val legalEntity: String? = null,
    val headquarters: String? = null,
    val roundType: String? = null,
    val cik: String? = null,
)

data class MarketStatisticsDto(
    val symbol: String? = null,
    val currentPrice: Double? = null,
    val dayOpen: Double? = null,
    val dayHigh: Double? = null,
    val dayLow: Double? = null,
    val prevClose: Double? = null,
    val changeAmount: Double? = null,
    val changePercent: Double? = null,
    val high52w: Double? = null,
    val low52w: Double? = null,
    val volume: Long? = null,
    val marketCap: String? = null,
    val peRatio: String? = null,
    val eps: String? = null,
    val beta: String? = null,
    val dividendYield: String? = null,
    val currency: String? = null,
    val marketStatus: String? = null,
    val exchange: String? = null,
    val sector: String? = null,
    val avgVolume: Long? = null,
)

data class MarketDataStatusDto(
    val symbol: String? = null,
    val status: String? = null,
    val provider: String? = null,
    val lastUpdated: String? = null,
    val isTradingOpen: Boolean? = null,
    val exchange: String? = null,
    val message: String? = null,
)

data class TradingWalletPayload(
    val wallet: TradingWalletDto? = null,
    val holdings: List<StockHoldingDto>? = null,
    val ordersCount: Int = 0,
)

data class TradingWalletDto(
    val userId: String? = null,
    val initialGrant: Double? = null,
    val cashBalance: Double? = null,
    val locked: Boolean? = null,
    val currency: String? = null,
)

data class StockHoldingDto(
    @SerializedName("_id")
    val id: String? = null,
    val symbol: String? = null,
    val name: String? = null,
    val sector: String? = null,
    val buyPrice: Double? = null,
    val avgPrice: Double? = null,
    val currentPrice: Double? = null,
    val quantity: Int? = null,
    val logoColor: String? = null,
    val investedAmount: Double? = null,
    val currentValue: Double? = null,
    val createdAt: String? = null,
)

data class TradeRequest(
    val symbol: String,
    val quantity: Int,
)

data class StockHistoryResponse(
    val success: Boolean? = null,
    val symbol: String? = null,
    val range: String? = null,
    val source: String? = null,
    val dataStatus: String? = null,
    val points: List<StockHistoryPointDto>? = null,
)

data class StockHistoryPointDto(
    val timestamp: String? = null,
    val price: Double? = null,
    val volume: Long? = null,
)

data class CommunityPostDto(
    @SerializedName("_id")
    val rawId: String? = null,
    val id: String? = null,
    val wqAuthorId: String? = null,
    val title: String? = null,
    val content: String? = null,
    val body: String? = null,
    val author: PostAuthorDto? = null,
    val authorName: String? = null,
    val authorUsername: String? = null,
    val authorHeadline: String? = null,
    val authorRole: String? = null,
    val authorVerificationLevel: String? = null,
    val communityName: String? = null,
    val communityId: String? = null,
    val hubName: String? = null,
    val mediaUrls: List<String>? = null,
    val videoUrl: String? = null,
    val postType: String? = null,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val isLiked: Boolean = false,
    val createdAt: String? = null,
    val timeAgo: String? = null,
)

data class PostAuthorDto(
    val id: String? = null,
    val wqUserId: String? = null,
    val displayName: String? = null,
    val username: String? = null,
    val headline: String? = null,
    val verificationLevel: String? = null,
    val role: String? = null,
    val accountType: String? = null,
    val authorType: String? = null,
)

data class CommunityHubDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val categories: List<String>? = null,
    val memberCount: Int? = null,
    val membersCount: Int? = null,
    val isJoined: Boolean? = null,
    val isMember: Boolean? = null,
)

data class NetworkMemberDto(
    val id: String? = null,
    val wqUserId: String? = null,
    val name: String? = null,
    val username: String? = null,
    val headline: String? = null,
    val role: String? = null,
    val portfolioOrVenture: String? = null,
    val company: String? = null,
    val verificationLevel: String? = null,
    val isFollowing: Boolean? = null,
    val isFollowed: Boolean? = null,
    val following: Boolean? = null,
)

data class FollowRequest(
    val targetWqUserId: String? = null,
    val targetUserId: String? = null,
    val targetId: String? = null,
    val followingId: String? = null,
)

data class CreatePostRequest(
    val content: String,
    val title: String,
    val postType: String = "TEXT",
    val communityName: String? = null,
    val communityId: String? = null,
    val hashtags: List<String> = emptyList(),
)

data class SectionStatusData(
    val sections: Map<String, Boolean> = emptyMap(),
    val userBanned: Boolean = false,
)
