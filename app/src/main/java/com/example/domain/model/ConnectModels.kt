package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

sealed interface ConnectUiState<out T> {
    data object Loading : ConnectUiState<Nothing>
    data class Success<T>(val data: T) : ConnectUiState<T>
    data class Error(val message: String) : ConnectUiState<Nothing>
}

enum class PresenceState(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    BUSY_CALL("On a call"),
    SHARING_LOCATION("Sharing live location")
}

enum class LocationSharePrivacy(val label: String) {
    FRIENDS_SELECTED("Selected friends only"),
    ALL_FRIENDS("All approved friends"),
    NONE("Sharing paused")
}

enum class LocationShareDuration(val label: String, val durationMillis: Long) {
    MIN_15("15 min", 15L * 60_000L),
    HOUR_1("1 hour", 60L * 60_000L),
    HOUR_8("8 hours", 8L * 60L * 60_000L),
    UNTIL_STOPPED("Until stopped", 24L * 60L * 60_000L)
}

enum class FriendRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    CANCELLED
}

enum class FriendshipStatus {
    ACTIVE,
    BLOCKED
}

enum class ChatMessageType {
    TEXT,
    IMAGE,
    LOCATION,
    AUDIO
}

enum class ConversationLastType {
    TEXT,
    IMAGE,
    LOCATION,
    AUDIO,
    CALL
}

enum class SharedJourneyStatus {
    PROPOSED,
    ACTIVE,
    COMPLETED,
    CANCELLED
}

enum class CallType(val label: String) {
    VOICE("Voice Call"),
    VIDEO("Video Call")
}

enum class CallStatus {
    RINGING,
    ACTIVE,
    ENDED,
    DECLINED,
    MISSED
}

enum class CallOutcome(val label: String) {
    COMPLETED("Completed"),
    DECLINED("Declined"),
    MISSED("Missed"),
    CANCELLED("Cancelled")
}

@Keep
@IgnoreExtraProperties
data class ConnectUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val tegaId: String = "",
    val username: String = "",
    val displayName: String = "",
    val displayNameLower: String = "",
    val photoUrl: String? = null,
    val statusMessage: String? = null,
    val presenceState: String = PresenceState.ONLINE.name,
    val shareLocationPrivacy: String = LocationSharePrivacy.FRIENDS_SELECTED.name,
    val showOnlineStatus: Boolean = true,
    val discoverable: Boolean = true,
    @ServerTimestamp val lastActive: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedPresence(): PresenceState = safeEnum(presenceState, PresenceState.OFFLINE)
    fun parsedSharePrivacy(): LocationSharePrivacy = safeEnum(shareLocationPrivacy, LocationSharePrivacy.FRIENDS_SELECTED)
}

@Keep
@IgnoreExtraProperties
data class FriendRequestItem(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val receiverUid: String = "",
    val participantUids: List<String> = emptyList(),
    val senderName: String = "",
    val senderTegaId: String = "",
    val senderPhotoUrl: String? = null,
    val receiverName: String = "",
    val receiverTegaId: String = "",
    val status: String = FriendRequestStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): FriendRequestStatus = safeEnum(status, FriendRequestStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class FriendshipItem(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val userAUid: String = "",
    val userBUid: String = "",
    val userAName: String = "",
    val userBName: String = "",
    val userATegaId: String = "",
    val userBTegaId: String = "",
    val userAPhoto: String? = null,
    val userBPhoto: String? = null,
    val status: String = FriendshipStatus.ACTIVE.name,
    val blockedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): FriendshipStatus = safeEnum(status, FriendshipStatus.ACTIVE)
    fun peerUid(myUid: String): String = if (userAUid == myUid) userBUid else userAUid
    fun peerName(myUid: String): String = if (userAUid == myUid) userBName else userAName
    fun peerTegaId(myUid: String): String = if (userAUid == myUid) userBTegaId else userATegaId
    fun peerPhoto(myUid: String): String? = if (userAUid == myUid) userBPhoto else userAPhoto
}

@Keep
@IgnoreExtraProperties
data class LiveLocationShare(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerPhotoUrl: String? = null,
    val permittedViewerUids: List<String> = emptyList(),
    val activeSharing: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val speedMps: Double = 0.0,
    val bearingDegrees: Double = 0.0,
    val durationLabel: String = LocationShareDuration.HOUR_1.label,
    val sharedGroupId: String? = null,
    val sharedGroupName: String? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCurrentlyLive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!activeSharing) return false
        val expMs = expiresAt?.toDate()?.time ?: return false
        return expMs > nowMs
    }

    fun remainingMinutes(nowMs: Long = System.currentTimeMillis()): Int {
        val expMs = expiresAt?.toDate()?.time ?: return 0
        val diff = expMs - nowMs
        return if (diff <= 0L) 0 else ((diff + 59_999L) / 60_000L).toInt()
    }
}

