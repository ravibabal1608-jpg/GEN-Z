package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class VibeTab { HOME, EXPLORE, CREATE, REELS, PROFILE }

sealed interface VibeOverlay {
    data object None : VibeOverlay
    data object Notifications : VibeOverlay
    data object Messages : VibeOverlay
    data class Chat(val peerUserId: String) : VibeOverlay
    data class StoryViewer(val authorId: String) : VibeOverlay
    data class UserProfile(val userId: String) : VibeOverlay
    data object AdminDashboard : VibeOverlay
    data class PostDetail(val postId: String) : VibeOverlay
}

data class ConversationPreview(
    val peer: UserEntity,
    val lastMessage: MessageEntity?,
    val unreadCount: Int
)

data class VibeUiState(
    val isReady: Boolean = false,
    val currentUser: UserEntity? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val activeTab: VibeTab = VibeTab.HOME,
    val overlay: VibeOverlay = VibeOverlay.None,
    val overlayStack: List<VibeOverlay> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val usersById: Map<String, UserEntity> = emptyMap(),
    val activePosts: List<PostEntity> = emptyList(),
    val allPostsAdmin: List<PostEntity> = emptyList(),
    val stories: List<StoryEntity> = emptyList(),
    val storyViews: List<StoryViewEntity> = emptyList(),
    val follows: List<FollowEntity> = emptyList(),
    val likes: List<LikeEntity> = emptyList(),
    val saves: List<SaveEntity> = emptyList(),
    val comments: List<CommentEntity> = emptyList(),
    val messages: List<MessageEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val reports: List<ReportEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val authError: String? = null,
    val authSuccess: String? = null,
    val snackbarMessage: String? = null,
    val selectedCreateMode: String = "POST", // POST, REEL, STORY
    val isUploading: Boolean = false
) {
    val unreadNotificationsCount: Int
        get() = notifications.count { !it.isRead }

    val unreadMessagesCount: Int
        get() {
            val uid = currentUser?.id ?: return 0
            return messages.count { it.receiverId == uid && !it.isSeen && !it.isDeleted }
        }

    fun isFollowing(targetId: String): Boolean {
        val uid = currentUser?.id ?: return false
        return follows.any { it.followerId == uid && it.followingId == targetId }
    }

    fun followersCount(userId: String): Int =
        follows.count { it.followingId == userId }

    fun followingCount(userId: String): Int =
        follows.count { it.followerId == userId }

    fun postsCount(userId: String): Int =
        activePosts.count { it.authorId == userId }

    fun isLiked(postId: String): Boolean {
        val uid = currentUser?.id ?: return false
        return likes.any { it.postId == postId && it.userId == uid }
    }

    fun likesCount(postId: String): Int =
        likes.count { it.postId == postId }

    fun isSaved(postId: String): Boolean {
        val uid = currentUser?.id ?: return false
        return saves.any { it.postId == postId && it.userId == uid }
    }

    fun commentsFor(postId: String): List<CommentEntity> =
        comments.filter { it.postId == postId }

    fun visibleStories(): List<StoryEntity> {
        val uid = currentUser?.id ?: return emptyList()
        val now = System.currentTimeMillis()
        return stories.filter { story ->
            story.expiresAt > now && (
                !story.isPrivateOnly ||
                    story.authorId == uid ||
                    isFollowing(story.authorId)
                )
        }
    }

    fun storyAuthorsOrdered(): List<UserEntity> {
        val uid = currentUser?.id ?: return emptyList()
        val visible = visibleStories()
        val authorIds = visible.map { it.authorId }.distinct()
        return authorIds.mapNotNull { usersById[it] }
            .sortedWith(
                compareByDescending<UserEntity> { it.id == uid }
                    .thenByDescending { author ->
                        val authorStories = visible.filter { it.authorId == author.id }
                        authorStories.any { s -> storyViews.none { v -> v.storyId == s.id && v.viewerId == uid } }
                    }
            )
    }

    fun hasUnseenStory(authorId: String): Boolean {
        val uid = currentUser?.id ?: return false
        val authorStories = visibleStories().filter { it.authorId == authorId }
        return authorStories.isNotEmpty() &&
            authorStories.any { s -> storyViews.none { v -> v.storyId == s.id && v.viewerId == uid } }
    }

    fun viewersForStory(storyId: String): List<UserEntity> =
        storyViews.filter { it.storyId == storyId }
            .sortedByDescending { it.viewedAt }
            .mapNotNull { usersById[it.viewerId] }

    fun conversations(): List<ConversationPreview> {
        val uid = currentUser?.id ?: return emptyList()
        val peers = users.filter { it.id != uid && !it.isSuspended }
        return peers.map { peer ->
            val key = makeConversationKey(uid, peer.id)
            val convMsgs = messages.filter { it.conversationKey == key }
            ConversationPreview(
                peer = peer,
                lastMessage = convMsgs.lastOrNull(),
                unreadCount = convMsgs.count { it.receiverId == uid && !it.isSeen && !it.isDeleted }
            )
        }.sortedWith(
            compareByDescending<ConversationPreview> { it.lastMessage != null }
                .thenByDescending { it.lastMessage?.createdAt ?: 0L }
                .thenByDescending { it.peer.isOnline }
        )
    }
}

