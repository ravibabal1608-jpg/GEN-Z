package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.NotificationEntity
import com.example.ui.components.VibeAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeAccentPink
import com.example.ui.theme.VibeVerifiedBlue

@Composable
fun NotificationsScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Follows", "Likes", "Comments", "Messages")

    val filtered = remember(state.notifications, filter) {
        state.notifications.filter { n ->
            when (filter) {
                "Follows" -> n.type == "FOLLOW"
                "Likes" -> n.type == "LIKE"
                "Comments" -> n.type == "COMMENT" || n.type == "MENTION"
                "Messages" -> n.type == "MESSAGE" || n.type == "STORY_REPLY"
                else -> true
            }
        }
    }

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
            Text("Activity", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
            if (state.unreadNotificationsCount > 0) {
                TextButton(onClick = { viewModel.markAllNotificationsRead() }) {
                    Text("Mark read", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filters) { f ->
                val isSelected = filter == f
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .border(0.6.dp, if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                        .clickable { filter = f }
                        .padding(horizontal = 15.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = f,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.NotificationsNone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("You're all caught up", style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { notif ->
                    NotificationRow(
                        notif = notif,
                        state = state,
                        onClick = {
                            when (notif.type) {
                                "FOLLOW" -> viewModel.pushOverlay(VibeOverlay.UserProfile(notif.actorId))
                                "MESSAGE", "STORY_REPLY" -> viewModel.openChat(notif.actorId)
                                else -> if (notif.targetId.isNotBlank()) viewModel.pushOverlay(VibeOverlay.PostDetail(notif.targetId))
                                else viewModel.pushOverlay(VibeOverlay.UserProfile(notif.actorId))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    notif: NotificationEntity,
    state: VibeUiState,
    onClick: () -> Unit
) {
    val actor = state.usersById[notif.actorId]
    val icon = when (notif.type) {
        "LIKE" -> Icons.Outlined.FavoriteBorder
        "FOLLOW" -> Icons.Outlined.PersonAdd
        "COMMENT" -> Icons.Outlined.ModeComment
        "MENTION" -> Icons.Outlined.AlternateEmail
        "STORY_REPLY" -> Icons.Outlined.AutoAwesome
        else -> Icons.Outlined.ChatBubbleOutline
    }
    val tint = when (notif.type) {
        "LIKE" -> VibeAccentPink
        "FOLLOW" -> VibeVerifiedBlue
        else -> MaterialTheme.colorScheme.onBackground
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (!notif.isRead) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        VibeAvatar(avatarUri = actor?.avatarUri ?: "res:img_post_city", size = 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(actor?.username ?: "user")
                        append("  ")
                    }
                    append(notif.previewText)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "${formatRelativeTime(notif.createdAt)} ago",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        if (!notif.isRead) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(VibeVerifiedBlue))
        }
    }
}
