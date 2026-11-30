package com.yemg.lector.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import com.yemg.lector.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Mantiene viva la lectura con la pantalla apagada y muestra los controles en la notificación. */
class ReaderService : Service() {
    companion object {
        const val ACTION_PAUSE = "com.yemg.lector.PAUSE"
        const val ACTION_RESUME = "com.yemg.lector.RESUME"
        const val ACTION_STOP = "com.yemg.lector.STOP"
        private const val CHANNEL = "lectura"
        private const val ID = 4201
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Lectura en voz alta", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> ReaderEngine.pause()
            ACTION_RESUME -> ReaderEngine.play()
            ACTION_STOP -> { ReaderEngine.stop(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        }
        val n = build(ReaderEngine.state.value)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, n)
        if (job == null) {
            job = scope.launch {
                ReaderEngine.state.map { Triple(it.speaking, it.paused, it.chunkIndex) }.distinctUntilChanged().collect {
                    val st = ReaderEngine.state.value
                    if (!st.speaking && !st.paused) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                    else getSystemService(NotificationManager::class.java).notify(ID, build(st))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun pi(action: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, ReaderService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun action(icon: Int, label: String, pending: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), label, pending).build()

    private fun build(s: ReaderState): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val pct = if (s.length > 0) (s.position * 100L / s.length).toInt() else 0
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(s.title.ifBlank { "LECTOR YEMG" })
            .setContentText(if (s.paused) "En pausa · $pct %" else "Leyendo… $pct %")
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(s.speaking)
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1))
        if (s.paused) b.addAction(action(android.R.drawable.ic_media_play, "Continuar", pi(ACTION_RESUME, 1)))
        else b.addAction(action(android.R.drawable.ic_media_pause, "Pausar", pi(ACTION_PAUSE, 2)))
        b.addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Detener", pi(ACTION_STOP, 3)))
        return b.build()
    }
}
