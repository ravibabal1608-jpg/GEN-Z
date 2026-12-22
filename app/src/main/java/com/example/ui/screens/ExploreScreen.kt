package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PostEntity
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VibeAvatar
import com.example.ui.components.VibeMediaView
import com.example.ui.components.VibeModernTextField
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeTab
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibePrimaryGradient

@Composable
fun ExploreScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("All") }

    val tags = listOf("All", "Reels", "#city", "#coffee", "#design", "#coast", "#travel")
    val q = query.trim().lowercase().removePrefix("@").trim()

    val matchingUsers = remember(state.users, q, state.currentUser) {
        val activeUsers = state.users.filter { !it.isSuspended }
        if (q.isBlank()) {
            activeUsers.filter { it.id != state.currentUser?.id }
        } else {
            activeUsers.filter {
                it.id != state.currentUser?.id && (
                    it.username.lowercase().contains(q) ||
                        it.fullName.lowercase().contains(q) ||
                        it.bio.lowercase().contains(q)
                    )
            }
        }
    }

    val filteredPosts = remember(state.activePosts, q, selectedTag, state.likes) {
        state.activePosts
            .filter { post ->
                val matchesQuery = q.isBlank() ||
                    post.caption.lowercase().contains(q) ||
                    post.hashtags.lowercase().contains(q) ||
                    post.location.lowercase().contains(q) ||
                    (state.usersById[post.authorId]?.username?.lowercase()?.contains(q) == true)
                val matchesTag = when (selectedTag) {
                    "All" -> true
                    "Reels" -> post.mediaType == "REEL" || post.mediaType == "VIDEO"
                    else -> post.hashtags.lowercase().contains(selectedTag.lowercase()) ||
                        post.caption.lowercase().contains(selectedTag.removePrefix("#").lowercase())
                }
                matchesQuery && matchesTag
            }
            .sortedByDescending { state.likesCount(it.id) }
    }

    val trendingReels = remember(state.activePosts) {
        state.activePosts.filter { it.mediaType == "REEL" }.sortedByDescending { state.likesCount(it.id) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            VibeModernTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search creators, #tags, places",
                leadingIcon = Icons.Outlined.Search,
                trailing = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                modifier = Modifier.testTag("explore_search_input")
            )
        }

        // Sleek pill filters
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(tags) { tag ->
                val isSelected = selectedTag == tag
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            0.6.dp,
                            if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(22.dp)
                        )
                        .clickable { selectedTag = tag }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("explore_chip_${tag.removePrefix("#")}")
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (q.isBlank()) "Suggested creators" else "Creators (${matchingUsers.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    if (state.isRefreshingUsers) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 14.dp).size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(
                            onClick = { viewModel.refreshUsers() },
                            modifier = Modifier.testTag("explore_refresh_users_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh creators",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (matchingUsers.isEmpty()) {
                    Text(
                        text = if (!state.cloudConnected) "Syncing creators from cloud..." else "No matching creators found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(matchingUsers, key = { it.id }) { user ->
                            val isFollowing = state.isFollowing(user.id)
                            Column(
                                modifier = Modifier
                                    .width(148.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                    .clickable { viewModel.pushOverlay(VibeOverlay.UserProfile(user.id)) }
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                VibeAvatar(avatarUri = user.avatarUri, size = 58.dp, isOnline = user.isOnline)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = user.username,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.isVerified) VerifiedBadge(size = 12.dp)
                                }
                                Text(
                                    text = user.fullName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (isFollowing) Modifier
                                                .background(MaterialTheme.colorScheme.surface)
                                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                            else Modifier.background(VibePrimaryGradient)
                                        )
                                        .clickable { viewModel.toggleFollow(user.id) }
                                        .testTag("explore_follow_${user.username}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isFollowing) "Following" else "Follow",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (q.isBlank() && selectedTag == "All" && trendingReels.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Trending Reels",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(trendingReels, key = { "tr_${it.id}" }) { reel ->
                            Box(
                                modifier = Modifier
                                    .width(134.dp)
                                    .height(202.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { viewModel.selectTab(VibeTab.REELS) }
                            ) {
                                VibeMediaView(
                                    mediaUri = reel.mediaUri,
                                    contentDescription = reel.caption,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("${state.likesCount(reel.id)}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            if (filteredPosts.isEmpty()) {
                item {
                    Text(
                        text = "No posts match \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                val rows = filteredPosts.chunked(3)
                items(rows) { rowPosts ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (i in 0 until 3) {
                            val post = rowPosts.getOrNull(i)
                            if (post != null) {
                                ExploreGridTile(
                                    post = post,
                                    modifier = Modifier.weight(1f).aspectRatio(0.95f),
                                    onClick = { viewModel.pushOverlay(VibeOverlay.PostDetail(post.id)) }
                                )
                            } else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreGridTile(
    post: PostEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        VibeMediaView(
            mediaUri = post.mediaUri,
            contentDescription = post.caption.ifBlank { "Explore post" },
            modifier = Modifier.fillMaxSize()
        )
        if (post.mediaType == "REEL" || post.mediaType == "VIDEO") {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(3.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Reel", tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
    }
}
