package io.github.zjh1934.nianbai

import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.diag.SynthErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 失败短码与日志脱敏的纯函数回归：同源显示 + 13 位时间戳不误报为手机号。 */
class LogErrorsTest {

    @Test fun synthErrorsMapToShortChinese() {
        assertEquals("未知错误", SynthErrors.short(null))
        assertEquals("未知错误", SynthErrors.short("  "))
        assertEquals("缺模型文件", SynthErrors.short("缺权重：codec.gguf"))
        assertEquals("本地引擎未编译", SynthErrors.short("引擎 .so 未随包编译"))
        assertEquals("引擎桩：未编进包", SynthErrors.short("qt_status=-100"))
        assertEquals("模型没加载好", SynthErrors.short("qt_status=-1"))
        assertEquals("音频写盘失败", SynthErrors.short("qt_status=-3"))
        assertEquals("引擎返回 -99", SynthErrors.short("qt_status=-99"))
        assertEquals("服务返回 503", SynthErrors.short("HTTP 503 upstream"))
        assertEquals("连不上服务", SynthErrors.short("java.net.UnknownHostException"))
        assertEquals("没给网络权限", SynthErrors.short("SecurityException"))
    }

    @Test fun safeRedactsPhoneMailSecrets() {
        assertEquals("打给 <phone> 吧", EventLog.safe("打给 13812345678 吧"))
        assertEquals("mailto <mail>", EventLog.safe("mailto a.b+tag@example.com"))
        assertTrue(EventLog.safe("Authorization: Bearer abcdef").contains("<secret>"))
        assertEquals("a  b c", EventLog.safe("a\r\nb\tc"))
        assertEquals("", EventLog.safe(null))
    }

    /** 老听本踩过的坑：13 位毫秒时间戳整串是数字，不能被 11 位手机号规则切出来。 */
    @Test fun millisecondTimestampIsNotMistakenForPhone() {
        val s = EventLog.safe("ts=1730000000000 start=1730000000123")
        assertFalse("13 位时间戳被误脱敏：$s", s.contains("<phone>"))
        assertTrue(s.contains("1730000000000"))
    }

    @Test fun shortHashIsStableAndEightChars() {
        assertEquals("", EventLog.hash(null))
        assertEquals("", EventLog.hash(""))
        assertEquals(EventLog.hash("同一本书"), EventLog.hash("同一本书"))
        assertEquals(8, EventLog.hash("同一本书").length)
        assertTrue(EventLog.hash("另一本") != EventLog.hash("同一本书"))
    }

    @Test fun safeTruncatesToTwoHundredChars() {
        assertTrue(EventLog.safe("字".repeat(500)).length <= 200)
    }
}
