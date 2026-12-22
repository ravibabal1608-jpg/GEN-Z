package com.example.data

import android.content.Context
import android.util.Log
import com.example.VibeApplication
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

enum class OperationType { CREATE, UPDATE, DELETE, LIST, GET, WRITE }

data class CloudSnapshotState(
    val isSynced: Boolean = false,
    val isAdmin: Boolean = false,
    val users: List<UserEntity> = emptyList(),
    val posts: List<PostEntity> = emptyList(),
    val stories: List<StoryEntity> = emptyList(),
    val storyViews: List<StoryViewEntity> = emptyList(),
    val follows: List<FollowEntity> = emptyList(),
    val likes: List<LikeEntity> = emptyList(),
    val saves: List<SaveEntity> = emptyList(),
    val comments: List<CommentEntity> = emptyList(),
    val messages: List<MessageEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val reports: List<ReportEntity> = emptyList(),
    val settings: List<PlatformSettingEntity> = emptyList(),
    val lastError: String? = null
)

class VibeFirestoreSync(context: Context? = null) {

    private val appContext: Context? = context?.applicationContext ?: context

    @Volatile
    private var authInstance: FirebaseAuth? = null

    @Volatile
    private var dbInstance: FirebaseFirestore? = null

    @Volatile
    var initError: String? = null
        private set

    private fun ensureFirebaseReady(): Boolean {
        if (authInstance != null && dbInstance != null) return true
        val ctx = appContext
        if (ctx != null && !VibeApplication.ensureFirebaseInitialized(ctx)) {
            initError = VibeApplication.lastFirebaseInitError
                ?: "Firebase could not be initialized. Check google-services.json."
            return false
        }
        return try {
            val a = authInstance ?: Firebase.auth
            val d = dbInstance ?: Firebase.firestore
            authInstance = a
            dbInstance = d
            initError = null
            true
        } catch (t: Throwable) {
            initError = t.message ?: t.javaClass.simpleName
            Log.e("VibeFirestoreSync", "Failed to acquire Firebase instances safely", t)
            false
        }
    }

    private val auth: FirebaseAuth
        get() = authInstance ?: run {
            ensureFirebaseReady()
            authInstance ?: throw IllegalStateException(initError ?: "Firebase Auth is not initialized.")
        }

    private val db: FirebaseFirestore
        get() = dbInstance ?: run {
            ensureFirebaseReady()
            dbInstance ?: throw IllegalStateException(initError ?: "Firebase Firestore is not initialized.")
        }

    private val listeners = mutableListOf<ListenerRegistration>()
    private var syncedUid: String? = null

    private val _cloudState = MutableStateFlow(CloudSnapshotState())
    val cloudState: StateFlow<CloudSnapshotState> = _cloudState.asStateFlow()

    private val _currentUserEmail = MutableStateFlow("")
    val currentUserEmail: StateFlow<String> = _currentUserEmail.asStateFlow()

    val currentFirebaseUser: FirebaseUser?
        get() = if (ensureFirebaseReady()) {
            runCatching { auth.currentUser }.getOrNull()
        } else {
            null
        }

