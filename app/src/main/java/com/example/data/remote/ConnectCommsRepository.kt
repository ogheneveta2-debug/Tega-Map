package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.CallHistoryRecord
import com.example.domain.model.CallOutcome
import com.example.domain.model.CallSessionItem
import com.example.domain.model.CallStatus
import com.example.domain.model.CallType
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.ChatMessageType
import com.example.domain.model.ConnectUserProfile
import com.example.domain.model.ConversationLastType
import com.example.domain.model.ConversationThread
import com.example.domain.model.FriendshipItem
import com.example.domain.model.GeoPointData
import com.example.domain.model.IceCandidateItem
import com.example.domain.model.SharedJourneyItem
import com.example.domain.model.SharedJourneyStatus
import com.example.domain.model.TravelMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.map

class ConnectCommsRepository(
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
            ?: throw IllegalStateException("Google Sign-In required before accessing Tega's Chat or Calls.")

    fun sortedPairId(uidA: String, uidB: String): String =
        if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"

    // --- Conversations & Messaging (Tega's Chat) ---

    fun observeConversations(uid: String): Flow<List<ConversationThread>> = flow {
        require(uid.isNotBlank())
        val path = "conversations"
        db.collection(path)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    ConversationThread::class.java,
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

    fun observeMessages(conversationId: String, uid: String): Flow<List<ChatMessageItem>> = flow {
        require(conversationId.isNotBlank() && uid.isNotBlank())
        val path = "conversations/$conversationId/messages"
        db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    ChatMessageItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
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

    suspend fun ensureConversation(
        myProfile: ConnectUserProfile,
        peerUid: String,
        peerName: String,
        peerPhoto: String?
    ): Result<String> {
        val convId = sortedPairId(myProfile.uid, peerUid)
        val path = "conversations/$convId"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid && uid != peerUid)
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (!snap.exists()) {
                val aIsMe = uid <= peerUid
                val map = buildMap<String, Any?> {
                    put("memberUids", listOf(minOf(uid, peerUid), maxOf(uid, peerUid)))
                    put("userAUid", if (aIsMe) uid else peerUid)
                    put("userBUid", if (aIsMe) peerUid else uid)
                    put("userAName", if (aIsMe) myProfile.displayName.take(60) else peerName.take(60))
                    put("userBName", if (aIsMe) peerName.take(60) else myProfile.displayName.take(60))
                    put("userAPhoto", if (aIsMe) myProfile.photoUrl?.take(80000) else peerPhoto?.take(80000))
                    put("userBPhoto", if (aIsMe) peerPhoto?.take(80000) else myProfile.photoUrl?.take(80000))
                    put("lastMessageText", "")
                    put("lastMessageType", ConversationLastType.TEXT.name)
                    put("typingUids", emptyList<String>())
                    put("unreadUserA", 0)
                    put("unreadUserB", 0)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                convRef.set(map).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(
        myProfile: ConnectUserProfile,
        groupName: String,
        selectedFriends: List<FriendshipItem>
    ): Result<ConversationThread> {
        val convId = "group_${System.currentTimeMillis()}_${myProfile.uid.take(6)}"
        val path = "conversations/$convId"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid)
            val safeName = groupName.trim().take(60)
            require(safeName.isNotEmpty()) { "Group name cannot be empty" }
            val peerPairs = selectedFriends
                .map { it.peerUid(uid) to it.peerName(uid).take(60) }
                .distinctBy { it.first }
                .filter { it.first != uid }
            require(peerPairs.isNotEmpty()) { "Select at least one friend for the group" }

            val memberUids = (listOf(uid) + peerPairs.map { it.first }).distinct().take(20)
            val memberNames = buildMap {
                put(uid, myProfile.displayName.take(60))
                peerPairs.forEach { (pUid, pName) -> put(pUid, pName.ifBlank { "Friend" }) }
            }
            val unreadCounts = memberUids.associateWith { 0L }

            val map = mapOf(
                "memberUids" to memberUids,
                "groupChat" to true,
                "groupName" to safeName,
                "adminUid" to uid,
                "memberNames" to memberNames,
                "unreadCounts" to unreadCounts,
                "lastMessageText" to "${myProfile.displayName.take(30)} created the group",
                "lastMessageType" to ConversationLastType.TEXT.name,
                "lastSenderUid" to uid,
                "typingUids" to emptyList<String>(),
                "unreadUserA" to 0L,
                "unreadUserB" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("conversations").document(convId).set(map).await()
            Result.success(
                ConversationThread(
                    id = convId,
                    memberUids = memberUids,
                    groupChat = true,
                    groupName = safeName,
                    adminUid = uid,
                    memberNames = memberNames,
                    unreadCounts = unreadCounts,
                    lastMessageText = "${myProfile.displayName.take(30)} created the group",
                    lastMessageType = ConversationLastType.TEXT.name,
                    lastSenderUid = uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        myProfile: ConnectUserProfile,
        peerUid: String,
        peerName: String,
        peerPhoto: String?,
        type: ChatMessageType,
        text: String,
        imageDataUrl: String? = null,
        audioDataUrl: String? = null,
        audioDurationMs: Long? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        locationLabel: String? = null
    ): Result<Unit> {
        val convId = sortedPairId(myProfile.uid, peerUid)
        val ensureRes = ensureConversation(myProfile, peerUid, peerName, peerPhoto)
        if (ensureRes.isFailure) return Result.failure(ensureRes.exceptionOrNull()!!)
        return sendMessageToConversationId(
            myProfile = myProfile,
            conversationId = convId,
            type = type,
            text = text,
            imageDataUrl = imageDataUrl,
            audioDataUrl = audioDataUrl,
            audioDurationMs = audioDurationMs,
            locationLat = locationLat,
            locationLng = locationLng,
            locationLabel = locationLabel
        )
    }

    suspend fun sendMessageToConversationId(
        myProfile: ConnectUserProfile,
        conversationId: String,
        type: ChatMessageType,
        text: String,
        imageDataUrl: String? = null,
        audioDataUrl: String? = null,
        audioDurationMs: Long? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        locationLabel: String? = null
    ): Result<Unit> {
        var path = "conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid)

            val convRef = db.collection("conversations").document(conversationId)
            val convSnap = convRef.get().await()
            val memberUids = (convSnap.get("memberUids") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            require(uid in memberUids && memberUids.size >= 2) {
                "Conversation membership mismatch"
            }

            val isGroup = convSnap.getBoolean("groupChat") == true
            val safeText = text.trim().take(2000)
            val previewText = when (type) {
                ChatMessageType.TEXT -> safeText
                ChatMessageType.IMAGE -> if (safeText.isNotBlank()) "Photo: $safeText" else "Sent a photo"
                ChatMessageType.AUDIO -> "Voice message (${((audioDurationMs ?: 0L) / 1000L).coerceAtLeast(1L)}s)"
                ChatMessageType.LOCATION -> "Location: ${(locationLabel ?: "Shared pin").take(80)}"
            }.take(500)

            val msgRef = convRef.collection("messages").document()
            path = msgRef.path
            val msgMap = buildMap<String, Any?> {
                put("senderUid", uid)
                put("senderName", myProfile.displayName.take(60))
                put("memberUids", memberUids)
                put("messageType", type.name)
                put("text", safeText)
                put("imageDataUrl", imageDataUrl?.take(120000))
                put("audioDataUrl", audioDataUrl?.take(180000))
                put("audioDurationMs", audioDurationMs?.coerceIn(0L, 120000L))
                put("locationLat", locationLat?.coerceIn(-90.0, 90.0))
                put("locationLng", locationLng?.coerceIn(-180.0, 180.0))
                put("locationLabel", locationLabel?.take(160))
                put("readByUids", listOf(uid))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            msgRef.set(msgMap).await()

            val convUpdates = if (isGroup) {
                @Suppress("UNCHECKED_CAST")
                val prevCounts = (convSnap.get("unreadCounts") as? Map<String, Any?>).orEmpty()
                val nextCounts = memberUids.associateWith { mUid ->
                    if (mUid == uid) 0L
                    else (((prevCounts[mUid] as? Number)?.toLong() ?: 0L) + 1L).coerceAtMost(100000L)
                }
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageType" to type.name,
                    "lastSenderUid" to uid,
                    "unreadCounts" to nextCounts,
                    "typingUids" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                val userAUid = convSnap.getString("userAUid") ?: memberUids.first()
                val aIsMe = uid == userAUid
                val existingUnreadA = (convSnap.getLong("unreadUserA") ?: 0L).toInt()
                val existingUnreadB = (convSnap.getLong("unreadUserB") ?: 0L).toInt()
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageType" to type.name,
                    "lastSenderUid" to uid,
                    "unreadUserA" to if (aIsMe) 0 else (existingUnreadA + 1).coerceAtMost(100000),
                    "unreadUserB" to if (aIsMe) (existingUnreadB + 1).coerceAtMost(100000) else 0,
                    "typingUids" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            convRef.update(convUpdates).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversation: ConversationThread, myUid: String): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            requireUserId()
            if (conversation.unreadFor(myUid) > 0L) {
                if (conversation.groupChat) {
                    val updatedCounts = conversation.unreadCounts.toMutableMap().apply {
                        put(myUid, 0L)
                    }
                    db.collection("conversations").document(conversation.id).update(
                        mapOf(
                            "unreadCounts" to updatedCounts,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val unreadField = if (conversation.userAUid == myUid) "unreadUserA" else "unreadUserB"
                    db.collection("conversations").document(conversation.id).update(
                        mapOf(
                            unreadField to 0,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessageRead(conversationId: String, message: ChatMessageItem, myUid: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            requireUserId()
            if (myUid in message.readByUids) return Result.success(Unit)
            val updated = (message.readByUids + myUid).distinct().take(20)
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "readByUids" to updated,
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

    suspend fun setTypingStatus(conversationId: String, myUid: String, isTyping: Boolean): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(myUid) else FieldValue.arrayRemove(myUid),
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

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val msgs = db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("memberUids", uid)
                .get().await()
            msgs.documents.forEach { doc ->
                if (doc.getString("senderUid") == uid) {
                    runCatching { doc.reference.delete().await() }
                }
            }
            db.collection("conversations").document(conversationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Voice & Video Calls Signaling + History ---

    fun observeActiveCalls(uid: String): Flow<List<CallSessionItem>> = flow {
        require(uid.isNotBlank())
        val path = "calls"
        db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CallSessionItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).filter {
                    val st = it.parsedStatus()
                    st == CallStatus.RINGING || st == CallStatus.ACTIVE
                }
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

    fun observeCall(callId: String, uid: String): Flow<CallSessionItem?> = flow {
        require(callId.isNotBlank() && uid.isNotBlank())
        val path = "calls/$callId"
        db.collection("calls").document(callId)
            .snapshots()
            .map { snap ->
                snap.toObject(
                    CallSessionItem::class.java,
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

    fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateItem>> = flow {
        require(callId.isNotBlank() && uid.isNotBlank())
        val path = "calls/$callId/candidates"
        db.collection("calls").document(callId)
            .collection("candidates")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    IceCandidateItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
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

    suspend fun createCallSession(
        callId: String,
        caller: ConnectUserProfile,
        receiverUid: String,
        receiverName: String,
        receiverPhoto: String?,
        callType: CallType,
        offerSdp: String?
    ): Result<Unit> {
        val path = "calls/$callId"
        return try {
            val uid = requireUserId()
            require(uid == caller.uid && uid != receiverUid)
            val payload = buildMap<String, Any?> {
                put("callerUid", uid)
                put("receiverUid", receiverUid)
                put("participantUids", listOf(uid, receiverUid))
                put("callerName", caller.displayName.take(60))
                put("callerPhoto", caller.photoUrl?.take(80000))
                put("receiverName", receiverName.take(60))
                put("receiverPhoto", receiverPhoto?.take(80000))
                put("callType", callType.name)
                put("callStatus", CallStatus.RINGING.name)
                put("offerSdp", offerSdp?.take(40000))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            db.collection("calls").document(callId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallSignaling(
        callId: String,
        status: CallStatus,
        offerSdp: String? = null,
        answerSdp: String? = null
    ): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val payload = buildMap<String, Any?> {
                put("callStatus", status.name)
                put("offerSdp", offerSdp?.take(40000))
                put("answerSdp", answerSdp?.take(40000))
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            db.collection("calls").document(callId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val path = "calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            db.collection("calls").document(callId)
                .collection("candidates")
                .add(
                    mapOf(
                        "participantUids" to participantUids,
                        "senderUid" to uid,
                        "sdpMid" to sdpMid.take(64),
                        "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                        "candidate" to candidate.take(2048),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCallHistory(
        call: CallSessionItem,
        outcome: CallOutcome,
        durationSeconds: Long
    ): Result<Unit> {
        val histId = "hist_${call.id}"
        val path = "callHistory/$histId"
        return try {
            requireUserId()
            val ref = db.collection("callHistory").document(histId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "callId" to call.id,
                        "callerUid" to call.callerUid,
                        "receiverUid" to call.receiverUid,
                        "participantUids" to call.participantUids,
                        "callerName" to call.callerName.take(60),
                        "receiverName" to call.receiverName.take(60),
                        "callType" to call.callType,
                        "outcome" to outcome.name,
                        "durationSeconds" to durationSeconds.coerceIn(0L, 864000L),
                        "hiddenByUids" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeCallHistory(uid: String): Flow<List<CallHistoryRecord>> = flow {
        require(uid.isNotBlank())
        val path = "callHistory"
        db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CallHistoryRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).filter { uid !in it.hiddenByUids }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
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

    suspend fun hideCallHistoryItem(historyId: String): Result<Unit> {
        val path = "callHistory/$historyId"
        return try {
            val uid = requireUserId()
            db.collection("callHistory").document(historyId).update(
                mapOf(
                    "hiddenByUids" to FieldValue.arrayUnion(uid),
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

    // --- Shared Journeys (Unanimous Agreement Required) ---

    fun observeSharedJourneys(uid: String): Flow<List<SharedJourneyItem>> = flow {
        require(uid.isNotBlank())
        val path = "sharedJourneys"
        db.collection(path)
            .whereArrayContains("invitedUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    SharedJourneyItem::class.java,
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

    suspend fun proposeSharedJourney(
        myProfile: ConnectUserProfile,
        title: String,
        originLabel: String,
        destinationLabel: String,
        originPoint: GeoPointData,
        destPoint: GeoPointData,
        travelMode: TravelMode,
        selectedFriends: List<FriendshipItem>
    ): Result<String> {
        val journeyId = "journey_${System.currentTimeMillis()}_${myProfile.uid.take(6)}"
        val path = "sharedJourneys/$journeyId"
        return try {
            val uid = requireUserId()
            require(uid == myProfile.uid)
            val peerPairs = selectedFriends
                .map { it.peerUid(uid) to it.peerName(uid).take(60) }
                .distinctBy { it.first }
                .filter { it.first != uid }
            require(peerPairs.isNotEmpty()) { "Invite at least one friend to a shared journey" }

            val invitedUids = (listOf(uid) + peerPairs.map { it.first }).distinct().take(20)
            val memberNames = buildMap {
                put(uid, myProfile.displayName.take(60))
                peerPairs.forEach { (pUid, pName) -> put(pUid, pName.ifBlank { "Friend" }) }
            }
            val safeTitle = title.trim().ifBlank { "$originLabel → $destinationLabel" }.take(100)

            val payload = mapOf(
                "creatorUid" to uid,
                "creatorName" to myProfile.displayName.take(60),
                "title" to safeTitle,
                "originLabel" to originLabel.trim().ifBlank { "Origin" }.take(160),
                "destinationLabel" to destinationLabel.trim().ifBlank { "Destination" }.take(160),
                "originLat" to originPoint.latitude.coerceIn(-90.0, 90.0),
                "originLng" to originPoint.longitude.coerceIn(-180.0, 180.0),
                "destLat" to destPoint.latitude.coerceIn(-90.0, 90.0),
                "destLng" to destPoint.longitude.coerceIn(-180.0, 180.0),
                "travelModeName" to travelMode.name,
                "invitedUids" to invitedUids,
                "acceptedUids" to listOf(uid),
                "declinedUids" to emptyList<String>(),
                "memberNames" to memberNames,
                "status" to SharedJourneyStatus.PROPOSED.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("sharedJourneys").document(journeyId).set(payload).await()
            Result.success(journeyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun agreeToSharedJourney(journey: SharedJourneyItem, myUid: String): Result<SharedJourneyStatus> {
        val path = "sharedJourneys/${journey.id}"
        return try {
            requireUserId()
            require(journey.parsedStatus() == SharedJourneyStatus.PROPOSED) {
                "Journey is no longer awaiting agreement"
            }
            val nextAccepted = (journey.acceptedUids + myUid).distinct().take(20)
            val nextDeclined = journey.declinedUids.filter { it != myUid }
            val allAgreed = journey.invitedUids.all { it in nextAccepted } && nextDeclined.isEmpty()
            val nextStatus = if (allAgreed) SharedJourneyStatus.ACTIVE else SharedJourneyStatus.PROPOSED

            db.collection("sharedJourneys").document(journey.id).update(
                mapOf(
                    "acceptedUids" to nextAccepted,
                    "declinedUids" to nextDeclined,
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(nextStatus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun declineOrCancelSharedJourney(journey: SharedJourneyItem, myUid: String): Result<Unit> {
        val path = "sharedJourneys/${journey.id}"
        return try {
            requireUserId()
            val nextDeclined = if (myUid == journey.creatorUid) {
                journey.declinedUids
            } else {
                (journey.declinedUids + myUid).distinct().take(20)
            }
            db.collection("sharedJourneys").document(journey.id).update(
                mapOf(
                    "declinedUids" to nextDeclined,
                    "status" to SharedJourneyStatus.CANCELLED.name,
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

    suspend fun completeSharedJourney(journey: SharedJourneyItem): Result<Unit> {
        val path = "sharedJourneys/${journey.id}"
        return try {
            requireUserId()
            db.collection("sharedJourneys").document(journey.id).update(
                mapOf(
                    "status" to SharedJourneyStatus.COMPLETED.name,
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
}
