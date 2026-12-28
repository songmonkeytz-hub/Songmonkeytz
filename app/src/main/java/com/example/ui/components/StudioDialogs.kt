package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CoverTheme
import com.example.data.ImportedAudioInfo
import com.example.data.ListenerPresence
import com.example.data.RadioValidation
import com.example.ui.theme.OnAirVermilion
import com.example.ui.theme.VuAmber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOrAirTrackSheet(
    isBusy: Boolean,
    onInspectFile: suspend (Uri) -> ImportedAudioInfo,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        artist: String,
        genre: String,
        audioUrl: String,
        localUri: Uri?,
        durationSec: Long,
        dedicationNote: String,
        coverTheme: CoverTheme,
        airImmediately: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var sourceTab by remember { mutableIntStateOf(0) } // 0 = Any Phone File (MP3), 1 = Internet MP3 URL
    var selectedLocalUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var selectedFileMeta by remember { mutableStateOf("") }
    var isInspecting by remember { mutableStateOf(false) }

    var audioUrl by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("Songmonkeytz") }
    var genre by remember { mutableStateOf("") }
    var durationSec by remember { mutableLongStateOf(0L) }
    var note by remember { mutableStateOf("") }
    var coverTheme by remember { mutableStateOf(CoverTheme.AMBER) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // OpenDocument with "*/*" allows selecting ANY file on the phone (even files with mislabeled MIME types)
    // and storing/airing it internally as MP3 without requesting broad storage permissions.
    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedLocalUri = uri
            isInspecting = true
            errorText = null
            scope.launch {
                try {
                    val info = onInspectFile(uri)
                    selectedFileName = info.originalFileName
                    durationSec = info.durationSec
                    val sizeLabel = if (info.fileSizeBytes > 0L) {
                        String.format(Locale.US, "%.1f MB", info.fileSizeBytes / (1024.0 * 1024.0))
                    } else {
                        ""
                    }
                    val durLabel = if (info.durationSec > 0L) {
                        formatMillis(info.durationSec * 1000L)
                    } else {
                        ""
                    }
                    selectedFileMeta = listOf(info.mimeType, sizeLabel, durLabel, "Airs as .mp3")
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")

                    title = info.title
                    if (info.artist.isNotBlank()) artist = info.artist
                    if (genre.isBlank() && info.genre.isNotBlank()) genre = info.genre
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    selectedLocalUri = null
                    selectedFileName = ""
                    selectedFileMeta = ""
                    errorText = e.localizedMessage ?: "Could not read the selected file."
                } finally {
                    isInspecting = false
                }
            }
        }
    }

    fun validateAndSubmit(airNow: Boolean) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim().ifBlank { "Songmonkeytz" }
        if (cleanTitle.isEmpty()) {
            errorText = "Enter a song title."
            return
        }
        if (sourceTab == 0) {
            if (selectedLocalUri == null) {
                errorText = "Choose a file from your phone first, or switch to Internet MP3 URL."
                return
            }
            errorText = null
            onSubmit(
                cleanTitle,
                cleanArtist,
                genre,
                "",
                selectedLocalUri,
                durationSec,
                note,
                coverTheme,
                airNow
            )
        } else {
            val cleanUrl = audioUrl.trim()
            if (!cleanUrl.startsWith("https://") || !RadioValidation.isValidOptionalHttpsUrl(cleanUrl)) {
                errorText = "Enter a valid direct https:// MP3 stream URL."
                return
            }
            errorText = null
            onSubmit(cleanTitle, cleanArtist, genre, cleanUrl, null, 0L, note, coverTheme, airNow)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Air on Songmonkeytz Radio",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = sourceTab == 0,
                    onClick = { sourceTab = 0; errorText = null },
                    leadingIcon = { Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Phone File (MP3)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("source_tab_device")
                )
                FilterChip(
                    selected = sourceTab == 1,
                    onClick = { sourceTab = 1; errorText = null },
                    leadingIcon = { Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Internet MP3 URL") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("source_tab_url")
                )
            }

            if (sourceTab == 0) {
                OutlinedButton(
                    onClick = { anyFilePicker.launch(arrayOf("*/*")) },
                    enabled = !isInspecting && !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("pick_any_file_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (isInspecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reading file metadata...")
                    } else {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedFileName.isNotBlank()) selectedFileName else "Choose Any File From Phone",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (selectedFileMeta.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selectedFileMeta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Opens all phone folders so you can pick any MP3 or audio file—even if mislabeled—and copy it into your booth to air as .mp3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                OutlinedTextField(
                    value = audioUrl,
                    onValueChange = { audioUrl = it; errorText = null },
                    label = { Text("Direct HTTPS MP3 URL") },
                    placeholder = { Text("https://example.com/my-song.mp3") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_url_input")
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorText = null },
                label = { Text("Song Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("track_title_input")
            )
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it; errorText = null },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("track_artist_input")
            )
            OutlinedTextField(
                value = genre,
                onValueChange = { genre = it },
                label = { Text("Genre (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Broadcast Note (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Cover Artwork",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoverTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = coverTheme == theme,
                        onClick = { coverTheme = theme },
                        label = { Text(theme.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            if (!errorText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { validateAndSubmit(airNow = false) },
                    enabled = !isBusy && !isInspecting,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("queue_track_submit_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.QueueMusic, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Queue MP3")
                    }
                }
                Button(
                    onClick = { validateAndSubmit(airNow = true) },
                    enabled = !isBusy && !isInspecting,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("air_track_submit_button"),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Air Now")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveListenersSheet(
    listeners: List<ListenerPresence>,
    peakCount: Int,
    errorMessage: String?,
    isOnAir: Boolean,
    isPublic: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nowMs = System.currentTimeMillis()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Listeners",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isPublic) "Open to signed-in internet listeners" else "Private booth (host only)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OnAirBadge(isOnAir = isOnAir)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "${listeners.size}",
                            style = MaterialTheme.typography.displayMedium,
                            color = if (listeners.isNotEmpty()) VuAmber else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Listening Now",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "$peakCount",
                            style = MaterialTheme.typography.displayMedium,
                            color = OnAirVermilion
                        )
                        Text(
                            text = "Session Peak",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onRetry) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
            }

            if (listeners.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (isOnAir) "No active listeners yet" else "Station is OFF AIR",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isOnAir) {
                                "Active counts update live every 30 seconds from connected sessions."
                            } else {
                                "Toggle ON AIR to resume live listening tracking."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                listeners.forEach { presence ->
                    val secondsAgo = presence.lastSeenAt?.toDate()?.time?.let {
                        ((nowMs - it) / 1000L).coerceAtLeast(0L)
                    } ?: 0L
                    val seenLabel = if (secondsAgo < 10L) "Active just now" else "Active ${secondsAgo}s ago"

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (presence.hostSession) Icons.Rounded.Shield else Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = if (presence.hostSession) VuAmber else OnAirVermilion,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = presence.displayName.ifBlank { "Listener" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = seenLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = if (presence.hostSession) "HOST" else "LISTENER",
                                containerColor = if (presence.hostSession) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (presence.hostSession) VuAmber else OnAirVermilion
                            )
                        }
                    }
                }
            }
        }
    }
}
