package io.github.zjh1934.nianbai.core.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import io.github.zjh1934.nianbai.core.diag.EventLog
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * v0.6.0 · 章成品导出 M4A：把 WAV 里的 PCM16 喂给系统 AAC-LC 编码器再封 MP4。
 * 不用 ffmpeg、不引第三方库；采样率/声道数从 WAV 头实读，绝不写死 24k 单声道。
 * 编码失败一律返回 false，原 WAV 一个字节不动。
 */
object M4aEncoder {
    data class WavHead(val rate: Int, val channels: Int, val dataOffset: Int, val dataLen: Long)

    private fun head(f: File): WavHead? {
        return try {
        val b = f.readBytes()
        if (b.size < 44 || String(b, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(b, 8, 4, Charsets.US_ASCII) != "WAVE") null
        else {
            var rate = 24000; var ch = 1; var off = -1; var len = 0L
            var p = 12
            while (p + 8 <= b.size) {
                val id = String(b, p, 4, Charsets.US_ASCII)
                val sz = ByteBuffer.wrap(b, p + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (id == "fmt " && p + 16 + 8 <= b.size) {
                    val fm = ByteBuffer.wrap(b, p + 8, 16).order(ByteOrder.LITTLE_ENDIAN)
                    fm.short                      // audio format
                    ch = fm.short.toInt()
                    rate = fm.int
                    fm.int                        // byte rate
                    fm.short                      // block align
                    val bits = fm.short.toInt()
                    if (bits != 16) return null
                }
                if (id == "data") { off = p + 8; len = sz.toLong().coerceAtMost((b.size - off).toLong()); break }
                p += 8 + sz + (sz and 1)
            }
            if (off < 0) null else WavHead(rate, ch.coerceIn(1, 2), off, len)
        }
        } catch (_: Throwable) { null }
    }

    fun encode(ctx: android.content.Context, wav: File, out: File): Boolean {
        val h = head(wav) ?: return false
        var codec: MediaCodec? = null; var muxer: MediaMuxer? = null
        return try {
            if (out.exists()) out.delete()
            val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, h.rate, h.channels).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start()
            }
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1; var muxStarted = false
            val input = wav.inputStream().apply { skip(h.dataOffset.toLong()) }
            val chunk = ByteArray(8192)
            var pts = 0L; var inputDone = false; var outputDone = false
            val bytesPerSample = h.channels * 2
            while (!outputDone) {
                if (!inputDone) {
                    val idx = codec.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val buf = codec.getInputBuffer(idx)
                        val n = input.read(chunk)
                        if (n <= 0 || buf == null) {
                            codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            buf.clear(); buf.put(chunk, 0, n)
                            codec.queueInputBuffer(idx, 0, n, pts, 0)
                            pts += n.toLong() * 1_000_000L / (h.rate * bytesPerSample)
                        }
                    }
                }
                val info = MediaCodec.BufferInfo()
                when (val oi = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxStarted) { track = muxer.addTrack(codec.outputFormat); muxer.start(); muxStarted = true }
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> { }
                    else -> if (oi >= 0) {
                        val ob = codec.getOutputBuffer(oi)
                        if (ob != null) {
                            ob.position(info.offset); ob.limit(info.offset + info.size)
                            if (track >= 0 && info.size > 0) muxer.writeSampleData(track, ob, info)
                        }
                        codec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            input.close()
            EventLog.i(ctx, EventLog.Tag.AUDIO, "M4A_ENCODE_OK",
                "rate=${h.rate} ch=${h.channels} bytes=${out.length()}")
            true
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.AUDIO, "M4A_ENCODE_FAIL", "err=${t.javaClass.simpleName}")
            try { out.delete() } catch (_: Throwable) { }
            false
        } finally {
            try { codec?.stop(); codec?.release() } catch (_: Throwable) { }
            try { muxer?.stop(); muxer?.release() } catch (_: Throwable) { }
        }
    }
}
