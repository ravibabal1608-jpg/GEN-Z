package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.CancellationException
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
    val isAuthLoading: Boolean = false,
    val cloudConnected: Boolean = false,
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
    val isUploading: Boolean = false,
    val isRefreshingUsers: Boolean = false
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

class VibeViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val prefs = VibePreferences(application)
    private val cloudSync = VibeFirestoreSync(application)

    private val _isReady = MutableStateFlow(false)
    private val _isAuthLoading = MutableStateFlow(false)
    private val _activeUid = MutableStateFlow<String?>(null)
    private val _activeTab = MutableStateFlow(VibeTab.HOME)
    private val _overlayStack = MutableStateFlow<List<VibeOverlay>>(emptyList())
    private val _authError = MutableStateFlow<String?>(null)
    private val _authSuccess = MutableStateFlow<String?>(null)
    private val _snackbar = MutableStateFlow<String?>(null)
    private val _createMode = MutableStateFlow("POST")
    private val _isUploading = MutableStateFlow(false)
    private val _isRefreshingUsers = MutableStateFlow(false)
    private val _pendingFollows = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val followInFlight = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            try {
                val fbUser = cloudSync.currentFirebaseUser
                if (fbUser != null) {
                    _activeUid.value = fbUser.uid
                    cloudSync.startSyncForCurrentUser()
                } else if (cloudSync.initError != null) {
                    _authError.value = cloudSync.initError
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _authError.value = t.message ?: "Startup initialization error. Please try again."
            } finally {
                _isReady.value = true
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cloudSync.stopSync()
    }

    private val metaFlow = combine(
        _isReady,
        _isAuthLoading,
        _activeUid,
        prefs.themeMode,
        _createMode
    ) { ready, authLoading, uid, theme, createMode ->
        MetaBundle(ready, authLoading, uid, theme, createMode)
    }

    private val navFlow = combine(
        _activeTab,
        _overlayStack,
        _isUploading
    ) { tab, stack, uploading ->
        Triple(tab, stack, uploading)
    }

    private val syncExtrasFlow = combine(
        _isRefreshingUsers,
        _pendingFollows
    ) { refreshing, pending ->
        Pair(refreshing, pending)
    }

    private val feedbackFlow = combine(
        _authError,
        _authSuccess,
        _snackbar,
        syncExtrasFlow
    ) { err, ok, snack, extras ->
        FeedbackBundle(err, ok, snack, extras.first, extras.second)
    }

    private data class FeedbackBundle(
        val authError: String?,
        val authSuccess: String?,
        val snackbar: String?,
        val isRefreshingUsers: Boolean,
        val pendingFollows: Map<String, Boolean>
    )

    val uiState: StateFlow<VibeUiState> = combine(
        cloudSync.cloudState,
        cloudSync.currentUserEmail,
        metaFlow,
        navFlow,
        feedbackFlow
    ) { cloud, email, meta, nav, fb ->
        val usersMap = cloud.users.associateBy { it.id }
        val activeUser = meta.uid?.let { uid ->
            usersMap[uid] ?: UserEntity(
                id = uid,
                username = email.substringBefore("@").ifBlank { "vibeuser" },
                fullName = email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "VIBE User" },
                email = email,
                passwordHash = "",
                passwordSalt = "",
                bio = "Syncing profile...",
                avatarUri = "res:img_post_studio",
                isAdmin = cloud.isAdmin,
                isOnline = true
            )
        }
        val activePosts = cloud.posts.filter { !it.isRemoved }
        val mergedUsersMap = if (activeUser != null && activeUser.id !in usersMap) {
            usersMap + (activeUser.id to activeUser)
        } else usersMap
        val mergedUsers = if (activeUser != null && activeUser.id !in usersMap) {
            cloud.users + activeUser
        } else cloud.users

        val effectiveFollows = if (meta.uid == null || fb.pendingFollows.isEmpty()) {
            cloud.follows
        } else {
            val uid = meta.uid
            val filtered = cloud.follows.filterNot { f ->
                f.followerId == uid && fb.pendingFollows.containsKey(f.followingId)
            }
            val added = fb.pendingFollows.entries
                .filter { it.value }
                .map { FollowEntity(followerId = uid, followingId = it.key) }
            filtered + added
        }

        VibeUiState(
            isReady = meta.ready,
            isAuthLoading = meta.authLoading,
            cloudConnected = cloud.isSynced,
            currentUser = activeUser,
            themeMode = meta.theme,
            activeTab = nav.first,
            overlay = nav.second.lastOrNull() ?: VibeOverlay.None,
            overlayStack = nav.second,
            users = mergedUsers,
            usersById = mergedUsersMap,
            activePosts = activePosts,
            allPostsAdmin = cloud.posts,
            stories = cloud.stories,
            storyViews = cloud.storyViews,
            follows = effectiveFollows,
            likes = cloud.likes,
            saves = cloud.saves,
            comments = cloud.comments,
            messages = cloud.messages,
            notifications = cloud.notifications,
            reports = cloud.reports,
            settings = cloud.settings.associate { it.key to it.value },
            authError = fb.authError,
            authSuccess = fb.authSuccess,
            snackbarMessage = fb.snackbar ?: cloud.lastError?.takeIf { meta.uid != null },
            selectedCreateMode = meta.createMode,
            isUploading = nav.third,
            isRefreshingUsers = fb.isRefreshingUsers
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VibeUiState()
    )

    private data class MetaBundle(
        val ready: Boolean,
        val authLoading: Boolean,
        val uid: String?,
        val theme: ThemeMode,
        val createMode: String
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
            prefs.setThemeMode(next)
            _snackbar.value = "Theme: ${next.name.lowercase().replaceFirstChar { it.uppercase() }}"
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    // Auth (Firebase Email/Password)
    fun signUp(fullName: String, username: String, email: String, password: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            _isAuthLoading.value = true
            cloudSync.signUpEmail(fullName, username, email, password)
                .onFailure { _authError.value = it.message }
                .onSuccess { uid ->
                    _activeUid.value = uid
                    _activeTab.value = VibeTab.HOME
                    cloudSync.startSyncForCurrentUser()
                }
            _isAuthLoading.value = false
        }
    }

    fun login(identifier: String, password: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            _isAuthLoading.value = true
            cloudSync.loginEmail(identifier, password)
                .onFailure { _authError.value = it.message }
                .onSuccess { uid ->
                    _activeUid.value = uid
                    _activeTab.value = VibeTab.HOME
                    cloudSync.startSyncForCurrentUser()
                }
            _isAuthLoading.value = false
        }
    }

    fun resetPassword(email: String) {
        clearAuthFeedback()
        viewModelScope.launch {
            _isAuthLoading.value = true
            cloudSync.sendPasswordReset(email)
                .onFailure { _authError.value = it.message }
                .onSuccess {
                    _authSuccess.value = "Password reset link sent to your email."
                }
            _isAuthLoading.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            _overlayStack.value = emptyList()
            _activeTab.value = VibeTab.HOME
            _activeUid.value = null
            cloudSync.logout()
        }
    }

    fun refreshUsers() {
        if (_isRefreshingUsers.value) return
        viewModelScope.launch {
            _isRefreshingUsers.value = true
            cloudSync.refreshUsersFromServer()
                .onFailure { _snackbar.value = it.message ?: "Could not refresh creators" }
            _isRefreshingUsers.value = false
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
                val compressed = MediaHelper.compressImageToDataUri(getApplication(), pickedAvatarUri, maxDim = 420)
                if (compressed == null) {
                    _snackbar.value = "Could not process selected photo. Please try a different image."
                    return@launch
                }
                compressed
            } else {
                avatarUri
            }
            cloudSync.updateProfile(uid, fullName, username, bio, finalAvatar, isPrivate)
                .onSuccess { _snackbar.value = "Profile synced to cloud" }
                .onFailure { _snackbar.value = it.message ?: "Could not update profile" }
        }
    }

    // Social interactions
    fun toggleFollow(targetUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        if (targetUserId.isBlank() || targetUserId == uid) return
        if (!followInFlight.add(targetUserId)) return
        val currently = uiState.value.isFollowing(targetUserId)
        val desired = !currently
        _pendingFollows.update { it + (targetUserId to desired) }
        viewModelScope.launch {
            try {
                val result = cloudSync.toggleFollow(uid, targetUserId, currently)
                result.onFailure { err ->
                    _pendingFollows.update { it - targetUserId }
                    _snackbar.value = err.message ?: "Could not update follow status"
                }.onSuccess {
                    // Snapshot listener will reflect the new follow doc cleanly
                    _pendingFollows.update { it - targetUserId }
                }
            } finally {
                followInFlight.remove(targetUserId)
            }
        }
    }

    fun toggleLike(post: PostEntity) {
        val uid = uiState.value.currentUser?.id ?: return
        val currently = uiState.value.isLiked(post.id)
        viewModelScope.launch {
            cloudSync.toggleLike(post.id, post.authorId, uid, currently)
        }
    }

    fun ensureLiked(post: PostEntity) {
        val uid = uiState.value.currentUser?.id ?: return
        if (uiState.value.isLiked(post.id)) return
        viewModelScope.launch {
            cloudSync.toggleLike(post.id, post.authorId, uid, false)
        }
    }

    fun toggleSave(postId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        val currently = uiState.value.isSaved(postId)
        viewModelScope.launch {
            cloudSync.toggleSave(postId, uid, currently)
            _snackbar.value = if (currently) "Removed from saved" else "Saved to collection"
        }
    }

    fun addComment(post: PostEntity, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.addComment(post.id, post.authorId, uid, text)
        }
    }

    fun sharePostToUser(post: PostEntity, peerUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = if (post.mediaType == "REEL") "VIDEO" else "IMAGE",
                content = "Shared a ${post.mediaType.lowercase()}: ${post.caption.take(60)}",
                mediaUri = post.mediaUri
            )
            _snackbar.value = "Sent to @${uiState.value.usersById[peerUserId]?.username ?: "user"}"
        }
    }

    // Create content (with legal music track selection + cross-device compressed photos)
    fun publishMedia(
        mode: String, // POST, REEL, STORY
        pickedUri: Uri?,
        isPickedVideo: Boolean,
        fallbackResUri: String,
        caption: String,
        musicTitle: String,
        selectedMusic: MusicTrack?,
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
                    MediaHelper.compressImageToDataUri(getApplication(), pickedUri) ?: fallbackResUri
                else -> fallbackResUri
            }
            val result = when (mode) {
                "STORY" -> {
                    cloudSync.createStory(
                        authorId = uid,
                        mediaUri = savedUri,
                        mediaType = if (isPickedVideo) "VIDEO" else "PHOTO",
                        caption = caption,
                        music = selectedMusic,
                        isPrivateOnly = isPrivateStory
                    )
                }
                "REEL" -> {
                    cloudSync.createPost(
                        authorId = uid,
                        mediaType = "REEL",
                        mediaUri = savedUri,
                        caption = caption,
                        music = selectedMusic,
                        manualMusicTitle = musicTitle.ifBlank { "Original Audio" },
                        hashtags = hashtags,
                        location = location
                    )
                }
                else -> {
                    cloudSync.createPost(
                        authorId = uid,
                        mediaType = if (isPickedVideo) "VIDEO" else "PHOTO",
                        mediaUri = savedUri,
                        caption = caption,
                        music = selectedMusic,
                        manualMusicTitle = musicTitle,
                        hashtags = hashtags,
                        location = location
                    )
                }
            }
            _isUploading.value = false
            result.onSuccess {
                val videoNote = if (isPickedVideo && pickedUri != null) {
                    " (note: video plays on this device; enable Firebase Storage for cross-device video hosting)"
                } else ""
                when (mode) {
                    "STORY" -> {
                        _snackbar.value = "Story published (24h)$videoNote"
                        _activeTab.value = VibeTab.HOME
                    }
                    "REEL" -> {
                        _snackbar.value = "Reel shared$videoNote"
                        _activeTab.value = VibeTab.REELS
                    }
                    else -> {
                        _snackbar.value = "Post shared to feed$videoNote"
                        _activeTab.value = VibeTab.HOME
                    }
                }
                onDone()
            }.onFailure { err ->
                _snackbar.value = err.message ?: "Failed to publish"
            }
        }
    }

    // Stories
    fun markStoryViewed(storyId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { cloudSync.markStoryViewed(storyId, uid) }
    }

    fun replyToStory(story: StoryEntity, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.replyToStory(story, uid, text)
            _snackbar.value = "Reply sent"
        }
    }

    // Messaging
    fun openChat(peerUserId: String) {
        pushOverlay(VibeOverlay.Chat(peerUserId))
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { cloudSync.markConversationSeen(uid, peerUserId) }
    }

    fun markChatSeen(peerUserId: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { cloudSync.markConversationSeen(uid, peerUserId) }
    }

    fun sendTextMessage(peerUserId: String, text: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.sendMessage(uid, peerUserId, "TEXT", text)
        }
    }

    fun sendMediaMessage(peerUserId: String, uri: Uri, isVideo: Boolean) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            val saved = if (isVideo) {
                MediaHelper.copyVideoToInternal(getApplication(), uri)
            } else {
                MediaHelper.compressImageToDataUri(getApplication(), uri)
            } ?: return@launch
            cloudSync.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = if (isVideo) "VIDEO" else "IMAGE",
                content = if (isVideo) "Video message" else "Photo",
                mediaUri = saved
            ).onSuccess {
                if (isVideo) {
                    _snackbar.value = "Video saved locally (Firebase Storage needed for cross-device video)."
                }
            }
        }
    }

    fun sendVoiceMessage(peerUserId: String, fileUri: String, durationSec: Int) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.sendMessage(
                senderId = uid,
                receiverId = peerUserId,
                messageType = "VOICE",
                content = "Voice message",
                mediaUri = fileUri,
                durationSec = durationSec
            )
            _snackbar.value = "Voice note sent (audio file plays on sender device until Firebase Storage is enabled)."
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        viewModelScope.launch { cloudSync.reactToMessage(messageId, emoji) }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch { cloudSync.deleteMessage(messageId) }
    }

    // Notifications
    fun markAllNotificationsRead() {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { cloudSync.markAllNotificationsRead(uid) }
    }

    // Reports & Admin
    fun reportTarget(targetType: String, targetId: String, reason: String) {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            cloudSync.submitReport(uid, targetType, targetId, reason)
            _snackbar.value = "Report submitted for moderation"
        }
    }

    fun adminToggleSuspend(userId: String, currentSuspended: Boolean) {
        viewModelScope.launch {
            cloudSync.setUserSuspended(userId, !currentSuspended)
            _snackbar.value = if (!currentSuspended) "Account suspended" else "Account restored"
        }
    }

    fun adminToggleVerify(userId: String, currentVerified: Boolean) {
        viewModelScope.launch {
            cloudSync.setUserVerified(userId, !currentVerified)
        }
    }

    fun adminRemovePost(postId: String, remove: Boolean) {
        viewModelScope.launch {
            cloudSync.setPostRemoved(postId, remove)
            _snackbar.value = if (remove) "Content removed" else "Content restored"
        }
    }

    fun adminResolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            cloudSync.updateReportStatus(reportId, status)
        }
    }

    fun adminUpdateSetting(key: String, value: String) {
        viewModelScope.launch {
            cloudSync.updatePlatformSetting(key, value)
        }
    }
}
