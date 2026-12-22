package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MusicTrack
import com.example.ui.components.MusicPickerSheet
import com.example.ui.components.RealVideoPlayer
import com.example.ui.components.VibeGradientButton
import com.example.ui.components.VibeMediaView
import com.example.ui.components.VibeModernTextField
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeAccentPink
import com.example.ui.theme.VibeOnlineGreen

@Composable
fun CreateScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    val context = LocalContext.current
    var mode by remember(state.selectedCreateMode) { mutableStateOf(state.selectedCreateMode) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var isPickedVideo by remember { mutableStateOf(false) }
    val presets = listOf("res:img_post_city", "res:img_post_coffee", "res:img_post_coast", "res:img_post_studio")
    var selectedPreset by remember { mutableStateOf(presets.first()) }
    var caption by remember { mutableStateOf("") }
    var hashtags by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var musicTitle by remember { mutableStateOf("") }
    var selectedMusic by remember { mutableStateOf<MusicTrack?>(null) }
    var showMusicPicker by remember { mutableStateOf(false) }
    var isPrivateStory by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            val mime = context.contentResolver.getType(uri) ?: ""
            isPickedVideo = mime.startsWith("video")
        }
    }

    val maxCaption = state.settings["max_caption_length"]?.toIntOrNull() ?: 280

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Create",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.weight(1f)
            )
            VibeGradientButton(
                text = if (mode == "STORY") "Share Story" else "Publish",
                isLoading = state.isUploading,
                onClick = {
                    viewModel.publishMedia(
                        mode = mode,
                        pickedUri = pickedUri,
                        isPickedVideo = isPickedVideo,
                        fallbackResUri = selectedPreset,
                        caption = caption,
                        musicTitle = selectedMusic?.title ?: musicTitle,
                        selectedMusic = selectedMusic,
                        hashtags = hashtags,
                        location = location,
                        isPrivateStory = isPrivateStory,
                        onDone = {
                            caption = ""
                            hashtags = ""
                            location = ""
                            musicTitle = ""
                            selectedMusic = null
                            pickedUri = null
                            isPickedVideo = false
                            isPrivateStory = false
                        }
                    )
                },
                modifier = Modifier.width(126.dp).height(44.dp).testTag("create_publish_button")
            )
        }

        // Sleek Pill Mode Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("POST" to "Post", "REEL" to "Reel", "STORY" to "Story").forEach { (key, label) ->
                val selected = mode == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MaterialTheme.colorScheme.background else Color.Transparent)
                        .clickable { mode = key }
                        .testTag("create_mode_${key.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Media preview canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(22.dp))
                .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    val req = if (mode == "REEL") {
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    } else {
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    }
                    mediaPicker.launch(req)
                }
        ) {
            if (pickedUri != null && isPickedVideo) {
                RealVideoPlayer(
                    mediaUri = pickedUri.toString(),
                    isPlaying = true,
                    isMuted = true,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                VibeMediaView(
                    mediaUri = pickedUri?.toString() ?: selectedPreset,
                    contentDescription = "Selected media preview",
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(
                    text = if (mode == "REEL") "Pick video" else "Pick media",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        if (pickedUri == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Curated covers", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(presets) { preset ->
                        val isSelected = selectedPreset == preset
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.6.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedPreset = preset }
                        ) {
                            VibeMediaView(mediaUri = preset, contentDescription = "Cover preset", modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            VibeModernTextField(
                value = caption,
                onValueChange = { if (it.length <= maxCaption) caption = it },
                placeholder = if (mode == "STORY") "Add a caption to your story..." else "Write a caption...",
                leadingIcon = Icons.Outlined.Edit,
                singleLine = false,
                modifier = Modifier.testTag("create_caption_input")
            )
            Text(
                text = "${caption.length}/$maxCaption",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End).padding(end = 6.dp)
            )
        }

        if (mode != "STORY") {
            VibeModernTextField(
                value = hashtags,
                onValueChange = { hashtags = it },
                placeholder = "Hashtags (#city #design)",
                leadingIcon = Icons.Outlined.Tag
            )
            VibeModernTextField(
                value = location,
                onValueChange = { location = it },
                placeholder = "Add location",
                leadingIcon = Icons.Outlined.LocationOn
            )
        }

        if (mode == "REEL" || mode == "STORY") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = if (selectedMusic != null) 1.2.dp else 0.6.dp,
                        color = if (selectedMusic != null) VibeAccentPink else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { showMusicPicker = true }
                    .padding(horizontal = 12.dp, vertical = 11.dp)
                    .testTag("create_music_picker_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    val art = selectedMusic?.artworkUrl.orEmpty()
                    if (art.isNotBlank()) {
                        VibeMediaView(
                            mediaUri = art,
                            contentDescription = "Selected track artwork",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = if (selectedMusic != null) VibeAccentPink else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedMusic?.title ?: "Add music",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                    Text(
                        text = selectedMusic?.let {
                            if (it.isOriginal) "${it.artist} · Original" else "${it.artist} · 30s preview"
                        } ?: "Search legal 30s song previews",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (selectedMusic != null) {
                    IconButton(
                        onClick = { selectedMusic = null; musicTitle = "" },
                        modifier = Modifier.testTag("create_music_clear_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove music", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (mode == "STORY") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = if (isPrivateStory) VibeOnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Close friends only", style = MaterialTheme.typography.titleSmall)
                    Text("Automatically disappears after 24 hours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isPrivateStory, onCheckedChange = { isPrivateStory = it })
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showMusicPicker) {
        MusicPickerSheet(
            selectedTrack = selectedMusic,
            onSelect = { track ->
                selectedMusic = track
                musicTitle = track?.title.orEmpty()
            },
            onDismiss = { showMusicPicker = false }
        )
    }
}
