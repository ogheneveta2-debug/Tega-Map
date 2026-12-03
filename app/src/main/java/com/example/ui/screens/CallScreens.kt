package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CallOutcome
import com.example.domain.model.CallSessionItem
import com.example.domain.model.CallType
import com.example.domain.model.ConnectUiState
import com.example.ui.components.ConnectAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertRedColor
import com.example.ui.theme.SafeGreenColor
import com.example.ui.viewmodel.ActiveCallUiState
import com.example.ui.viewmodel.ConnectViewModel
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun IncomingCallOverlay(
    incomingCall: CallSessionItem,
    onAccept: (hasCamPerm: Boolean, hasAudioPerm: Boolean) -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isVideo = incomingCall.parsedType() == CallType.VIDEO

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            onAccept(hasCam, true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1624), Color(0xFF0E2A36))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (isVideo) "INCOMING VIDEO CALL" else "INCOMING VOICE CALL",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            ConnectAvatar(
                name = incomingCall.callerName,
                photoUrl = incomingCall.callerPhoto,
                size = 112.dp
            )
            Text(
                text = incomingCall.callerName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Calling via Tega's Connect",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f)
            )

            Spacer(modifier = Modifier.height(36.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDecline,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRedColor),
                    shape = CircleShape,
                    modifier = Modifier.size(width = 128.dp, height = 56.dp).testTag("decline_call_button")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Decline")
                }
                Button(
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio && (!isVideo || hasCam)) {
                            onAccept(hasCam, hasAudio)
                        } else {
                            val perms = if (isVideo) {
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            } else {
                                arrayOf(Manifest.permission.RECORD_AUDIO)
                            }
                            permLauncher.launch(perms)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SafeGreenColor),
                    shape = CircleShape,
                    modifier = Modifier.size(width = 128.dp, height = 56.dp).testTag("accept_call_button")
                ) {
                    Icon(if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Accept")
                }
            }
        }
    }
}

@Composable
fun ActiveCallOverlay(
    callUi: ActiveCallUiState,
    connectViewModel: ConnectViewModel,
    modifier: Modifier = Modifier
) {
    val session = callUi.session ?: return
    val isVideo = session.parsedType() == CallType.VIDEO
    val peerName = session.peerName(connectViewModel.currentUserId)
    val peerPhoto = session.peerPhoto(connectViewModel.currentUserId)
    val durationLabel = remember(callUi.durationSeconds) {
        val m = callUi.durationSeconds / 60
        val s = callUi.durationSeconds % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09121B))
    ) {
        if (isVideo) {
            // Remote Fullscreen Video Renderer
            var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(connectViewModel.webRtcManager.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        remoteRenderer = this
                        connectViewModel.attachRemoteVideoRenderer(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(Unit) {
                onDispose { runCatching { remoteRenderer?.release() } }
            }

            // Local PiP Camera Preview
            if (callUi.isCameraOn) {
                var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .size(width = 112.dp, height = 156.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(connectViewModel.webRtcManager.eglBase.eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                localRenderer = this
                                connectViewModel.attachLocalVideoRenderer(this)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                DisposableEffect(Unit) {
                    onDispose { runCatching { localRenderer?.release() } }
                }
            }
        } else {
            // Voice Call Stage
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ConnectAvatar(name = peerName, photoUrl = peerPhoto, size = 120.dp)
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Top Status Scrim
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isVideo) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Text(
                    text = if (callUi.durationSeconds > 0L) "$durationLabel • ${callUi.webrtcStage.label}"
                    else callUi.webrtcStage.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom Call Controls Bar
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF122130).copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = connectViewModel::toggleMute,
                    modifier = Modifier.size(50.dp).testTag("call_mute_button")
                ) {
                    Icon(
                        if (callUi.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (callUi.isMuted) "Unmute" else "Mute"
                    )
                }
                FilledTonalIconButton(
                    onClick = connectViewModel::toggleSpeaker,
                    modifier = Modifier.size(50.dp).testTag("call_speaker_button")
                ) {
                    Icon(
                        Icons.Rounded.VolumeUp,
                        contentDescription = "Speakerphone",
                        tint = if (callUi.isSpeakerOn) SafeGreenColor else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isVideo) {
                    FilledTonalIconButton(
                        onClick = connectViewModel::toggleCamera,
                        modifier = Modifier.size(50.dp).testTag("call_camera_button")
                    ) {
                        Icon(
                            if (callUi.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = "Toggle camera"
                        )
                    }
                    FilledTonalIconButton(
                        onClick = connectViewModel::switchCamera,
                        modifier = Modifier.size(50.dp).testTag("call_switch_camera_button")
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                    }
                }
                FilledIconButton(
                    onClick = connectViewModel::endActiveCall,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AlertRedColor,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(56.dp).testTag("end_call_button")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "End call")
                }
            }
        }
    }
}

@Composable
fun CallHistoryScreen(
    connectViewModel: ConnectViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val historyUi by connectViewModel.callHistoryState.collectAsStateWithLifecycle()
    val items = (historyUi as? ConnectUiState.Success)?.data.orEmpty()
    val myUid = connectViewModel.currentUserId

    var pendingReturnTarget by remember { mutableStateOf<Triple<String, String, CallType>?>(null) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val target = pendingReturnTarget
        pendingReturnTarget = null
        if (target != null && hasAudio) {
            connectViewModel.startCall(target.first, target.second, null, target.third, hasCam, true)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(4.dp))
            SectionHeader(title = "Call History", subtitle = "Recent voice & video calls")
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (items.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        title = "No Call History",
                        subtitle = "Voice and video calls made via Tega's Connect will appear here."
                    )
                }
            } else {
                items(items, key = { it.id }) { record ->
                    val peerName = record.peerName(myUid)
                    val peerUid = record.peerUid(myUid)
                    val isOutgoing = record.callerUid == myUid
                    val dateLabel = remember(record.createdAt) {
                        record.createdAt?.toDate()?.let {
                            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(it)
                        } ?: ""
                    }
                    val outcome = record.parsedOutcome()
                    val callType = record.parsedType()

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ConnectAvatar(name = peerName, photoUrl = null, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = buildString {
                                        append(if (isOutgoing) "Outgoing " else "Incoming ")
                                        append(callType.label)
                                        append(" • ${outcome.label}")
                                        if (record.durationSeconds > 0L) append(" (${record.durationSeconds}s)")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (outcome == CallOutcome.MISSED || outcome == CallOutcome.DECLINED) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (dateLabel.isNotBlank()) {
                                    Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(
                                onClick = {
                                    val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (hasAudio && (callType == CallType.VOICE || hasCam)) {
                                        connectViewModel.startCall(peerUid, peerName, null, callType, hasCam, hasAudio)
                                    } else {
                                        pendingReturnTarget = Triple(peerUid, peerName, callType)
                                        val perms = if (callType == CallType.VIDEO) {
                                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                        } else {
                                            arrayOf(Manifest.permission.RECORD_AUDIO)
                                        }
                                        permLauncher.launch(perms)
                                    }
                                }
                            ) {
                                Icon(
                                    if (callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                    contentDescription = "Return call"
                                )
                            }
                            IconButton(onClick = { connectViewModel.hideCallHistoryRecord(record.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove history entry")
                            }
                        }
                    }
                }
            }
        }
    }
}
