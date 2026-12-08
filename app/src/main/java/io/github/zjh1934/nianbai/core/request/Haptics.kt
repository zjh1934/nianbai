package io.github.zjh1934.nianbai.core.request

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.zjh1934.nianbai.core.diag.EventLog

/**
 * v0.7.0 · 老听本 RelayHaptics 的语义重写：开始 / 完成 / 失败三种节奏不一样。
 * 有振幅控制用 createWaveform(timings, amplitudes)，没有就退纯开/关节奏；
 * 前台服务里用 USAGE_NOTIFICATION 避免后台振动被吞。没马达/异常一律静默放过，
 * 震动是反馈不是主链，绝不影响合成。
 */
object Haptics {
    private val START = longArrayOf(0, 60, 40, 60)
    private val START_AMP = intArrayOf(0, 120, 0, 180)
    private val START_ONOFF = longArrayOf(0, 60, 40, 60)
    private val DONE = longArrayOf(0, 90, 50, 90, 50, 220)
    private val DONE_AMP = intArrayOf(0, 140, 0, 140, 0, 255)
    private val DONE_ONOFF = longArrayOf(0, 90, 50, 90, 50, 220)
    private val FAIL = longArrayOf(0, 200, 80, 200)
    private val FAIL_AMP = intArrayOf(0, 255, 0, 255)
    private val FAIL_ONOFF = longArrayOf(0, 200, 80, 200)

    fun start(c: Context) = play(c, "start", START, START_AMP, START_ONOFF)
    fun done(c: Context) = play(c, "done", DONE, DONE_AMP, DONE_ONOFF)
    fun fail(c: Context) = play(c, "fail", FAIL, FAIL_AMP, FAIL_ONOFF)

    private fun vibrator(c: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    } catch (_: Throwable) { null }

    private fun play(c: Context, phase: String, timings: LongArray, amps: IntArray, onOff: LongArray) {
        try {
            val v = vibrator(c)
            if (v == null || !v.hasVibrator()) {
                EventLog.i(c, EventLog.Tag.NET, "HAPTIC_SKIP", "phase=$phase reason=no_vibrator")
                return
            }
            val amp = v.hasAmplitudeControl()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val e = if (amp) VibrationEffect.createWaveform(timings, amps, -1)
                    else VibrationEffect.createWaveform(onOff, -1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION))
                else @Suppress("DEPRECATION") v.vibrate(e)
            } else @Suppress("DEPRECATION") v.vibrate(onOff, -1)
            EventLog.i(c, EventLog.Tag.NET, "HAPTIC",
                "phase=$phase ms=${timings.sum()} amplitudeControl=$amp")
        } catch (t: Throwable) {
            EventLog.w(c, EventLog.Tag.NET, "HAPTIC_SKIP",
                "phase=$phase err=${t.javaClass.simpleName}")
        }
    }
}
