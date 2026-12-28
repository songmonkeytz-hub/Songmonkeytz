package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.PlaybackState
import com.example.audio.RadioPlayerController
import com.example.data.ChatMessage
import com.example.data.CoverTheme
import com.example.data.ImportedAudioInfo
import com.example.data.ListenerPresence
import com.example.data.LocalAudioStore
import com.example.data.QueueStatus
import com.example.data.RadioRepository
import com.example.data.Station
import com.example.data.StationTrack
import com.example.data.StationVisibility
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SessionMode {
    RESOLVING,
    HOST,
    LISTENER,
    ERROR
}

@OptIn(ExperimentalCoroutinesApi::class)
class RadioViewModel(
    private val repository: RadioRepository,
    private val playerController: RadioPlayerController,
    private val localAudioStore: LocalAudioStore,
    val currentUserId: String,
    val initialUserDisplayName: String
) : ViewModel() {

    private val defaultHostStationId: String = repository.deterministicStationId(currentUserId)

    private val _retryTrigger = MutableStateFlow(0)
    private val _isAppForeground = MutableStateFlow(true)
    private val _nowMs = MutableStateFlow(System.currentTimeMillis())

    private val _sessionMode = MutableStateFlow(SessionMode.RESOLVING)
    private val _resolvedStationId = MutableStateFlow(defaultHostStationId)
    private val _roleError = MutableStateFlow<String?>(null)
    private val _listenerTunedIn = MutableStateFlow(false)

    val isHost: StateFlow<Boolean> = _sessionMode
        .map { it == SessionMode.HOST }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val isResolvingRole: StateFlow<Boolean> = _sessionMode
        .map { it == SessionMode.RESOLVING }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    val listenerTunedIn: StateFlow<Boolean> = _listenerTunedIn.asStateFlow()

    val stationId: String
        get() = _resolvedStationId.value

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _storedMp3Count = MutableStateFlow(0)
    val storedMp3Count: StateFlow<Int> = _storedMp3Count.asStateFlow()

    private val _storedMp3Bytes = MutableStateFlow(0L)
    val storedMp3Bytes: StateFlow<Long> = _storedMp3Bytes.asStateFlow()

    private val _peakListenerCount = MutableStateFlow(0)
    val peakListenerCount: StateFlow<Int> = _peakListenerCount.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playerController.state

    val userProfile: StateFlow<UserProfile?> = _retryTrigger
        .flatMapLatest {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Error observing profile", unwrapFirestoreError(error))
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val activeStationState: StateFlow<UiState<Station?>> =
        combine(_retryTrigger, _sessionMode, _resolvedStationId, _roleError) { _, mode, id, err ->
            Triple(mode, id, err)
        }.flatMapLatest { (mode, id, err) ->
            when (mode) {
                SessionMode.RESOLVING -> flow<UiState<Station?>> { emit(UiState.Loading) }
                SessionMode.ERROR -> flow<UiState<Station?>> {
                    emit(UiState.Error(err ?: "Unable to connect to Songmonkeytz Radio Station."))
                }
                SessionMode.HOST -> repository.observeStation(id, currentUserId)
                    .map<Station?, UiState<Station?>> { UiState.Success(it) }
                    .catch { error ->
                        val root = handleFlowFailure(error, "station")
                        emit(UiState.Error(root.message ?: "Unable to connect to Songmonkeytz Radio Station."))
                    }
                SessionMode.LISTENER -> repository.observePublicStation(id, currentUserId)
                    .map<Station?, UiState<Station?>> { UiState.Success(it) }
                    .catch { error ->
                        val root = handleFlowFailure(error, "publicStation")
                        emit(UiState.Error(root.message ?: "Unable to tune in to Songmonkeytz Radio Station."))
                    }
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val activeStation: StateFlow<Station?> = activeStationState
        .map { (it as? UiState.Success)?.data }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val tracksState: StateFlow<UiState<List<StationTrack>>> =
        combine(_retryTrigger, _sessionMode, _resolvedStationId) { _, mode, id ->
            mode to id
        }.flatMapLatest { (mode, id) ->
            if (mode != SessionMode.HOST) {
                flow<UiState<List<StationTrack>>> { emit(UiState.Success(emptyList())) }
            } else {
                repository.observeTracks(id, currentUserId)
                    .map<List<StationTrack>, UiState<List<StationTrack>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = handleFlowFailure(error, "tracks")
                        emit(UiState.Error(root.message ?: "Unable to load your music queue."))
                    }
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val rawListenersFlow: StateFlow<UiState<List<ListenerPresence>>> =
        combine(_retryTrigger, _sessionMode, _resolvedStationId) { _, mode, id ->
            mode to id
        }.flatMapLatest { (mode, id) ->
            if (mode != SessionMode.HOST) {
                flow<UiState<List<ListenerPresence>>> { emit(UiState.Success(emptyList())) }
            } else {
                repository.observeLiveListeners(id, currentUserId)
                    .map<List<ListenerPresence>, UiState<List<ListenerPresence>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = handleFlowFailure(error, "listeners")
                        emit(UiState.Error(root.message ?: "Unable to load live listeners."))
                    }
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val listenersError: StateFlow<String?> = rawListenersFlow
        .map { (it as? UiState.Error)?.message }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val activeListeners: StateFlow<List<ListenerPresence>> =
        combine(rawListenersFlow, _nowMs) { state, nowMs ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            list.filter { it.isActiveAt(nowMs) }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val activeListenerCount: StateFlow<Int> = activeListeners
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    private val _isSendingChat = MutableStateFlow(false)
    val isSendingChat: StateFlow<Boolean> = _isSendingChat.asStateFlow()

    val chatMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        combine(_retryTrigger, _sessionMode, _resolvedStationId) { _, mode, id ->
            mode to id
        }.flatMapLatest { (mode, id) ->
            when (mode) {
                SessionMode.RESOLVING -> flow<UiState<List<ChatMessage>>> { emit(UiState.Loading) }
                SessionMode.ERROR -> flow<UiState<List<ChatMessage>>> {
                    emit(UiState.Error(_roleError.value ?: "Unable to load live chat."))
                }
                SessionMode.HOST, SessionMode.LISTENER ->
                    repository.observeChatMessages(
                        stationId = id,
                        currentUserId = currentUserId,
                        isHost = (mode == SessionMode.HOST)
                    )
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val root = handleFlowFailure(error, "chatMessages")
                            emit(UiState.Error(root.message ?: "Unable to load live chat."))
                        }
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val djDisplayName: String
        get() = userProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: initialUserDisplayName.ifBlank { if (isHost.value) "Songmonkeytz DJ" else "Listener" }

    private var lastSyncedListenerUrl: String = ""

    init {
        viewModelScope.launch {
            resolveRoleAndStation()
        }
        playerController.setOnTrackEndedListener {
            if (_sessionMode.value == SessionMode.HOST) {
                playNextTrack()
            }
        }
        // Track session peak listener count strictly from real Firestore heartbeats (host only)
        viewModelScope.launch {
            activeListenerCount.collect { count ->
                if (_sessionMode.value == SessionMode.HOST && count > _peakListenerCount.value) {
                    _peakListenerCount.value = count
                }
            }
        }
        // Refresh clock ticker so stale listener heartbeats expire cleanly without new snapshots
        viewModelScope.launch {
            while (isActive) {
                _nowMs.value = System.currentTimeMillis()
                delay(CLOCK_TICK_MILLIS)
            }
        }
        // Keep listener audio stream synced with the host's live HTTPS stream URL when tuned in
        viewModelScope.launch {
            combine(activeStation, _listenerTunedIn, _sessionMode) { station, tunedIn, mode ->
                Triple(station, tunedIn, mode)
            }.collect { (station, tunedIn, mode) ->
                if (mode != SessionMode.LISTENER) return@collect
                if (!tunedIn || station == null || !station.onAir) {
                    if (lastSyncedListenerUrl.isNotEmpty() || playerController.state.value.isPlaying) {
                        lastSyncedListenerUrl = ""
                        playerController.stop()
                    }
                    return@collect
                }
                val streamUrl = station.nowPlayingAudioUrl.trim()
                if (!streamUrl.startsWith("https://")) {
                    if (lastSyncedListenerUrl.isNotEmpty()) {
                        lastSyncedListenerUrl = ""
                        playerController.stop()
                    }
                    return@collect
                }
                val syncKey = "${station.nowPlayingTrackId}|$streamUrl"
                if (syncKey != lastSyncedListenerUrl) {
                    lastSyncedListenerUrl = syncKey
                    playerController.playHttpsUrl(
                        trackId = station.nowPlayingTrackId.ifBlank { station.id },
                        title = station.nowPlayingTitle.ifBlank { station.name },
                        artist = station.nowPlayingArtist.ifBlank { station.hostName.ifBlank { "Songmonkeytz" } },
                        url = streamUrl,
                        sourceLabel = "Live Stream"
                    )
                }
            }
        }
        // Immediate presence push whenever foreground state or station ON AIR changes
        viewModelScope.launch {
            combine(
                activeStation,
                _isAppForeground,
                userProfile.map { it?.displayName.orEmpty() }.distinctUntilChanged()
            ) { station, inForeground, profileName ->
                Triple(station, inForeground, profileName)
            }.distinctUntilChanged { old, new ->
                old.first?.id == new.first?.id &&
                    old.first?.onAir == new.first?.onAir &&
                    old.second == new.second &&
                    old.third == new.third
            }.collect { (station, inForeground, profileName) ->
                if (station != null) {
                    syncPresence(station, inForeground, profileName)
                }
            }
        }
        // Periodic 30-second heartbeat while actively tuned in & ON AIR
        viewModelScope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MILLIS)
                val station = activeStation.value
                if (station != null && _isAppForeground.value && station.onAir) {
                    repository.upsertListenerPresence(
                        station = station,
                        displayName = djDisplayName,
                        listening = true
                    )
                }
            }
        }
    }

    private suspend fun resolveRoleAndStation() {
        _sessionMode.value = SessionMode.RESOLVING
        _roleError.value = null

        val ownedResult = repository.fetchOwnedStationResult(defaultHostStationId)
        if (ownedResult.isFailure) {
            _roleError.value = ownedResult.exceptionOrNull()?.message
                ?: "Unable to connect to Songmonkeytz Radio Station."
            _sessionMode.value = SessionMode.ERROR
            return
        }
        val owned = ownedResult.getOrNull()
        if (owned != null) {
            _resolvedStationId.value = owned.id
            _sessionMode.value = SessionMode.HOST
            refreshStorageStats()
            repository.upsertUserProfile(
                displayName = initialUserDisplayName.ifBlank { owned.hostName },
                activeStationId = owned.id
            )
            return
        }

        val publicResult = repository.fetchFirstPublicStationResult()
        if (publicResult.isFailure) {
            _roleError.value = publicResult.exceptionOrNull()?.message
                ?: "Unable to find Songmonkeytz Radio Station."
            _sessionMode.value = SessionMode.ERROR
            return
        }
        val publicStation = publicResult.getOrNull()
        if (publicStation != null) {
            _resolvedStationId.value = publicStation.id
            _sessionMode.value = SessionMode.LISTENER
            repository.upsertUserProfile(
                displayName = initialUserDisplayName.ifBlank { "Listener" },
                activeStationId = publicStation.id
            )
            return
        }

        // First-ever station setup when neither an owned nor public station exists yet
        val createResult = repository.ensureSongmonkeytzStation(initialUserDisplayName)
        createResult.onSuccess { createdId ->
            _resolvedStationId.value = createdId
            _sessionMode.value = SessionMode.HOST
            refreshStorageStats()
        }.onFailure { err ->
            _roleError.value = err.message ?: "Could not initialize Songmonkeytz Radio Station."
            _sessionMode.value = SessionMode.ERROR
            _messages.tryEmit(err.message ?: "Could not initialize Songmonkeytz Radio Station.")
        }
    }

    private suspend fun syncPresence(station: Station, inForeground: Boolean, profileName: String) {
        val label = profileName.ifBlank { initialUserDisplayName }.ifBlank { "Songmonkeytz DJ" }
        val shouldListen = inForeground && station.onAir
        repository.upsertListenerPresence(
            station = station,
            displayName = label,
            listening = shouldListen
        )
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        _isAppForeground.value = inForeground
        if (inForeground) {
            _nowMs.value = System.currentTimeMillis()
        }
    }

    fun retryConnect() {
        _retryTrigger.value += 1
        viewModelScope.launch {
            resolveRoleAndStation()
        }
    }

    fun toggleListenerLivePlayback() {
        if (_sessionMode.value != SessionMode.LISTENER) return
        val station = activeStation.value ?: return
        if (_listenerTunedIn.value) {
            _listenerTunedIn.value = false
            lastSyncedListenerUrl = ""
            playerController.stop()
            return
        }
        if (!station.onAir) {
            _messages.tryEmit("Songmonkeytz Radio Station is currently off air.")
            return
        }
        val streamUrl = station.nowPlayingAudioUrl.trim()
        if (!streamUrl.startsWith("https://")) {
            _messages.tryEmit("The host is playing a local phone file. Audio plays here when an HTTPS MP3 stream link is aired.")
            return
        }
        _listenerTunedIn.value = true
    }

    suspend fun inspectPhoneFile(uri: Uri): ImportedAudioInfo =
        localAudioStore.inspectSelectedFile(uri)

    fun refreshStorageStats() {
        viewModelScope.launch {
            val (count, bytes) = localAudioStore.getStorageStats()
            _storedMp3Count.value = count
            _storedMp3Bytes.value = bytes
        }
    }

    fun updateStationSettings(
        tagline: String,
        genre: String,
        frequency: String,
        hostName: String,
        visibility: StationVisibility,
        onSaved: () -> Unit = {}
    ) {
        if (_sessionMode.value != SessionMode.HOST) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateStationSettings(
                stationId = stationId,
                tagline = tagline,
                genre = genre,
                frequency = frequency,
                hostName = hostName,
                visibility = visibility
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Songmonkeytz Radio Station settings saved.")
                onSaved()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not save booth settings.")
            }
        }
    }

    fun updateApkDownloadUrl(apkDownloadUrl: String, onSaved: () -> Unit = {}) {
        if (_sessionMode.value != SessionMode.HOST) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateApkDownloadUrl(stationId, apkDownloadUrl)
            _isBusy.value = false
            result.onSuccess {
                val msg = if (apkDownloadUrl.trim().isEmpty()) {
                    "APK download link cleared."
                } else {
                    "APK download link saved."
                }
                _messages.tryEmit(msg)
                onSaved()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not save APK download link.")
            }
        }
    }

    fun toggleOnAir() {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val target = !station.onAir
        viewModelScope.launch {
            val result = repository.setStationOnAir(station.id, target)
            result.onSuccess {
                if (!target) {
                    playerController.stop()
                    repository.upsertListenerPresence(station, djDisplayName, listening = false)
                    _messages.tryEmit("Songmonkeytz Radio Station is now OFF AIR.")
                } else {
                    if (_isAppForeground.value) {
                        repository.upsertListenerPresence(station, djDisplayName, listening = true)
                    }
                    _messages.tryEmit("Songmonkeytz Radio Station is ON AIR.")
                }
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not toggle broadcast state.")
            }
        }
    }

    fun addOrAirTrack(
        title: String,
        artist: String,
        genre: String,
        audioUrl: String,
        localUri: Uri?,
        durationSec: Long,
        dedicationNote: String,
        coverTheme: CoverTheme,
        airImmediately: Boolean,
        onComplete: () -> Unit = {}
    ) {
        if (_sessionMode.value != SessionMode.HOST) return
        viewModelScope.launch {
            _isBusy.value = true
            val station = activeStation.value ?: run {
                repository.ensureSongmonkeytzStation(djDisplayName)
                repository.fetchOwnedStation(stationId)
            }
            if (station == null) {
                _isBusy.value = false
                _messages.tryEmit("Station is still connecting. Please try again in a moment.")
                return@launch
            }

            val currentTracks = (tracksState.value as? UiState.Success)?.data.orEmpty()
            val nextSortOrder = ((currentTracks.maxOfOrNull { it.sortOrder } ?: 0L) + 10L)
                .coerceIn(0L, 1_000_000L)
            val trackId = repository.allocateTrackId(station.id)
            val isLocal = localUri != null

            val copiedFile = if (localUri != null) {
                val copyResult = localAudioStore.copyAsBroadcastMp3(trackId, localUri)
                if (copyResult.isFailure) {
                    _isBusy.value = false
                    _messages.tryEmit(
                        copyResult.exceptionOrNull()?.message
                            ?: "Could not import the selected file as MP3 audio."
                    )
                    return@launch
                }
                refreshStorageStats()
                copyResult.getOrNull()
            } else {
                null
            }

            val previousOnAirIds = existingOnAirIds(station, currentTracks)
            val result = repository.addTrackWithId(
                station = station,
                trackId = trackId,
                title = title,
                artist = artist,
                genre = genre,
                audioUrl = audioUrl,
                localSource = isLocal,
                dedicationNote = dedicationNote,
                coverTheme = coverTheme,
                sortOrder = nextSortOrder,
                airImmediately = airImmediately,
                previousOnAirTrackIds = previousOnAirIds,
                durationSec = durationSec
            )
            _isBusy.value = false

            result.onSuccess {
                if (airImmediately) {
                    if (copiedFile != null) {
                        playerController.playLocalFile(
                            trackId = trackId,
                            title = title.trim(),
                            artist = artist.trim().ifBlank { "Songmonkeytz" },
                            file = copiedFile,
                            sourceLabel = "Phone MP3"
                        )
                    } else if (audioUrl.trim().startsWith("https://")) {
                        playerController.playHttpsUrl(
                            trackId = trackId,
                            title = title.trim(),
                            artist = artist.trim().ifBlank { "Songmonkeytz" },
                            url = audioUrl.trim(),
                            sourceLabel = "Internet MP3 Stream"
                        )
                    }
                    _messages.tryEmit("Now airing \"${title.trim()}\" on Songmonkeytz Radio Station.")
                } else {
                    _messages.tryEmit("Queued \"${title.trim()}\" as MP3.")
                }
                onComplete()
            }.onFailure { err ->
                if (copiedFile != null) {
                    localAudioStore.removeTrackFile(trackId)
                    refreshStorageStats()
                }
                _messages.tryEmit(err.message ?: "Could not add track.")
            }
        }
    }

    fun airTrackNow(track: StationTrack) {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val currentTracks = (tracksState.value as? UiState.Success)?.data.orEmpty()
        val previousOnAirIds = existingOnAirIds(station, currentTracks)
        viewModelScope.launch {
            val result = repository.airTrack(station.id, track, previousOnAirIds)
            result.onSuccess {
                playTrackAudio(track)
                _messages.tryEmit("Now airing \"${track.title}\".")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not air track.")
            }
        }
    }

    fun playActiveStationAudio() {
        if (_sessionMode.value != SessionMode.HOST) {
            toggleListenerLivePlayback()
            return
        }
        val station = activeStation.value ?: return
        val playback = playerController.state.value
        val activeId = station.nowPlayingTrackId

        if (playback.activeTrackId.isNotBlank() &&
            playback.activeTrackId == (activeId.ifBlank { station.id }) &&
            playback.errorMessage == null &&
            (playback.isPlaying || playback.durationMs > 0L || playback.isLiveStream)
        ) {
            playerController.togglePlayPause()
            return
        }

        if (activeId.isNotBlank()) {
            val localFile = localAudioStore.getLocalFile(activeId)
            if (localFile != null) {
                playerController.playLocalFile(
                    trackId = activeId,
                    title = station.nowPlayingTitle,
                    artist = station.nowPlayingArtist,
                    file = localFile,
                    sourceLabel = "Phone MP3"
                )
                return
            }
            val localUri = localAudioStore.getPlayableUri(activeId)
            if (localUri != null) {
                playerController.playLocalUri(
                    trackId = activeId,
                    title = station.nowPlayingTitle,
                    artist = station.nowPlayingArtist,
                    uri = localUri,
                    sourceLabel = "Phone MP3"
                )
                return
            }
        }

        if (station.nowPlayingAudioUrl.startsWith("https://")) {
            playerController.playHttpsUrl(
                trackId = activeId.ifBlank { station.id },
                title = station.nowPlayingTitle.ifBlank { station.name },
                artist = station.nowPlayingArtist.ifBlank { "Songmonkeytz" },
                url = station.nowPlayingAudioUrl,
                sourceLabel = "Internet MP3 Stream"
            )
            return
        }

        val tracks = (tracksState.value as? UiState.Success)?.data.orEmpty()
        val firstQueued = tracks.firstOrNull { it.parsedQueueStatus == QueueStatus.QUEUED }
        if (firstQueued != null) {
            airTrackNow(firstQueued)
        } else {
            _messages.tryEmit("Pick any audio/MP3 file from your phone or add an internet MP3 URL to go live.")
        }
    }

    fun playNextTrack() {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val tracks = (tracksState.value as? UiState.Success)?.data.orEmpty()
        val next = tracks.firstOrNull {
            it.parsedQueueStatus == QueueStatus.QUEUED && it.id != station.nowPlayingTrackId
        }
        if (next != null) {
            airTrackNow(next)
        } else {
            _messages.tryEmit("No more tracks queued up next.")
        }
    }

    fun playPreviousTrack() {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val tracks = (tracksState.value as? UiState.Success)?.data.orEmpty()
        val played = tracks.lastOrNull {
            it.parsedQueueStatus == QueueStatus.PLAYED && it.id != station.nowPlayingTrackId
        }
        if (played != null) {
            airTrackNow(played)
        } else {
            playerController.seekTo(0L)
        }
    }

    fun moveTrackUp(track: StationTrack) {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val queued = (tracksState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.parsedQueueStatus == QueueStatus.QUEUED }
            .toMutableList()
        val index = queued.indexOfFirst { it.id == track.id }
        if (index <= 0) return
        val moved = queued.removeAt(index)
        queued.add(index - 1, moved)
        viewModelScope.launch {
            repository.reorderQueuedTracks(station.id, queued)
                .onFailure { _messages.tryEmit("Could not reorder queue.") }
        }
    }

    fun removeTrack(track: StationTrack) {
        if (_sessionMode.value != SessionMode.HOST) return
        val station = activeStation.value ?: return
        val isNowPlaying = station.nowPlayingTrackId == track.id
        viewModelScope.launch {
            repository.deleteTrack(
                stationId = station.id,
                trackId = track.id,
                clearNowPlaying = isNowPlaying
            ).onSuccess {
                if (isNowPlaying || playbackState.value.activeTrackId == track.id) {
                    playerController.stop()
                }
                localAudioStore.removeTrackFile(track.id)
                refreshStorageStats()
                _messages.tryEmit("Removed \"${track.title}\".")
            }.onFailure { _messages.tryEmit(it.message ?: "Could not delete track.") }
        }
    }

    fun seekTo(positionMs: Long) {
        if (_sessionMode.value != SessionMode.HOST) return
        playerController.seekTo(positionMs)
    }

    fun setVolume(volume: Float) = playerController.setVolume(volume)

    fun clearPlaybackError() = playerController.clearError()

    fun sendChatMessage(messageText: String, onSent: () -> Unit = {}) {
        val clean = messageText.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _isSendingChat.value = true
            val station = activeStation.value
            if (station == null) {
                _isSendingChat.value = false
                _messages.tryEmit("Station is still connecting. Please try again.")
                return@launch
            }
            val result = repository.sendChatMessage(
                station = station,
                senderName = djDisplayName,
                messageText = clean
            )
            _isSendingChat.value = false
            result.onSuccess {
                onSent()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not send chat message.")
            }
        }
    }

    fun deleteChatMessage(message: ChatMessage) {
        val station = activeStation.value ?: return
        viewModelScope.launch {
            repository.deleteChatMessage(station.id, message.id)
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Could not remove chat message.")
                }
        }
    }

    suspend fun prepareForSignOut() {
        withContext(NonCancellable) {
            playerController.stop()
            repository.clearListenerPresence(stationId)
        }
    }

    /**
     * Returns only track IDs that currently exist in the loaded queue so batch.update
     * can never fail with NOT_FOUND if a previously airing track was already deleted.
     */
    private fun existingOnAirIds(station: Station, currentTracks: List<StationTrack>): List<String> {
        val existingIds = currentTracks.mapTo(mutableSetOf()) { it.id }
        val candidates = mutableSetOf<String>()
        if (station.nowPlayingTrackId in existingIds) {
            candidates.add(station.nowPlayingTrackId)
        }
        currentTracks.forEach { track ->
            if (track.parsedQueueStatus == QueueStatus.ON_AIR) {
                candidates.add(track.id)
            }
        }
        return candidates.toList()
    }

    private fun playTrackAudio(track: StationTrack) {
        val localFile = localAudioStore.getLocalFile(track.id)
        if (localFile != null) {
            playerController.playLocalFile(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                file = localFile,
                sourceLabel = "Phone MP3"
            )
            return
        }
        val localUri = localAudioStore.getPlayableUri(track.id)
        when {
            localUri != null -> playerController.playLocalUri(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                uri = localUri,
                sourceLabel = "Phone MP3"
            )
            track.audioUrl.startsWith("https://") -> playerController.playHttpsUrl(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                url = track.audioUrl,
                sourceLabel = "Internet MP3 Stream"
            )
            else -> _messages.tryEmit("No playable MP3 file found for \"${track.title}\".")
        }
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull() ?: error

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fsErr == null && error is CancellationException
    }

    private fun handleFlowFailure(error: Throwable, label: String): Throwable {
        if (isPureCancellation(error)) throw error
        val root = unwrapFirestoreError(error)
        Log.w(TAG, "Error observing $label", root)
        return root
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }

    private companion object {
        const val TAG = "SongmonkeytzVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val HEARTBEAT_INTERVAL_MILLIS = 30_000L
        const val CLOCK_TICK_MILLIS = 15_000L
    }
}
