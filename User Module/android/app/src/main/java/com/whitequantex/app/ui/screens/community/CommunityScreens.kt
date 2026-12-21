package com.whitequantex.app.ui.screens.community

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Favorite as FilledFavorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.whitequantex.app.data.model.CommunityHub
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.NetworkMember
import com.whitequantex.app.ui.components.CommunityFeedSkeleton
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.humanizeRole
import com.whitequantex.app.ui.components.initialsOf
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel
import java.util.Locale
import kotlin.math.abs

// ─────────────────────────────────────────────────────────────────────────────
// Feed
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityHomeScreen(
    viewModel: WqMainViewModel,
    onCreatePost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val community by viewModel.community.collectAsStateWithLifecycle()
    val nodeBaseUrl by viewModel.nodeBaseUrl.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val scrollState = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }

    if (community.isLoading && community.posts.isEmpty() && !isRefreshing) {
        CommunityFeedSkeleton(modifier = modifier)
        return
    }

    var query by rememberSaveable { mutableStateOf("") }
    var hubFilter by rememberSaveable { mutableStateOf("All") }

    val hubsInFeed = remember(community.posts) {
        listOf("All") + community.posts
            .map { it.hubName }
            .filter { it.isNotBlank() }
            .distinct()
    }

    val posts = remember(community.posts, hubFilter, query) {
        community.posts.filter { post ->
            val hubMatch = hubFilter == "All" || post.hubName.equals(hubFilter, ignoreCase = true)
            val queryMatch = query.isBlank() ||
                post.title.contains(query.trim(), ignoreCase = true) ||
                post.body.contains(query.trim(), ignoreCase = true) ||
                post.authorName.contains(query.trim(), ignoreCase = true) ||
                post.hubName.contains(query.trim(), ignoreCase = true)
            hubMatch && queryMatch
        }
    }

    val listState = rememberLazyListState()
    var isSearchBarVisible by remember { mutableStateOf(true) }
    var prevIndex by remember { mutableIntStateOf(0) }
    var prevOffset by remember { mutableIntStateOf(0) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (index == 0 && offset < 60) {
                    isSearchBarVisible = true
                } else if (index > prevIndex || (index == prevIndex && offset > prevOffset + 12)) {
                    isSearchBarVisible = false
                } else if (index < prevIndex || (index == prevIndex && offset < prevOffset - 12)) {
                    isSearchBarVisible = true
                }
                prevIndex = index
                prevOffset = offset
            }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Collapsible mobile search bar + right-side Post button matching website mobile view
        AnimatedVisibility(
            visible = isSearchBarVisible,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WqSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search posts & people...",
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent)
                        .clickable(onClick = onCreatePost)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Create Post",
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Post",
                        color = colors.onAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshAll() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hubs", contentType = "hubs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hubsInFeed.forEach { hub ->
                            WqFilterChip(
                                text = hub,
                                selected = hubFilter == hub,
                                onClick = { hubFilter = hub },
                            )
                        }
                    }
                }

                item(key = "section_label", contentType = "section_label") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        WqSectionLabel(text = "Feed • ${posts.size} Posts")
                        IconButton(onClick = { viewModel.refreshAll() }, modifier = Modifier.size(28.dp)) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh feed",
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                if (posts.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        WqEmptyMessage(text = "No posts match this filter yet. Start the conversation.")
                    }
                } else {
                    items(
                        items = posts,
                        key = { it.id },
                        contentType = { "post_card" }
                    ) { post ->
                        PostCard(
                            post = post,
                            nodeBaseUrl = nodeBaseUrl,
                            onToggleLike = { viewModel.toggleLike(post.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCard(
    post: CommunityPost,
    nodeBaseUrl: String,
    onToggleLike: () -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonogramAvatar(
                colorHex = avatarColor(post.authorName),
                label = initialsOf(post.authorName),
                size = 40.dp,
                textSize = 11.sp,
            )
            Spacer(modifier = Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = post.authorName.ifBlank { "WQ Member" },
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (post.verificationLevel.uppercase() != "NONE") {
                        Spacer(modifier = Modifier.width(3.dp))
                        VerificationBadge(level = post.verificationLevel)
                    }
                }
                Text(
                    text = "${post.authorHandle} • ${humanizeRole(post.authorRole)}",
                    color = colors.muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (post.hubName.isNotBlank()) {
                    WqPill(text = post.hubName, tint = colors.info)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = post.timeAgo,
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = post.title,
            color = colors.fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = post.body,
            color = colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
        )

        val rawMedia = post.videoUrl?.takeIf { it.isNotBlank() } ?: post.mediaUrls.firstOrNull()
        if (!rawMedia.isNullOrBlank()) {
            val resolvedUrl = resolvePostMediaUrl(rawMedia, nodeBaseUrl)
            val isVideo = !post.videoUrl.isNullOrBlank() ||
                post.postType.equals("VIDEO", ignoreCase = true) ||
                Regex("\\.(mp4|webm|ogg|mov)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(rawMedia) ||
                rawMedia.contains("type=video", ignoreCase = true)
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .background(Color.Black),
            ) {
                if (isVideo) {
                    WqPostVideoPlayer(videoUrl = resolvedUrl)
                } else {
                    AsyncImage(
                        model = resolvedUrl,
                        contentDescription = "Post attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = colors.border, thickness = 1.dp)
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleLike)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (post.isLiked) Icons.Filled.FilledFavorite else Icons.Outlined.Favorite,
                    contentDescription = if (post.isLiked) "Unlike" else "Like",
                    tint = if (post.isLiked) colors.destructive else colors.muted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = post.likesCount.toString(),
                    color = if (post.isLiked) colors.destructive else colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Comment,
                    contentDescription = "Comments",
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = post.commentsCount.toString(),
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            WqPill(
                text = verificationLabel(post.verificationLevel),
                tint = colors.subtle,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Hubs
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CommunityHubsScreen(
    viewModel: WqMainViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val community by viewModel.community.collectAsStateWithLifecycle()
    val nodeBaseUrl by viewModel.nodeBaseUrl.collectAsStateWithLifecycle()
    var selectedHubId by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedHub = community.hubs.find { it.id == selectedHubId }
    if (selectedHub != null) {
        CommunityHubDetailView(
            hub = selectedHub,
            posts = community.posts.filter { it.hubName.equals(selectedHub.name, ignoreCase = true) },
            nodeBaseUrl = nodeBaseUrl,
            onBack = { selectedHubId = null },
            onToggleJoin = { viewModel.toggleJoinHub(selectedHub.id) },
            onToggleLike = { postId -> viewModel.toggleLike(postId) },
            onCreateHubPost = { title, body ->
                viewModel.createPost(selectedHub.name, title, body)
            },
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                text = "Hubs",
                color = colors.fg,
                fontSize = 21.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = "Join the desks where the research actually lives.",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        WqSectionLabel(text = "Community Hubs • ${community.hubs.size}")
        if (community.hubs.isEmpty()) {
            WqEmptyMessage(text = "No hubs available right now.")
        } else {
            community.hubs.chunked(2).forEach { rowHubs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowHubs.forEach { hub ->
                        HubCard(
                            hub = hub,
                            onOpen = { selectedHubId = hub.id },
                            onToggleJoin = { viewModel.toggleJoinHub(hub.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowHubs.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityHubDetailView(
    hub: CommunityHub,
    posts: List<CommunityPost>,
    nodeBaseUrl: String,
    onBack: () -> Unit,
    onToggleJoin: () -> Unit,
    onToggleLike: (String) -> Unit,
    onCreateHubPost: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    var activeTab by rememberSaveable { mutableStateOf("chat_posts") }
    var showComposerDialog by remember { mutableStateOf(false) }
    var postTitle by remember { mutableStateOf("") }
    var postBody by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header with back button + Hub name
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to Hubs",
                    tint = colors.fg,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accentSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hub.name,
                    color = colors.fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatMembers(hub.memberCount)} members • ${hub.category.ifBlank { "Community" }}",
                    color = colors.muted,
                    fontSize = 10.sp,
                )
            }
        }

        // Scrollable tabs matching web mobile view: Chat & Posts | Members | Requests & Mods | Guidelines & About + Joined Group
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WqFilterChip(
                text = "Chat & Posts",
                selected = activeTab == "chat_posts",
                onClick = { activeTab = "chat_posts" },
            )
            WqFilterChip(
                text = "Members (${hub.memberCount})",
                selected = activeTab == "members",
                onClick = { activeTab = "members" },
            )
            WqFilterChip(
                text = "Requests & Mods",
                selected = activeTab == "mods",
                onClick = { activeTab = "mods" },
            )
            WqFilterChip(
                text = "Guidelines & About",
                selected = activeTab == "about",
                onClick = { activeTab = "about" },
            )
            // Joined Group / + Join Group right next to Guidelines & About
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (hub.isJoined) colors.elevated else colors.accent)
                    .border(
                        1.dp,
                        if (hub.isJoined) colors.border else colors.accent,
                        RoundedCornerShape(999.dp),
                    )
                    .clickable(onClick = onToggleJoin)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (hub.isJoined) "Joined Group" else "+ Join Group",
                    color = if (hub.isJoined) colors.fg else colors.onAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        when (activeTab) {
            "chat_posts" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Community Feed",
                            color = colors.fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${posts.size} posts in #${hub.name}",
                            color = colors.muted,
                            fontSize = 10.sp,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accent)
                            .clickable { showComposerDialog = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "New Hub Post",
                            tint = colors.onAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Post",
                            color = colors.onAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (posts.isEmpty()) {
                    WqEmptyMessage(text = "No posts in ${hub.name} yet. Tap Post to share an update.")
                } else {
                    posts.forEach { post ->
                        PostCard(
                            post = post,
                            nodeBaseUrl = nodeBaseUrl,
                            onToggleLike = { onToggleLike(post.id) },
                        )
                    }
                }
            }
            "members" -> {
                WqCard {
                    Text("COMMUNITY MEMBERS", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${formatMembers(hub.memberCount)} active members in ${hub.name}.",
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (hub.isJoined) "You are a member of this group." else "Join this group to participate and post updates.",
                        color = colors.muted,
                        fontSize = 11.sp,
                    )
                }
            }
            "mods" -> {
                WqCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REQUESTS & MODERATION", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "No pending join requests or flagged posts in ${hub.name}.",
                        color = colors.muted,
                        fontSize = 11.sp,
                    )
                }
            }
            else -> {
                WqCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.info, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("GUIDELINES & ABOUT", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = hub.description.ifBlank { "Dedicated White Quantex research & discussion hub." },
                        color = colors.fg,
                        fontSize = 12.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Keep research data-backed and respectful.\n• No spam, pump-and-dump solicitation, or off-topic promotions.",
                        color = colors.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }

    if (showComposerDialog) {
        AlertDialog(
            onDismissRequest = { showComposerDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.fg,
            textContentColor = colors.fg,
            title = {
                Text(
                    text = "Post in ${hub.name}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CommunityTextField(
                        value = postTitle,
                        onValueChange = { postTitle = it },
                        placeholder = "Headline or topic...",
                        singleLine = true,
                    )
                    CommunityTextField(
                        value = postBody,
                        onValueChange = { postBody = it },
                        placeholder = "Share an update, research note, or question...",
                        singleLine = false,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanTitle = postTitle.trim().ifBlank { "Update in ${hub.name}" }
                        val cleanBody = postBody.trim()
                        if (cleanBody.isNotBlank()) {
                            onCreateHubPost(cleanTitle, cleanBody)
                            postTitle = ""
                            postBody = ""
                            showComposerDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                ) {
                    Text("Publish Post", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showComposerDialog = false }) {
                    Text("Cancel", color = colors.muted)
                }
            },
        )
    }
}

@Composable
private fun HubCard(
    hub: CommunityHub,
    onOpen: () -> Unit,
    onToggleJoin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.accentSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            WqPill(text = hub.category.ifBlank { "Hub" }, tint = colors.info)
        }
        Text(
            text = hub.name,
            color = colors.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = hub.description,
            color = colors.muted,
            fontSize = 10.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${formatMembers(hub.memberCount)} members",
            color = colors.subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (hub.isJoined) colors.elevated else colors.accent)
                .border(
                    1.dp,
                    if (hub.isJoined) colors.border else colors.accent,
                    RoundedCornerShape(9.dp),
                )
                .clickable(onClick = onToggleJoin),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (hub.isJoined) "Joined" else "Join Hub",
                color = if (hub.isJoined) colors.muted else colors.onAccent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Network
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CommunityNetworkScreen(
    viewModel: WqMainViewModel,
    onOpenThread: ((String) -> Unit)? = null,
    onMessageMember: ((NetworkMember) -> Unit)? = null,
    onNavigateToAuth: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val community by viewModel.community.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var startingMessageMemberId by rememberSaveable { mutableStateOf<String?>(null) }
    var followLoadingMemberId by rememberSaveable { mutableStateOf<String?>(null) }

    val members = remember(community.members, query) {
        community.members.filter { member ->
            query.isBlank() ||
                member.name.contains(query.trim(), ignoreCase = true) ||
                member.handle.contains(query.trim(), ignoreCase = true) ||
                member.company.contains(query.trim(), ignoreCase = true) ||
                member.role.contains(query.trim(), ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", contentType = "header") {
            Column {
                Text(
                    text = "Network",
                    color = colors.fg,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Founders, investors and the desks behind the deals.",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        item(key = "search", contentType = "search") {
            WqSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search founders, investors, firms…",
            )
        }

        item(key = "section_label", contentType = "section_label") {
            WqSectionLabel(text = "Verified Members • ${members.size}")
        }

        if (members.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                WqEmptyMessage(text = "No members match this search.")
            }
        } else {
            items(
                items = members,
                key = { it.id.ifBlank { it.wqUserId } },
                contentType = { "member_card" }
            ) { member ->
                val isMsgLoading = startingMessageMemberId == member.id ||
                    (member.wqUserId.isNotBlank() && startingMessageMemberId == member.wqUserId)
                val isFolLoading = followLoadingMemberId == member.id ||
                    (member.wqUserId.isNotBlank() && followLoadingMemberId == member.wqUserId)
                MemberCard(
                    member = member,
                    isFollowing = member.isFollowing,
                    isFollowLoading = isFolLoading,
                    onToggleFollow = {
                        if (session?.hasIdentity != true) {
                            Toast.makeText(context, "Please sign in to follow members.", Toast.LENGTH_SHORT).show()
                            onNavigateToAuth?.invoke()
                        } else {
                            val targetId = member.wqUserId.ifBlank { member.id }
                            followLoadingMemberId = targetId
                            viewModel.toggleFollowMember(
                                member = member,
                                onDone = { success, msg ->
                                    followLoadingMemberId = null
                                    if (!success && !msg.isNullOrBlank()) {
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    },
                    isMessageLoading = isMsgLoading,
                    onMessage = {
                        if (session?.hasIdentity != true) {
                            Toast.makeText(context, "Please sign in to message members.", Toast.LENGTH_SHORT).show()
                            onNavigateToAuth?.invoke()
                        } else if (onMessageMember != null) {
                            onMessageMember(member)
                        } else {
                            val targetUserId = member.wqUserId.ifBlank { member.id }
                            startingMessageMemberId = targetUserId
                            val targetUsername = member.handle.replace("@", "")
                            viewModel.startChatConversation(
                                targetWqUserId = targetUserId,
                                targetUsername = targetUsername,
                                targetName = member.name,
                                onSuccess = { conversationId ->
                                    startingMessageMemberId = null
                                    onOpenThread?.invoke(conversationId)
                                },
                                onError = { errorMsg ->
                                    startingMessageMemberId = null
                                    Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MemberCard(
    member: NetworkMember,
    isFollowing: Boolean,
    isFollowLoading: Boolean = false,
    onToggleFollow: () -> Unit,
    isMessageLoading: Boolean = false,
    onMessage: () -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonogramAvatar(
                colorHex = avatarColor(member.name),
                label = initialsOf(member.name),
                size = 42.dp,
                textSize = 11.sp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = member.name,
                        color = colors.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    VerificationBadge(level = member.verificationLevel)
                }
                Text(
                    text = "${member.handle} • ${humanizeRole(member.role)}",
                    color = colors.muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (member.company.isNotBlank()) {
                    Text(
                        text = member.company,
                        color = colors.subtle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onMessage,
                enabled = !isMessageLoading,
                modifier = Modifier.size(32.dp),
            ) {
                if (isMessageLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Message,
                        contentDescription = "Message",
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isFollowing) colors.elevated else colors.accentSubtle)
                    .border(
                        1.dp,
                        if (isFollowing) colors.border else colors.accent.copy(alpha = 0.4f),
                        RoundedCornerShape(999.dp),
                    )
                    .clickable(enabled = !isFollowLoading, onClick = onToggleFollow)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                if (isFollowLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = if (isFollowing) colors.muted else colors.accent,
                    )
                } else {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        color = if (isFollowing) colors.muted else colors.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Create post
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CreatePostScreen(
    viewModel: WqMainViewModel,
    onPosted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val community by viewModel.community.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val postCreation by viewModel.postCreation.collectAsStateWithLifecycle()

    var selectedHub by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(community.hubs) {
        if (selectedHub.isBlank() && community.hubs.isNotEmpty()) {
            selectedHub = community.hubs.first().name
        }
    }
    LaunchedEffect(postCreation) {
        if (postCreation == true) {
            viewModel.consumePostCreation()
            title = ""
            body = ""
            onPosted()
        }
    }

    val canPublish = title.isNotBlank() && body.isNotBlank() && !auth.isLoading

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                text = "Create Post",
                color = colors.fg,
                fontSize = 21.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = "Publish research, a thesis or a founder update to a hub.",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        WqSectionLabel(text = "Choose a hub")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            community.hubs.forEach { hub ->
                WqFilterChip(
                    text = hub.name,
                    selected = selectedHub == hub.name,
                    onClick = { selectedHub = hub.name },
                )
            }
        }

        WqSectionLabel(text = "Post details")
        CommunityTextField(
            value = title,
            onValueChange = { if (it.length <= 140) title = it },
            placeholder = "Headline — e.g. NSE IPO: what the derivatives moat is worth",
            singleLine = true,
        )
        Text(
            text = "${title.length}/140 characters",
            color = colors.subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 2.dp),
        )

        CommunityTextField(
            value = body,
            onValueChange = { if (it.length <= 2800) body = it },
            placeholder = "Share the numbers, the thesis and what you are watching next…",
            singleLine = false,
        )
        Text(
            text = "${body.length}/2800 characters",
            color = colors.subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 2.dp),
        )

        Button(
            onClick = { viewModel.createPost(selectedHub, title, body) },
            enabled = canPublish,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
                disabledContainerColor = colors.elevated,
                disabledContentColor = colors.subtle,
            ),
        ) {
            Icon(
                imageVector = Icons.Outlined.Send,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Publish to ${selectedHub.ifBlank { "community" }}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(
            text = "Posts are attributed to your verified profile.",
            color = colors.subtle,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun CommunityTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
) {
    val colors = WqTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (singleLine) Modifier else Modifier.height(170.dp)),
        placeholder = {
            Text(
                text = placeholder,
                color = colors.subtle,
                fontSize = 12.sp,
            )
        },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 6,
        shape = RoundedCornerShape(14.dp),
        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.fg,
            unfocusedTextColor = colors.fg,
            focusedContainerColor = colors.elevated,
            unfocusedContainerColor = colors.elevated,
            cursorColor = colors.accent,
            focusedBorderColor = colors.accent.copy(alpha = 0.6f),
            unfocusedBorderColor = colors.border,
            focusedPlaceholderColor = colors.subtle,
            unfocusedPlaceholderColor = colors.subtle,
        ),
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun formatMembers(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

private val avatarPalette = listOf(
    "#0F766E",
    "#1E5AA8",
    "#7B2FF7",
    "#B35A00",
    "#AE282E",
    "#374151",
    "#0A7B83",
    "#5B2C83",
)

private fun avatarColor(seed: String): String =
    avatarPalette[abs(seed.hashCode()) % avatarPalette.size]

private fun verificationLabel(level: String): String = when (level.uppercase()) {
    "TIER_3" -> "Tier 3"
    "TIER_2" -> "Tier 2"
    "TIER_1" -> "Tier 1"
    else -> "Member"
}

private fun resolvePostMediaUrl(rawUrl: String, nodeBaseUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        return trimmed
    }
    val nodeRoot = nodeBaseUrl.trim().trimEnd('/')
        .removeSuffix("/api")
        .trimEnd('/')
    return when {
        trimmed.startsWith("/api/node/media/") ->
            "$nodeRoot/api/media/${trimmed.removePrefix("/api/node/media/")}"
        trimmed.startsWith("/") -> "$nodeRoot$trimmed"
        else -> "$nodeRoot/$trimmed"
    }
}

@Composable
private fun WqPostVideoPlayer(
    videoUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = WqTheme.colors
    var isActivated by remember(videoUrl) { mutableStateOf(false) }
    var isBuffering by remember(videoUrl) { mutableStateOf(false) }
    var isFullscreen by remember(videoUrl) { mutableStateOf(false) }

    if (!isActivated) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF0B0E14))
                .clickable { isActivated = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = "TAP TO PLAY",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            )
            IconButton(
                onClick = {
                    isActivated = true
                    isFullscreen = true
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fullscreen,
                    contentDescription = "Fullscreen video",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        return
    }

    val exoPlayer = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUrl))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = if (isFullscreen) null else exoPlayer
                    useController = true
                    setFullscreenButtonClickListener {
                        isFullscreen = true
                    }
                }
            },
            update = { view ->
                val targetPlayer = if (isFullscreen) null else exoPlayer
                if (view.player !== targetPlayer) {
                    view.player = targetPlayer
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (isBuffering && !isFullscreen) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(30.dp),
            )
        }
        if (!isFullscreen) {
            IconButton(
                onClick = { isFullscreen = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fullscreen,
                    contentDescription = "Fullscreen video",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val view = LocalView.current
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window

            DisposableEffect(dialogWindow) {
                dialogWindow?.let { window ->
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        window.attributes = window.attributes.apply {
                            layoutInDisplayCutoutMode =
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    val controller = WindowInsetsControllerCompat(window, view)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
                onDispose {
                    dialogWindow?.let { window ->
                        WindowInsetsControllerCompat(window, view)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            setFullscreenButtonClickListener {
                                isFullscreen = false
                            }
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .displayCutoutPadding()
                        .padding(top = 16.dp, end = 16.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FullscreenExit,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