    private fun handleFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String
    ): String {
        val u = authInstance?.let { runCatching { it.currentUser }.getOrNull() }
        val safeMsg = error.message ?: "Unknown Firestore error"
        Log.e(
            "FirestoreError",
            """{"operation":"$operationType","path":"$path","uid":"${u?.uid ?: ""}","email":"${u?.email ?: ""}","error":"${safeMsg.replace("\"", "'")}"}""",
            error
        )
        return safeMsg
    }

    private fun mapAuthError(e: Throwable): String {
        val code = (e as? FirebaseAuthException)?.errorCode
        return when (code) {
            "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password."
            "ERROR_USER_NOT_FOUND" -> "No account found with this email."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "This email is already registered."
            "ERROR_WEAK_PASSWORD" -> "Password must be at least 6 characters."
            "ERROR_USER_DISABLED" -> "This account has been disabled."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a moment and try again."
            "ERROR_NETWORK_REQUEST_FAILED" -> "Network error. Check your internet connection."
            else -> e.message ?: "Authentication failed. Please try again."
        }
    }

    private fun mapFirestoreError(e: Throwable): String {
        val code = (e as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Firestore permission denied. Check that firestore.rules are published in Firebase Console (vibe-c7721)."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Firestore database not found. Make sure Cloud Firestore (default) is created in Firebase Console (vibe-c7721)."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Network unavailable. Check your internet connection and try again."
            else -> e.message ?: "Cloud sync error. Please try again."
        }
    }

    private fun safeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { UUID.randomUUID().toString() }

    private fun sanitizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9._]"), "").take(40)

    private fun fallbackUsernameFromEmail(email: String, uid: String): String {
        val base = email.substringBefore("@").lowercase().replace(Regex("[^a-z0-9._]"), "")
        return when {
            base.length >= 3 -> base.take(32)
            base.isNotBlank() -> "${base}_${uid.take(4).lowercase()}"
            else -> "vibe_${uid.take(6).lowercase()}"
        }.take(40)
    }

    private suspend fun pickAvailableUsername(desired: String, excludeUid: String): String {
        val candidate = desired.take(40).ifBlank { "vibe_${excludeUid.take(6).lowercase()}" }
        val existing = runCatching {
            db.collection("users").whereEqualTo("username", candidate).limit(2).get().await()
        }.getOrNull()
        if (existing == null || existing.documents.none { it.id != excludeUid }) {
            return candidate
        }
        val suffix = excludeUid.take(5).lowercase().replace(Regex("[^a-z0-9]"), "x")
        return "${candidate.take(34)}_$suffix"
    }

    private fun buildSearchKeywords(username: String, fullName: String): List<String> {
        val tokens = linkedSetOf<String>()
        val u = username.trim().lowercase()
        val f = fullName.trim().lowercase()
        if (u.isNotBlank()) tokens.add(u)
        f.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { tokens.add(it) }
        if (u.length >= 3) tokens.add(u.take(3))
        if (u.length >= 5) tokens.add(u.take(5))
        return tokens.take(20)
    }

    private fun DocumentSnapshot.tsMillis(field: String): Long =
        getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: (get(field) as? Timestamp)?.toDate()?.time
            ?: getLong(field)
            ?: System.currentTimeMillis()

    private fun DocumentSnapshot.toUserEntityOrNull(currentUid: String, isSelfAdmin: Boolean): UserEntity? {
        val id = docUidOrId(this)
        val rawUsername = getString("username").orEmpty().trim()
        val rawFullName = getString("fullName").orEmpty().trim()
        val username = rawUsername.ifBlank {
            rawFullName.lowercase().replace(Regex("[^a-z0-9._]"), "").ifBlank { "user_${id.take(6).lowercase()}" }
        }
        val fullName = rawFullName.ifBlank { username }
        val emailForSelf = if (id == currentUid) _currentUserEmail.value else ""
        return UserEntity(
            id = id,
            username = username,
            fullName = fullName,
            email = emailForSelf,
            passwordHash = "",
            passwordSalt = "",
            bio = getString("bio").orEmpty(),
            avatarUri = getString("avatarUri").orEmpty().ifBlank { "res:img_post_studio" },
            isVerified = getBoolean("isVerified") ?: false,
            isPrivate = getBoolean("isPrivate") ?: false,
            isSuspended = getBoolean("isSuspended") ?: false,
            isAdmin = if (id == currentUid) isSelfAdmin else false,
            isOnline = getBoolean("isOnline") ?: false,
            createdAt = tsMillis("createdAt")
        )
    }

    private fun docUidOrId(doc: DocumentSnapshot): String =
        doc.id.ifBlank { doc.getString("uid").orEmpty() }

    private val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    private suspend fun ensureUserProfileExists(
        user: FirebaseUser,
        cleanEmail: String
    ): Result<Unit> {
        val uid = user.uid
        return try {
            val doc = db.collection("users").document(uid).get().await()
            if (!doc.exists()) {
                val baseUsername = fallbackUsernameFromEmail(cleanEmail, uid)
                val finalUsername = pickAvailableUsername(baseUsername, uid)
                val derivedName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
                    ?: baseUsername.replaceFirstChar { it.uppercase() }
                val profile = hashMapOf<String, Any>(
                    "uid" to uid,
                    "username" to finalUsername,
                    "fullName" to derivedName.take(80),
                    "bio" to "New on Vibe",
                    "avatarUri" to "res:img_post_studio",
                    "isVerified" to false,
                    "isPrivate" to false,
                    "isSuspended" to false,
                    "isOnline" to true,
                    "searchKeywords" to buildSearchKeywords(finalUsername, derivedName),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid).set(profile).await()
                if (cleanEmail.matches(emailRegex)) {
                    runCatching {
                        db.collection("users").document(uid)
                            .collection("private").document("info")
                            .set(
                                hashMapOf<String, Any>(
                                    "uid" to uid,
                                    "email" to cleanEmail,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    }.onFailure {
                        handleFirestoreError(it, OperationType.CREATE, "users/$uid/private/info")
                    }
                }
            } else if (doc.getBoolean("isSuspended") == true) {
                return Result.failure(IllegalStateException("This account is currently suspended."))
            } else {
                setUserOnline(uid, true)
                if (cleanEmail.matches(emailRegex)) {
                    runCatching {
                        val infoRef = db.collection("users").document(uid)
                            .collection("private").document("info")
                        if (!infoRef.get().await().exists()) {
                            infoRef.set(
                                hashMapOf<String, Any>(
                                    "uid" to uid,
                                    "email" to cleanEmail,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(IllegalStateException(if (e is FirebaseFirestoreException) mapFirestoreError(e) else msg))
        }
    }

    // ---------- Auth ----------

    suspend fun signUpEmail(
        fullName: String,
        username: String,
        email: String,
        password: String
    ): Result<String> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(initError ?: "Firebase is not ready. Please restart the app."))
        }
        val cleanName = fullName.trim()
        val cleanUsername = sanitizeUsername(username)
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Enter your full name."))
        if (cleanUsername.length < 3) {
            return Result.failure(IllegalArgumentException("Username must be at least 3 letters or numbers (a-z, 0-9, ., _)."))
        }
        if (!cleanEmail.matches(emailRegex) || cleanEmail.length !in 5..254) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }

        var createdUser: FirebaseUser? = null
        return try {
            val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Could not create user."))
            createdUser = user
            val uid = user.uid

            // Verify username uniqueness after auth (requires authenticated read)
            val existingByUsername = runCatching {
                db.collection("users").whereEqualTo("username", cleanUsername).limit(1).get().await()
            }.getOrNull()

            if (existingByUsername != null && existingByUsername.documents.any { it.id != uid }) {
                runCatching { user.delete().await() }
                auth.signOut()
                return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
            }

            // Mirror displayName on Firebase Auth profile
            runCatching {
                user.updateProfile(userProfileChangeRequest { displayName = cleanName.take(80) }).await()
            }

            val profile = hashMapOf<String, Any>(
                "uid" to uid,
                "username" to cleanUsername,
                "fullName" to cleanName.take(80),
                "bio" to "New on Vibe",
                "avatarUri" to "res:img_post_studio",
                "isVerified" to false,
                "isPrivate" to false,
                "isSuspended" to false,
                "isOnline" to true,
                "searchKeywords" to buildSearchKeywords(cleanUsername, cleanName),
                "createdAt" to FieldValue.serverTimestamp()
            )
            try {
                db.collection("users").document(uid).set(profile).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (fsErr: Exception) {
                handleFirestoreError(fsErr, OperationType.CREATE, "users/$uid")
                // Avoid trapping the user in a broken signed-in session without a Firestore profile
                auth.signOut()
                return Result.failure(IllegalStateException(mapFirestoreError(fsErr)))
            }

            // Private PII subcollection write (non-fatal so public profile stays usable)
            runCatching {
                val privateInfo = hashMapOf<String, Any>(
                    "uid" to uid,
                    "email" to cleanEmail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid)
                    .collection("private").document("info")
                    .set(privateInfo).await()
            }.onFailure {
                handleFirestoreError(it, OperationType.CREATE, "users/$uid/private/info")
            }

            _currentUserEmail.value = cleanEmail
            Result.success(uid)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "auth/signup")
            if (createdUser != null && auth.currentUser?.uid == createdUser.uid) {
                runCatching { auth.signOut() }
            }
            Result.failure(
                IllegalStateException(
                    if (e is FirebaseFirestoreException) mapFirestoreError(e) else mapAuthError(e)
                )
            )
        }
    }

    suspend fun loginEmail(emailOrUsername: String, password: String): Result<String> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(initError ?: "Firebase is not ready. Please restart the app."))
        }
        val clean = emailOrUsername.trim().lowercase()
        if (clean.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your email and password."))
        }
        if (!clean.matches(emailRegex)) {
            return Result.failure(IllegalArgumentException("Please sign in with your registered email address."))
        }
        return try {
            val res = auth.signInWithEmailAndPassword(clean, password).await()
            val user = res.user ?: return Result.failure(IllegalStateException("Sign in failed."))
            val email = user.email?.trim()?.lowercase().orEmpty().ifBlank { clean }

            val profileCheck = ensureUserProfileExists(user, email)
            if (profileCheck.isFailure) {
                val errMsg = profileCheck.exceptionOrNull()?.message ?: "Could not load your profile from Firestore."
                auth.signOut()
                return Result.failure(IllegalStateException(errMsg))
            }

            _currentUserEmail.value = email
            Result.success(user.uid)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "auth/login")
            Result.failure(
                IllegalStateException(
                    if (e is FirebaseFirestoreException) mapFirestoreError(e) else mapAuthError(e)
                )
            )
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(initError ?: "Firebase is not ready. Please restart the app."))
        }
        val clean = email.trim().lowercase()
        if (!clean.matches(emailRegex)) {
            return Result.failure(IllegalArgumentException("Enter a valid registered email address."))
        }
        return try {
            auth.sendPasswordResetEmail(clean).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    suspend fun logout() {
        val activeAuth = authInstance
        val uid = activeAuth?.let { runCatching { it.currentUser?.uid }.getOrNull() }
        if (uid != null) {
            runCatching { setUserOnline(uid, false) }
        }
        stopSync()
        runCatching { activeAuth?.signOut() }
        _currentUserEmail.value = ""
    }

    private suspend fun setUserOnline(uid: String, online: Boolean) {
        runCatching {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "isOnline" to online,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    // ---------- Realtime Snapshot Sync ----------

    suspend fun startSyncForCurrentUser() {
        if (!ensureFirebaseReady()) {
            _cloudState.value = _cloudState.value.copy(lastError = initError)
            return
        }
        val user = runCatching { auth.currentUser }.getOrNull() ?: run {
            stopSync()
            return
        }
        val uid = user.uid
        if (syncedUid == uid && listeners.isNotEmpty()) return
        stopSync()
        syncedUid = uid
        _currentUserEmail.value = user.email.orEmpty()

        // Actually guarantee own users/{uid} profile exists in Firestore (cross-device visibility)
        val profileReady = ensureUserProfileExists(user, user.email?.trim()?.lowercase().orEmpty())
        val isAdmin = runCatching {
            db.collection("admins").document(uid).get().await().exists()
        }.getOrDefault(false)

        _cloudState.value = _cloudState.value.copy(
            isAdmin = isAdmin,
            isSynced = false,
            lastError = profileReady.exceptionOrNull()?.message
        )

        // Load own private email doc if available
        runCatching {
            val info = db.collection("users").document(uid).collection("private").document("info").get().await()
            val email = info.getString("email")
            if (!email.isNullOrBlank()) _currentUserEmail.value = email
        }

        // 1. Users (all signed-in users can search & discover profiles in realtime)
        listeners += db.collection("users")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    val msg = handleFirestoreError(err, OperationType.LIST, "users")
                    _cloudState.value = _cloudState.value.copy(lastError = mapFirestoreError(err).ifBlank { msg })
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toUserEntityOrNull(uid, _cloudState.value.isAdmin)
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(users = list, isSynced = true, lastError = null)
            }

        // 2. Posts & Reels
        listeners += db.collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "posts")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val authorId = doc.getString("authorId") ?: return@mapNotNull null
                    val mediaUri = doc.getString("mediaUri") ?: return@mapNotNull null
                    PostEntity(
                        id = doc.id,
                        authorId = authorId,
                        mediaType = doc.getString("mediaType") ?: "PHOTO",
                        mediaUri = mediaUri,
                        caption = doc.getString("caption").orEmpty(),
                        musicTitle = doc.getString("musicTitle").orEmpty(),
                        musicArtist = doc.getString("musicArtist").orEmpty(),
                        musicPreviewUrl = doc.getString("musicPreviewUrl").orEmpty(),
                        musicArtworkUrl = doc.getString("musicArtworkUrl").orEmpty(),
                        hashtags = doc.getString("hashtags").orEmpty(),
                        location = doc.getString("location").orEmpty(),
                        taggedUsernames = doc.getString("taggedUsernames").orEmpty(),
                        createdAt = doc.tsMillis("createdAt"),
                        isRemoved = doc.getBoolean("isRemoved") ?: false
                    )
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(posts = list)
            }

        // 3. Stories (split into rules-enforced public, own, and Close Friends shared with me)
        val publicStories = linkedMapOf<String, StoryEntity>()
        val ownStories = linkedMapOf<String, StoryEntity>()
        val sharedPrivateStories = linkedMapOf<String, StoryEntity>()

        fun emitMergedStories() {
            val now = System.currentTimeMillis()
            val merged = linkedMapOf<String, StoryEntity>()
            publicStories.forEach { (k, v) -> if (v.expiresAt > now) merged[k] = v }
            ownStories.forEach { (k, v) -> if (v.expiresAt > now) merged[k] = v }
            sharedPrivateStories.forEach { (k, v) -> if (v.expiresAt > now) merged[k] = v }
            _cloudState.value = _cloudState.value.copy(
                stories = merged.values.sortedByDescending { it.createdAt }
            )
        }

        fun DocumentSnapshot.toStoryOrNull(): StoryEntity? {
            val authorId = getString("authorId") ?: return null
            val mediaUri = getString("mediaUri") ?: return null
            val expires = getLong("expiresAtMs") ?: (tsMillis("createdAt") + 24L * 3600L * 1000L)
            return StoryEntity(
                id = id,
                authorId = authorId,
                mediaUri = mediaUri,
                mediaType = getString("mediaType") ?: "PHOTO",
                caption = getString("caption").orEmpty(),
                musicTitle = getString("musicTitle").orEmpty(),
                musicArtist = getString("musicArtist").orEmpty(),
                musicPreviewUrl = getString("musicPreviewUrl").orEmpty(),
                musicArtworkUrl = getString("musicArtworkUrl").orEmpty(),
                isPrivateOnly = getBoolean("isPrivateOnly") ?: false,
                createdAt = tsMillis("createdAt"),
                expiresAt = expires
            )
        }

        listeners += db.collection("stories")
            .whereEqualTo("isPrivateOnly", false)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "stories/public")
                    return@addSnapshotListener
                }
                publicStories.clear()
                snap?.documents?.forEach { doc ->
                    doc.toStoryOrNull()?.let { publicStories[doc.id] = it }
                }
                emitMergedStories()
            }

        listeners += db.collection("stories")
            .whereEqualTo("authorId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "stories/own")
                    return@addSnapshotListener
                }
                ownStories.clear()
                snap?.documents?.forEach { doc ->
                    doc.toStoryOrNull()?.let { ownStories[doc.id] = it }
                }
                emitMergedStories()
            }

        listeners += db.collection("stories")
            .whereArrayContains("allowedViewerIds", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "stories/close_friends")
                    return@addSnapshotListener
                }
                sharedPrivateStories.clear()
                snap?.documents?.forEach { doc ->
                    doc.toStoryOrNull()?.let { sharedPrivateStories[doc.id] = it }
                }
                emitMergedStories()
            }

        // 4. Story Views (strictly my own viewed receipts + viewers of my stories)
        val myViewedReceipts = linkedMapOf<String, StoryViewEntity>()
        val viewersOfMyStories = linkedMapOf<String, StoryViewEntity>()

        fun emitMergedStoryViews() {
            val merged = linkedMapOf<String, StoryViewEntity>()
            merged.putAll(myViewedReceipts)
            merged.putAll(viewersOfMyStories)
            _cloudState.value = _cloudState.value.copy(storyViews = merged.values.toList())
        }

        listeners += db.collection("storyViews")
            .whereEqualTo("viewerId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "storyViews/viewer")
                    return@addSnapshotListener
                }
                myViewedReceipts.clear()
                snap?.documents?.forEach { doc ->
                    val storyId = doc.getString("storyId") ?: return@forEach
                    val viewerId = doc.getString("viewerId") ?: return@forEach
                    myViewedReceipts[doc.id] = StoryViewEntity(storyId, viewerId, doc.tsMillis("viewedAt"))
                }
                emitMergedStoryViews()
            }

        listeners += db.collection("storyViews")
            .whereEqualTo("storyAuthorId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "storyViews/author")
                    return@addSnapshotListener
                }
                viewersOfMyStories.clear()
                snap?.documents?.forEach { doc ->
                    val storyId = doc.getString("storyId") ?: return@forEach
                    val viewerId = doc.getString("viewerId") ?: return@forEach
                    viewersOfMyStories[doc.id] = StoryViewEntity(storyId, viewerId, doc.tsMillis("viewedAt"))
                }
                emitMergedStoryViews()
            }

        // 5. Follows
        listeners += db.collection("follows")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "follows")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val followerId = doc.getString("followerId") ?: return@mapNotNull null
                    val followingId = doc.getString("followingId") ?: return@mapNotNull null
                    FollowEntity(followerId, followingId, doc.tsMillis("createdAt"))
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(follows = list)
            }

        // 6. Likes
        listeners += db.collection("likes")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "likes")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val postId = doc.getString("postId") ?: return@mapNotNull null
                    val userId = doc.getString("userId") ?: return@mapNotNull null
                    LikeEntity(postId, userId, doc.tsMillis("createdAt"))
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(likes = list)
            }

        // 7. Saves (strictly owner-scoped query matching firestore.rules)
        listeners += db.collection("saves")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "saves")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val postId = doc.getString("postId") ?: return@mapNotNull null
                    val userId = doc.getString("userId") ?: return@mapNotNull null
                    SaveEntity(postId, userId, doc.tsMillis("createdAt"))
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(saves = list)
            }

        // 8. Comments
        listeners += db.collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "comments")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val postId = doc.getString("postId") ?: return@mapNotNull null
                    val authorId = doc.getString("authorId") ?: return@mapNotNull null
                    val text = doc.getString("text") ?: return@mapNotNull null
                    CommentEntity(doc.id, postId, authorId, text, doc.tsMillis("createdAt"))
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(comments = list)
            }

        // 9. Direct Messages (strictly participant-scoped query matching firestore.rules)
        listeners += db.collection("messages")
            .whereArrayContains("participantIds", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "messages")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val convKey = doc.getString("conversationKey") ?: return@mapNotNull null
                    val senderId = doc.getString("senderId") ?: return@mapNotNull null
                    val receiverId = doc.getString("receiverId") ?: return@mapNotNull null
                    MessageEntity(
                        id = doc.id,
                        conversationKey = convKey,
                        senderId = senderId,
                        receiverId = receiverId,
                        messageType = doc.getString("messageType") ?: "TEXT",
                        content = doc.getString("content").orEmpty(),
                        mediaUri = doc.getString("mediaUri").orEmpty(),
                        durationSec = (doc.getLong("durationSec") ?: 0L).toInt(),
                        reactionEmoji = doc.getString("reactionEmoji").orEmpty(),
                        isSeen = doc.getBoolean("isSeen") ?: false,
                        isDeleted = doc.getBoolean("isDeleted") ?: false,
                        createdAt = doc.tsMillis("createdAt")
                    )
                }.orEmpty().sortedBy { it.createdAt }
                _cloudState.value = _cloudState.value.copy(messages = list)
            }

        // 10. Notifications (strictly recipient-scoped query matching firestore.rules)
        listeners += db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "notifications")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val recipientId = doc.getString("recipientId") ?: return@mapNotNull null
                    val actorId = doc.getString("actorId") ?: return@mapNotNull null
                    val type = doc.getString("type") ?: return@mapNotNull null
                    NotificationEntity(
                        id = doc.id,
                        recipientId = recipientId,
                        actorId = actorId,
                        type = type,
                        targetId = doc.getString("targetId").orEmpty(),
                        previewText = doc.getString("previewText").orEmpty(),
                        isRead = doc.getBoolean("isRead") ?: false,
                        createdAt = doc.tsMillis("createdAt")
                    )
                }.orEmpty().sortedByDescending { it.createdAt }
                _cloudState.value = _cloudState.value.copy(notifications = list)
            }

        // 11. Reports (all if admin, otherwise reporter-only matching firestore.rules)
        val reportsQuery = if (isAdmin) {
            db.collection("reports")
        } else {
            db.collection("reports").whereEqualTo("reporterId", uid)
        }
        listeners += reportsQuery.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "reports")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull { doc ->
                val reporterId = doc.getString("reporterId") ?: return@mapNotNull null
                ReportEntity(
                    id = doc.id,
                    reporterId = reporterId,
                    targetType = doc.getString("targetType") ?: "POST",
                    targetId = doc.getString("targetId").orEmpty(),
                    reason = doc.getString("reason").orEmpty(),
                    status = doc.getString("status") ?: "OPEN",
                    createdAt = doc.tsMillis("createdAt")
                )
            }.orEmpty().sortedByDescending { it.createdAt }
            _cloudState.value = _cloudState.value.copy(reports = list)
        }

        // 12. Platform Settings
        listeners += db.collection("platformSettings")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "platformSettings")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    val k = doc.getString("key") ?: doc.id
                    val v = doc.getString("value") ?: return@mapNotNull null
                    PlatformSettingEntity(k, v)
                }.orEmpty()
                _cloudState.value = _cloudState.value.copy(settings = list)
            }
    }

    fun stopSync() {
        listeners.forEach { it.remove() }
        listeners.clear()
        syncedUid = null
        _cloudState.value = CloudSnapshotState()
    }

    // ---------- Mutations ----------

    suspend fun refreshUsersFromServer(): Result<Int> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(initError ?: "Firebase is not ready."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            val snap = db.collection("users").get(Source.SERVER).await()
            val list = snap.documents.mapNotNull { doc ->
                doc.toUserEntityOrNull(uid, _cloudState.value.isAdmin)
            }
            _cloudState.value = _cloudState.value.copy(users = list, isSynced = true, lastError = null)
            Result.success(list.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(IllegalStateException(if (e is FirebaseFirestoreException) mapFirestoreError(e) else msg))
        }
    }

    suspend fun updateProfile(
        uid: String,
        fullName: String,
        username: String,
        bio: String,
        avatarUri: String,
        isPrivate: Boolean
    ): Result<Unit> {
        val cleanUsername = sanitizeUsername(username)
        if (cleanUsername.length < 3) {
            return Result.failure(IllegalArgumentException("Username must be at least 3 characters (a-z, 0-9, ., _)."))
        }
        val safeAvatar = avatarUri.trim().take(300_000)
        if (safeAvatar.startsWith("file://")) {
            return Result.failure(IllegalStateException("Could not compress profile photo for cloud sync. Please choose a smaller image."))
        }
        return try {
            val dup = db.collection("users").whereEqualTo("username", cleanUsername).limit(2).get().await()
            if (dup.documents.any { it.id != uid }) {
                return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
            }
            val safeName = fullName.trim().ifBlank { cleanUsername }.take(80)
            val docRef = db.collection("users").document(uid)
            val existingDoc = docRef.get().await()
            if (!existingDoc.exists()) {
                val profile = hashMapOf<String, Any>(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "fullName" to safeName,
                    "bio" to bio.trim().take(300),
                    "avatarUri" to safeAvatar.ifBlank { "res:img_post_studio" },
                    "isVerified" to false,
                    "isPrivate" to isPrivate,
                    "isSuspended" to false,
                    "isOnline" to true,
                    "searchKeywords" to buildSearchKeywords(cleanUsername, safeName),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(profile).await()
            } else {
                docRef.update(
                    mapOf(
                        "fullName" to safeName,
                        "username" to cleanUsername,
                        "bio" to bio.trim().take(300),
                        "avatarUri" to safeAvatar.ifBlank { "res:img_post_studio" },
                        "isPrivate" to isPrivate,
                        "searchKeywords" to buildSearchKeywords(cleanUsername, safeName),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            runCatching {
                auth.currentUser?.updateProfile(userProfileChangeRequest { displayName = safeName })?.await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(IllegalStateException(if (e is FirebaseFirestoreException) mapFirestoreError(e) else msg))
        }
    }

    suspend fun toggleFollow(
        followerId: String,
        targetUserId: String,
        currentlyFollowing: Boolean
    ): Result<Unit> {
        if (followerId.isBlank() || targetUserId.isBlank() || followerId == targetUserId) {
            return Result.success(Unit)
        }
        val docId = "${followerId}_${targetUserId}"
        return try {
            if (currentlyFollowing) {
                db.collection("follows").document(docId).delete().await()
            } else {
                db.collection("follows").document(docId).set(
                    mapOf(
                        "followerId" to followerId,
                        "followingId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                createNotification(targetUserId, followerId, "FOLLOW", "", "started following you")
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, "follows/$docId")
            Result.failure(IllegalStateException(if (e is FirebaseFirestoreException) mapFirestoreError(e) else msg))
        }
    }

    suspend fun toggleLike(postId: String, postAuthorId: String, userId: String, currentlyLiked: Boolean) {
        val docId = safeId("${postId}_${userId}")
        runCatching {
            if (currentlyLiked) {
                db.collection("likes").document(docId).delete().await()
            } else {
                db.collection("likes").document(docId).set(
                    mapOf(
                        "postId" to postId,
                        "userId" to userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                if (postAuthorId != userId) {
                    createNotification(postAuthorId, userId, "LIKE", postId, "liked your post")
                }
            }
        }.onFailure {
            handleFirestoreError(it, OperationType.WRITE, "likes/$docId")
        }
    }

    suspend fun toggleSave(postId: String, userId: String, currentlySaved: Boolean) {
        val docId = safeId("${postId}_${userId}")
        runCatching {
            if (currentlySaved) {
                db.collection("saves").document(docId).delete().await()
            } else {
                db.collection("saves").document(docId).set(
                    mapOf(
                        "postId" to postId,
                        "userId" to userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }.onFailure {
            handleFirestoreError(it, OperationType.WRITE, "saves/$docId")
        }
    }

    suspend fun addComment(postId: String, postAuthorId: String, authorId: String, text: String) {
        val clean = text.trim().take(500)
        if (clean.isBlank()) return
        val id = safeId("cmt_${UUID.randomUUID().toString().take(12)}")
        runCatching {
            db.collection("comments").document(id).set(
                mapOf(
                    "postId" to postId,
                    "authorId" to authorId,
                    "text" to clean,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (postAuthorId != authorId) {
                createNotification(postAuthorId, authorId, "COMMENT", postId, clean.take(60))
            }
            // @mentions
            Regex("@([a-zA-Z0-9._]+)").findAll(clean).forEach { match ->
                val targetName = match.groupValues[1].lowercase()
                val mentioned = _cloudState.value.users.firstOrNull { it.username.lowercase() == targetName }
                if (mentioned != null && mentioned.id != authorId && mentioned.id != postAuthorId) {
                    createNotification(
                        mentioned.id,
                        authorId,
                        "MENTION",
                        postId,
                        "mentioned you: ${clean.take(48)}"
                    )
                }
            }
        }.onFailure {
            handleFirestoreError(it, OperationType.CREATE, "comments/$id")
        }
    }

    suspend fun createPost(
        authorId: String,
        mediaType: String,
        mediaUri: String,
        caption: String,
        music: MusicTrack?,
        manualMusicTitle: String,
        hashtags: String,
        location: String
    ): Result<Unit> {
        val autoTags = Regex("#[a-zA-Z0-9_]+").findAll(caption).map { it.value.lowercase() }.joinToString(" ")
        val mergedTags = listOf(hashtags.trim(), autoTags).filter { it.isNotBlank() }.joinToString(" ").take(300)
        val postId = safeId("${mediaType.lowercase()}_${UUID.randomUUID().toString().take(12)}")
        val title = (music?.title ?: manualMusicTitle).trim().take(160)
        val artist = (music?.artist ?: "").trim().take(160)
        val preview = (music?.previewUrl ?: "").trim().take(1000)
        val artwork = (music?.artworkUrl ?: "").trim().take(1000)

        val data = hashMapOf<String, Any>(
            "authorId" to authorId,
            "mediaType" to mediaType,
            "mediaUri" to mediaUri.take(350_000),
            "caption" to caption.trim().take(600),
            "musicTitle" to title,
            "musicArtist" to artist,
            "musicPreviewUrl" to preview,
            "musicArtworkUrl" to artwork,
            "hashtags" to mergedTags,
            "location" to location.trim().take(120),
            "taggedUsernames" to "",
            "isRemoved" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection("posts").document(postId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.CREATE, "posts/$postId")
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun createStory(
        authorId: String,
        mediaUri: String,
        mediaType: String,
        caption: String,
        music: MusicTrack?,
        isPrivateOnly: Boolean
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val storyId = safeId("story_${UUID.randomUUID().toString().take(12)}")
        val allowedViewers = if (isPrivateOnly) {
            _cloudState.value.follows
                .filter { it.followingId == authorId && it.followerId != authorId }
                .map { it.followerId }
                .distinct()
                .take(50)
        } else {
            emptyList()
        }
        val data = hashMapOf<String, Any>(
            "authorId" to authorId,
            "mediaType" to mediaType,
            "mediaUri" to mediaUri.take(350_000),
            "caption" to caption.trim().take(300),
            "musicTitle" to (music?.title ?: "").take(160),
            "musicArtist" to (music?.artist ?: "").take(160),
            "musicPreviewUrl" to (music?.previewUrl ?: "").take(1000),
            "musicArtworkUrl" to (music?.artworkUrl ?: "").take(1000),
            "isPrivateOnly" to isPrivateOnly,
            "allowedViewerIds" to allowedViewers,
            "expiresAtMs" to (now + 24L * 60L * 60L * 1000L),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection("stories").document(storyId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.CREATE, "stories/$storyId")
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun markStoryViewed(storyId: String, viewerId: String) {
        val docId = safeId("${storyId}_${viewerId}")
        val storyAuthorId = _cloudState.value.stories.firstOrNull { it.id == storyId }?.authorId
            ?: runCatching { db.collection("stories").document(storyId).get().await().getString("authorId") }.getOrNull()
            ?: return
        runCatching {
            val docRef = db.collection("storyViews").document(docId)
            if (!docRef.get().await().exists()) {
                docRef.set(
                    mapOf(
                        "storyId" to storyId,
                        "storyAuthorId" to storyAuthorId,
                        "viewerId" to viewerId,
                        "viewedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }.onFailure {
            handleFirestoreError(it, OperationType.CREATE, "storyViews/$docId")
        }
    }

    suspend fun replyToStory(story: StoryEntity, senderId: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        sendMessage(
            senderId = senderId,
            receiverId = story.authorId,
            messageType = "STORY_REPLY",
            content = clean,
            mediaUri = story.mediaUri
        )
    }

    suspend fun sendMessage(
        senderId: String,
        receiverId: String,
        messageType: String,
        content: String,
        mediaUri: String = "",
        durationSec: Int = 0
    ): Result<Unit> {
        if (messageType == "TEXT" && content.isBlank()) return Result.success(Unit)
        val convKey = makeConversationKey(senderId, receiverId)
        val msgId = safeId("msg_${UUID.randomUUID().toString().take(12)}")
        val participants = listOf(senderId, receiverId).distinct()
            .let { if (it.size == 1) listOf(senderId, senderId) else it }
        val data = hashMapOf<String, Any>(
            "conversationKey" to convKey,
            "participantIds" to participants,
            "senderId" to senderId,
            "receiverId" to receiverId,
            "messageType" to messageType,
            "content" to content.trim().take(1500),
            "mediaUri" to mediaUri.take(350_000),
            "durationSec" to durationSec.coerceIn(0, 600),
            "reactionEmoji" to "",
            "isSeen" to false,
            "isDeleted" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection("messages").document(msgId).set(data).await()
            if (receiverId != senderId) {
                val preview = when (messageType) {
                    "IMAGE" -> "Sent a photo"
                    "VIDEO" -> "Sent a video"
                    "VOICE" -> "Sent a voice message (${durationSec}s)"
                    "STORY_REPLY" -> "replied to your story: ${content.trim().take(48)}"
                    else -> content.trim().take(50)
                }
                val notifType = if (messageType == "STORY_REPLY") "STORY_REPLY" else "MESSAGE"
                createNotification(receiverId, senderId, notifType, convKey, preview)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.CREATE, "messages/$msgId")
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun markConversationSeen(currentUserId: String, otherUserId: String) {
        val convKey = makeConversationKey(currentUserId, otherUserId)
        val unread = _cloudState.value.messages.filter {
            it.conversationKey == convKey && it.receiverId == currentUserId && !it.isSeen
        }
        unread.forEach { msg ->
            runCatching {
                db.collection("messages").document(msg.id).update("isSeen", true).await()
            }.onFailure {
                handleFirestoreError(it, OperationType.UPDATE, "messages/${msg.id}")
            }
        }
    }

    suspend fun reactToMessage(messageId: String, emoji: String) {
        runCatching {
            db.collection("messages").document(messageId)
                .update("reactionEmoji", emoji.take(16)).await()
        }.onFailure {
            handleFirestoreError(it, OperationType.UPDATE, "messages/$messageId")
        }
    }

    suspend fun deleteMessage(messageId: String) {
        runCatching {
            db.collection("messages").document(messageId)
                .update(
                    mapOf(
                        "isDeleted" to true,
                        "content" to "",
                        "mediaUri" to ""
                    )
                ).await()
        }.onFailure {
            handleFirestoreError(it, OperationType.UPDATE, "messages/$messageId")
        }
    }

    suspend fun markAllNotificationsRead(userId: String) {
        val unread = _cloudState.value.notifications.filter { it.recipientId == userId && !it.isRead }
        unread.forEach { notif ->
            runCatching {
                db.collection("notifications").document(notif.id).update("isRead", true).await()
            }.onFailure {
                handleFirestoreError(it, OperationType.UPDATE, "notifications/${notif.id}")
            }
        }
    }

    suspend fun submitReport(reporterId: String, targetType: String, targetId: String, reason: String) {
        val id = safeId("rep_${UUID.randomUUID().toString().take(12)}")
        runCatching {
            db.collection("reports").document(id).set(
                mapOf(
                    "reporterId" to reporterId,
                    "targetType" to targetType,
                    "targetId" to targetId,
                    "reason" to reason.trim().ifBlank { "Community guideline review" }.take(300),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure {
            handleFirestoreError(it, OperationType.CREATE, "reports/$id")
        }
    }

    // ---------- Admin Actions (enforced server-side via /admins/{uid}) ----------

    suspend fun setUserSuspended(userId: String, suspended: Boolean) {
        runCatching {
            db.collection("users").document(userId)
                .update(mapOf("isSuspended" to suspended, "updatedAt" to FieldValue.serverTimestamp())).await()
        }.onFailure { handleFirestoreError(it, OperationType.UPDATE, "users/$userId") }
    }

    suspend fun setUserVerified(userId: String, verified: Boolean) {
        runCatching {
            db.collection("users").document(userId)
                .update(mapOf("isVerified" to verified, "updatedAt" to FieldValue.serverTimestamp())).await()
        }.onFailure { handleFirestoreError(it, OperationType.UPDATE, "users/$userId") }
    }

    suspend fun setPostRemoved(postId: String, removed: Boolean) {
        runCatching {
            db.collection("posts").document(postId)
                .update("isRemoved", removed).await()
        }.onFailure { handleFirestoreError(it, OperationType.UPDATE, "posts/$postId") }
    }

    suspend fun updateReportStatus(reportId: String, status: String) {
        runCatching {
            db.collection("reports").document(reportId)
                .update("status", status).await()
        }.onFailure { handleFirestoreError(it, OperationType.UPDATE, "reports/$reportId") }
    }

    suspend fun updatePlatformSetting(key: String, value: String) {
        val id = safeId(key)
        runCatching {
            db.collection("platformSettings").document(id)
                .set(mapOf("key" to id, "value" to value.take(100)), SetOptions.merge()).await()
        }.onFailure { handleFirestoreError(it, OperationType.WRITE, "platformSettings/$id") }
    }

    private suspend fun createNotification(
        recipientId: String,
        actorId: String,
        type: String,
        targetId: String,
        previewText: String
    ) {
        if (recipientId == actorId || recipientId.isBlank()) return
        val id = safeId("n_${UUID.randomUUID().toString().take(12)}")
        runCatching {
            db.collection("notifications").document(id).set(
                mapOf(
                    "recipientId" to recipientId,
                    "actorId" to actorId,
                    "type" to type,
                    "targetId" to targetId.take(260),
                    "previewText" to previewText.take(200),
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure {
            handleFirestoreError(it, OperationType.CREATE, "notifications/$id")
        }
    }
}
