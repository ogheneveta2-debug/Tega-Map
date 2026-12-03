package com.example

import android.Manifest
import android.app.Application
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.AppSection
import com.example.domain.model.CallStatus
import com.example.domain.model.ConnectUiState
import com.example.domain.model.FriendRequestStatus
import com.example.domain.model.GeoMath
import com.example.ui.components.MiniNavigatorPipBar
import com.example.ui.components.PersistentMiniNavigatorBar
import com.example.ui.components.RouteWeatherWarningDialog
import com.example.ui.screens.ActiveCallOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatRootScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.IncomingCallOverlay
import com.example.ui.screens.MapDashboardScreen
import com.example.ui.screens.NavigationScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.WeatherScreen
import com.example.ui.theme.TegasMapTheme
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    private var mainViewModel: TegasMapViewModel? = null
    private val inPipMode = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            inPipMode.value = isInPictureInPictureMode
        }
        setContent {
            val viewModel: TegasMapViewModel = viewModel()
            mainViewModel = viewModel
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isPip by inPipMode

            TegasMapTheme(themeMode = state.settings.themeMode) {
                if (isPip && state.navigationState.isActive) {
                    MiniNavigatorPipBar(state = state)
                } else {
                    TegasMapAppShell(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val isNavigating = mainViewModel?.uiState?.value?.navigationState?.isActive == true
        val supportsPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (isNavigating && supportsPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode.value = isInPictureInPictureMode
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TegasMapAppShell(viewModel: TegasMapViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val signedInUid = currentUser?.uid
    val connectViewModel: ConnectViewModel? = signedInUid?.let { uid ->
        key(uid) {
            viewModel(
                key = "connect_$uid",
                factory = ConnectViewModel.factory(context.applicationContext as Application, uid)
            )
        }
    }

    val connectBanner = connectViewModel?.statusBanner?.collectAsStateWithLifecycle()?.value
    val friendRequestsUi = connectViewModel?.friendRequestsState?.collectAsStateWithLifecycle()?.value
    val conversationsUi = connectViewModel?.conversationsState?.collectAsStateWithLifecycle()?.value
    val incomingCalls = connectViewModel?.incomingCalls?.collectAsStateWithLifecycle()?.value.orEmpty()
    val activeCallState = connectViewModel?.activeCallState?.collectAsStateWithLifecycle()?.value

    val incomingRequestCount = remember(friendRequestsUi, signedInUid) {
        if (signedInUid == null) 0
        else (friendRequestsUi as? ConnectUiState.Success)?.data
            ?.count { it.receiverUid == signedInUid && it.parsedStatus() == FriendRequestStatus.PENDING }
            ?: 0
    }
    val unreadChatCount = remember(conversationsUi, signedInUid) {
        if (signedInUid == null) 0
        else (conversationsUi as? ConnectUiState.Success)?.data
            ?.sumOf { it.unreadFor(signedInUid).toInt() }
            ?: 0
    }
    val ringingIncomingCall = remember(incomingCalls, signedInUid, activeCallState) {
        if (signedInUid == null || activeCallState?.session != null) null
        else incomingCalls.firstOrNull {
            it.receiverUid == signedInUid && it.parsedStatus() == CallStatus.RINGING
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionUpdated(granted)
    }

    val requestLocationPermission = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    LaunchedEffect(Unit) {
        if (!state.hasLocationPermission) {
            requestLocationPermission()
        }
    }

    LaunchedEffect(signedInUid, currentUser) {
        viewModel.onAuthUserChanged(
            uid = signedInUid,
            displayName = currentUser?.displayName,
            email = currentUser?.email
        )
    }

    LaunchedEffect(state.gpsReading, connectViewModel) {
        connectViewModel?.onLatestGpsReading(state.gpsReading)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(connectBanner, connectViewModel) {
        val msg = connectBanner
        if (msg != null && connectViewModel != null) {
            snackbarHostState.showSnackbar(msg)
            connectViewModel.clearStatusBanner()
        }
    }

    // Back gesture / button support across secondary screens and fullscreen map
    BackHandler(enabled = state.isFullscreenMap || state.activeSection != AppSection.MAP) {
        if (state.isFullscreenMap) {
            viewModel.toggleFullscreenMap()
        } else {
            viewModel.navigateToSection(AppSection.MAP)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp
        val showChrome = !state.isFullscreenMap && (!state.navigationState.isActive || state.navigationState.isMinimized || state.activeSection != AppSection.MAP)

        Row(modifier = Modifier.fillMaxSize()) {
            // Adaptive NavigationRail for Tablets / Foldables / Wide Displays (shows all sections)
            if (isWideScreen && showChrome) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.size(12.dp))
                        AppSection.entries.forEach { section ->
                            val selected = state.activeSection == section
                            val badgeCount = when (section) {
                                AppSection.FRIENDS -> incomingRequestCount
                                AppSection.CHAT -> unreadChatCount
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateToSection(section) },
                                icon = {
                                    SectionBadgeIcon(
                                        imageVector = sectionIcon(section, selected),
                                        contentDescription = section.label,
                                        badgeCount = badgeCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = section.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("rail_${section.name}")
                            )
                        }
                        Spacer(modifier = Modifier.size(12.dp))
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (!isWideScreen && showChrome && state.activeSection != AppSection.MAP) {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Tega's Map",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "• ${state.activeSection.label}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.navigateToSection(AppSection.PROFILE) },
                                    modifier = Modifier.testTag("top_profile_button")
                                ) {
                                    Icon(
                                        imageVector = sectionIcon(AppSection.PROFILE, state.activeSection == AppSection.PROFILE),
                                        contentDescription = "Tega's Connect Account",
                                        tint = if (state.activeSection == AppSection.PROFILE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.navigateToSection(AppSection.TOOLS) },
                                    modifier = Modifier.testTag("top_tools_button")
                                ) {
                                    Icon(
                                        imageVector = sectionIcon(AppSection.TOOLS, state.activeSection == AppSection.TOOLS),
                                        contentDescription = "Tools",
                                        tint = if (state.activeSection == AppSection.TOOLS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.navigateToSection(AppSection.SETTINGS) },
                                    modifier = Modifier.testTag("top_settings_button")
                                ) {
                                    Icon(
                                        imageVector = sectionIcon(AppSection.SETTINGS, state.activeSection == AppSection.SETTINGS),
                                        contentDescription = "Settings",
                                        tint = if (state.activeSection == AppSection.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!isWideScreen && showChrome) {
                        val mobilePrimaryTabs = listOf(
                            AppSection.MAP,
                            AppSection.EXPLORE,
                            AppSection.FRIENDS,
                            AppSection.CHAT,
                            AppSection.NAVIGATE
                        )
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            mobilePrimaryTabs.forEach { section ->
                                val selected = state.activeSection == section
                                val badgeCount = when (section) {
                                    AppSection.FRIENDS -> incomingRequestCount
                                    AppSection.CHAT -> unreadChatCount
                                    else -> 0
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateToSection(section) },
                                    icon = {
                                        SectionBadgeIcon(
                                            imageVector = sectionIcon(section, selected),
                                            contentDescription = section.label,
                                            badgeCount = badgeCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = section.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_${section.name}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (state.activeSection == AppSection.MAP) {
                        MapDashboardScreen(
                            state = state,
                            viewModel = viewModel,
                            connectViewModel = connectViewModel,
                            onRequestLocationPermission = requestLocationPermission,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                                .align(Alignment.TopCenter)
                        ) {
                            when (state.activeSection) {
                                AppSection.EXPLORE -> ExploreScreen(state = state, viewModel = viewModel)
                                AppSection.FRIENDS -> {
                                    if (connectViewModel != null) {
                                        FriendsScreen(
                                            mapState = state,
                                            mapViewModel = viewModel,
                                            connectViewModel = connectViewModel
                                        )
                                    } else {
                                        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                                    }
                                }
                                AppSection.CHAT -> {
                                    if (connectViewModel != null) {
                                        ChatRootScreen(
                                            mapState = state,
                                            mapViewModel = viewModel,
                                            connectViewModel = connectViewModel
                                        )
                                    } else {
                                        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                                    }
                                }
                                AppSection.NAVIGATE -> NavigationScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    connectViewModel = connectViewModel
                                )
                                AppSection.WEATHER -> WeatherScreen(state = state, viewModel = viewModel)
                                AppSection.SAVED -> SavedScreen(state = state, viewModel = viewModel)
                                AppSection.TOOLS -> ToolsScreen(state = state, viewModel = viewModel)
                                AppSection.PROFILE -> {
                                    if (connectViewModel != null) {
                                        ProfileScreen(
                                            mapViewModel = viewModel,
                                            connectViewModel = connectViewModel,
                                            onSignedOut = {
                                                currentUser = Firebase.auth.currentUser
                                                viewModel.navigateToSection(AppSection.MAP)
                                            }
                                        )
                                    } else {
                                        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                                    }
                                }
                                AppSection.SETTINGS -> SettingsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onRequestLocationPermission = requestLocationPermission
                                )
                                AppSection.MAP -> Unit
                            }
                        }
                    }

                    // Floating persistent mini navigator across any section when navigating
                    if (state.navigationState.isActive && state.activeRoute != null && (state.activeSection != AppSection.MAP || state.navigationState.isMinimized)) {
                        PersistentMiniNavigatorBar(
                            state = state,
                            onOpenMap = {
                                viewModel.setMinimizeNavigation(false)
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            onExitNavigation = { viewModel.stopLiveNavigation() },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Fullscreen Active Call or Incoming Call Ringing Overlays
        if (connectViewModel != null && activeCallState?.session != null) {
            ActiveCallOverlay(
                callUi = activeCallState,
                connectViewModel = connectViewModel,
                modifier = Modifier.fillMaxSize()
            )
        } else if (connectViewModel != null && ringingIncomingCall != null) {
            IncomingCallOverlay(
                incomingCall = ringingIncomingCall,
                onAccept = { hasCam, hasAudio ->
                    connectViewModel.acceptIncomingCall(ringingIncomingCall, hasCam, hasAudio)
                },
                onDecline = {
                    connectViewModel.declineIncomingCall(ringingIncomingCall)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        val routeWarning = state.activeRouteWeatherWarning
        if (routeWarning != null) {
            RouteWeatherWarningDialog(
                report = routeWarning,
                useFahrenheit = state.settings.useFahrenheit,
                onViewRoutePlanner = {
                    viewModel.dismissRouteWeatherWarning()
                    viewModel.navigateToSection(AppSection.NAVIGATE)
                },
                onDismiss = viewModel::dismissRouteWeatherWarning
            )
        }
    }
}

@Composable
private fun SectionBadgeIcon(
    imageVector: ImageVector,
    contentDescription: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = imageVector, contentDescription = contentDescription)
        }
    } else {
        Icon(imageVector = imageVector, contentDescription = contentDescription)
    }
}

private fun sectionIcon(section: AppSection, selected: Boolean): ImageVector = when (section) {
    AppSection.MAP -> if (selected) Icons.Rounded.Map else Icons.Outlined.Map
    AppSection.EXPLORE -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
    AppSection.FRIENDS -> if (selected) Icons.Rounded.Group else Icons.Outlined.Group
    AppSection.CHAT -> if (selected) Icons.AutoMirrored.Rounded.Chat else Icons.AutoMirrored.Outlined.Chat
    AppSection.NAVIGATE -> if (selected) Icons.Rounded.Navigation else Icons.Outlined.Navigation
    AppSection.WEATHER -> if (selected) Icons.Rounded.Cloud else Icons.Outlined.Cloud
    AppSection.SAVED -> if (selected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder
    AppSection.TOOLS -> if (selected) Icons.Rounded.Build else Icons.Outlined.Build
    AppSection.PROFILE -> if (selected) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle
    AppSection.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
