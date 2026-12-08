package io.github.zjh1934.nianbai.core.audio

import io.github.zjh1934.nianbai.core.diag.EventLog

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackUi(
    val index: Int = -1,
    val label: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val mode: Int = 0,
    val total: Int = 0,
)

/**
 * v0.3.0 · 全局播放器（对照老听本 PlayQueue.kt / ListenState.kt 语义重写）。
 * 顺序 / 随机 / 循环三态、五档倍速、进度 StateFlow、断点续听；
 * 章成品优先于零散小块，一轨播完按模式决定下一轨。
 */
class WavPlayer(
    private val ctx: Context,
    private val cfg: () -> Pair<Int, Float> = { 0 to 1f },
) {
    private var mp: MediaPlayer? = null
    private var queue: List<File> = emptyList()
    private var labels: List<String> = emptyList()
    private var idx = 0
    private var queueId = ""
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tick: Job? = null
    private var sleepJob: Job? = null
    private var sleepUntil = 0L
    private val _ui = MutableStateFlow(PlaybackUi())
    val ui: StateFlow<PlaybackUi> = _ui

    fun play(paths: List<String>, names: List<String> = emptyList(), startIndex: Int = 0, id: String = "") {
        stop()
        queue = paths.map(::File).filter { it.isFile }
        labels = if (names.size == queue.size) names else queue.map { it.nameWithoutExtension }
        queueId = id
        if (queue.isEmpty()) { _ui.value = PlaybackUi(); return }
        val resume = ListenState.get(ctx, queueId)
        val hit = resume?.let { r -> queue.indexOfFirst { it.absolutePath == r.trackId } } ?: -1
        idx = if (hit >= 0) hit else startIndex.coerceIn(0, queue.lastIndex)
        val seek = if (hit >= 0) resume!!.ms else 0L
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_START",
            "tracks=${queue.size} index=$idx resumeMs=$seek queue=${EventLog.hash(queueId)}")
        EventLog.state("play", "playing:${queue.size}")
        playCurrent(seek)
    }

    private fun playCurrent(seekMs: Long = 0L) {
        val f = queue.getOrNull(idx) ?: run { stop(); return }
        try {
            mp = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setOnCompletionListener { onEnded() }
                setOnErrorListener { _, _, _ -> stop(); true }
                prepare()
                applySpeed()
                if (seekMs > 0L) seekTo(seekMs.coerceAtMost(duration.toLong()))
                start()
            }
            startTick()
            _ui.value = PlaybackUi(idx, labels.getOrElse(idx) { f.name }, true,
                mp?.currentPosition?.toLong() ?: 0L, mp?.duration?.toLong() ?: 0L, cfg().second, cfg().first, queue.size)
        } catch (_: Throwable) { stop() }
    }
    private fun applySpeed() {
        try { mp?.playbackParams = PlaybackParams().setSpeed(cfg().second.coerceIn(0.5f, 2f)) } catch (_: Throwable) { }
    }
    private fun startTick() {
        tick?.cancel()
        tick = scope.launch {
            while (isActive) {
                delay(400)
                val m = mp ?: break
                val playing = try { m.isPlaying } catch (_: Throwable) { false }
                _ui.value = _ui.value.copy(
                    positionMs = try { m.currentPosition.toLong() } catch (_: Throwable) { 0L },
                    durationMs = try { m.duration.toLong() } catch (_: Throwable) { 0L },
                    playing = playing, speed = cfg().second, mode = cfg().first)
                if (playing && queueId.isNotEmpty()) {
                    ListenState.save(ctx, queueId, queue[idx].absolutePath, _ui.value.positionMs)
                }
            }
        }
    }
    private fun onEnded() {
        EventLog.i(ctx, EventLog.Tag.PLAY, "TRACK_ENDED", "index=$idx total=${queue.size}")
        val (mode, _) = cfg()
        when (mode) {
            2 -> idx = (idx + 1) % queue.size
            1 -> if (queue.size > 1) idx = (idx + 1 + java.util.Random().nextInt(queue.size - 1)) % queue.size else return finish()
            else -> if (idx < queue.lastIndex) idx++ else return finish()
        }
        playCurrent()
    }
    private fun finish() {
        EventLog.i(ctx, EventLog.Tag.PLAY, "QUEUE_FINISHED", "total=${queue.size}")
        if (queueId.isNotEmpty()) ListenState.clear(ctx, queueId)
        stop()
    }
    /** v0.6.0 · 播放列表点哪条播哪条。 */
    fun playAt(index: Int) {
        if (queue.isEmpty() || index !in queue.indices) return
        idx = index
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_JUMP", "index=$idx")
        playCurrent()
    }
    /** v0.6.0 · 睡眠定时：到点淡出式收尾（直接 pause 并清断点，不硬杀 MediaPlayer）。 */
    fun setSleep(minutes: Int) {
        sleepJob?.cancel(); sleepJob = null; sleepUntil = 0L
        if (minutes <= 0) {
            EventLog.i(ctx, EventLog.Tag.PLAY, "SLEEP_TIMER", "off")
            return
        }
        sleepUntil = System.currentTimeMillis() + minutes * 60_000L
        EventLog.i(ctx, EventLog.Tag.PLAY, "SLEEP_TIMER", "minutes=$minutes")
        sleepJob = scope.launch {
            while (isActive) {
                delay(1000)
                if (System.currentTimeMillis() < sleepUntil) continue
                pause()
                sleepJob = null; sleepUntil = 0L
                EventLog.i(ctx, EventLog.Tag.PLAY, "SLEEP_TIMER_FIRED", "")
                break
            }
        }
    }
    fun sleepLeftMs(): Long = if (sleepUntil <= 0L) 0L else
        (sleepUntil - System.currentTimeMillis()).coerceAtLeast(0L)
    fun next() {
        if (queue.isEmpty()) return
        idx = (idx + 1) % queue.size
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_NEXT", "index=$idx")
        playCurrent()
    }
    fun prev() {
        if (queue.isEmpty()) return
        idx = (idx - 1 + queue.size) % queue.size
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_PREV", "index=$idx")
        playCurrent()
    }
    fun seekTo(ms: Long) {
        try { mp?.seekTo(ms.toInt()); EventLog.d(ctx, EventLog.Tag.PLAY, "PLAY_SEEK", "ms=$ms") } catch (_: Throwable) { }
    }
    fun pause() {
        try { mp?.takeIf { it.isPlaying }?.pause() } catch (_: Throwable) { }
        savePos(); _ui.value = _ui.value.copy(playing = false)
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_PAUSE", "index=$idx pos=${_ui.value.positionMs}")
        EventLog.state("play", "paused")
    }
    fun resume() {
        try { mp?.start(); applySpeed() } catch (_: Throwable) { return }
        _ui.value = _ui.value.copy(playing = true)
        EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_RESUME", "index=$idx speed=${cfg().second}")
        EventLog.state("play", "playing:${queue.size}")
    }
    private fun savePos() {
        if (queueId.isNotEmpty() && queue.isNotEmpty()) {
            ListenState.save(ctx, queueId, queue[idx].absolutePath,
                try { mp?.currentPosition?.toLong() ?: 0L } catch (_: Throwable) { 0L })
        }
    }
    fun position(): Int = try { mp?.currentPosition ?: 0 } catch (_: Throwable) { 0 }
    fun stop() {
        if (mp != null) EventLog.i(ctx, EventLog.Tag.PLAY, "PLAY_STOP", "index=$idx")
        tick?.cancel(); tick = null
        try { mp?.stop(); mp?.release() } catch (_: Throwable) { }
        mp = null
        _ui.value = _ui.value.copy(playing = false)
    }
    fun release() { sleepJob?.cancel(); stop(); scope.cancel() }
}
