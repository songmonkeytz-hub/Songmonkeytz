package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackState
import com.example.data.CoverTheme
import com.example.data.QueueStatus
import com.example.data.RadioRepository
import com.example.data.Station
import com.example.data.StationTrack
import com.example.data.UiState
import com.example.ui.components.CoverArtwork
import com.example.ui.components.ListenerCountPill
import com.example.ui.components.OnAirBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.VuMeterBars
import com.example.ui.components.formatMillis
import com.example.ui.theme.OnAirVermilion
import com.example.ui.theme.SignalMint
import com.example.ui.theme.VuAmber

@Composable
fun OnAirScreen(
    station: Station?,
    tracksState: UiState<List<StationTrack>>,
    playback: PlaybackState,
    activeListenerCount: Int,
    stationError: String?,
    isHost: Boolean,
    listenerTunedIn: Boolean,
    onToggleOnAir: () -> Unit,
    onPlayPause: () -> Unit,
    onToggleListenerListen: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenAirSongSheet: () -> Unit,
    onOpenQueueTab: () -> Unit,
    onOpenListenersSheet: () -> Unit,
    onRetryConnect: () -> Unit,
    onAirTrack: (StationTrack) -> Unit,
    onClearPlaybackError: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tracks = (tracksState as? UiState.Success)?.data.orEmpty()
    val allQueued = remember(tracks) {
        tracks.filter { it.parsedQueueStatus == QueueStatus.QUEUED }
    }
    val upNext = remember(allQueued) { allQueued.take(4) }

    val stationName = station?.name?.ifBlank { RadioRepository.SONGMONKEYTZ_STATION_NAME }
        ?: RadioRepository.SONGMONKEYTZ_STATION_NAME
    val frequency = station?.frequency?.ifBlank { "NET MP3" } ?: "NET MP3"
    val isOnAir = station?.onAir ?: true

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to OnAirVermilion.copy(alpha = 0.16f),
                        0.28f to MaterialTheme.colorScheme.surfaceContainerLow,
                        1.0f to MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Dedicated Songmonkeytz Radio Station Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = frequency,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        StatusPill(
                            label = if (isHost) "MY MUSIC ONLY" else "LISTENER",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stationName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "MUSIC VIBES ONLY • RAP • DRILL • AFROBEATS",
                        style = MaterialTheme.typography.labelSmall,
                        color = VuAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isHost) {
                        OnAirBadge(
                            isOnAir = isOnAir,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("on_air_toggle_badge"),
                            onClick = onToggleOnAir
                        )
                        ListenerCountPill(
                            count = activeListenerCount,
                            onClick = onOpenListenersSheet
                        )
                    } else {
                        OnAirBadge(
                            isOnAir = isOnAir,
                            modifier = Modifier.testTag("listener_on_air_status"),
                            onClick = null
                        )
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("listener_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (!stationError.isNullOrBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onRetryConnect) {
                            Text("Retry")
                        }
                    }
                }
            }
        }

        // Live Broadcast Turntable Console Card
        item {
            TurntableConsoleCard(
                station = station,
                playback = playback,
                isHost = isHost,
                listenerTunedIn = listenerTunedIn,
                onPlayPause = onPlayPause,
                onToggleListenerListen = onToggleListenerListen,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeek = onSeek,
                onVolumeChange = onVolumeChange,
                onOpenAirSongSheet = onOpenAirSongSheet,
                onClearPlaybackError = onClearPlaybackError,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }

        // Primary Broadcast Action Row (Host only — completely hidden from listeners)
        if (isHost) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onOpenAirSongSheet,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("air_my_song_button"),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_air_my_song),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenQueueTab,
                        modifier = Modifier
                            .weight(0.75f)
                            .height(54.dp)
                            .testTag("open_queue_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allQueued.isNotEmpty()) "${allQueued.size} Next" else "Queue",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Host Note Banner
        val activeNote = station?.nowPlayingNote.orEmpty()
        if (activeNote.isNotBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .border(1.dp, VuAmber.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatQuote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "BROADCAST NOTE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = activeNote,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Up Next Preview (Host only — listeners never see queue controls)
        if (isHost) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Up Next on Air",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${allQueued.size} queued",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (upNext.isEmpty()) {
                item {
                    Surface(
                        onClick = onOpenAirSongSheet,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Tap \"Air MP3 / File\" to pick any song from your phone and queue it on Songmonkeytz Radio Station.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(upNext, key = { it.id }) { track ->
                    Surface(
                        onClick = { onAirTrack(track) },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .testTag("up_next_item_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CoverArtwork(theme = track.parsedCoverTheme, size = 48.dp, cornerRadius = 10.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(track.artist)
                                        if (track.durationSec > 0L) {
                                            append(" • ")
                                            append(formatMillis(track.durationSec * 1000L))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                label = if (track.localSource) "PHONE MP3" else "NET MP3",
                                containerColor = if (track.localSource) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                contentColor = if (track.localSource) VuAmber else SignalMint
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TurntableConsoleCard(
    station: Station?,
    playback: PlaybackState,
    isHost: Boolean,
    listenerTunedIn: Boolean,
    onPlayPause: () -> Unit,
    onToggleListenerListen: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenAirSongSheet: () -> Unit,
    onClearPlaybackError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTrack = !station?.nowPlayingTitle.isNullOrBlank()
    val hasHttpsStream = station?.nowPlayingAudioUrl?.trim()?.startsWith("https://") == true
    val isOnAir = station?.onAir ?: true
    val vinylSpinning = if (isHost) playback.isPlaying else (isOnAir && (playback.isPlaying || listenerTunedIn))
    val infinite = rememberInfiniteTransition(label = "vinyl_spin")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "disc_rotation"
    )
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier.border(
            1.dp,
            if (isOnAir && playback.isPlaying) OnAirVermilion.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outlineVariant,
            MaterialTheme.shapes.extraLarge
        ),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center
            ) {
                // Crimson speaker-ring outer glow inspired by the Songmonkeytz artwork
                Box(
                    modifier = Modifier
                        .size(194.dp)
                        .clip(CircleShape)
                        .border(
                            width = 3.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    OnAirVermilion,
                                    VuAmber,
                                    OnAirVermilion.copy(alpha = 0.45f),
                                    OnAirVermilion
                                )
                            ),
                            shape = CircleShape
                        )
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(176.dp)
                            .rotate(if (vinylSpinning) spinAngle else 0f)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        Color(0xFF1E1E26),
                                        Color(0xFF09090D),
                                        Color(0xFF1B1418),
                                        Color(0xFF050508)
                                    )
                                )
                            )
                            .border(1.5.dp, OnAirVermilion.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CoverArtwork(
                            theme = if (hasTrack) station?.parsedCoverTheme ?: CoverTheme.AMBER else CoverTheme.AMBER,
                            size = 128.dp,
                            cornerRadius = 64.dp
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .border(2.dp, VuAmber, CircleShape)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            VuMeterBars(
                active = playback.isPlaying && !playback.isBuffering,
                barCount = 24,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = when {
                    hasTrack -> station?.nowPlayingTitle.orEmpty()
                    isHost -> "Ready to Air Your Music"
                    else -> "Waiting for Live Broadcast"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    hasTrack -> station?.nowPlayingArtist.orEmpty().ifBlank { "Songmonkeytz" }
                    isHost -> "Pick any file from your phone or paste an internet MP3 URL"
                    else -> "Hosted by ${station?.hostName.orEmpty().ifBlank { "Songmonkeytz DJ" }}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (playback.activeSourceLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusPill(
                    label = playback.activeSourceLabel.uppercase(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.secondary
                )
            }

            if (!isHost && isOnAir && hasTrack && !hasHttpsStream) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "The host is playing a file stored on their phone. Live audio plays here when the host airs an HTTPS MP3 stream link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            if (!playback.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    onClick = onClearPlaybackError,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = playback.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isHost) {
                val sliderProgress = if (playback.durationMs > 0L) {
                    (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Slider(
                    value = if (isDraggingSeek) dragFraction else sliderProgress,
                    onValueChange = {
                        isDraggingSeek = true
                        dragFraction = it
                    },
                    onValueChangeFinished = {
                        isDraggingSeek = false
                        if (playback.durationMs > 0L) {
                            onSeek((dragFraction * playback.durationMs).toLong())
                        }
                    },
                    enabled = playback.durationMs > 0L && !playback.isLiveStream,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playback_seek_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillis(playback.positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = when {
                            playback.isBuffering -> "BUFFERING..."
                            playback.isLiveStream && playback.isPlaying -> "LIVE MP3 STREAM"
                            else -> formatMillis(playback.durationMs)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (playback.isLiveStream && playback.isPlaying) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier.testTag("previous_track_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous_track),
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    FilledIconButton(
                        onClick = {
                            if (!hasTrack) onOpenAirSongSheet() else onPlayPause()
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("play_pause_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (playback.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.testTag("next_track_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.cd_next_track),
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                // Listener-only mode: single clean Listen Live / Stop Audio button (no skip/seek/broadcast controls)
                Button(
                    onClick = onToggleListenerListen,
                    enabled = (isOnAir && hasHttpsStream) || listenerTunedIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("listener_listen_live_button"),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (listenerTunedIn) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                        contentColor = if (listenerTunedIn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (playback.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (listenerTunedIn) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            playback.isBuffering -> "Connecting..."
                            listenerTunedIn -> stringResource(R.string.action_stop_audio)
                            !isOnAir -> "Station Off Air"
                            !hasHttpsStream -> "No Live Stream Audio"
                            else -> stringResource(R.string.action_listen_live)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.cd_volume),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Slider(
                    value = playback.volume,
                    onValueChange = onVolumeChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.secondary,
                        activeTrackColor = MaterialTheme.colorScheme.secondary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )
                Text(
                    text = "${(playback.volume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
