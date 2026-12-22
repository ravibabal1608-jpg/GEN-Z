package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true), Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val username: String,
    val fullName: String,
    val email: String,
    val passwordHash: String,
    val passwordSalt: String,
    val bio: String = "",
    val avatarUri: String = "res:img_post_city",
    val isVerified: Boolean = false,
    val isPrivate: Boolean = false,
    val isSuspended: Boolean = false,
    val isAdmin: Boolean = false,
    val isOnline: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "posts")
data class PostEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val mediaType: String = "PHOTO", // PHOTO, VIDEO, REEL
    val mediaUri: String,
    val caption: String = "",
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicPreviewUrl: String = "",
    val musicArtworkUrl: String = "",
    val hashtags: String = "",
    val location: String = "",
    val taggedUsernames: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isRemoved: Boolean = false
)

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val mediaUri: String,
    val mediaType: String = "PHOTO", // PHOTO, VIDEO
    val caption: String = "",
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicPreviewUrl: String = "",
    val musicArtworkUrl: String = "",
    val isPrivateOnly: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
)

@Entity(tableName = "story_views", primaryKeys = ["storyId", "viewerId"])
data class StoryViewEntity(
    val storyId: String,
    val viewerId: String,
    val viewedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "follows", primaryKeys = ["followerId", "followingId"])
data class FollowEntity(
    val followerId: String,
    val followingId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "likes", primaryKeys = ["postId", "userId"])
data class LikeEntity(
    val postId: String,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saves", primaryKeys = ["postId", "userId"])
data class SaveEntity(
    val postId: String,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "comments")
data class CommentEntity(
    @PrimaryKey val id: String,
    val postId: String,
    val authorId: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationKey: String,
    val senderId: String,
    val receiverId: String,
    val messageType: String = "TEXT", // TEXT, IMAGE, VIDEO, VOICE, STORY_REPLY
    val content: String = "",
    val mediaUri: String = "",
    val durationSec: Int = 0,
    val reactionEmoji: String = "",
    val isSeen: Boolean = false,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val recipientId: String,
    val actorId: String,
    val type: String, // FOLLOW, LIKE, COMMENT, MENTION, STORY_REPLY, MESSAGE
    val targetId: String = "",
    val previewText: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val id: String,
    val reporterId: String,
    val targetType: String, // POST, USER
    val targetId: String,
    val reason: String,
    val status: String = "OPEN", // OPEN, RESOLVED, DISMISSED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "platform_settings")
data class PlatformSettingEntity(
    @PrimaryKey val key: String,
    val value: String
)

fun makeConversationKey(a: String, b: String): String =
    if (a < b) "${a}__${b}" else "${b}__${a}"
