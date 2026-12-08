package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import io.github.zjh1934.nianbai.core.diag.EventLog

/**
 * v0.7.0 · 老听本 PlaySession / PlaybackActions 的语义重写。
 * 平台内嵌 MediaSession：把播放态交给系统，锁屏 / 耳机 / 蓝牙 / 车机的
 * 播放、暂停、上一首、下一首、停止都走同一份 WavPlayer，不另起状态。
 * 只在主线程构造（非主线程可能没有 Looper，MediaSession 构造会抛）；
 * 任何异常静默放过，线控是反馈不是主链。
 */
object PlaySession {
    private const val TAG = "nianbai"
    private var session: MediaSession? = null
    @Volatile var player: WavPlayer? = null
    val token: MediaSession.Token? get() = session?.sessionToken

    fun bind(c: Context, p: WavPlayer?) {
        player = p
        if (p == null) return
        ensure(c)
    }

    private fun ensure(c: Context) {
        if (session != null) return
        try {
            val s = MediaSession(c.applicationContext, TAG)
            s.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { player?.resume(); log(c, "onPlay") }
                override fun onPause() { player?.pause(); log(c, "onPause") }
                override fun onSkipToNext() { player?.next(); log(c, "onNext") }
                override fun onSkipToPrevious() { player?.prev(); log(c, "onPrev") }
                override fun onStop() { player?.stop(); log(c, "onStop") }
                override fun onSeekTo(pos: Long) { player?.seekTo(pos); log(c, "onSeek") }
            })
            s.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            s.isActive = true
            session = s
            EventLog.i(c, EventLog.Tag.PLAY, "MEDIA_SESSION", "action=ensure")
        } catch (t: Throwable) {
            EventLog.w(c, EventLog.Tag.PLAY, "MEDIA_SESSION_FAIL", "err=${t.javaClass.simpleName}")
        }
    }

    /** 每次 PlaybackUi 变化由 Main 调一次：状态 + 曲目信息一起喂给系统。 */
    fun sync(c: Context, ui: PlaybackUi, enabled: Boolean) {
        if (session == null) ensure(c)
        val s = session ?: return
        try {
            s.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, ui.label.ifBlank { "声册" })
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "声册 · 本地朗读")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, ui.durationMs.coerceAtLeast(0L))
                .build())
            val state = if (ui.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            s.setPlaybackState(PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP or
                    PlaybackState.ACTION_SEEK_TO)
                .setState(state, ui.positionMs.coerceAtLeast(0L), ui.speed, android.os.SystemClock.elapsedRealtime())
                .build())
            s.isActive = enabled && ui.index >= 0
        } catch (_: Throwable) { }
    }

    fun release(c: Context) {
        try { session?.isActive = false; session?.release() } catch (_: Throwable) { }
        session = null; player = null
        EventLog.i(c, EventLog.Tag.PLAY, "MEDIA_SESSION", "action=release")
    }
    private fun log(c: Context, a: String) = EventLog.i(c, EventLog.Tag.PLAY, "MEDIA_BUTTON", "action=$a")
}
