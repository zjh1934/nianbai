package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import android.media.MediaPlayer
import java.io.File

/** 24kHz 单声道 WAV 顺序播放 + 断点。任务行的「播放」直接落到这里。 */
class WavPlayer(private val ctx: Context) {
    private var mp: MediaPlayer? = null
    private var queue: List<File> = emptyList()
    private var idx = 0
    var onState: (playing: Boolean, index: Int, total: Int) -> Unit = { _, _, _ -> }

    fun play(paths: List<String>, startIndex: Int = 0) {
        stop()
        queue = paths.map(::File).filter { it.isFile }
        if (queue.isEmpty()) { onState(false, 0, 0); return }
        idx = startIndex.coerceIn(0, queue.lastIndex)
        playCurrent()
    }

    private fun playCurrent() {
        val f = queue.getOrNull(idx) ?: run { stop(); return }
        mp = MediaPlayer().apply {
            setDataSource(f.absolutePath)
            setOnCompletionListener {
                if (idx < queue.lastIndex) { idx++; playCurrent() } else { stop() }
            }
            setOnErrorListener { _, _, _ -> stop(); true }
            prepare(); start()
        }
        onState(true, idx, queue.size)
    }

    fun pause() { mp?.takeIf { it.isPlaying }?.pause(); onState(false, idx, queue.size) }
    fun resume() { mp?.start(); onState(true, idx, queue.size) }
    fun position(): Int = try { mp?.currentPosition ?: 0 } catch (t: Throwable) { 0 }
    fun stop() {
        try { mp?.stop(); mp?.release() } catch (t: Throwable) { }
        mp = null
        onState(false, idx, queue.size)
    }
}
