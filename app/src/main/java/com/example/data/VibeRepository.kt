package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class VibeRepository(
    private val dao: VibeDao,
    private val prefs: VibePreferences
) {
    val currentUserId: Flow<String?> = prefs.currentUserId
    val themeMode: Flow<ThemeMode> = prefs.themeMode

    val allUsers: Flow<List<UserEntity>> = dao.observeAllUsers()
    val activePosts: Flow<List<PostEntity>> = dao.observeActivePosts()
    val allPosts: Flow<List<PostEntity>> = dao.observeAllPosts()
    val allFollows: Flow<List<FollowEntity>> = dao.observeAllFollows()
    val allLikes: Flow<List<LikeEntity>> = dao.observeAllLikes()
    val allSaves: Flow<List<SaveEntity>> = dao.observeAllSaves()
    val allComments: Flow<List<CommentEntity>> = dao.observeAllComments()
    val allMessages: Flow<List<MessageEntity>> = dao.observeAllMessages()
    val allStoryViews: Flow<List<StoryViewEntity>> = dao.observeAllStoryViews()
    val allReports: Flow<List<ReportEntity>> = dao.observeAllReports()
    val platformSettings: Flow<List<PlatformSettingEntity>> = dao.observePlatformSettings()

    fun observeActiveStories(now: Long = System.currentTimeMillis()): Flow<List<StoryEntity>> =
        dao.observeActiveStories(now)

    fun observeNotifications(userId: String): Flow<List<NotificationEntity>> =
        dao.observeNotificationsFor(userId)

    suspend fun initialize() {
        VibeSeedData.seedIfEmpty(dao)
        dao.deleteExpiredStories(System.currentTimeMillis())
    }

    suspend fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)

    suspend fun signUp(
        fullName: String,
        username: String,
        email: String,
        password: String
    ): Result<UserEntity> {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9._]"), "")
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Enter your full name."))
        if (cleanUsername.length < 3) return Result.failure(IllegalArgumentException("Username must be at least 3 characters."))
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (password.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        if (dao.getUserByEmail(cleanEmail) != null) return Result.failure(IllegalArgumentException("Email is already registered."))
        if (dao.getUserByUsername(cleanUsername) != null) return Result.failure(IllegalArgumentException("Username is already taken."))

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash(password, salt)
        val user = UserEntity(
            id = "user_${UUID.randomUUID().toString().take(8)}",
            username = cleanUsername,
            fullName = cleanName,
            email = cleanEmail,
            passwordHash = hash,
            passwordSalt = salt,
            bio = "New on Vibe ✨",
            avatarUri = "res:img_post_studio",
            isOnline = true,
            createdAt = System.currentTimeMillis()
        )
        dao.insertUser(user)
        prefs.setCurrentUserId(user.id)
        return Result.success(user)
    }

    suspend fun login(emailOrUsername: String, password: String): Result<UserEntity> {
        val query = emailOrUsername.trim().lowercase()
        if (query.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your credentials."))
        }
        val user = dao.getUserByEmail(query) ?: dao.getUserByUsername(query)
            ?: return Result.failure(IllegalArgumentException("Account not found on this device."))
        if (user.isSuspended) {
            return Result.failure(IllegalStateException("This account is currently suspended."))
        }
        if (!PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)) {
            return Result.failure(IllegalArgumentException("Incorrect password."))
        }
        prefs.setCurrentUserId(user.id)
        return Result.success(user)
    }

    suspend fun switchToLocalUser(userId: String): Result<UserEntity> {
        val user = dao.getUserById(userId)
            ?: return Result.failure(IllegalArgumentException("Account not found."))
        if (user.isSuspended && !user.isAdmin) {
            return Result.failure(IllegalStateException("This account is currently suspended."))
        }
        prefs.setCurrentUserId(user.id)
        return Result.success(user)
    }

    suspend fun resetPassword(email: String, newPassword: String): Result<Unit> {
        val user = dao.getUserByEmail(email.trim().lowercase())
            ?: return Result.failure(IllegalArgumentException("No local account matches that email."))
        if (newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        }
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash(newPassword, salt)
        dao.updateUserPassword(user.id, hash, salt)
        return Result.success(Unit)
    }

    suspend fun logout() {
        prefs.setCurrentUserId(null)
    }

    suspend fun updateProfile(
        userId: String,
        fullName: String,
        username: String,
        bio: String,
        avatarUri: String,
        isPrivate: Boolean
    ): Result<Unit> {
        val current = dao.getUserById(userId) ?: return Result.failure(IllegalStateException("User not found."))
        val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9._]"), "")
        if (cleanUsername.length < 3) return Result.failure(IllegalArgumentException("Username must be at least 3 chars."))
        val existing = dao.getUserByUsername(cleanUsername)
        if (existing != null && existing.id != userId) {
            return Result.failure(IllegalArgumentException("Username already taken."))
        }
        dao.updateUser(
            current.copy(
                fullName = fullName.trim().ifBlank { current.fullName },
                username = cleanUsername,
                bio = bio.trim(),
                avatarUri = avatarUri.ifBlank { current.avatarUri },
                isPrivate = isPrivate
            )
        )
        return Result.success(Unit)
    }

    suspend fun toggleFollow(followerId: String, targetUserId: String, currentlyFollowing: Boolean) {
        if (followerId == targetUserId) return
        if (currentlyFollowing) {
            dao.deleteFollow(followerId, targetUserId)
        } else {
            dao.insertFollow(FollowEntity(followerId, targetUserId))
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientId = targetUserId,
                    actorId = followerId,
                    type = "FOLLOW",
                    previewText = "started following you"
                )
            )
        }
    }

    suspend fun toggleLike(postId: String, postAuthorId: String, userId: String, currentlyLiked: Boolean) {
        if (currentlyLiked) {
            dao.deleteLike(postId, userId)
        } else {
            dao.insertLike(LikeEntity(postId, userId))
            if (postAuthorId != userId) {
                dao.insertNotification(
                    NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientId = postAuthorId,
                        actorId = userId,
                        type = "LIKE",
                        targetId = postId,
                        previewText = "liked your post"
                    )
                )
            }
        }
    }

    suspend fun toggleSave(postId: String, userId: String, currentlySaved: Boolean) {
        if (currentlySaved) {
            dao.deleteSave(postId, userId)
        } else {
            dao.insertSave(SaveEntity(postId, userId))
        }
    }

    suspend fun addComment(postId: String, postAuthorId: String, authorId: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        dao.insertComment(
            CommentEntity(
                id = "cmt_${UUID.randomUUID().toString().take(8)}",
                postId = postId,
                authorId = authorId,
                text = clean
            )
        )
        if (postAuthorId != authorId) {
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientId = postAuthorId,
                    actorId = authorId,
                    type = "COMMENT",
                    targetId = postId,
                    previewText = clean.take(60)
                )
            )
        }
        // Check @mentions
        Regex("@([a-zA-Z0-9._]+)").findAll(clean).forEach { match ->
            val mentioned = dao.getUserByUsername(match.groupValues[1])
            if (mentioned != null && mentioned.id != authorId && mentioned.id != postAuthorId) {
                dao.insertNotification(
                    NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientId = mentioned.id,
                        actorId = authorId,
                        type = "MENTION",
                        targetId = postId,
                        previewText = "mentioned you: ${clean.take(48)}"
                    )
                )
            }
        }
    }

    suspend fun createPost(
        authorId: String,
        mediaType: String,
        mediaUri: String,
        caption: String,
        musicTitle: String,
        hashtags: String,
        location: String
    ) {
        val autoTags = Regex("#[a-zA-Z0-9_]+").findAll(caption).map { it.value.lowercase() }.joinToString(" ")
        val mergedTags = listOf(hashtags.trim(), autoTags).filter { it.isNotBlank() }.joinToString(" ")
        val postId = "${mediaType.lowercase()}_${UUID.randomUUID().toString().take(8)}"
        dao.insertPost(
            PostEntity(
                id = postId,
                authorId = authorId,
                mediaType = mediaType,
                mediaUri = mediaUri,
                caption = caption.trim(),
                musicTitle = musicTitle.trim(),
                hashtags = mergedTags,
                location = location.trim()
            )
        )
    }

    suspend fun createStory(
        authorId: String,
        mediaUri: String,
        mediaType: String,
        caption: String,
        isPrivateOnly: Boolean
    ) {
        val now = System.currentTimeMillis()
        dao.insertStory(
            StoryEntity(
                id = "story_${UUID.randomUUID().toString().take(8)}",
                authorId = authorId,
                mediaUri = mediaUri,
                mediaType = mediaType,
                caption = caption.trim(),
                isPrivateOnly = isPrivateOnly,
                createdAt = now,
                expiresAt = now + 24L * 60L * 60L * 1000L
            )
        )
    }

    suspend fun markStoryViewed(storyId: String, viewerId: String) {
        dao.insertStoryView(StoryViewEntity(storyId, viewerId))
    }

    suspend fun replyToStory(story: StoryEntity, senderId: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val convKey = makeConversationKey(senderId, story.authorId)
        dao.insertMessage(
            MessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                conversationKey = convKey,
                senderId = senderId,
                receiverId = story.authorId,
                messageType = "STORY_REPLY",
                content = clean,
                mediaUri = story.mediaUri
            )
        )
        if (story.authorId != senderId) {
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientId = story.authorId,
                    actorId = senderId,
                    type = "STORY_REPLY",
                    targetId = story.id,
                    previewText = "replied to your story: ${clean.take(48)}"
                )
            )
        }
    }

    suspend fun sendMessage(
        senderId: String,
        receiverId: String,
        messageType: String,
        content: String,
        mediaUri: String = "",
        durationSec: Int = 0
    ) {
        if (messageType == "TEXT" && content.isBlank()) return
        val convKey = makeConversationKey(senderId, receiverId)
        dao.insertMessage(
            MessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                conversationKey = convKey,
                senderId = senderId,
                receiverId = receiverId,
                messageType = messageType,
                content = content.trim(),
                mediaUri = mediaUri,
                durationSec = durationSec
            )
        )
        if (receiverId != senderId) {
            val preview = when (messageType) {
                "IMAGE" -> "Sent a photo"
                "VIDEO" -> "Sent a video"
                "VOICE" -> "Sent a voice message (${durationSec}s)"
                else -> content.trim().take(50)
            }
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientId = receiverId,
                    actorId = senderId,
                    type = "MESSAGE",
                    targetId = convKey,
                    previewText = preview
                )
            )
        }
    }

    suspend fun markConversationSeen(currentUserId: String, otherUserId: String) {
        dao.markConversationSeen(makeConversationKey(currentUserId, otherUserId), currentUserId)
    }

    suspend fun reactToMessage(messageId: String, emoji: String) {
        dao.setMessageReaction(messageId, emoji)
    }

    suspend fun deleteMessage(messageId: String) {
        dao.softDeleteMessage(messageId)
    }

    suspend fun markAllNotificationsRead(userId: String) {
        dao.markAllNotificationsRead(userId)
    }

    suspend fun submitReport(reporterId: String, targetType: String, targetId: String, reason: String) {
        dao.insertReport(
            ReportEntity(
                id = "rep_${UUID.randomUUID().toString().take(8)}",
                reporterId = reporterId,
                targetType = targetType,
                targetId = targetId,
                reason = reason.trim().ifBlank { "Community guideline review" }
            )
        )
    }

    // Admin actions
    suspend fun setUserSuspended(userId: String, suspended: Boolean) =
        dao.setUserSuspended(userId, suspended)

    suspend fun setUserVerified(userId: String, verified: Boolean) =
        dao.setUserVerified(userId, verified)

    suspend fun setPostRemoved(postId: String, removed: Boolean) =
        dao.setPostRemoved(postId, removed)

    suspend fun updateReportStatus(reportId: String, status: String) =
        dao.updateReportStatus(reportId, status)

    suspend fun updatePlatformSetting(key: String, value: String) =
        dao.upsertSetting(PlatformSettingEntity(key, value))
}
