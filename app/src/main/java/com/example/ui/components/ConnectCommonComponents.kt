package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.domain.model.ConnectUserProfile
import com.example.domain.model.FriendshipItem
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.LocationShareDuration
import com.example.domain.model.PresenceState
import com.example.services.ImageAndQrUtils
import com.example.ui.theme.SafeGreenColor
import com.example.ui.theme.SolarAmberTertiaryLight
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun ConnectAvatar(
    name: String,
    photoUrl: String?,
    size: Dp = 44.dp,
    presence: PresenceState? = null,
    modifier: Modifier = Modifier
) {
    val decodedDataBitmap = remember(photoUrl) {
        if (photoUrl != null && photoUrl.startsWith("data:image")) {
            runCatching {
                val base64Part = photoUrl.substringAfter("base64,", "")
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    val initials = remember(name) {
        name.trim().split(Regex("\\s+")).take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "T" }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            when {
                decodedDataBitmap != null -> Image(
                    bitmap = decodedDataBitmap,
                    contentDescription = "$name avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                !photoUrl.isNullOrBlank() -> AsyncImage(
                    model = photoUrl,
                    contentDescription = "$name avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (presence != null && presence != PresenceState.OFFLINE) {
            val dotColor = when (presence) {
                PresenceState.ONLINE, PresenceState.SHARING_LOCATION -> SafeGreenColor
                PresenceState.BUSY_CALL -> SolarAmberTertiaryLight
                PresenceState.OFFLINE -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.28f).coerceAtLeast(10.dp))
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

@Composable
fun QrCodeShareDialog(
    profile: ConnectUserProfile,
    onCopyId: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val qrBitmap: Bitmap? = remember(profile.tegaId) {
        ImageAndQrUtils.generateTegaIdQrBitmap("TEGASMAP:${profile.tegaId}", 512)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your Tega's Map ID & QR") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Share your QR code or Tega's Map ID so friends can add you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        tonalElevation = 4.dp,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR code for ${profile.tegaId}",
                            modifier = Modifier
                                .size(210.dp)
                                .padding(12.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { onCopyId(profile.tegaId) },
                    modifier = Modifier.testTag("copy_tega_id_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = profile.tegaId,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy Tega's Map ID",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun QrCodeScannerDialog(
    onCodeScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var scannedOnce by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scan Friend QR Code") },
        text = {
            if (!hasCameraPermission) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Camera permission is required to scan a friend's Tega's Map QR code.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera Permission")
                    }
                }
            } else {
                val previewView = remember { PreviewView(context) }
                val executor = remember { Executors.newSingleThreadExecutor() }

                DisposableEffect(lifecycleOwner) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    var cameraProvider: ProcessCameraProvider? = null
                    cameraProviderFuture.addListener({
                        runCatching {
                            cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(executor) { imageProxy ->
                                try {
                                    val code = ImageAndQrUtils.decodeQrFromImageProxy(imageProxy)
                                    if (!code.isNullOrBlank() && !scannedOnce) {
                                        scannedOnce = true
                                        previewView.post { onCodeScanned(code) }
                                    }
                                } finally {
                                    imageProxy.close()
                                }
                            }
                            cameraProvider?.unbindAll()
                            cameraProvider?.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        }
                    }, ContextCompat.getMainExecutor(context))

                    onDispose {
                        runCatching { cameraProvider?.unbindAll() }
                        executor.shutdown()
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                    }
                    Text(
                        "Point camera at another user's Tega's Map QR code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun LiveLocationShareDialog(
    friends: List<FriendshipItem>,
    myUid: String,
    initiallySelected: Set<String>,
    onStartSharing: (viewerUids: List<String>, duration: LocationShareDuration) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedUids by remember {
        mutableStateOf(
            if (initiallySelected.isNotEmpty()) initiallySelected
            else friends.map { it.peerUid(myUid) }.toSet()
        )
    }
    var duration by remember { mutableStateOf(LocationShareDuration.HOUR_1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ShareLocation, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share Live Location")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Voluntary sharing: chosen friends will see your live GPS position until the timer ends or you tap Stop.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Duration", style = MaterialTheme.typography.labelLarge)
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Visible to Friends (${selectedUids.size}/${friends.size})", style = MaterialTheme.typography.labelLarge)
                    TextButton(
                        onClick = {
                            selectedUids = if (selectedUids.size == friends.size) emptySet()
                            else friends.map { it.peerUid(myUid) }.toSet()
                        }
                    ) {
                        Text(if (selectedUids.size == friends.size) "Clear" else "Select All")
                    }
                }

                if (friends.isEmpty()) {
                    Text(
                        "Add friends first before sharing your live location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        items(friends, key = { it.id }) { f ->
                            val peerUid = f.peerUid(myUid)
                            val checked = peerUid in selectedUids
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedUids = if (checked) selectedUids - peerUid else selectedUids + peerUid
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedUids = if (it) selectedUids + peerUid else selectedUids - peerUid
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                ConnectAvatar(name = f.peerName(myUid), photoUrl = f.peerPhoto(myUid), size = 32.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(f.peerName(myUid), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartSharing(selectedUids.toList(), duration) },
                enabled = selectedUids.isNotEmpty(),
                modifier = Modifier.testTag("confirm_live_share_button")
            ) {
                Text("Start Sharing")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FriendLiveLocationBottomCard(
    share: LiveLocationShare,
    myLocation: GeoPointData?,
    useImperialUnits: Boolean,
    onDirections: () -> Unit,
    onMessage: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val updatedSec = ((now - (share.updatedAt?.toDate()?.time ?: now)) / 1000L).coerceAtLeast(0L)
    val updatedLabel = when {
        updatedSec < 60 -> "Updated ${updatedSec}s ago"
        else -> "Updated ${updatedSec / 60}m ago"
    }
    val distanceText = myLocation?.let {
        GeoMath.formatDistance(
            GeoMath.haversineMeters(it, GeoPointData(share.latitude, share.longitude)),
            useImperialUnits
        )
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConnectAvatar(
                    name = share.ownerName,
                    photoUrl = share.ownerPhotoUrl,
                    size = 48.dp,
                    presence = PresenceState.SHARING_LOCATION
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = share.ownerName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SafeGreenColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "LIVE • ${share.remainingMinutes()}m left",
                                style = MaterialTheme.typography.labelSmall,
                                color = SafeGreenColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(updatedLabel)
                            append(" • ±${share.accuracyMeters.toInt()}m")
                            if (distanceText != null) append(" • $distanceText away")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(Locale.US, "%.5f, %.5f", share.latitude, share.longitude),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close friend location card")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDirections,
                    modifier = Modifier.weight(1f).testTag("friend_marker_directions")
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Directions")
                }
                FilledTonalButton(
                    onClick = onMessage,
                    modifier = Modifier.testTag("friend_marker_message")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Chat")
                }
                FilledTonalIconButton(onClick = onVoiceCall) {
                    Icon(Icons.Rounded.Call, contentDescription = "Voice call ${share.ownerName}")
                }
                FilledTonalIconButton(onClick = onVideoCall) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Video call ${share.ownerName}")
                }
            }
        }
    }
}

fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
