package io.github.zjh1934.nianbai.core.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.zjh1934.nianbai.MainActivity
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.service.PlaybackActions

/**
 * v0.7.0 · 老听本 PlayNotif 的语义重写：播放通知带锁屏封面位与收听进度、
 * 三枚线控按钮；与制作进度通知分开 channel，互不覆盖。
 * 通知按钮走 PlaybackActions 广播 → MediaSession 同一个 WavPlayer，不另起播放状态。
 */
object PlayNotif {
    private const val CHANNEL = "nianbai_play"
    private const val ID = 20261208
    const val ACTION_PLAY = "io.github.zjh1934.nianbai.PLAY"
    const val ACTION_PAUSE = "io.github.zjh1934.nianbai.PAUSE"
    const val ACTION_NEXT = "io.github.zjh1934.nianbai.NEXT"
    const val ACTION_PREV = "io.github.zjh1934.nianbai.PREV"
    const val ACTION_STOP = "io.github.zjh1934.nianbai.STOP_PLAY"

    @Volatile private var lastKey = ""
    private fun mmss(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }
    private fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "播放控制",
                NotificationManager.IMPORTANCE_LOW).apply {
                description = "收听进度与锁屏线控"; setSound(null, null)
            })
        }
    }
    private fun pi(c: Context, act: String, req: Int): PendingIntent {
        val i = Intent(c, PlaybackActions::class.java).setAction(act)
        val flag = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(c, req, i, flag or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun show(c: Context, ui: PlaybackUi, enabled: Boolean) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!enabled || ui.index < 0) { nm.cancel(ID); return }
        // 播放进度每 400ms 一跳，通知按「秒 + 曲目 + 播放态」节流，别把系统通知刷爆
        val key = "${ui.label}|${ui.index}|${ui.playing}|${ui.positionMs / 1000}|${ui.total}"
        if (key == lastKey) return
        lastKey = key
        ensureChannel(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
            (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0) or
                PendingIntent.FLAG_UPDATE_CURRENT)
        val dur = ui.durationMs.coerceAtLeast(1L)
        val pos = ui.positionMs.coerceIn(0L, dur).toInt()
        val b = android.app.Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(ui.label.ifBlank { "念白" })
            .setContentText("${mmss(ui.positionMs)} / ${mmss(ui.durationMs)} · ${ui.index + 1}/${ui.total}")
            .setContentIntent(open)
            .setOngoing(ui.playing)
            .setOnlyAlertOnce(true)
            .setProgress(dur.toInt(), pos, false)
            .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
            .addAction(android.app.Notification.Action.Builder(
                android.R.drawable.ic_media_previous, "上一首", pi(c, ACTION_PREV, 11)).build())
            .addAction(android.app.Notification.Action.Builder(
                if (ui.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (ui.playing) "暂停" else "播放",
                pi(c, if (ui.playing) ACTION_PAUSE else ACTION_PLAY, 12)).build())
            .addAction(android.app.Notification.Action.Builder(
                android.R.drawable.ic_media_next, "下一首", pi(c, ACTION_NEXT, 13)).build())
        // 平台原生 MediaStyle 直接吃 MediaSession.Token，零第三方依赖；
        // 锁屏 / 耳机 / 车机的 metadata 由 PlaySession 统一供给。
        PlaySession.token?.let {
            b.setStyle(android.app.Notification.MediaStyle()
                .setMediaSession(it)
                .setShowActionsInCompactView(0, 1, 2))
        }
        try { nm.notify(ID, b.build()) } catch (t: Throwable) {
            EventLog.w(c, EventLog.Tag.PLAY, "PLAY_NOTIF_FAIL", "err=${t.javaClass.simpleName}")
        }
    }
    fun cancel(c: Context) {
        lastKey = ""
        try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ID) }
        catch (_: Throwable) { }
    }
}