private data class CoreBundle(
    val userId: String?,
    val themeMode: ThemeMode,
    val users: List<UserEntity>,
    val activePosts: List<PostEntity>,
    val allPosts: List<PostEntity>
)

private data class SocialBundle(
    val stories: List<StoryEntity>,
    val storyViews: List<StoryViewEntity>,
    val follows: List<FollowEntity>,
    val likes: List<LikeEntity>,
    val saves: List<SaveEntity>
)

private data class ActivityBundle(
    val comments: List<CommentEntity>,
    val messages: List<MessageEntity>,
    val notifications: List<NotificationEntity>,
    val reports: List<ReportEntity>,
    val settings: List<PlatformSettingEntity>
)

class VibeViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val db = VibeDatabase.getInstance(application)
    private val prefs = VibePreferences(application)
    private val repo = VibeRepository(db.vibeDao(), prefs)

    private val _isReady = MutableStateFlow(false)
    private val _activeTab = MutableStateFlow(VibeTab.HOME)
    private val _overlayStack = MutableStateFlow<List<VibeOverlay>>(emptyList())
    private val _authError = MutableStateFlow<String?>(null)
    private val _authSuccess = MutableStateFlow<String?>(null)
    private val _snackbar = MutableStateFlow<String?>(null)
    private val _createMode = MutableStateFlow("POST")
    private val _isUploading = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            repo.initialize()
            _isReady.value = true
        }
    }

    private val coreFlow = combine(
        repo.currentUserId,
        repo.themeMode,
        repo.allUsers,
        repo.activePosts,
        repo.allPosts
    ) { userId, theme, users, active, all ->
        CoreBundle(userId, theme, users, active, all)
    }

    private val socialFlow = combine(
        repo.observeActiveStories(),
        repo.allStoryViews,
        repo.allFollows,
        repo.allLikes,
        repo.allSaves
    ) { stories, views, follows, likes, saves ->
        SocialBundle(stories, views, follows, likes, saves)
    }

    private val notificationsFlow: Flow<List<NotificationEntity>> =
        repo.currentUserId.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(emptyList()) else repo.observeNotifications(uid)
        }

    private val activityFlow = combine(
        repo.allComments,
        repo.allMessages,
        notificationsFlow,
        repo.allReports,
        repo.platformSettings
    ) { comments, msgs, notifs, reports, settings ->
        ActivityBundle(comments, msgs, notifs, reports, settings)
    }

    private val navFlow = combine(
        _isReady,
        _activeTab,
        _overlayStack,
        _createMode,
        _isUploading
    ) { ready, tab, stack, createMode, uploading ->
        listOf(ready, tab, stack, createMode, uploading)
    }

    private val messagesFlow = combine(
        _authError,
        _authSuccess,
        _snackbar
    ) { err, ok, snack ->
        Triple(err, ok, snack)
    }

    val uiState: StateFlow<VibeUiState> = combine(
        coreFlow,
        socialFlow,
        activityFlow,
        navFlow,
        messagesFlow
    ) { core, social, activity, nav, msgs ->
        @Suppress("UNCHECKED_CAST")
        val stack = nav[2] as List<VibeOverlay>
        val usersMap = core.users.associateBy { it.id }
        val currentUser = core.userId?.let { usersMap[it] }
        VibeUiState(
            isReady = nav[0] as Boolean,
            currentUser = currentUser,
            themeMode = core.themeMode,
            activeTab = nav[1] as VibeTab,
            overlay = stack.lastOrNull() ?: VibeOverlay.None,
            overlayStack = stack,
            users = core.users,
            usersById = usersMap,
            activePosts = core.activePosts,
            allPostsAdmin = core.allPosts,
            stories = social.stories,
            storyViews = social.storyViews,
            follows = social.follows,
            likes = social.likes,
            saves = social.saves,
            comments = activity.comments,
            messages = activity.messages,
            notifications = activity.notifications,
            reports = activity.reports,
            settings = activity.settings.associate { it.key to it.value },
            authError = msgs.first,
            authSuccess = msgs.second,
            snackbarMessage = msgs.third,
            selectedCreateMode = nav[3] as String,
            isUploading = nav[4] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VibeUiState()
    )

    // Navigation
    fun selectTab(tab: VibeTab, createMode: String = _createMode.value) {
        if (tab == VibeTab.CREATE) _createMode.value = createMode
        _overlayStack.value = emptyList()
        _activeTab.value = tab
    }

    fun pushOverlay(overlay: VibeOverlay) {
        _overlayStack.update { it + overlay }
    }

    fun popOverlay() {
        _overlayStack.update { if (it.isEmpty()) it else it.dropLast(1) }
    }

    fun clearOverlays() {
        _overlayStack.value = emptyList()
    }

    fun clearSnackbar() {
        _snackbar.value = null
    }

    fun clearAuthFeedback() {
        _authError.value = null
        _authSuccess.value = null
    }

    fun cycleTheme() {
        viewModelScope.launch {
            val next = when (uiState.value.themeMode) {
                ThemeMode.SYSTEM -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.SYSTEM
            }
            repo.setThemeMode(next)
            _snackbar.value = "Theme: ${next.name.lowercase().replaceFirstChar { it.uppercase() }}"
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.setThemeMode(mode) }
    }

    // Auth
    fun signUp(fullName: String, username: String, email: String, password: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            repo.signUp(fullName, username, email, password)
                .onFailure { _authError.value = it.message }
                .onSuccess { _activeTab.value = VibeTab.HOME }
        }
    }

    fun login(identifier: String, password: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            repo.login(identifier, password)
                .onFailure { _authError.value = it.message }
                .onSuccess { _activeTab.value = VibeTab.HOME }
        }
    }

    fun quickSwitchLocalUser(userId: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            repo.switchToLocalUser(userId)
                .onFailure { _authError.value = it.message }
                .onSuccess { _activeTab.value = VibeTab.HOME }
        }
    }

    fun resetPassword(email: String, newPassword: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            repo.resetPassword(email, newPassword)
                .onFailure { _authError.value = it.message }
                .onSuccess { _authSuccess.value = "Password updated. You can sign in now." }
        }
    }

    fun logout() {
        viewModelScope.launch {
            _overlayStack.value = emptyList()
            _activeTab.value = VibeTab.HOME
            repo.logout()
        }
    }

    // Profile
    fun updateProfile(
        fullName: String,
        username: String,
        bio: String,
        avatarUri: String,
        pickedAvatarUri: Uri?,
        isPrivate: Boolean
    ) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            val finalAvatar = if (pickedAvatarUri != null) {
                MediaHelper.compressAndSaveImage(getApplication(), pickedAvatarUri) ?: avatarUri
            } else {
                avatarUri
            }
            repo.updateProfile(uid, fullName, username, bio, finalAvatar, isPrivate)
                .onSuccess { _snackbar.value = "Profile updated" }
                .onFailure { _snackbar.value = it.message ?: "Could not update profile" }
        }
    }

    // Social interactions
    fun toggleFollow(targetUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        val currently = uiState.value.isFollowing(targetUserId)
        viewModelScope.launch {
            repo.toggleFollow(uid, targetUserId, currently)
        }
    }

    fun toggleLike(post: PostEntity) {
        val uid = uiState.value.currentUser?.id ?: return
        val currently = uiState.value.isLiked(post.id)
        viewModelScope.launch {
            repo.toggleLike(post.id, post.authorId, uid, currently)
        }
    }

    fun ensureLiked(post: PostEntity) {
        val uid = uiState.value.currentUser?.id ?: return
        if (uiState.value.isLiked(post.id)) return
        viewModelScope.launch {
            repo.toggleLike(post.id, post.authorId, uid, false)
        }
    }

    fun toggleSave(postId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        val currently = uiState.value.isSaved(postId)
        viewModelScope.launch {
            repo.toggleSave(postId, uid, currently)
            _snackbar.value = if (currently) "Removed from saved" else "Saved to collection"
        }
    }

    fun addComment(post: PostEntity, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.addComment(post.id, post.authorId, uid, text)
        }
    }

    fun sharePostToUser(post: PostEntity, peerUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = if (post.mediaType == "REEL") "VIDEO" else "IMAGE",
                content = "Shared a ${post.mediaType.lowercase()}: ${post.caption.take(60)}",
                mediaUri = post.mediaUri
            )
            _snackbar.value = "Sent to @${uiState.value.usersById[peerUserId]?.username ?: "user"}"
        }
    }

    // Create content
    fun publishMedia(
        mode: String, // POST, REEL, STORY
        pickedUri: Uri?,
        isPickedVideo: Boolean,
        fallbackResUri: String,
        caption: String,
        musicTitle: String,
        hashtags: String,
        location: String,
        isPrivateStory: Boolean,
        onDone: () -> Unit
    ) {
        val uid = uiState.value.currentUser?.id ?: return
        val allowVideos = uiState.value.settings["allow_video_uploads"] != "false"
        if (isPickedVideo && !allowVideos) {
            _snackbar.value = "Video uploads are currently paused by admin settings."
            return
        }
        viewModelScope.launch {
            _isUploading.value = true
            val savedUri = when {
                pickedUri != null && isPickedVideo ->
                    MediaHelper.copyVideoToInternal(getApplication(), pickedUri) ?: fallbackResUri
                pickedUri != null ->
                    MediaHelper.compressAndSaveImage(getApplication(), pickedUri) ?: fallbackResUri
                else -> fallbackResUri
            }
            when (mode) {
                "STORY" -> {
                    repo.createStory(
                        authorId = uid,
                        mediaUri = savedUri,
                        mediaType = if (isPickedVideo) "VIDEO" else "PHOTO",
                        caption = caption,
                        isPrivateOnly = isPrivateStory
                    )
                    _snackbar.value = "Story published (visible for 24h)"
                    _activeTab.value = VibeTab.HOME
                }
                "REEL" -> {
                    repo.createPost(
                        authorId = uid,
                        mediaType = "REEL",
                        mediaUri = savedUri,
                        caption = caption,
                        musicTitle = musicTitle.ifBlank { "Original Audio" },
                        hashtags = hashtags,
                        location = location
                    )
                    _snackbar.value = "Reel shared"
                    _activeTab.value = VibeTab.REELS
                }
                else -> {
                    repo.createPost(
                        authorId = uid,
                        mediaType = if (isPickedVideo) "VIDEO" else "PHOTO",
                        mediaUri = savedUri,
                        caption = caption,
                        musicTitle = musicTitle,
                        hashtags = hashtags,
                        location = location
                    )
                    _snackbar.value = "Post shared to feed"
                    _activeTab.value = VibeTab.HOME
                }
            }
            _isUploading.value = false
            onDone()
        }
    }

    // Stories
    fun markStoryViewed(storyId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { repo.markStoryViewed(storyId, uid) }
    }

    fun replyToStory(story: StoryEntity, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.replyToStory(story, uid, text)
            _snackbar.value = "Reply sent"
        }
    }

    // Messaging
    fun openChat(peerUserId: String) {
        pushOverlay(VibeOverlay.Chat(peerUserId))
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { repo.markConversationSeen(uid, peerUserId) }
    }

    fun markChatSeen(peerUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { repo.markConversationSeen(uid, peerUserId) }
    }

    fun sendTextMessage(peerUserId: String, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.sendMessage(uid, peerUserId, "TEXT", text)
        }
    }

    fun sendMediaMessage(peerUserId: String, uri: Uri, isVideo: Boolean) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            val saved = if (isVideo) {
                MediaHelper.copyVideoToInternal(getApplication(), uri)
            } else {
                MediaHelper.compressAndSaveImage(getApplication(), uri)
            } ?: return@launch
            repo.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = if (isVideo) "VIDEO" else "IMAGE",
                content = if (isVideo) "Video message" else "Photo",
                mediaUri = saved
            )
        }
    }

    fun sendVoiceMessage(peerUserId: String, fileUri: String, durationSec: Int) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = "VOICE",
                content = "Voice message",
                mediaUri = fileUri,
                durationSec = durationSec
            )
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        viewModelScope.launch { repo.reactToMessage(messageId, emoji) }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch { repo.deleteMessage(messageId) }
    }

    // Notifications
    fun markAllNotificationsRead() {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { repo.markAllNotificationsRead(uid) }
    }

    // Reports & Admin
    fun reportTarget(targetType: String, targetId: String, reason: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            repo.submitReport(uid, targetType, targetId, reason)
            _snackbar.value = "Report submitted for moderation"
        }
    }

    fun adminToggleSuspend(userId: String, currentSuspended: Boolean) {
        viewModelScope.launch {
            repo.setUserSuspended(userId, !currentSuspended)
            _snackbar.value = if (!currentSuspended) "Account suspended" else "Account restored"
        }
    }

    fun adminToggleVerify(userId: String, currentVerified: Boolean) {
        viewModelScope.launch {
            repo.setUserVerified(userId, !currentVerified)
        }
    }

    fun adminRemovePost(postId: String, remove: Boolean) {
        viewModelScope.launch {
            repo.setPostRemoved(postId, remove)
            _snackbar.value = if (remove) "Content removed" else "Content restored"
        }
    }

    fun adminResolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            repo.updateReportStatus(reportId, status)
        }
    }

    fun adminUpdateSetting(key: String, value: String) {
        viewModelScope.launch {
            repo.updatePlatformSetting(key, value)
        }
    }
}
