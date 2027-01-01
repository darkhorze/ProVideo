package com.provideo.feature.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.EngineRuntimeState
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.TrackType
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    videoId: Long,
    uri: String,
    title: String,
    startMs: Long,
    engine: String,
    streamId: Long,
    isInPipMode: Boolean = false,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenOnlineSubtitles: (Long, String, String) -> Unit = { _, _, _ -> },
    onOpenVideoInfo: (Long) -> Unit = {},
    onRequestPip: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val snap by viewModel.playbackState.collectAsStateWithLifecycle()
    val meta by viewModel.meta.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheetKind.NONE) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var surfaceSize by remember { mutableStateOf(IntSize.Zero) }
    var hudState by remember { mutableStateOf(GestureHudState()) }
    var dragSeekOriginMs by remember { mutableLongStateOf(0L) }
    var dragSeekTargetMs by remember { mutableLongStateOf(0L) }
    var savedSpeedBeforeBoost by remember { mutableFloatStateOf(1.0f) }
    var brightnessLevel by remember { mutableFloatStateOf(0.5f) }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1).toFloat()
        )
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { picked ->
        if (picked != null) viewModel.addExternalSubtitle(picked)
    }

    LaunchedEffect(videoId, uri, startMs, engine, streamId) {
        viewModel.loadMedia(videoId, uri, title, startMs, engine, streamId)
    }

    // Apply cinema target brightness when preset changes
    LaunchedEffect(meta.cinemaEffect?.targetBrightness) {
        val target = meta.cinemaEffect?.targetBrightness ?: return@LaunchedEffect
        val lp = activity?.window?.attributes ?: return@LaunchedEffect
        lp.screenBrightness = target.coerceIn(0.05f, 1.0f)
        activity.window.attributes = lp
        brightnessLevel = target.coerceIn(0.05f, 1.0f)
    }

    // Fullscreen immersive + landscape + screen-on + clean disposal
    DisposableEffect(activity) {
        val window = activity?.window
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes?.let { lp ->
                lp.screenBrightness = prevBrightness
                window.attributes = lp
            }
            activity?.requestedOrientation = prevOrientation
            val keepBg = settings.backgroundPlaybackEnabled && snap.isPlaying
            if (keepBg && snap.activeEngine == PlaybackEngineType.LIBVLC) {
                runCatching { com.provideo.playback.session.LibVLCBackgroundService.start(context) }
            }
            viewModel.detachVideoView()
            viewModel.releaseOnExit(keepBackground = keepBg)
        }
    }

    // Auto-hide controls while playing
    val autoHideMs = meta.cinemaEffect?.autoHideControlsMs ?: settings.autoHideControlsMs
    LaunchedEffect(controlsVisible, snap.isPlaying, isScrubbing, speedMenuOpen, activeSheet, meta.isLocked) {
        if (controlsVisible && snap.isPlaying && !isScrubbing && !speedMenuOpen && activeSheet == PlayerSheetKind.NONE) {
            delay(autoHideMs.coerceIn(1500L, 10_000L))
            controlsVisible = false
        }
    }

    // Auto-clear status banner & double-tap feedback
    LaunchedEffect(meta.statusBanner) {
        if (meta.statusBanner != null) {
            delay(2800L)
            viewModel.clearStatusBanner()
        }
    }
    LaunchedEffect(hudState.doubleTapFeedback) {
        if (hudState.doubleTapFeedback != null) {
            delay(750L)
            hudState = hudState.copy(doubleTapFeedback = null)
        }
    }

    val audioTracks = remember(snap.tracks) { snap.tracks.filter { it.type == TrackType.AUDIO } }
    val subtitleTracks = remember(snap.tracks) { snap.tracks.filter { it.type == TrackType.SUBTITLE } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video surface container (Media3 PlayerView or LibVLC VLCVideoLayout)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                FrameLayout(ctx).also { viewModel.attachVideoView(it) }
            }
        )

        // Gesture Layer (disabled in PiP mode)
        if (!isInPipMode) {
            PlayerGestureLayer(
                settings = settings.gestureSettings,
                isLocked = meta.isLocked,
                sizeState = surfaceSize,
                onSizeChanged = { surfaceSize = it },
                onSingleTap = {
                    if (settings.gestureSettings.singleTapToggleControls || meta.isLocked) {
                        controlsVisible = !controlsVisible
                    }
                },
                onDoubleTapLeft = {
                    val ms = settings.gestureSettings.doubleTapSeekSeconds * 1000L
                    viewModel.seekBy(-ms)
                    hudState = hudState.copy(doubleTapFeedback = "-${settings.gestureSettings.doubleTapSeekSeconds}s")
                },
                onDoubleTapCenter = {
                    viewModel.togglePlayPause()
                    hudState = hudState.copy(doubleTapFeedback = if (snap.isPlaying) "Paused" else "Playing")
                },
                onDoubleTapRight = {
                    val ms = settings.gestureSettings.doubleTapSeekSeconds * 1000L
                    viewModel.seekBy(ms)
                    hudState = hudState.copy(doubleTapFeedback = "+${settings.gestureSettings.doubleTapSeekSeconds}s")
                },
                onLongPressStart = {
                    savedSpeedBeforeBoost = snap.playbackSpeed
                    val boost = settings.gestureSettings.longPressSpeed.coerceIn(1.5f, 4.0f)
                    viewModel.setPlaybackSpeed(boost)
                    hudState = hudState.copy(
                        kind = ActiveGestureKind.SPEED_BOOST,
                        label = "${FormatUtils.formatSpeed(boost)} Speed Boost"
                    )
                },
                onLongPressEnd = {
                    if (hudState.kind == ActiveGestureKind.SPEED_BOOST) {
                        viewModel.setPlaybackSpeed(savedSpeedBeforeBoost)
                        hudState = GestureHudState()
                    }
                },
                onHorizontalSeekStart = {
                    dragSeekOriginMs = snap.positionMs
                    dragSeekTargetMs = snap.positionMs
                },
                onHorizontalSeekDelta = { deltaMs ->
                    val dur = snap.durationMs.coerceAtLeast(1L)
                    dragSeekTargetMs = (dragSeekTargetMs + deltaMs).coerceIn(0L, dur)
                    val offsetSec = (dragSeekTargetMs - dragSeekOriginMs) / 1000L
                    val sign = if (offsetSec >= 0) "+" else ""
                    hudState = hudState.copy(
                        kind = ActiveGestureKind.HORIZONTAL_SEEK,
                        label = "${FormatUtils.formatDuration(dragSeekTargetMs)}  ($sign${offsetSec}s)",
                        progressFraction = dragSeekTargetMs.toFloat() / dur.toFloat()
                    )
                },
                onHorizontalSeekCommit = {
                    viewModel.seekTo(dragSeekTargetMs)
                },
                onBrightnessDragStart = {
                    val current = activity?.window?.attributes?.screenBrightness ?: 0.5f
                    brightnessLevel = if (current in 0f..1f) current else 0.5f
                },
                onBrightnessDelta = { delta ->
                    brightnessLevel = (brightnessLevel + delta).coerceIn(0.02f, 1.0f)
                    activity?.window?.attributes?.let { lp ->
                        lp.screenBrightness = brightnessLevel
                        activity.window.attributes = lp
                    }
                    hudState = hudState.copy(
                        kind = ActiveGestureKind.BRIGHTNESS,
                        label = "${(brightnessLevel * 100).toInt()}%",
                        progressFraction = brightnessLevel
                    )
                },
                onVolumeDragStart = {
                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
                },
                onVolumeDelta = { delta ->
                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                    val newVol = (volumeFraction * max).toInt().coerceIn(0, max)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                    hudState = hudState.copy(
                        kind = ActiveGestureKind.VOLUME,
                        label = "${(volumeFraction * 100).toInt()}%",
                        progressFraction = volumeFraction
                    )
                },
                onPinchZoom = { mult ->
                    val nextScale = (meta.customScale * mult).coerceIn(0.75f, 3.0f)
                    viewModel.setAspectRatio(AspectRatioMode.CUSTOM, nextScale)
                    hudState = hudState.copy(
                        kind = ActiveGestureKind.PINCH_ZOOM,
                        label = "Zoom ${(nextScale * 100).toInt()}%"
                    )
                },
                onTwoFingerResetZoom = {
                    viewModel.setAspectRatio(AspectRatioMode.ORIGINAL, 1.0f)
                    hudState = hudState.copy(doubleTapFeedback = "Zoom Reset")
                },
                onDragEnded = {
                    if (hudState.kind != ActiveGestureKind.SPEED_BOOST) {
                        hudState = GestureHudState()
                    }
                }
            )
        }

        // Buffering spinner
        if (snap.state == EngineRuntimeState.PREPARING || snap.state == EngineRuntimeState.BUFFERING) {
            CircularProgressIndicator(
                color = ProVideoColors.AccentGold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
            )
        }

        // Error card with optional engine switch button
        snap.error?.let { err ->
            Surface(
                color = ProVideoColors.SurfaceElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(err.title, style = MaterialTheme.typography.titleLarge, color = ProVideoColors.AccentCrimson)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(err.message, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary)
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        err.suggestFallbackTo?.let { alt ->
                            Button(
                                onClick = { viewModel.switchEngine(alt) },
                                colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentTeal, contentColor = ProVideoColors.OnAccent)
                            ) {
                                Text("Try ${alt.name}")
                            }
                        }
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent)
                        ) {
                            Text("Back")
                        }
                    }
                }
            }
        }

        // Skip Intro / Skip Outro quick action button
        if (!isInPipMode && !meta.isLocked) {
            val sp = meta.skipPoints
            val introStart = sp?.introStartMs
            val introEnd = sp?.introEndMs
            val outroStart = sp?.outroStartMs
            val showSkipIntro = introStart != null && introEnd != null &&
                snap.positionMs in introStart..introEnd
            val showSkipOutro = outroStart != null && snap.durationMs > 0L &&
                snap.positionMs >= outroStart && snap.positionMs < snap.durationMs - 1_500L

            if (showSkipIntro) {
                Button(
                    onClick = { viewModel.seekTo(introEnd) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProVideoColors.SurfaceElevated.copy(alpha = 0.88f),
                        contentColor = ProVideoColors.AccentGold
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = 92.dp)
                ) {
                    Text("Skip Intro", fontWeight = FontWeight.SemiBold)
                }
            } else if (showSkipOutro) {
                Button(
                    onClick = { viewModel.seekTo(snap.durationMs) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProVideoColors.SurfaceElevated.copy(alpha = 0.88f),
                        contentColor = ProVideoColors.AccentGold
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = 92.dp)
                ) {
                    Text("Skip Outro", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Gesture HUD Pill
        if (!isInPipMode && (hudState.kind != ActiveGestureKind.NONE || hudState.doubleTapFeedback != null)) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (hudState.kind) {
                            ActiveGestureKind.BRIGHTNESS -> Icon(Icons.Rounded.BrightnessMedium, null, tint = ProVideoColors.AccentGold)
                            ActiveGestureKind.VOLUME -> Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeUp, null, tint = ProVideoColors.AccentTeal)
                            ActiveGestureKind.SPEED_BOOST -> Icon(Icons.Rounded.FastForward, null, tint = ProVideoColors.AccentAmber)
                            else -> Unit
                        }
                        if (hudState.kind != ActiveGestureKind.NONE && hudState.kind != ActiveGestureKind.HORIZONTAL_SEEK && hudState.kind != ActiveGestureKind.PINCH_ZOOM) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = hudState.doubleTapFeedback ?: hudState.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    hudState.progressFraction?.let { frac ->
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { frac.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .width(140.dp)
                                .height(4.dp),
                            color = if (hudState.kind == ActiveGestureKind.VOLUME) ProVideoColors.AccentTeal else ProVideoColors.AccentGold,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            }
        }

        // Status Toast Banner
        meta.statusBanner?.takeIf { !isInPipMode }?.let { msg ->
            Surface(
                color = ProVideoColors.SurfaceElevated.copy(alpha = 0.9f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp)
            ) {
                Text(
                    text = msg,
                    color = ProVideoColors.AccentGold,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Controls Overlay (hidden in PiP)
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (meta.isLocked) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(24.dp)
                            .clickable { viewModel.setLocked(false) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock", tint = ProVideoColors.AccentGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tap to Unlock", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                val minimalCinema = meta.cinemaPreset == CinemaPreset.CINEMA_DARK || meta.cinemaPreset == CinemaPreset.PURE_IMMERSION
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snap.currentTitle.ifBlank { meta.resolvedTitle },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(
                                    text = snap.activeEngine.name,
                                    containerColor = ProVideoColors.AccentGold.copy(alpha = 0.22f),
                                    contentColor = ProVideoColors.AccentGold
                                )
                                if (meta.cinemaPreset != CinemaPreset.OFF) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    BadgePill(
                                        text = meta.cinemaPreset.displayName,
                                        containerColor = ProVideoColors.AccentTeal.copy(alpha = 0.22f),
                                        contentColor = ProVideoColors.AccentTeal
                                    )
                                }
                                if (snap.videoWidth > 0 && snap.videoHeight > 0 && !minimalCinema) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "${snap.videoWidth}×${snap.videoHeight}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ProVideoColors.TextSecondary
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { activeSheet = PlayerSheetKind.CINEMA_PRESET }) {
                            Icon(
                                Icons.Rounded.Theaters,
                                contentDescription = "Cinema mode",
                                tint = if (meta.cinemaPreset != CinemaPreset.OFF) ProVideoColors.AccentGold else Color.White
                            )
                        }
                        IconButton(onClick = { activeSheet = PlayerSheetKind.ENGINE_SWITCH }) {
                            Icon(Icons.Rounded.Memory, contentDescription = "Switch engine", tint = Color.White)
                        }
                        if (!minimalCinema) {
                            IconButton(onClick = onRequestPip) {
                                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                            }
                            if (meta.resolvedVideoId > 0L) {
                                IconButton(onClick = { onOpenVideoInfo(meta.resolvedVideoId) }) {
                                    Icon(Icons.Rounded.Info, contentDescription = "Video info", tint = Color.White)
                                }
                            }
                        }
                    }

                    // Center transport controls
                    val centerButtonSize = if (meta.cinemaPreset == CinemaPreset.HOME_THEATRE) 84.dp else 72.dp
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.seekBy(-10_000L) },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(
                            onClick = { viewModel.togglePlayPause() },
                            modifier = Modifier
                                .size(centerButtonSize)
                                .background(ProVideoColors.AccentGold, CircleShape)
                        ) {
                            Icon(
                                imageVector = if (snap.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (snap.isPlaying) "Pause" else "Play",
                                tint = ProVideoColors.OnAccent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.seekBy(10_000L) },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }

                    // Bottom Scrubber & Action Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)))
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        val duration = snap.durationMs.coerceAtLeast(1L)
                        val displayFraction = if (isScrubbing) scrubFraction else (snap.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        val displayPos = if (isScrubbing) (scrubFraction * duration).toLong() else snap.positionMs

                        Slider(
                            value = displayFraction,
                            onValueChange = {
                                isScrubbing = true
                                scrubFraction = it
                            },
                            onValueChangeFinished = {
                                viewModel.seekTo((scrubFraction * duration).toLong())
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = ProVideoColors.AccentGold,
                                activeTrackColor = ProVideoColors.AccentGold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${FormatUtils.formatDuration(displayPos)} / ${FormatUtils.formatDuration(snap.durationMs)}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.setLocked(true) }) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Lock screen", tint = Color.White)
                                }
                                IconButton(onClick = { activeSheet = PlayerSheetKind.AUDIO_TRACKS }) {
                                    Icon(Icons.Rounded.Audiotrack, contentDescription = "Audio tracks", tint = Color.White)
                                }
                                IconButton(onClick = { activeSheet = PlayerSheetKind.SUBTITLES }) {
                                    Icon(Icons.Rounded.Subtitles, contentDescription = "Subtitles", tint = Color.White)
                                }
                                IconButton(onClick = { activeSheet = PlayerSheetKind.ASPECT_RATIO }) {
                                    Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White)
                                }
                                IconButton(onClick = { activeSheet = PlayerSheetKind.SKIP_POINTS }) {
                                    Icon(Icons.Rounded.SkipNext, contentDescription = "Skip points", tint = Color.White)
                                }
                                Box {
                                    IconButton(onClick = { speedMenuOpen = true }) {
                                        Icon(Icons.Rounded.Speed, contentDescription = "Speed", tint = Color.White)
                                    }
                                    DropdownMenu(expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                                        listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { speed ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        FormatUtils.formatSpeed(speed),
                                                        color = if (snap.playbackSpeed == speed) ProVideoColors.AccentGold else ProVideoColors.TextPrimary
                                                    )
                                                },
                                                onClick = { viewModel.setPlaybackSpeed(speed); speedMenuOpen = false }
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        activity?.requestedOrientation =
                                            if (activity?.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                            } else {
                                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                            }
                                    }
                                ) {
                                    Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (activeSheet) {
        PlayerSheetKind.AUDIO_TRACKS -> AudioTracksSheet(
            tracks = audioTracks,
            audioDelayMs = snap.audioDelayMs,
            supportsAudioDelay = viewModel.capabilities.supportsAudioDelay,
            onSelectTrack = viewModel::selectAudioTrack,
            onAdjustDelay = viewModel::setAudioDelay,
            onOpenEqualizer = onOpenEqualizer,
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.SUBTITLES -> SubtitlesSheet(
            tracks = subtitleTracks,
            subtitleDelayMs = snap.subtitleDelayMs,
            supportsSubtitleDelay = viewModel.capabilities.supportsSubtitleDelay,
            supportsAssStyling = viewModel.capabilities.supportsAssStyling,
            onSelectTrack = viewModel::selectSubtitleTrack,
            onAdjustDelay = viewModel::setSubtitleDelay,
            onLoadLocalSubtitle = { subtitlePicker.launch(arrayOf("*/*")) },
            onOpenOnlineSubtitles = {
                onOpenOnlineSubtitles(meta.resolvedVideoId, meta.resolvedTitle, meta.resolvedUri)
            },
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.ASPECT_RATIO -> AspectRatioSheet(
            current = meta.aspectRatio,
            onSelect = { viewModel.setAspectRatio(it) },
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.ENGINE_SWITCH -> EngineSwitchSheet(
            activeEngine = snap.activeEngine,
            availableEngines = viewModel.availableEngines().ifEmpty { listOf(PlaybackEngineType.MEDIA3) },
            capabilities = viewModel.capabilities,
            onSelectEngine = viewModel::switchEngine,
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.CINEMA_PRESET -> CinemaPresetSheet(
            current = meta.cinemaPreset,
            onSelect = viewModel::setCinemaPreset,
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.SKIP_POINTS -> SkipPointsSheet(
            skipPoints = meta.skipPoints,
            currentPositionMs = snap.positionMs,
            onSetIntroStart = viewModel::saveIntroSkipStart,
            onSetIntroEnd = viewModel::saveIntroSkipEnd,
            onSetOutroStart = viewModel::saveOutroSkipStart,
            onDismiss = { activeSheet = PlayerSheetKind.NONE }
        )
        PlayerSheetKind.NONE -> Unit
    }
}
