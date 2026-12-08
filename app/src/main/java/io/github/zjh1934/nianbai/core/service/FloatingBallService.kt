package io.github.zjh1934.nianbai.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.zjh1934.nianbai.MainActivity
import io.github.zjh1934.nianbai.ClipReadActivity
import io.github.zjh1934.nianbai.core.derive.AppGraph
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.diag.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * v0.6.0 · 系统级悬浮球（骨架 §四「悬浮窗外观」+ AGENTS 第 3 条）。
 * 与 Activity / 前台服务读同一份 AppGraph.repo 真值：球上显示「几 / 几块 · 失败几块」，
 * 点开四键（停止/继续、重做失败块、打开声册、收起悬浮球），可拖动、透明度与大小可调。
 * 需要 SYSTEM_ALERT_WINDOW；没授权直接不启动，不弹窗纠缠。TYPE_APPLICATION_OVERLAY 仅 26+，
 * 本仓 minSdk 26，无旧版分支。
 */
class FloatingBallService : Service() {
    companion object {
        const val ACTION_HIDE = "io.github.zjh1934.nianbai.BALL_HIDE"
        fun canDraw(c: Context): Boolean =
            Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var ball: TextView? = null
    private var panel: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var loop: Job? = null
    private var expanded = false
    private var downX = 0f; private var downY = 0f
    private var startX = 0; private var startY = 0
    private var moved = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDraw(this)) {
            EventLog.w(this, EventLog.Tag.SVC, "BALL_NO_PERMISSION", "")
            stopSelf(); return
        }
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        buildView()
        EventLog.i(this, EventLog.Tag.SVC, "BALL_SHOW", "")
        loop = scope.launch {
            while (isActive) { refresh(); delay(600) }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density).toInt()

    private fun buildView() {
        val svc = this@FloatingBallService
        val s = AppGraph.repo(svc).state.value
        val size = px(s.ballSizeDp.coerceIn(36, 80))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 180 }
        params = lp

        val wrap = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        val b = TextView(svc).apply {
            text = "0 / 0"
            setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.parseColor("#3B82F6"))
                setStroke(2, Color.parseColor("#93C5FD"))
            }
            alpha = s.ballAlpha
        }
        b.layoutParams = LinearLayout.LayoutParams(size, size)
        b.setOnTouchListener { _, e -> onTouch(e) }
        ball = b
        val p = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EEFFFFFF")); cornerRadius = px(14).toFloat()
                setStroke(1, Color.parseColor("#D6DEE8"))
            }
            setPadding(px(8), px(8), px(8), px(8))
        }
        fun action(label: String, run: () -> Unit): TextView = TextView(svc).apply {
            text = label; setTextColor(Color.parseColor("#1F2937")); textSize = 12f
            setPadding(px(10), px(7), px(10), px(7))
            setOnClickListener { run() }
        }
        val repo = AppGraph.repo(this)
        p.addView(action("读剪贴板朗读") {
            svc.startActivity(Intent(svc, ClipReadActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            EventLog.i(svc, EventLog.Tag.SVC, "BALL_ACTION", "action=clip_read")
        })
        p.addView(action("停止 / 继续") {
            val next = !repo.state.value.stopped
            repo.setStopped(next)
            if (next) AppGraph.runner(svc).cancelCurrent()
            EventLog.i(svc, EventLog.Tag.SVC, "BALL_ACTION", "action=stop_toggle")
        })
        p.addView(action("重做失败块") {
            val n = repo.state.value.tasks.sumOf { t -> t.segs.count { it.state == TaskState.FAILED } }
            repo.state.value.tasks.forEach { t -> if (t.segs.any { it.state == TaskState.FAILED }) repo.retryFailed(t.id) }
            EventLog.i(svc, EventLog.Tag.SVC, "BALL_ACTION", "action=retry failed=$n")
        })
        p.addView(action("打开声册") {
            svc.startActivity(Intent(svc, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            EventLog.i(svc, EventLog.Tag.SVC, "BALL_ACTION", "action=open_app")
        })
        p.addView(action("收起悬浮球") {
            repo.setFloatingBall(false)
            Intent(svc, FloatingBallService::class.java).setAction(ACTION_HIDE).let { svc.startService(it) }
        })
        panel = p
        wrap.addView(p); wrap.addView(b)
        root = wrap
        try { wm?.addView(wrap, lp) } catch (t: Throwable) {
            EventLog.e(svc, EventLog.Tag.SVC, "BALL_ADD_FAIL", "err=${t.javaClass.simpleName}")
            stopSelf()
        }
    }

    private fun onTouch(e: MotionEvent): Boolean {
        val p = params ?: return false
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX; val dy = e.rawY - downY
                if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                if (moved) {
                    p.x = startX + dx.toInt(); p.y = startY + dy.toInt()
                    try { wm?.updateViewLayout(root, p) } catch (_: Throwable) { }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    expanded = !expanded
                    panel?.visibility = if (expanded) View.VISIBLE else View.GONE
                    EventLog.i(this, EventLog.Tag.SVC, "BALL_TAP", "expanded=$expanded")
                }
                return true
            }
        }
        return false
    }

    private fun refresh() {
        val s = AppGraph.repo(this).state.value
        val doing = s.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.SYNTHESIZING } }
        val cur = doing ?: s.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.QUEUED } }
        val done = cur?.segs?.count { it.state == TaskState.DONE } ?: 0
        val total = cur?.segs?.size ?: 0
        val fails = s.tasks.sumOf { t -> t.segs.count { it.state == TaskState.FAILED } }
        // v0.7.0 · 三态底色：做好的绿、在做的蓝、出错的红；制作中失败块挂在读数旁。
        val tint = when {
            fails > 0 -> Color.parseColor("#D64545")
            total > 0 && done == total -> Color.parseColor("#22A06B")
            total > 0 -> Color.parseColor("#3B82F6")
            else -> Color.parseColor("#3B82F6")
        }
        (ball?.background as? GradientDrawable)?.setColor(tint)
        ball?.text = if (total > 0) "$done/$total" else if (s.stopped) "停" else "念"
        ball?.contentDescription = if (total > 0)
            "正在做 $done / $total 块，失败 $fails 块" else "声册悬浮球"
        // 制作期让位：别的任务在合成时球半透明，不抢视线（老听本两球并存语义）
        ball?.alpha = if (s.tasks.any { t -> t.segs.any { g -> g.state == TaskState.SYNTHESIZING } })
            (s.ballAlpha * 0.55f) else s.ballAlpha
        val size = px(s.ballSizeDp.coerceIn(36, 80))
        if (ball?.layoutParams?.height != size) {
            ball?.layoutParams = LinearLayout.LayoutParams(size, size)
            ball?.alpha = s.ballAlpha
            try { wm?.updateViewLayout(root, params) } catch (_: Throwable) { }
        }
    }

    override fun onDestroy() {
        EventLog.i(this, EventLog.Tag.SVC, "BALL_HIDE", "")
        loop?.cancel(); loop = null
        try { root?.let { wm?.removeView(it) } } catch (_: Throwable) { }
        root = null; scope.cancel()
        super.onDestroy()
    }
}
