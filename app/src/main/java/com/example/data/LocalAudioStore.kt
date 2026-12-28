package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedAudioInfo(
    val title: String,
    val artist: String,
    val genre: String,
    val durationSec: Long,
    val originalFileName: String,
    val mimeType: String,
    val fileSizeBytes: Long
)

/**
 * Copies any user-selected phone file (via zero-permission SAF OpenDocument) into app-private
 * broadcast storage as `<trackId>.mp3`, preserving reliable playback and extracting ID3 metadata
 * when available without leaking private file URIs to Firestore.
 */
class LocalAudioStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val broadcastDir = File(appContext.filesDir, "broadcast_audio").apply { mkdirs() }

    suspend fun inspectSelectedFile(uri: Uri): ImportedAudioInfo = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val mimeType = runCatching { resolver.getType(uri).orEmpty() }
            .getOrDefault("")
            .ifBlank { "audio/mpeg" }

        var displayName = ""
        var sizeBytes = 0L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val fallbackTitle = displayName
            .ifBlank { uri.lastPathSegment.orEmpty() }
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .ifBlank { "My Broadcast Track" }

        var extractedTitle = ""
        var extractedArtist = ""
        var extractedGenre = ""
        var durationSec = 0L

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            extractedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            extractedArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            extractedGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            durationSec = (durMs / 1000L).coerceIn(0L, 14_400L)
        } catch (e: Exception) {
            Log.w(TAG, "Metadata extraction skipped for $uri: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        ImportedAudioInfo(
            title = extractedTitle.ifBlank { fallbackTitle }.take(100),
            artist = extractedArtist.ifBlank { "Songmonkeytz" }.take(80),
            genre = extractedGenre.take(40),
            durationSec = durationSec,
            originalFileName = displayName.ifBlank { "$fallbackTitle.mp3" },
            mimeType = mimeType,
            fileSizeBytes = sizeBytes
        )
    }

    /**
     * Copies any picked phone file into app-internal storage with an `.mp3` broadcast container
     * filename so playback persists across restarts even when the OS revokes temporary SAF grants.
     */
    suspend fun copyAsBroadcastMp3(trackId: String, sourceUri: Uri): Result<File> = withContext(Dispatchers.IO) {
        val targetFile = File(broadcastDir, "$trackId.mp3")
        try {
            val input = appContext.contentResolver.openInputStream(sourceUri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open the selected file."))

            var totalBytes = 0L
            input.use { inStream ->
                FileOutputStream(targetFile).use { outStream ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_FILE_BYTES) {
                            throw IllegalArgumentException("File is larger than 100 MB. Choose a smaller audio file.")
                        }
                        outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
            }

            if (totalBytes == 0L) {
                targetFile.delete()
                return@withContext Result.failure(IllegalArgumentException("The selected file is empty."))
            }

            prefs.edit().putString(trackId, targetFile.absolutePath).apply()
            Result.success(targetFile)
        } catch (e: Exception) {
            targetFile.delete()
            Log.w(TAG, "Failed to copy file for track $trackId", e)
            Result.failure(e)
        }
    }

    fun getPlayableUri(trackId: String): Uri? {
        val stored = prefs.getString(trackId, null) ?: return null
        val file = File(stored)
        if (file.exists() && file.length() > 0L) {
            return Uri.fromFile(file)
        }
        return runCatching { Uri.parse(stored) }.getOrNull()
    }

    fun getLocalFile(trackId: String): File? {
        val stored = prefs.getString(trackId, null) ?: return null
        val file = File(stored)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun getStorageStats(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val files = broadcastDir.listFiles().orEmpty()
        val mp3Count = files.count { it.isFile && it.extension.equals("mp3", ignoreCase = true) }
        val totalBytes = files.filter { it.isFile }.sumOf { it.length() }
        mp3Count to totalBytes
    }

    suspend fun removeTrackFile(trackId: String) = withContext(Dispatchers.IO) {
        val stored = prefs.getString(trackId, null)
        if (stored != null) {
            val file = File(stored)
            if (file.exists()) {
                runCatching { file.delete() }
            }
        }
        File(broadcastDir, "$trackId.mp3").takeIf { it.exists() }?.let {
            runCatching { it.delete() }
        }
        prefs.edit().remove(trackId).apply()
    }

    private companion object {
        const val PREFS_NAME = "songmonkeytz_local_audio"
        const val TAG = "LocalAudioStore"
        const val MAX_FILE_BYTES = 100L * 1024L * 1024L // 100 MB safety ceiling
    }
}
