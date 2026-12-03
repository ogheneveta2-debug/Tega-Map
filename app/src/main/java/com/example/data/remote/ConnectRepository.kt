package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.ConnectUserProfile
import com.example.domain.model.FriendRequestItem
import com.example.domain.model.FriendRequestStatus
import com.example.domain.model.FriendshipItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.LocationShareDuration
import com.example.domain.model.LocationSharePrivacy
import com.example.domain.model.PresenceState
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class ConnectRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before accessing Tega's Connect.")

    fun sortedPairId(uidA: String, uidB: String): String =
        if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"

    private fun generateTegaId(uid: String): String {
        val alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        var hash = uid.hashCode().toLong() and 0xFFFFFFFFL
        val sb = StringBuilder("TM-")
        repeat(6) { idx ->
            hash = (hash * 1103515245L + 12345L + idx * 97L) and 0x7FFFFFFFL
            sb.append(alphabet[(hash % alphabet.length).toInt()])
        }
        return sb.toString()
    }

    private fun sanitizeUsername(raw: String, fallbackUid: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
            .take(32)
        return if (cleaned.length >= 2) cleaned else "user_${fallbackUid.take(6).lowercase()}"
    }

    private fun tegaLookupKey(tegaId: String): String =
        "TEGA_${tegaId.uppercase().replace(Regex("[^A-Z0-9_]"), "_")}"

    private fun usernameLookupKey(username: String): String =
        "UNAME_${username.lowercase().replace(Regex("[^a-z0-9_]"), "_")}"

    suspend fun ensureSignedInProfile(user: FirebaseUser): Result<ConnectUserProfile> {
        val uid = user.uid
        val userPath = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val existing = snap.toObject(
                ConnectUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (existing != null && existing.uid == uid) {
                userRef.update(
                    mapOf(
                        "presenceState" to PresenceState.ONLINE.name,
                        "lastActive" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(existing.copy(presenceState = PresenceState.ONLINE.name))
            }

            val rawDisplay = user.displayName?.trim().takeIf { !it.isNullOrBlank() } ?: "Tega Explorer"
            val safeDisplay = rawDisplay.take(60)
            val tegaId = generateTegaId(uid)
            val baseHandle = user.email?.substringBefore("@") ?: safeDisplay
            val username = sanitizeUsername(baseHandle, uid)
            val photoUrl = user.photoUrl?.toString()?.take(2000)

            val profileMap = buildMap<String, Any?> {
                put("uid", uid)
                put("tegaId", tegaId)
                put("username", username)
                put("displayName", safeDisplay)
                put("displayNameLower", safeDisplay.lowercase())
                put("photoUrl", photoUrl)
                put("statusMessage", "Exploring with Tega's Map")
                put("presenceState", PresenceState.ONLINE.name)
                put("shareLocationPrivacy", LocationSharePrivacy.FRIENDS_SELECTED.name)
                put("showOnlineStatus", true)
                put("discoverable", true)
                put("lastActive", FieldValue.serverTimestamp())
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }

            userRef.set(profileMap).await()

            val email = user.email?.takeIf { it.isNotBlank() } ?: "${uid}@users.tegasmap.local"
            db.collection("users").document(uid).collection("private").document("info")
                .set(
                    mapOf(
                        "uid" to uid,
                        "email" to email.take(254),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            writeDirectoryEntry(tegaLookupKey(tegaId), uid, tegaId, safeDisplay, photoUrl, "TEGA_ID")
            writeDirectoryEntry(usernameLookupKey(username), uid, tegaId, safeDisplay, photoUrl, "USERNAME")

            val createdSnap = userRef.get().await()
            val profile = createdSnap.toObject(
                ConnectUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: ConnectUserProfile(
                uid = uid,
                tegaId = tegaId,
                username = username,
                displayName = safeDisplay,
                displayNameLower = safeDisplay.lowercase(),
                photoUrl = photoUrl,
                statusMessage = "Exploring with Tega's Map"
            )
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    private suspend fun writeDirectoryEntry(
        key: String,
        uid: String,
        tegaId: String,
        displayName: String,
        photoUrl: String?,
        lookupType: String
    ) {
        val docRef = db.collection("userDirectory").document(key)
        val snap = docRef.get().await()
        if (snap.exists() && snap.getString("uid") == uid) {
            val updateMap = buildMap<String, Any?> {
                put("displayName", displayName)
                put("photoUrl", photoUrl)
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            docRef.update(updateMap).await()
        } else if (!snap.exists()) {
            val createMap = buildMap<String, Any?> {
                put("uid", uid)
                put("tegaId", tegaId)
                put("displayName", displayName)
                put("photoUrl", photoUrl)
                put("lookupType", lookupType)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            docRef.set(createMap).await()
        }
    }

    suspend fun loadMyEmail(uid: String): Result<String?> {
        val path = "users/$uid/private/info"
        return try {
            val current = requireUserId()
            require(current == uid) { "Cannot read private info for another user" }
            val snap = db.collection("users").document(uid).collection("private").document("info").get().await()
            Result.success(snap.getString("email"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        currentProfile: ConnectUserProfile,
        displayName: String,
        username: String,
        statusMessage: String,
        photoUrl: String?,
        shareLocationPrivacy: LocationSharePrivacy,
        showOnlineStatus: Boolean,
        discoverable: Boolean
    ): Result<Unit> {
        var path = "users/${currentProfile.uid}"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().take(60)
            require(safeName.isNotEmpty()) { "Display name cannot be empty" }
            val safeUsername = sanitizeUsername(username.trim(), uid)
            val safeStatus = statusMessage.trim().take(160)
            val boundedPhoto = photoUrl?.take(80000)

            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val updates = buildMap<String, Any?> {
                put("displayName", safeName)
                put("displayNameLower", safeName.lowercase())
                put("username", safeUsername)
                put("statusMessage", safeStatus)
                put("photoUrl", boundedPhoto)
                put("shareLocationPrivacy", shareLocationPrivacy.name)
                put("showOnlineStatus", showOnlineStatus)
                put("discoverable", discoverable)
                put("lastActive", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }

            docRef.update(updates).await()

            writeDirectoryEntry(
                tegaLookupKey(currentProfile.tegaId),
                uid,
                currentProfile.tegaId,
                safeName,
                boundedPhoto,
                "TEGA_ID"
            )
            writeDirectoryEntry(
                usernameLookupKey(safeUsername),
                uid,
                currentProfile.tegaId,
                safeName,
                boundedPhoto,
                "USERNAME"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(presence: PresenceState): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "presenceState" to presence.name,
                    "lastActive" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyProfile(uid: String): Flow<ConnectUserProfile?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid"
        emit(null)
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                snap.toObject(
                    ConnectUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.GET, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun getUserProfile(targetUid: String): Result<ConnectUserProfile?> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            val snap = db.collection("users").document(targetUid).get().await()
            val profile = snap.toObject(
                ConnectUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun searchUsers(query: String): Result<List<ConnectUserProfile>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())
        return try {
            val myUid = requireUserId()
            val results = linkedMapOf<String, ConnectUserProfile>()

            // 1. Exact Tega's Map ID lookup
            val normalizedId = trimmed.uppercase().removePrefix("TEGASMAP:").trim()
            val tegaSnap = db.collection("userDirectory").document(tegaLookupKey(normalizedId)).get().await()
            val tegaTargetUid = tegaSnap.getString("uid")
            if (!tegaTargetUid.isNullOrBlank() && tegaTargetUid != myUid) {
                getUserProfile(tegaTargetUid).getOrNull()?.let { results[it.uid] = it }
            }

            // 2. Exact Username lookup
            val unameSnap = db.collection("userDirectory").document(usernameLookupKey(trimmed)).get().await()
            val unameTargetUid = unameSnap.getString("uid")
            if (!unameTargetUid.isNullOrBlank() && unameTargetUid != myUid && !results.containsKey(unameTargetUid)) {
                getUserProfile(unameTargetUid).getOrNull()?.let { results[it.uid] = it }
            }

            // 3. Discoverable profile query (single-field filter + limit<=20, filtered client-side)
            val qLower = trimmed.lowercase()
            val discoverSnaps = db.collection("users")
                .whereEqualTo("discoverable", true)
                .limit(20)
                .get()
                .await()
            discoverSnaps.toObjects(
                ConnectUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).forEach { profile ->
                if (profile.uid != myUid &&
                    (profile.displayNameLower.contains(qLower) ||
                        profile.username.contains(qLower) ||
                        profile.tegaId.equals(normalizedId, ignoreCase = true))
                ) {
                    results[profile.uid] = profile
                }
            }

            Result.success(results.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    // --- Friend Requests ---

    fun observeFriendRequests(uid: String): Flow<List<FriendRequestItem>> = flow {
        require(uid.isNotBlank())
        val path = "friendRequests"
        db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FriendRequestItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun sendFriendRequest(
        myProfile: ConnectUserProfile,
        target: ConnectUserProfile
    ): Result<Unit> {
        val docId = "${myProfile.uid}_${target.uid}"
        val path = "friendRequests/$docId"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid && uid != target.uid) { "Cannot send friend request to yourself" }

            val docRef = db.collection("friendRequests").document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updateMap = buildMap<String, Any?> {
                    put("status", FriendRequestStatus.PENDING.name)
                    put("senderName", myProfile.displayName.take(60))
                    put("senderPhotoUrl", myProfile.photoUrl?.take(80000))
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.update(updateMap).await()
            } else {
                val createMap = buildMap<String, Any?> {
                    put("senderUid", myProfile.uid)
                    put("receiverUid", target.uid)
                    put("participantUids", listOf(myProfile.uid, target.uid))
                    put("senderName", myProfile.displayName.take(60))
                    put("senderTegaId", myProfile.tegaId)
                    put("senderPhotoUrl", myProfile.photoUrl?.take(80000))
                    put("receiverName", target.displayName.take(60))
                    put("receiverTegaId", target.tegaId)
                    put("status", FriendRequestStatus.PENDING.name)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupUserByScannedQr(rawQrCode: String): Result<ConnectUserProfile?> {
        val normalizedId = rawQrCode.trim()
            .uppercase()
            .removePrefix("TEGASMAP:")
            .trim()
        if (normalizedId.isBlank()) return Result.success(null)
        return try {
            val myUid = requireUserId()
            val dirSnap = db.collection("userDirectory")
                .document(tegaLookupKey(normalizedId))
                .get()
                .await()
            val targetUid = dirSnap.getString("uid")
            if (!targetUid.isNullOrBlank()) {
                if (targetUid == myUid) {
                    return Result.failure(IllegalArgumentException("That is your own Tega's Map QR code."))
                }
                return getUserProfile(targetUid)
            }
            val fallback = searchUsers(normalizedId).getOrNull()?.firstOrNull()
            Result.success(fallback)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "userDirectory/${tegaLookupKey(normalizedId)}")
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(
        request: FriendRequestItem,
        myProfile: ConnectUserProfile
    ): Result<Unit> {
        val reqPath = "friendRequests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.receiverUid == uid) { "Only receiver can accept request" }

            db.collection("friendRequests").document(request.id).update(
                mapOf(
                    "status" to FriendRequestStatus.ACCEPTED.name,
                    "receiverName" to myProfile.displayName.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val pairId = sortedPairId(request.senderUid, request.receiverUid)
            val aIsSender = request.senderUid <= request.receiverUid
            val friendshipMap = buildMap<String, Any?> {
                put("memberUids", listOf(minOf(request.senderUid, request.receiverUid), maxOf(request.senderUid, request.receiverUid)))
                put("userAUid", if (aIsSender) request.senderUid else myProfile.uid)
                put("userBUid", if (aIsSender) myProfile.uid else request.senderUid)
                put("userAName", if (aIsSender) request.senderName else myProfile.displayName.take(60))
                put("userBName", if (aIsSender) myProfile.displayName.take(60) else request.senderName)
                put("userATegaId", if (aIsSender) request.senderTegaId else myProfile.tegaId)
                put("userBTegaId", if (aIsSender) myProfile.tegaId else request.senderTegaId)
                put("userAPhoto", if (aIsSender) request.senderPhotoUrl?.take(80000) else myProfile.photoUrl?.take(80000))
                put("userBPhoto", if (aIsSender) myProfile.photoUrl?.take(80000) else request.senderPhotoUrl?.take(80000))
                put("status", FriendshipStatus.ACTIVE.name)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }

            db.collection("friendships").document(pairId).set(friendshipMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, reqPath)
            Result.failure(e)
        }
    }

    suspend fun updateRequestStatus(requestId: String, newStatus: FriendRequestStatus): Result<Unit> {
        val path = "friendRequests/$requestId"
        return try {
            requireUserId()
            db.collection("friendRequests").document(requestId).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Friendships & Blocking ---

    fun observeFriendships(uid: String): Flow<List<FriendshipItem>> = flow {
        require(uid.isNotBlank())
        val path = "friendships"
        db.collection(path)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FriendshipItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.peerName(uid).lowercase() }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun removeFriend(friendshipId: String): Result<Unit> {
        val path = "friendships/$friendshipId"
        return try {
            requireUserId()
            db.collection("friendships").document(friendshipId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(
        myProfile: ConnectUserProfile,
        targetUid: String,
        targetName: String,
        targetTegaId: String,
        targetPhoto: String?
    ): Result<Unit> {
        val pairId = sortedPairId(myProfile.uid, targetUid)
        val path = "friendships/$pairId"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid && uid != targetUid)
            val docRef = db.collection("friendships").document(pairId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "status" to FriendshipStatus.BLOCKED.name,
                        "blockedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val aIsMe = uid <= targetUid
                val map = buildMap<String, Any?> {
                    put("memberUids", listOf(minOf(uid, targetUid), maxOf(uid, targetUid)))
                    put("userAUid", if (aIsMe) uid else targetUid)
                    put("userBUid", if (aIsMe) targetUid else uid)
                    put("userAName", if (aIsMe) myProfile.displayName.take(60) else targetName.take(60))
                    put("userBName", if (aIsMe) targetName.take(60) else myProfile.displayName.take(60))
                    put("userATegaId", if (aIsMe) myProfile.tegaId else targetTegaId)
                    put("userBTegaId", if (aIsMe) targetTegaId else myProfile.tegaId)
                    put("userAPhoto", if (aIsMe) myProfile.photoUrl?.take(80000) else targetPhoto?.take(80000))
                    put("userBPhoto", if (aIsMe) targetPhoto?.take(80000) else myProfile.photoUrl?.take(80000))
                    put("status", FriendshipStatus.BLOCKED.name)
                    put("blockedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.set(map).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(friendshipId: String): Result<Unit> {
        val path = "friendships/$friendshipId"
        return try {
            requireUserId()
            db.collection("friendships").document(friendshipId).update(
                mapOf(
                    "status" to FriendshipStatus.ACTIVE.name,
                    "blockedByUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Live Friend Location Sharing ---

    fun observeMyLocationShare(uid: String): Flow<LiveLocationShare?> = flow {
        require(uid.isNotBlank())
        val path = "locationShares/$uid"
        db.collection("locationShares").document(uid)
            .snapshots()
            .map { snap ->
                snap.toObject(
                    LiveLocationShare::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.GET, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    fun observeFriendsLiveLocations(uid: String): Flow<List<LiveLocationShare>> = flow {
        require(uid.isNotBlank())
        val path = "locationShares"
        db.collection(path)
            .whereArrayContains("permittedViewerUids", uid)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.toObjects(
                    LiveLocationShare::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).filter { it.ownerUid != uid && it.isCurrentlyLive(now) }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun startOrUpdateLocationShare(
        myProfile: ConnectUserProfile,
        viewerUids: List<String>,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedMps: Double,
        bearingDegrees: Double,
        duration: LocationShareDuration,
        expiresAtOverride: Timestamp? = null,
        sharedGroupId: String? = null,
        sharedGroupName: String? = null
    ): Result<Unit> {
        val path = "locationShares/${myProfile.uid}"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid)
            val safeViewers = viewerUids.distinct().take(100)
            val expiresAt = expiresAtOverride ?: Timestamp(
                Date(System.currentTimeMillis() + duration.durationMillis)
            )
            val docRef = db.collection("locationShares").document(uid)
            val existing = docRef.get().await()
            val clampedLat = latitude.coerceIn(-90.0, 90.0)
            val clampedLng = longitude.coerceIn(-180.0, 180.0)
            val clampedAcc = accuracyMeters.coerceIn(0.0, 50000.0)
            val clampedSpeed = speedMps.coerceIn(0.0, 500.0)
            val clampedBearing = ((bearingDegrees % 360.0) + 360.0) % 360.0
            val cleanGroupId = sharedGroupId?.trim()?.take(120)?.ifBlank { null }
            val cleanGroupName = sharedGroupName?.trim()?.take(80)?.ifBlank { null }

            if (existing.exists()) {
                val updates = buildMap<String, Any?> {
                    put("ownerName", myProfile.displayName.take(60))
                    put("ownerPhotoUrl", myProfile.photoUrl?.take(80000))
                    put("permittedViewerUids", safeViewers)
                    put("activeSharing", true)
                    put("latitude", clampedLat)
                    put("longitude", clampedLng)
                    put("accuracyMeters", clampedAcc)
                    put("speedMps", clampedSpeed)
                    put("bearingDegrees", clampedBearing)
                    put("durationLabel", duration.label)
                    put("sharedGroupId", cleanGroupId ?: FieldValue.delete())
                    put("sharedGroupName", cleanGroupName ?: FieldValue.delete())
                    put("expiresAt", expiresAt)
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val createMap = buildMap<String, Any?> {
                    put("ownerUid", uid)
                    put("ownerName", myProfile.displayName.take(60))
                    put("ownerPhotoUrl", myProfile.photoUrl?.take(80000))
                    put("permittedViewerUids", safeViewers)
                    put("activeSharing", true)
                    put("latitude", clampedLat)
                    put("longitude", clampedLng)
                    put("accuracyMeters", clampedAcc)
                    put("speedMps", clampedSpeed)
                    put("bearingDegrees", clampedBearing)
                    put("durationLabel", duration.label)
                    put("sharedGroupId", cleanGroupId)
                    put("sharedGroupName", cleanGroupName)
                    put("expiresAt", expiresAt)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun stopLocationSharing(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "locationShares/$uid"
        return try {
            val docRef = db.collection("locationShares").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "activeSharing" to false,
                        "permittedViewerUids" to emptyList<String>(),
                        "expiresAt" to Timestamp.now(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
