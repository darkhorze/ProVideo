package com.provideo.playback.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.provideo.playback.manager.PlaybackEngineManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground playback service providing equivalent persistent notification controls,
 * audio focus management, and background survival for the LibVLC engine.
 */
@AndroidEntryPoint
class LibVLCBackgroundService : Service() {

    @Inject
    lateinit var engineManager: PlaybackEngineManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private lateinit var audioManager: AudioManager
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> engineManager.pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> engineManager.pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> engineManager.setVolume(0.25f)
            AudioManager.AUDIOFOCUS_GAIN -> engineManager.setVolume(1.0f)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureChannel()
        requestAudioFocus()
        stateJob = scope.launch {
            engineManager.playbackState.collect { snap ->
                if (snap.currentUri != null) {
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, buildNotification(snap.currentTitle, snap.isPlaying))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> engineManager.togglePlayPause()
            ACTION_REWIND -> engineManager.seekBy(-10_000L)
            ACTION_FORWARD -> engineManager.seekBy(10_000L)
            ACTION_STOP -> {
                engineManager.stop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val snap = engineManager.playbackState.value
        val notification = buildNotification(snap.currentTitle.ifBlank { "ProVideo" }, snap.isPlaying)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        abandonAudioFocus()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Background Video Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controls for active ProVideo background playback"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPending = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val togglePending = serviceAction(ACTION_TOGGLE, 1)
        val rewPending = serviceAction(ACTION_REWIND, 2)
        val fwdPending = serviceAction(ACTION_FORWARD, 3)
        val stopPending = serviceAction(ACTION_STOP, 4)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(if (isPlaying) "Playing in background (LibVLC)" else "Paused")
            .setContentIntent(contentPending)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "Back 10s", rewPending)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                togglePending
            )
            .addAction(android.R.drawable.ic_media_ff, "Forward 10s", fwdPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    private fun serviceAction(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, LibVLCBackgroundService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        focusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    companion object {
        private const val CHANNEL_ID = "provideo_libvlc_playback"
        private const val NOTIFICATION_ID = 4202
        const val ACTION_TOGGLE = "com.provideo.action.VLC_TOGGLE"
        const val ACTION_REWIND = "com.provideo.action.VLC_REWIND"
        const val ACTION_FORWARD = "com.provideo.action.VLC_FORWARD"
        const val ACTION_STOP = "com.provideo.action.VLC_STOP"

        fun start(context: Context) {
            val intent = Intent(context, LibVLCBackgroundService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LibVLCBackgroundService::class.java))
        }
    }
}
