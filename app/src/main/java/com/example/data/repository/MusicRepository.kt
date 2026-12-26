package com.example.data.repository

import android.net.Uri
import com.example.data.local.db.ImportedTrackEntity
import com.example.data.local.db.MusicDao
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistSongCrossRef
import com.example.data.local.db.SongStatsEntity
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.PlaylistWithSongs
import com.example.data.model.Song
import com.example.data.scanner.AudioScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class MusicRepository(
    private val dao: MusicDao,
    private val scanner: AudioScanner,
) {
    private val _mediaStoreSongs = MutableStateFlow<List<Song>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val allSongs: Flow<List<Song>> = combine(
        _mediaStoreSongs,
        dao.observeImportedTracks(),
    ) { deviceSongs, imported ->
        val mappedImported = imported.map { it.toSong() }
        (deviceSongs + mappedImported).distinctBy { it.id }
    }

    val statsMap: Flow<Map<String, SongStatsEntity>> = dao.observeAllStats()
        .map { list -> list.associateBy { it.songId } }

    val favoriteSongIds: Flow<Set<String>> = statsMap
        .map { map -> map.values.filter { it.isFavorite }.map { it.songId }.toSet() }

    val favorites: Flow<List<Song>> = combine(allSongs, favoriteSongIds) { songs, favIds ->
        songs.filter { it.id in favIds }
    }

    val recentlyPlayed: Flow<List<Song>> = combine(allSongs, statsMap) { songs, stats ->
        val byId = songs.associateBy { it.id }
        stats.values
            .filter { it.lastPlayedAt > 0L }
            .sortedByDescending { it.lastPlayedAt }
            .mapNotNull { byId[it.songId] }
            .take(30)
    }

    val mostPlayed: Flow<List<Song>> = combine(allSongs, statsMap) { songs, stats ->
        val byId = songs.associateBy { it.id }
        stats.values
            .filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .mapNotNull { byId[it.songId] }
            .take(30)
    }

    val albums: Flow<List<Album>> = allSongs.map { songs ->
        songs.groupBy { "${it.album.lowercase()}::${it.artist.lowercase()}" }
            .map { (key, albumSongs) ->
                val sorted = albumSongs.sortedBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                Album(
                    key = key,
                    title = sorted.first().album,
                    artist = sorted.first().artist,
                    artworkUri = sorted.firstOrNull { it.artworkUri != null }?.artworkUri,
                    songCount = sorted.size,
                    year = sorted.maxOfOrNull { it.year } ?: 0,
                    songs = sorted,
                )
            }
            .sortedBy { it.title.lowercase() }
    }

    val artists: Flow<List<Artist>> = allSongs.map { songs ->
        songs.groupBy { it.artist }
            .map { (artistName, artistSongs) ->
                Artist(
                    name = artistName,
                    albumCount = artistSongs.map { it.album }.distinct().size,
                    songCount = artistSongs.size,
                    artworkUri = artistSongs.firstOrNull { it.artworkUri != null }?.artworkUri,
                    songs = artistSongs.sortedBy { it.title.lowercase() },
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val playlists: Flow<List<PlaylistWithSongs>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistSongs(),
        allSongs,
    ) { playlistEntities, crossRefs, songs ->
        val songsById = songs.associateBy { it.id }
        val groupedRefs = crossRefs.groupBy { it.playlistId }
        playlistEntities.map { entity ->
            val orderedSongs = groupedRefs[entity.id].orEmpty()
                .sortedBy { it.position }
                .mapNotNull { songsById[it.songId] }
            PlaylistWithSongs(
                id = entity.id,
                name = entity.name,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                songs = orderedSongs,
            )
        }
    }

    suspend fun rescanDeviceAudio(): Int {
        _isScanning.value = true
        return try {
            val scanned = scanner.scanDeviceAudio()
            _mediaStoreSongs.value = scanned
            scanned.size
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importAudioUris(uris: List<Uri>): List<Song> {
        val entities = scanner.importAudioUris(uris)
        if (entities.isNotEmpty()) {
            dao.insertImportedTracks(entities)
        }
        return entities.map { it.toSong() }
    }

    suspend fun importAudioFolder(treeUri: Uri): Int {
        _isScanning.value = true
        return try {
            val entities = scanner.importAudioFolder(treeUri)
            if (entities.isNotEmpty()) {
                dao.insertImportedTracks(entities)
            }
            entities.size
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun createPlaylist(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        return dao.insertPlaylist(PlaylistEntity(name = trimmed))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        dao.renamePlaylist(playlistId, trimmed)
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: String) {
        val pos = dao.getNextPlaylistPosition(playlistId)
        dao.insertPlaylistSong(PlaylistSongCrossRef(playlistId = playlistId, songId = songId, position = pos))
        dao.touchPlaylist(playlistId)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        dao.removeSongFromPlaylist(playlistId, songId)
        dao.touchPlaylist(playlistId)
    }

    suspend fun toggleFavorite(songId: String) {
        val existing = dao.getStatsForSong(songId) ?: SongStatsEntity(songId = songId)
        dao.upsertStats(existing.copy(isFavorite = !existing.isFavorite))
    }

    suspend fun recordSongPlayed(songId: String) {
        val existing = dao.getStatsForSong(songId) ?: SongStatsEntity(songId = songId)
        dao.upsertStats(
            existing.copy(
                playCount = existing.playCount + 1,
                lastPlayedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun saveSongPosition(songId: String, positionMs: Long) {
        val existing = dao.getStatsForSong(songId) ?: SongStatsEntity(songId = songId)
        dao.upsertStats(existing.copy(lastPositionMs = positionMs.coerceAtLeast(0L)))
    }

    suspend fun clearHistory() {
        dao.clearAllStats()
    }

    private fun ImportedTrackEntity.toSong(): Song = Song(
        id = id,
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        artworkUri = artworkPath,
        sourceFolder = sourceFolder,
        isSafImported = true,
    )
}