@Keep
@IgnoreExtraProperties
data class ConversationThread(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val groupChat: Boolean = false,
    val groupName: String = "",
    val adminUid: String = "",
    val memberNames: Map<String, String> = emptyMap(),
    val unreadCounts: Map<String, Long> = emptyMap(),
    val userAUid: String = "",
    val userBUid: String = "",
    val userAName: String = "",
    val userBName: String = "",
    val userAPhoto: String? = null,
    val userBPhoto: String? = null,
    val lastMessageText: String = "",
    val lastMessageType: String = ConversationLastType.TEXT.name,
    val lastSenderUid: String? = null,
    val typingUids: List<String> = emptyList(),
    val unreadUserA: Long = 0L,
    val unreadUserB: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun peerUid(myUid: String): String = if (userAUid == myUid) userBUid else userAUid
    fun peerName(myUid: String): String = if (userAUid == myUid) userBName else userAName
    fun peerPhoto(myUid: String): String? = if (userAUid == myUid) userBPhoto else userAPhoto
    fun threadTitle(myUid: String): String =
        if (groupChat) groupName.ifBlank { "Group (${memberUids.size})" } else peerName(myUid)
    fun unreadFor(myUid: String): Long =
        if (groupChat) (unreadCounts[myUid] ?: 0L)
        else if (userAUid == myUid) unreadUserA else unreadUserB
    fun isPeerTyping(myUid: String): Boolean = typingUids.any { it != myUid }
    fun memberDisplayName(uid: String): String =
        memberNames[uid] ?: if (uid == userAUid) userAName else if (uid == userBUid) userBName else "Member"
}

@Keep
@IgnoreExtraProperties
data class ChatMessageItem(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = ChatMessageType.TEXT.name,
    val text: String = "",
    val imageDataUrl: String? = null,
    val audioDataUrl: String? = null,
    val audioDurationMs: Long? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val locationLabel: String? = null,
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): ChatMessageType = safeEnum(messageType, ChatMessageType.TEXT)
}

@Keep
@IgnoreExtraProperties
data class SharedJourneyItem(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val title: String = "",
    val originLabel: String = "",
    val destinationLabel: String = "",
    val originLat: Double = 0.0,
    val originLng: Double = 0.0,
    val destLat: Double = 0.0,
    val destLng: Double = 0.0,
    val travelModeName: String = TravelMode.DRIVING.name,
    val invitedUids: List<String> = emptyList(),
    val acceptedUids: List<String> = emptyList(),
    val declinedUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val status: String = SharedJourneyStatus.PROPOSED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): SharedJourneyStatus = safeEnum(status, SharedJourneyStatus.PROPOSED)
    fun parsedTravelMode(): TravelMode = safeEnum(travelModeName, TravelMode.DRIVING)
    fun everyoneAgreed(): Boolean =
        invitedUids.isNotEmpty() &&
            declinedUids.isEmpty() &&
            acceptedUids.size >= invitedUids.size &&
            invitedUids.all { it in acceptedUids }
    fun hasAccepted(uid: String): Boolean = uid in acceptedUids
    fun hasDeclined(uid: String): Boolean = uid in declinedUids
    fun awaitingNames(): List<String> = invitedUids
        .filter { it !in acceptedUids && it !in declinedUids }
        .map { memberNames[it] ?: "Friend" }
}

@Keep
@IgnoreExtraProperties
data class CallSessionItem(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val receiverUid: String = "",
    val participantUids: List<String> = emptyList(),
    val callerName: String = "",
    val callerPhoto: String? = null,
    val receiverName: String = "",
    val receiverPhoto: String? = null,
    val callType: String = CallType.VOICE.name,
    val callStatus: String = CallStatus.RINGING.name,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): CallType = safeEnum(callType, CallType.VOICE)
    fun parsedStatus(): CallStatus = safeEnum(callStatus, CallStatus.ENDED)
    fun peerName(myUid: String): String = if (callerUid == myUid) receiverName else callerName
    fun peerPhoto(myUid: String): String? = if (callerUid == myUid) receiverPhoto else callerPhoto
    fun peerUid(myUid: String): String = if (callerUid == myUid) receiverUid else callerUid
}

@Keep
@IgnoreExtraProperties
data class IceCandidateItem(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallHistoryRecord(
    @DocumentId val id: String = "",
    val callId: String = "",
    val callerUid: String = "",
    val receiverUid: String = "",
    val participantUids: List<String> = emptyList(),
    val callerName: String = "",
    val receiverName: String = "",
    val callType: String = CallType.VOICE.name,
    val outcome: String = CallOutcome.COMPLETED.name,
    val durationSeconds: Long = 0L,
    val hiddenByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): CallType = safeEnum(callType, CallType.VOICE)
    fun parsedOutcome(): CallOutcome = safeEnum(outcome, CallOutcome.COMPLETED)
    fun peerName(myUid: String): String = if (callerUid == myUid) receiverName else callerName
    fun peerUid(myUid: String): String = if (callerUid == myUid) receiverUid else callerUid
}
