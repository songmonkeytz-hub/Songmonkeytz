package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StationVisibility(val label: String) {
    PUBLIC("Public"),
    PRIVATE("Private");

    companion object {
        fun safeParse(raw: String): StationVisibility =
            entries.firstOrNull { it.name == raw } ?: PUBLIC
    }
}

enum class CoverTheme(val label: String) {
    AMBER("Amber Vinyl"),
    MIDNIGHT("Midnight Wave"),
    NEON("Signal Mint"),
    SLATE("Studio Slate");

    companion object {
        fun safeParse(raw: String): CoverTheme =
            entries.firstOrNull { it.name == raw } ?: AMBER
    }
}

enum class TrackSourceType(val label: String) {
    DJ_OWN("My Song"),
    LISTENER_SUBMITTED("Listener Pick");

    companion object {
        fun safeParse(raw: String): TrackSourceType =
            entries.firstOrNull { it.name == raw } ?: DJ_OWN
    }
}

enum class QueueStatus(val label: String) {
    QUEUED("Up Next"),
    ON_AIR("On Air"),
    PLAYED("Played"),
    LIBRARY("Library");

    companion object {
        fun safeParse(raw: String): QueueStatus =
            entries.firstOrNull { it.name == raw } ?: QUEUED
    }
}

enum class RequestType(val label: String) {
    SONG_SUBMISSION("Song Submission"),
    SONG_REQUEST("Song Request");

    companion object {
        fun safeParse(raw: String): RequestType =
            entries.firstOrNull { it.name == raw } ?: SONG_SUBMISSION
    }
}

enum class RequestStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    AIRED("Aired"),
    DECLINED("Declined");

    companion object {
        fun safeParse(raw: String): RequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val activeStationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Station(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val name: String = "",
    val tagline: String = "",
    val genre: String = "Eclectic",
    val frequency: String = "104.7 NET",
    val visibility: String = StationVisibility.PUBLIC.name,
    val onAir: Boolean = false,
    val nowPlayingTrackId: String = "",
    val nowPlayingTitle: String = "",
    val nowPlayingArtist: String = "",
    val nowPlayingAudioUrl: String = "",
    val nowPlayingSubmittedBy: String = "",
    val nowPlayingNote: String = "",
    val nowPlayingCoverTheme: String = CoverTheme.AMBER.name,
    val apkDownloadUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedVisibility: StationVisibility
        get() = StationVisibility.safeParse(visibility)

    val parsedCoverTheme: CoverTheme
        get() = CoverTheme.safeParse(nowPlayingCoverTheme)
}

@Keep
@IgnoreExtraProperties
data class StationTrack(
    @DocumentId val id: String = "",
    val stationId: String = "",
    val hostId: String = "",
    val visibility: String = StationVisibility.PUBLIC.name,
    val title: String = "",
    val artist: String = "",
    val genre: String = "",
    val audioUrl: String = "",
    val localSource: Boolean = false,
    val durationSec: Long = 0L,
    val sourceType: String = TrackSourceType.DJ_OWN.name,
    val submittedByName: String = "",
    val submittedByUid: String = "",
    val dedicationNote: String = "",
    val queueStatus: String = QueueStatus.QUEUED.name,
    val coverTheme: String = CoverTheme.AMBER.name,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedSourceType: TrackSourceType
        get() = TrackSourceType.safeParse(sourceType)

    val parsedQueueStatus: QueueStatus
        get() = QueueStatus.safeParse(queueStatus)

    val parsedCoverTheme: CoverTheme
        get() = CoverTheme.safeParse(coverTheme)
}

@Keep
@IgnoreExtraProperties
data class SongRequest(
    @DocumentId val id: String = "",
    val stationId: String = "",
    val hostId: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val title: String = "",
    val artist: String = "",
    val genre: String = "",
    val audioUrl: String = "",
    val requestType: String = RequestType.SONG_SUBMISSION.name,
    val dedicationNote: String = "",
    val status: String = RequestStatus.PENDING.name,
    val coverTheme: String = CoverTheme.MIDNIGHT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRequestType: RequestType
        get() = RequestType.safeParse(requestType)

    val parsedStatus: RequestStatus
        get() = RequestStatus.safeParse(status)

    val parsedCoverTheme: CoverTheme
        get() = CoverTheme.safeParse(coverTheme)
}

@Keep
@IgnoreExtraProperties
data class ListenerPresence(
    @DocumentId val id: String = "",
    val stationId: String = "",
    val hostId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val hostSession: Boolean = false,
    val listening: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null
) {
    fun isActiveAt(nowMs: Long, ttlMs: Long = ACTIVE_TTL_MS): Boolean {
        if (!listening) return false
        val seenMs = lastSeenAt?.toDate()?.time ?: return false
        return (nowMs - seenMs) <= ttlMs
    }

    companion object {
        const val ACTIVE_TTL_MS = 90_000L
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val stationId: String = "",
    val hostId: String = "",
    val visibility: String = StationVisibility.PUBLIC.name,
    val senderId: String = "",
    val senderName: String = "",
    val hostMessage: Boolean = false,
    val messageText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object RadioValidation {
    private val HTTPS_REGEX = Regex("^https://[^\\s]+$")

    fun isValidOptionalHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true
        return trimmed.length <= 500 && HTTPS_REGEX.matches(trimmed)
    }

    fun normalizeOptionalUrl(url: String): String = url.trim()
}
