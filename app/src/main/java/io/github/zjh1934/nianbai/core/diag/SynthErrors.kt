package io.github.zjh1934.nianbai.core.diag

/**
 * v0.4.0 · 失败短码（对照老听本 SynthErrors / UiErrors 语义重写）。
 * 引擎原始报错（qt_status / 异常类名 / HTTP）翻成一句人能看懂的中文，
 * 任务行、通知、日志都显示它；原文仍留在 Seg.error 里供排查。
 */
object SynthErrors {
    fun short(raw: String?): String {
        if (raw.isNullOrBlank()) return "未知错误"
        val r = raw.trim()
        return when {
            r.contains("缺权重") -> "缺模型文件"
            r.contains("引擎 .so") || r.contains("未随包编译") -> "本地引擎未编译"
            r.contains("qt_status=-100") || r == "-100" -> "引擎桩：未编进包"
            r.startsWith("qt_status=") -> {
                val code = r.substringAfter("qt_status=").substringBefore(' ').toIntOrNull()
                when (code) {
                    -1 -> "模型没加载好"
                    -2 -> "这一块是空文本"
                    -3 -> "音频写盘失败"
                    -4 -> "合成被中断"
                    -5 -> "模型推理失败"
                    else -> "引擎返回 $code"
                }
            }
            r.contains("电量低于") -> "低电暂停"
            r.contains("没填服务地址") || r.contains("还没在") -> "没填服务地址"
            r.contains("HTTP ") -> r.substringAfter("HTTP ").take(3).let { "服务返回 $it" }
            r.contains("不是 WAV") || r.contains("返回的不是") -> "服务没返回音频"
            r.contains("UnknownHost") || r.contains("SocketTimeout") || r.contains("ConnectException") -> "连不上服务"
            r.contains("SecurityException") -> "没给网络权限"
            r.contains("OutOfMemory") -> "内存不够，块切小点"
            r.contains("WAV") && r.contains("格式") -> "音频格式对不上"
            else -> r.take(24)
        }
    }
}
