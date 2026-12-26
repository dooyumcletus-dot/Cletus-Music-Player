package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioEffectsState
import com.example.data.model.EqPreset
import com.example.ui.theme.CletusThemeExtras
import java.util.Locale

@Composable
fun EqualizerScreen(
    eqState: AudioEffectsState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onTrebleChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onReset: () -> Unit,
    contentPadding: PaddingValues,
) {
    val colors = CletusThemeExtras.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("equalizer_screen"),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 100.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Master Switch Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Equalizer", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (eqState.enabled) "Active · ${eqState.selectedPreset.label}" else "Bypassed (Flat response)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = eqState.enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("eq_master_switch"),
                    )
                }
            }
        }

        // Frequency Response Curve Visualizer
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "FREQUENCY CURVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                    ) {
                        val midY = size.height / 2f
                        // Center 0 dB line
                        drawLine(
                            color = ColorGridLine,
                            start = Offset(0f, midY),
                            end = Offset(size.width, midY),
                            strokeWidth = 2f,
                        )
                        val bands = eqState.bands
                        if (bands.size >= 2) {
                            val stepX = size.width / (bands.size - 1).toFloat()
                            val points = bands.mapIndexed { idx, band ->
                                val range = (band.maxLevelMb - band.minLevelMb).coerceAtLeast(1).toFloat()
                                val normalized = if (eqState.enabled) {
                                    (band.levelMb - band.minLevelMb) / range
                                } else {
                                    0.5f
                                }
                                Offset(
                                    x = idx * stepX,
                                    y = size.height - (normalized * (size.height - 20f) + 10f),
                                )
                            }

                            val linePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 0 until points.lastIndex) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }

                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(size.width, size.height)
                                lineTo(0f, size.height)
                                close()
                            }

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        colors.accentStart.copy(alpha = 0.35f),
                                        colors.accentEnd.copy(alpha = 0.04f),
                                    )
                                ),
                            )
                            drawPath(
                                path = linePath,
                                brush = colors.accentGradient,
                                style = Stroke(width = 6f, cap = StrokeCap.Round),
                            )
                            points.forEach { pt ->
                                drawCircle(
                                    color = colors.accentStart,
                                    radius = 9f,
                                    center = pt,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Preset Chips
        item {
            Text("Presets", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqPreset.entries) { preset ->
                    FilterChip(
                        selected = eqState.selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}"),
                    )
                }
            }
        }

        // EQ Band Sliders
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("${eqState.bands.size}-Band Equalizer", style = MaterialTheme.typography.titleMedium)
                    eqState.bands.forEach { band ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = band.freqLabel,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(56.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Slider(
                                value = band.levelMb.toFloat(),
                                onValueChange = { onBandLevelChange(band.index, it.toInt()) },
                                valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = String.format(Locale.US, "%+.0f dB", band.dbValue),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(54.dp),
                            )
                        }
                    }
                }
            }
        }

        // Bass Boost, Treble, Virtualizer
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Sound Enhancement", style = MaterialTheme.typography.titleMedium)

                    EffectSliderRow(
                        title = "Bass Boost",
                        valueLabel = "${(eqState.bassBoostStrength / 10)}%",
                        value = eqState.bassBoostStrength.toFloat(),
                        valueRange = 0f..1000f,
                        onValueChange = { onBassBoostChange(it.toInt()) },
                        testTag = "eq_bass_slider",
                    )

                    EffectSliderRow(
                        title = "Treble Adjustment",
                        valueLabel = String.format(Locale.US, "%+.1f dB", eqState.trebleGainMb / 100f),
                        value = eqState.trebleGainMb.toFloat(),
                        valueRange = -1200f..1200f,
                        onValueChange = { onTrebleChange(it.toInt()) },
                        testTag = "eq_treble_slider",
                    )

                    EffectSliderRow(
                        title = "3D Virtualizer",
                        valueLabel = "${(eqState.virtualizerStrength / 10)}%",
                        value = eqState.virtualizerStrength.toFloat(),
                        valueRange = 0f..1000f,
                        onValueChange = { onVirtualizerChange(it.toInt()) },
                        testTag = "eq_virtualizer_slider",
                    )

                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Reset All Effects")
                    }
                }
            }
        }
    }
}

private val ColorGridLine = androidx.compose.ui.graphics.Color(0x339EA5C4)

@Composable
private fun EffectSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
