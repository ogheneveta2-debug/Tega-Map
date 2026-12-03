package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.remote.ConnectCommsRepository
import com.example.data.remote.ConnectRepository
import com.example.domain.model.CallHistoryRecord
import com.example.domain.model.CallOutcome
import com.example.domain.model.CallSessionItem
import com.example.domain.model.CallStatus
import com.example.domain.model.CallType
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.ChatMessageType
import com.example.domain.model.ConnectUiState
import com.example.domain.model.ConnectUserProfile
import com.example.domain.model.ConversationThread
import com.example.domain.model.FriendRequestItem
import com.example.domain.model.FriendRequestStatus
import com.example.domain.model.FriendshipItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.LocationShareDuration
import com.example.domain.model.LocationSharePrivacy
import com.example.domain.model.PresenceState
import com.example.domain.model.SharedJourneyItem
import com.example.domain.model.SharedJourneyStatus
import com.example.domain.model.TravelMode
import com.example.services.GpsReading
import com.example.services.ImageAndQrUtils
import com.example.services.WebRtcCallManager
import com.example.services.WebRtcConnectionStage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.SurfaceViewRenderer

data class ActiveCallUiState(
    val session: CallSessionItem? = null,
    val isOutgoing: Boolean = false,
    val webrtcStage: WebRtcConnectionStage = WebRtcConnectionStage.IDLE,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = true,
    val durationSeconds: Long = 0L
)

