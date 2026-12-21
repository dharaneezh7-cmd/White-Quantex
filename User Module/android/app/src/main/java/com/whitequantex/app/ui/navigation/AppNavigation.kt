package com.whitequantex.app.ui.navigation

import android.widget.Toast
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.whitequantex.app.ui.components.CompanyDetailBottomSheet
import com.whitequantex.app.ui.components.TradeOrderBottomSheet
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqMenuBottomSheet
import com.whitequantex.app.ui.screens.GlobalSearchScreen
import com.whitequantex.app.ui.screens.auth.AuthScreen
import com.whitequantex.app.ui.screens.community.CommunityHomeScreen
import com.whitequantex.app.ui.screens.community.CommunityHubsScreen
import com.whitequantex.app.ui.screens.community.CommunityNetworkScreen
import com.whitequantex.app.ui.screens.community.CreatePostScreen
import com.whitequantex.app.ui.screens.investment.ExploreScreen
import com.whitequantex.app.ui.screens.investment.HoldingsScreen
import com.whitequantex.app.ui.screens.investment.MarketsScreen
import com.whitequantex.app.ui.screens.investment.VenturesScreen
import com.whitequantex.app.ui.screens.investment.WatchlistScreen
import com.whitequantex.app.ui.screens.settings.SettingsScreen
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

private val investmentRoutes = setOf(
    AppRoute.Explore.route,
    AppRoute.Markets.route,
    AppRoute.Ventures.route,
    AppRoute.Holdings.route,
    AppRoute.Watchlist.route,
)

private val communityRoutes = setOf(
    AppRoute.Home.route,
    AppRoute.Hubs.route,
    AppRoute.Network.route,
    AppRoute.Post.route,
)

private fun firstEnabledInvestmentRoute(status: Map<String, Boolean>): AppRoute {
    if (status["explore"] != false) return AppRoute.Explore
    if (status["market"] != false) return AppRoute.Markets
    if (status["venture"] != false) return AppRoute.Ventures
    if (status["holding"] != false) return AppRoute.Holdings
    return AppRoute.Markets
}

