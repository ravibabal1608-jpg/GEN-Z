package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MusicPreviewPlayer
import com.example.data.MusicRepository
import com.example.data.MusicTrack
import com.example.ui.theme.VibeAccentPink
import com.example.ui.theme.VibePrimaryGradient
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPickerSheet(
    selectedTrack: MusicTrack?,
    onSelect: (MusicTrack?) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("Trending") }
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val previewPlayer = remember { MusicPreviewPlayer() }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var isBufferingId by remember { mutableStateOf<String?>(null) }
    var playProgress by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.release() }
    }

    // Progress polling while previewing
    LaunchedEffect(playingTrackId) {
        if (playingTrackId == null) {
            playProgress = 0f
            return@LaunchedEffect
        }
        while (playingTrackId != null) {
            playProgress = previewPlayer.progressFraction()
            delay(150)
        }
    }

    // Debounced live iTunes Search API call (legal 30-second previews)
    LaunchedEffect(query, selectedGenre) {
        isLoading = true
        errorMessage = null
        val effectiveQuery = if (query.isBlank()) {
            MusicRepository.trendingQueries.firstOrNull { it.first == selectedGenre }?.second
                ?: "indie pop acoustic"
        } else {
            delay(350)
            query
        }
        MusicRepository.searchTracks(effectiveQuery)
            .onSuccess { list ->
                tracks = list
                if (list.isEmpty()) errorMessage = "No playable previews found. Try another search."
            }
            .onFailure {
                tracks = MusicRepository.fallbackTracks
                errorMessage = "Showing offline VIBE original audio (connect to internet for 30s song previews)."
            }
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = {
            previewPlayer.stop()
            onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Music",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "Official 30s previews · tap play to listen",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedTrack != null) {
                    TextButton(
                        onClick = {
                            previewPlayer.stop()
                            onSelect(null)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("music_remove_button")
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            VibeModernTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search songs, artists, moods...",
                leadingIcon = Icons.Outlined.Search,
                trailing = if (query.isNotBlank()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                modifier = Modifier.testTag("music_search_input")
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(MusicRepository.trendingQueries, key = { it.first }) { (label, _) ->
                    val active = query.isBlank() && selectedGenre == label
                    FilterChip(
                        selected = active,
                        onClick = {
                            query = ""
                            selectedGenre = label
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        val isSelected = selectedTrack?.id == track.id
                        val isPlaying = playingTrackId == track.id
                        val isBuffering = isBufferingId == track.id
                        TrackRow(
                            track = track,
                            isSelected = isSelected,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            progress = if (isPlaying) playProgress else 0f,
                            onTogglePlay = {
                                if (track.previewUrl.isBlank()) return@TrackRow
                                if (isPlaying || isBuffering) {
                                    previewPlayer.stop()
                                    playingTrackId = null
                                    isBufferingId = null
                                } else {
                                    isBufferingId = track.id
                                    playingTrackId = null
                                    previewPlayer.play(
                                        url = track.previewUrl,
                                        looping = false,
                                        muted = false,
                                        onPrepared = {
                                            isBufferingId = null
                                            playingTrackId = track.id
                                        },
                                        onCompleted = {
                                            playingTrackId = null
                                            playProgress = 0f
                                        },
                                        onError = {
                                            isBufferingId = null
                                            playingTrackId = null
                                        }
                                    )
                                }
                            },
                            onSelect = {
                                previewPlayer.stop()
                                onSelect(track)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: MusicTrack,
    isSelected: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onSelect: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
            .border(
                width = if (isSelected) 1.4.dp else 0.6.dp,
                color = if (isSelected) VibeAccentPink else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("music_track_${track.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    VibeMediaView(
                        mediaUri = track.artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = if (track.isOriginal) "Original" else "30s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (track.previewUrl.isNotBlank()) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("music_play_${track.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (isPlaying) VibeAccentPink
                                else MaterialTheme.colorScheme.background
                            )
                            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                tint = if (isPlaying) Color.White else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(VibePrimaryGradient)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isSelected) "Added" else "Use",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        if (isPlaying) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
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
}
