package io.github.zjh1934.nianbai.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.zjh1934.nianbai.core.audio.PlayNotif
import io.github.zjh1934.nianbai.core.audio.PlaySession
import io.github.zjh1934.nianbai.core.diag.EventLog

/** v0.7.0 · 播放通知按钮 / 耳机线控统一落到同一个 WavPlayer。 */
class PlaybackActions : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        val p = PlaySession.player ?: return
        when (i?.action) {
            PlayNotif.ACTION_PLAY -> p.resume()
            PlayNotif.ACTION_PAUSE -> p.pause()
            PlayNotif.ACTION_NEXT -> p.next()
            PlayNotif.ACTION_PREV -> p.prev()
            PlayNotif.ACTION_STOP -> { p.stop(); PlayNotif.cancel(c) }
            else -> return
        }
        EventLog.i(c, EventLog.Tag.PLAY, "NOTIF_BUTTON", "action=${i?.action?.substringAfterLast('.')}")
    }
}
