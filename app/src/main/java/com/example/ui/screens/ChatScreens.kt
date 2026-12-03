package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSection
import com.example.domain.model.CallType
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.ChatMessageType
import com.example.domain.model.ConnectUiState
import com.example.domain.model.ConversationThread
import com.example.domain.model.FriendshipItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.GeoPointData
import com.example.domain.model.LocationShareDuration
import com.example.domain.model.RouteWaypoint
import com.example.services.VoiceClipPlayer
import com.example.services.VoiceClipRecorder
import com.example.ui.components.ConnectAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SafeGreenColor
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_EMOJIS = listOf("📍", "🚗", "👋", "👍", "☕", "🌧️", "🔥", "🎉", "❤️", "🏃")

@Composable
fun ChatRootScreen(
    mapState: TegasMapUiState,
    mapViewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel,
    modifier: Modifier = Modifier
) {
    val activeConvId by connectViewModel.activeConversationId.collectAsStateWithLifecycle()
    val conversationsUi by connectViewModel.conversationsState.collectAsStateWithLifecycle()
    val conversations = (conversationsUi as? ConnectUiState.Success)?.data.orEmpty()
    val activeConversation = conversations.firstOrNull { it.id == activeConvId }
    var showCallHistory by remember { mutableStateOf(false) }

    if (showCallHistory) {
        CallHistoryScreen(
            connectViewModel = connectViewModel,
            onBack = { showCallHistory = false },
            modifier = modifier
        )
    } else if (activeConversation != null) {
        ChatThreadScreen(
            conversation = activeConversation,
            mapState = mapState,
            mapViewModel = mapViewModel,
            connectViewModel = connectViewModel,
            onBack = { connectViewModel.selectConversation(null) },
            modifier = modifier
        )
    } else {
        ChatListScreen(
            conversations = conversations,
            conversationsState = conversationsUi,
            connectViewModel = connectViewModel,
            onOpenConversation = { connectViewModel.selectConversation(it) },
            onOpenCallHistory = { showCallHistory = true },
            modifier = modifier
        )
    }
}

