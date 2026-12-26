package com.example

import android.app.Application
import com.example.data.local.db.CletusDatabase
import com.example.data.local.prefs.PlayerPreferences
import com.example.data.repository.MusicRepository
import com.example.data.scanner.AudioScanner
import com.example.playback.EqualizerManager
import com.example.playback.PlaybackController

class AppContainer(application: Application) {
    val database: CletusDatabase = CletusDatabase.getInstance(application)
    val preferences: PlayerPreferences = PlayerPreferences(application)
    val scanner: AudioScanner = AudioScanner(application)
    val repository: MusicRepository = MusicRepository(database.musicDao(), scanner)
    val equalizerManager: EqualizerManager = EqualizerManager(preferences)
    val playbackController: PlaybackController = PlaybackController(application, repository, preferences)
}

class CletusApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
