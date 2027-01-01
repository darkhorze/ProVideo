package com.provideo.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.SkipPoints
import com.provideo.domain.model.TrackInfo

enum class PlayerSheetKind {
    NONE,
    AUDIO_TRACKS,
    SUBTITLES,
    ASPECT_RATIO,
    ENGINE_SWITCH,
    CINEMA_PRESET,
    SKIP_POINTS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTracksSheet(
    tracks: List<TrackInfo>,
    audioDelayMs: Long,
    supportsAudioDelay: Boolean,
    onSelectTrack: (String) -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onOpenEqualizer: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Audio Tracks", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onDismiss(); onOpenEqualizer() }) {
                    Text("Equalizer", color = ProVideoColors.AccentGold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (tracks.isEmpty()) {
                Text("No selectable audio tracks reported yet.", color = ProVideoColors.TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(tracks, key = { it.id }) { track ->
                        SheetOptionRow(
                            title = track.label,
                            subtitle = listOfNotNull(track.codec, track.bitrate?.let { "${it / 1000} kbps" }).joinToString(" • ").ifBlank { null },
                            selected = track.isSelected,
                            onClick = { onSelectTrack(track.id); onDismiss() }
                        )
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ProVideoColors.BorderSubtle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Audio Sync Delay", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (supportsAudioDelay) FormatUtils.formatDelayMs(audioDelayMs)
                        else "Switch to LibVLC for live audio delay",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ProVideoColors.TextSecondary
                    )
                }
                if (supportsAudioDelay) {
                    Row {
                        TextButton(onClick = { onAdjustDelay(audioDelayMs - 50L) }) { Text("-50ms") }
                        TextButton(onClick = { onAdjustDelay(0L) }) { Text("0") }
                        TextButton(onClick = { onAdjustDelay(audioDelayMs + 50L) }) { Text("+50ms") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitlesSheet(
    tracks: List<TrackInfo>,
    subtitleDelayMs: Long,
    supportsSubtitleDelay: Boolean,
    supportsAssStyling: Boolean,
    onSelectTrack: (String?) -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onLoadLocalSubtitle: () -> Unit,
    onOpenOnlineSubtitles: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Subtitles", style = MaterialTheme.typography.titleLarge)
            if (!supportsAssStyling) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Note: Full ASS/SSA styled rendering is supported on the LibVLC engine.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ProVideoColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onDismiss(); onLoadLocalSubtitle() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Local file")
                }
                Button(
                    onClick = { onDismiss(); onOpenOnlineSubtitles() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Online")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            SheetOptionRow(
                title = "Off (Disable Subtitles)",
                subtitle = null,
                selected = tracks.none { it.isSelected },
                onClick = { onSelectTrack(null); onDismiss() }
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(tracks, key = { it.id }) { track ->
                    SheetOptionRow(
                        title = track.label,
                        subtitle = if (track.isExternal) "External" else "Embedded",
                        selected = track.isSelected,
                        onClick = { onSelectTrack(track.id); onDismiss() }
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ProVideoColors.BorderSubtle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Subtitle Delay", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (supportsSubtitleDelay) FormatUtils.formatDelayMs(subtitleDelayMs)
                        else "Switch to LibVLC for live subtitle sync",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ProVideoColors.TextSecondary
                    )
                }
                if (supportsSubtitleDelay) {
                    Row {
                        TextButton(onClick = { onAdjustDelay(subtitleDelayMs - 100L) }) { Text("-0.1s") }
                        TextButton(onClick = { onAdjustDelay(0L) }) { Text("0") }
                        TextButton(onClick = { onAdjustDelay(subtitleDelayMs + 100L) }) { Text("+0.1s") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AspectRatioSheet(
    current: AspectRatioMode,
    onSelect: (AspectRatioMode) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Aspect Ratio & Framing", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            AspectRatioMode.entries.forEach { mode ->
                SheetOptionRow(
                    title = mode.label,
                    subtitle = when (mode) {
                        AspectRatioMode.ORIGINAL -> "Preserve source ratio with black letterbox bars"
                        AspectRatioMode.FIT -> "Fit inside screen without cropping"
                        AspectRatioMode.FILL -> "Stretch to fill screen"
                        AspectRatioMode.ZOOM -> "Crop edges to fill display"
                        AspectRatioMode.RATIO_16_9 -> "Widescreen 16:9 cinema frame"
                        AspectRatioMode.RATIO_21_9 -> "Ultrawide 21:9 letterbox frame"
                        AspectRatioMode.RATIO_2_35_1 -> "Anamorphic 2.35:1 cinema scope"
                        AspectRatioMode.CUSTOM -> "Use pinch-to-zoom scaling"
                    },
                    selected = current == mode,
                    onClick = { onSelect(mode); onDismiss() }
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineSwitchSheet(
    activeEngine: PlaybackEngineType,
    availableEngines: List<PlaybackEngineType>,
    capabilities: PlaybackCapabilities,
    onSelectEngine: (PlaybackEngineType) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Playback Engine", style = MaterialTheme.typography.titleLarge)
            Text(
                "Switching preserves position, speed, and language preferences.",
                style = MaterialTheme.typography.bodyMedium,
                color = ProVideoColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            availableEngines.forEach { engine ->
                val title = if (engine == PlaybackEngineType.MEDIA3) "Media3 ExoPlayer (Default)" else "LibVLC Engine"
                val desc = if (engine == PlaybackEngineType.MEDIA3) {
                    "Smooth hardware playback, MediaSession, HLS/DASH/RTSP"
                } else {
                    "Broad codec/container support, full ASS subtitles, live A/V delay, SMB/FTP/SFTP, 10-band EQ"
                }
                SheetOptionRow(
                    title = title,
                    subtitle = desc,
                    selected = activeEngine == engine,
                    onClick = { onSelectEngine(engine); onDismiss() }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = ProVideoColors.SurfaceCard,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BadgePill(
                        text = if (capabilities.supportsAssStyling) "ASS Styling" else "Basic Subs",
                        contentColor = if (capabilities.supportsAssStyling) ProVideoColors.AccentTeal else ProVideoColors.TextSecondary
                    )
                    BadgePill(
                        text = if (capabilities.supportsSubtitleDelay) "Live Delay" else "No Delay",
                        contentColor = if (capabilities.supportsSubtitleDelay) ProVideoColors.AccentTeal else ProVideoColors.TextSecondary
                    )
                    BadgePill(
                        text = "${capabilities.equalizerBands}-band EQ",
                        contentColor = ProVideoColors.AccentGold
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaPresetSheet(
    current: CinemaPreset,
    onSelect: (CinemaPreset) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Cinema Experience Mode", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            CinemaPreset.entries.forEach { preset ->
                SheetOptionRow(
                    title = preset.displayName,
                    subtitle = preset.description,
                    selected = current == preset,
                    onClick = { onSelect(preset); onDismiss() }
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkipPointsSheet(
    skipPoints: SkipPoints?,
    currentPositionMs: Long,
    onSetIntroStart: () -> Unit,
    onSetIntroEnd: () -> Unit,
    onSetOutroStart: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ProVideoColors.SurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Manual Intro & Outro Skip Points", style = MaterialTheme.typography.titleLarge)
            Text(
                "Current position: ${FormatUtils.formatDuration(currentPositionMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = ProVideoColors.AccentGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onSetIntroStart, modifier = Modifier.fillMaxWidth()) {
                Text("Set Intro Start (${skipPoints?.introStartMs?.let(FormatUtils::formatDuration) ?: "Not set"})")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onSetIntroEnd, modifier = Modifier.fillMaxWidth()) {
                Text("Set Intro End (${skipPoints?.introEndMs?.let(FormatUtils::formatDuration) ?: "Not set"})")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onSetOutroStart, modifier = Modifier.fillMaxWidth()) {
                Text("Set Outro Start (${skipPoints?.outroStartMs?.let(FormatUtils::formatDuration) ?: "Not set"})")
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SheetOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) ProVideoColors.AccentGold else ProVideoColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ProVideoColors.TextSecondary
                )
            }
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = ProVideoColors.AccentGold)
        }
    }
}
