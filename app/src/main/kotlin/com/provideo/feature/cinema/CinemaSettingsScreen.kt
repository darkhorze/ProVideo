package com.provideo.feature.cinema

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.CinemaConfig
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.repository.SettingsRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaSettingsScreen(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onResumeLastCinema: (videoId: Long, positionMs: Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val cinema = settings.cinemaConfig

    fun updateCinema(transform: (CinemaConfig) -> CinemaConfig) {
        scope.launch { settingsRepository.updateCinema(transform) }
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
                title = { Text("Cinema Experience Mode", style = MaterialTheme.typography.titleLarge) }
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
            if (cinema.lastCinemaVideoId != null && cinema.lastCinemaVideoId!! > 0L) {
                item {
                    Button(
                        onClick = { onResumeLastCinema(cinema.lastCinemaVideoId!!, cinema.lastCinemaPositionMs) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Text("Resume Previous Cinema Session (${FormatUtils.formatDuration(cinema.lastCinemaPositionMs)})", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            item {
                Text("Default Cinema Preset", style = MaterialTheme.typography.titleLarge)
            }

            items(CinemaPreset.entries) { preset ->
                val selected = settings.defaultCinemaPreset == preset
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                settingsRepository.update {
                                    it.copy(
                                        defaultCinemaPreset = preset,
                                        cinemaConfig = it.cinemaConfig.copy(preset = preset)
                                    )
                                }
                            }
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) ProVideoColors.AccentGold.copy(alpha = 0.14f) else ProVideoColors.SurfaceCard
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                preset.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) ProVideoColors.AccentGold else ProVideoColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(preset.description, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = ProVideoColors.AccentGold)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Cinema Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AspectRatioMode.entries) { mode ->
                        FilterChip(
                            selected = cinema.aspectRatio == mode,
                            onClick = { updateCinema { it.copy(aspectRatio = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            item {
                Text("Cinema Subtitle Style", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = cinema.subtitleStyle.textColorHex == 0xFFFFFFFFL,
                        onClick = { updateCinema { it.copy(subtitleStyle = SubtitleStyle.CinemaWhite) } },
                        label = { Text("Cinema White") }
                    )
                    FilterChip(
                        selected = cinema.subtitleStyle.textColorHex == 0xFFFFD54FL,
                        onClick = { updateCinema { it.copy(subtitleStyle = SubtitleStyle.CinemaYellow) } },
                        label = { Text("Cinema Yellow") }
                    )
                }
            }

            item {
                Text("Cinema Audio Profile", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(EqPreset.CINEMA, EqPreset.NIGHT, EqPreset.VOCAL, EqPreset.HEADPHONE, EqPreset.NORMAL)) { preset ->
                        FilterChip(
                            selected = cinema.audioPreset == preset,
                            onClick = { updateCinema { it.copy(audioPreset = preset) } },
                            label = { Text(preset.displayName) }
                        )
                    }
                }
                Text(
                    "Uses Android audio effects / LibVLC equalizer. Does not claim licensed Dolby Atmos or DTS.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ProVideoColors.TextTertiary
                )
            }

            item {
                ToggleRow(
                    title = "Auto-landscape orientation",
                    checked = cinema.autoLandscape,
                    onCheckedChange = { v -> updateCinema { it.copy(autoLandscape = v) } }
                )
                ToggleRow(
                    title = "Keep screen always on",
                    checked = cinema.keepScreenOn,
                    onCheckedChange = { v -> updateCinema { it.copy(keepScreenOn = v) } }
                )
                ToggleRow(
                    title = "Theatre lock protection on start",
                    checked = cinema.theatreLockEnabled,
                    onCheckedChange = { v -> updateCinema { it.copy(theatreLockEnabled = v) } }
                )
                ToggleRow(
                    title = "Auto cinema brightness",
                    checked = cinema.autoBrightnessEnabled,
                    onCheckedChange = { v -> updateCinema { it.copy(autoBrightnessEnabled = v) } }
                )
                if (cinema.autoBrightnessEnabled) {
                    Text("Brightness level: ${(cinema.cinemaBrightness * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = cinema.cinemaBrightness,
                        onValueChange = { b -> updateCinema { it.copy(cinemaBrightness = b) } },
                        valueRange = 0.1f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentGold, activeTrackColor = ProVideoColors.AccentGold)
                    )
                }
                Text("Control auto-hide delay: ${cinema.autoHideControlsMs / 1000.0}s", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = cinema.autoHideControlsMs.toFloat(),
                    onValueChange = { ms -> updateCinema { it.copy(autoHideControlsMs = (ms / 500f).toLong() * 500L) } },
                    valueRange = 1500f..6000f,
                    colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentGold, activeTrackColor = ProVideoColors.AccentGold)
                )
            }
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ProVideoColors.TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
