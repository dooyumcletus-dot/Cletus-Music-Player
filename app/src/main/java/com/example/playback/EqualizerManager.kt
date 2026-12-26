package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.example.data.local.prefs.PlayerPreferences
import com.example.data.model.AudioEffectsState
import com.example.data.model.EqBandState
import com.example.data.model.EqPreset
import com.example.data.model.defaultEqBands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EqualizerManager(private val preferences: PlayerPreferences) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    init {
        scope.launch {
            val saved = preferences.getStoredEqSnapshot()
            val baseBands = defaultEqBands().mapIndexed { idx, band ->
                band.copy(levelMb = saved.bandLevelsMb.getOrElse(idx) { 0 }.coerceIn(band.minLevelMb, band.maxLevelMb))
            }
            _state.value = AudioEffectsState(
                enabled = saved.enabled,
                selectedPreset = saved.preset,
                bands = baseBands,
                bassBoostStrength = saved.bassBoostStrength,
                virtualizerStrength = saved.virtualizerStrength,
                trebleGainMb = saved.trebleGainMb,
            )
        }
    }

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        var eqSupported = false
        var bassSupported = false
        var virtSupported = false

        try {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            eqSupported = true
            val bandRange = eq.bandLevelRange
            val minMb = bandRange.getOrNull(0)?.toInt() ?: -1500
            val maxMb = bandRange.getOrNull(1)?.toInt() ?: 1500
            val bandCount = eq.numberOfBands.toInt().coerceAtLeast(0)
            val currentLevels = _state.value.bands.map { it.levelMb }
            val hardwareBands = (0 until bandCount).map { index ->
                val centerHz = runCatching { eq.getCenterFreq(index.toShort()) / 1000 }.getOrDefault(
                    defaultEqBands().getOrNull(index)?.centerFreqHz ?: 1000,
                )
                val level = currentLevels.getOrElse(index) { 0 }.coerceIn(minMb, maxMb)
                EqBandState(
                    index = index,
                    centerFreqHz = centerHz,
                    levelMb = level,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                )
            }
            if (hardwareBands.isNotEmpty()) {
                _state.update { it.copy(bands = hardwareBands) }
            }
        } catch (_: Throwable) {
            equalizer = null
        }

        try {
            val bass = BassBoost(0, audioSessionId)
            bassBoost = bass
            bassSupported = bass.strengthSupported
        } catch (_: Throwable) {
            bassBoost = null
        }

        try {
            val virt = Virtualizer(0, audioSessionId)
            virtualizer = virt
            virtSupported = virt.strengthSupported
        } catch (_: Throwable) {
            virtualizer = null
        }

        _state.update {
            it.copy(
                isHardwareSupported = eqSupported,
                bassSupported = bassSupported,
                virtualizerSupported = virtSupported,
            )
        }
        applyAllEffects()
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        applyAllEffects()
        persistState()
    }

    fun selectPreset(preset: EqPreset) {
        _state.update { current ->
            val targetBands = current.bands.mapIndexed { idx, band ->
                val gainDb = preset.defaultGainsDb.getOrElse(idx) {
                    preset.defaultGainsDb.lastOrNull() ?: 0
                }
                val levelMb = (gainDb * 100).coerceIn(band.minLevelMb, band.maxLevelMb)
                band.copy(levelMb = levelMb)
            }
            current.copy(
                enabled = true,
                selectedPreset = preset,
                bands = targetBands,
            )
        }
        applyAllEffects()
        persistState()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        _state.update { current ->
            val updated = current.bands.map { band ->
                if (band.index == bandIndex) {
                    band.copy(levelMb = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb))
                } else {
                    band
                }
            }
            current.copy(
                enabled = true,
                selectedPreset = EqPreset.CUSTOM,
                bands = updated,
            )
        }
        applyAllEffects()
        persistState()
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.update { it.copy(enabled = true, bassBoostStrength = clamped) }
        applyBass()
        persistState()
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.update { it.copy(enabled = true, virtualizerStrength = clamped) }
        applyVirtualizer()
        persistState()
    }

    fun setTrebleGain(trebleMb: Int) {
        val clamped = trebleMb.coerceIn(-1200, 1200)
        _state.update { it.copy(enabled = true, trebleGainMb = clamped) }
        applyBands()
        persistState()
    }

    fun resetAll() {
        _state.update { current ->
            current.copy(
                selectedPreset = EqPreset.NORMAL,
                bands = current.bands.map { it.copy(levelMb = 0) },
                bassBoostStrength = 0,
                virtualizerStrength = 0,
                trebleGainMb = 0,
            )
        }
        applyAllEffects()
        persistState()
    }

    private fun applyAllEffects() {
        applyBands()
        applyBass()
        applyVirtualizer()
    }

    private fun applyBands() {
        val snapshot = _state.value
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = snapshot.enabled
            val lastIdx = snapshot.bands.lastIndex
            snapshot.bands.forEachIndexed { idx, band ->
                // Blend treble adjustment smoothly onto highest band (and half on second-highest)
                val trebleOffset = when {
                    idx == lastIdx -> snapshot.trebleGainMb
                    idx == lastIdx - 1 && lastIdx >= 2 -> snapshot.trebleGainMb / 2
                    else -> 0
                }
                val finalLevel = (band.levelMb + trebleOffset)
                    .coerceIn(band.minLevelMb, band.maxLevelMb)
                    .toShort()
                eq.setBandLevel(idx.toShort(), finalLevel)
            }
        }
    }

    private fun applyBass() {
        val snapshot = _state.value
        val bass = bassBoost ?: return
        runCatching {
            bass.enabled = snapshot.enabled && snapshot.bassBoostStrength > 0
            if (bass.strengthSupported) {
                bass.setStrength(snapshot.bassBoostStrength.toShort())
            }
        }
    }

    private fun applyVirtualizer() {
        val snapshot = _state.value
        val virt = virtualizer ?: return
        runCatching {
            virt.enabled = snapshot.enabled && snapshot.virtualizerStrength > 0
            if (virt.strengthSupported) {
                virt.setStrength(snapshot.virtualizerStrength.toShort())
            }
        }
    }

    private fun persistState() {
        val s = _state.value
        scope.launch {
            preferences.saveEqState(
                enabled = s.enabled,
                preset = s.selectedPreset,
                bandLevelsMb = s.bands.map { it.levelMb },
                bassBoostStrength = s.bassBoostStrength,
                virtualizerStrength = s.virtualizerStrength,
                trebleGainMb = s.trebleGainMb,
            )
        }
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        attachedSessionId = 0
    }
}
