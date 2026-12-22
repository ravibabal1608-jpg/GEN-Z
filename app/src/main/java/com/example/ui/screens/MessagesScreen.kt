package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MessageEntity
import com.example.data.VoiceNotePlayer
import com.example.data.VoiceNoteRecorder
import com.example.data.makeConversationKey
import com.example.ui.components.*
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun MessagesScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }
    var searchQuery by remember { mutableStateOf("") }
    val allConversations = state.conversations()
    val filtered = remember(allConversations, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@").trim()
        if (q.isBlank()) allConversations
        else allConversations.filter {
            it.peer.username.lowercase().contains(q) ||
                it.peer.fullName.lowercase().contains(q) ||
                (it.lastMessage?.content?.lowercase()?.contains(q) == true)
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Messages",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "@${state.currentUser?.username ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.unreadMessagesCount > 0) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(VibePrimaryGradient)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${state.unreadMessagesCount} new",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            VibeModernTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search chats or people",
                leadingIcon = Icons.Outlined.Search,
                modifier = Modifier.testTag("messages_search_input")
            )
        }

        // Active Now strip
        val onlineUsers = allConversations.map { it.peer }.filter { it.isOnline }
        if (onlineUsers.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(onlineUsers, key = { "on_${it.id}" }) { peer ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { viewModel.openChat(peer.id) }
                    ) {
                        VibeAvatar(avatarUri = peer.avatarUri, size = 56.dp, isOnline = true)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            peer.fullName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered, key = { it.peer.id }) { conv ->
                val lastText = when {
                    conv.lastMessage == null -> "Say hello to @${conv.peer.username}"
                    conv.lastMessage.isDeleted -> "Message deleted"
                    conv.lastMessage.messageType == "IMAGE" -> "Photo"
                    conv.lastMessage.messageType == "VIDEO" -> "Video"
                    conv.lastMessage.messageType == "VOICE" -> "Voice note (${conv.lastMessage.durationSec}s)"
                    conv.lastMessage.messageType == "STORY_REPLY" -> "Story reply: ${conv.lastMessage.content}"
                    else -> conv.lastMessage.content
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (conv.unreadCount > 0) MaterialTheme.colorScheme.surfaceVariant
                            else Color.Transparent
                        )
                        .clickable { viewModel.openChat(conv.peer.id) }
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                        .testTag("chat_row_${conv.peer.username}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VibeAvatar(avatarUri = conv.peer.avatarUri, size = 52.dp, isOnline = conv.peer.isOnline)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = conv.peer.fullName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (conv.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold
                                )
                            )
                            if (conv.peer.isVerified) VerifiedBadge(size = 13.dp)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = lastText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (conv.unreadCount > 0) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (conv.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (conv.lastMessage != null) {
                            Text(
                                text = formatRelativeTime(conv.lastMessage.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (conv.unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 21.dp, minHeight = 21.dp)
                                    .clip(CircleShape)
                                    .background(VibePrimaryGradient)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(conv.unreadCount.toString(), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    peerUserId: String,
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }
    val context = LocalContext.current
    val currentUser = state.currentUser ?: return
    val peer = state.usersById[peerUserId] ?: return
    val convKey = makeConversationKey(currentUser.id, peer.id)
    val messages = remember(state.messages, convKey) {
        state.messages.filter { it.conversationKey == convKey }
    }

    var draft by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableIntStateOf(0) }
    var playingVoiceUri by remember { mutableStateOf<String?>(null) }
    var peerTyping by remember { mutableStateOf(false) }

    val recorder = remember { VoiceNoteRecorder(context) }
    val player = remember { VoiceNotePlayer() }
    val listState = rememberLazyListState()

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }

    LaunchedEffect(peerUserId, messages.size) {
        viewModel.markChatSeen(peerUserId)
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    LaunchedEffect(draft.isNotBlank(), peer.isOnline) {
        if (peer.isOnline && draft.length > 3) {
            peerTyping = true
            delay(1800)
            peerTyping = false
        } else peerTyping = false
    }

    LaunchedEffect(isRecording) {
        recordSec = 0
        while (isRecording) {
            delay(1000)
            recordSec += 1
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: ""
            viewModel.sendMediaMessage(peer.id, uri, isVideo = mime.startsWith("video"))
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) isRecording = recorder.start()
    }

    val emojis = listOf("❤️", "😂", "🔥", "😍", "👏", "✨", "🙌", "😎")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Elevated Chat Header
        Row(
            modifier = Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.popOverlay() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            VibeAvatar(avatarUri = peer.avatarUri, size = 40.dp, isOnline = peer.isOnline)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(peer.fullName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    if (peer.isVerified) VerifiedBadge(size = 13.dp)
                }
                Text(
                    text = when {
                        peerTyping -> "Typing..."
                        peer.isOnline -> "Active now"
                        else -> "@${peer.username}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (peerTyping || peer.isOnline) VibeOnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUser.id
                val bubbleShape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (isMine) 20.dp else 6.dp,
                    bottomEnd = if (isMine) 6.dp else 20.dp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 276.dp)
                                .clip(bubbleShape)
                                .then(
                                    when {
                                        msg.isDeleted -> Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        isMine -> Modifier.background(VibePrimaryGradient)
                                        else -> Modifier
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, bubbleShape)
                                    }
                                )
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { if (!msg.isDeleted) selectedMessage = msg }
                                )
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            val textColor = when {
                                msg.isDeleted -> MaterialTheme.colorScheme.onSurfaceVariant
                                isMine -> Color.White
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                when {
                                    msg.isDeleted -> Text("Message deleted", style = MaterialTheme.typography.bodySmall, color = textColor)
                                    msg.messageType == "IMAGE" || msg.messageType == "VIDEO" || msg.messageType == "STORY_REPLY" -> {
                                        if (msg.mediaUri.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(175.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            ) {
                                                VibeMediaView(
                                                    mediaUri = msg.mediaUri,
                                                    contentDescription = msg.content,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (msg.messageType == "VIDEO") {
                                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(36.dp))
                                                }
                                            }
                                        }
                                        if (msg.content.isNotBlank()) {
                                            Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = textColor)
                                        }
                                    }
                                    msg.messageType == "VOICE" -> {
                                        val isPlayingThis = playingVoiceUri == msg.mediaUri
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.clickable {
                                                val started = player.toggle(context, msg.mediaUri) {
                                                    playingVoiceUri = null
                                                }
                                                playingVoiceUri = if (started) msg.mediaUri else null
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (isPlayingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = "Play voice message",
                                                tint = textColor
                                            )
                                            // Mini waveform bars
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                                listOf(8, 14, 18, 11, 20, 13, 9, 16, 12).forEach { h ->
                                                    Box(
                                                        modifier = Modifier
                                                            .width(3.dp)
                                                            .height(h.dp)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(textColor.copy(alpha = if (isPlayingThis) 0.95f else 0.55f))
                                                    )
                                                }
                                            }
                                            Text("${msg.durationSec}s", style = MaterialTheme.typography.labelSmall, color = textColor)
                                        }
                                    }
                                    else -> Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = textColor)
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            if (msg.reactionEmoji.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                ) {
                                    Text(msg.reactionEmoji, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(formatRelativeTime(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (isMine && !msg.isDeleted) {
                                Icon(
                                    imageVector = if (msg.isSeen) Icons.Filled.DoneAll else Icons.Filled.Done,
                                    contentDescription = if (msg.isSeen) "Seen" else "Sent",
                                    tint = if (msg.isSeen) VibeVerifiedBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (peerTyping) {
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text("•  •  •", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (showEmojiBar) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(emojis) { emoji ->
                    Text(
                        text = emoji,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.minimumInteractiveComponentSize().clickable { draft += emoji }
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        if (isRecording) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(VibeAccentPink))
                Text("Recording voice... ${recordSec}s", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { recorder.cancel(); isRecording = false }) { Text("Cancel") }
                VibeGradientButton(
                    text = "Send",
                    onClick = {
                        val result = recorder.stopAndGetResult()
                        isRecording = false
                        if (result != null) viewModel.sendVoiceMessage(peer.id, result.first, result.second)
                    },
                    modifier = Modifier.width(88.dp).height(42.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }) {
                    Icon(Icons.Outlined.Image, contentDescription = "Share photo or video")
                }
                IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                    Icon(Icons.Outlined.Mood, contentDescription = "Emoji picker")
                }
                VibeModernTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = "Message...",
                    modifier = Modifier.weight(1f).testTag("chat_message_input")
                )
                if (draft.isBlank()) {
                    IconButton(onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) isRecording = recorder.start()
                        else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Record voice message")
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(VibePrimaryGradient)
                            .clickable {
                                viewModel.sendTextMessage(peer.id, draft)
                                draft = ""
                            }
                            .testTag("chat_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Send message", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    selectedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            title = { Text("Message actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("❤️", "😂", "🔥", "👍", "😮").forEach { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.minimumInteractiveComponentSize().clickable {
                                    viewModel.reactToMessage(msg.id, emoji)
                                    selectedMessage = null
                                }
                            )
                        }
                    }
                    if (msg.senderId == currentUser.id) {
                        TextButton(onClick = {
                            viewModel.deleteMessage(msg.id)
                            selectedMessage = null
                        }) {
                            Text("Delete message", color = VibeAccentPink)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessage = null }) { Text("Close") }
            }
        )
    }
}
