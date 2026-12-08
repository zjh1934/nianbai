package io.github.zjh1934.nianbai.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 只接三个官方系统广播：BOOT_COMPLETED / LOCKED_BOOT_COMPLETED / MY_PACKAGE_REPLACED。 */
class ResumeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        when (i?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> ServiceResume.resumeIfNeeded(c, i.action?.substringAfterLast('.') ?: "?")
            else -> Unit
        }
    }
}
