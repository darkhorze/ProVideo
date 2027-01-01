package com.provideo.feature.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AppSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onOpenEngineSettings: () -> Unit,
    onOpenGestureSettings: () -> Unit,
    onOpenCinemaSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onOpenNetworkStreaming: () -> Unit,
    onOpenAbout: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Settings", style = MaterialTheme.typography.headlineMedium) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                SettingsRowCard(
                    icon = Icons.Outlined.Memory,
                    title = "Playback Engines",
                    subtitle = "Default: ${settings.defaultEngine.name} • HW decode: ${if (settings.hardwareDecoding) "On" else "Off"}",
                    onClick = onOpenEngineSettings
                )
                SettingsRowCard(
                    icon = Icons.Outlined.TouchApp,
                    title = "Gestures & Player",
                    subtitle = "Tap, double-tap seek, swipe brightness/volume, pinch zoom",
                    onClick = onOpenGestureSettings
                )
                SettingsRowCard(
                    icon = Icons.Outlined.Theaters,
                    title = "Cinema Experience",
                    subtitle = "Preset: ${settings.defaultCinemaPreset.displayName}",
                    onClick = onOpenCinemaSettings
                )
                SettingsRowCard(
                    icon = Icons.Outlined.Equalizer,
                    title = "Audio Equalizer & Boost",
                    subtitle = "Preset: ${settings.audioSettings.preset.displayName}",
                    onClick = onOpenEqualizer
                )
                SettingsRowCard(
                    icon = Icons.Outlined.Subtitles,
                    title = "Subtitles & OpenSubtitles",
                    subtitle = "Language: ${settings.preferredSubtitleLanguage.uppercase()} • Size: ${settings.subtitleStyle.fontSizeSp.toInt()}sp",
                    onClick = onOpenSubtitleSettings
                )
                SettingsRowCard(
                    icon = Icons.Outlined.Public,
                    title = "Network Streaming",
                    subtitle = "HTTP, HTTPS, HLS, DASH, RTSP, SMB, FTP/SFTP",
                    onClick = onOpenNetworkStreaming
                )
                SettingsRowCard(
                    icon = Icons.Outlined.Info,
                    title = "About ProVideo",
                    subtitle = "Version 1.0.0 • Licensing & Diagnostics",
                    onClick = onOpenAbout
                )
            }
        }
    }
}

@Composable
internal fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = ProVideoColors.AccentGold)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = ProVideoColors.TextPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ProVideoColors.TextTertiary)
        }
    }
}