private fun firstEnabledCommunityRoute(status: Map<String, Boolean>): AppRoute {
    if (status["community"] != false) return AppRoute.Home
    return AppRoute.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WqAppShell(viewModel: WqMainViewModel) {
    val navController = rememberNavController()
    var mode by rememberSaveable { mutableStateOf(AppMode.INVESTMENT.name) }
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    var isProfileMenuOpen by rememberSaveable { mutableStateOf(false) }
    val appMode = AppMode.valueOf(mode)
    val tabs = if (appMode == AppMode.INVESTMENT) investmentTabs else communityTabs
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route
    val isUtilityRoute = currentRoute?.let { it in utilityRoutes } == true
    val colors = WqTheme.colors

    val session by viewModel.session.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isInitializing by viewModel.isInitializing.collectAsStateWithLifecycle()

    val context = LocalContext.current
    LaunchedEffect(statusMessage) {
        val message = statusMessage
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    if (isInitializing) {
        WqLoadingScreen()
        return
    }

    val sectionStatus by viewModel.sectionStatus.collectAsStateWithLifecycle()

    // Automatically redirect away if active screen is disabled by server
    LaunchedEffect(sectionStatus, currentRoute) {
        val isDisabled = when (currentRoute) {
            AppRoute.Explore.route -> sectionStatus["explore"] == false
            AppRoute.Markets.route -> sectionStatus["market"] == false
            AppRoute.Ventures.route -> sectionStatus["venture"] == false
            AppRoute.Holdings.route -> sectionStatus["holding"] == false
            AppRoute.Home.route, AppRoute.Hubs.route, AppRoute.Network.route, AppRoute.Post.route -> sectionStatus["community"] == false
            else -> false
        }
        if (isDisabled) {
            val fallback = if (appMode == AppMode.INVESTMENT) {
                firstEnabledInvestmentRoute(sectionStatus)
            } else {
                firstEnabledCommunityRoute(sectionStatus)
            }
            navController.navigate(fallback.route) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // Automatically sync appMode (INVESTMENT / COMMUNITY) with active route
    LaunchedEffect(currentRoute) {
        if (currentRoute in investmentRoutes && appMode != AppMode.INVESTMENT) {
            mode = AppMode.INVESTMENT.name
        } else if (currentRoute in communityRoutes && appMode != AppMode.COMMUNITY) {
            mode = AppMode.COMMUNITY.name
        }
    }

    fun isSectionEnabled(tab: AppRoute): Boolean = when (tab) {
        AppRoute.Explore -> sectionStatus["explore"] != false
        AppRoute.Markets -> sectionStatus["market"] != false
        AppRoute.Ventures -> sectionStatus["venture"] != false
        AppRoute.Holdings -> sectionStatus["holding"] != false
        AppRoute.Home, AppRoute.Hubs, AppRoute.Network, AppRoute.Post, AppRoute.Menu -> sectionStatus["community"] != false
        else -> true
    }

    fun openTab(tab: AppRoute) {
        if (tab == AppRoute.Menu) {
            isMenuOpen = true
            return
        }
        if (!isSectionEnabled(tab)) {
            Toast.makeText(context, "${tab.label} is currently disabled by network admin.", Toast.LENGTH_SHORT).show()
            return
        }
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigationIconContent: @Composable () -> Unit = if (isUtilityRoute) {
        {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.fg,
                )
            }
        }
    } else {
        {}
    }

    val openStock: (String) -> Unit = { rawSymbol ->
        val symbol = rawSymbol.trim().uppercase()
        if (symbol.isNotBlank()) {
            viewModel.recordViewedStock(symbol)
            navController.navigate("stocks/${android.net.Uri.encode(symbol)}") {
                launchSingleTop = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.bg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = navigationIconContent,
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { isMenuOpen = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.fg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "WQ",
                                        color = colors.bg,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = (-0.5).sp,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = buildAnnotatedString {
                                            append("White ")
                                            withStyle(SpanStyle(color = Color(0xFF00CF9B))) {
                                                append("Quantex")
                                            }
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.fg,
                                    )
                                    Text(
                                        text = when (currentRoute) {
                                            AppRoute.Markets.route -> "Markets"
                                            AppRoute.Explore.route -> "Explore"
                                            AppRoute.Ventures.route -> "Ventures"
                                            AppRoute.Holdings.route -> "Holdings"
                                            AppRoute.Home.route -> "Community"
                                            AppRoute.Hubs.route -> "Hubs"
                                            AppRoute.Network.route -> "Network"
                                            AppRoute.Post.route -> "New Post"
                                            AppRoute.Search.route -> "Global Search"
                                            AppRoute.Settings.route -> "Profile & Settings"
                                            AppRoute.Auth.route -> "Account Access"
                                            AppRoute.Watchlist.route -> "Watchlist"
                                            AppRoute.MessagesInbox.route -> "Messages"
                                            else -> if (currentRoute?.startsWith("stocks/") == true) "Stock Detail" else if (appMode == AppMode.INVESTMENT) "Investment" else "Community"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    if (currentRoute != AppRoute.Search.route) {
                                        navController.navigate(AppRoute.Search.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "Search",
                                    tint = colors.fg,
                                )
                            }
                            // Messages Icon Button with Unread Badge
                            val unreadCount by viewModel.unreadChatCount.collectAsStateWithLifecycle()
                            IconButton(
                                onClick = {
                                    val target = if (session?.hasIdentity == true) {
                                        AppRoute.Messages.route
                                    } else {
                                        AppRoute.Auth.route
                                    }
                                    if (currentRoute != target) {
                                        navController.navigate(target) { launchSingleTop = true }
                                    }
                                },
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Message,
                                        contentDescription = "Messages",
                                        tint = if (currentRoute == AppRoute.Messages.route) colors.accent else colors.fg,
                                    )
                                    if (unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                                                color = colors.onAccent,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Black,
                                            )
                                        }
                                    }
                                }
                            }

                            // Notifications Icon Button with Unread Badge
                            val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
                            IconButton(
                                onClick = {
                                    if (currentRoute != AppRoute.Notifications.route) {
                                        navController.navigate(AppRoute.Notifications.route) { launchSingleTop = true }
                                    }
                                },
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = "Notifications",
                                        tint = if (currentRoute == AppRoute.Notifications.route) colors.accent else colors.fg,
                                    )
                                    if (unreadNotificationsCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF00D09C)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (unreadNotificationsCount > 9) "9+" else unreadNotificationsCount.toString(),
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Black,
                                            )
                                        }
                                    }
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = {
                                        if (session?.hasIdentity == true) {
                                            isProfileMenuOpen = true
                                        } else if (currentRoute != AppRoute.Auth.route) {
                                            navController.navigate(AppRoute.Auth.route) { launchSingleTop = true }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = "Profile & Menu",
                                        tint = if (session?.hasIdentity == true) colors.accent else colors.fg,
                                    )
                                }
                                DropdownMenu(
                                    expanded = isProfileMenuOpen,
                                    onDismissRequest = { isProfileMenuOpen = false },
                                    containerColor = colors.surface,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Profile", color = colors.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.muted) },
                                        onClick = {
                                            isProfileMenuOpen = false
                                            navController.navigate(AppRoute.Profile.route) { launchSingleTop = true }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Dashboard", color = colors.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                        leadingIcon = { Icon(Icons.Outlined.Dashboard, contentDescription = null, tint = colors.muted) },
                                        onClick = {
                                            isProfileMenuOpen = false
                                            navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings", color = colors.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = colors.muted) },
                                        onClick = {
                                            isProfileMenuOpen = false
                                            navController.navigate(AppRoute.Settings.route) { launchSingleTop = true }
                                        },
                                    )
                                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (colors.isDark) "Light Mode" else "Dark Mode",
                                                color = colors.fg,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (colors.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                                contentDescription = null,
                                                tint = colors.accent,
                                            )
                                        },
                                        onClick = {
                                            isProfileMenuOpen = false
                                            viewModel.toggleDarkMode()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sign Out", color = colors.destructive, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = colors.destructive) },
                                        onClick = {
                                            isProfileMenuOpen = false
                                            viewModel.signOut()
                                            navController.navigate(AppRoute.Auth.route) {
                                                popUpTo(AppRoute.Explore.route) { inclusive = false }
                                            }
                                        },
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = colors.bg,
                            titleContentColor = colors.fg,
                            actionIconContentColor = colors.fg,
                        ),
                    )
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            },
            bottomBar = {
                if (currentRoute != AppRoute.Auth.route) {
                    Column(modifier = Modifier.background(colors.surface)) {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                        val enabledTabs = remember(tabs, sectionStatus) { tabs.filter(::isSectionEnabled) }
                        val leftCount = (enabledTabs.size + 1) / 2
                        val leftTabs = enabledTabs.take(leftCount)
                        val rightTabs = enabledTabs.drop(leftCount)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leftTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                BottomTabItem(
                                    tab = tab,
                                    selected = selected,
                                    accent = colors.accent,
                                    muted = colors.muted,
                                    modifier = Modifier.weight(1f),
                                    onClick = { openTab(tab) },
                                )
                            }

                            // CENTER WQ LOGO MODE SWITCHER (Investment ⇄ / Community ⇄)
                            WqModeButton(
                                mode = appMode,
                                accent = colors.accent,
                                bg = colors.fg,
                                fg = colors.bg,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val newMode = if (appMode == AppMode.INVESTMENT) AppMode.COMMUNITY else AppMode.INVESTMENT
                                    mode = newMode.name
                                    val targetRoute = if (newMode == AppMode.INVESTMENT) {
                                        firstEnabledInvestmentRoute(sectionStatus).route
                                    } else {
                                        firstEnabledCommunityRoute(sectionStatus).route
                                    }
                                    navController.navigate(targetRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onLongClick = { isMenuOpen = true },
                            )

                            rightTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                BottomTabItem(
                                    tab = tab,
                                    selected = selected,
                                    accent = colors.accent,
                                    muted = colors.muted,
                                    modifier = Modifier.weight(1f),
                                    onClick = { openTab(tab) },
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            val startDestination = remember { firstEnabledInvestmentRoute(sectionStatus).route }
            NavHost(
                navController = navController,
                startDestination = startDestination,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(colors.bg),
            ) {
                composable(AppRoute.Explore.route) {
                    if (sectionStatus["explore"] == false) {
                        SectionDisabledView(
                            title = "Explore Dossiers",
                            onFallback = {
                                navController.navigate(firstEnabledInvestmentRoute(sectionStatus).route) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    } else {
                        ExploreScreen(
                            viewModel = viewModel,
                            onOpenStock = openStock,
                        )
                    }
                }
                composable(AppRoute.Markets.route) {
                    if (sectionStatus["market"] == false) {
                        SectionDisabledView(
                            title = "Live Markets",
                            onFallback = {
                                navController.navigate(firstEnabledInvestmentRoute(sectionStatus).route) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    } else {
                        MarketsScreen(
                            viewModel = viewModel,
                            onOpenStock = openStock,
                        )
                    }
                }
                composable(AppRoute.Ventures.route) {
                    if (sectionStatus["venture"] == false) {
                        SectionDisabledView(
                            title = "Venture Launchpad",
                            onFallback = {
                                navController.navigate(firstEnabledInvestmentRoute(sectionStatus).route) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    } else {
                        VenturesScreen(viewModel)
                    }
                }
                composable(AppRoute.Holdings.route) {
                    if (sectionStatus["holding"] == false) {
                        SectionDisabledView(
                            title = "Portfolio Holdings",
                            onFallback = {
                                navController.navigate(firstEnabledInvestmentRoute(sectionStatus).route) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    } else {
                        HoldingsScreen(
                            viewModel = viewModel,
                            onOpenStock = openStock,
                        )
                    }
                }
                composable(AppRoute.Watchlist.route) {
                    WatchlistScreen(
                        viewModel = viewModel,
                        onOpenStock = openStock,
                    )
                }

                composable(AppRoute.Home.route) {
                    if (sectionStatus["community"] == false) {
                        SectionDisabledView(
                            title = "Community Home",
                            onFallback = {
                                navController.navigate(AppRoute.Settings.route) { launchSingleTop = true }
                            },
                        )
                    } else {
                        CommunityHomeScreen(
                            viewModel = viewModel,
                            onCreatePost = { navigateToPost(navController) },
                        )
                    }
                }
                composable(AppRoute.Hubs.route) { CommunityHubsScreen(viewModel) }
                composable(AppRoute.Network.route) {
                    CommunityNetworkScreen(
                        viewModel = viewModel,
                        onOpenThread = { conversationId ->
                            navController.navigate(AppRoute.ChatThread.createRoute(conversationId)) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateToAuth = {
                            navController.navigate(AppRoute.Auth.route) {
                                launchSingleTop = true
                            }
                        },
                        onMessageMember = { member ->
                            if (session?.hasIdentity != true) {
                                Toast.makeText(context, "Please sign in to message members.", Toast.LENGTH_SHORT).show()
                                navController.navigate(AppRoute.Auth.route) { launchSingleTop = true }
                            } else {
                                viewModel.startChatConversation(
                                    targetWqUserId = member.wqUserId.ifBlank { member.id },
                                    targetUsername = member.handle.replace("@", ""),
                                    targetName = member.name,
                                    onSuccess = { conversationId ->
                                        navController.navigate(AppRoute.ChatThread.createRoute(conversationId)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onError = { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        },
                    )
                }
                composable(AppRoute.MessagesInbox.route) {
                    com.whitequantex.app.ui.screens.chat.MessagesInboxScreen(
                        viewModel = viewModel,
                        onOpenThread = { conversationId ->
                            navController.navigate(AppRoute.ChatThread.createRoute(conversationId)) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = AppRoute.ChatThread.route,
                    arguments = listOf(androidx.navigation.navArgument("conversationId") { type = androidx.navigation.NavType.StringType }),
                ) { backStackEntry ->
                    val conversationId = backStackEntry.arguments?.getString("conversationId").orEmpty()
                    com.whitequantex.app.ui.screens.chat.ChatThreadScreen(
                        conversationId = conversationId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(AppRoute.Post.route) {
                    CreatePostScreen(
                        viewModel = viewModel,
                        onPosted = {
                            navController.navigate(AppRoute.Home.route) {
                                popUpTo(AppRoute.Post.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(AppRoute.Dashboard.route) {
                    com.whitequantex.app.ui.screens.dashboard.DashboardScreen(
                        viewModel = viewModel,
                        onNavigateHoldings = {
                            navController.navigate(AppRoute.Holdings.route) { launchSingleTop = true }
                        },
                        onNavigateStockDetail = openStock,
                        onNavigateKyc = {
                            navController.navigate(AppRoute.Settings.route) { launchSingleTop = true }
                        },
                    )
                }
                composable(AppRoute.Profile.route) {
                    if (session?.hasIdentity == true) {
                        com.whitequantex.app.ui.screens.profile.ProfileScreen(
                            viewModel = viewModel,
                            onNavigateDashboard = {
                                navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                            },
                            onNavigateSettings = {
                                navController.navigate(AppRoute.Settings.route) { launchSingleTop = true }
                            },
                            onSignedOut = {
                                navController.navigate(AppRoute.Auth.route) {
                                    popUpTo(AppRoute.Explore.route) { inclusive = false }
                                }
                            },
                        )
                    } else {
                        AuthScreen(
                            viewModel = viewModel,
                            onAuthenticated = { /* conditional swaps */ },
                        )
                    }
                }

                composable(AppRoute.Search.route) {
                    GlobalSearchScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenStock = openStock,
                    )
                }

                composable(AppRoute.Notifications.route) {
                    com.whitequantex.app.ui.screens.NotificationsScreen(
                        viewModel = viewModel,
                        onNavigateToAuth = {
                            navController.navigate(AppRoute.Auth.route) { launchSingleTop = true }
                        },
                        onNavigateToStock = openStock,
                        onNavigateToHoldings = {
                            navController.navigate(AppRoute.Holdings.route) { launchSingleTop = true }
                        },
                        onNavigateToCommunity = {
                            navController.navigate(AppRoute.Home.route) { launchSingleTop = true }
                        },
                        onNavigateToNetwork = {
                            navController.navigate(AppRoute.Network.route) { launchSingleTop = true }
                        },
                    )
                }
                composable(AppRoute.Auth.route) {
                    AuthScreen(
                        viewModel = viewModel,
                        onAuthenticated = { navController.popBackStack() },
                    )
                }
                composable(AppRoute.Settings.route) {
                    SettingsScreen(
                        viewModel = viewModel,
                        onSignedOut = {
                            navController.navigate(AppRoute.Auth.route) {
                                popUpTo(AppRoute.Settings.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = AppRoute.StockDetail.route,
                    arguments = listOf(androidx.navigation.navArgument("symbol") { type = androidx.navigation.NavType.StringType }),
                ) { backStackEntry ->
                    val symbol = backStackEntry.arguments?.getString("symbol").orEmpty()
                    com.whitequantex.app.ui.screens.investment.StockDetailScreen(
                        symbol = symbol,
                        viewModel = viewModel,
                        onBackToMarkets = { navController.popBackStack() },
                    )
                }
            }
        }

        CompanyDetailBottomSheetContainer(viewModel = viewModel)
        TradeOrderBottomSheetContainer(viewModel = viewModel)

        if (isMenuOpen) {
            WqMenuBottomSheet(
                mode = appMode,
                currentRoute = currentRoute,
                sectionStatus = sectionStatus,
                onNavigate = { targetRoute ->
                    isMenuOpen = false
                    if (currentRoute != targetRoute) {
                        navController.navigate(targetRoute) {
                            launchSingleTop = true
                        }
                    }
                },
                onSwitchMode = {
                    val newMode = if (appMode == AppMode.INVESTMENT) AppMode.COMMUNITY else AppMode.INVESTMENT
                    mode = newMode.name
                    isMenuOpen = false
                    navController.navigate(
                        if (newMode == AppMode.INVESTMENT) AppRoute.Explore.route else AppRoute.Home.route,
                    ) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                },
                onDismiss = { isMenuOpen = false },
            )
        }
    }
}

private fun navigateToPost(navController: NavHostController) {
    navController.navigate(AppRoute.Post.route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BottomTabItem(
    tab: AppRoute,
    selected: Boolean,
    accent: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = if (selected) accent else muted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WqModeButton(
    mode: AppMode,
    accent: Color,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(bg)
                .border(1.dp, bg.copy(alpha = 0.2f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "WQ",
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (mode == AppMode.INVESTMENT) "Investment" else "Community",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(10.dp),
            )
        }
    }
}

@Composable
private fun SectionDisabledView(
    title: String,
    onFallback: () -> Unit,
) {
    val colors = WqTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.elevated)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "$title Unavailable",
            color = colors.fg,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "This section is currently disabled by network administration.",
            color = colors.muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onFallback,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(text = "Go to Available Section", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CompanyDetailBottomSheetContainer(viewModel: WqMainViewModel) {
    val selectedCompany by viewModel.selectedCompany.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    selectedCompany?.let { company ->
        CompanyDetailBottomSheet(
            company = company,
            isWatchlisted = watchlist.any { it.equals(company.ticker, ignoreCase = true) },
            onToggleWatchlist = { viewModel.toggleWatchlist(company.ticker) },
            onTrade = { viewModel.requestTrade(company) },
            onDismiss = { viewModel.dismissCompany() },
        )
    }
}

@Composable
private fun TradeOrderBottomSheetContainer(viewModel: WqMainViewModel) {
    val tradeRequest by viewModel.tradeRequest.collectAsStateWithLifecycle()
    tradeRequest?.let { request ->
        TradeOrderBottomSheet(
            symbol = request.symbol,
            name = request.name,
            logoColor = request.logoColor,
            price = request.price,
            initialSide = request.side,
            isVenture = request.isVenture,
            onDismiss = { viewModel.dismissTrade() },
            onConfirm = { side, quantity ->
                viewModel.placeOrder(request.symbol, side, quantity, request.price)
            },
        )
    }
}
