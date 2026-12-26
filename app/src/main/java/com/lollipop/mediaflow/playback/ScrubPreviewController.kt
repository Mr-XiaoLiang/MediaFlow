package com.lollipop.mediaflow.playback

import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.video.VideoFrameMetadataListener

/**
 * 进度条拖拽期间的画面预览控制器。
 *
 * 拖拽开始：记住原播放状态与 seek 参数、暂停播放、临时切换为 [SeekParameters.CLOSEST_SYNC]
 * （只解码最近关键帧），随后以「单请求在途 + 最新位置覆盖」的方式不断 `seekTo`：
 * 拖动中的位置只覆盖待处理槽，不排队；当前一帧渲染完成后才处理槽里最新的位置。
 *
 * 拖拽结束：丢弃在途请求、恢复原 seek 参数、按最终位置执行一次精确 `seekTo`，
 * 并在拖拽前处于播放状态时恢复播放。
 *
 * 必须只在主线程调用 [start] / [onPositionChanged] / [stop] / [dispose]。
 */
class ScrubPreviewController(private val player: ExoPlayer) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var active = false
    private var inFlight = false
    private var pendingMs = -1L
    private var lastSentMs = Long.MIN_VALUE
    private var wasPlaying = false
    private var savedSeekParameters: SeekParameters? = null
    private var timeoutRunnable: Runnable? = null

    /** 每次发送 seek 自增，用于丢弃过期帧回调 / 超时回调。 */
    @Volatile
    private var generation = 0

    private val frameListener = object : VideoFrameMetadataListener {
        override fun onVideoFrameAboutToBeRendered(
            presentationTimeUs: Long,
            releaseTimeNs: Long,
            format: Format,
            mediaFormat: MediaFormat?
        ) {
            val token = generation
            mainHandler.post { onFrameRendered(token) }
        }
    }

    fun isActive(): Boolean = active

    /** 开始拖拽预览：暂停播放并进入关键帧预览模式；首个位置由 [onPositionChanged] 触发。 */
    fun start() {
        if (active) {
            return
        }
        active = true
        inFlight = false
        pendingMs = -1L
        lastSentMs = Long.MIN_VALUE
        wasPlaying = player.playWhenReady || player.isPlaying
        savedSeekParameters = player.seekParameters
        if (wasPlaying) {
            player.pause()
        }
        player.setVideoFrameMetadataListener(frameListener)
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    }

    /** 拖动中的最新位置：只覆盖待处理位置，不阻塞、不排队。 */
    fun onPositionChanged(positionMs: Long) {
        if (!active) {
            return
        }
        pendingMs = positionMs.coerceAtLeast(0L)
        if (!inFlight && pendingMs != lastSentMs) {
            send(pendingMs)
        }
    }

    /** 结束拖拽：恢复 seek 参数，精确跳到 [finalPositionMs]，并按原状态恢复播放。 */
    fun stop(finalPositionMs: Long) {
        if (!active) {
            return
        }
        val resume = wasPlaying
        active = false
        inFlight = false
        pendingMs = -1L
        generation++
        cancelTimeout()
        player.clearVideoFrameMetadataListener(frameListener)
        val restore = savedSeekParameters
        savedSeekParameters = null
        if (restore != null) {
            player.setSeekParameters(restore)
        } else {
            player.setSeekParameters(SeekParameters.EXACT)
        }
        player.seekTo(finalPositionMs.coerceAtLeast(0L))
        if (resume && !player.isPlaying) {
            player.play()
        }
    }

    /** 页面 / 播放器销毁时释放，不触发额外 seek。 */
    fun dispose() {
        generation++
        cancelTimeout()
        if (active) {
            active = false
            inFlight = false
            pendingMs = -1L
            player.clearVideoFrameMetadataListener(frameListener)
            savedSeekParameters?.let { player.setSeekParameters(it) }
            savedSeekParameters = null
        }
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun send(positionMs: Long) {
        val token = ++generation
        inFlight = true
        lastSentMs = positionMs
        pendingMs = -1L
        player.seekTo(positionMs)
        cancelTimeout()
        val timeout = Runnable { onFrameRendered(token) }
        timeoutRunnable = timeout
        mainHandler.postDelayed(timeout, FRAME_TIMEOUT_MS)
    }

    private fun onFrameRendered(token: Int) {
        if (!active || token != generation) {
            return
        }
        inFlight = false
        cancelTimeout()
        val next = pendingMs
        if (next >= 0L && next != lastSentMs) {
            send(next)
        }
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    companion object {
        /**
         * 等待帧渲染的超时兜底：当目标位置落在与上次相同的关键帧时可能收不到帧回调，
         * 或解码较慢时避免拖拽预览永久停在等待态。
         */
        private const val FRAME_TIMEOUT_MS = 350L
    }
}
