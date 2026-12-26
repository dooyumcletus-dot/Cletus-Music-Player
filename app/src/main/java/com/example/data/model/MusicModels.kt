package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long = -1L,
    val durationMs: Long = 0L,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val dateAddedSec: Long = 0L,
    val mimeType: String = "audio/mpeg",
    val sizeBytes: Long = 0L,
    val artworkUri: String? = null,
    val sourceFolder: String = "",
    val isSafImported: Boolean = false,
) {
    val formatLabel: String
        get() = when {
            mimeType.contains("flac", ignoreCase = true) || uri.endsWith(".flac", true) -> "FLAC"
            mimeType.contains("wav", ignoreCase = true) || uri.endsWith(".wav", true) -> "WAV"
            mimeType.contains("ogg", ignoreCase = true) || mimeType.contains("vorbis", true) || uri.endsWith(".ogg", true) -> "OGG"
            mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", true) || uri.endsWith(".m4a", true) -> "M4A"
            mimeType.contains("aac", ignoreCase = true) || uri.endsWith(".aac", true) -> "AAC"
            mimeType.contains("opus", ignoreCase = true) || uri.endsWith(".opus", true) -> "OPUS"
            else -> "MP3"
        }
}

@Immutable
data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val songCount: Int,
    val year: Int,
    val songs: List<Song>,
)

@Immutable
data class Artist(
    val name: String,
    val albumCount: Int,
    val songCount: Int,
    val artworkUri: String?,
    val songs: List<Song>,
)

@Immutable
data class PlaylistWithSongs(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val songs: List<Song>,
) {
    val songCount: Int get() = songs.size
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
    val artworkUri: String? get() = songs.firstOrNull { it.artworkUri != null }?.artworkUri
}

enum class SortOrder(val label: String) {
    TITLE_ASC("A–Z"),
    ARTIST_ASC("Artist"),
    ALBUM_ASC("Album"),
    RECENTLY_ADDED("Recent"),
}

enum class RepeatModeOption(val label: String) {
    OFF("Off"),
    ALL("Repeat All"),
    ONE("Repeat One"),
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    MIN_90("90 min", 90),
    END_OF_TRACK("End of track", -1),
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}
