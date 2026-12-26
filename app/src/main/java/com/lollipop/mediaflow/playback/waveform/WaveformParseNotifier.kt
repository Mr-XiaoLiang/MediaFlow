package com.lollipop.mediaflow.playback.waveform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.page.waveform.WaveformParseActivity
import com.lollipop.mediaflow.page.waveform.WaveformParseService

/**
 * 音量曲线后台解析通知。
 *
 * - 进行中通知（[ONGOING_ID]）：前台服务常驻，展示 `已完成/总数` 与当前视频名，带暂停动作；
 * - 结果通知（[RESULT_ID]）：解析完成或系统后台时长耗尽时发送的普通通知，点击回到解析页。
 * 两个 ID 分离，避免服务退出前台时把结果通知一并清掉。
 */
object WaveformParseNotifier {

    const val CHANNEL_ID = "waveform_parse"
    const val ONGOING_ID = 0x5751
    const val RESULT_ID = 0x5752

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            return
        }
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.waveform_parse_notify_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.waveform_parse_notify_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildProgressNotification(
        context: Context,
        state: WaveformParseManager.UiState
    ): Notification {
        ensureChannel(context)
        val activeName = state.items.firstOrNull { it.docId == state.activeDocId }?.name
        val contentText = if (activeName.isNullOrEmpty()) {
            context.getString(
                R.string.waveform_parse_notify_progress_text_idle,
                state.completed,
                state.total
            )
        } else {
            context.getString(
                R.string.waveform_parse_notify_progress_text,
                state.completed,
                state.total,
                activeName
            )
        }
        val pauseIntent = PendingIntent.getService(
            context,
            REQUEST_PAUSE,
            Intent(context, WaveformParseService::class.java)
                .setAction(WaveformParseService.ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mediaflow)
            .setContentTitle(context.getString(R.string.waveform_parse_notify_progress_title))
            .setContentText(contentText)
            .setContentIntent(openParsePageIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, context.getString(R.string.waveform_parse_notify_pause), pauseIntent)
        if (state.total > 0) {
            builder.setProgress(state.total, state.completed.coerceIn(0, state.total), false)
        }
        return builder.build()
    }

    fun updateProgress(context: Context, state: WaveformParseManager.UiState) {
        try {
            NotificationManagerCompat.from(context)
                .notify(ONGOING_ID, buildProgressNotification(context, state))
        } catch (_: Throwable) {
            // 无通知权限或系统限制时忽略，页面仍可看到状态
        }
    }

    fun cancelOngoing(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(ONGOING_ID)
        } catch (_: Throwable) {
        }
    }

    /** 解析完成：成功 / 失败数量。 */
    fun postComplete(context: Context, success: Int, failed: Int) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mediaflow)
            .setContentTitle(context.getString(R.string.waveform_parse_notify_complete_title))
            .setContentText(
                context.getString(R.string.waveform_parse_notify_complete_text, success, failed)
            )
            .setContentIntent(openParsePageIntent(context))
            .setAutoCancel(true)
            .build()
        notifyResult(context, notification)
    }

    /** 系统后台时长耗尽：提示用户已暂停并可稍后继续。 */
    fun postTimeout(context: Context) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mediaflow)
            .setContentTitle(context.getString(R.string.waveform_parse_notify_timeout_title))
            .setContentText(context.getString(R.string.waveform_parse_notify_timeout_text))
            .setContentIntent(openParsePageIntent(context))
            .setAutoCancel(true)
            .build()
        notifyResult(context, notification)
    }

    private fun notifyResult(context: Context, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(RESULT_ID, notification)
        } catch (_: Throwable) {
            // 无通知权限时忽略
        }
    }

    private fun openParsePageIntent(context: Context): PendingIntent {
        val intent = Intent(context, WaveformParseActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val REQUEST_PAUSE = 0x5701
    private const val REQUEST_OPEN = 0x5702
}
