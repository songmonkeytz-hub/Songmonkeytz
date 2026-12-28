package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.RadioPlayerController
import com.example.auth.signOutUser
import com.example.data.LocalAudioStore
import com.example.data.RadioRepository
import com.example.data.StationVisibility
import com.example.data.UiState
import com.example.ui.components.AddOrAirTrackSheet
import com.example.ui.components.LiveListenersSheet
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BoothScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.OnAirScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.theme.WaveDeckTheme
import com.example.ui.viewmodel.RadioViewModel
import kotlinx.coroutines.launch
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class RadioTab(
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val testTag: String
) {
    ON_AIR(R.string.tab_on_air, Icons.Rounded.Radio, Icons.Outlined.Radio, "nav_on_air"),
    CHAT(R.string.tab_chat, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
    QUEUE(R.string.tab_queue, Icons.Rounded.QueueMusic, Icons.Outlined.QueueMusic, "nav_queue"),
    BOOTH(R.string.tab_booth, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_booth"),
    ABOUT(R.string.tab_about, Icons.Rounded.Info, Icons.Outlined.Info, "nav_about")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WaveDeckTheme(darkTheme = true) {
                SongmonkeytzRoot()
            }
        }
    }
}

@Composable
private fun SongmonkeytzRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            SongmonkeytzConsoleHost(
                currentUserId = user.uid,
                initialDisplayName = user.displayName ?: "Songmonkeytz DJ"
            )
        }
    }
}

