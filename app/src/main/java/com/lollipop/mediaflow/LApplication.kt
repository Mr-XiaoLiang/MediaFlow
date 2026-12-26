package com.lollipop.mediaflow

import android.app.Application
import com.lollipop.mediaflow.data.source.RemoteProtocols
import com.lollipop.mediaflow.data.source.RemoteSourceStore
import com.lollipop.mediaflow.data.webdav.WebDavProtocol
import com.lollipop.mediaflow.tools.CrashHelper
import com.lollipop.mediaflow.tools.LLog
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import com.lollipop.mediaflow.data.local.ArchiveManager
import com.lollipop.mediaflow.data.local.LocalState
import com.lollipop.mediaflow.playback.waveform.WaveformParseManager
import com.lollipop.mediaflow.tools.Preferences
import com.lollipop.mediaflow.tools.Tasks
import com.lollipop.mediaflow.ui.guide.GuideSeenStore
import kotlinx.coroutines.Dispatchers

class LApplication : Application() {

    companion object {
        var launchTime = 0L
    }

    private val log = registerLog()

    override fun onCreate() {
        super.onCreate()
        CrashHelper.register(this)
        LLog.isDebug = BuildConfig.DEBUG
        launchTime = System.currentTimeMillis()
        Preferences.init(this)
        // 引导记录另存独立偏好文件：与主偏好隔离，设置页重置时可整体清空而不误伤其它设置
        GuideSeenStore.init(this)
        // 类的加载早于生命周期，State 不适懒加载，这里统一显式初始化各来源的业务状态
        // （从 Preferences 注入持久化的 scopeId 等），确保重启 APP 不丢失状态。
        LocalState.initAll()
        WaveformParseManager.init(this)
        initRemoteSources()
        preload()
    }

    /**
     * 远程来源：先登记协议，再异步载入配置并装配实例。
     *
     * 载入完成前首页没有远程行，完成后由 State 驱动出现——不需要页面等待。
     */
    private fun initRemoteSources() {
        RemoteProtocols.register(WebDavProtocol)
        Tasks.launch(Dispatchers.IO) {
            RemoteSourceStore.init(this@LApplication)
        }
    }

    private fun preload() {
        ArchiveManager.init(this)
    }

}
