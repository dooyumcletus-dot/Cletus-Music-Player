package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CletusApplication
import com.example.data.local.db.SongStatsEntity
import com.example.data.local.prefs.StoredThemeState
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.AudioEffectsState
import com.example.data.model.EqPreset
import com.example.data.model.PlaylistWithSongs
import com.example.data.model.SleepTimerOption
import com.example.data.model.Song
import com.example.data.model.SortOrder
import com.example.playback.PlaybackUiState
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CletusApplication).container
    private val repository = container.repository
    private val preferences = container.preferences
    val playback = container.playbackController
    val equalizer = container.equalizerManager

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val themeState: StateFlow<StoredThemeState> = preferences.themeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StoredThemeState())

    val autoResume: StateFlow<Boolean> = preferences.playbackFlow
        .combine(MutableStateFlow(Unit)) { p, _ -> p.autoResume }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val allSongs: StateFlow<List<Song>> = repository.allSongs
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredSortedSongs: StateFlow<List<Song>> = combine(
        repository.allSongs,
        _searchQuery,
        themeState,
    ) { songs, query, theme ->
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            songs
        } else {
            songs.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        when (theme.sortOrder) {
            SortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST_ASC -> filtered.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortOrder.ALBUM_ASC -> filtered.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }))
            SortOrder.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAddedSec }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<Album>> = repository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<Artist>> = repository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithSongs>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<Song>> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = repository.favoriteSongIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val recentlyPlayed: StateFlow<List<Song>> = repository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayed: StateFlow<List<Song>> = repository.mostPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val statsMap: StateFlow<Map<String, SongStatsEntity>> = repository.statsMap
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val isScanning: StateFlow<Boolean> = repository.isScanning
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val eqState: StateFlow<AudioEffectsState> = equalizer.state

    init {
        playback.connect()
        viewModelScope.launch {
            allSongs.collect { songs ->
                playback.updateSongCatalog(songs)
            }
        }
    }

    fun onPermissionUpdated(granted: Boolean, triggerScan: Boolean = true) {
        _hasAudioPermission.value = granted
        if (granted && triggerScan) {
            rescanLibrary(silent = true)
        }
    }

    fun rescanLibrary(silent: Boolean = false) {
        viewModelScope.launch {
            val count = repository.rescanDeviceAudio()
            if (!silent) {
                val msg = if (count == 0) "No audio files found on device storage." else "Scanned $count tracks."
                _toastMessage.tryEmit(msg)
            }
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importAudioUris(uris)
            if (imported.isNotEmpty()) {
                _toastMessage.tryEmit("Imported ${imported.size} track${if (imported.size == 1) "" else "s"}.")
                if (playbackState.value.currentSong == null) {
                    playback.playSong(imported.first(), imported)
                }
            } else {
                _toastMessage.tryEmit("No supported audio files could be imported.")
            }
        }
    }

    fun openExternalAudioUri(uri: Uri) {
        viewModelScope.launch {
            val imported = repository.importAudioUris(listOf(uri))
            if (imported.isNotEmpty()) {
                playback.playSong(imported.first(), imported)
            }
        }
    }

    fun importAudioFolder(treeUri: Uri) {
        viewModelScope.launch {
            val count = repository.importAudioFolder(treeUri)
            _toastMessage.tryEmit(
                if (count > 0) "Added $count tracks from folder." else "No supported audio files found in folder."
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch { preferences.setSortOrder(order) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { preferences.setAccentPalette(palette) }
    }

    fun setAutoResume(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoResume(enabled) }
    }

    fun playSong(song: Song, queue: List<Song>) {
        playback.playSong(song, queue)
    }

    fun shuffleAndPlay(songs: List<Song>) {
        if (songs.isEmpty()) return
        val shuffled = songs.shuffled()
        playback.playSong(shuffled.first(), shuffled)
        if (!playbackState.value.shuffleEnabled) {
            playback.toggleShuffle()
        }
    }

    fun toggleFavorite(songId: String) {
        viewModelScope.launch { repository.toggleFavorite(songId) }
    }

    fun createPlaylist(name: String, initialSongId: String? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (id > 0L) {
                if (initialSongId != null) {
                    repository.addSongToPlaylist(id, initialSongId)
                    _toastMessage.tryEmit("Created \"$name\" and added track.")
                } else {
                    _toastMessage.tryEmit("Created playlist \"$name\".")
                }
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
            _toastMessage.tryEmit("Renamed playlist to \"$newName\".")
        }
    }

    fun deletePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _toastMessage.tryEmit("Deleted \"$name\".")
        }
    }

    fun addSongToPlaylist(playlistId: Long, playlistName: String, songId: String) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, songId)
            _toastMessage.tryEmit("Added to \"$playlistName\".")
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
            _toastMessage.tryEmit("Removed from playlist.")
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        playback.setSleepTimer(option)
        val msg = if (option == SleepTimerOption.OFF) "Sleep timer turned off." else "Sleep timer: ${option.label}."
        _toastMessage.tryEmit(msg)
    }

    fun playNext(song: Song) {
        playback.playNextInQueue(song)
        _toastMessage.tryEmit("Playing \"${song.title}\" next.")
    }

    fun addToQueue(song: Song) {
        playback.addToQueue(song)
        _toastMessage.tryEmit("Added \"${song.title}\" to queue.")
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _toastMessage.tryEmit("Cleared play history and counts.")
        }
    }

    fun setEqEnabled(enabled: Boolean) = equalizer.setEnabled(enabled)
    fun selectEqPreset(preset: EqPreset) = equalizer.selectPreset(preset)
    fun setEqBandLevel(index: Int, levelMb: Int) = equalizer.setBandLevel(index, levelMb)
    fun setBassBoost(strength: Int) = equalizer.setBassBoost(strength)
    fun setVirtualizer(strength: Int) = equalizer.setVirtualizer(strength)
    fun setTrebleGain(trebleMb: Int) = equalizer.setTrebleGain(trebleMb)
    fun resetEq() = equalizer.resetAll()
}