@Composable
private fun ChatListScreen(
    conversations: List<ConversationThread>,
    conversationsState: ConnectUiState<List<ConversationThread>>,
    connectViewModel: ConnectViewModel,
    onOpenConversation: (ConversationThread) -> Unit,
    onOpenCallHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val friendshipsUi by connectViewModel.friendshipsState.collectAsStateWithLifecycle()
    val activeFriends = remember(friendshipsUi) {
        (friendshipsUi as? ConnectUiState.Success)?.data
            ?.filter { it.parsedStatus() == FriendshipStatus.ACTIVE }
            .orEmpty()
    }
    var search by remember { mutableStateOf("") }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    val filtered = remember(conversations, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) conversations
        else conversations.filter {
            it.threadTitle(connectViewModel.currentUserId).lowercase().contains(q) ||
                it.lastMessageText.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Tega's Chat",
                subtitle = "1:1 & group chats, voice notes, photos, and live group map",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = onOpenCallHistory,
                            modifier = Modifier.testTag("open_call_history_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        FilledTonalButton(
                            onClick = { showNewGroupDialog = true },
                            modifier = Modifier.testTag("new_group_chat_button")
                        ) {
                            Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Group")
                        }
                        Button(
                            onClick = { showNewChatDialog = true },
                            modifier = Modifier.testTag("new_chat_button")
                        ) {
                            Text("New")
                        }
                    }
                }
            )
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search conversations…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("chat_search_input")
            )
        }

        if (conversationsState is ConnectUiState.Error) {
            item {
                Text(
                    text = conversationsState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    title = "No Conversations Yet",
                    subtitle = "Start a chat with any approved friend to send messages, photos, or live destinations.",
                    action = {
                        Button(onClick = { showNewChatDialog = true }) {
                            Text("Start a Chat")
                        }
                    }
                )
            }
        } else {
            items(filtered, key = { it.id }) { conv ->
                val myUid = connectViewModel.currentUserId
                val unread = conv.unreadFor(myUid)
                val peerTyping = conv.isPeerTyping(myUid)
                val timeText = remember(conv.updatedAt) {
                    conv.updatedAt?.toDate()?.let {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                    } ?: ""
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    onClick = { onOpenConversation(conv) },
                    modifier = Modifier.fillMaxWidth().testTag("conversation_card_${conv.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (conv.groupChat) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Groups,
                                        contentDescription = "Group chat",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        } else {
                            ConnectAvatar(
                                name = conv.peerName(myUid),
                                photoUrl = conv.peerPhoto(myUid),
                                size = 48.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = conv.threadTitle(myUid),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (conv.groupChat) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = "${conv.memberUids.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = timeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (peerTyping) "Typing…"
                                    else conv.lastMessageText.ifBlank { "Tap to start chatting" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (peerTyping) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (unread > 0L) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text(
                                            text = unread.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatDialog) {
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Start Chat With Friend") },
            text = {
                if (activeFriends.isEmpty()) {
                    Text("Add a friend in the Friends tab first.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(activeFriends, key = { it.id }) { f ->
                            val myUid = connectViewModel.currentUserId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewChatDialog = false
                                        connectViewModel.openChatWithFriend(
                                            peerUid = f.peerUid(myUid),
                                            peerName = f.peerName(myUid),
                                            peerPhoto = f.peerPhoto(myUid)
                                        ) {}
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ConnectAvatar(name = f.peerName(myUid), photoUrl = f.peerPhoto(myUid), size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(f.peerName(myUid), style = MaterialTheme.typography.titleSmall)
                                    Text(f.peerTegaId(myUid), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNewGroupDialog) {
        CreateGroupChatDialog(
            friends = activeFriends,
            myUid = connectViewModel.currentUserId,
            onCreateGroup = { name, selected ->
                showNewGroupDialog = false
                connectViewModel.createGroupChat(name, selected) { created ->
                    onOpenConversation(created)
                }
            },
            onDismiss = { showNewGroupDialog = false }
        )
    }
}

@Composable
private fun CreateGroupChatDialog(
    friends: List<FriendshipItem>,
    myUid: String,
    onCreateGroup: (String, List<FriendshipItem>) -> Unit,
    onDismiss: () -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var selectedFriendIds by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group Chat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Group name") },
                    placeholder = { Text("e.g. Weekend Hike Crew") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("group_name_input")
                )
                Text(
                    text = "Select Friends (${selectedFriendIds.size} selected)",
                    style = MaterialTheme.typography.labelLarge
                )
                if (friends.isEmpty()) {
                    Text(
                        "Add friends first in the Friends tab to create a group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(180.dp)) {
                        items(friends, key = { it.id }) { friend ->
                            val checked = friend.id in selectedFriendIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedFriendIds = if (checked) selectedFriendIds - friend.id
                                        else selectedFriendIds + friend.id
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedFriendIds = if (it) selectedFriendIds + friend.id
                                        else selectedFriendIds - friend.id
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                ConnectAvatar(
                                    name = friend.peerName(myUid),
                                    photoUrl = friend.peerPhoto(myUid),
                                    size = 32.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(friend.peerName(myUid), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = friends.filter { it.id in selectedFriendIds }
                    onCreateGroup(groupName, chosen)
                },
                enabled = groupName.isNotBlank() && selectedFriendIds.isNotEmpty(),
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ChatThreadScreen(
    conversation: ConversationThread,
    mapState: TegasMapUiState,
    mapViewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val myUid = connectViewModel.currentUserId
    val isGroup = conversation.groupChat
    val threadTitle = conversation.threadTitle(myUid)
    val peerUid = if (isGroup) "" else conversation.peerUid(myUid)
    val peerName = if (isGroup) threadTitle else conversation.peerName(myUid)
    val peerPhoto = if (isGroup) null else conversation.peerPhoto(myUid)

    val messagesUi by connectViewModel.activeMessagesState.collectAsStateWithLifecycle()
    val allMessages = (messagesUi as? ConnectUiState.Success)?.data.orEmpty()
    var visibleLimit by remember { mutableIntStateOf(40) }
    val visibleMessages = remember(allMessages, visibleLimit) {
        if (allMessages.size > visibleLimit) allMessages.takeLast(visibleLimit) else allMessages
    }

    val myLocationShare by connectViewModel.myLocationShare.collectAsStateWithLifecycle()
    val friendsLiveLocations by connectViewModel.friendsLiveLocations.collectAsStateWithLifecycle()
    val groupFriendShares = remember(friendsLiveLocations, conversation, isGroup) {
        if (!isGroup) emptyList()
        else friendsLiveLocations.filter { share ->
            share.ownerUid in conversation.memberUids &&
                (share.sharedGroupId == conversation.id ||
                    conversation.memberUids.filter { it != share.ownerUid }.all { it in share.permittedViewerUids })
        }
    }
    val amISharingWithThisGroup = isGroup &&
        myLocationShare?.isCurrentlyLive() == true &&
        myLocationShare?.sharedGroupId == conversation.id

    var composerText by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showLocationPicker by remember { mutableStateOf(false) }
    var showGroupShareDialog by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val voiceRecorder = remember { VoiceClipRecorder(context.applicationContext) }
    val voicePlayer = remember { VoiceClipPlayer(context.applicationContext) }
    val playingMessageId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.stop()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            val start = System.currentTimeMillis()
            while (isRecordingVoice) {
                recordingElapsedMs = System.currentTimeMillis() - start
                if (recordingElapsedMs >= 24_000L) {
                    isRecordingVoice = false
                    voiceRecorder.stopAndEncode()
                        .onSuccess { clip ->
                            connectViewModel.sendConversationAudio(conversation, clip.dataUrl, clip.durationMs)
                        }
                        .onFailure { err ->
                            connectViewModel.showBanner(err.localizedMessage ?: "Voice recording failed")
                        }
                    break
                }
                delay(250L)
            }
        } else {
            recordingElapsedMs = 0L
        }
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.start()
                .onSuccess { isRecordingVoice = true }
                .onFailure { connectViewModel.showBanner("Could not start microphone: ${it.localizedMessage}") }
        } else {
            connectViewModel.showBanner("Microphone permission is required to record voice messages.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            connectViewModel.sendConversationImage(conversation, uri, composerText)
            composerText = ""
        }
    }

    var pendingCallType by remember { mutableStateOf<CallType?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val callType = pendingCallType
        pendingCallType = null
        if (callType != null && hasAudio && !isGroup) {
            connectViewModel.startCall(peerUid, peerName, peerPhoto, callType, hasCam, true)
        }
    }

    fun startCall(type: CallType) {
        if (isGroup) return
        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasAudio && (type == CallType.VOICE || hasCam)) {
            connectViewModel.startCall(peerUid, peerName, peerPhoto, type, hasCam, hasAudio)
        } else {
            pendingCallType = type
            val perms = if (type == CallType.VIDEO) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            callPermLauncher.launch(perms)
        }
    }

    LaunchedEffect(allMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
            visibleMessages.lastOrNull()?.let { latest ->
                connectViewModel.markMessageRead(conversation.id, latest)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Chat Thread Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to chats")
                }
                if (isGroup) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Groups,
                                contentDescription = "Group chat",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    ConnectAvatar(name = peerName, photoUrl = peerPhoto, size = 40.dp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(threadTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = when {
                            conversation.isPeerTyping(myUid) -> "Typing…"
                            isGroup -> "${conversation.memberUids.size} members • Group Chat"
                            else -> "Tega's Chat"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (conversation.isPeerTyping(myUid)) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isGroup) {
                    IconButton(
                        onClick = {
                            if (amISharingWithThisGroup) connectViewModel.stopLocationSharing()
                            else showGroupShareDialog = true
                        },
                        modifier = Modifier.testTag("group_share_location_button")
                    ) {
                        Icon(
                            imageVector = if (amISharingWithThisGroup) Icons.Rounded.StopCircle else Icons.Rounded.ShareLocation,
                            contentDescription = if (amISharingWithThisGroup) "Stop sharing location with group" else "Share live location with group",
                            tint = if (amISharingWithThisGroup) SafeGreenColor else MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(onClick = { startCall(CallType.VOICE) }, modifier = Modifier.testTag("chat_voice_call")) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice call $peerName")
                    }
                    IconButton(onClick = { startCall(CallType.VIDEO) }, modifier = Modifier.testTag("chat_video_call")) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video call $peerName")
                    }
                }
                Box {
                    IconButton(onClick = { showHeaderMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Conversation menu")
                    }
                    DropdownMenu(expanded = showHeaderMenu, onDismissRequest = { showHeaderMenu = false }) {
                        if (isGroup) {
                            DropdownMenuItem(
                                text = { Text("View Group on Map (${groupFriendShares.size})") },
                                onClick = {
                                    showHeaderMenu = false
                                    connectViewModel.setFriendsMapFocus(true)
                                    groupFriendShares.firstOrNull()?.let { share ->
                                        mapViewModel.centerMapOn(GeoPointData(share.latitude, share.longitude), 15.0)
                                    }
                                    mapViewModel.navigateToSection(AppSection.MAP)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete Conversation") },
                            onClick = {
                                showHeaderMenu = false
                                connectViewModel.deleteConversation(conversation.id)
                                onBack()
                            }
                        )
                        if (!isGroup) {
                            DropdownMenuItem(
                                text = { Text("Block $peerName", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showHeaderMenu = false
                                    connectViewModel.blockUser(peerUid, peerName, "", peerPhoto)
                                    onBack()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Voluntary Group Location Sharing Banner
        if (isGroup && (groupFriendShares.isNotEmpty() || amISharingWithThisGroup)) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Group Live Location",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val names = buildList {
                            if (amISharingWithThisGroup) add("You")
                            addAll(groupFriendShares.map { it.ownerName })
                        }.joinToString(", ")
                        Text(
                            text = "Sharing now: $names",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (groupFriendShares.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    connectViewModel.setFriendsMapFocus(true)
                                    groupFriendShares.firstOrNull()?.let { share ->
                                        connectViewModel.selectFriendLiveMarker(share)
                                        mapViewModel.centerMapOn(GeoPointData(share.latitude, share.longitude), 15.0)
                                    }
                                    mapViewModel.navigateToSection(AppSection.MAP)
                                }
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Map")
                            }
                        }
                        if (amISharingWithThisGroup) {
                            OutlinedButton(onClick = { connectViewModel.stopLocationSharing() }) {
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (allMessages.size > visibleLimit) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { visibleLimit += 40 }) {
                            Text("Load earlier messages")
                        }
                    }
                }
            }

            items(visibleMessages, key = { it.id }) { msg ->
                val isMine = msg.senderUid == myUid
                ChatMessageBubble(
                    message = msg,
                    isMine = isMine,
                    isGroupChat = isGroup,
                    myUid = myUid,
                    isAudioPlaying = playingMessageId == msg.id,
                    onToggleAudio = { dataUrl -> voicePlayer.togglePlay(msg.id, dataUrl) },
                    onOpenOnMap = { lat, lng, label ->
                        mapViewModel.selectCoordinatesDirectly(GeoPointData(lat, lng), label)
                        mapViewModel.navigateToSection(AppSection.MAP)
                    },
                    onGetDirections = { lat, lng, label ->
                        mapViewModel.startRouteToLocation(RouteWaypoint(label, GeoPointData(lat, lng)))
                        mapViewModel.navigateToSection(AppSection.MAP)
                    },
                    onDeleteMessage = { connectViewModel.deleteMessage(conversation.id, msg.id) }
                )
            }
        }

        // Emoji Quick Bar
        if (showEmojiBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QUICK_EMOJIS.forEach { emoji ->
                    Surface(
                        onClick = { composerText += emoji },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(emoji, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }

        // Composer Row (supports Text, Emoji, Photo, Static Pin, and Voice Recording)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isRecordingVoice) {
                val secs = (recordingElapsedMs / 1000L).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            isRecordingVoice = false
                            voiceRecorder.cancel()
                        },
                        modifier = Modifier.testTag("cancel_voice_recording_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel voice recording", tint = MaterialTheme.colorScheme.error)
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = String.format(Locale.US, "Recording voice… 0:%02d / 0:25", secs),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    FilledIconButton(
                        onClick = {
                            isRecordingVoice = false
                            voiceRecorder.stopAndEncode()
                                .onSuccess { clip ->
                                    connectViewModel.sendConversationAudio(conversation, clip.dataUrl, clip.durationMs)
                                }
                                .onFailure { err ->
                                    connectViewModel.showBanner(err.localizedMessage ?: "Voice recording failed")
                                }
                        },
                        modifier = Modifier.testTag("send_voice_recording_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice message")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                        Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Toggle emoji bar")
                    }
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("chat_attach_photo_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = "Attach photo")
                    }
                    IconButton(
                        onClick = { showLocationPicker = true },
                        modifier = Modifier.testTag("chat_attach_location_button")
                    ) {
                        Icon(Icons.Rounded.AddLocationAlt, contentDescription = "Share map location")
                    }
                    OutlinedTextField(
                        value = composerText,
                        onValueChange = { next ->
                            val wasEmpty = composerText.isBlank()
                            composerText = next
                            if (wasEmpty != next.isBlank()) {
                                connectViewModel.updateTyping(conversation.id, next.isNotBlank())
                            }
                        },
                        placeholder = { Text("Message…") },
                        maxLines = 3,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f).testTag("chat_message_input")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    if (composerText.isBlank()) {
                        FilledIconButton(
                            onClick = {
                                val hasAudio = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasAudio) {
                                    voiceRecorder.start()
                                        .onSuccess { isRecordingVoice = true }
                                        .onFailure { connectViewModel.showBanner("Mic error: ${it.localizedMessage}") }
                                } else {
                                    recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("chat_record_voice_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Record voice message")
                        }
                    } else {
                        FilledIconButton(
                            onClick = {
                                connectViewModel.sendConversationText(conversation, composerText)
                                composerText = ""
                            },
                            modifier = Modifier.testTag("chat_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                        }
                    }
                }
            }
        }
    }

    if (showLocationPicker) {
        ShareStaticLocationDialog(
            mapState = mapState,
            onSharePoint = { pt, label ->
                showLocationPicker = false
                connectViewModel.sendConversationLocation(conversation, pt, label)
            },
            onDismiss = { showLocationPicker = false }
        )
    }

    if (showGroupShareDialog) {
        var duration by remember { mutableStateOf(LocationShareDuration.HOUR_1) }
        AlertDialog(
            onDismissRequest = { showGroupShareDialog = false },
            title = { Text("Share Live with Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Voluntarily share your real-time GPS position with all ${conversation.memberUids.size - 1} other members of \"${conversation.threadTitle(myUid)}\". You can stop anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LocationShareDuration.entries.take(2).forEach { opt ->
                            FilterChip(
                                selected = duration == opt,
                                onClick = { duration = opt },
                                label = { Text(opt.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LocationShareDuration.entries.drop(2).forEach { opt ->
                            FilterChip(
                                selected = duration == opt,
                                onClick = { duration = opt },
                                label = { Text(opt.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGroupShareDialog = false
                        connectViewModel.shareLiveLocationWithGroup(
                            conversation = conversation,
                            duration = duration,
                            fallbackPoint = mapState.gpsReading?.point ?: mapState.mapCenter
                        )
                    }
                ) {
                    Text("Share Live")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupShareDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageItem,
    isMine: Boolean,
    isGroupChat: Boolean,
    myUid: String,
    isAudioPlaying: Boolean,
    onToggleAudio: (String) -> Unit,
    onOpenOnMap: (Double, Double, String) -> Unit,
    onGetDirections: (Double, Double, String) -> Unit,
    onDeleteMessage: () -> Unit
) {
    val containerColor = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val timeText = remember(message.createdAt) {
        message.createdAt?.toDate()?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(it) } ?: ""
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp
            ),
            color = containerColor,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isGroupChat && !isMine && message.senderName.isNotBlank()) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Image Attachment
                val imgUrl = message.imageDataUrl
                if (message.parsedType() == ChatMessageType.IMAGE && !imgUrl.isNullOrBlank()) {
                    val bmp = remember(imgUrl) {
                        runCatching {
                            val b64 = imgUrl.substringAfter("base64,", "")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }.getOrNull()
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Shared photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }

                // Audio Voice Message Attachment
                val audioUrl = message.audioDataUrl
                if (message.parsedType() == ChatMessageType.AUDIO && !audioUrl.isNullOrBlank()) {
                    val secs = ((message.audioDurationMs ?: 1000L) / 1000L).coerceAtLeast(1L)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isMine) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = { onToggleAudio(audioUrl) },
                                shape = CircleShape,
                                color = if (isMine) Color.White else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp).testTag("voice_play_button_${message.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isAudioPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isAudioPlaying) "Pause voice message" else "Play voice message",
                                        tint = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isAudioPlaying) "Playing voice…" else "Voice note",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = contentColor
                                    )
                                }
                                Text(
                                    text = String.format(Locale.US, "0:%02d", secs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                // Interactive Static Location Pin Card
                val lat = message.locationLat
                val lng = message.locationLng
                if (message.parsedType() == ChatMessageType.LOCATION && lat != null && lng != null) {
                    val locLabel = message.locationLabel ?: "Shared Pin"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(locLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Text(
                                text = String.format(Locale.US, "%.5f, %.5f", lat, lng),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenOnMap(lat, lng, locLabel) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Map", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    onClick = { onGetDirections(lat, lng, locLabel) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Route", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (message.text.isNotBlank() &&
                    message.parsedType() != ChatMessageType.LOCATION &&
                    message.parsedType() != ChatMessageType.AUDIO
                ) {
                    Text(message.text, style = MaterialTheme.typography.bodyMedium, color = contentColor)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.75f)
                    )
                    if (isMine) {
                        Spacer(modifier = Modifier.width(4.dp))
                        val read = message.readByUids.any { it != myUid }
                        Icon(
                            Icons.Rounded.DoneAll,
                            contentDescription = if (read) "Read" else "Sent",
                            tint = if (read) Color.White else contentColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete message",
                            tint = contentColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp).clickable { onDeleteMessage() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareStaticLocationDialog(
    mapState: TegasMapUiState,
    onSharePoint: (GeoPointData, String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Location in Chat") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                mapState.gpsReading?.let { gps ->
                    item {
                        Surface(
                            onClick = { onSharePoint(gps.point, "Current GPS Location") },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("My Current GPS Position", style = MaterialTheme.typography.titleSmall)
                                    Text(String.format(Locale.US, "%.5f, %.5f", gps.point.latitude, gps.point.longitude), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                mapState.selectedLocation?.let { sel ->
                    item {
                        Surface(
                            onClick = { onSharePoint(sel.point, sel.title) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Selected Map Pin: ${sel.title}", style = MaterialTheme.typography.titleSmall)
                                    Text(sel.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                item {
                    Surface(
                        onClick = { onSharePoint(mapState.mapCenter, "Map Center Pin") },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Map, contentDescription = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Current Map Center", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                if (mapState.savedPlaces.isNotEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Saved Places", style = MaterialTheme.typography.labelLarge)
                    }
                    items(mapState.savedPlaces.take(8), key = { it.id }) { place ->
                        Surface(
                            onClick = { onSharePoint(GeoPointData(place.latitude, place.longitude), place.name) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(place.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
