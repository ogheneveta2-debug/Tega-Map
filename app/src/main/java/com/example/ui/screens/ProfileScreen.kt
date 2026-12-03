package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSection
import com.example.domain.model.ConnectUiState
import com.example.domain.model.LocationSharePrivacy
import com.example.ui.components.ConnectAvatar
import com.example.ui.components.QrCodeShareDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.copyTextToClipboard
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapViewModel

@Composable
fun ProfileScreen(
    mapViewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileUi by connectViewModel.myProfileState.collectAsStateWithLifecycle()
    val email by connectViewModel.privateEmail.collectAsStateWithLifecycle()
    val profile = (profileUi as? ConnectUiState.Success)?.data

    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var privacyMode by remember { mutableStateOf(LocationSharePrivacy.FRIENDS_SELECTED) }
    var showOnline by remember { mutableStateOf(true) }
    var discoverable by remember { mutableStateOf(true) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        if (profile != null) {
            displayName = profile.displayName
            username = profile.username
            statusMessage = profile.statusMessage.orEmpty()
            privacyMode = profile.parsedSharePrivacy()
            showOnline = profile.showOnlineStatus
            discoverable = profile.discoverable
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            connectViewModel.showBanner("Photo ready — tap Save Profile to apply")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Tega's Connect Account",
                subtitle = "Your identity, Tega's Map ID, privacy & quick tools"
            )
        }

        // Identity Summary Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ConnectAvatar(
                            name = profile?.displayName ?: "Explorer",
                            photoUrl = pickedPhotoUri?.toString() ?: profile?.photoUrl,
                            size = 64.dp,
                            presence = profile?.parsedPresence()
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName ?: "Loading profile…",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = email ?: "Private Google Account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (profile != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        onClick = {
                                            copyTextToClipboard(context, "Tega's Map ID", profile.tegaId)
                                            connectViewModel.showBanner("Copied ${profile.tegaId}")
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                profile.tegaId,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy ID", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        onClick = { showQrDialog = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, contentDescription = "QR", modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("QR", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.testTag("change_avatar_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Change profile photo")
                        }
                    }
                }
            }
        }

        // Edit Profile & Privacy Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Edit Profile", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_display_name_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username Handle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_username_input")
                    )
                    OutlinedTextField(
                        value = statusMessage,
                        onValueChange = { statusMessage = it },
                        label = { Text("Personal Status Message") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("profile_status_input")
                    )

                    HorizontalDivider()
                    Text("Privacy Preferences", style = MaterialTheme.typography.titleSmall)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LocationSharePrivacy.entries.forEach { mode ->
                            FilterChip(
                                selected = privacyMode == mode,
                                onClick = { privacyMode = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Online Status", style = MaterialTheme.typography.bodyLarge)
                            Text("Allow approved friends to see when you are active", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = showOnline, onCheckedChange = { showOnline = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Discoverable by Name", style = MaterialTheme.typography.bodyLarge)
                            Text("Allow other users to find your profile by name search", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = discoverable, onCheckedChange = { discoverable = it })
                    }

                    Button(
                        onClick = {
                            connectViewModel.updateProfile(
                                displayName = displayName,
                                username = username,
                                statusMessage = statusMessage,
                                pickedPhotoUri = pickedPhotoUri,
                                shareLocationPrivacy = privacyMode,
                                showOnlineStatus = showOnline,
                                discoverable = discoverable
                            )
                            pickedPhotoUri = null
                        },
                        enabled = profile != null && displayName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Profile")
                    }
                }
            }
        }

        // Quick Map Ecosystem Access
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tega's Map Workspace", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { mapViewModel.navigateToSection(AppSection.SAVED) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Saved")
                        }
                        FilledTonalButton(
                            onClick = { mapViewModel.navigateToSection(AppSection.TOOLS) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tools")
                        }
                        FilledTonalButton(
                            onClick = { mapViewModel.navigateToSection(AppSection.SETTINGS) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Settings")
                        }
                    }
                }
            }
        }

        // Sign Out Button
        item {
            OutlinedButton(
                onClick = {
                    performConnectSignOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeFirebaseSignOut = { connectViewModel.prepareForSignOut() },
                        onSignOutComplete = onSignedOut
                    )
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out of Tega's Connect")
            }
        }
    }

    if (showQrDialog && profile != null) {
        QrCodeShareDialog(
            profile = profile,
            onCopyId = { id ->
                copyTextToClipboard(context, "Tega's Map ID", id)
                connectViewModel.showBanner("Copied $id")
            },
            onDismiss = { showQrDialog = false }
        )
    }
}
