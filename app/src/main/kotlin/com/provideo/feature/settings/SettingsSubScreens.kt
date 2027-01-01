package com.provideo.feature.settings

import android.os.Build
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.AppThemeMode
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.VideoItem
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.VideoLibraryRepository
import com.provideo.feature.cinema.ToggleRow
import com.provideo.playback.manager.PlaybackCapabilityManager
import com.provideo.playback.manager.PlaybackEngineManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackEngineSettingsScreen(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    capabilityManager: PlaybackCapabilityManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val media3Caps = capabilityManager.media3Capabilities
    val vlcCaps = capabilityManager.libVlcCapabilities
    val vlcAvailable = capabilityManager.isLibVlcAvailable()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text("Playback Engines", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Default Engine", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackEngineType.entries.forEach { engine ->
                        FilterChip(
                            selected = settings.defaultEngine == engine,
                            onClick = { scope.launch { settingsRepository.update { it.copy(defaultEngine = engine) } } },
                            label = { Text(engine.name) }
                        )
                    }
                }
            }

            item {
                ToggleRow(
                    title = "Automatic engine fallback",
                    subtitle = "Switch automatically to the alternate engine on decoder/format error",
                    checked = settings.autoFallbackEnabled,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(autoFallbackEnabled = v) } } }
                )
                ToggleRow(
                    title = "Hardware decoding",
                    subtitle = "Prefer device hardware decoders for battery and 4K efficiency",
                    checked = settings.hardwareDecoding,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(hardwareDecoding = v) } } }
                )
                ToggleRow(
                    title = "Software decoding fallback",
                    subtitle = "Allow software decoders when hardware cannot decode a codec",
                    checked = settings.softwareDecodingFallback,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(softwareDecodingFallback = v) } } }
                )
                ToggleRow(
                    title = "Background playback",
                    subtitle = "Keep audio playing via MediaSessionService / LibVLC foreground service",
                    checked = settings.backgroundPlaybackEnabled,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(backgroundPlaybackEnabled = v) } } }
                )
                ToggleRow(
                    title = "Auto Picture-in-Picture",
                    subtitle = "Enter floating PiP window automatically when leaving the player",
                    checked = settings.autoPipEnabled,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(autoPipEnabled = v) } } }
                )
                ToggleRow(
                    title = "Resume playback automatically",
                    checked = settings.resumePlayback,
                    onCheckedChange = { v -> scope.launch { settingsRepository.update { it.copy(resumePlayback = v) } } }
                )
                Text("LibVLC Network Caching: ${settings.vlcNetworkCachingMs} ms", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = settings.vlcNetworkCachingMs.toFloat(),
                    onValueChange = { ms -> scope.launch { settingsRepository.update { it.copy(vlcNetworkCachingMs = (ms / 100f).toInt() * 100) } } },
                    valueRange = 300f..6000f
                )
                Text("Theme Mode", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.AMOLED_DARK,
                        onClick = { scope.launch { settingsRepository.update { it.copy(themeMode = AppThemeMode.AMOLED_DARK) } } },
                        label = { Text("AMOLED Black") }
                    )
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.DARK,
                        onClick = { scope.launch { settingsRepository.update { it.copy(themeMode = AppThemeMode.DARK) } } },
                        label = { Text("Soft Dark") }
                    )
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Detected Engine Capabilities", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        CapabilityLine("LibVLC Runtime", if (vlcAvailable) "Available" else "Missing")
                        CapabilityLine("HLS / DASH / RTSP", "Media3: Yes • LibVLC: Yes")
                        CapabilityLine("SMB / FTP / SFTP", "Media3: ${yn(media3Caps.supportsSmb)} • LibVLC: ${yn(vlcCaps.supportsSmb)}")
                        CapabilityLine("Full ASS/SSA Styling", "Media3: ${yn(media3Caps.supportsAssStyling)} • LibVLC: ${yn(vlcCaps.supportsAssStyling)}")
                        CapabilityLine("Live A/V Delay Sync", "Media3: ${yn(media3Caps.supportsSubtitleDelay)} • LibVLC: ${yn(vlcCaps.supportsSubtitleDelay)}")
                        CapabilityLine("Equalizer Bands", "Media3: ${media3Caps.equalizerBands} • LibVLC: ${vlcCaps.equalizerBands}")
                        CapabilityLine("Speed Range", "0.25x – 4.0x")
                    }
                }
            }
        }
    }
}

private fun yn(flag: Boolean) = if (flag) "Yes" else "No"

