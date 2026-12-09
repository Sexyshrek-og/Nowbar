package com.nowbar.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.File

/**
 * Keeps one ongoing notification up to date. On Android 16 (One UI 8 / API 36) the
 * "promoted ongoing" flag lets the system show it as a status bar chip and on the lock screen,
 * which is the closest public equivalent to Samsung's Now Bar. On older versions it is a
 * normal ongoing notification with a chronometer or progress bar.
 */
class NowBarService : Service() {
    companion object {
        const val CH = "nowbar_live"
        const val ID = 42
        const val A_TIMER = "timer"; const val A_STOPWATCH = "stopwatch"; const val A_TIMER_PAUSE = "timer_pause"
        const val A_LIVE_START = "live_start"; const val A_LIVE_NEXT = "live_next"
        const val A_MUSIC_ADD = "music_add"; const val A_PLAY = "play"; const val A_NEXT = "next"; const val A_PREV = "prev"
        const val A_REC_START = "rec_start"; const val A_REC_STOP = "rec_stop"
        const val A_STOP = "stop"; const val A_CLEAR = "clear"
        fun send(c: Context, action: String, block: Intent.() -> Unit = {}) {
            val i = Intent(c, NowBarService::class.java).setAction(action).apply(block)
            c.startForegroundService(i)
        }
    }

    private enum class Kind { NONE, TIMER, LIVE, MUSIC, REC }
    private var kind = Kind.NONE

    // timer
    private var timerEnd = 0L; private var timerBase = 0L; private var countdown = true
    private var timerRunning = false; private var pausedLeft = 0L
    // live activity
    private val steps = listOf("Order placed", "Preparing", "Picked up", "On the way", "Arrived")
    private var step = 0
    // music
    private var player: MediaPlayer? = null
    private val tracks = mutableListOf<Uri>(); private var idx = 0
    // recorder
    private var recorder: MediaRecorder? = null; private var recStart = 0L

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Live activities", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            A_TIMER -> startTimer(intent.getIntExtra("min", 5) * 60_000L, true)
            A_STOPWATCH -> startTimer(0L, false)
            A_TIMER_PAUSE -> toggleTimer()
            A_LIVE_START -> { kind = Kind.LIVE; step = 0 }
            A_LIVE_NEXT -> if (step < steps.size - 1) step++ else { kind = Kind.NONE }
            A_MUSIC_ADD -> { intent.getParcelableArrayListExtra<Uri>("uris")?.let { tracks.addAll(it) }; if (player == null && tracks.isNotEmpty()) playIndex(0) }
            A_PLAY -> player?.let { if (it.isPlaying) it.pause() else it.start() }
            A_NEXT -> if (tracks.isNotEmpty()) playIndex((idx + 1) % tracks.size)
            A_PREV -> if (tracks.isNotEmpty()) playIndex((idx - 1 + tracks.size) % tracks.size)
            A_REC_START -> startRec()
            A_REC_STOP -> stopRec()
            A_STOP, A_CLEAR -> { clearAll(); return START_NOT_STICKY }
        }
        render()
        return START_STICKY
    }

    private fun startTimer(ms: Long, down: Boolean) {
        kind = Kind.TIMER; countdown = down; timerRunning = true
        timerBase = SystemClock.elapsedRealtime(); timerEnd = timerBase + ms; pausedLeft = ms
    }
    private fun toggleTimer() {
        val now = SystemClock.elapsedRealtime()
        if (timerRunning) { pausedLeft = if (countdown) timerEnd - now else now - timerBase; timerRunning = false }
        else { if (countdown) timerEnd = now + pausedLeft else timerBase = now - pausedLeft; timerRunning = true }
    }
    private fun playIndex(i: Int) {
        idx = i; kind = Kind.MUSIC
        player?.release()
        player = MediaPlayer.create(this, tracks[i])?.apply { setOnCompletionListener { onStartCommand(Intent(A_NEXT), 0, 0) }; start() }
    }
    private fun startRec() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val f = File(getExternalFilesDir(null), "voice_${System.currentTimeMillis()}.m4a")
        recorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setOutputFile(f.absolutePath); prepare(); start()
        }
        recStart = SystemClock.elapsedRealtime(); kind = Kind.REC
    }
    private fun stopRec() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release(); recorder = null
        kind = if (player != null) Kind.MUSIC else Kind.NONE
    }
    private fun clearAll() {
        player?.release(); player = null; tracks.clear(); stopRec(); kind = Kind.NONE
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf()
    }

    private fun act(action: String, label: String, extra: Intent.() -> Unit = {}): NotificationCompat.Action {
        val i = Intent(this, NowBarService::class.java).setAction(action).apply(extra)
        val pi = PendingIntent.getService(this, action.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(0, label, pi).build()
    }

    private fun render() {
        if (kind == Kind.NONE) { clearAll(); return }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS).setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        when (kind) {
            Kind.TIMER -> {
                b.setContentTitle(if (countdown) "Timer" else "Stopwatch").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                if (timerRunning) {
                    b.setUsesChronometer(true).setShowWhen(true)
                    if (countdown) { b.setChronometerCountDown(true).setWhen(System.currentTimeMillis() + (timerEnd - SystemClock.elapsedRealtime())) }
                    else b.setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - timerBase))
                } else b.setContentText("Paused")
                b.addAction(act(A_TIMER_PAUSE, if (timerRunning) "Pause" else "Resume")).addAction(act(A_STOP, "Stop"))
            }
            Kind.LIVE -> {
                b.setContentTitle("Dinner from Saffron Kitchen").setContentText(steps[step])
                    .setProgress(steps.size, step + 1, false).setSmallIcon(android.R.drawable.ic_menu_directions)
                b.addAction(act(A_LIVE_NEXT, if (step < steps.size - 1) "Next step" else "Done")).addAction(act(A_STOP, "End"))
            }
            Kind.MUSIC -> {
                type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                val playing = player?.isPlaying == true
                b.setContentTitle("Track ${idx + 1} of ${tracks.size}").setContentText(if (playing) "Playing" else "Paused")
                b.addAction(act(A_PREV, "Prev")).addAction(act(A_PLAY, if (playing) "Pause" else "Play")).addAction(act(A_NEXT, "Next"))
                b.setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            }
            Kind.REC -> {
                type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                b.setContentTitle("Recording").setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - recStart))
                b.addAction(act(A_REC_STOP, "Stop"))
            }
            else -> {}
        }
        // Android 16+: ask the system to promote this to a status bar chip and lock screen card.
        b.extras.putBoolean("android.requestPromotedOngoing", true)
        ServiceCompat.startForeground(this, ID, b.build(), type)
    }

    override fun onDestroy() { player?.release(); recorder?.release(); super.onDestroy() }
}
