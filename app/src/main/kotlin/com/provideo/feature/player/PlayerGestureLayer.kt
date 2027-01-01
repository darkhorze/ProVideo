package com.provideo.feature.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.provideo.domain.model.GestureSettings
import kotlin.math.abs

enum class ActiveGestureKind {
    NONE,
    HORIZONTAL_SEEK,
    BRIGHTNESS,
    VOLUME,
    SPEED_BOOST,
    PINCH_ZOOM
}

data class GestureHudState(
    val kind: ActiveGestureKind = ActiveGestureKind.NONE,
    val label: String = "",
    val progressFraction: Float? = null,
    val doubleTapFeedback: String? = null
)

/**
 * Conflict-free gesture overlay supporting:
 * - Single tap: toggle controls
 * - Double tap left/center/right: rewind / play-pause / forward
 * - Vertical left swipe: brightness
 * - Vertical right swipe: volume
 * - Horizontal swipe: timeline seek
 * - Long press: temporary 2x (configurable) speed boost
 * - Pinch: zoom video
 * - Two-finger vertical swipe (optional): reset zoom to fit
 */
@Composable
fun PlayerGestureLayer(
    settings: GestureSettings,
    isLocked: Boolean,
    sizeState: IntSize,
    onSizeChanged: (IntSize) -> Unit,
    onSingleTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onHorizontalSeekStart: () -> Unit,
    onHorizontalSeekDelta: (deltaMs: Long) -> Unit,
    onHorizontalSeekCommit: () -> Unit,
    onBrightnessDragStart: () -> Unit,
    onBrightnessDelta: (fractionDelta: Float) -> Unit,
    onVolumeDragStart: () -> Unit,
    onVolumeDelta: (fractionDelta: Float) -> Unit,
    onPinchZoom: (scaleMultiplier: Float) -> Unit,
    onTwoFingerResetZoom: () -> Unit,
    onDragEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val touchSlopPx = with(density) { 18.dp.toPx() }

    val currentSettings by rememberUpdatedState(settings)
    val locked by rememberUpdatedState(isLocked)
    val viewSize by rememberUpdatedState(sizeState)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged(onSizeChanged)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        onSingleTap()
                    },
                    onDoubleTap = { offset ->
                        if (locked) return@detectTapGestures
                        val w = viewSize.width.coerceAtLeast(1).toFloat()
                        val fraction = offset.x / w
                        when {
                            fraction < 0.33f && currentSettings.doubleTapSeek -> {
                                if (currentSettings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDoubleTapLeft()
                            }
                            fraction > 0.67f && currentSettings.doubleTapSeek -> {
                                if (currentSettings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDoubleTapRight()
                            }
                            currentSettings.doubleTapPlayPause -> {
                                if (currentSettings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDoubleTapCenter()
                            }
                        }
                    },
                    onLongPress = {
                        if (locked || !currentSettings.longPressSpeedBoost) return@detectTapGestures
                        if (currentSettings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressStart()
                    },
                    onPress = {
                        val released = tryAwaitRelease()
                        if (released) onLongPressEnd() else onLongPressEnd()
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (locked) return@awaitEachGesture

                    val startX = down.position.x
                    val startY = down.position.y
                    val width = viewSize.width.coerceAtLeast(1).toFloat()
                    val height = viewSize.height.coerceAtLeast(1).toFloat()
                    var axisLocked: ActiveGestureKind = ActiveGestureKind.NONE
                    var lastX = startX
                    var lastY = startY
                    var twoFingerAccumDy = 0f

                    do {
                        val event = awaitPointerEvent()
                        val activePointers = event.changes.filter { it.pressed }
                        if (activePointers.size >= 2) {
                            if (currentSettings.pinchZoom) {
                                val zoomChange = event.calculateZoom()
                                if (abs(zoomChange - 1f) > 0.01f) {
                                    axisLocked = ActiveGestureKind.PINCH_ZOOM
                                    onPinchZoom(zoomChange)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                            if (currentSettings.twoFingerVerticalZoomReset) {
                                val avgY = activePointers.map { it.position.y }.average().toFloat()
                                val prevAvgY = activePointers.map { it.previousPosition.y }.average().toFloat()
                                twoFingerAccumDy += (avgY - prevAvgY)
                                if (abs(twoFingerAccumDy) > touchSlopPx * 4f) {
                                    onTwoFingerResetZoom()
                                    twoFingerAccumDy = 0f
                                }
                            }
                            continue
                        }

                        if (activePointers.size == 1 && axisLocked != ActiveGestureKind.PINCH_ZOOM) {
                            val change = activePointers.first()
                            val curX = change.position.x
                            val curY = change.position.y
                            val totalDx = curX - startX
                            val totalDy = curY - startY

                            if (axisLocked == ActiveGestureKind.NONE) {
                                if (abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy) * 1.25f) {
                                    if (currentSettings.horizontalSeek) {
                                        axisLocked = ActiveGestureKind.HORIZONTAL_SEEK
                                        onHorizontalSeekStart()
                                    }
                                } else if (abs(totalDy) > touchSlopPx && abs(totalDy) > abs(totalDx) * 1.25f) {
                                    val isLeftHalf = startX < width / 2f
                                    if (isLeftHalf && currentSettings.verticalLeftBrightness) {
                                        axisLocked = ActiveGestureKind.BRIGHTNESS
                                        onBrightnessDragStart()
                                    } else if (!isLeftHalf && currentSettings.verticalRightVolume) {
                                        axisLocked = ActiveGestureKind.VOLUME
                                        onVolumeDragStart()
                                    }
                                }
                            }

                            when (axisLocked) {
                                ActiveGestureKind.HORIZONTAL_SEEK -> {
                                    val dx = curX - lastX
                                    // Full screen width swipe ≈ 90 seconds scrub
                                    val deltaMs = (dx / width * 90_000f).toLong()
                                    if (deltaMs != 0L) onHorizontalSeekDelta(deltaMs)
                                    change.consume()
                                }
                                ActiveGestureKind.BRIGHTNESS -> {
                                    val dy = lastY - curY
                                    val frac = dy / (height * 0.72f)
                                    if (abs(frac) > 0.002f) onBrightnessDelta(frac)
                                    change.consume()
                                }
                                ActiveGestureKind.VOLUME -> {
                                    val dy = lastY - curY
                                    val frac = dy / (height * 0.72f)
                                    if (abs(frac) > 0.002f) onVolumeDelta(frac)
                                    change.consume()
                                }
                                else -> Unit
                            }
                            lastX = curX
                            lastY = curY
                        }
                    } while (event.changes.any { it.pressed })

                    if (axisLocked == ActiveGestureKind.HORIZONTAL_SEEK) {
                        onHorizontalSeekCommit()
                    }
                    if (axisLocked != ActiveGestureKind.NONE) {
                        onDragEnded()
                    }
                }
            }
    )
}
