package io.github.zjh1934.nianbai.core.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.zjh1934.nianbai.core.diag.EventLog

/**
 * v0.7.0 · 老听本 KeepAlive 的语义重写：国产 ROM 的电池优化 / 自启动 / 悬浮窗
 * 三个开关给一个明确入口，不假装能绕过系统，也不后台偷偷拉活。
 * 只做「查状态 + 跳系统设置页 + 复检」，跳不动就给应用详情页兜底。
 */
object KeepAlive {
    fun isXiaomi(): Boolean = Build.MANUFACTURER.equals("xiaomi", true) ||
        Build.MANUFACTURER.equals("redmi", true) || Build.BRAND.equals("hyperos", true)

    fun batteryIgnoring(c: Context): Boolean = try {
        if (Build.VERSION.SDK_INT < 23) true
        else (c.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(c.packageName)
    } catch (_: Throwable) { false }

    fun overlayGranted(c: Context): Boolean = FloatingBallService.canDraw(c)

    private fun open(c: Context, i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); true
    } catch (_: Throwable) { false }
    private fun fallback(c: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    fun requestIgnoreBattery(c: Context): Boolean {
        if (batteryIgnoring(c)) return true
        return if (Build.VERSION.SDK_INT >= 23) open(c,
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${c.packageName}"))) else open(c, fallback(c))
    }
    fun requestOverlay(c: Context): Boolean {
        if (overlayGranted(c)) return true
        return if (Build.VERSION.SDK_INT >= 23) open(c,
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))
            else open(c, fallback(c))
    }
    fun openAppDetails(c: Context): Boolean = open(c, fallback(c))

    fun snapshot(c: Context): String = buildString {
        append("厂商 ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
        append(" · 电池优化已忽略 ").append(batteryIgnoring(c))
        append(" · 悬浮窗已授权 ").append(overlayGranted(c))
    }.also { EventLog.i(c, EventLog.Tag.SVC, "KEEP_ALIVE_SNAPSHOT", it.take(120)) }
}
