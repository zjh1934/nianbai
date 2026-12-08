package io.github.zjh1934.nianbai.core.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import io.github.zjh1934.nianbai.R
import io.github.zjh1934.nianbai.MainActivity
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.derive.AppGraph
import io.github.zjh1934.nianbai.core.derive.NbState
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.diag.SynthErrors
import io.github.zjh1934.nianbai.core.request.RelayClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v0.4.0 · 前台制作服务（对照老听本 ProduceService / PlayNotif / OverlayProgress 语义重写）。
 * 退到后台合成不被掐断、通知常驻显示「正在做哪章 · 几/几块 · 失败几块」，
 * 通知里直接停止 / 继续；跨网中继每 60 秒拉一次也挂在这里，App 没打开照样收请求。
 * dataSync 类型 + START_STICKY：被系统回收后拉起时自动从断点续跑（已 DONE 的不重做）。
 */
class ProduceService : Service() {
    companion object {
        const val ACTION_STOP = "io.github.zjh1934.nianbai.STOP"
        const val ACTION_RESUME = "io.github.zjh1934.nianbai.RESUME"
        const val ACTION_RETRY_FAILED = "io.github.zjh1934.nianbai.RETRY_FAILED"
        private const val CHANNEL = "nianbai_produce"
        private const val NOTIF_ID = 1001
        private const val RELAY_EVERY_MS = 60_000L
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var lastRelayAt = 0L
    private var lastGatewayKey = ""

    override fun onCreate() {
        super.onCreate()
        EventLog.i(this, EventLog.Tag.SVC, "SERVICE_CREATE", "")
        EventLog.installCrashHandler(this)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(
                CHANNEL, "合成进度", NotificationManager.IMPORTANCE_LOW).apply {
                description = "显示当前做到第几块，可停止 / 继续"
                setSound(null, null)
            })
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = AppGraph.repo(this)
        val reason = intent?.action ?: "start"
        EventLog.i(this, EventLog.Tag.SVC, "SERVICE_START", "reason=$reason startId=$startId")
        EventLog.state("service", "foreground")
        when (intent?.action) {
            ACTION_STOP -> {
                EventLog.i(this, EventLog.Tag.SVC, "NOTIF_ACTION", "action=stop")
                repo.setStopped(true); AppGraph.runner(this).cancelCurrent()
            }
            ACTION_RESUME -> {
                EventLog.i(this, EventLog.Tag.SVC, "NOTIF_ACTION", "action=resume")
                repo.setStopped(false)
            }
            ACTION_RETRY_FAILED -> {
                val n = repo.state.value.tasks.sumOf { t -> t.segs.count { it.state == TaskState.FAILED } }
                repo.state.value.tasks.forEach { t ->
                    if (t.segs.any { it.state == TaskState.FAILED }) repo.retryFailed(t.id)
                }
                EventLog.i(this, EventLog.Tag.SVC, "NOTIF_ACTION", "action=retry_failed failed=$n")
            }
        }
        startAsForeground()
        AppGraph.runner(this).start()
        syncGateway(repo.state.value)
        loop?.cancel()
        loop = scope.launch {
            while (isActive) {
                syncGateway(repo.state.value)
                runCatching { notifyProgress() }
                val now = System.currentTimeMillis()
                if (repo.state.value.relayRepo.isNotBlank() && now - lastRelayAt >= RELAY_EVERY_MS) {
                    lastRelayAt = now
                    EventLog.d(this@ProduceService, EventLog.Tag.SVC, "RELAY_TICK", "everyMs=$RELAY_EVERY_MS")
                    withContext(Dispatchers.IO) {
                        val t0 = System.currentTimeMillis()
                        val res = runCatching { RelayClient.pull(this@ProduceService,
                            repo.state.value.relayRepo, repo.state.value.relayToken, repo) }
                        EventLog.i(this@ProduceService, EventLog.Tag.SVC, "RELAY_TICK_DONE",
                            "ok=${res.isSuccess} pulled=${res.getOrNull()?.first ?: 0} ms=${System.currentTimeMillis() - t0}")
                    }
                }
                delay(1000)
            }
        }
        return START_STICKY
    }
    private fun syncGateway(s: NbState) {
        val key = "${s.gatewayEnabled}:${s.gatewayPort}"
        if (key == lastGatewayKey) return
        lastGatewayKey = key
        EventLog.i(this, EventLog.Tag.SVC, "GATEWAY_SYNC", "enabled=${s.gatewayEnabled} port=${s.gatewayPort}")
        val g = AppGraph.gateway(this, s.gatewayPort)
        if (s.gatewayEnabled) g.start() else g.stop()
    }
    private fun startAsForeground() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else startForeground(NOTIF_ID, n)
    }
    private fun pi(action: String, code: Int): PendingIntent {
        val i = Intent(this, ProduceService::class.java).setAction(action)
        val f = if (Build.VERSION.SDK_INT >= 31)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        return PendingIntent.getService(this, code, i, f)
    }
    private fun openAppPi(): PendingIntent {
        val f = if (Build.VERSION.SDK_INT >= 31)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        return PendingIntent.getActivity(this, 4,
            Intent(this, MainActivity::class.java), f)
    }
    private fun buildNotification(): android.app.Notification {
        val s = AppGraph.repo(this).state.value
        val doing = s.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.SYNTHESIZING } }
        val pending = s.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.QUEUED } }
        val cur = doing ?: pending
        val done = cur?.segs?.count { it.state == TaskState.DONE } ?: 0
        val total = cur?.segs?.size ?: 0
        val fails = s.tasks.sumOf { t -> t.segs.count { it.state == TaskState.FAILED } }
        val where = cur?.let { listOfNotNull(it.bookTitle, it.chapter).joinToString(" · ") }
            .takeUnless { it.isNullOrBlank() } ?: cur?.title?.take(20) ?: "空闲"
        val title = when {
            s.stopped -> "已停止 · $where"
            doing != null -> "正在合成 · $where"
            pending != null -> "排队中 · $where"
            else -> "念白 · 队列空闲"
        }
        val last = s.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.FAILED } }
            ?.segs?.firstOrNull { it.state == TaskState.FAILED }?.error
        val text = buildString {
            if (total > 0) append("$done / $total 块")
            if (fails > 0) append(" · $fails 块失败")
            if (s.tasks.isNotEmpty() && total == 0) append("${s.tasks.size} 个任务")
            if (fails > 0 && !last.isNullOrBlank()) append(" · ").append(SynthErrors.short(last))
            if (isEmpty()) append("点右下角 ＋ 开始")
        }
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppPi())
        if (s.stopped) b.addAction(android.R.drawable.ic_media_play, "继续", pi(ACTION_RESUME, 2))
        else b.addAction(android.R.drawable.ic_media_pause, "停止", pi(ACTION_STOP, 1))
        if (fails > 0) b.addAction(android.R.drawable.ic_media_ff, "重做失败 $fails", pi(ACTION_RETRY_FAILED, 5))
        return b.build()
    }
    private fun notifyProgress() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }
    override fun onDestroy() {
        EventLog.i(this, EventLog.Tag.SVC, "SERVICE_DESTROY", "")
        EventLog.state("service", "destroyed")
        loop?.cancel(); loop = null
        scope.cancel()
        super.onDestroy()
    }
}
