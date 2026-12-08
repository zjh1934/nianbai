package io.github.zjh1934.nianbai

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import io.github.zjh1934.nianbai.core.service.ClipReader

/**
 * v0.7.0 · Android 10+ 只有前台应用 / 默认输入法能读剪贴板。悬浮球在后台被点，
 * 先拉起这个透明无界面 Activity 拿一次前台焦点，读完立刻 finish，不多占一帧。
 */
class ClipReadActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = try { cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }
            catch (_: Throwable) { "" }
        val msg = ClipReader.submit(applicationContext, text)
        try { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() } catch (_: Throwable) { }
        finish()
    }
}
