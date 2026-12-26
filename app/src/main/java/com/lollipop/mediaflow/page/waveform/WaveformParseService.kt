package com.lollipop.mediaflow.page.waveform

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.lollipop.mediaflow.playback.waveform.WaveformParseManager
import com.lollipop.mediaflow.playback.waveform.WaveformParseNotifier

/**
 * 音量曲线后台解析前台服务。
 *
 * 实际队列与状态由 [WaveformParseManager] 持有；本服务只负责：
 * - 将进程提升为前台服务并展示进度通知；
 * - 处理通知上的暂停动作；
 * - 在系统后台时长配额耗尽（API 35+ `onTimeout`）时通知管理器并退出。
 */
class WaveformParseService : Service() {

    companion object {
        const val ACTION_START = "com.lollipop.mediaflow.action.START_WAVEFORM_PARSE"
        const val ACTION_PAUSE = "com.lollipop.mediaflow.action.PAUSE_WAVEFORM_PARSE"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PAUSE) {
            WaveformParseManager.pause()
            return START_NOT_STICKY
        }
        WaveformParseNotifier.ensureChannel(this)
        val notification = WaveformParseNotifier.buildProgressNotification(
            this,
            WaveformParseManager.state.value
        )
        try {
            when {
                Build.VERSION.SDK_INT >= 35 -> startForeground(
                    WaveformParseNotifier.ONGOING_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                )

                Build.VERSION.SDK_INT >= 29 -> startForeground(
                    WaveformParseNotifier.ONGOING_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )

                else -> startForeground(WaveformParseNotifier.ONGOING_ID, notification)
            }
        } catch (_: Throwable) {
            WaveformParseManager.onServiceStartFailed()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        WaveformParseManager.onSystemTimeout()
        stopSelf()
    }

    override fun onDestroy() {
        WaveformParseManager.onServiceDestroyed()
        super.onDestroy()
    }
}
