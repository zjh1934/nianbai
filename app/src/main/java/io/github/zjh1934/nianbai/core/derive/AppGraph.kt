package io.github.zjh1934.nianbai.core.derive

import android.content.Context
import io.github.zjh1934.nianbai.core.request.GatewayServer
import io.github.zjh1934.nianbai.core.tts.SynthRunner

/**
 * v0.4.0 · 进程级单一真值：Activity 与前台服务必须共用同一个 NbRepository。
 * 老听本靠四份 JSON + 全局 object 互相读写；这里收成一个实例，避免两边状态分裂、
 * 两个 SynthRunner 抢同一条队列。冷启动服务被系统拉起时也是同一个实例。
 */
object AppGraph {
    @Volatile private var repoRef: NbRepository? = null
    @Volatile private var runnerRef: SynthRunner? = null
    @Volatile private var gatewayRef: GatewayServer? = null
    @Volatile private var gatewayPort: Int = -1

    fun repo(c: Context): NbRepository = repoRef ?: synchronized(this) {
        repoRef ?: NbRepository(c.applicationContext).also { repoRef = it }
    }
    fun runner(c: Context): SynthRunner = runnerRef ?: synchronized(this) {
        runnerRef ?: SynthRunner(c.applicationContext, repo(c)).also { runnerRef = it }
    }
    /** 端口变了先停旧的再起新的；开关由调用方按 state.gatewayEnabled 决定。 */
    fun gateway(c: Context, port: Int): GatewayServer {
        val g = gatewayRef
        if (g != null && gatewayPort == port) return g
        return synchronized(this) {
            g?.stop()
            GatewayServer(c.applicationContext, repo(c), port).also {
                gatewayRef = it; gatewayPort = port
            }
        }
    }
    fun stopGateway() { gatewayRef?.stop() }
}
