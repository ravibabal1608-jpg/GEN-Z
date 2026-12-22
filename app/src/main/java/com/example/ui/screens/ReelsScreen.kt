package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MusicPreviewPlayer
import com.example.data.PostEntity
import com.example.ui.components.*
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeTab
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeAccentPink
import com.example.ui.theme.VibePrimaryGradient
import kotlinx.coroutines.delay

@Composable
fun ReelsScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    val reels = remember(state.activePosts) {
        state.activePosts.filter { it.mediaType == "REEL" || it.mediaType == "VIDEO" }
            .ifEmpty { state.activePosts }
    }
    var commentsPost by remember { mutableStateOf<PostEntity?>(null) }
    var sharePost by remember { mutableStateOf<PostEntity?>(null) }
    var isMuted by remember { mutableStateOf(false) }

    if (reels.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No Reels yet", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(14.dp))
                VibeGradientButton(
                    text = "Upload a Reel",
                    onClick = { viewModel.selectTab(VibeTab.CREATE, "REEL") },
                    modifier = Modifier.width(180.dp)
                )
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { reels.size })
    val musicPlayer = remember { MusicPreviewPlayer() }
    DisposableEffect(Unit) {
        onDispose { musicPlayer.release() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().testTag("reels_pager")
        ) { page ->
            val reel = reels[page]
            val author = state.usersById[reel.authorId]
            val isActivePage = pagerState.currentPage == page
            var isPaused by remember(reel.id) { mutableStateOf(false) }
            var progress by remember(reel.id) { mutableFloatStateOf(0f) }
            var showHeart by remember { mutableStateOf(false) }

            val heartScale by animateFloatAsState(
                targetValue = if (showHeart) 1.2f else 0.65f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "reel_heart"
            )

            LaunchedEffect(isActivePage, isPaused, isMuted, reel.musicPreviewUrl) {
                if (!isActivePage) return@LaunchedEffect
                if (reel.musicPreviewUrl.isBlank()) {
                    musicPlayer.stop()
                } else if (isPaused) {
                    musicPlayer.pause()
                } else {
                    musicPlayer.play(
                        url = reel.musicPreviewUrl,
                        looping = true,
                        muted = isMuted
                    )
                }
            }
            LaunchedEffect(isMuted) {
                musicPlayer.setMuted(isMuted)
            }

            LaunchedEffect(isActivePage, isPaused) {
                if (!isActivePage || isPaused) return@LaunchedEffect
                while (true) {
                    delay(80)
                    val audioProg = if (reel.musicPreviewUrl.isNotBlank()) musicPlayer.progressFraction() else 0f
                    progress = if (audioProg > 0f) audioProg else (progress + 0.008f).let { if (it > 1f) 0f else it }
                }
            }
            LaunchedEffect(showHeart) {
                if (showHeart) { delay(650); showHeart = false }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(reel.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                viewModel.ensureLiked(reel)
                                showHeart = true
                            },
                            onTap = { isPaused = !isPaused }
                        )
                    }
            ) {
                if (isVideoFileUri(reel.mediaUri)) {
                    RealVideoPlayer(
                        mediaUri = reel.mediaUri,
                        isPlaying = isActivePage && !isPaused,
                        isMuted = isMuted,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    VibeMediaView(
                        mediaUri = reel.mediaUri,
                        contentDescription = reel.caption,
                        animateMotion = isActivePage && !isPaused,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Refined cinematic vignette scrims
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(290.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                )

                // Pause indicator
                if (isPaused) {
                    GlassCircleButton(
                        onClick = { isPaused = false },
                        size = 66.dp,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }

                AnimatedVisibility(
                    visible = showHeart,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier.size(92.dp).scale(heartScale)
                    )
                }

                // Glassmorphic right interaction rail
                val liked = state.isLiked(reel.id)
                val saved = state.isSaved(reel.id)
                val likes = state.likesCount(reel.id)
                val comments = state.commentsFor(reel.id).size
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlassCircleButton(onClick = { viewModel.toggleLike(reel) }) {
                            Icon(
                                imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Like reel",
                                tint = if (liked) VibeAccentPink else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("$likes", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlassCircleButton(onClick = { commentsPost = reel }) {
                            Icon(Icons.Outlined.ModeComment, contentDescription = "Comments", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("$comments", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                    GlassCircleButton(onClick = { sharePost = reel }) {
                        Icon(Icons.Outlined.Send, contentDescription = "Share reel", tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                    GlassCircleButton(onClick = { viewModel.toggleSave(reel.id) }) {
                        Icon(
                            imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "Save reel",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    GlassCircleButton(onClick = { isMuted = !isMuted }, size = 40.dp) {
                        Icon(
                            imageVector = if (isMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    SpinningMusicDisc(
                        avatarUri = reel.musicArtworkUrl.ifBlank { author?.avatarUri ?: "res:ic_vibe_icon_fg" },
                        spinning = isActivePage && !isPaused
                    )
                }

                // Bottom-left creator card & music pill
                if (author != null) {
                    val isSelf = state.currentUser?.id == author.id
                    val isFollowing = state.isFollowing(author.id)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.76f)
                            .padding(start = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            VibeAvatar(
                                avatarUri = author.avatarUri,
                                size = 38.dp,
                                hasUnseenStory = state.hasUnseenStory(author.id),
                                onClick = {
                                    if (isSelf) viewModel.selectTab(VibeTab.PROFILE)
                                    else viewModel.pushOverlay(VibeOverlay.UserProfile(author.id))
                                }
                            )
                            Text(author.username, color = Color.White, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            if (author.isVerified) VerifiedBadge(size = 14.dp)
                            if (!isSelf) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (isFollowing) Color.White.copy(alpha = 0.2f) else Color.White)
                                        .border(0.8.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                        .clickable { viewModel.toggleFollow(author.id) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isFollowing) "Following" else "Follow",
                                        color = if (isFollowing) Color.White else Color.Black,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                        if (reel.caption.isNotBlank()) {
                            Text(
                                text = reel.caption,
                                color = Color.White.copy(alpha = 0.94f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .border(0.7.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                            val audioLabel = when {
                                reel.musicTitle.isNotBlank() && reel.musicArtist.isNotBlank() ->
                                    "${reel.musicTitle} · ${reel.musicArtist}"
                                reel.musicTitle.isNotBlank() -> reel.musicTitle
                                else -> "Original Audio · ${author.username}"
                            }
                            Text(
                                text = audioLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Gradient progress scrubber bar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(VibePrimaryGradient)
                    )
                }
            }
        }

        // Top overlay header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reels",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.weight(1f)
            )
            GlassCircleButton(
                onClick = { viewModel.selectTab(VibeTab.CREATE, "REEL") },
                size = 42.dp
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = "Upload Reel", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }

    commentsPost?.let { post ->
        CommentsSheet(post = post, state = state, onDismiss = { commentsPost = null }, onSend = { viewModel.addComment(post, it) })
    }
    sharePost?.let { post ->
        ShareToDmSheet(post = post, state = state, onDismiss = { sharePost = null }, onShareTo = { viewModel.sharePostToUser(post, it); sharePost = null })
    }
}

@Composable
private fun SpinningMusicDisc(avatarUri: String, spinning: Boolean) {
    val angle = if (spinning) {
        val transition = rememberInfiniteTransition(label = "disc")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing), RepeatMode.Restart),
            label = "rotation"
        ).value
    } else 0f

    Box(
        modifier = Modifier
            .size(38.dp)
            .rotate(angle)
            .clip(CircleShape)
            .background(VibePrimaryGradient)
            .padding(2.dp)
            .clip(CircleShape)
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        VibeMediaView(
            mediaUri = avatarUri,
            contentDescription = "Audio track",
            modifier = Modifier.size(26.dp).clip(CircleShape)
        )
    }
}