@Composable
private fun CapabilityLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextPrimary, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureSettingsScreen(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val g = settings.gestureSettings

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text("Gesture Controls", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                ToggleRow("Single tap to toggle controls", checked = g.singleTapToggleControls) { v -> scope.launch { settingsRepository.updateGestures { it.copy(singleTapToggleControls = v) } } }
                ToggleRow("Double tap center to play/pause", checked = g.doubleTapPlayPause) { v -> scope.launch { settingsRepository.updateGestures { it.copy(doubleTapPlayPause = v) } } }
                ToggleRow("Double tap left/right to seek", checked = g.doubleTapSeek) { v -> scope.launch { settingsRepository.updateGestures { it.copy(doubleTapSeek = v) } } }
                ToggleRow("Vertical swipe left for brightness", checked = g.verticalLeftBrightness) { v -> scope.launch { settingsRepository.updateGestures { it.copy(verticalLeftBrightness = v) } } }
                ToggleRow("Vertical swipe right for volume", checked = g.verticalRightVolume) { v -> scope.launch { settingsRepository.updateGestures { it.copy(verticalRightVolume = v) } } }
                ToggleRow("Horizontal swipe for timeline seek", checked = g.horizontalSeek) { v -> scope.launch { settingsRepository.updateGestures { it.copy(horizontalSeek = v) } } }
                ToggleRow("Long press for temporary speed boost", checked = g.longPressSpeedBoost) { v -> scope.launch { settingsRepository.updateGestures { it.copy(longPressSpeedBoost = v) } } }
                ToggleRow("Pinch to zoom video", checked = g.pinchZoom) { v -> scope.launch { settingsRepository.updateGestures { it.copy(pinchZoom = v) } } }
                ToggleRow("Two-finger vertical swipe resets zoom", checked = g.twoFingerVerticalZoomReset) { v -> scope.launch { settingsRepository.updateGestures { it.copy(twoFingerVerticalZoomReset = v) } } }
                ToggleRow("Haptic feedback", checked = g.hapticsEnabled) { v -> scope.launch { settingsRepository.updateGestures { it.copy(hapticsEnabled = v) } } }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Double-tap seek step: ${g.doubleTapSeekSeconds}s", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = g.doubleTapSeekSeconds == sec,
                            onClick = { scope.launch { settingsRepository.updateGestures { it.copy(doubleTapSeekSeconds = sec) } } },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Long-press boost speed: ${FormatUtils.formatSpeed(g.longPressSpeed)}", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { sp ->
                        FilterChip(
                            selected = g.longPressSpeed == sp,
                            onClick = { scope.launch { settingsRepository.updateGestures { it.copy(longPressSpeed = sp) } } },
                            label = { Text(FormatUtils.formatSpeed(sp)) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoInfoScreen(
    video: VideoItem?,
    onBack: () -> Unit,
    onPlayWithEngine: (VideoItem, PlaybackEngineType) -> Unit,
    onSearchSubtitles: (VideoItem) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text("Video Information", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        if (video == null) {
            Text("Video record not found.", modifier = Modifier.padding(padding).padding(20.dp), color = ProVideoColors.TextSecondary)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard), shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(video.title, style = MaterialTheme.typography.headlineMedium, color = ProVideoColors.TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (video.resolutionLabel.isNotBlank()) BadgePill(video.resolutionLabel, contentColor = ProVideoColors.AccentGold)
                                BadgePill(video.source.name, contentColor = ProVideoColors.AccentTeal)
                            }
                            CapabilityLine("File name", video.fileName)
                            CapabilityLine("Folder", video.folderName)
                            CapabilityLine("Duration", FormatUtils.formatDuration(video.durationMs))
                            CapabilityLine("File size", FormatUtils.formatFileSize(video.sizeBytes))
                            CapabilityLine("Dimensions", if (video.width > 0) "${video.width} × ${video.height}" else "Unknown")
                            CapabilityLine("MIME type", video.mimeType)
                            CapabilityLine("Saved position", FormatUtils.formatDuration(video.lastPositionMs))
                            CapabilityLine("Completed", if (video.completed) "Yes" else "No")
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onPlayWithEngine(video, PlaybackEngineType.MEDIA3) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Media3")
                        }
                        Button(
                            onClick = { onPlayWithEngine(video, PlaybackEngineType.LIBVLC) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentTeal, contentColor = ProVideoColors.OnAccent)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("LibVLC")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { onSearchSubtitles(video) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Search Online Subtitles")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    libraryRepository: VideoLibraryRepository,
    engineManager: PlaybackEngineManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheBytes by remember {
        mutableLongStateOf(context.cacheDir.resolve("video_thumbnails").walkTopDown().filter { it.isFile }.sumOf { it.length() })
    }
    var actionNote by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text("About ProVideo", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ProVideo 1.0.0", style = MaterialTheme.typography.headlineMedium, color = ProVideoColors.AccentGold)
                        Text("Native Kotlin + Jetpack Compose AMOLED video player with dual playback engines (AndroidX Media3 ExoPlayer & LibVLC), Cinema Experience Mode, advanced gestures, subtitles, equalizer, background playback, PiP, and network streaming.", style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Diagnostics & Storage", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        CapabilityLine("Android Version", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                        CapabilityLine("Available Engines", engineManager.availableEngines().joinToString(", ") { it.name })
                        CapabilityLine("Thumbnail Cache", FormatUtils.formatFileSize(cacheBytes))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            context.cacheDir.resolve("video_thumbnails").deleteRecursively()
                                        }
                                        cacheBytes = 0L
                                        actionNote = "Thumbnail cache cleared."
                                    }
                                }
                            ) { Text("Clear Cache") }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        val removed = libraryRepository.validateAndPruneMissingVideos()
                                        actionNote = "Removed $removed missing record${if (removed == 1) "" else "s"}."
                                    }
                                }
                            ) { Text("Prune Missing") }
                        }
                        actionNote?.let { Text(it, color = ProVideoColors.AccentTeal, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Open-Source & Licensing", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        Text("• AndroidX Media3, Room, Hilt, Compose, DataStore, Coil, Retrofit, OkHttp: Apache License 2.0.", style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                        Text("• LibVLC (`org.videolan.android:libvlc-all`): GNU LGPL v2.1. Release distribution must comply with LGPL v2.1 relinking and notice requirements.", style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                        Text("• OpenSubtitles REST API: Requires a backend proxy or user-supplied personal API key; no private keys are bundled.", style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                        Text("• Audio processing uses Android AudioEffect APIs and LibVLC equalizer. No Dolby Atmos or DTS licensing is claimed.", style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                    }
                }
            }
        }
    }
}
