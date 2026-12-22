package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VibeAvatar
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeDangerRed
import com.example.ui.theme.VibeOnlineGreen
import com.example.ui.theme.VibeVerifiedBlue

@Composable
fun AdminDashboardScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }
    var tab by remember { mutableIntStateOf(0) }

    val openReportsCount = state.reports.count { it.status == "OPEN" }
    val suspendedCount = state.users.count { it.isSuspended }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.popOverlay() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text("Admin Console", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KpiCard("Users", state.users.size.toString(), Modifier.weight(1f))
            KpiCard("Posts", state.allPostsAdmin.size.toString(), Modifier.weight(1f))
            KpiCard("Reports", openReportsCount.toString(), Modifier.weight(1f), highlight = openReportsCount > 0)
            KpiCard("Blocked", suspendedCount.toString(), Modifier.weight(1f))
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Reports", "Users", "Content", "Settings").forEachIndexed { idx, label ->
                val selected = tab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) MaterialTheme.colorScheme.background else Color.Transparent)
                        .clickable { tab = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0 -> {
                    if (state.reports.isEmpty()) {
                        item { Text("No reports filed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        items(state.reports, key = { it.id }) { report ->
                            val reporter = state.usersById[report.reporterId]?.username ?: "user"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${report.targetType} · ${report.targetId}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (report.status == "OPEN") VibeDangerRed.copy(alpha = 0.16f) else VibeOnlineGreen.copy(alpha = 0.16f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            report.status,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (report.status == "OPEN") VibeDangerRed else VibeOnlineGreen
                                        )
                                    }
                                }
                                Text("Reason: ${report.reason}", style = MaterialTheme.typography.bodySmall)
                                Text("Reported by @$reporter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (report.status == "OPEN") {
                                    Spacer(Modifier.height(2.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (report.targetType == "POST") {
                                            Button(
                                                onClick = {
                                                    viewModel.adminRemovePost(report.targetId, true)
                                                    viewModel.adminResolveReport(report.id, "RESOLVED")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = VibeDangerRed, contentColor = Color.White),
                                                shape = RoundedCornerShape(10.dp)
                                            ) { Text("Remove post") }
                                        } else {
                                            Button(
                                                onClick = {
                                                    viewModel.adminToggleSuspend(report.targetId, false)
                                                    viewModel.adminResolveReport(report.id, "RESOLVED")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = VibeDangerRed, contentColor = Color.White),
                                                shape = RoundedCornerShape(10.dp)
                                            ) { Text("Suspend") }
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.adminResolveReport(report.id, "DISMISSED") },
                                            shape = RoundedCornerShape(10.dp)
                                        ) { Text("Dismiss") }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    items(state.users, key = { it.id }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VibeAvatar(avatarUri = user.avatarUri, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(user.fullName, style = MaterialTheme.typography.titleSmall)
                                    if (user.isVerified) VerifiedBadge(size = 13.dp)
                                }
                                Text(
                                    text = "@${user.username}" + if (user.isSuspended) " · SUSPENDED" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (user.isSuspended) VibeDangerRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.adminToggleVerify(user.id, user.isVerified) }) {
                                Icon(
                                    Icons.Outlined.Verified,
                                    contentDescription = "Toggle verification",
                                    tint = if (user.isVerified) VibeVerifiedBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!user.isAdmin) {
                                OutlinedButton(
                                    onClick = { viewModel.adminToggleSuspend(user.id, user.isSuspended) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("admin_suspend_${user.username}")
                                ) {
                                    Text(if (user.isSuspended) "Restore" else "Suspend", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    items(state.allPostsAdmin, key = { it.id }) { post ->
                        val author = state.usersById[post.authorId]?.username ?: "user"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${post.mediaType} · @$author", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    text = if (post.isRemoved) "[REMOVED] ${post.caption}" else post.caption.ifBlank { "(no caption)" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (post.isRemoved) VibeDangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.adminRemovePost(post.id, !post.isRemoved) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (post.isRemoved) "Restore" else "Remove", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        val maintenance = state.settings["maintenance_mode"] == "true"
                        val allowVideo = state.settings["allow_video_uploads"] != "false"
                        val autoSpam = state.settings["auto_flag_spam"] != "false"
                        val maxCap = state.settings["max_caption_length"] ?: "280"

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingToggleRow("Maintenance mode", "Pause new signups while moderating", maintenance) {
                                viewModel.adminUpdateSetting("maintenance_mode", it.toString())
                            }
                            SettingToggleRow("Allow video uploads", "Enable Reels and video messages", allowVideo) {
                                viewModel.adminUpdateSetting("allow_video_uploads", it.toString())
                            }
                            SettingToggleRow("Auto-flag spam links", "Queue suspicious posts in Reports", autoSpam) {
                                viewModel.adminUpdateSetting("auto_flag_spam", it.toString())
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Max caption length", style = MaterialTheme.typography.titleSmall)
                                    Text("$maxCap characters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("180", "280", "500").forEach { len ->
                                        FilterChip(
                                            selected = maxCap == len,
                                            onClick = { viewModel.adminUpdateSetting("max_caption_length", len) },
                                            label = { Text(len) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlight) VibeDangerRed.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
            .border(0.6.dp, if (highlight) VibeDangerRed.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = if (highlight) VibeDangerRed else MaterialTheme.colorScheme.onSurface
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
