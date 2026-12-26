package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.prefs.PlayerPreferences
import com.example.data.model.RepeatModeOption
import com.example.data.model.SleepTimerOption
import com.example.data.model.Song
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSec: Int = 0,
    val volumeFraction: Float = 0.7f,
    val errorMessage: String? = null,
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository,
    private val preferences: PlayerPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var controller: MediaController? = null
    private var controllerConnected = false
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedSongId: String? = null
    private var hasRestoredSession = false
    private var lastSaveTimestamp = 0L

    private val _state = MutableStateFlow(
        PlaybackUiState(volumeFraction = readSystemVolumeFraction())
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var songLookup: Map<String, Song> = emptyMap()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying, errorMessage = null) }
            if (isPlaying) {
                startPositionTicker()
            } else {
                persistCurrentPosition()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
            }
            if (playbackState == Player.STATE_READY) {
                syncFromPlayer()
            }
            if (playbackState == Player.STATE_ENDED) {
                if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                    cancelSleepTimer()
                    controller?.pause()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                controller?.pause()
                cancelSleepTimer()
            }
            syncFromPlayer()
            val songId = mediaItem?.mediaId ?: return
            if (songId != lastRecordedSongId) {
                lastRecordedSongId = songId
                scope.launch(Dispatchers.IO) {
                    repository.recordSongPlayed(songId)
                    persistPlaybackSnapshot()
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            scope.launch(Dispatchers.IO) { preferences.setShuffleEnabled(shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = repeatMode.toOption()
            _state.update { it.copy(repeatMode = mapped) }
            scope.launch(Dispatchers.IO) { preferences.setRepeatMode(mapped) }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Could not play this audio file. Format may be unsupported or file was moved.",
                )
            }
        }
    }

    fun connect() {
        if (controllerConnected) return
        controllerConnected = true
        val token = SessionToken(context, ComponentName(context, CletusPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(playerListener)
                    scope.launch {
                        val saved = preferences.getStoredPlaybackSnapshot()
                        mediaController.shuffleModeEnabled = saved.shuffleEnabled
                        mediaController.repeatMode = saved.repeatMode.toMedia3Mode()
                        _state.update {
                            it.copy(
                                shuffleEnabled = saved.shuffleEnabled,
                                repeatMode = saved.repeatMode,
                                volumeFraction = readSystemVolumeFraction(),
                            )
                        }
                        if (mediaController.mediaItemCount > 0) {
                            syncFromPlayer()
                            startPositionTicker()
                        } else if (songLookup.isNotEmpty() && !hasRestoredSession) {
                            restoreLastSession(songLookup)
                        }
                    }
                }.onFailure {
                    controllerConnected = false
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun updateSongCatalog(songs: List<Song>) {
        songLookup = songs.associateBy { it.id }
        if (!hasRestoredSession && songs.isNotEmpty()) {
            val player = controller
            if (player == null || player.mediaItemCount == 0) {
                scope.launch { restoreLastSession(songLookup) }
            }
        }
        // Keep queue metadata fresh (e.g., after SAF scan or artwork update)
        _state.update { current ->
            val refreshedQueue = current.queue.mapNotNull { old -> songLookup[old.id] ?: old }
            val refreshedCurrent = current.currentSong?.let { songLookup[it.id] ?: it }
            current.copy(queue = refreshedQueue, currentSong = refreshedCurrent)
        }
    }

    private suspend fun restoreLastSession(catalog: Map<String, Song>) {
        if (hasRestoredSession) return
        val saved = preferences.getStoredPlaybackSnapshot()
        if (!saved.autoResume) {
            hasRestoredSession = true
            return
        }
        val restoredQueue = saved.lastQueueIds.mapNotNull { catalog[it] }
        val targetSong = saved.lastSongId?.let { catalog[it] }
        if (restoredQueue.isEmpty() && targetSong == null) return
        hasRestoredSession = true

        val finalQueue = if (restoredQueue.isNotEmpty()) restoredQueue else listOfNotNull(targetSong)
        val startIndex = targetSong?.let { s -> finalQueue.indexOfFirst { it.id == s.id }.takeIf { it >= 0 } } ?: 0
        val startSong = finalQueue.getOrNull(startIndex) ?: return

        _state.update {
            it.copy(
                queue = finalQueue,
                currentIndex = startIndex,
                currentSong = startSong,
                positionMs = saved.lastPositionMs.coerceIn(0L, startSong.durationMs.coerceAtLeast(0L)),
                durationMs = startSong.durationMs,
            )
        }

        controller?.let { player ->
            if (player.mediaItemCount == 0) {
                player.setMediaItems(finalQueue.map { it.toMediaItem() }, startIndex, saved.lastPositionMs)
                player.prepare()
                player.pause()
                lastRecordedSongId = startSong.id
            }
        }
    }

    fun playSong(song: Song, queue: List<Song>) {
        val effectiveQueue = if (queue.isNotEmpty()) queue else listOf(song)
        val index = effectiveQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        hasRestoredSession = true

        _state.update {
            it.copy(
                queue = effectiveQueue,
                currentIndex = index,
                currentSong = effectiveQueue[index],
                positionMs = 0L,
                durationMs = effectiveQueue[index].durationMs,
                errorMessage = null,
            )
        }

        val player = controller
        if (player == null) {
            connect()
            scope.launch {
                repeat(20) {
                    delay(100)
                    controller?.let { ready ->
                        applyQueueAndPlay(ready, effectiveQueue, index)
                        return@launch
                    }
                }
            }
            return
        }
        applyQueueAndPlay(player, effectiveQueue, index)
    }

    private fun applyQueueAndPlay(player: MediaController, queue: List<Song>, startIndex: Int) {
        val items = queue.map { it.toMediaItem() }
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
        lastRecordedSongId = queue[startIndex].id
        startPositionTicker()
        scope.launch(Dispatchers.IO) {
            repository.recordSongPlayed(queue[startIndex].id)
            preferences.saveLastPlayback(queue[startIndex].id, 0L, queue.map { it.id })
        }
    }

    fun playQueueItemAt(index: Int) {
        val player = controller ?: return
        val q = _state.value.queue
        if (index !in q.indices) return
        player.seekToDefaultPosition(index)
        player.play()
        syncFromPlayer()
    }

    fun playNextInQueue(song: Song) {
        val player = controller
        val currentQueue = _state.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playSong(song, listOf(song))
            return
        }
        val insertAt = (_state.value.currentIndex + 1).coerceIn(0, currentQueue.size)
        currentQueue.add(insertAt, song)
        player?.addMediaItem(insertAt, song.toMediaItem())
        _state.update { it.copy(queue = currentQueue) }
        persistPlaybackSnapshot()
    }

    fun addToQueue(song: Song) {
        val player = controller
        val currentQueue = _state.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playSong(song, listOf(song))
            return
        }
        currentQueue.add(song)
        player?.addMediaItem(song.toMediaItem())
        _state.update { it.copy(queue = currentQueue) }
        persistPlaybackSnapshot()
    }

    fun removeFromQueue(index: Int) {
        val currentQueue = _state.value.queue.toMutableList()
        if (index !in currentQueue.indices) return
        currentQueue.removeAt(index)
        controller?.removeMediaItem(index)
        _state.update { state ->
            val newIdx = when {
                currentQueue.isEmpty() -> -1
                index < state.currentIndex -> state.currentIndex - 1
                index == state.currentIndex -> state.currentIndex.coerceAtMost(currentQueue.lastIndex)
                else -> state.currentIndex
            }
            state.copy(
                queue = currentQueue,
                currentIndex = newIdx,
                currentSong = currentQueue.getOrNull(newIdx),
            )
        }
        persistPlaybackSnapshot()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val currentQueue = _state.value.queue.toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices || fromIndex == toIndex) return
        val item = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, item)
        controller?.moveMediaItem(fromIndex, toIndex)
        val newCurrentIndex = controller?.currentMediaItemIndex ?: _state.value.currentIndex
        _state.update {
            it.copy(
                queue = currentQueue,
                currentIndex = newCurrentIndex,
                currentSong = currentQueue.getOrNull(newCurrentIndex),
            )
        }
        persistPlaybackSnapshot()
    }

    fun togglePlayPause() {
        val player = controller
        if (player == null) {
            val current = _state.value.currentSong ?: return
            playSong(current, _state.value.queue)
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.mediaItemCount == 0 && _state.value.currentSong != null) {
                playSong(_state.value.currentSong!!, _state.value.queue)
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            }
        }
    }

    fun seekToNext() {
        val player = controller ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (player.mediaItemCount > 0) {
            player.seekToDefaultPosition(0)
        }
        syncFromPlayer()
    }

    fun seekToPrevious() {
        val player = controller ?: return
        if (player.currentPosition > 3500L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else if (player.mediaItemCount > 0) {
            player.seekToDefaultPosition(player.mediaItemCount - 1)
        }
        syncFromPlayer()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        controller?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        scope.launch(Dispatchers.IO) { preferences.saveLastPosition(clamped) }
    }

    fun toggleShuffle() {
        val next = !_state.value.shuffleEnabled
        controller?.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
        scope.launch(Dispatchers.IO) { preferences.setShuffleEnabled(next) }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        controller?.repeatMode = next.toMedia3Mode()
        _state.update { it.copy(repeatMode = next) }
        scope.launch(Dispatchers.IO) { preferences.setRepeatMode(next) }
    }

    fun setVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetVol = (clamped * maxVol).toInt().coerceIn(0, maxVol)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        }
        controller?.volume = if (clamped > 0f) 1f else 0f
        _state.update { it.copy(volumeFraction = clamped) }
    }

    fun refreshVolume() {
        _state.update { it.copy(volumeFraction = readSystemVolumeFraction()) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingSec = 0) }
            return
        }
        val totalSeconds = (option.minutes ?: return) * 60
        _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingSec = totalSeconds) }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            controller?.pause()
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(SleepTimerOption.OFF)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun readSystemVolumeFraction(): Float {
        return runCatching {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            curVol.toFloat() / maxVol.toFloat()
        }.getOrDefault(0.7f)
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (true) {
                val player = controller
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L }
                        ?: _state.value.currentSong?.durationMs
                        ?: 0L
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = player.isPlaying,
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (player.isPlaying && now - lastSaveTimestamp > 5000L) {
                        lastSaveTimestamp = now
                        val songId = _state.value.currentSong?.id
                        scope.launch(Dispatchers.IO) {
                            preferences.saveLastPosition(pos)
                            if (songId != null) {
                                repository.saveSongPosition(songId, pos)
                            }
                        }
                    }
                    if (!player.isPlaying) {
                        break
                    }
                } else {
                    break
                }
                delay(250L)
            }
        }
    }

    private fun syncFromPlayer() {
        val player = controller ?: return
        val count = player.mediaItemCount
        val idx = player.currentMediaItemIndex.takeIf { it in 0 until count } ?: -1
        val currentId = player.currentMediaItem?.mediaId
        val queueIds = (0 until count).map { player.getMediaItemAt(it).mediaId }
        val resolvedQueue = queueIds.mapNotNull { id ->
            songLookup[id] ?: _state.value.queue.firstOrNull { it.id == id }
        }
        val resolvedCurrent = currentId?.let { id ->
            songLookup[id] ?: resolvedQueue.firstOrNull { it.id == id }
        }
        _state.update {
            it.copy(
                currentSong = resolvedCurrent,
                queue = resolvedQueue,
                currentIndex = idx,
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { d -> d > 0L } ?: resolvedCurrent?.durationMs ?: 0L,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toOption(),
            )
        }
    }

    private fun persistCurrentPosition() {
        val pos = controller?.currentPosition ?: _state.value.positionMs
        val songId = _state.value.currentSong?.id
        scope.launch(Dispatchers.IO) {
            preferences.saveLastPosition(pos)
            if (songId != null) {
                repository.saveSongPosition(songId, pos)
            }
        }
    }

    private fun persistPlaybackSnapshot() {
        val snap = _state.value
        scope.launch(Dispatchers.IO) {
            preferences.saveLastPlayback(
                songId = snap.currentSong?.id,
                positionMs = snap.positionMs,
                queueIds = snap.queue.map { it.id },
            )
        }
    }

    private fun Song.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
        artworkUri?.let { art ->
            runCatching { metadataBuilder.setArtworkUri(Uri.parse(art)) }
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun RepeatModeOption.toMedia3Mode(): Int = when (this) {
        RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
        RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
        RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun Int.toOption(): RepeatModeOption = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
        Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
        else -> RepeatModeOption.OFF
    }

    fun release() {
        positionJob?.cancel()
        sleepTimerJob?.cancel()
        persistPlaybackSnapshot()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        controllerConnected = false
    }
}
