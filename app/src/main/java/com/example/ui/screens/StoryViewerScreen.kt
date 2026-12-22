package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MusicPreviewPlayer
import com.example.ui.components.*
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeOnlineGreen
import com.example.ui.theme.VibePrimaryGradient
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerScreen(
    authorId: String,
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }

    val authorStories = remember(state.stories, authorId) {
        state.visibleStories().filter { it.authorId == authorId }.sortedBy { it.createdAt }
    }
    val author = state.usersById[authorId]
    var index by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var showViewers by remember { mutableStateOf(false) }
    val musicPlayer = remember { MusicPreviewPlayer() }

    DisposableEffect(Unit) {
        onDispose { musicPlayer.release() }
    }

    if (authorStories.isEmpty() || author == null) {
        LaunchedEffect(Unit) { viewModel.popOverlay() }
        return
    }

    val safeIndex = index.coerceIn(0, authorStories.lastIndex)
    val activeStory = authorStories[safeIndex]
    val viewers = state.viewersForStory(activeStory.id)
    val isOwnStory = state.currentUser?.id == author.id

    LaunchedEffect(activeStory.id) {
        progress = 0f
        viewModel.markStoryViewed(activeStory.id)
    }

    LaunchedEffect(activeStory.id, activeStory.musicPreviewUrl, isPaused, showViewers, isMuted) {
        if (activeStory.musicPreviewUrl.isBlank()) {
            musicPlayer.stop()
        } else if (isPaused || showViewers) {
            musicPlayer.pause()
        } else {
            musicPlayer.play(
                url = activeStory.musicPreviewUrl,
                looping = true,
                muted = isMuted
            )
        }
    }

    LaunchedEffect(activeStory.id, isPaused, showViewers) {
        if (isPaused || showViewers) return@LaunchedEffect
        val stepMs = 50L
        val totalMs = 5000L
        while (progress < 1f) {
            delay(stepMs)
            progress = (progress + stepMs.toFloat() / totalMs).coerceAtMost(1f)
        }
        if (safeIndex < authorStories.lastIndex) index = safeIndex + 1
        else viewModel.popOverlay()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isVideoFileUri(activeStory.mediaUri)) {
            RealVideoPlayer(
                mediaUri = activeStory.mediaUri,
                isPlaying = !isPaused && !showViewers,
                isMuted = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            VibeMediaView(
                mediaUri = activeStory.mediaUri,
                contentDescription = activeStory.caption.ifBlank { "Story" },
                animateMotion = !isPaused,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Tap navigation surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeIndex, authorStories.size) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width / 3f) {
                                if (safeIndex > 0) index = safeIndex - 1
                            } else {
                                if (safeIndex < authorStories.lastIndex) index = safeIndex + 1
                                else viewModel.popOverlay()
                            }
                        }
                    )
                }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(190.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                authorStories.forEachIndexed { idx, _ ->
                    val fill = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> progress
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fill)
                                .background(Color.White)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                VibeAvatar(avatarUri = author.avatarUri, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(author.username, color = Color.White, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        if (author.isVerified) VerifiedBadge(size = 13.dp)
                        Text(formatRelativeTime(activeStory.createdAt), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
                    }
                    if (activeStory.isPrivateOnly) {
                        Text("Close friends", color = VibeOnlineGreen, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (activeStory.musicPreviewUrl.isNotBlank()) {
                    GlassCircleButton(onClick = { isMuted = !isMuted }, size = 38.dp) {
                        Icon(
                            imageVector = if (isMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                            contentDescription = if (isMuted) "Unmute story" else "Mute story",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                GlassCircleButton(onClick = { viewModel.popOverlay() }, size = 38.dp) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close story", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            if (activeStory.musicTitle.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.44f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                        .clickable { if (activeStory.musicPreviewUrl.isNotBlank()) isMuted = !isMuted }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeStory.musicArtworkUrl.isNotBlank()) {
                        VibeMediaView(
                            mediaUri = activeStory.musicArtworkUrl,
                            contentDescription = activeStory.musicTitle,
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                        )
                    } else {
                        Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    val trackText = if (activeStory.musicArtist.isNotBlank()) {
                        "${activeStory.musicTitle} · ${activeStory.musicArtist}"
                    } else activeStory.musicTitle
                    Text(
                        text = trackText,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeStory.caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = activeStory.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            if (isOwnStory) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
                        .clickable { showViewers = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("${viewers.size} ${if (viewers.size == 1) "viewer" else "viewers"}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VibeModernTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = "Reply to ${author.username}...",
                        darkSurface = true,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(VibePrimaryGradient)
                            .clickable {
                                if (replyText.isNotBlank()) {
                                    viewModel.replyToStory(activeStory, replyText)
                                    replyText = ""
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Send, contentDescription = "Send story reply", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    if (showViewers) {
        ModalBottomSheet(onDismissRequest = { showViewers = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
                Text("Story viewers (${viewers.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(10.dp))
                if (viewers.isEmpty()) {
                    Text("No views yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(viewers, key = { it.id }) { viewer ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VibeAvatar(avatarUri = viewer.avatarUri, size = 40.dp)
                                Column {
                                    Text(viewer.fullName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${viewer.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
