package com.lollipop.mediaflow.page.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.lollipop.mediaflow.MainActivity
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.local.LocalMediaStore
import com.lollipop.mediaflow.data.local.MediaChooser
import com.lollipop.mediaflow.data.local.MediaChooser.MediaResult
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.data.local.RootUri
import com.lollipop.mediaflow.data.source.RemoteConnectivity
import com.lollipop.mediaflow.data.source.RemoteProtocols
import com.lollipop.mediaflow.data.source.RemoteSourceConfig
import com.lollipop.mediaflow.data.source.RemoteSourceStore
import com.lollipop.mediaflow.tools.onFailure
import com.lollipop.mediaflow.tools.onSuccess
import com.lollipop.mediaflow.ui.BasicComposeActivity
import com.lollipop.mediaflow.ui.home.plainTextStyle
import com.lollipop.mediaflow.ui.theme.currentThemeColor
import kotlinx.coroutines.launch

/**
 * 来源管理页。
 *
 * 两段内容：
 * 1. **本地**：SAF 根目录列表（沿用原有增删）；
 * 2. **远程**：协议注册表中的来源（协议名 + 别名 + 摘要 + 连接性），点击进入编辑，右侧删除。
 *
 * `+` 按钮弹出类型选择（[SourceTypeDialog]），列表由协议注册表驱动，新增协议无需改本页。
 */
class SourceManagerActivity : BasicComposeActivity() {