@Composable
private fun SongmonkeytzConsoleHost(
    currentUserId: String,
    initialDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: RadioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                RadioViewModel(
                    repository = RadioRepository(db),
                    playerController = RadioPlayerController(app),
                    localAudioStore = LocalAudioStore(app),
                    currentUserId = currentUserId,
                    initialUserDisplayName = initialDisplayName
                )
            }
        }
    )

    val activeStationState by viewModel.activeStationState.collectAsStateWithLifecycle()
    val activeStation by viewModel.activeStation.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val tracksState by viewModel.tracksState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val isHost by viewModel.isHost.collectAsStateWithLifecycle()
    val isResolvingRole by viewModel.isResolvingRole.collectAsStateWithLifecycle()
    val listenerTunedIn by viewModel.listenerTunedIn.collectAsStateWithLifecycle()
    val activeListeners by viewModel.activeListeners.collectAsStateWithLifecycle()
    val activeListenerCount by viewModel.activeListenerCount.collectAsStateWithLifecycle()
    val peakListenerCount by viewModel.peakListenerCount.collectAsStateWithLifecycle()
    val listenersError by viewModel.listenersError.collectAsStateWithLifecycle()
    val chatMessagesState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val isSendingChat by viewModel.isSendingChat.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val storedMp3Count by viewModel.storedMp3Count.collectAsStateWithLifecycle()
    val storedMp3Bytes by viewModel.storedMp3Bytes.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val visibleTabs = remember(isHost) {
        if (isHost) RadioTab.entries else listOf(RadioTab.ON_AIR, RadioTab.CHAT, RadioTab.ABOUT)
    }
    var currentTab by remember { mutableStateOf(RadioTab.ON_AIR) }
    var showAirSongSheet by remember { mutableStateOf(false) }
    var showListenersSheet by remember { mutableStateOf(false) }

    LaunchedEffect(isHost) {
        if (!isHost && (currentTab == RadioTab.QUEUE || currentTab == RadioTab.BOOTH)) {
            currentTab = RadioTab.ON_AIR
            showAirSongSheet = false
            showListenersSheet = false
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val stationError = (activeStationState as? UiState.Error)?.message
    val resolvedDisplayName = userProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: initialDisplayName.ifBlank { "Songmonkeytz DJ" }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = currentTab != RadioTab.ON_AIR) {
        currentTab = RadioTab.ON_AIR
    }

    val onSignOutAction: () -> Unit = {
        scope.launch {
            viewModel.prepareForSignOut()
            signOutUser(credentialManager, scope)
        }
    }

    if (isResolvingRole) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            androidx.compose.material3.CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (isHost && currentTab == RadioTab.QUEUE) {
                    FloatingActionButton(
                        onClick = { showAirSongSheet = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("queue_fab_add")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_add_track)
                        )
                    }
                }
            },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        RadioTab.ON_AIR -> OnAirScreen(
                            station = activeStation,
                            tracksState = tracksState,
                            playback = playback,
                            activeListenerCount = activeListenerCount,
                            stationError = stationError,
                            isHost = isHost,
                            listenerTunedIn = listenerTunedIn,
                            onToggleOnAir = { viewModel.toggleOnAir() },
                            onPlayPause = { viewModel.playActiveStationAudio() },
                            onToggleListenerListen = { viewModel.toggleListenerLivePlayback() },
                            onPrevious = { viewModel.playPreviousTrack() },
                            onNext = { viewModel.playNextTrack() },
                            onSeek = { viewModel.seekTo(it) },
                            onVolumeChange = { viewModel.setVolume(it) },
                            onOpenAirSongSheet = { showAirSongSheet = true },
                            onOpenQueueTab = { currentTab = RadioTab.QUEUE },
                            onOpenListenersSheet = { showListenersSheet = true },
                            onRetryConnect = { viewModel.retryConnect() },
                            onAirTrack = { viewModel.airTrackNow(it) },
                            onClearPlaybackError = { viewModel.clearPlaybackError() },
                            onSignOut = onSignOutAction
                        )

                        RadioTab.CHAT -> ChatScreen(
                            station = activeStation,
                            currentUserId = currentUserId,
                            isHost = isHost,
                            activeListenerCount = activeListenerCount,
                            messagesState = chatMessagesState,
                            isSending = isSendingChat,
                            onSendMessage = { text, onSent ->
                                viewModel.sendChatMessage(text, onSent)
                            },
                            onDeleteMessage = { msg -> viewModel.deleteChatMessage(msg) },
                            onOpenListenersSheet = { showListenersSheet = true },
                            onRetry = { viewModel.retryConnect() }
                        )

                        RadioTab.QUEUE -> if (isHost) {
                            QueueScreen(
                                station = activeStation,
                                tracksState = tracksState,
                                onAirTrack = { viewModel.airTrackNow(it) },
                                onMoveTrackUp = { viewModel.moveTrackUp(it) },
                                onDeleteTrack = { viewModel.removeTrack(it) },
                                onOpenAddTrackSheet = { showAirSongSheet = true }
                            )
                        }

                        RadioTab.BOOTH -> if (isHost) {
                            BoothScreen(
                                station = activeStation,
                                userDisplayName = resolvedDisplayName,
                                activeListenerCount = activeListenerCount,
                                peakListenerCount = peakListenerCount,
                                storedMp3Count = storedMp3Count,
                                storedMp3Bytes = storedMp3Bytes,
                                isBusy = isBusy,
                                onOpenListenersSheet = { showListenersSheet = true },
                                onSaveSettings = { tagline, genre, frequency, hostName, visibility, onSaved ->
                                    viewModel.updateStationSettings(
                                        tagline = tagline,
                                        genre = genre,
                                        frequency = frequency,
                                        hostName = hostName,
                                        visibility = visibility,
                                        onSaved = onSaved
                                    )
                                },
                                onSaveApkDownloadUrl = { url, onSaved ->
                                    viewModel.updateApkDownloadUrl(url, onSaved)
                                },
                                onSignOut = onSignOutAction
                            )
                        }

                        RadioTab.ABOUT -> AboutScreen(
                            station = activeStation,
                            userDisplayName = resolvedDisplayName,
                            isHost = isHost,
                            onSignOut = onSignOutAction
                        )
                    }
                }
            }
        }
    }

    if (isHost && showAirSongSheet) {
        AddOrAirTrackSheet(
            isBusy = isBusy,
            onInspectFile = { uri -> viewModel.inspectPhoneFile(uri) },
            onDismiss = { showAirSongSheet = false },
            onSubmit = { title, artist, genre, audioUrl, localUri, durationSec, note, coverTheme, airNow ->
                viewModel.addOrAirTrack(
                    title = title,
                    artist = artist,
                    genre = genre,
                    audioUrl = audioUrl,
                    localUri = localUri,
                    durationSec = durationSec,
                    dedicationNote = note,
                    coverTheme = coverTheme,
                    airImmediately = airNow,
                    onComplete = {
                        showAirSongSheet = false
                        if (airNow) currentTab = RadioTab.ON_AIR
                    }
                )
            }
        )
    }

    if (isHost && showListenersSheet) {
        LiveListenersSheet(
            listeners = activeListeners,
            peakCount = peakListenerCount,
            errorMessage = listenersError,
            isOnAir = activeStation?.onAir ?: true,
            isPublic = (activeStation?.parsedVisibility ?: StationVisibility.PUBLIC) == StationVisibility.PUBLIC,
            onRetry = { viewModel.retryConnect() },
            onDismiss = { showListenersSheet = false }
        )
    }
}
