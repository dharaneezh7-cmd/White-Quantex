package com.whitequantex.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppMode { INVESTMENT, COMMUNITY }

sealed class AppRoute(val route: String, val label: String, val icon: ImageVector) {
    // Investment Mode (4 tabs + center WQ button = 5 items total)
    data object Explore : AppRoute("explore", "Explore", Icons.Outlined.Explore)
    data object Markets : AppRoute("markets", "Markets", Icons.AutoMirrored.Outlined.TrendingUp)
    data object Ventures : AppRoute("ventures", "Ventures", Icons.Outlined.BusinessCenter)
    data object Holdings : AppRoute("holdings", "Holdings", Icons.Outlined.AccountBalanceWallet)

    // Community Mode (4 tabs + center WQ button = 5 items total)
    data object Home : AppRoute("home", "Home", Icons.Outlined.Home)
    data object Hubs : AppRoute("hubs", "Hubs", Icons.Outlined.Hub)
    data object Network : AppRoute("network", "Network", Icons.Outlined.Groups)
    data object Menu : AppRoute("menu", "Menu", Icons.Outlined.Menu)

    // Utility routes (not bottom tabs)
    data object MessagesInbox : AppRoute("messages", "Messages", Icons.AutoMirrored.Outlined.Message)
    data object Messages : AppRoute("messages", "Messages", Icons.AutoMirrored.Outlined.Message)
    data object ChatThread : AppRoute("messages/thread/{conversationId}", "Chat", Icons.AutoMirrored.Outlined.Message) {
        fun createRoute(conversationId: String): String = "messages/thread/$conversationId"
    }
    data object Post : AppRoute("post", "Post", Icons.Outlined.AddBox)
    data object Watchlist : AppRoute("watchlist", "Watchlist", Icons.Outlined.Star)
    data object Dashboard : AppRoute("dashboard", "Dashboard", Icons.Outlined.Dashboard)
    data object Profile : AppRoute("profile", "Profile", Icons.Outlined.Person)
    data object Search : AppRoute("search", "Search", Icons.Outlined.Search)
    data object Auth : AppRoute("auth", "Sign In", Icons.Outlined.Person)
    data object Notifications : AppRoute("notifications", "Notifications", Icons.Outlined.Notifications)
    data object Settings : AppRoute("settings", "Settings", Icons.Outlined.Settings)
    data object StockDetail : AppRoute("stocks/{symbol}", "Stock Detail", Icons.AutoMirrored.Outlined.TrendingUp) {
        fun createRoute(symbol: String): String = "stocks/$symbol"
    }
}

val investmentTabs = listOf(
    AppRoute.Explore,
    AppRoute.Markets,
    AppRoute.Ventures,
    AppRoute.Holdings,
)
val communityTabs = listOf(
    AppRoute.Home,
    AppRoute.Hubs,
    AppRoute.Network,
    AppRoute.Menu,
)

val utilityRoutes = setOf(
    AppRoute.Dashboard.route,
    AppRoute.MessagesInbox.route,
    AppRoute.ChatThread.route,
    AppRoute.Post.route,
    AppRoute.Watchlist.route,
    AppRoute.Profile.route,
    AppRoute.Search.route,
    AppRoute.Auth.route,
    AppRoute.Notifications.route,
    AppRoute.Settings.route,
    AppRoute.StockDetail.route,
)