    companion object {

        const val PARAMS_VISIBILITY = "mediaVisibility"

        fun start(context: Context, visibility: MediaVisibility) {
            val intent = Intent(context, SourceManagerActivity::class.java)
            intent.putExtra(PARAMS_VISIBILITY, visibility.key)
            if (context !is MainActivity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private var visibility: MediaVisibility = MediaVisibility.Public

    private val rootUriList = SnapshotStateList<RootUri>()

    private val mediaStore by lazy {
        LocalMediaStore.from(visibility)
    }

    private val mediaChooser by lazy {
        MediaChooser(::onChooseResult)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visibility = MediaVisibility.findByKey(intent.getStringExtra(PARAMS_VISIBILITY) ?: "")
        mediaChooser.register(this)
        refreshList()
    }

    private fun onChooseResult(result: MediaResult) {
        lifecycleScope.launch {
            result.remember(
                this@SourceManagerActivity,
                mediaStore
            ).onSuccess {
                reloadCache()
            }.onFailure {
                log.e("onChooseResult: 选择根目录失败", it)
            }
        }
    }

    private fun reloadCache() {
        Snapshot.withMutableSnapshot {
            rootUriList.clear()
            rootUriList.addAll(mediaStore.rootList)
        }
        log.i("reloadCache: 刷新根目录成功: ${rootUriList.size}")
    }

    private fun refreshList() {
        lifecycleScope.launch {
            mediaStore.loadRootUri(this@SourceManagerActivity).onSuccess {
                reloadCache()
            }.onFailure {
                log.e("refreshList: 刷新根目录失败", it)
            }
        }
    }

    private fun removeRootUri(rootUri: RootUri) {
        lifecycleScope.launch {
            mediaStore.remove(this@SourceManagerActivity, rootUri.uri).onFailure {
                reloadCache()
            }
        }
        rootUriList.remove(rootUri)
    }

    private fun showSourceTypeDialog() {
        SourceTypeDialog(
            context = this,
            onLocal = { mediaChooser.launch() },
            onProtocol = { protocol ->
                RemoteSourceEditActivity.start(
                    context = this,
                    visibility = visibility,
                    protocolId = protocol.id
                )
            }
        ).show()
    }

    private fun editRemoteSource(config: RemoteSourceConfig) {
        RemoteSourceEditActivity.start(
            context = this,
            visibility = visibility,
            protocolId = config.protocol,
            sourceId = config.id
        )
    }

    private fun confirmRemoveRemoteSource(config: RemoteSourceConfig) {
        val protocol = RemoteProtocols.find(config.protocol)
        val name = if (protocol == null) {
            config.alias
        } else {
            getString(protocol.displayNameRes) + "·" + config.alias
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.remote_source_delete_title)
            .setMessage(getString(R.string.remote_source_delete_message, name))
            .setPositiveButton(R.string.remote_source_delete_confirm) { _, _ ->
                lifecycleScope.launch {
                    RemoteSourceStore.remove(this@SourceManagerActivity, config.sourceId)
                }
            }
            .setNegativeButton(R.string.remote_source_cancel, null)
            .show()
    }

    @Composable
    override fun Content(innerPadding: PaddingValues) {
        val isVisible by remember { mutableStateOf(visibility == MediaVisibility.Public) }
        val uriList = remember { rootUriList }
        val remoteSources = RemoteSourceStore.sources.value.filter { it.visibility == visibility }
        val connectivity = RemoteSourceStore.connectivity.value
        // 连接性：来源列表就绪（或增删改）后探测一次；并发与超时由仓库控制。
        LaunchedEffect(remoteSources.map { it.id }) {
            if (remoteSources.isNotEmpty()) {
                RemoteSourceStore.probeAll(this@SourceManagerActivity, visibility)
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            if (!isVisible) {
                Icon(
                    modifier = Modifier.size(300.dp),
                    painter = painterResource(id = R.drawable.domino_mask_24),
                    tint = currentThemeColor().buttonText.copy(alpha = 0.08F),
                    contentDescription = null
                )
            }
            ContentColumn(
                innerPadding = innerPadding
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.hint_root_uri_manager),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7F)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                items(uriList) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = it.name,
                            modifier = Modifier.weight(1F)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            modifier = Modifier
                                .clickable {
                                    removeRootUri(it)
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }
                if (remoteSources.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    items(items = remoteSources, key = { it.id }) { config ->
                        RemoteSourceRowItem(
                            config = config,
                            connectivity = connectivity[config.sourceId],
                            onEdit = { editRemoteSource(config) },
                            onDelete = { confirmRemoveRemoteSource(config) }
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Button(
                            onClick = { showSourceTypeDialog() }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 远程来源行：协议名 + 别名 / 摘要 / 连接性；点击进入编辑，右侧删除。
 */
@Composable
private fun RemoteSourceRowItem(
    config: RemoteSourceConfig,
    connectivity: RemoteConnectivity?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val themeColor = currentThemeColor()
    val protocol = RemoteProtocols.find(config.protocol)
    val protocolName = protocol?.let { stringResource(it.displayNameRes) } ?: config.protocol
    val title = if (config.alias.isBlank()) protocolName else "$protocolName·${config.alias}"
    val summary = protocol?.summaryOf(config.values).orEmpty()
    val (statusText, statusColor) = when (connectivity) {
        null, RemoteConnectivity.Unknown -> "" to themeColor.buttonText
        RemoteConnectivity.Checking -> stringResource(R.string.remote_source_connecting) to themeColor.buttonText
        RemoteConnectivity.Ok -> stringResource(R.string.remote_source_connected) to themeColor.buttonText
        is RemoteConnectivity.Failed -> {
            val text = stringResource(R.string.remote_source_connect_failed) +
                (connectivity.detail?.let { ": $it" } ?: "")
            text to MaterialTheme.colorScheme.error
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1F)) {
            Text(
                text = title,
                color = themeColor.buttonText,
                style = plainTextStyle(16.sp),
                fontWeight = FontWeight.Medium
            )
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    color = themeColor.buttonText.copy(alpha = 0.7F),
                    style = plainTextStyle(12.sp),
                    maxLines = 1
                )
            }
            if (statusText.isNotEmpty()) {
                Text(
                    text = statusText,
                    color = statusColor,
                    style = plainTextStyle(12.sp),
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.Delete,
            contentDescription = null,
            modifier = Modifier
                .clickable(onClick = onDelete)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
    HorizontalDivider(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    )
}