class ConnectViewModel(
    application: Application,
    val currentUserId: String,
    private val connectRepo: ConnectRepository,
    private val commsRepo: ConnectCommsRepository
) : AndroidViewModel(application) {

    companion object {
        fun factory(application: Application, uid: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(
                    application.getString(R.string.firestore_database_id)
                )
                val auth = FirebaseAuth.getInstance()
                ConnectViewModel(
                    application = application,
                    currentUserId = uid,
                    connectRepo = ConnectRepository(db, auth),
                    commsRepo = ConnectCommsRepository(db, auth)
                )
            }
        }
    }

    val webRtcManager = WebRtcCallManager(application)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _privateEmail = MutableStateFlow<String?>(FirebaseAuth.getInstance().currentUser?.email)
    val privateEmail: StateFlow<String?> = _privateEmail.asStateFlow()

    // Search users state
    private val _userSearchQuery = MutableStateFlow("")
    val userSearchQuery: StateFlow<String> = _userSearchQuery.asStateFlow()

    private val _userSearchResults = MutableStateFlow<List<ConnectUserProfile>>(emptyList())
    val userSearchResults: StateFlow<List<ConnectUserProfile>> = _userSearchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    // Selected friend marker on map & Friends Map mode
    private val _friendsMapFocus = MutableStateFlow(false)
    val friendsMapFocus: StateFlow<Boolean> = _friendsMapFocus.asStateFlow()

    private val _selectedFriendLive = MutableStateFlow<LiveLocationShare?>(null)
    val selectedFriendLive: StateFlow<LiveLocationShare?> = _selectedFriendLive.asStateFlow()

    // Chat state
    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    // Call UI state
    private val _activeCallState = MutableStateFlow(ActiveCallUiState())
    val activeCallState: StateFlow<ActiveCallUiState> = _activeCallState.asStateFlow()

    // Live GPS tracking for voluntary location sharing
    private var latestGpsReading: GpsReading? = null
    private var lastLocationPushTimeMs: Long = 0L
    private var lastPushedPoint: GeoPointData? = null
    private var activeShareDuration: LocationShareDuration = LocationShareDuration.HOUR_1
    private var activeShareViewers: List<String> = emptyList()

    // Active Call listeners
    private var activeCallObserverJob: Job? = null
    private var activeIceObserverJob: Job? = null
    private var callTimerJob: Job? = null
    private val processedIceIds = mutableSetOf<String>()
    private var callConnectedAtMs: Long = 0L

    // --- Two-tier Firestore StateFlows (never crash Compose collectors) ---

    val myProfileState: StateFlow<ConnectUiState<ConnectUserProfile?>> =
        connectRepo.observeMyProfile(currentUserId)
            .map<ConnectUserProfile?, ConnectUiState<ConnectUserProfile?>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load profile"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    val friendRequestsState: StateFlow<ConnectUiState<List<FriendRequestItem>>> =
        connectRepo.observeFriendRequests(currentUserId)
            .map<List<FriendRequestItem>, ConnectUiState<List<FriendRequestItem>>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load friend requests"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    val friendshipsState: StateFlow<ConnectUiState<List<FriendshipItem>>> =
        connectRepo.observeFriendships(currentUserId)
            .map<List<FriendshipItem>, ConnectUiState<List<FriendshipItem>>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load friends"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    val myLocationShare: StateFlow<LiveLocationShare?> =
        connectRepo.observeMyLocationShare(currentUserId)
            .catch { error ->
                val fe = unwrapOrRethrow(error)
                Log.w("ConnectViewModel", "My location share stream error: ${fe.message}")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val friendsLiveLocations: StateFlow<List<LiveLocationShare>> =
        combine(
            connectRepo.observeFriendsLiveLocations(currentUserId)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                },
            friendshipsState
        ) { shares, friendshipsUi ->
            val blockedUids = (friendshipsUi as? ConnectUiState.Success)?.data
                ?.filter { it.parsedStatus() == FriendshipStatus.BLOCKED }
                ?.map { it.peerUid(currentUserId) }
                ?.toSet()
                ?: emptySet()
            val now = System.currentTimeMillis()
            shares.filter { it.ownerUid !in blockedUids && it.isCurrentlyLive(now) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversationsState: StateFlow<ConnectUiState<List<ConversationThread>>> =
        commsRepo.observeConversations(currentUserId)
            .map<List<ConversationThread>, ConnectUiState<List<ConversationThread>>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load conversations"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    @Suppress("OPT_IN_USAGE")
    val activeMessagesState: StateFlow<ConnectUiState<List<ChatMessageItem>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(ConnectUiState.Success(emptyList()))
            } else {
                commsRepo.observeMessages(convId, currentUserId)
                    .map<List<ChatMessageItem>, ConnectUiState<List<ChatMessageItem>>> { ConnectUiState.Success(it) }
                    .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load messages"))) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    val incomingCalls: StateFlow<List<CallSessionItem>> =
        commsRepo.observeActiveCalls(currentUserId)
            .catch { error ->
                unwrapOrRethrow(error)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val callHistoryState: StateFlow<ConnectUiState<List<CallHistoryRecord>>> =
        commsRepo.observeCallHistory(currentUserId)
            .map<List<CallHistoryRecord>, ConnectUiState<List<CallHistoryRecord>>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load call history"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    val sharedJourneysState: StateFlow<ConnectUiState<List<SharedJourneyItem>>> =
        commsRepo.observeSharedJourneys(currentUserId)
            .map<List<SharedJourneyItem>, ConnectUiState<List<SharedJourneyItem>>> { ConnectUiState.Success(it) }
            .catch { error -> emit(ConnectUiState.Error(unwrapFirestoreError(error, "Failed to load shared journeys"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ConnectUiState.Loading)

    init {
        bootstrapSignedInUser()
        observeWebRtcStage()
        startLocationShareExpiryWatcher()
    }

    private fun unwrapFirestoreError(error: Throwable, fallback: String): String {
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fe == null && error is CancellationException) throw error
        return (fe ?: error).localizedMessage ?: fallback
    }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fe == null && error is CancellationException) throw error
        return fe ?: error
    }

    private fun bootstrapSignedInUser() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        viewModelScope.launch {
            connectRepo.ensureSignedInProfile(user)
                .onFailure { _statusBanner.value = "Profile sync notice: ${it.localizedMessage}" }
            connectRepo.loadMyEmail(user.uid)
                .onSuccess { email -> if (!email.isNullOrBlank()) _privateEmail.value = email }
        }
    }

    private fun observeWebRtcStage() {
        viewModelScope.launch {
            webRtcManager.stage.collect { stage ->
                _activeCallState.update { it.copy(webrtcStage = stage) }
                if (stage == WebRtcConnectionStage.CONNECTED && callConnectedAtMs == 0L) {
                    callConnectedAtMs = System.currentTimeMillis()
                    startCallDurationTimer()
                }
            }
        }
    }

    private fun startLocationShareExpiryWatcher() {
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                val share = myLocationShare.value
                if (share != null && share.activeSharing && !share.isCurrentlyLive()) {
                    stopLocationSharing(silent = true)
                }
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun setFriendsMapFocus(enabled: Boolean) {
        _friendsMapFocus.value = enabled
    }

    fun selectFriendLiveMarker(share: LiveLocationShare?) {
        _selectedFriendLive.value = share
    }

    // --- Profile Management ---

    fun updateProfile(
        displayName: String,
        username: String,
        statusMessage: String,
        pickedPhotoUri: Uri?,
        shareLocationPrivacy: LocationSharePrivacy,
        showOnlineStatus: Boolean,
        discoverable: Boolean
    ) {
        val current = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            val photoString = if (pickedPhotoUri != null) {
                withContext(Dispatchers.IO) {
                    ImageAndQrUtils.encodeUriToBoundedDataUrl(
                        getApplication(),
                        pickedPhotoUri,
                        maxDimensionPx = 280,
                        maxDataUrlLength = 50000
                    )
                } ?: current.photoUrl
            } else {
                current.photoUrl
            }

            connectRepo.updateProfile(
                currentProfile = current,
                displayName = displayName,
                username = username,
                statusMessage = statusMessage,
                photoUrl = photoString,
                shareLocationPrivacy = shareLocationPrivacy,
                showOnlineStatus = showOnlineStatus,
                discoverable = discoverable
            ).onSuccess {
                _statusBanner.value = "Profile updated"
            }.onFailure {
                _statusBanner.value = "Could not update profile: ${it.localizedMessage}"
            }
        }
    }

    // --- Friend System ---

    fun onUserSearchQueryChanged(query: String) {
        _userSearchQuery.value = query
        if (query.isBlank()) {
            _userSearchResults.value = emptyList()
        }
    }

    fun searchUsersNow(overrideQuery: String? = null) {
        val query = (overrideQuery ?: _userSearchQuery.value).trim()
        if (query.isBlank()) return
        _userSearchQuery.value = query
        viewModelScope.launch {
            _isSearchingUsers.value = true
            connectRepo.searchUsers(query)
                .onSuccess { list ->
                    _userSearchResults.value = list
                    if (list.isEmpty()) {
                        _statusBanner.value = "No Tega's Map users matched \"$query\""
                    }
                }
                .onFailure {
                    _statusBanner.value = "Search failed: ${it.localizedMessage}"
                }
            _isSearchingUsers.value = false
        }
    }

    fun sendFriendRequest(target: ConnectUserProfile) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            connectRepo.sendFriendRequest(me, target)
                .onSuccess { _statusBanner.value = "Friend request sent to ${target.displayName}" }
                .onFailure { _statusBanner.value = "Failed to send request: ${it.localizedMessage}" }
        }
    }

    fun handleScannedQrFriendRequest(rawQrCode: String) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            val lookupRes = connectRepo.lookupUserByScannedQr(rawQrCode)
            lookupRes.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "QR lookup failed"
                return@launch
            }
            val target = lookupRes.getOrNull()
            if (target == null) {
                _statusBanner.value = "No Tega's Map user found for scanned QR code."
                return@launch
            }
            val existingFriends = (friendshipsState.value as? ConnectUiState.Success)?.data.orEmpty()
            val alreadyFriend = existingFriends.firstOrNull {
                it.peerUid(currentUserId) == target.uid && it.parsedStatus() == FriendshipStatus.ACTIVE
            }
            if (alreadyFriend != null) {
                _statusBanner.value = "You are already friends with ${target.displayName}."
                return@launch
            }
            val existingReqs = (friendRequestsState.value as? ConnectUiState.Success)?.data.orEmpty()
            val incomingFromTarget = existingReqs.firstOrNull {
                it.senderUid == target.uid && it.receiverUid == currentUserId && it.parsedStatus() == FriendRequestStatus.PENDING
            }
            if (incomingFromTarget != null) {
                connectRepo.acceptFriendRequest(incomingFromTarget, me)
                    .onSuccess { _statusBanner.value = "Accepted ${target.displayName}'s pending request — you are now friends!" }
                    .onFailure { _statusBanner.value = "Accept failed: ${it.localizedMessage}" }
                return@launch
            }
            val outgoingPending = existingReqs.any {
                it.senderUid == currentUserId && it.receiverUid == target.uid && it.parsedStatus() == FriendRequestStatus.PENDING
            }
            if (outgoingPending) {
                _statusBanner.value = "Friend request already pending with ${target.displayName}."
                return@launch
            }
            connectRepo.sendFriendRequest(me, target)
                .onSuccess { _statusBanner.value = "Scanned ${target.tegaId} — friend request sent to ${target.displayName}!" }
                .onFailure { _statusBanner.value = "Failed to send QR friend request: ${it.localizedMessage}" }
        }
    }

    fun acceptFriendRequest(req: FriendRequestItem) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            connectRepo.acceptFriendRequest(req, me)
                .onSuccess { _statusBanner.value = "You and ${req.senderName} are now friends" }
                .onFailure { _statusBanner.value = "Accept failed: ${it.localizedMessage}" }
        }
    }

    fun declineFriendRequest(req: FriendRequestItem) {
        viewModelScope.launch {
            connectRepo.updateRequestStatus(req.id, FriendRequestStatus.DECLINED)
                .onSuccess { _statusBanner.value = "Friend request declined" }
                .onFailure { _statusBanner.value = "Error: ${it.localizedMessage}" }
        }
    }

    fun cancelFriendRequest(req: FriendRequestItem) {
        viewModelScope.launch {
            connectRepo.updateRequestStatus(req.id, FriendRequestStatus.CANCELLED)
                .onSuccess { _statusBanner.value = "Friend request cancelled" }
                .onFailure { _statusBanner.value = "Error: ${it.localizedMessage}" }
        }
    }

    fun removeFriend(friendship: FriendshipItem) {
        viewModelScope.launch {
            connectRepo.removeFriend(friendship.id)
                .onSuccess { _statusBanner.value = "Removed ${friendship.peerName(currentUserId)} from friends" }
                .onFailure { _statusBanner.value = "Error: ${it.localizedMessage}" }
        }
    }

    fun blockUser(targetUid: String, targetName: String, targetTegaId: String, targetPhoto: String?) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            connectRepo.blockUser(me, targetUid, targetName, targetTegaId, targetPhoto)
                .onSuccess { _statusBanner.value = "$targetName has been blocked" }
                .onFailure { _statusBanner.value = "Block failed: ${it.localizedMessage}" }
        }
    }

    fun unblockUser(friendshipId: String) {
        viewModelScope.launch {
            connectRepo.unblockUser(friendshipId)
                .onSuccess { _statusBanner.value = "User unblocked" }
                .onFailure { _statusBanner.value = "Unblock failed: ${it.localizedMessage}" }
        }
    }

    // --- Live Location Sharing ---

    fun onLatestGpsReading(reading: GpsReading?) {
        latestGpsReading = reading ?: return
        val share = myLocationShare.value ?: return
        if (!share.activeSharing || !share.isCurrentlyLive()) return

        val now = System.currentTimeMillis()
        val lastPt = lastPushedPoint
        val movedMeters = if (lastPt == null) Double.MAX_VALUE else GeoMath.haversineMeters(lastPt, reading.point)
        if (now - lastLocationPushTimeMs >= 5000L || movedMeters >= 8.0) {
            lastLocationPushTimeMs = now
            lastPushedPoint = reading.point
            val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
            viewModelScope.launch {
                connectRepo.startOrUpdateLocationShare(
                    myProfile = me,
                    viewerUids = share.permittedViewerUids,
                    latitude = reading.point.latitude,
                    longitude = reading.point.longitude,
                    accuracyMeters = reading.accuracyMeters.toDouble(),
                    speedMps = reading.speedMps.toDouble(),
                    bearingDegrees = reading.bearingDegrees.toDouble(),
                    duration = activeShareDuration,
                    expiresAtOverride = share.expiresAt,
                    sharedGroupId = share.sharedGroupId,
                    sharedGroupName = share.sharedGroupName
                )
            }
        }
    }

    fun startLocationSharing(
        viewerUids: List<String>,
        duration: LocationShareDuration,
        fallbackPoint: GeoPointData,
        sharedGroupId: String? = null,
        sharedGroupName: String? = null
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        if (viewerUids.isEmpty()) {
            _statusBanner.value = "Select at least one friend to share your live location with."
            return
        }
        val gps = latestGpsReading
        val lat = gps?.point?.latitude ?: fallbackPoint.latitude
        val lng = gps?.point?.longitude ?: fallbackPoint.longitude
        activeShareDuration = duration
        activeShareViewers = viewerUids

        viewModelScope.launch {
            connectRepo.startOrUpdateLocationShare(
                myProfile = me,
                viewerUids = viewerUids,
                latitude = lat,
                longitude = lng,
                accuracyMeters = gps?.accuracyMeters?.toDouble() ?: 25.0,
                speedMps = gps?.speedMps?.toDouble() ?: 0.0,
                bearingDegrees = gps?.bearingDegrees?.toDouble() ?: 0.0,
                duration = duration,
                sharedGroupId = sharedGroupId,
                sharedGroupName = sharedGroupName
            ).onSuccess {
                connectRepo.updatePresence(PresenceState.SHARING_LOCATION)
                val targetLabel = sharedGroupName?.takeIf { it.isNotBlank() }?.let { "with $it " } ?: ""
                _statusBanner.value = "Live location sharing ${targetLabel}active (${duration.label})"
            }.onFailure {
                _statusBanner.value = "Failed to start sharing: ${it.localizedMessage}"
            }
        }
    }

    fun shareLiveLocationWithGroup(
        conversation: ConversationThread,
        duration: LocationShareDuration,
        fallbackPoint: GeoPointData
    ) {
        val viewers = conversation.memberUids.filter { it != currentUserId }.distinct()
        startLocationSharing(
            viewerUids = viewers,
            duration = duration,
            fallbackPoint = fallbackPoint,
            sharedGroupId = conversation.id,
            sharedGroupName = conversation.threadTitle(currentUserId)
        )
    }

    fun stopLocationSharing(silent: Boolean = false) {
        viewModelScope.launch {
            connectRepo.stopLocationSharing()
                .onSuccess {
                    connectRepo.updatePresence(PresenceState.ONLINE)
                    if (!silent) _statusBanner.value = "Live location sharing stopped"
                }
                .onFailure {
                    if (!silent) _statusBanner.value = "Error stopping share: ${it.localizedMessage}"
                }
        }
    }

    // --- Tega's Chat ---

    fun openChatWithFriend(
        peerUid: String,
        peerName: String,
        peerPhoto: String?,
        onConversationReady: (String) -> Unit
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.ensureConversation(me, peerUid, peerName, peerPhoto)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    onConversationReady(convId)
                }
                .onFailure { _statusBanner.value = "Unable to open chat: ${it.localizedMessage}" }
        }
    }

    fun selectConversation(conversation: ConversationThread?) {
        _activeConversationId.value = conversation?.id
        if (conversation != null) {
            viewModelScope.launch {
                commsRepo.markConversationRead(conversation, currentUserId)
            }
        }
    }

    fun createGroupChat(
        groupName: String,
        selectedFriends: List<FriendshipItem>,
        onCreated: (ConversationThread) -> Unit
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.createGroupConversation(me, groupName, selectedFriends)
                .onSuccess { conv ->
                    _activeConversationId.value = conv.id
                    _statusBanner.value = "Group \"${conv.groupName}\" created"
                    onCreated(conv)
                }
                .onFailure { _statusBanner.value = "Group creation failed: ${it.localizedMessage}" }
        }
    }

    fun sendConversationText(conversation: ConversationThread, text: String) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            commsRepo.sendMessageToConversationId(
                myProfile = me,
                conversationId = conversation.id,
                type = ChatMessageType.TEXT,
                text = text
            ).onFailure { _statusBanner.value = "Send failed: ${it.localizedMessage}" }
        }
    }

    fun sendConversationImage(conversation: ConversationThread, imageUri: Uri, caption: String = "") {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            val encoded = withContext(Dispatchers.IO) {
                ImageAndQrUtils.encodeUriToBoundedDataUrl(
                    getApplication(),
                    imageUri,
                    maxDimensionPx = 480,
                    maxDataUrlLength = 90000
                )
            }
            if (encoded == null) {
                _statusBanner.value = "Could not compress selected image."
                return@launch
            }
            commsRepo.sendMessageToConversationId(
                myProfile = me,
                conversationId = conversation.id,
                type = ChatMessageType.IMAGE,
                text = caption,
                imageDataUrl = encoded
            ).onFailure { _statusBanner.value = "Image send failed: ${it.localizedMessage}" }
        }
    }

    fun sendConversationAudio(conversation: ConversationThread, audioDataUrl: String, durationMs: Long) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.sendMessageToConversationId(
                myProfile = me,
                conversationId = conversation.id,
                type = ChatMessageType.AUDIO,
                text = "Voice message",
                audioDataUrl = audioDataUrl,
                audioDurationMs = durationMs
            ).onFailure { _statusBanner.value = "Voice message failed: ${it.localizedMessage}" }
        }
    }

    fun sendConversationLocation(
        conversation: ConversationThread,
        point: GeoPointData,
        label: String,
        note: String = ""
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.sendMessageToConversationId(
                myProfile = me,
                conversationId = conversation.id,
                type = ChatMessageType.LOCATION,
                text = note.ifBlank { label },
                locationLat = point.latitude,
                locationLng = point.longitude,
                locationLabel = label
            ).onFailure { _statusBanner.value = "Location share failed: ${it.localizedMessage}" }
        }
    }

    fun sendTextMessage(peerUid: String, peerName: String, peerPhoto: String?, text: String) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            commsRepo.sendMessage(
                myProfile = me,
                peerUid = peerUid,
                peerName = peerName,
                peerPhoto = peerPhoto,
                type = ChatMessageType.TEXT,
                text = text
            ).onFailure { _statusBanner.value = "Send failed: ${it.localizedMessage}" }
        }
    }

    fun sendImageMessage(peerUid: String, peerName: String, peerPhoto: String?, imageUri: Uri, caption: String = "") {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            val encoded = withContext(Dispatchers.IO) {
                ImageAndQrUtils.encodeUriToBoundedDataUrl(
                    getApplication(),
                    imageUri,
                    maxDimensionPx = 480,
                    maxDataUrlLength = 90000
                )
            }
            if (encoded == null) {
                _statusBanner.value = "Could not compress selected image."
                return@launch
            }
            commsRepo.sendMessage(
                myProfile = me,
                peerUid = peerUid,
                peerName = peerName,
                peerPhoto = peerPhoto,
                type = ChatMessageType.IMAGE,
                text = caption,
                imageDataUrl = encoded
            ).onFailure { _statusBanner.value = "Image send failed: ${it.localizedMessage}" }
        }
    }

    fun sendLocationMessage(
        peerUid: String,
        peerName: String,
        peerPhoto: String?,
        point: GeoPointData,
        label: String,
        note: String = ""
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.sendMessage(
                myProfile = me,
                peerUid = peerUid,
                peerName = peerName,
                peerPhoto = peerPhoto,
                type = ChatMessageType.LOCATION,
                text = note.ifBlank { label },
                locationLat = point.latitude,
                locationLng = point.longitude,
                locationLabel = label
            ).onFailure { _statusBanner.value = "Location share failed: ${it.localizedMessage}" }
        }
    }

    // --- Shared Journeys (Unanimous Agreement) ---

    fun proposeSharedJourney(
        title: String,
        originLabel: String,
        destinationLabel: String,
        originPoint: GeoPointData,
        destPoint: GeoPointData,
        travelMode: TravelMode,
        selectedFriends: List<FriendshipItem>
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        viewModelScope.launch {
            commsRepo.proposeSharedJourney(
                myProfile = me,
                title = title,
                originLabel = originLabel,
                destinationLabel = destinationLabel,
                originPoint = originPoint,
                destPoint = destPoint,
                travelMode = travelMode,
                selectedFriends = selectedFriends
            ).onSuccess {
                _statusBanner.value = "Shared journey proposed — waiting for all participants to agree."
            }.onFailure {
                _statusBanner.value = "Failed to propose journey: ${it.localizedMessage}"
            }
        }
    }

    fun agreeToSharedJourney(journey: SharedJourneyItem) {
        viewModelScope.launch {
            commsRepo.agreeToSharedJourney(journey, currentUserId)
                .onSuccess { status ->
                    _statusBanner.value = if (status == SharedJourneyStatus.ACTIVE) {
                        "Everyone agreed! \"${journey.title}\" is now ACTIVE."
                    } else {
                        "Agreement recorded — waiting on remaining friends."
                    }
                }
                .onFailure { _statusBanner.value = "Could not accept journey: ${it.localizedMessage}" }
        }
    }

    fun declineOrCancelSharedJourney(journey: SharedJourneyItem) {
        viewModelScope.launch {
            commsRepo.declineOrCancelSharedJourney(journey, currentUserId)
                .onSuccess { _statusBanner.value = "Shared journey cancelled." }
                .onFailure { _statusBanner.value = "Could not cancel journey: ${it.localizedMessage}" }
        }
    }

    fun completeSharedJourney(journey: SharedJourneyItem) {
        viewModelScope.launch {
            commsRepo.completeSharedJourney(journey)
                .onSuccess { _statusBanner.value = "Shared journey marked completed!" }
                .onFailure { _statusBanner.value = "Could not complete journey: ${it.localizedMessage}" }
        }
    }

    fun markMessageRead(conversationId: String, message: ChatMessageItem) {
        if (currentUserId in message.readByUids || message.senderUid == currentUserId) return
        viewModelScope.launch {
            commsRepo.markMessageRead(conversationId, message, currentUserId)
        }
    }

    fun updateTyping(conversationId: String, isTyping: Boolean) {
        viewModelScope.launch {
            commsRepo.setTypingStatus(conversationId, currentUserId, isTyping)
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            commsRepo.deleteMessage(conversationId, messageId)
                .onFailure { _statusBanner.value = "Delete failed: ${it.localizedMessage}" }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) _activeConversationId.value = null
            commsRepo.deleteConversation(conversationId)
                .onSuccess { _statusBanner.value = "Conversation deleted" }
                .onFailure { _statusBanner.value = "Delete failed: ${it.localizedMessage}" }
        }
    }

    // --- Voice & Video Calls (WebRTC + Firestore Signaling) ---

    fun startCall(
        peerUid: String,
        peerName: String,
        peerPhoto: String?,
        callType: CallType,
        hasCameraPerm: Boolean,
        hasAudioPerm: Boolean
    ) {
        val me = (myProfileState.value as? ConnectUiState.Success)?.data ?: return
        if (!hasAudioPerm) {
            _statusBanner.value = "Microphone permission is required for calls."
            return
        }
        val callId = "call_${System.currentTimeMillis()}_${me.uid.take(6)}"
        val isVideo = callType == CallType.VIDEO
        val participants = listOf(me.uid, peerUid)
        processedIceIds.clear()
        callConnectedAtMs = 0L

        val pendingSession = CallSessionItem(
            id = callId,
            callerUid = me.uid,
            receiverUid = peerUid,
            participantUids = participants,
            callerName = me.displayName,
            callerPhoto = me.photoUrl,
            receiverName = peerName,
            receiverPhoto = peerPhoto,
            callType = callType.name,
            callStatus = CallStatus.RINGING.name
        )
        _activeCallState.value = ActiveCallUiState(
            session = pendingSession,
            isOutgoing = true,
            isSpeakerOn = isVideo,
            isCameraOn = isVideo && hasCameraPerm
        )

        webRtcManager.startSession(
            isVideo = isVideo,
            hasCameraPermission = hasCameraPerm,
            hasAudioPermission = hasAudioPerm,
            onIceCandidate = { ice ->
                viewModelScope.launch {
                    commsRepo.addIceCandidate(
                        callId = callId,
                        participantUids = participants,
                        sdpMid = ice.sdpMid ?: "0",
                        sdpMLineIndex = ice.sdpMLineIndex,
                        candidate = ice.sdp
                    )
                }
            }
        )

        webRtcManager.createOffer(
            onOfferReady = { offerSdp ->
                viewModelScope.launch {
                    commsRepo.createCallSession(
                        callId = callId,
                        caller = me,
                        receiverUid = peerUid,
                        receiverName = peerName,
                        receiverPhoto = peerPhoto,
                        callType = callType,
                        offerSdp = offerSdp
                    ).onSuccess {
                        connectRepo.updatePresence(PresenceState.BUSY_CALL)
                        observeActiveCall(callId)
                    }.onFailure {
                        _statusBanner.value = "Call failed: ${it.localizedMessage}"
                        cleanupActiveCallLocal()
                    }
                }
            },
            onFailure = { err ->
                _statusBanner.value = "WebRTC offer error: $err"
                cleanupActiveCallLocal()
            }
        )
    }

    fun acceptIncomingCall(
        call: CallSessionItem,
        hasCameraPerm: Boolean,
        hasAudioPerm: Boolean
    ) {
        if (!hasAudioPerm) {
            _statusBanner.value = "Microphone permission is required to answer calls."
            return
        }
        val offerSdp = call.offerSdp
        if (offerSdp.isNullOrBlank()) {
            _statusBanner.value = "Call offer unavailable."
            return
        }

        val isVideo = call.parsedType() == CallType.VIDEO
        processedIceIds.clear()
        callConnectedAtMs = 0L

        _activeCallState.value = ActiveCallUiState(
            session = call,
            isOutgoing = false,
            isSpeakerOn = isVideo,
            isCameraOn = isVideo && hasCameraPerm
        )

        webRtcManager.startSession(
            isVideo = isVideo,
            hasCameraPermission = hasCameraPerm,
            hasAudioPermission = hasAudioPerm,
            onIceCandidate = { ice ->
                viewModelScope.launch {
                    commsRepo.addIceCandidate(
                        callId = call.id,
                        participantUids = call.participantUids,
                        sdpMid = ice.sdpMid ?: "0",
                        sdpMLineIndex = ice.sdpMLineIndex,
                        candidate = ice.sdp
                    )
                }
            }
        )

        webRtcManager.acceptOfferAndCreateAnswer(
            offerSdp = offerSdp,
            onAnswerReady = { answerSdp ->
                viewModelScope.launch {
                    commsRepo.updateCallSignaling(
                        callId = call.id,
                        status = CallStatus.ACTIVE,
                        answerSdp = answerSdp
                    ).onSuccess {
                        connectRepo.updatePresence(PresenceState.BUSY_CALL)
                        observeActiveCall(call.id)
                    }.onFailure {
                        _statusBanner.value = "Answer failed: ${it.localizedMessage}"
                        cleanupActiveCallLocal()
                    }
                }
            },
            onFailure = { err ->
                _statusBanner.value = "WebRTC answer error: $err"
                cleanupActiveCallLocal()
            }
        )
    }

    fun declineIncomingCall(call: CallSessionItem) {
        viewModelScope.launch {
            commsRepo.updateCallSignaling(call.id, CallStatus.DECLINED)
            commsRepo.recordCallHistory(call, CallOutcome.DECLINED, 0L)
        }
    }

    fun endActiveCall() {
        val current = _activeCallState.value.session ?: run {
            cleanupActiveCallLocal()
            return
        }
        val wasConnected = callConnectedAtMs > 0L || current.parsedStatus() == CallStatus.ACTIVE
        val duration = if (callConnectedAtMs > 0L) {
            ((System.currentTimeMillis() - callConnectedAtMs) / 1000L).coerceAtLeast(1L)
        } else 0L
        val finalStatus = if (wasConnected) CallStatus.ENDED else CallStatus.MISSED
        val outcome = if (wasConnected) CallOutcome.COMPLETED else CallOutcome.CANCELLED

        viewModelScope.launch {
            if (current.parsedStatus() in listOf(CallStatus.RINGING, CallStatus.ACTIVE)) {
                commsRepo.updateCallSignaling(current.id, finalStatus)
            }
            commsRepo.recordCallHistory(current, outcome, duration)
            connectRepo.updatePresence(PresenceState.ONLINE)
            cleanupActiveCallLocal()
        }
    }

    private fun observeActiveCall(callId: String) {
        activeCallObserverJob?.cancel()
        activeIceObserverJob?.cancel()

        activeCallObserverJob = viewModelScope.launch {
            commsRepo.observeCall(callId, currentUserId)
                .catch { error -> unwrapOrRethrow(error) }
                .collect { remoteSession ->
                    if (remoteSession == null) return@collect
                    _activeCallState.update { it.copy(session = remoteSession) }

                    val answerSdp = remoteSession.answerSdp
                    if (_activeCallState.value.isOutgoing && !answerSdp.isNullOrBlank()) {
                        webRtcManager.applyRemoteAnswer(answerSdp)
                    }

                    val status = remoteSession.parsedStatus()
                    if (status in listOf(CallStatus.ENDED, CallStatus.DECLINED, CallStatus.MISSED)) {
                        val dur = if (callConnectedAtMs > 0L) {
                            ((System.currentTimeMillis() - callConnectedAtMs) / 1000L).coerceAtLeast(1L)
                        } else 0L
                        val outcome = when (status) {
                            CallStatus.DECLINED -> CallOutcome.DECLINED
                            CallStatus.MISSED -> CallOutcome.MISSED
                            else -> CallOutcome.COMPLETED
                        }
                        commsRepo.recordCallHistory(remoteSession, outcome, dur)
                        connectRepo.updatePresence(PresenceState.ONLINE)
                        cleanupActiveCallLocal()
                    }
                }
        }

        activeIceObserverJob = viewModelScope.launch {
            commsRepo.observeIceCandidates(callId, currentUserId)
                .catch { error -> unwrapOrRethrow(error) }
                .collect { list ->
                    list.forEach { ice ->
                        if (ice.senderUid != currentUserId && processedIceIds.add(ice.id)) {
                            webRtcManager.addRemoteIceCandidate(ice.sdpMid, ice.sdpMLineIndex, ice.candidate)
                        }
                    }
                }
        }
    }

    private fun startCallDurationTimer() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val sec = ((System.currentTimeMillis() - callConnectedAtMs) / 1000L).coerceAtLeast(0L)
                _activeCallState.update { it.copy(durationSeconds = sec) }
            }
        }
    }

    fun toggleMute() {
        val next = !_activeCallState.value.isMuted
        webRtcManager.setMuted(next)
        _activeCallState.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_activeCallState.value.isSpeakerOn
        webRtcManager.setSpeakerphone(next)
        _activeCallState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleCamera() {
        val next = !_activeCallState.value.isCameraOn
        webRtcManager.setCameraEnabled(next)
        _activeCallState.update { it.copy(isCameraOn = next) }
    }

    fun switchCamera() {
        webRtcManager.switchCamera()
    }

    fun attachLocalVideoRenderer(renderer: SurfaceViewRenderer) {
        webRtcManager.attachLocalRenderer(renderer)
    }

    fun attachRemoteVideoRenderer(renderer: SurfaceViewRenderer) {
        webRtcManager.attachRemoteRenderer(renderer)
    }

    private fun cleanupActiveCallLocal() {
        activeCallObserverJob?.cancel()
        activeIceObserverJob?.cancel()
        callTimerJob?.cancel()
        callConnectedAtMs = 0L
        processedIceIds.clear()
        webRtcManager.endSession()
        _activeCallState.value = ActiveCallUiState()
    }

    fun hideCallHistoryRecord(historyId: String) {
        viewModelScope.launch {
            commsRepo.hideCallHistoryItem(historyId)
        }
    }

    suspend fun prepareForSignOut() {
        withContext(NonCancellable) {
            runCatching { cleanupActiveCallLocal() }
            runCatching { connectRepo.stopLocationSharing() }
            runCatching { connectRepo.updatePresence(PresenceState.OFFLINE) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cleanupActiveCallLocal()
        webRtcManager.release()
    }
}
