package com.provideo.feature.equalizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EqPreset
import com.provideo.feature.cinema.ToggleRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    viewModel: EqualizerViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val audio = state.audioSettings
    var showSafetyDialog by remember { mutableStateOf(false) }
    var pendingBoostMb by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            containerColor = ProVideoColors.SurfaceElevated,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ProVideoColors.AccentAmber) },
            title = { Text("Hearing & Speaker Safety Warning") },
            text = { Text("Boosting volume above +6 dB can damage hearing (especially on headphones) or distort device speakers. Gain is capped at +15 dB with clipping protection recommended.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setLoudnessGain(pendingBoostMb, acknowledged = true)
                        showSafetyDialog = false
                    }
                ) {
                    Text("Understand & Apply", color = ProVideoColors.AccentGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSafetyDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = ProVideoColors.SurfaceElevated,
            title = { Text("Save Custom EQ Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameDraft,
                    onValueChange = { presetNameDraft = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveCustomPreset(presetNameDraft)
                        presetNameDraft = ""
                        showSaveDialog = false
                    }
                ) {
                    Text("Save", color = ProVideoColors.AccentGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Audio Equalizer", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.activeEngine.name} • ${state.bands.size}-band EQ",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProVideoColors.TextSecondary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSaveDialog = true }) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save preset", tint = ProVideoColors.AccentGold)
                    }
                    IconButton(onClick = viewModel::resetAll) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset equalizer", tint = ProVideoColors.TextSecondary)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Enable Audio Processing", style = MaterialTheme.typography.titleMedium)
                            Text("Hardware/engine support varies by device", style = MaterialTheme.typography.labelMedium, color = ProVideoColors.TextSecondary)
                        }
                        Switch(checked = audio.enabled, onCheckedChange = viewModel::setEnabled)
                    }
                }
            }

            item {
                Text("Presets", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EqPreset.entries.filter { it != EqPreset.CUSTOM }) { preset ->
                        FilterChip(
                            selected = audio.preset == preset,
                            onClick = { viewModel.selectPreset(preset) },
                            label = { Text(preset.displayName) }
                        )
                    }
                }
            }

            if (state.customPresets.isNotEmpty()) {
                item {
                    Text("Custom Presets", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.customPresets, key = { it.id }) { custom ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.applyCustomPreset(custom) },
                                label = { Text(custom.name) },
                                trailingIcon = {
                                    IconButton(onClick = { viewModel.deleteCustomPreset(custom.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete preset")
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Equalizer Bands
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Equalizer Bands", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        Spacer(modifier = Modifier.height(8.dp))
                        state.bands.forEach { band ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    FormatUtils.formatFrequency(band.centerFreqHz),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ProVideoColors.TextSecondary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Slider(
                                    value = band.levelMb.toFloat(),
                                    onValueChange = { viewModel.setBandLevel(band.index, it.toInt()) },
                                    valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = ProVideoColors.AccentGold,
                                        activeTrackColor = ProVideoColors.AccentGold
                                    )
                                )
                                Text(
                                    FormatUtils.formatDbFromMillibel(band.levelMb),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ProVideoColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Audio Boost & Enhancements
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Boost & Sound Shaping", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)

                        Text("Audio Gain Boost: ${FormatUtils.formatDbFromMillibel(audio.loudnessGainMb)} (max +15 dB)", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = audio.loudnessGainMb.toFloat(),
                            onValueChange = { raw ->
                                val mb = raw.toInt()
                                if (mb > AudioSettings.WARNING_GAIN_THRESHOLD_MB && !audio.hearingSafetyAcknowledged) {
                                    pendingBoostMb = mb
                                    showSafetyDialog = true
                                } else {
                                    viewModel.setLoudnessGain(mb)
                                }
                            },
                            valueRange = 0f..AudioSettings.MAX_SAFE_GAIN_MB.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = if (audio.loudnessGainMb > AudioSettings.WARNING_GAIN_THRESHOLD_MB) ProVideoColors.AccentAmber else ProVideoColors.AccentTeal,
                                activeTrackColor = if (audio.loudnessGainMb > AudioSettings.WARNING_GAIN_THRESHOLD_MB) ProVideoColors.AccentAmber else ProVideoColors.AccentTeal
                            )
                        )

                        Text("Bass Enhancement: ${audio.bassBoostStrength / 10}%", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = audio.bassBoostStrength.toFloat(),
                            onValueChange = { viewModel.setBassBoost(it.toInt()) },
                            valueRange = 0f..1000f
                        )

                        Text("Vocal / Dialogue Clarity: ${audio.vocalBoostStrength / 10}%", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = audio.vocalBoostStrength.toFloat(),
                            onValueChange = { viewModel.setVocalBoost(it.toInt()) },
                            valueRange = 0f..1000f
                        )

                        Text("Treble Adjustment: ${FormatUtils.formatDbFromMillibel(audio.trebleGainMb)}", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = audio.trebleGainMb.toFloat(),
                            onValueChange = { viewModel.setTreble(it.toInt()) },
                            valueRange = -600f..600f
                        )

                        if (state.supportsVirtualizer) {
                            Text("Android Virtualizer (simulated width, not Dolby/DTS): ${audio.virtualizerStrength / 10}%", style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = audio.virtualizerStrength.toFloat(),
                                onValueChange = { viewModel.setVirtualizer(it.toInt()) },
                                valueRange = 0f..1000f
                            )
                        }

                        if (state.supportsAudioDelay) {
                            Text("Audio Sync Delay: ${FormatUtils.formatDelayMs(audio.audioDelayMs)}", style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = audio.audioDelayMs.toFloat(),
                                onValueChange = { viewModel.setAudioDelay((it / 50f).toLong() * 50L) },
                                valueRange = -5000f..5000f
                            )
                        } else {
                            Text(
                                "Audio sync delay requires the LibVLC playback engine.",
                                style = MaterialTheme.typography.labelMedium,
                                color = ProVideoColors.TextSecondary
                            )
                        }

                        ToggleRow(
                            title = "Clipping protection",
                            subtitle = "Caps peak boost headroom to prevent distortion",
                            checked = audio.clippingProtectionEnabled,
                            onCheckedChange = viewModel::setClippingProtection
                        )
                        ToggleRow(
                            title = "Night mode",
                            subtitle = "Reduces deep bass booms and lifts quiet dialogue",
                            checked = audio.nightModeEnabled,
                            onCheckedChange = viewModel::setNightMode
                        )
                        ToggleRow(
                            title = "Headphone profile",
                            subtitle = "Gentle stereo width where device supports Virtualizer",
                            checked = audio.headphoneProfileEnabled,
                            onCheckedChange = viewModel::setHeadphoneProfile
                        )
                    }
                }
            }
        }
    }
}
