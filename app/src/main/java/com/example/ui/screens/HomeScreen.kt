package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PostEntity
import com.example.data.ThemeMode
import com.example.data.UserEntity
import com.example.ui.components.*
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeTab
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    val currentUser = state.currentUser ?: return
    val listState = rememberLazyListState()
    var loadedLimit by remember { mutableIntStateOf(6) }
    var commentsPost by remember { mutableStateOf<PostEntity?>(null) }
    var sharePost by remember { mutableStateOf<PostEntity?>(null) }
    var reportPost by remember { mutableStateOf<PostEntity?>(null) }

    val feedPosts = remember(state.activePosts, loadedLimit) {
        state.activePosts.take(loadedLimit)
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= feedPosts.size - 1 && loadedLimit < state.activePosts.size
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            delay(220)
            loadedLimit += 5
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Refined Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VibeWordmark(modifier = Modifier.weight(1f), fontSizeSp = 24f)

            HeaderIconAction(
                icon = when (state.themeMode) {
                    ThemeMode.LIGHT -> Icons.Outlined.LightMode
                    ThemeMode.DARK -> Icons.Outlined.DarkMode
                    ThemeMode.SYSTEM -> Icons.Outlined.Contrast
                },
                contentDescription = "Switch theme",
                tag = "home_theme_button",
                badgeCount = 0,
                onClick = { viewModel.cycleTheme() }
            )
            Spacer(Modifier.width(4.dp))
            HeaderIconAction(
                icon = Icons.Outlined.FavoriteBorder,
                contentDescription = "Notifications",
                tag = "home_notifications_button",
                badgeCount = state.unreadNotificationsCount,
                onClick = { viewModel.pushOverlay(VibeOverlay.Notifications) }
            )
            Spacer(Modifier.width(4.dp))
            HeaderIconAction(
                icon = Icons.Outlined.ChatBubbleOutline,
                contentDescription = "Messages",
                tag = "home_messages_button",
                badgeCount = state.unreadMessagesCount,
                onClick = { viewModel.pushOverlay(VibeOverlay.Messages) }
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Stories Tray
            item(key = "stories_tray") {
                StoriesTray(
                    currentUser = currentUser,
                    state = state,
                    onAddStory = { viewModel.selectTab(VibeTab.CREATE, "STORY") },
                    onOpenStory = { authorId -> viewModel.pushOverlay(VibeOverlay.StoryViewer(authorId)) }
                )
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
            }

            if (feedPosts.isEmpty()) {
                item {
                    EmptyFeedPlaceholder(onCreate = { viewModel.selectTab(VibeTab.CREATE, "POST") })
                }
            } else {
                items(feedPosts, key = { it.id }) { post ->
                    val author = state.usersById[post.authorId] ?: return@items
                    FeedPostCard(
                        post = post,
                        author = author,
                        isSelf = author.id == currentUser.id,
                        isFollowing = state.isFollowing(author.id),
                        isLiked = state.isLiked(post.id),
                        likesCount = state.likesCount(post.id),
                        commentsCount = state.commentsFor(post.id).size,
                        isSaved = state.isSaved(post.id),
                        onAuthorClick = {
                            if (author.id == currentUser.id) viewModel.selectTab(VibeTab.PROFILE)
                            else viewModel.pushOverlay(VibeOverlay.UserProfile(author.id))
                        },
                        onFollowClick = { viewModel.toggleFollow(author.id) },
                        onLikeClick = { viewModel.toggleLike(post) },
                        onDoubleTapLike = { viewModel.ensureLiked(post) },
                        onCommentClick = { commentsPost = post },
                        onShareClick = { sharePost = post },
                        onSaveClick = { viewModel.toggleSave(post.id) },
                        onReportClick = { reportPost = post },
                        onOpenReel = { viewModel.selectTab(VibeTab.REELS) }
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }

    commentsPost?.let { post ->
        CommentsSheet(
            post = post,
            state = state,
            onDismiss = { commentsPost = null },
            onSend = { text -> viewModel.addComment(post, text) }
        )
    }

    sharePost?.let { post ->
        ShareToDmSheet(
            post = post,
            state = state,
            onDismiss = { sharePost = null },
            onShareTo = { peerId ->
                viewModel.sharePostToUser(post, peerId)
                sharePost = null
            }
        )
    }

    reportPost?.let { post ->
        ReportDialog(
            title = "Report post",
            onDismiss = { reportPost = null },
            onSubmit = { reason ->
                viewModel.reportTarget("POST", post.id, reason)
                reportPost = null
            }
        )
    }
}

@Composable
private fun HeaderIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tag: String,
    badgeCount: Int,
    onClick: () -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(23.dp)
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 7.dp)
                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                    .clip(CircleShape)
                    .background(VibePrimaryGradient)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun StoriesTray(
    currentUser: UserEntity,
    state: VibeUiState,
    onAddStory: () -> Unit,
    onOpenStory: (String) -> Unit
) {
    val visibleAuthors = state.storyAuthorsOrdered()
    val myHasStory = visibleAuthors.any { it.id == currentUser.id }
    val others = visibleAuthors.filter { it.id != currentUser.id }

    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "my_story") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(74.dp)
                    .clickable { if (myHasStory) onOpenStory(currentUser.id) else onAddStory() }
                    .testTag("story_your_story")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    VibeAvatar(
                        avatarUri = currentUser.avatarUri,
                        size = 62.dp,
                        hasUnseenStory = myHasStory,
                        contentDescription = "Your story"
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-1).dp, y = (-1).dp)
                            .size(23.dp)
                            .clip(CircleShape)
                            .background(VibePrimaryGradient)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .clickable(onClick = onAddStory),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add story",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your story",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(others, key = { it.id }) { author ->
            val unseen = state.hasUnseenStory(author.id)
            val isPrivate = state.visibleStories().any { it.authorId == author.id && it.isPrivateOnly }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(74.dp)
                    .clickable { onOpenStory(author.id) }
                    .testTag("story_${author.username}")
            ) {
                VibeAvatar(
                    avatarUri = author.avatarUri,
                    size = 62.dp,
                    hasUnseenStory = unseen,
                    hasSeenStory = !unseen,
                    isPrivateStory = isPrivate,
                    contentDescription = "${author.username}'s story"
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = author.username,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unseen) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FeedPostCard(
    post: PostEntity,
    author: UserEntity,
    isSelf: Boolean,
    isFollowing: Boolean,
    isLiked: Boolean,
    likesCount: Int,
    commentsCount: Int,
    isSaved: Boolean,
    onAuthorClick: () -> Unit,
    onFollowClick: () -> Unit,
    onLikeClick: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit,
    onReportClick: () -> Unit,
    onOpenReel: () -> Unit
) {
    var showHeartBurst by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.18f else 0.65f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "heart_burst"
    )
    val likeIconScale by animateFloatAsState(
        targetValue = if (isLiked) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "like_pop"
    )

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650)
            showHeartBurst = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        // Post header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VibeAvatar(
                avatarUri = author.avatarUri,
                size = 38.dp,
                contentDescription = author.username,
                onClick = onAuthorClick
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onAuthorClick)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = author.username,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (author.isVerified) VerifiedBadge(size = 14.dp)
                }
                val metaText = listOf(post.location, "${formatRelativeTime(post.createdAt)} ago")
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isSelf && !isFollowing) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onFollowClick)
                        .testTag("follow_post_${post.id}")
                ) {
                    Text(
                        text = "Follow",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = VibeVerifiedBlue,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Outlined.MoreHoriz,
                        contentDescription = "Post options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!isSelf) {
                        DropdownMenuItem(
                            text = { Text(if (isFollowing) "Unfollow" else "Follow") },
                            onClick = { menuExpanded = false; onFollowClick() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Share") },
                        onClick = { menuExpanded = false; onShareClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Report post") },
                        onClick = { menuExpanded = false; onReportClick() }
                    )
                }
            }
        }

        // Edge-rounded editorial media canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .aspectRatio(if (post.mediaType == "REEL") 0.82f else 0.94f)
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(post.id) {
                    detectTapGestures(
                        onDoubleTap = {
                            onDoubleTapLike()
                            showHeartBurst = true
                        },
                        onTap = {
                            if (post.mediaType == "REEL") onOpenReel()
                        }
                    )
                }
        ) {
            if (isVideoFileUri(post.mediaUri)) {
                RealVideoPlayer(
                    mediaUri = post.mediaUri,
                    isPlaying = true,
                    isMuted = true,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                VibeMediaView(
                    mediaUri = post.mediaUri,
                    contentDescription = post.caption.ifBlank { "Post by ${author.username}" },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (post.mediaType == "REEL" || post.mediaType == "VIDEO") {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.52f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (post.mediaType == "REEL") "Reel" else "Video",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showHeartBurst,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(86.dp).scale(heartScale)
                )
            }
        }

        // Refined Action Row with inline counts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onLikeClick)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("like_post_${post.id}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) VibeAccentPink else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(23.dp).scale(likeIconScale)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = likesCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCommentClick)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("comment_post_${post.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ModeComment,
                    contentDescription = "Comments",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = commentsCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onShareClick,
                modifier = Modifier.testTag("share_post_${post.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Send,
                    contentDescription = "Share post",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = onSaveClick,
                modifier = Modifier.testTag("save_post_${post.id}")
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isSaved) "Remove bookmark" else "Save post",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // Caption & quick comment prompt
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            if (post.caption.isNotBlank()) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(author.username)
                            append("  ")
                        }
                        append(post.caption)
                        if (post.hashtags.isNotBlank() && !post.caption.contains("#")) {
                            append("  ")
                            withStyle(SpanStyle(color = VibeVerifiedBlue, fontWeight = FontWeight.Medium)) {
                                append(post.hashtags)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCommentClick)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (commentsCount > 0) "View all $commentsCount comments" else "Add a comment...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    post: PostEntity,
    state: VibeUiState,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val comments = state.commentsFor(post.id)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Comments",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (comments.isEmpty()) {
                    item {
                        Text(
                            text = "No comments yet. Be the first to share a thought.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(comments, key = { it.id }) { comment ->
                        val author = state.usersById[comment.authorId]
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VibeAvatar(avatarUri = author?.avatarUri ?: "res:img_post_studio", size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(author?.username ?: "user", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    Text(formatRelativeTime(comment.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VibeModernTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = "Add a comment...",
                    modifier = Modifier.weight(1f).testTag("comment_input")
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(VibePrimaryGradient)
                        .clickable {
                            if (draft.isNotBlank()) {
                                onSend(draft)
                                draft = ""
                            }
                        }
                        .testTag("comment_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Send comment", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareToDmSheet(
    post: PostEntity,
    state: VibeUiState,
    onDismiss: () -> Unit,
    onShareTo: (String) -> Unit
) {
    val peers = state.users.filter { it.id != state.currentUser?.id && !it.isSuspended }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "Send to a friend",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(12.dp))
            peers.forEach { peer ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onShareTo(peer.id) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VibeAvatar(avatarUri = peer.avatarUri, size = 44.dp, isOnline = peer.isOnline)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(peer.fullName, style = MaterialTheme.typography.titleSmall)
                            if (peer.isVerified) VerifiedBadge(size = 13.dp)
                        }
                        Text("@${peer.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(VibePrimaryGradient)
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    ) {
                        Text("Send", color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun ReportDialog(
    title: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val reasons = listOf("Spam or misleading", "Harassment or hate speech", "Inappropriate content", "Impersonation")
    var selected by remember { mutableStateOf(reasons.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                reasons.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = reason }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == reason, onClick = { selected = reason })
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(selected) }) { Text("Submit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EmptyFeedPlaceholder(onCreate: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.CameraAlt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("Your feed is quiet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("Share a photo or reel to kick things off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        VibeGradientButton(text = "Create post", onClick = onCreate, modifier = Modifier.width(180.dp))
    }
}
