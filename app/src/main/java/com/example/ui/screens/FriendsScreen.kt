package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSection
import com.example.domain.model.CallType
import com.example.domain.model.ConnectUiState
import com.example.domain.model.ConnectUserProfile
import com.example.domain.model.FriendRequestItem
import com.example.domain.model.FriendRequestStatus
import com.example.domain.model.FriendshipItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.PresenceState
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.SharedJourneyItem
import com.example.domain.model.SharedJourneyStatus
import com.example.domain.model.TravelMode
import com.example.ui.components.ConnectAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LiveLocationShareDialog
import com.example.ui.components.QrCodeScannerDialog
import com.example.ui.components.QrCodeShareDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StandaloneNominatimSearchBar
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.SafeGreenColor
import com.example.ui.theme.WarnAmberColor
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel

private enum class FriendsTab(val label: String) {
    FRIENDS("Friends"),
    JOURNEYS("Journeys"),
    REQUESTS("Requests"),
    BLOCKED("Blocked")
}

@Composable
fun FriendsScreen(
    mapState: TegasMapUiState,
    mapViewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val myProfileUi by connectViewModel.myProfileState.collectAsStateWithLifecycle()
    val friendshipsUi by connectViewModel.friendshipsState.collectAsStateWithLifecycle()
    val requestsUi by connectViewModel.friendRequestsState.collectAsStateWithLifecycle()
    val myLocationShare by connectViewModel.myLocationShare.collectAsStateWithLifecycle()
    val friendsLiveLocations by connectViewModel.friendsLiveLocations.collectAsStateWithLifecycle()
    val sharedJourneysUi by connectViewModel.sharedJourneysState.collectAsStateWithLifecycle()
    val searchQuery by connectViewModel.userSearchQuery.collectAsStateWithLifecycle()
    val searchResults by connectViewModel.userSearchResults.collectAsStateWithLifecycle()
    val isSearching by connectViewModel.isSearchingUsers.collectAsStateWithLifecycle()

    val myProfile = (myProfileUi as? ConnectUiState.Success)?.data
    val allFriendships = (friendshipsUi as? ConnectUiState.Success)?.data.orEmpty()
    val sharedJourneys = (sharedJourneysUi as? ConnectUiState.Success)?.data.orEmpty()
    val activeJourneysCount = remember(sharedJourneys) {
        sharedJourneys.count {
            it.parsedStatus() == SharedJourneyStatus.PROPOSED ||
                it.parsedStatus() == SharedJourneyStatus.ACTIVE
        }
    }
    val activeFriends = remember(allFriendships) {
        allFriendships.filter { it.parsedStatus() == FriendshipStatus.ACTIVE }
    }
    val blockedUsers = remember(allFriendships) {
        allFriendships.filter {
            it.parsedStatus() == FriendshipStatus.BLOCKED &&
                it.blockedByUid == connectViewModel.currentUserId
        }
    }
    val allRequests = (requestsUi as? ConnectUiState.Success)?.data.orEmpty()
    val incomingRequests = remember(allRequests) {
        allRequests.filter {
            it.receiverUid == connectViewModel.currentUserId &&
                it.parsedStatus() == FriendRequestStatus.PENDING
        }
    }
    val outgoingRequests = remember(allRequests) {
        allRequests.filter {
            it.senderUid == connectViewModel.currentUserId &&
                it.parsedStatus() == FriendRequestStatus.PENDING
        }
    }

    var selectedTab by remember { mutableStateOf(FriendsTab.FRIENDS) }
    var showMyQrDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showProposeJourneyDialog by remember { mutableStateOf(false) }

    // Pending call target while waiting for runtime permission grant
    var pendingCallTarget by remember { mutableStateOf<Triple<String, String, String?>?>(null) }
    var pendingCallType by remember { mutableStateOf(CallType.VOICE) }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val target = pendingCallTarget
        pendingCallTarget = null
        if (target != null && hasAudio) {
            connectViewModel.startCall(
                peerUid = target.first,
                peerName = target.second,
                peerPhoto = target.third,
                callType = pendingCallType,
                hasCameraPerm = hasCam,
                hasAudioPerm = true
            )
        } else if (target != null) {
            connectViewModel.showBanner("Microphone permission is needed to place a call.")
        }
    }

    fun launchCallWithPermissions(uid: String, name: String, photo: String?, type: CallType) {
        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasAudio && (type == CallType.VOICE || hasCam)) {
            connectViewModel.startCall(uid, name, photo, type, hasCam, hasAudio)
        } else {
            pendingCallTarget = Triple(uid, name, photo)
            pendingCallType = type
            val perms = if (type == CallType.VIDEO) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            callPermissionsLauncher.launch(perms)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Friends & Live Map",
                subtitle = myProfile?.let { "Your Tega's Map ID: ${it.tegaId}" } ?: "Tega's Connect",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = { if (myProfile != null) showMyQrDialog = true },
                            modifier = Modifier.testTag("my_qr_button")
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = "Show my QR code")
                        }
                        FilledTonalIconButton(
                            onClick = { showQrScanner = true },
                            modifier = Modifier.testTag("scan_qr_button")
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan friend QR code")
                        }
                    }
                }
            )
        }

        // Live Location Sharing Status Card + Friends Map Mode
        item {
            val isSharingLive = myLocationShare?.isCurrentlyLive() == true
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSharingLive) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSharingLive) "You Are Sharing Live Location"
                                else "Live Friend Location Sharing",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSharingLive) {
                                    val grpSuffix = myLocationShare?.sharedGroupName?.takeIf { it.isNotBlank() }?.let { " in $it" } ?: ""
                                    "Visible to ${myLocationShare?.permittedViewerUids?.size ?: 0} friends$grpSuffix • ${myLocationShare?.remainingMinutes() ?: 0}m remaining"
                                } else {
                                    "${friendsLiveLocations.size} friend(s) currently sharing on Friends Map"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSharingLive) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SafeGreenColor
                            ) {
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSharingLive) {
                            Button(
                                onClick = { connectViewModel.stopLocationSharing() },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f).testTag("stop_live_share_button")
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Sharing")
                            }
                        } else {
                            Button(
                                onClick = { showShareDialog = true },
                                modifier = Modifier.weight(1f).testTag("open_live_share_button")
                            ) {
                                Icon(Icons.Rounded.ShareLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share Live")
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                connectViewModel.setFriendsMapFocus(true)
                                val firstFriend = friendsLiveLocations.firstOrNull()
                                if (firstFriend != null) {
                                    mapViewModel.centerMapOn(
                                        GeoPointData(firstFriend.latitude, firstFriend.longitude),
                                        zoom = 14.5
                                    )
                                }
                                mapViewModel.navigateToSection(AppSection.MAP)
                            },
                            modifier = Modifier.testTag("open_friends_map_button")
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Friends Map (${friendsLiveLocations.size})")
                        }
                    }
                }
            }
        }

        // Find Friends Search Box
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Find & Add Friends", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = connectViewModel::onUserSearchQueryChanged,
                            placeholder = { Text("Tega's Map ID (TM-...), username, or name") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { connectViewModel.searchUsersNow() }),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("friend_search_input")
                        )
                        Button(
                            onClick = { connectViewModel.searchUsersNow() },
                            enabled = !isSearching && searchQuery.isNotBlank(),
                            modifier = Modifier.height(52.dp).testTag("friend_search_button")
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Find")
                            }
                        }
                    }

                    if (searchResults.isNotEmpty()) {
                        HorizontalDivider()
                        val friendUids = activeFriends.map { it.peerUid(connectViewModel.currentUserId) }.toSet()
                        val pendingUids = (incomingRequests + outgoingRequests)
                            .flatMap { listOf(it.senderUid, it.receiverUid) }.toSet()

                        searchResults.forEach { user ->
                            SearchResultUserRow(
                                user = user,
                                isAlreadyFriend = user.uid in friendUids,
                                isPending = user.uid in pendingUids,
                                onAddFriend = { connectViewModel.sendFriendRequest(user) }
                            )
                        }
                    }
                }
            }
        }

        // Tabs: Friends / Journeys / Requests / Blocked
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FriendsTab.entries.forEach { tab ->
                    val count = when (tab) {
                        FriendsTab.FRIENDS -> activeFriends.size
                        FriendsTab.JOURNEYS -> activeJourneysCount
                        FriendsTab.REQUESTS -> incomingRequests.size + outgoingRequests.size
                        FriendsTab.BLOCKED -> blockedUsers.size
                    }
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text("${tab.label} ($count)") },
                        modifier = Modifier.testTag("friends_tab_${tab.name}")
                    )
                }
            }
        }

        when (selectedTab) {
            FriendsTab.FRIENDS -> {
                if (friendshipsUi is ConnectUiState.Error) {
                    item {
                        Text(
                            text = (friendshipsUi as ConnectUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (activeFriends.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Group,
                            title = "No Friends Connected Yet",
                            subtitle = "Search by Tega's Map ID, username, display name, or scan a friend's QR code to connect."
                        )
                    }
                } else {
                    items(activeFriends, key = { it.id }) { friendship ->
                        val peerUid = friendship.peerUid(connectViewModel.currentUserId)
                        val liveShare = friendsLiveLocations.firstOrNull { it.ownerUid == peerUid }
                        FriendCard(
                            friendship = friendship,
                            myUid = connectViewModel.currentUserId,
                            liveShare = liveShare,
                            myLocation = mapState.gpsReading?.point,
                            useImperial = mapState.settings.useImperialUnits,
                            onViewOnMap = {
                                liveShare?.let { share ->
                                    connectViewModel.setFriendsMapFocus(true)
                                    connectViewModel.selectFriendLiveMarker(share)
                                    mapViewModel.centerMapOn(GeoPointData(share.latitude, share.longitude), zoom = 16.0)
                                    mapViewModel.navigateToSection(AppSection.MAP)
                                } ?: connectViewModel.showBanner("${friendship.peerName(connectViewModel.currentUserId)} is not sharing live location right now.")
                            },
                            onMessage = {
                                connectViewModel.openChatWithFriend(
                                    peerUid = peerUid,
                                    peerName = friendship.peerName(connectViewModel.currentUserId),
                                    peerPhoto = friendship.peerPhoto(connectViewModel.currentUserId)
                                ) {
                                    mapViewModel.navigateToSection(AppSection.CHAT)
                                }
                            },
                            onVoiceCall = {
                                launchCallWithPermissions(
                                    peerUid,
                                    friendship.peerName(connectViewModel.currentUserId),
                                    friendship.peerPhoto(connectViewModel.currentUserId),
                                    CallType.VOICE
                                )
                            },
                            onVideoCall = {
                                launchCallWithPermissions(
                                    peerUid,
                                    friendship.peerName(connectViewModel.currentUserId),
                                    friendship.peerPhoto(connectViewModel.currentUserId),
                                    CallType.VIDEO
                                )
                            },
                            onRemoveFriend = { connectViewModel.removeFriend(friendship) },
                            onBlockUser = {
                                connectViewModel.blockUser(
                                    targetUid = peerUid,
                                    targetName = friendship.peerName(connectViewModel.currentUserId),
                                    targetTegaId = friendship.peerTegaId(connectViewModel.currentUserId),
                                    targetPhoto = friendship.peerPhoto(connectViewModel.currentUserId)
                                )
                            }
                        )
                    }
                }
            }

            FriendsTab.JOURNEYS -> {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Shared Journeys",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Everyone invited must agree before a shared route activates.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { showProposeJourneyDialog = true },
                                enabled = activeFriends.isNotEmpty(),
                                modifier = Modifier.testTag("propose_shared_journey_button")
                            ) {
                                Icon(Icons.Rounded.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Propose")
                            }
                        }
                    }
                }

                if (sharedJourneysUi is ConnectUiState.Error) {
                    item {
                        Text(
                            text = (sharedJourneysUi as ConnectUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (sharedJourneys.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Route,
                            title = "No Shared Journeys Yet",
                            subtitle = if (activeFriends.isEmpty()) {
                                "Connect with friends first to plan and follow a route together."
                            } else {
                                "Tap Propose to invite friends to a shared journey. Once everyone agrees, follow the route together on the map."
                            }
                        )
                    }
                } else {
                    items(sharedJourneys, key = { it.id }) { journey ->
                        SharedJourneyCard(
                            journey = journey,
                            myUid = connectViewModel.currentUserId,
                            onAgree = { connectViewModel.agreeToSharedJourney(journey) },
                            onDeclineOrCancel = { connectViewModel.declineOrCancelSharedJourney(journey) },
                            onFollowTogether = {
                                mapViewModel.clearRoute()
                                mapViewModel.selectTravelMode(journey.parsedTravelMode())
                                mapViewModel.setOriginWaypoint(
                                    RouteWaypoint(journey.originLabel, GeoPointData(journey.originLat, journey.originLng))
                                )
                                mapViewModel.setDestinationWaypoint(
                                    RouteWaypoint(journey.destinationLabel, GeoPointData(journey.destLat, journey.destLng))
                                )
                                connectViewModel.setFriendsMapFocus(true)
                                mapViewModel.navigateToSection(AppSection.NAVIGATE)
                            },
                            onComplete = { connectViewModel.completeSharedJourney(journey) }
                        )
                    }
                }
            }

            FriendsTab.REQUESTS -> {
                if (incomingRequests.isEmpty() && outgoingRequests.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PersonAdd,
                            title = "No Pending Friend Requests",
                            subtitle = "Incoming and outgoing invitations appear here."
                        )
                    }
                } else {
                    if (incomingRequests.isNotEmpty()) {
                        item {
                            Text("Incoming Requests", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(incomingRequests, key = { it.id }) { req ->
                            IncomingRequestCard(
                                request = req,
                                onAccept = { connectViewModel.acceptFriendRequest(req) },
                                onDecline = { connectViewModel.declineFriendRequest(req) }
                            )
                        }
                    }
                    if (outgoingRequests.isNotEmpty()) {
                        item {
                            Text("Sent Requests", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(outgoingRequests, key = { it.id }) { req ->
                            OutgoingRequestCard(
                                request = req,
                                onCancel = { connectViewModel.cancelFriendRequest(req) }
                            )
                        }
                    }
                }
            }

            FriendsTab.BLOCKED -> {
                if (blockedUsers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Block,
                            title = "No Blocked Users",
                            subtitle = "Users you block cannot send requests, view live location, or message you."
                        )
                    }
                } else {
                    items(blockedUsers, key = { it.id }) { blocked ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    ConnectAvatar(
                                        name = blocked.peerName(connectViewModel.currentUserId),
                                        photoUrl = blocked.peerPhoto(connectViewModel.currentUserId),
                                        size = 40.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(blocked.peerName(connectViewModel.currentUserId), style = MaterialTheme.typography.titleSmall)
                                        Text(blocked.peerTegaId(connectViewModel.currentUserId), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                OutlinedButton(onClick = { connectViewModel.unblockUser(blocked.id) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMyQrDialog && myProfile != null) {
        QrCodeShareDialog(
            profile = myProfile,
            onCopyId = { id ->
                copyTextToClipboard(context, "Tega's Map ID", id)
                connectViewModel.showBanner("Copied ID $id")
            },
            onDismiss = { showMyQrDialog = false }
        )
    }

    if (showQrScanner) {
        QrCodeScannerDialog(
            onCodeScanned = { code ->
                showQrScanner = false
                connectViewModel.handleScannedQrFriendRequest(code)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (showShareDialog) {
        LiveLocationShareDialog(
            friends = activeFriends,
            myUid = connectViewModel.currentUserId,
            initiallySelected = myLocationShare?.permittedViewerUids?.toSet().orEmpty(),
            onStartSharing = { viewers, duration ->
                showShareDialog = false
                connectViewModel.startLocationSharing(
                    viewerUids = viewers,
                    duration = duration,
                    fallbackPoint = mapState.gpsReading?.point ?: mapState.mapCenter
                )
            },
            onDismiss = { showShareDialog = false }
        )
    }

    if (showProposeJourneyDialog) {
        ProposeSharedJourneyDialog(
            mapState = mapState,
            friends = activeFriends,
            myUid = connectViewModel.currentUserId,
            onDismiss = { showProposeJourneyDialog = false },
            onPropose = { title, origin, dest, mode, selectedFriends ->
                showProposeJourneyDialog = false
                connectViewModel.proposeSharedJourney(
                    title = title,
                    originLabel = origin.label,
                    destinationLabel = dest.label,
                    originPoint = origin.point,
                    destPoint = dest.point,
                    travelMode = mode,
                    selectedFriends = selectedFriends
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SharedJourneyCard(
    journey: SharedJourneyItem,
    myUid: String,
    onAgree: () -> Unit,
    onDeclineOrCancel: () -> Unit,
    onFollowTogether: () -> Unit,
    onComplete: () -> Unit
) {
    val status = journey.parsedStatus()
    val hasAgreed = journey.hasAccepted(myUid)
    val hasDeclined = journey.hasDeclined(myUid)

    val (badgeText, badgeBg, badgeFg) = when (status) {
        SharedJourneyStatus.PROPOSED -> Triple(
            "Waiting (${journey.acceptedUids.size}/${journey.invitedUids.size})",
            WarnAmberColor.copy(alpha = 0.16f),
            WarnAmberColor
        )
        SharedJourneyStatus.ACTIVE -> Triple(
            "ACTIVE • Everyone Agreed",
            SafeGreenColor.copy(alpha = 0.16f),
            SafeGreenColor
        )
        SharedJourneyStatus.COMPLETED -> Triple(
            "Completed",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        SharedJourneyStatus.CANCELLED -> Triple(
            "Cancelled",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error
        )
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shared_journey_card_${journey.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = journey.title.ifBlank { "${journey.originLabel} to ${journey.destinationLabel}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Hosted by ${journey.creatorName} • ${journey.parsedTravelMode().label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${journey.originLabel}  →  ${journey.destinationLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                journey.invitedUids.forEach { uid ->
                    val name = if (uid == myUid) "You" else (journey.memberNames[uid] ?: "Friend")
                    val agreed = uid in journey.acceptedUids
                    val declined = uid in journey.declinedUids
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            agreed -> SafeGreenColor.copy(alpha = 0.14f)
                            declined -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    agreed -> Icons.Rounded.Check
                                    declined -> Icons.Rounded.Close
                                    else -> Icons.Rounded.HourglassTop
                                },
                                contentDescription = null,
                                tint = when {
                                    agreed -> SafeGreenColor
                                    declined -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            when (status) {
                SharedJourneyStatus.PROPOSED -> {
                    if (!hasAgreed && !hasDeclined) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDeclineOrCancel,
                                modifier = Modifier.weight(1f).testTag("decline_journey_${journey.id}")
                            ) {
                                Text("Decline")
                            }
                            Button(
                                onClick = onAgree,
                                modifier = Modifier.weight(1f).testTag("agree_journey_${journey.id}")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Agree to Join")
                            }
                        }
                    } else {
                        val awaiting = journey.awaitingNames()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (awaiting.isEmpty()) "Ready to activate" else "Waiting for: ${awaiting.joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (journey.creatorUid == myUid) {
                                TextButton(onClick = onDeclineOrCancel) {
                                    Text("Cancel", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                SharedJourneyStatus.ACTIVE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onFollowTogether,
                            modifier = Modifier.weight(1.4f).testTag("follow_journey_${journey.id}")
                        ) {
                            Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Follow Together")
                        }
                        OutlinedButton(
                            onClick = onComplete,
                            modifier = Modifier.weight(0.9f).testTag("complete_journey_${journey.id}")
                        ) {
                            Text("Finish")
                        }
                    }
                }

                SharedJourneyStatus.COMPLETED, SharedJourneyStatus.CANCELLED -> Unit
            }
        }
    }
}

@Composable
private fun ProposeSharedJourneyDialog(
    mapState: TegasMapUiState,
    friends: List<FriendshipItem>,
    myUid: String,
    onDismiss: () -> Unit,
    onPropose: (
        title: String,
        origin: RouteWaypoint,
        dest: RouteWaypoint,
        mode: TravelMode,
        selectedFriends: List<FriendshipItem>
    ) -> Unit
) {
    val defaultOrigin = mapState.originWaypoint
        ?: mapState.gpsReading?.let { RouteWaypoint("Current Location", it.point) }
        ?: RouteWaypoint("Map Center", mapState.mapCenter)
    val defaultDest = mapState.destinationWaypoint
        ?: mapState.selectedLocation?.let { RouteWaypoint(it.title, it.point) }

    var title by remember {
        mutableStateOf(
            if (defaultDest != null) "Trip to ${defaultDest.label}" else "Group Journey"
        )
    }
    var origin by remember { mutableStateOf(defaultOrigin) }
    var destination by remember { mutableStateOf(defaultDest) }
    var selectedMode by remember { mutableStateOf(mapState.selectedTravelMode) }
    val selectedFriendIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Propose Shared Journey") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Journey title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("shared_journey_title_input")
                )

                Text("Origin: ${origin.label}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                StandaloneNominatimSearchBar(
                    placeholder = "Search start location (optional)…",
                    onResultSelected = { res -> origin = RouteWaypoint(res.title, res.point) }
                )

                Text(
                    text = "Destination: ${destination?.label ?: "Select destination below"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (destination != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                StandaloneNominatimSearchBar(
                    placeholder = "Search destination…",
                    onResultSelected = { res ->
                        destination = RouteWaypoint(res.title, res.point)
                        if (title == "Group Journey") title = "Trip to ${res.title}"
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TravelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (mode) {
                                        TravelMode.DRIVING -> Icons.Rounded.DirectionsCar
                                        TravelMode.WALKING -> Icons.Rounded.DirectionsWalk
                                        TravelMode.CYCLING -> Icons.Rounded.DirectionsBike
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "Invite Friends (all must agree to start):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                friends.forEach { f ->
                    val peerUid = f.peerUid(myUid)
                    val checked = peerUid in selectedFriendIds
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { now ->
                                if (now) selectedFriendIds.add(peerUid) else selectedFriendIds.remove(peerUid)
                            }
                        )
                        Text(f.peerName(myUid), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dest = destination ?: return@Button
                    val chosen = friends.filter { it.peerUid(myUid) in selectedFriendIds }
                    onPropose(title, origin, dest, selectedMode, chosen)
                },
                enabled = destination != null && selectedFriendIds.isNotEmpty()
            ) {
                Text("Send Proposal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SearchResultUserRow(
    user: ConnectUserProfile,
    isAlreadyFriend: Boolean,
    isPending: Boolean,
    onAddFriend: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            ConnectAvatar(name = user.displayName, photoUrl = user.photoUrl, size = 40.dp, presence = user.parsedPresence())
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(user.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${user.tegaId} • @${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            isAlreadyFriend -> Text("Friend", style = MaterialTheme.typography.labelMedium, color = SafeGreenColor)
            isPending -> Text("Pending", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            else -> FilledTonalButton(onClick = onAddFriend) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add")
            }
        }
    }
}

@Composable
private fun FriendCard(
    friendship: FriendshipItem,
    myUid: String,
    liveShare: LiveLocationShare?,
    myLocation: GeoPointData?,
    useImperial: Boolean,
    onViewOnMap: () -> Unit,
    onMessage: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onRemoveFriend: () -> Unit,
    onBlockUser: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val peerName = friendship.peerName(myUid)
    val isLive = liveShare != null

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConnectAvatar(
                    name = peerName,
                    photoUrl = friendship.peerPhoto(myUid),
                    size = 48.dp,
                    presence = if (isLive) PresenceState.SHARING_LOCATION else PresenceState.ONLINE
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(peerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = buildString {
                            append(friendship.peerTegaId(myUid))
                            if (liveShare != null) {
                                val dist = myLocation?.let {
                                    GeoMath.formatDistance(
                                        GeoMath.haversineMeters(it, GeoPointData(liveShare.latitude, liveShare.longitude)),
                                        useImperial
                                    )
                                }
                                append(" • Live (${liveShare.remainingMinutes()}m)")
                                if (dist != null) append(" • $dist")
                            } else {
                                append(" • Location not shared")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isLive) SafeGreenColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Friend options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Remove Friend") },
                            onClick = {
                                menuExpanded = false
                                onRemoveFriend()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onBlockUser()
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onViewOnMap,
                    enabled = isLive,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Map")
                }
                FilledTonalButton(
                    onClick = onMessage,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Chat")
                }
                FilledTonalIconButton(onClick = onVoiceCall) {
                    Icon(Icons.Rounded.Call, contentDescription = "Voice call $peerName")
                }
                FilledTonalIconButton(onClick = onVideoCall) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Video call $peerName")
                }
            }
        }
    }
}

@Composable
private fun IncomingRequestCard(
    request: FriendRequestItem,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                ConnectAvatar(name = request.senderName, photoUrl = request.senderPhotoUrl, size = 44.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(request.senderName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${request.senderTegaId} wants to connect", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onDecline) {
                    Icon(Icons.Rounded.Close, contentDescription = "Decline request", tint = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onAccept) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Accept")
                }
            }
        }
    }
}

@Composable
private fun OutgoingRequestCard(
    request: FriendRequestItem,
    onCancel: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(request.receiverName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("${request.receiverTegaId} • Pending acceptance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onCancel) {
                Text("Cancel")
            }
        }
    }
}
