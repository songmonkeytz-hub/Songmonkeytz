package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository dedicated exclusively to the owner's personal
 * Songmonkeytz Radio Station internet booth and track queue.
 */
class RadioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun handleStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(displayName: String, activeStationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().ifBlank { "Songmonkeytz DJ" }.take(60)
            val cleanStation = activeStationId.trim().take(128)
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "activeStationId" to cleanStation,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "activeStationId" to cleanStation,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun deterministicStationId(userId: String): String =
        "songmonkeytz_${userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}".take(128)

    fun observeStation(stationId: String, currentUserId: String): Flow<Station?> = flow {
        val path = "stations"
        emitAll(
            db.collection("stations")
                .whereEqualTo("hostId", currentUserId)
                .snapshots()
                .map { snap ->
                    val list = snap.toObjects(Station::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    list.firstOrNull { it.id == stationId } ?: list.firstOrNull()
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observePublicStation(stationId: String, currentUserId: String): Flow<Station?> = flow {
        val path = "stations"
        emitAll(
            db.collection("stations")
                .whereEqualTo("visibility", StationVisibility.PUBLIC.name)
                .snapshots()
                .map { snap ->
                    val list = snap.toObjects(Station::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    list.firstOrNull { it.id == stationId }
                        ?: list.firstOrNull { it.name == SONGMONKEYTZ_STATION_NAME }
                        ?: list.firstOrNull()
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun fetchOwnedStation(stationId: String): Station? =
        fetchOwnedStationResult(stationId).getOrNull()

    suspend fun fetchOwnedStationResult(stationId: String = ""): Result<Station?> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            val snap = db.collection("stations")
                .whereEqualTo("hostId", uid)
                .get()
                .await()
            val list = snap.toObjects(Station::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val chosen = if (stationId.isNotBlank()) {
                list.firstOrNull { it.id == stationId } ?: list.firstOrNull()
            } else {
                list.firstOrNull { it.name == SONGMONKEYTZ_STATION_NAME } ?: list.firstOrNull()
            }
            Result.success(chosen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "stations")
            Result.failure(e)
        }
    }

    suspend fun fetchFirstPublicStationResult(): Result<Station?> {
        requireUserId()
        return try {
            val snap = db.collection("stations")
                .whereEqualTo("visibility", StationVisibility.PUBLIC.name)
                .get()
                .await()
            val list = snap.toObjects(Station::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            val chosen = list.firstOrNull { it.name == SONGMONKEYTZ_STATION_NAME } ?: list.firstOrNull()
            Result.success(chosen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "stations")
            Result.failure(e)
        }
    }

    suspend fun ensureSongmonkeytzStation(hostName: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val safeId = deterministicStationId(uid)
        val path = "stations/$safeId"
        return try {
            val docRef = db.collection("stations").document(safeId)
            val existingDocs = db.collection("stations").whereEqualTo("hostId", uid).get().await()
            val snap = existingDocs.documents.firstOrNull { it.id == safeId }
            val cleanHost = hostName.trim().ifBlank { "Songmonkeytz DJ" }.take(60)
            if (snap == null || !snap.exists()) {
                docRef.set(
                    mapOf(
                        "hostId" to uid,
                        "hostName" to cleanHost,
                        "name" to SONGMONKEYTZ_STATION_NAME,
                        "tagline" to "My personal internet radio station airing my own music.",
                        "genre" to "My Music",
                        "frequency" to "NET MP3",
                        "visibility" to StationVisibility.PUBLIC.name,
                        "onAir" to true,
                        "nowPlayingTrackId" to "",
                        "nowPlayingTitle" to "",
                        "nowPlayingArtist" to "",
                        "nowPlayingAudioUrl" to "",
                        "nowPlayingSubmittedBy" to "",
                        "nowPlayingNote" to "",
                        "nowPlayingCoverTheme" to CoverTheme.AMBER.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingName = snap.getString("name").orEmpty()
                if (existingName != SONGMONKEYTZ_STATION_NAME) {
                    docRef.update(
                        mapOf(
                            "name" to SONGMONKEYTZ_STATION_NAME,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            upsertUserProfile(displayName = cleanHost, activeStationId = safeId)
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStationSettings(
        stationId: String,
        tagline: String,
        genre: String,
        frequency: String,
        hostName: String,
        visibility: StationVisibility
    ): Result<Unit> {
        val path = "stations/$stationId"
        return try {
            requireUserId()
            val cleanHost = hostName.trim().ifBlank { "Songmonkeytz DJ" }.take(60)
            val cleanGenre = genre.trim().ifBlank { "My Music" }.take(40)
            val cleanFreq = frequency.trim().ifBlank { "NET MP3" }.take(20)
            val cleanTagline = tagline.trim().take(140)
            db.collection("stations").document(stationId).update(
                mapOf(
                    "hostName" to cleanHost,
                    "name" to SONGMONKEYTZ_STATION_NAME,
                    "tagline" to cleanTagline,
                    "genre" to cleanGenre,
                    "frequency" to cleanFreq,
                    "visibility" to visibility.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            upsertUserProfile(displayName = cleanHost, activeStationId = stationId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateApkDownloadUrl(stationId: String, apkDownloadUrl: String): Result<Unit> {
        val path = "stations/$stationId"
        return try {
            requireUserId()
            val cleanUrl = RadioValidation.normalizeOptionalUrl(apkDownloadUrl)
            require(RadioValidation.isValidOptionalHttpsUrl(cleanUrl)) {
                "APK download link must start with https://"
            }
            db.collection("stations").document(stationId).update(
                mapOf(
                    "apkDownloadUrl" to cleanUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setStationOnAir(stationId: String, onAir: Boolean): Result<Unit> {
        val path = "stations/$stationId"
        return try {
            requireUserId()
            db.collection("stations").document(stationId).update(
                mapOf(
                    "onAir" to onAir,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeTracks(stationId: String, currentUserId: String): Flow<List<StationTrack>> = flow {
        val path = "stations/$stationId/tracks"
        emitAll(
            db.collection("stations").document(stationId).collection("tracks")
                .whereEqualTo("hostId", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StationTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<StationTrack> { it.sortOrder }
                                .thenBy { it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeLiveListeners(stationId: String, currentUserId: String): Flow<List<ListenerPresence>> = flow {
        val path = "stations/$stationId/listeners"
        emitAll(
            db.collection("stations").document(stationId).collection("listeners")
                .whereEqualTo("hostId", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ListenerPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<ListenerPresence> { it.lastSeenAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun upsertListenerPresence(
        station: Station,
        displayName: String,
        listening: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val docRef = db.collection("stations").document(station.id)
            .collection("listeners").document(uid)
        val path = docRef.path
        return try {
            val cleanName = displayName.trim().ifBlank { "Songmonkeytz Listener" }.take(60)
            // Query scoped to userId to avoid cold-start PERMISSION_DENIED on non-existent docs
            val existing = db.collection("stations").document(station.id)
                .collection("listeners")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val snap = existing.documents.firstOrNull { it.id == uid }
            if (snap != null && snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "listening" to listening,
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "stationId" to station.id,
                        "hostId" to station.hostId,
                        "userId" to uid,
                        "displayName" to cleanName,
                        "hostSession" to (station.hostId == uid),
                        "listening" to listening,
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearListenerPresence(stationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "stations/$stationId/listeners/$uid"
        return try {
            val existing = db.collection("stations").document(stationId)
                .collection("listeners")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val snap = existing.documents.firstOrNull { it.id == uid }
            if (snap != null && snap.exists()) {
                db.collection("stations").document(stationId)
                    .collection("listeners").document(uid)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addTrackWithId(
        station: Station,
        trackId: String,
        title: String,
        artist: String,
        genre: String,
        audioUrl: String,
        localSource: Boolean,
        dedicationNote: String,
        coverTheme: CoverTheme,
        sortOrder: Long,
        airImmediately: Boolean,
        previousOnAirTrackIds: List<String> = emptyList(),
        durationSec: Long = 0L
    ): Result<String> {
        val tracksCol = db.collection("stations").document(station.id).collection("tracks")
        val docRef = tracksCol.document(trackId)
        val path = docRef.path
        return try {
            val uid = requireUserId()
            check(station.hostId == uid) { "Only the owner of Songmonkeytz Radio Station can add tracks." }
            val cleanTitle = title.trim()
            val cleanArtist = artist.trim().ifBlank { "Songmonkeytz" }
            require(cleanTitle.length in 1..100) { "Track title must be 1 to 100 characters." }
            require(cleanArtist.length in 1..80) { "Artist name must be 1 to 80 characters." }
            val cleanUrl = if (localSource) "" else RadioValidation.normalizeOptionalUrl(audioUrl)
            require(RadioValidation.isValidOptionalHttpsUrl(cleanUrl)) {
                "Internet MP3 URL must start with https://"
            }

            val status = if (airImmediately) QueueStatus.ON_AIR else QueueStatus.QUEUED
            val hostLabel = station.hostName.ifBlank { "Songmonkeytz DJ" }.take(60)
            val cleanNote = dedicationNote.trim().take(200)

            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "stationId" to station.id,
                    "hostId" to uid,
                    "visibility" to station.parsedVisibility.name,
                    "title" to cleanTitle,
                    "artist" to cleanArtist,
                    "genre" to genre.trim().take(40),
                    "audioUrl" to cleanUrl,
                    "localSource" to localSource,
                    "durationSec" to durationSec.coerceIn(0L, 14_400L),
                    "sourceType" to TrackSourceType.DJ_OWN.name,
                    "submittedByName" to hostLabel,
                    "submittedByUid" to uid,
                    "dedicationNote" to cleanNote,
                    "queueStatus" to status.name,
                    "coverTheme" to coverTheme.name,
                    "sortOrder" to sortOrder.coerceIn(0L, 1_000_000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (airImmediately) {
                previousOnAirTrackIds
                    .distinct()
                    .filter { it.isNotBlank() && it != trackId }
                    .forEach { oldId ->
                        batch.update(
                            tracksCol.document(oldId),
                            mapOf(
                                "queueStatus" to QueueStatus.PLAYED.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                batch.update(
                    db.collection("stations").document(station.id),
                    mapOf(
                        "onAir" to true,
                        "nowPlayingTrackId" to trackId,
                        "nowPlayingTitle" to cleanTitle,
                        "nowPlayingArtist" to cleanArtist,
                        "nowPlayingAudioUrl" to cleanUrl,
                        "nowPlayingSubmittedBy" to hostLabel,
                        "nowPlayingNote" to cleanNote,
                        "nowPlayingCoverTheme" to coverTheme.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(trackId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun allocateTrackId(stationId: String): String =
        db.collection("stations").document(stationId).collection("tracks").document().id

    suspend fun airTrack(
        stationId: String,
        track: StationTrack,
        previousOnAirTrackIds: List<String>
    ): Result<Unit> {
        val path = "stations/$stationId/tracks/${track.id}"
        return try {
            requireUserId()
            val batch = db.batch()
            val tracksCol = db.collection("stations").document(stationId).collection("tracks")
            previousOnAirTrackIds
                .distinct()
                .filter { it.isNotBlank() && it != track.id }
                .forEach { oldId ->
                    batch.update(
                        tracksCol.document(oldId),
                        mapOf(
                            "queueStatus" to QueueStatus.PLAYED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            batch.update(
                tracksCol.document(track.id),
                mapOf(
                    "queueStatus" to QueueStatus.ON_AIR.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("stations").document(stationId),
                mapOf(
                    "onAir" to true,
                    "nowPlayingTrackId" to track.id,
                    "nowPlayingTitle" to track.title.take(100),
                    "nowPlayingArtist" to track.artist.take(80),
                    "nowPlayingAudioUrl" to track.audioUrl.take(500),
                    "nowPlayingSubmittedBy" to track.submittedByName.ifBlank { "Songmonkeytz DJ" }.take(60),
                    "nowPlayingNote" to track.dedicationNote.take(200),
                    "nowPlayingCoverTheme" to track.parsedCoverTheme.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reorderQueuedTracks(
        stationId: String,
        reorderedQueuedTracks: List<StationTrack>
    ): Result<Unit> {
        val path = "stations/$stationId/tracks"
        return try {
            requireUserId()
            val tracksCol = db.collection("stations").document(stationId).collection("tracks")
            val batch = db.batch()
            reorderedQueuedTracks.forEachIndexed { index, track ->
                val newOrder = ((index + 1) * 10L).coerceIn(0L, 1_000_000L)
                if (track.sortOrder != newOrder) {
                    batch.update(
                        tracksCol.document(track.id),
                        mapOf(
                            "sortOrder" to newOrder,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrack(
        stationId: String,
        trackId: String,
        clearNowPlaying: Boolean
    ): Result<Unit> {
        val path = "stations/$stationId/tracks/$trackId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(
                db.collection("stations").document(stationId)
                    .collection("tracks").document(trackId)
            )
            if (clearNowPlaying) {
                batch.update(
                    db.collection("stations").document(stationId),
                    mapOf(
                        "onAir" to false,
                        "nowPlayingTrackId" to "",
                        "nowPlayingTitle" to "",
                        "nowPlayingArtist" to "",
                        "nowPlayingAudioUrl" to "",
                        "nowPlayingSubmittedBy" to "",
                        "nowPlayingNote" to "",
                        "nowPlayingCoverTheme" to CoverTheme.AMBER.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(
        stationId: String,
        currentUserId: String,
        isHost: Boolean
    ): Flow<List<ChatMessage>> = flow {
        val path = "stations/$stationId/chatMessages"
        val query = if (isHost) {
            db.collection("stations").document(stationId).collection("chatMessages")
                .whereEqualTo("hostId", currentUserId)
        } else {
            db.collection("stations").document(stationId).collection("chatMessages")
                .whereEqualTo("visibility", StationVisibility.PUBLIC.name)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                        .takeLast(120)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendChatMessage(
        station: Station,
        senderName: String,
        messageText: String
    ): Result<Unit> {
        val col = db.collection("stations").document(station.id).collection("chatMessages")
        val docRef = col.document()
        val path = docRef.path
        return try {
            val uid = requireUserId()
            val cleanText = messageText.trim()
            require(cleanText.length in 1..300) { "Message must be 1 to 300 characters." }
            val cleanName = senderName.trim().ifBlank { "Songmonkeytz DJ" }.take(60)
            docRef.set(
                mapOf(
                    "stationId" to station.id,
                    "hostId" to station.hostId,
                    "visibility" to station.parsedVisibility.name,
                    "senderId" to uid,
                    "senderName" to cleanName,
                    "hostMessage" to (station.hostId == uid),
                    "messageText" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(stationId: String, messageId: String): Result<Unit> {
        val path = "stations/$stationId/chatMessages/$messageId"
        return try {
            requireUserId()
            db.collection("stations").document(stationId)
                .collection("chatMessages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val SONGMONKEYTZ_STATION_NAME = "Songmonkeytz Radio Station"
    }
}
