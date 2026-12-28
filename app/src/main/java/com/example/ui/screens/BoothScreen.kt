package com.example.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RadioRepository
import com.example.data.RadioValidation
import com.example.data.Station
import com.example.data.StationVisibility
import com.example.ui.components.OnAirBadge
import com.example.ui.components.StudioAsyncImage
import com.example.ui.theme.OnAirVermilion
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.VuAmber
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BoothScreen(
    station: Station?,
    userDisplayName: String,
    activeListenerCount: Int,
    peakListenerCount: Int,
    storedMp3Count: Int,
    storedMp3Bytes: Long,
    isBusy: Boolean,
    onOpenListenersSheet: () -> Unit,
    onSaveSettings: (
        tagline: String,
        genre: String,
        frequency: String,
        hostName: String,
        visibility: StationVisibility,
        onSaved: () -> Unit
    ) -> Unit,
    onSaveApkDownloadUrl: (url: String, onSaved: () -> Unit) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hostName by remember { mutableStateOf(station?.hostName ?: userDisplayName) }
    var frequency by remember { mutableStateOf(station?.frequency ?: "NET MP3") }
    var genre by remember { mutableStateOf(station?.genre ?: "My Music") }
    var tagline by remember { mutableStateOf(station?.tagline.orEmpty()) }
    var isPublic by remember {
        mutableStateOf((station?.parsedVisibility ?: StationVisibility.PUBLIC) == StationVisibility.PUBLIC)
    }
    var apkUrlDraft by remember { mutableStateOf(station?.apkDownloadUrl.orEmpty()) }
    var apkUrlError by remember { mutableStateOf<String?>(null) }
    var isPreparingApk by remember { mutableStateOf(false) }
    var hasLocalEdits by remember { mutableStateOf(false) }
    var hasApkUrlEdits by remember { mutableStateOf(false) }

    val apkFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            apkUrlError = null
            isPreparingApk = true
            scope.launch {
                val prepared = prepareValidatedApkForShare(context, uri)
                isPreparingApk = false
                prepared.onSuccess { shareUri ->
                    shareApkFileViaWhatsApp(context, shareUri) { err -> apkUrlError = err }
                }.onFailure { err ->
                    apkUrlError = err.message ?: "Could not prepare that APK file."
                }
            }
        }
    }

    // Only hydrate fields when switching stations or before user starts editing locally
    LaunchedEffect(station?.id) {
        if (station != null) {
            hostName = station.hostName
            frequency = station.frequency
            genre = station.genre
            tagline = station.tagline
            isPublic = station.parsedVisibility == StationVisibility.PUBLIC
            apkUrlDraft = station.apkDownloadUrl
            hasLocalEdits = false
            hasApkUrlEdits = false
        }
    }
    LaunchedEffect(station?.updatedAt) {
        if (station != null && !hasLocalEdits) {
            hostName = station.hostName
            frequency = station.frequency
            genre = station.genre
            tagline = station.tagline
            isPublic = station.parsedVisibility == StationVisibility.PUBLIC
        }
        if (station != null && !hasApkUrlEdits) {
            apkUrlDraft = station.apkDownloadUrl
        }
    }

    val storedMb = remember(storedMp3Bytes) {
        String.format(Locale.US, "%.1f MB", storedMp3Bytes / (1024.0 * 1024.0))
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .height(172.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    StudioAsyncImage(
                        resId = R.drawable.img_songmonkeytz_cover,
                        contentDescription = stringResource(R.string.cd_station_hero),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        StudioObsidian.copy(alpha = 0.88f),
                                        OnAirVermilion.copy(alpha = 0.25f),
                                        StudioObsidian.copy(alpha = 0.40f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        OnAirBadge(isOnAir = station?.onAir ?: true)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = RadioRepository.SONGMONKEYTZ_STATION_NAME,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "MUSIC VIBES ONLY • RAP • DRILL • AFROBEATS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // Live Audience & MP3 Storage Summary
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onOpenListenersSheet,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("booth_listeners_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = stringResource(R.string.cd_live_listeners),
                            tint = if (activeListenerCount > 0) VuAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$activeListenerCount Live",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Peak $peakListenerCount • Tap to view",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$storedMp3Count MP3s",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$storedMb stored on phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Station Settings Form (locked to Songmonkeytz Radio Station name)
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Broadcast Identity",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = RadioRepository.SONGMONKEYTZ_STATION_NAME,
                        onValueChange = {},
                        enabled = false,
                        label = { Text("Station Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = hostName,
                        onValueChange = { hostName = it.take(60); hasLocalEdits = true },
                        label = { Text("DJ Host Name") },
                        singleLine = true,
                        supportingText = { Text("${hostName.length}/60") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("booth_host_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = frequency,
                            onValueChange = { frequency = it.take(20); hasLocalEdits = true },
                            label = { Text("Dial Label") },
                            singleLine = true,
                            supportingText = { Text("${frequency.length}/20") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it.take(40); hasLocalEdits = true },
                            label = { Text("Genre") },
                            singleLine = true,
                            supportingText = { Text("${genre.length}/40") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = tagline,
                        onValueChange = { tagline = it.take(140); hasLocalEdits = true },
                        label = { Text("Station Tagline") },
                        maxLines = 2,
                        supportingText = { Text("${tagline.length}/140") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Allow Internet Listeners",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isPublic) {
                                        "Other signed-in listeners can tune in and be counted"
                                    } else {
                                        "Private mode — only your own sessions count"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = isPublic,
                                onCheckedChange = { isPublic = it; hasLocalEdits = true },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioObsidian,
                                    checkedTrackColor = VuAmber
                                ),
                                modifier = Modifier.testTag("visibility_toggle")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onSaveSettings(
                                tagline,
                                genre,
                                frequency,
                                hostName,
                                if (isPublic) StationVisibility.PUBLIC else StationVisibility.PRIVATE
                            ) {
                                hasLocalEdits = false
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_booth_button"),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Booth Settings", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // APK Download & Share Link Card (zero-permission external HTTPS link)
        item {
            val savedApkUrl = station?.apkDownloadUrl.orEmpty().trim()
            val hasSavedLink = savedApkUrl.startsWith("https://")

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = VuAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "APK Download Link",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Host your exported APK (for example, on GitHub Releases or Google Drive) and paste its HTTPS link below so listeners can download and share it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = apkUrlDraft,
                        onValueChange = {
                            apkUrlDraft = it.take(500)
                            hasApkUrlEdits = true
                            apkUrlError = null
                        },
                        label = { Text("Hosted APK URL (https://)") },
                        placeholder = { Text("https://example.com/songmonkeytz.apk") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        isError = apkUrlError != null,
                        supportingText = apkUrlError?.let { err -> { Text(err) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apk_url_input")
                    )

                    Button(
                        onClick = {
                            val trimmed = apkUrlDraft.trim()
                            if (trimmed.isNotEmpty() && (!trimmed.startsWith("https://") || !RadioValidation.isValidOptionalHttpsUrl(trimmed))) {
                                apkUrlError = "Enter a valid https:// download URL (or leave blank to clear)."
                            } else {
                                apkUrlError = null
                                onSaveApkDownloadUrl(trimmed) {
                                    hasApkUrlEdits = false
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_apk_url_button"),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = StudioObsidian
                        )
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save APK Link", style = MaterialTheme.typography.labelLarge)
                    }

                    if (hasSavedLink) {
                        Button(
                            onClick = {
                                shareTextViaWhatsApp(
                                    context = context,
                                    message = "Download Songmonkeytz Radio Station APK: $savedApkUrl"
                                ) { err -> apkUrlError = err }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("share_apk_whatsapp_button"),
                            shape = MaterialTheme.shapes.large,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share Link on WhatsApp", style = MaterialTheme.typography.labelLarge)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(savedApkUrl))
                                        context.startActivity(intent)
                                    }.onFailure {
                                        apkUrlError = "No browser app found to open this link."
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_apk_button"),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download APK", style = MaterialTheme.typography.labelLarge)
                            }
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Download Songmonkeytz Radio Station APK: $savedApkUrl"
                                            )
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share APK Link")
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("share_apk_button"),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            apkUrlError = null
                            apkFilePicker.launch(
                                arrayOf("application/vnd.android.package-archive", "*/*")
                            )
                        },
                        enabled = !isPreparingApk,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_apk_file_whatsapp_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        if (isPreparingApk) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Preparing APK...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send APK File via WhatsApp", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Text(
                        text = "Tip: Select your built .apk file (not a .zip source export). Recipients tap the .apk in WhatsApp to download and install.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Google Account Sign Out Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "Songmonkeytz DJ" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Signed in with Google",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_sign_out), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private fun shareTextViaWhatsApp(
    context: Context,
    message: String,
    onError: (String) -> Unit
) {
    val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in packages) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(pkg)
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (launched) return
    }
    // Fallback to standard Android share sheet if WhatsApp is not installed
    val fallback = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    runCatching {
        context.startActivity(Intent.createChooser(fallback, "Share Songmonkeytz APK Link"))
    }.onFailure {
        onError("No sharing app available on this device.")
    }
}

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val SHARED_APK_FILENAME = "SongmonkeytzRadio.apk"

private suspend fun prepareValidatedApkForShare(
    context: Context,
    sourceUri: Uri
): Result<Uri> = withContext(Dispatchers.IO) {
    runCatching {
        val displayName = queryDisplayName(context, sourceUri).orEmpty()
        val lowerName = displayName.lowercase(Locale.US)
        if (lowerName.endsWith(".zip")) {
            error("That file is a .zip archive, not an installable .apk app. Generate/download the .apk build and select the .apk file.")
        }

        // Verify the archive actually contains an AndroidManifest.xml so plain ZIPs are never sent as APKs
        val hasManifest = context.contentResolver.openInputStream(sourceUri)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                var found = false
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "AndroidManifest.xml") {
                        found = true
                        break
                    }
                }
                found
            }
        } ?: error("Could not read the selected file.")

        if (!hasManifest) {
            error("This file is not a valid Android .apk installer. Make sure you select the compiled .apk file (not a .zip export).")
        }

        val shareDir = File(context.cacheDir, "shared_apk").apply {
            if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val destFile = File(shareDir, SHARED_APK_FILENAME)
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("Could not copy the selected APK file.")

        if (destFile.length() == 0L) {
            error("The selected APK file is empty.")
        }

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()

private fun shareApkFileViaWhatsApp(
    context: Context,
    apkUri: Uri,
    onError: (String) -> Unit
) {
    val clip = ClipData.newUri(context.contentResolver, SHARED_APK_FILENAME, apkUri)
    val shareMessage = "Songmonkeytz Radio Station (Android App) — tap $SHARED_APK_FILENAME to download and install."
    val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in packages) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            setPackage(pkg)
            putExtra(Intent.EXTRA_STREAM, apkUri)
            putExtra(Intent.EXTRA_TEXT, shareMessage)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (launched) return
    }
    // Fallback to standard Android share sheet if WhatsApp is not installed
    val fallback = Intent(Intent.ACTION_SEND).apply {
        type = APK_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, apkUri)
        putExtra(Intent.EXTRA_TEXT, shareMessage)
        clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(fallback, "Share $SHARED_APK_FILENAME"))
    }.onFailure {
        onError("Unable to open a sharing app for this APK file.")
    }
}
