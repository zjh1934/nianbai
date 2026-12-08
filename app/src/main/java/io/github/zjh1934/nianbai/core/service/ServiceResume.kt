package io.github.zjh1934.nianbai.core.service

import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.diag.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v0.7.0 · 老听本 ServiceResume / ResumeReceiver 的语义重写。
 * 开机、解锁开机、覆盖安装后按「用户开过的开关」补拉服务，不强拉活、失败降级：
 * 只有网关开着、中继配了、或有没做完的块，才补前台制作服务；悬浮球开着且有
 * SYSTEM_ALERT_WINDOW 才补悬浮球。手动停止过的不自己偷偷跑（autoResume 由仓库管）。
 */
object ServiceResume {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun resumeIfNeeded(c: Context, from: String) {
        scope.launch(Dispatchers.IO) {
            // 等仓库把私有目录挂载好再读，避免 BOOT_COMPLETED 早于凭据存储解锁
            delay(1500)
            try {
                val s = NbRepository(c.applicationContext).state.value
                val pending = s.tasks.sumOf { t -> t.segs.count { g -> g.state == TaskState.QUEUED || g.state == TaskState.SYNTHESIZING } }
                val needProduce = s.gatewayEnabled || s.relayRepo.isNotBlank() || (s.autoResume && pending > 0)
                if (needProduce && !s.stopped) {
                    val i = Intent(c.applicationContext, ProduceService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) c.applicationContext.startForegroundService(i)
                    else c.applicationContext.startService(i)
                    EventLog.i(c, EventLog.Tag.SVC, "SERVICE_RESUME",
                        "from=$from pending=$pending gateway=${s.gatewayEnabled} relay=${s.relayRepo.isNotBlank()}")
                }
                if (s.floatingBall && FloatingBallService.canDraw(c.applicationContext)) {
                    c.applicationContext.startService(Intent(c.applicationContext, FloatingBallService::class.java))
                    EventLog.i(c, EventLog.Tag.SVC, "BALL_RESUME", "from=$from")
                }
            } catch (t: Throwable) {
                EventLog.w(c, EventLog.Tag.SVC, "SERVICE_RESUME_FAIL",
                    "from=$from err=${t.javaClass.simpleName}")
            }
        }
    }
}
