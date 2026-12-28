package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
    val activeTrackId: String = "",
    val activeTitle: String = "",
    val activeArtist: String = "",
    val activeSourceLabel: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLiveStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val errorMessage: String? = null
)

class RadioPlayerController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var onTrackEndedCallback: (() -> Unit)? = null
    private var isCompleted: Boolean = false

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun setOnTrackEndedListener(listener: () -> Unit) {
        onTrackEndedCallback = listener
    }

    fun playHttpsUrl(
        trackId: String,
        title: String,
        artist: String,
        url: String,
        sourceLabel: String = "Cloud Stream"
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://")) {
            _state.update {
                it.copy(
                    activeTrackId = trackId,
                    activeTitle = title,
                    activeArtist = artist,
                    activeSourceLabel = sourceLabel,
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Only HTTPS audio links can be streamed."
                )
            }
            return
        }
        prepareAndPlay(
            trackId = trackId,
            title = title,
            artist = artist,
            sourceLabel = sourceLabel
        ) { player ->
            player.setDataSource(cleanUrl)
        }
    }

    fun playLocalFile(
        trackId: String,
        title: String,
        artist: String,
        file: java.io.File,
        sourceLabel: String = "Phone MP3"
    ) {
        prepareAndPlay(
            trackId = trackId,
            title = title,
            artist = artist,
            sourceLabel = sourceLabel
        ) { player ->
            java.io.FileInputStream(file).use { fis ->
                player.setDataSource(fis.fd)
            }
        }
    }

    fun playLocalUri(
        trackId: String,
        title: String,
        artist: String,
        uri: Uri,
        sourceLabel: String = "Phone MP3"
    ) {
        prepareAndPlay(
            trackId = trackId,
            title = title,
            artist = artist,
            sourceLabel = sourceLabel
        ) { player ->
            player.setDataSource(appContext, uri)
        }
    }

    private fun prepareAndPlay(
        trackId: String,
        title: String,
        artist: String,
        sourceLabel: String,
        configureSource: (MediaPlayer) -> Unit
    ) {
        stopPlayerInternal()
        isCompleted = false
        _state.update {
            it.copy(
                activeTrackId = trackId,
                activeTitle = title,
                activeArtist = artist,
                activeSourceLabel = sourceLabel,
                isPlaying = false,
                isBuffering = true,
                isLiveStream = false,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
        }

        val player = MediaPlayer()
        mediaPlayer = player

        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            val vol = _state.value.volume
            player.setVolume(vol, vol)

            configureSource(player)

            player.setOnPreparedListener { mp ->
                if (mediaPlayer !== mp) return@setOnPreparedListener
                val rawDuration = runCatching { mp.duration }.getOrDefault(0).takeIf { it > 0 }?.toLong() ?: 0L
                val isLive = rawDuration == 0L
                isCompleted = false
                try {
                    mp.start()
                    _state.update {
                        it.copy(
                            isPlaying = true,
                            isBuffering = false,
                            isLiveStream = isLive,
                            durationMs = rawDuration,
                            errorMessage = null
                        )
                    }
                    startProgressLoop()
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Failed to start prepared MediaPlayer", e)
                    stopPlayerInternal()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = "Could not start playback. Please tap play again."
                        )
                    }
                }
            }

            player.setOnCompletionListener { mp ->
                if (mediaPlayer !== mp) return@setOnCompletionListener
                stopProgressLoop()
                isCompleted = true
                _state.update {
                    it.copy(
                        isPlaying = false,
                        positionMs = it.durationMs
                    )
                }
                onTrackEndedCallback?.invoke()
            }

            player.setOnInfoListener { mp, what, _ ->
                if (mediaPlayer !== mp) return@setOnInfoListener false
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        _state.update { it.copy(isBuffering = true) }
                        true
                    }
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        _state.update { it.copy(isBuffering = false) }
                        true
                    }
                    else -> false
                }
            }

            player.setOnErrorListener { mp, what, extra ->
                if (mediaPlayer !== mp) return@setOnErrorListener true
                Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                stopPlayerInternal()
                isCompleted = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = 0L,
                        durationMs = 0L,
                        errorMessage = "Could not play this file as MP3 audio. Choose a playable audio file (MP3, M4A, AAC, WAV, OGG) or a direct HTTPS MP3 stream."
                    )
                }
                true
            }

            player.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to prepare audio source", e)
            stopPlayerInternal()
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = e.localizedMessage ?: "Failed to load audio source."
                )
            }
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        try {
            if (_state.value.isBuffering) return
            if (player.isPlaying) {
                player.pause()
                stopProgressLoop()
                _state.update { it.copy(isPlaying = false) }
            } else {
                if (isCompleted && !_state.value.isLiveStream) {
                    player.seekTo(0)
                    isCompleted = false
                }
                player.start()
                _state.update {
                    it.copy(
                        isPlaying = true,
                        positionMs = if (it.positionMs >= it.durationMs && it.durationMs > 0L) 0L else it.positionMs,
                        errorMessage = null
                    )
                }
                startProgressLoop()
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Toggle play/pause failed", e)
            stopPlayerInternal()
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Playback was interrupted. Tap play to restart."
                )
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        if (_state.value.isLiveStream || _state.value.durationMs <= 0L) return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs)
        try {
            player.seekTo(clamped.toInt())
            isCompleted = false
            _state.update { it.copy(positionMs = clamped) }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Seek failed", e)
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        try {
            mediaPlayer?.setVolume(clamped, clamped)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Volume change failed", e)
        }
    }

    fun stop() {
        stopPlayerInternal()
        isCompleted = false
        _state.update {
            it.copy(
                activeTrackId = "",
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                isLiveStream = false,
                errorMessage = null
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        stopPlayerInternal()
        scope.cancel()
    }

    private fun startProgressLoop() {
        stopProgressLoop()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null) {
                    try {
                        if (player.isPlaying) {
                            val pos = player.currentPosition.coerceAtLeast(0).toLong()
                            val dur = player.duration.takeIf { it > 0 }?.toLong() ?: _state.value.durationMs
                            _state.update {
                                it.copy(
                                    positionMs = pos,
                                    durationMs = dur,
                                    isLiveStream = dur == 0L
                                )
                            }
                        }
                    } catch (_: IllegalStateException) {
                        break
                    }
                }
                delay(350L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun stopPlayerInternal() {
        stopProgressLoop()
        val old = mediaPlayer
        mediaPlayer = null
        if (old != null) {
            runCatching { old.setOnPreparedListener(null) }
            runCatching { old.setOnCompletionListener(null) }
            runCatching { old.setOnInfoListener(null) }
            runCatching { old.setOnErrorListener(null) }
            runCatching { old.reset() }
            runCatching { old.release() }
        }
    }

    private companion object {
        const val TAG = "RadioPlayer"
    }
}
