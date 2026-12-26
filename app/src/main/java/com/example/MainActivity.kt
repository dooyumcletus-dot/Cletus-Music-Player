package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.playback.CletusPlaybackService
import com.example.ui.CletusMusicApp
import com.example.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var openPlayerTrigger by mutableIntStateOf(0)
    private var externalAudioUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            CletusMusicApp(
                viewModel = viewModel,
                openPlayerTrigger = openPlayerTrigger,
                externalAudioUri = externalAudioUri,
                onExternalAudioHandled = { externalAudioUri = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(CletusPlaybackService.EXTRA_OPEN_PLAYER, false)) {
            openPlayerTrigger++
        }
        if (intent.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                externalAudioUri = uri
            }
        }
    }
}
