package io.github.zjh1934.nianbai.core.audio

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * v0.3.0 · 章成品拼接（对照老听本 WavMerger.kt 的 R172/R231 语义重写）。
 * 只扫 WAV chunk 头定位 data 段，按固定缓冲流式写出；整章 PCM 从不同时驻留。
 * 拼接前逐段校验 24000Hz / 单声道 / 16bit，不一致就整体失败、小块全留着。
 * 段间按 gapMs 插静音，首尾各 30ms 淡入淡出消接缝爆音。
 */
object WavMerger {
    private const val IO_BUF = 64 * 1024

    private fun chunks(f: File): Pair<Pair<Long, Long>, Triple<Int, Int, Int>>? = try {
        RandomAccessFile(f, "r").use { raf ->
            val h = ByteArray(12); raf.readFully(h)
            if (String(h, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(h, 8, 4, Charsets.US_ASCII) != "WAVE") return@use null
            val len = raf.length()
            var pos = 12L
            var data: Pair<Long, Long>? = null
            var fmt: Triple<Int, Int, Int>? = null
            while (pos + 8 <= len) {
                raf.seek(pos); val ch = ByteArray(8); raf.readFully(ch)
                val id = String(ch, 0, 4, Charsets.US_ASCII)
                val sz = (ch[4].toLong() and 0xffL) or ((ch[5].toLong() and 0xffL) shl 8) or
                    ((ch[6].toLong() and 0xffL) shl 16) or ((ch[7].toLong() and 0xffL) shl 24)
                val payload = pos + 8
                if (payload + sz > len) break
                if (id == "data") data = payload to minOf(sz, len - payload)
                if (id == "fmt " && sz >= 16) {
                    val b = ByteArray(16); raf.seek(payload); raf.readFully(b)
                    fun s16(o: Int) = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
                    fun i32(o: Int) = (b[o].toLong() and 0xffL) or ((b[o + 1].toLong() and 0xffL) shl 8) or
                        ((b[o + 2].toLong() and 0xffL) shl 16) or ((b[o + 3].toLong() and 0xffL) shl 24)
                    fmt = Triple(i32(4).toInt(), s16(2), s16(14))
                }
                val next = payload + sz + (if (sz % 2L == 1L) 1L else 0L)
                if (next <= pos) break
                pos = next
            }
            if (data != null && fmt != null) data to fmt!! else null
        }
    } catch (_: Throwable) { null }

    private fun header(dataLen: Int): ByteArray {
        val h = ByteArray(44); val rate = 24000
        fun str(o: Int, s: String) { s.toByteArray(Charsets.US_ASCII).copyInto(h, o) }
        fun i32(o: Int, v: Int) { h[o] = (v and 0xff).toByte(); h[o+1] = ((v shr 8) and 0xff).toByte(); h[o+2] = ((v shr 16) and 0xff).toByte(); h[o+3] = ((v shr 24) and 0xff).toByte() }
        fun i16(o: Int, v: Int) { h[o] = (v and 0xff).toByte(); h[o+1] = ((v shr 8) and 0xff).toByte() }
        str(0,"RIFF"); i32(4,36+dataLen); str(8,"WAVE"); str(12,"fmt "); i32(16,16)
        i16(20,1); i16(22,1); i32(24,rate); i32(28,rate*2); i16(32,2); i16(34,16)
        str(36,"data"); i32(40,dataLen)
        return h
    }

    private fun ramp(buf: ByteArray, frame: Int, gain: Float) {
        val p = frame * 2; if (p < 0 || p + 1 >= buf.size) return
        val s = ((buf[p].toInt() and 0xff) or ((buf[p+1].toInt() and 0xff) shl 8)).toShort().toInt()
        val v = (s * gain).toInt().coerceIn(-32768, 32767)
        buf[p] = (v and 0xff).toByte(); buf[p+1] = ((v shr 8) and 0xff).toByte()
    }

    private fun writePart(raf: RandomAccessFile, off: Long, len: Long, os: java.io.OutputStream) {
        if (len <= 0) return
        val frames = (24000 * 30 / 1000).coerceIn(1, (len / 2).toInt().coerceAtLeast(1))
        val edge = frames * 2
        if (len <= edge * 2L) {
            val one = ByteArray(len.toInt()); raf.seek(off); raf.readFully(one)
            for (j in 0 until frames) {
                ramp(one, j, j.toFloat() / frames)
                ramp(one, one.size / 2 - 1 - j, j.toFloat() / frames)
            }
            os.write(one); return
        }
        val head = ByteArray(edge); raf.seek(off); raf.readFully(head)
        for (j in 0 until frames) ramp(head, j, j.toFloat() / frames)
        os.write(head)
        raf.seek(off + edge); var left = len - edge * 2L; val buf = ByteArray(IO_BUF)
        while (left > 0) {
            val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n <= 0) break
            os.write(buf, 0, n); left -= n
        }
        val tail = ByteArray(edge); raf.seek(off + len - edge); raf.readFully(tail)
        for (k in 0 until frames) ramp(tail, k, (frames - 1 - k).toFloat() / frames)
        os.write(tail)
    }

    fun merge(parts: List<File>, out: File, gapMs: Int = 300): Boolean {
        val tmp = File(out.parentFile, out.name + ".part")
        return try {
            if (parts.isEmpty()) { tmp.delete(); return false }
            val info = parts.map { chunks(it) }
            if (info.any { it == null || it!!.second != Triple(24000, 1, 16) || it.first.second <= 0 }) {
                tmp.delete(); return false
            }
            val gapBytes = ((gapMs.coerceIn(0, 5000) * 48) / 2) * 2
            var total = 0L
            info.forEach { total += it!!.first.second }
            if (parts.size > 1) total += gapBytes.toLong() * (parts.size - 1)
            if (total <= 0L || total > Int.MAX_VALUE - 36L) { tmp.delete(); return false }
            FileOutputStream(tmp, false).use { os ->
                os.write(header(total.toInt()))
                val zero = ByteArray(minOf(IO_BUF, gapBytes.coerceAtLeast(1)))
                info.forEachIndexed { i, it ->
                    if (i > 0 && gapBytes > 0) {
                        var left = gapBytes
                        while (left > 0) { val n = minOf(zero.size, left); os.write(zero, 0, n); left -= n }
                    }
                    RandomAccessFile(parts[i], "r").use { raf -> writePart(raf, it!!.first.first, it.first.second, os) }
                }
                os.flush(); os.fd.sync()
            }
            if (tmp.length() != 44L + total) { tmp.delete(); return false }
            if (out.exists() && !out.delete()) { tmp.delete(); return false }
            if (!tmp.renameTo(out)) { tmp.delete(); return false }
            true
        } catch (_: Throwable) { tmp.delete(); false }
    }
}
