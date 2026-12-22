package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        PostEntity::class,
        StoryEntity::class,
        StoryViewEntity::class,
        FollowEntity::class,
        LikeEntity::class,
        SaveEntity::class,
        CommentEntity::class,
        MessageEntity::class,
        NotificationEntity::class,
        ReportEntity::class,
        PlatformSettingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VibeDatabase : RoomDatabase() {
    abstract fun vibeDao(): VibeDao

    companion object {
        @Volatile
        private var INSTANCE: VibeDatabase? = null

        fun getInstance(context: Context): VibeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VibeDatabase::class.java,
                    "vibe_social.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object VibeSeedData {
    const val DEMO_ADMIN_ID = "user_vibe_admin"
    const val DEMO_USER_MAYA = "user_maya"
    const val DEMO_USER_MARCUS = "user_marcus"
    const val DEMO_USER_ELENA = "user_elena"
    const val DEMO_USER_KAI = "user_kai"

    suspend fun seedIfEmpty(dao: VibeDao) {
        if (dao.countUsers() > 0) return
        val now = System.currentTimeMillis()
        val hour = 60L * 60L * 1000L
        val minute = 60L * 1000L

        fun user(
            id: String,
            username: String,
            fullName: String,
            email: String,
            bio: String,
            avatar: String,
            verified: Boolean,
            admin: Boolean = false,
            online: Boolean = false,
            isPrivate: Boolean = false,
            ageHours: Long = 100
        ): UserEntity {
            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hash("vibe2026", salt)
            return UserEntity(
                id = id,
                username = username,
                fullName = fullName,
                email = email,
                passwordHash = hash,
                passwordSalt = salt,
                bio = bio,
                avatarUri = avatar,
                isVerified = verified,
                isPrivate = isPrivate,
                isSuspended = false,
                isAdmin = admin,
                isOnline = online,
                createdAt = now - ageHours * hour
            )
        }

        val users = listOf(
            user(
                id = DEMO_USER_MAYA,
                username = "maya.lens",
                fullName = "Maya Chen",
                email = "maya@vibe.local",
                bio = "Visual director & 35mm street frames.\nCapturing dusk light around the globe.",
                avatar = "res:img_post_city",
                verified = true,
                online = true,
                ageHours = 720
            ),
            user(
                id = DEMO_USER_MARCUS,
                username = "marcus.studio",
                fullName = "Marcus Rivera",
                email = "marcus@vibe.local",
                bio = "Spatial designer • Concrete, light & silence\nBrooklyn & Milan",
                avatar = "res:img_post_studio",
                verified = true,
                online = true,
                ageHours = 640
            ),
            user(
                id = DEMO_USER_ELENA,
                username = "elena.roams",
                fullName = "Elena Vance",
                email = "elena@vibe.local",
                bio = "Coastal trails, analog film & slow mornings.",
                avatar = "res:img_post_coast",
                verified = false,
                online = false,
                ageHours = 500
            ),
            user(
                id = DEMO_USER_KAI,
                username = "kai.brew",
                fullName = "Kai Tanaka",
                email = "kai@vibe.local",
                bio = "Single origin pour-over & ceramics\nKyoto → Copenhagen",
                avatar = "res:img_post_coffee",
                verified = true,
                online = true,
                ageHours = 420
            ),
            user(
                id = DEMO_ADMIN_ID,
                username = "vibe.mod",
                fullName = "Vibe Admin",
                email = "admin@vibe.local",
                bio = "Platform moderation & safety desk.",
                avatar = "res:ic_vibe_icon_fg",
                verified = true,
                admin = true,
                online = true,
                ageHours = 900
            )
        )
        dao.insertUsers(users)

        val posts = listOf(
            PostEntity(
                id = "post_1",
                authorId = DEMO_USER_MAYA,
                mediaType = "PHOTO",
                mediaUri = "res:img_post_city",
                caption = "Blue hour after the rain hits different when the lamps wake up. Shot on 50mm.",
                hashtags = "#city #bluehour #streetphotography #film",
                location = "Paris, France",
                taggedUsernames = "marcus.studio",
                createdAt = now - 25 * minute
            ),
            PostEntity(
                id = "post_2",
                authorId = DEMO_USER_KAI,
                mediaType = "PHOTO",
                mediaUri = "res:img_post_coffee",
                caption = "Morning geometry on raw travertine. Iced oat latte + Washed Ethiopia V60.",
                hashtags = "#coffee #minimal #morning #design",
                location = "Kyoto, Japan",
                createdAt = now - 2 * hour
            ),
            PostEntity(
                id = "reel_1",
                authorId = DEMO_USER_ELENA,
                mediaType = "REEL",
                mediaUri = "res:img_post_coast",
                caption = "Golden hour above the basalt cliffs. Wait for the tide break at sunset.",
                musicTitle = "Nordic Drift — Ambient Cuts",
                hashtags = "#travel #coast #reels #nature",
                location = "Faroe Islands",
                createdAt = now - 3 * hour
            ),
            PostEntity(
                id = "post_3",
                authorId = DEMO_USER_MARCUS,
                mediaType = "PHOTO",
                mediaUri = "res:img_post_studio",
                caption = "Late sun carving shadows across the new studio loft. Kept the palette raw concrete & oak.",
                hashtags = "#design #architecture #studio #minimal",
                location = "Brooklyn, NY",
                taggedUsernames = "maya.lens",
                createdAt = now - 6 * hour
            ),
            PostEntity(
                id = "reel_2",
                authorId = DEMO_USER_MAYA,
                mediaType = "REEL",
                mediaUri = "res:img_post_city",
                caption = "Night walk soundtrack & neon reflections in the rain.",
                musicTitle = "Midnight Echo — Lo-Fi Sessions",
                hashtags = "#city #reels #night #street",
                location = "Lyon, France",
                createdAt = now - 9 * hour
            ),
            PostEntity(
                id = "post_4",
                authorId = DEMO_USER_ELENA,
                mediaType = "PHOTO",
                mediaUri = "res:img_post_coast",
                caption = "Where the dark stone meets the Atlantic surf. No filter needed.",
                hashtags = "#coast #travel #landscape",
                location = "Vík, Iceland",
                createdAt = now - 16 * hour
            ),
            PostEntity(
                id = "reel_3",
                authorId = DEMO_USER_KAI,
                mediaType = "REEL",
                mediaUri = "res:img_post_coffee",
                caption = "Slow Sunday pour-over ritual in 15 seconds.",
                musicTitle = "Sunday Ceramic — Acoustic Tape",
                hashtags = "#coffee #reels #slowliving",
                location = "Copenhagen, Denmark",
                createdAt = now - 22 * hour
            ),
            PostEntity(
                id = "post_5",
                authorId = DEMO_USER_MARCUS,
                mediaType = "VIDEO",
                mediaUri = "res:img_post_studio",
                caption = "Quick light study walkthrough from 4PM to dusk inside the arch loft.",
                musicTitle = "Warm Oak — Instrumental",
                hashtags = "#architecture #design #video",
                location = "Milan, Italy",
                createdAt = now - 30 * hour
            )
        )
        dao.insertPosts(posts)

        val stories = listOf(
            StoryEntity(
                id = "story_1",
                authorId = DEMO_USER_MAYA,
                mediaUri = "res:img_post_city",
                mediaType = "PHOTO",
                caption = "Rainy evening shoot wrap ✨",
                createdAt = now - 1 * hour,
                expiresAt = now + 23 * hour
            ),
            StoryEntity(
                id = "story_2",
                authorId = DEMO_USER_MARCUS,
                mediaUri = "res:img_post_studio",
                mediaType = "PHOTO",
                caption = "Sun hitting the arches right now",
                createdAt = now - 2 * hour,
                expiresAt = now + 22 * hour
            ),
            StoryEntity(
                id = "story_3",
                authorId = DEMO_USER_KAI,
                mediaUri = "res:img_post_coffee",
                mediaType = "PHOTO",
                caption = "First dial-in of the week ☕",
                createdAt = now - 3 * hour,
                expiresAt = now + 21 * hour
            ),
            StoryEntity(
                id = "story_4",
                authorId = DEMO_USER_ELENA,
                mediaUri = "res:img_post_coast",
                mediaType = "PHOTO",
                caption = "Cliffside camp tonight",
                isPrivateOnly = true,
                createdAt = now - 4 * hour,
                expiresAt = now + 20 * hour
            )
        )
        dao.insertStories(stories)

        val follows = listOf(
            FollowEntity(DEMO_USER_MAYA, DEMO_USER_MARCUS, now - 10 * hour),
            FollowEntity(DEMO_USER_MAYA, DEMO_USER_KAI, now - 9 * hour),
            FollowEntity(DEMO_USER_MAYA, DEMO_USER_ELENA, now - 8 * hour),
            FollowEntity(DEMO_USER_MARCUS, DEMO_USER_MAYA, now - 7 * hour),
            FollowEntity(DEMO_USER_KAI, DEMO_USER_MAYA, now - 6 * hour),
            FollowEntity(DEMO_USER_ELENA, DEMO_USER_MAYA, now - 5 * hour),
            FollowEntity(DEMO_USER_ELENA, DEMO_USER_MARCUS, now - 4 * hour),
            FollowEntity(DEMO_USER_KAI, DEMO_USER_MARCUS, now - 3 * hour)
        )
        dao.insertFollows(follows)

        val likes = listOf(
            LikeEntity("post_1", DEMO_USER_MARCUS),
            LikeEntity("post_1", DEMO_USER_KAI),
            LikeEntity("post_1", DEMO_USER_ELENA),
            LikeEntity("post_2", DEMO_USER_MAYA),
            LikeEntity("post_2", DEMO_USER_MARCUS),
            LikeEntity("reel_1", DEMO_USER_MAYA),
            LikeEntity("reel_1", DEMO_USER_KAI),
            LikeEntity("post_3", DEMO_USER_MAYA),
            LikeEntity("post_3", DEMO_USER_ELENA),
            LikeEntity("reel_2", DEMO_USER_KAI),
            LikeEntity("reel_2", DEMO_USER_MARCUS),
            LikeEntity("post_4", DEMO_USER_MAYA),
            LikeEntity("reel_3", DEMO_USER_MAYA)
        )
        dao.insertLikes(likes)

        val comments = listOf(
            CommentEntity("cmt_1", "post_1", DEMO_USER_MARCUS, "Those wet street reflections are insane.", now - 18 * minute),
            CommentEntity("cmt_2", "post_1", DEMO_USER_KAI, "Need to bring my camera out next rainy night!", now - 10 * minute),
            CommentEntity("cmt_3", "post_2", DEMO_USER_MAYA, "Best lighting on that stone table.", now - 1 * hour),
            CommentEntity("cmt_4", "reel_1", DEMO_USER_MAYA, "Pure cinema. Where is this viewpoint?", now - 2 * hour),
            CommentEntity("cmt_5", "post_3", DEMO_USER_ELENA, "The shadow lines across the oak floor!", now - 4 * hour)
        )
        dao.insertComments(comments)

        val convMayaMarcus = makeConversationKey(DEMO_USER_MAYA, DEMO_USER_MARCUS)
        val convMayaKai = makeConversationKey(DEMO_USER_MAYA, DEMO_USER_KAI)
        val messages = listOf(
            MessageEntity(
                id = "msg_1",
                conversationKey = convMayaMarcus,
                senderId = DEMO_USER_MARCUS,
                receiverId = DEMO_USER_MAYA,
                messageType = "TEXT",
                content = "Are we still shooting the loft light study at 5?",
                isSeen = true,
                createdAt = now - 45 * minute
            ),
            MessageEntity(
                id = "msg_2",
                conversationKey = convMayaMarcus,
                senderId = DEMO_USER_MAYA,
                receiverId = DEMO_USER_MARCUS,
                messageType = "TEXT",
                content = "Yes! Bringing the 35mm and tripod.",
                reactionEmoji = "🔥",
                isSeen = true,
                createdAt = now - 32 * minute
            ),
            MessageEntity(
                id = "msg_3",
                conversationKey = convMayaMarcus,
                senderId = DEMO_USER_MARCUS,
                receiverId = DEMO_USER_MAYA,
                messageType = "TEXT",
                content = "Golden hour looks unreal today, see you soon!",
                isSeen = false,
                createdAt = now - 8 * minute
            ),
            MessageEntity(
                id = "msg_4",
                conversationKey = convMayaKai,
                senderId = DEMO_USER_KAI,
                receiverId = DEMO_USER_MAYA,
                messageType = "TEXT",
                content = "Saved a bag of that Ethiopian roast for you ☕",
                isSeen = false,
                createdAt = now - 19 * minute
            )
        )
        dao.insertMessages(messages)

        val notifications = listOf(
            NotificationEntity("n_1", DEMO_USER_MAYA, DEMO_USER_MARCUS, "COMMENT", "post_1", "Those wet street reflections are insane.", false, now - 18 * minute),
            NotificationEntity("n_2", DEMO_USER_MAYA, DEMO_USER_KAI, "LIKE", "post_1", "liked your photo", false, now - 22 * minute),
            NotificationEntity("n_3", DEMO_USER_MAYA, DEMO_USER_ELENA, "FOLLOW", "", "started following you", false, now - 1 * hour),
            NotificationEntity("n_4", DEMO_USER_MAYA, DEMO_USER_MARCUS, "MENTION", "post_3", "tagged you in a post", true, now - 5 * hour),
            NotificationEntity("n_5", DEMO_USER_MAYA, DEMO_USER_KAI, "MESSAGE", convMayaKai, "Saved a bag of that Ethiopian roast for you ☕", false, now - 19 * minute)
        )
        dao.insertNotifications(notifications)

        val reports = listOf(
            ReportEntity(
                id = "rep_1",
                reporterId = DEMO_USER_ELENA,
                targetType = "POST",
                targetId = "post_5",
                reason = "Duplicate promotional reel review",
                status = "OPEN",
                createdAt = now - 3 * hour
            ),
            ReportEntity(
                id = "rep_2",
                reporterId = DEMO_USER_KAI,
                targetType = "USER",
                targetId = DEMO_USER_ELENA,
                reason = "Requested privacy verification check",
                status = "OPEN",
                createdAt = now - 5 * hour
            )
        )
        dao.insertReports(reports)

        val settings = listOf(
            PlatformSettingEntity("maintenance_mode", "false"),
            PlatformSettingEntity("allow_video_uploads", "true"),
            PlatformSettingEntity("auto_flag_spam", "true"),
            PlatformSettingEntity("max_caption_length", "280")
        )
        dao.insertSettings(settings)
    }
}
