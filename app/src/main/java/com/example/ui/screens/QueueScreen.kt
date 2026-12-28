package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.QueueStatus
import com.example.data.Station
import com.example.data.StationTrack
import com.example.data.UiState
import com.example.ui.components.CoverArtwork
import com.example.ui.components.EmptyStudioCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatMillis
import com.example.ui.theme.OnAirVermilion
import com.example.ui.theme.SignalMint
import com.example.ui.theme.VuAmber

@Composable
fun QueueScreen(
    station: Station?,
    tracksState: UiState<List<StationTrack>>,
    onAirTrack: (StationTrack) -> Unit,
    onMoveTrackUp: (StationTrack) -> Unit,
    onDeleteTrack: (StationTrack) -> Unit,
    onOpenAddTrackSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableIntStateOf(0) }
    val filters = listOf("Up Next", "All Songs", "Played")
    val allTracks = (tracksState as? UiState.Success)?.data.orEmpty()

    val filteredTracks = when (selectedFilter) {
        0 -> allTracks.filter { it.parsedQueueStatus == QueueStatus.QUEUED || it.parsedQueueStatus == QueueStatus.ON_AIR }
        1 -> allTracks
        else -> allTracks.filter { it.parsedQueueStatus == QueueStatus.PLAYED }
    }
    val queuedIds = remember(allTracks) {
        allTracks.filter { it.parsedQueueStatus == QueueStatus.QUEUED }.map { it.id }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Text(
                    text = "Music Queue",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Songmonkeytz Radio Station • ${allTracks.size} tracks loaded",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEachIndexed { index, label ->
                    FilterChip(
                        selected = selectedFilter == index,
                        onClick = { selectedFilter = index },
                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("queue_filter_$index")
                    )
                }
            }
        }

        if (tracksState is UiState.Error) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Text(
                        text = tracksState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        if (filteredTracks.isEmpty()) {
            item {
                EmptyStudioCard(
                    title = when (selectedFilter) {
                        0 -> "No Songs Queued"
                        1 -> "Your Library Is Empty"
                        else -> "No Played History Yet"
                    },
                    subtitle = "Choose any file from your phone to air as MP3, or paste an HTTPS internet MP3 stream link.",
                    primaryLabel = "Choose File / Air MP3",
                    primaryIcon = Icons.Rounded.AudioFile,
                    onPrimaryClick = onOpenAddTrackSheet,
                    showArtwork = selectedFilter != 2,
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }
        } else {
            itemsIndexed(filteredTracks, key = { _, t -> t.id }) { _, track ->
                val activeId = station?.nowPlayingTrackId.orEmpty()
                val isCurrentlyOnAir = if (activeId.isNotBlank()) {
                    track.id == activeId
                } else {
                    track.parsedQueueStatus == QueueStatus.ON_AIR
                }
                val queuedIndex = queuedIds.indexOf(track.id)
                QueueTrackCard(
                    track = track,
                    isCurrentlyOnAir = isCurrentlyOnAir,
                    canMoveUp = selectedFilter == 0 && queuedIndex > 0,
                    onAir = { onAirTrack(track) },
                    onMoveUp = { onMoveTrackUp(track) },
                    onDelete = { onDeleteTrack(track) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                )
            }
        }
    }
}

@Composable
private fun QueueTrackCard(
    track: StationTrack,
    isCurrentlyOnAir: Boolean,
    canMoveUp: Boolean,
    onAir: () -> Unit,
    onMoveUp: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = if (isCurrentlyOnAir) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CoverArtwork(theme = track.parsedCoverTheme, size = 54.dp, cornerRadius = 12.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isCurrentlyOnAir) {
                            StatusPill(
                                label = "ON AIR",
                                containerColor = OnAirVermilion,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        StatusPill(
                            label = if (track.localSource) "PHONE MP3" else "INTERNET MP3",
                            containerColor = if (track.localSource) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            contentColor = if (track.localSource) VuAmber else SignalMint
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(track.artist)
                            if (track.genre.isNotBlank()) append(" • ${track.genre}")
                            if (track.durationSec > 0L) append(" • ${formatMillis(track.durationSec * 1000L)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (track.dedicationNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "\"${track.dedicationNote}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (track.localSource) Icons.Rounded.Smartphone else Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (track.localSource) "Stored on phone (.mp3)" else "HTTPS MP3 stream",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canMoveUp) {
                        IconButton(
                            onClick = onMoveUp,
                            modifier = Modifier.testTag("move_up_${track.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Move track up",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_track_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove track",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onAir,
                        modifier = Modifier.testTag("air_track_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Air track now",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
