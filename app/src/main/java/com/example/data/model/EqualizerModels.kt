package com.example.data.model

import androidx.compose.runtime.Immutable

enum class EqPreset(val label: String, val defaultGainsDb: List<Int>) {
    NORMAL("Normal", listOf(0, 0, 0, 0, 0)),
    ROCK("Rock", listOf(5, 3, -1, 3, 5)),
    POP("Pop", listOf(-1, 2, 5, 3, -1)),
    JAZZ("Jazz", listOf(4, 2, -2, 2, 5)),
    CLASSICAL("Classical", listOf(5, 3, -1, 3, 4)),
    DANCE("Dance", listOf(6, 4, 1, 2, 4)),
    HIP_HOP("Hip-Hop", listOf(6, 4, 0, 1, 3)),
    CUSTOM("Custom", listOf(0, 0, 0, 0, 0)),
}

@Immutable
data class EqBandState(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
) {
    val freqLabel: String
        get() = if (centerFreqHz >= 1000) {
            val khz = centerFreqHz / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
        } else {
            "$centerFreqHz Hz"
        }

    val dbValue: Float get() = levelMb / 100f
}

@Immutable
data class AudioEffectsState(
    val enabled: Boolean = false,
    val selectedPreset: EqPreset = EqPreset.NORMAL,
    val bands: List<EqBandState> = defaultEqBands(),
    val bassBoostStrength: Int = 0, // 0..1000
    val virtualizerStrength: Int = 0, // 0..1000
    val trebleGainMb: Int = 0, // -1200..1200
    val isHardwareSupported: Boolean = true,
    val bassSupported: Boolean = true,
    val virtualizerSupported: Boolean = true,
)

fun defaultEqBands(): List<EqBandState> = listOf(
    EqBandState(index = 0, centerFreqHz = 60, levelMb = 0),
    EqBandState(index = 1, centerFreqHz = 230, levelMb = 0),
    EqBandState(index = 2, centerFreqHz = 910, levelMb = 0),
    EqBandState(index = 3, centerFreqHz = 3600, levelMb = 0),
    EqBandState(index = 4, centerFreqHz = 14000, levelMb = 0),
)
