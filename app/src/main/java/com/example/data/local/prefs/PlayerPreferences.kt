package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EqPreset
import com.example.data.model.RepeatModeOption
import com.example.data.model.SortOrder
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.playerDataStore: DataStore<Preferences> by preferencesDataStore(name = "cletus_prefs")

data class StoredPlaybackState(
    val lastSongId: String? = null,
    val lastPositionMs: Long = 0L,
    val lastQueueIds: List<String> = emptyList(),
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val autoResume: Boolean = true,
)

data class StoredEqState(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.NORMAL,
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val trebleGainMb: Int = 0,
)

data class StoredThemeState(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.VIOLET_BLUE,
    val sortOrder: SortOrder = SortOrder.TITLE_ASC,
)

class PlayerPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val AUTO_RESUME = booleanPreferencesKey("auto_resume")
        val LAST_SONG_ID = stringPreferencesKey("last_song_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val VIRTUALIZER = intPreferencesKey("virtualizer_strength")
        val TREBLE_GAIN = intPreferencesKey("treble_gain_mb")
    }

    val themeFlow: Flow<StoredThemeState> = context.playerDataStore.data.map { prefs ->
        StoredThemeState(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
            accentPalette = runCatching { AccentPalette.valueOf(prefs[Keys.ACCENT_PALETTE] ?: "") }.getOrDefault(AccentPalette.VIOLET_BLUE),
            sortOrder = runCatching { SortOrder.valueOf(prefs[Keys.SORT_ORDER] ?: "") }.getOrDefault(SortOrder.TITLE_ASC),
        )
    }

    val playbackFlow: Flow<StoredPlaybackState> = context.playerDataStore.data.map { prefs ->
        StoredPlaybackState(
            lastSongId = prefs[Keys.LAST_SONG_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastQueueIds = prefs[Keys.LAST_QUEUE_IDS]
                ?.split("|")
                ?.filter { it.isNotBlank() }
                ?: emptyList(),
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = runCatching { RepeatModeOption.valueOf(prefs[Keys.REPEAT_MODE] ?: "") }
                .getOrDefault(RepeatModeOption.OFF),
            autoResume = prefs[Keys.AUTO_RESUME] ?: true,
        )
    }

    val eqFlow: Flow<StoredEqState> = context.playerDataStore.data.map { prefs ->
        val parsedBands = prefs[Keys.EQ_BAND_LEVELS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(0, 0, 0, 0, 0)
        StoredEqState(
            enabled = prefs[Keys.EQ_ENABLED] ?: false,
            preset = runCatching { EqPreset.valueOf(prefs[Keys.EQ_PRESET] ?: "") }.getOrDefault(EqPreset.NORMAL),
            bandLevelsMb = parsedBands,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            virtualizerStrength = prefs[Keys.VIRTUALIZER] ?: 0,
            trebleGainMb = prefs[Keys.TREBLE_GAIN] ?: 0,
        )
    }

    suspend fun getStoredPlaybackSnapshot(): StoredPlaybackState = playbackFlow.first()
    suspend fun getStoredEqSnapshot(): StoredEqState = eqFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.playerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.playerDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setSortOrder(order: SortOrder) {
        context.playerDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setAutoResume(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.AUTO_RESUME] = enabled }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeOption) {
        context.playerDataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun saveLastPlayback(songId: String?, positionMs: Long, queueIds: List<String>) {
        context.playerDataStore.edit { prefs ->
            if (songId != null) {
                prefs[Keys.LAST_SONG_ID] = songId
            }
            prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.LAST_QUEUE_IDS] = queueIds.take(250).joinToString("|")
        }
    }

    suspend fun saveLastPosition(positionMs: Long) {
        context.playerDataStore.edit { it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L) }
    }

    suspend fun saveEqState(
        enabled: Boolean,
        preset: EqPreset,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
        virtualizerStrength: Int,
        trebleGainMb: Int,
    ) {
        context.playerDataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = enabled
            prefs[Keys.EQ_PRESET] = preset.name
            prefs[Keys.EQ_BAND_LEVELS] = bandLevelsMb.joinToString(",")
            prefs[Keys.BASS_BOOST] = bassBoostStrength.coerceIn(0, 1000)
            prefs[Keys.VIRTUALIZER] = virtualizerStrength.coerceIn(0, 1000)
            prefs[Keys.TREBLE_GAIN] = trebleGainMb.coerceIn(-1200, 1200)
        }
    }
}
