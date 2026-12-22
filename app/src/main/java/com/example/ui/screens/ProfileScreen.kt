package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ThemeMode
import com.example.data.UserEntity
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VibeAvatar
import com.example.ui.components.VibeGradientButton
import com.example.ui.components.VibeMediaView
import com.example.ui.components.VibeModernTextField
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeTab
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: String,
    isOverlay: Boolean,
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    if (isOverlay) BackHandler { viewModel.popOverlay() }
    val currentUser = state.currentUser ?: return
    val user = state.usersById[userId]
    if (user == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (isOverlay) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.popOverlay() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                    Text("Profile", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (!state.cloudConnected) {
                    CircularProgressIndicator()
                } else {
                    Text("Profile unavailable.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    val isSelf = user.id == currentUser.id
    val isFollowing = state.isFollowing(user.id)

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val userPosts = remember(state.activePosts, user.id) {
        state.activePosts.filter { it.authorId == user.id }
    }
    val userReels = remember(userPosts) {
        userPosts.filter { it.mediaType == "REEL" || it.mediaType == "VIDEO" }
    }
    val taggedOrSaved = remember(state.activePosts, state.saves, user) {
        if (isSelf) {
            val savedIds = state.saves.filter { it.userId == user.id }.map { it.postId }.toSet()
            state.activePosts.filter { it.id in savedIds || it.taggedUsernames.contains(user.username, ignoreCase = true) }
        } else {
            state.activePosts.filter { it.taggedUsernames.contains(user.username, ignoreCase = true) }
        }
    }

    val displayed = when (selectedTab) {
        1 -> userReels
        2 -> taggedOrSaved
        else -> userPosts
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(if (isOverlay) Modifier.navigationBarsPadding() else Modifier)
    ) {
        // Minimal top navigation bar
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isOverlay) {
                IconButton(onClick = { viewModel.popOverlay() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            } else {
                Spacer(Modifier.width(10.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (user.isPrivate) {
                    Icon(Icons.Outlined.Lock, contentDescription = "Private account", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = user.username,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                if (user.isVerified) VerifiedBadge(size = 16.dp)
            }
            if (isSelf) {
                IconButton(onClick = { viewModel.selectTab(VibeTab.CREATE, "POST") }) {
                    Icon(Icons.Outlined.AddBox, contentDescription = "Create post")
                }
                IconButton(
                    onClick = { showSettingsSheet = true },
                    modifier = Modifier.testTag("profile_settings_button")
                ) {
                    Icon(Icons.Outlined.Menu, contentDescription = "Settings and menu")
                }
            } else {
                IconButton(onClick = { showReportDialog = true }) {
                    Icon(Icons.Outlined.Flag, contentDescription = "Report user")
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Centered Luxury Profile Hero
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    VibeAccentPurple.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        VibeAvatar(
                            avatarUri = user.avatarUri,
                            size = 94.dp,
                            hasUnseenStory = state.hasUnseenStory(user.id),
                            isOnline = user.isOnline,
                            onClick = {
                                if (state.visibleStories().any { it.authorId == user.id }) {
                                    viewModel.pushOverlay(VibeOverlay.StoryViewer(user.id))
                                }
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = user.fullName,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            if (user.isVerified) VerifiedBadge(size = 16.dp)
                        }
                        if (user.bio.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = user.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        // Sophisticated Stats Card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatColumn(count = state.postsCount(user.id), label = "Posts", modifier = Modifier.weight(1f))
                            Box(modifier = Modifier.width(0.6.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            StatColumn(count = state.followersCount(user.id), label = "Followers", modifier = Modifier.weight(1f))
                            Box(modifier = Modifier.width(0.6.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            StatColumn(count = state.followingCount(user.id), label = "Following", modifier = Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Sleek Action Pill Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isSelf) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                        .clickable { showEditSheet = true }
                                        .testTag("edit_profile_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Edit Profile",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                if (user.isAdmin) {
                                    VibeGradientButton(
                                        text = "Admin",
                                        leadingIcon = Icons.Outlined.AdminPanelSettings,
                                        onClick = { viewModel.pushOverlay(VibeOverlay.AdminDashboard) },
                                        modifier = Modifier.weight(1f).height(46.dp).testTag("open_admin_button")
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                            .clickable { showSettingsSheet = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Settings",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            } else {
                                if (isFollowing) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                            .clickable { viewModel.toggleFollow(user.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Following", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    VibeGradientButton(
                                        text = "Follow",
                                        onClick = { viewModel.toggleFollow(user.id) },
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                        .clickable { viewModel.openChat(user.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Message", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // Tab switcher
            item {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        listOf(
                            Icons.Outlined.GridOn to "Posts",
                            Icons.Outlined.VideoLibrary to "Reels",
                            (if (isSelf) Icons.Outlined.BookmarkBorder else Icons.Outlined.PersonPin) to (if (isSelf) "Saved" else "Tagged")
                        ).forEachIndexed { idx, (icon, label) ->
                            val isSelected = selectedTab == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { selectedTab = idx },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(2.2.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent)
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (user.isPrivate && !isSelf && !isFollowing) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("This account is private", style = MaterialTheme.typography.titleMedium)
                        Text("Follow to see their posts and reels.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (displayed.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(42.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (selectedTab) {
                                1 -> "No Reels shared yet."
                                2 -> if (isSelf) "Saved & tagged posts appear here." else "No tagged posts yet."
                                else -> "No posts yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val rows = displayed.chunked(3)
                items(rows) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (i in 0 until 3) {
                            val post = row.getOrNull(i)
                            if (post != null) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.9f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.pushOverlay(VibeOverlay.PostDetail(post.id)) }
                                ) {
                                    VibeMediaView(
                                        mediaUri = post.mediaUri,
                                        contentDescription = post.caption,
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
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        EditProfileSheet(
            user = user,
            onDismiss = { showEditSheet = false },
            onSave = { fullName, username, bio, pickedAvatar, isPrivate ->
                viewModel.updateProfile(fullName, username, bio, user.avatarUri, pickedAvatar, isPrivate)
                showEditSheet = false
            }
        )
    }

    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Settings & appearance", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                        .forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = state.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                            ) {
                                Text(label)
                            }
                        }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                ListItem(
                    headlineContent = { Text("Admin dashboard", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Users, reports, content & platform controls") },
                    leadingContent = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null) },
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                        showSettingsSheet = false
                        viewModel.pushOverlay(VibeOverlay.AdminDashboard)
                    }
                )
                ListItem(
                    headlineContent = { Text("Log out", color = VibeDangerRed, fontWeight = FontWeight.SemiBold) },
                    leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = VibeDangerRed) },
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                        showSettingsSheet = false
                        viewModel.logout()
                    }.testTag("profile_logout_button")
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showReportDialog) {
        ReportDialog(
            title = "Report @${user.username}",
            onDismiss = { showReportDialog = false },
            onSubmit = { reason ->
                viewModel.reportTarget("USER", user.id, reason)
                showReportDialog = false
            }
        )
    }
}

@Composable
private fun StatColumn(count: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    user: UserEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Uri?, Boolean) -> Unit
) {
    var fullName by remember { mutableStateOf(user.fullName) }
    var username by remember { mutableStateOf(user.username) }
    var bio by remember { mutableStateOf(user.bio) }
    var isPrivate by remember { mutableStateOf(user.isPrivate) }
    var pickedAvatar by remember { mutableStateOf<Uri?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) pickedAvatar = it
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Edit Profile", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                VibeAvatar(avatarUri = pickedAvatar?.toString() ?: user.avatarUri, size = 64.dp)
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Change photo")
                }
            }
            VibeModernTextField(
                value = fullName,
                onValueChange = { fullName = it; formError = null },
                placeholder = "Full name",
                leadingIcon = Icons.Outlined.PersonOutline
            )
            VibeModernTextField(
                value = username,
                onValueChange = { username = it; formError = null },
                placeholder = "Username",
                leadingIcon = Icons.Outlined.AlternateEmail
            )
            VibeModernTextField(
                value = bio,
                onValueChange = { bio = it },
                placeholder = "Bio",
                singleLine = false,
                leadingIcon = Icons.Outlined.Edit
            )
            if (formError != null) {
                Text(
                    text = formError!!,
                    color = VibeDangerRed,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Private account", style = MaterialTheme.typography.titleSmall)
                    Text("Only followers can view your grid", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
            }
            VibeGradientButton(
                text = "Save Changes",
                onClick = {
                    val sanitized = username.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9._]"), "")
                    when {
                        fullName.trim().isBlank() -> formError = "Please enter your name."
                        sanitized.length < 3 -> formError = "Username must be at least 3 characters (a-z, 0-9, ., _)."
                        else -> onSave(fullName, sanitized, bio, pickedAvatar, isPrivate)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}
