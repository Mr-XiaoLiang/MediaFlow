package com.lollipop.mediaflow.page.waveform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.playback.waveform.WaveformParseManager
import com.lollipop.mediaflow.playback.waveform.WaveformParseManager.Status
import com.lollipop.mediaflow.playback.waveform.WaveformParseManager.ItemState
import com.lollipop.mediaflow.tools.DisplayFormater
import com.lollipop.mediaflow.tools.PrivacyLock
import com.lollipop.mediaflow.ui.BasicComposeActivity
import com.lollipop.mediaflow.ui.image.MediaImage
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 音量曲线后台解析页。
 *
 * 顶部环形进度展示已完成数量 / 本地视频总数；下方为待解析视频列表（缩略图 + 名称 + 时长 + 状态），
 * 按视频时长从短到长排列；底部单一按钮在开始 / 暂停 / 继续之间切换。
 * 页面只读 [WaveformParseManager.state]，关闭重开自动与服务同步。
 */
class WaveformParseActivity : BasicComposeActivity() {

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, WaveformParseActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun Content(innerPadding: PaddingValues) {
        val uiState by WaveformParseManager.state
        val privacyLocked by PrivacyLock.lockState
        var hasNotificationPermission by remember { mutableStateOf(hasNotificationPermission()) }
        var pendingStart by remember { mutableStateOf(false) }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasNotificationPermission = granted
            if (pendingStart) {
                pendingStart = false
                WaveformParseManager.start()
            }
        }

        LaunchedEffect(Unit) {
            hasNotificationPermission = hasNotificationPermission()
        }
        // 隐私模式切换后按当前可见性重新扫描（锁定时不展示隐私分区视频）
        LaunchedEffect(privacyLocked) {
            WaveformParseManager.refresh()
        }

        fun startWithPermissionCheck() {
            if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
                pendingStart = true
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                WaveformParseManager.start()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onBackPressedDispatcher.onBackPressed() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.content_desc_back)
                    )
                }
                Text(
                    text = stringResource(R.string.waveform_parse_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                RingProgress(
                    completed = uiState.completed,
                    total = uiState.total,
                    modifier = Modifier.size(160.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${uiState.completed} / ${uiState.total}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.waveform_parse_progress_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val errorText = uiState.error
            if (!errorText.isNullOrEmpty()) {
                InfoBanner(text = errorText, isError = true)
            }
            if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission) {
                InfoBanner(
                    text = stringResource(R.string.waveform_parse_hint_notification),
                    isError = false
                )
            }
            InfoBanner(
                text = stringResource(R.string.waveform_parse_hint_system_limit),
                isError = false
            )

            Text(
                text = stringResource(R.string.waveform_parse_section_pending),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
            )

            if (uiState.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1F)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val emptyText = if (uiState.total == 0) {
                        stringResource(R.string.waveform_parse_empty_all)
                    } else {
                        stringResource(R.string.waveform_parse_empty_pending)
                    }
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1F)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(uiState.items, key = { it.docId }) { item ->
                        VideoParseRow(item)
                    }
                }
            }

            val isRunning = uiState.status == Status.RUNNING
            val buttonText = when {
                isRunning -> stringResource(R.string.waveform_parse_button_pause)
                uiState.status == Status.PAUSED || uiState.status == Status.INTERRUPTED ->
                    stringResource(R.string.waveform_parse_button_resume)

                else -> stringResource(R.string.waveform_parse_button_start)
            }
            Button(
                onClick = {
                    if (isRunning) {
                        WaveformParseManager.pause()
                    } else {
                        startWithPermissionCheck()
                    }
                },
                enabled = isRunning || uiState.items.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 12.dp)
                    .height(48.dp)
            ) {
                Text(text = buttonText, fontSize = 16.sp)
            }
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < 33) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Composable
    private fun RingProgress(
        completed: Int,
        total: Int,
        modifier: Modifier = Modifier
    ) {
        val themeColor = currentThemeColor()
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val progressColor = themeColor.buttonSlider.copy(alpha = 1F)
        val fraction = if (total > 0) {
            (completed.toFloat() / total).coerceIn(0F, 1F)
        } else {
            0F
        }
        Canvas(modifier = modifier) {
            val strokeWidth = 14.dp.toPx()
            val inset = strokeWidth / 2F
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = 0F,
                sweepAngle = 360F,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (fraction > 0F) {
                drawArc(
                    color = progressColor,
                    startAngle = -90F,
                    sweepAngle = 360F * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
    }

    @Composable
    private fun InfoBanner(text: String, isError: Boolean) {
        val background = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
        val contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(background)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
        }
    }

    @Composable
    private fun VideoParseRow(item: WaveformParseManager.Item) {
        val themeColor = currentThemeColor()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6F))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaImage(
                data = item.uri,
                modifier = Modifier
                    .size(width = 96.dp, height = 60.dp)
                    .clip(RoundedCornerShape(8.dp)),
                targetSize = IntSize(192, 120)
            )
            Column(
                modifier = Modifier
                    .weight(1F)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = DisplayFormater.formatTime(item.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val statusText = when (item.state) {
                        ItemState.RUNNING -> stringResource(
                            R.string.waveform_parse_item_parsing,
                            item.progress
                        )

                        ItemState.FAILED -> stringResource(
                            R.string.waveform_parse_item_failed,
                            item.error ?: stringResource(R.string.waveform_parse_failed_unknown)
                        )

                        else -> stringResource(R.string.waveform_parse_item_pending)
                    }
                    val statusColor: Color = when (item.state) {
                        ItemState.RUNNING -> themeColor.buttonSlider.copy(alpha = 1F)
                        ItemState.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
