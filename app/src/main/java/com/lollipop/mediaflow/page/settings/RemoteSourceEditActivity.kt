package com.lollipop.mediaflow.page.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.data.source.RemoteField
import com.lollipop.mediaflow.data.source.RemoteProtocols
import com.lollipop.mediaflow.data.source.RemoteSourceConfig
import com.lollipop.mediaflow.data.source.RemoteSourceException
import com.lollipop.mediaflow.data.source.RemoteSourceProtocol
import com.lollipop.mediaflow.data.source.RemoteSourceStore
import com.lollipop.mediaflow.tools.LocalNetworkPermission
import com.lollipop.mediaflow.tools.TaskResult
import com.lollipop.mediaflow.ui.BasicComposeActivity
import com.lollipop.mediaflow.ui.PreferencesGroup
import com.lollipop.mediaflow.ui.PreferencesTextField
import com.lollipop.mediaflow.ui.home.plainTextStyle
import com.lollipop.mediaflow.ui.theme.currentThemeColor
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 远程来源配置页：**添加与编辑同页**。
 *
 * - 从来源管理页 `+` 进入：空表单，标题为「添加 {协议名}」；
 * - 从来源列表点击进入：预填全部字段，标题为「编辑 {协议名}」，`id` 与可见性不可改。
 *
 * 表单字段由 [RemoteSourceProtocol.fields] 驱动，本页不含任何协议分支；
 * 保存前的校验与去重分别由协议与 [RemoteSourceStore] 负责。
 */
class RemoteSourceEditActivity : BasicComposeActivity() {

    companion object {

        private const val EXTRA_VISIBILITY = "extra_visibility"
        private const val EXTRA_PROTOCOL = "extra_protocol"
        private const val EXTRA_SOURCE_ID = "extra_source_id"

        /**
         * @param sourceId 为空表示新增；非空表示编辑该来源。
         */
        fun start(
            context: Context,
            visibility: MediaVisibility,
            protocolId: String,
            sourceId: String? = null
        ) {
            val intent = Intent(context, RemoteSourceEditActivity::class.java)
            intent.putExtra(EXTRA_VISIBILITY, visibility.key)
            intent.putExtra(EXTRA_PROTOCOL, protocolId)
            intent.putExtra(EXTRA_SOURCE_ID, sourceId.orEmpty())
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private var visibility: MediaVisibility = MediaVisibility.Public

    private lateinit var protocol: RemoteSourceProtocol

    /** 协议解析成功、表单可渲染。协议缺失时页面会立即结束，组合期不得再触碰 [protocol]。 */
    private var ready = false

    private var editingId: String = ""

    private var createdAt: Long = 0L

    /** 编辑模式下原有的口令：输入框留空时沿用。 */
    private var originalPassword: String = ""

    private val aliasState = mutableStateOf("")

    private val valuesState = mutableStateMapOf<String, String>()

    private val errorState = mutableStateOf<String?>(null)

    private val testResultState = mutableStateOf<String?>(null)

    private val testingState = mutableStateOf(false)

    /** 等待本地网络权限授予后再执行的动作（测试连接 / 保存）。 */
    private var pendingLocalNetworkAction: (() -> Unit)? = null

    private val localNetworkLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingLocalNetworkAction
        pendingLocalNetworkAction = null
        if (granted) {
            action?.invoke()
        } else {
            errorState.value = getString(R.string.remote_source_local_network_denied)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visibility = MediaVisibility.findByKey(intent.getStringExtra(EXTRA_VISIBILITY).orEmpty())
        val protocolId = intent.getStringExtra(EXTRA_PROTOCOL).orEmpty()
        val found = RemoteProtocols.find(protocolId)
        if (found == null) {
            finish()
            return
        }
        protocol = found
        ready = true
        editingId = intent.getStringExtra(EXTRA_SOURCE_ID).orEmpty()
        prefill()
        // 远程来源多在局域网内：进入配置页即申请本地网络权限，避免测试连接时才失败。
        if (!LocalNetworkPermission.isGranted(this)) {
            localNetworkLauncher.launch(LocalNetworkPermission.PERMISSION)
        }
    }

    private fun prefill() {
        val existing = RemoteSourceStore.sources.value.firstOrNull { it.id == editingId }
        if (existing == null) {
            aliasState.value = ""
            protocol.fields.forEach { field ->
                valuesState[field.key] = field.defaultValue
            }
            return
        }
        createdAt = existing.createdAt
        aliasState.value = existing.alias
        protocol.fields.forEach { field ->
            val value = existing.values[field.key].orEmpty()
            if (field.kind == RemoteField.Kind.Password) {
                originalPassword = value
                valuesState[field.key] = ""
            } else {
                valuesState[field.key] = value
            }
        }
    }

    /** 由当前表单构造配置（编辑时保留 id / 可见性 / 创建时间）。 */
    private fun buildConfig(): RemoteSourceConfig {
        val values = HashMap<String, String>()
        protocol.fields.forEach { field ->
            val raw = valuesState[field.key].orEmpty()
            values[field.key] = if (field.kind == RemoteField.Kind.Password && raw.isEmpty()) {
                originalPassword
            } else {
                raw
            }
        }
        return RemoteSourceConfig(
            id = editingId.ifEmpty { UUID.randomUUID().toString() },
            protocol = protocol.id,
            visibility = visibility,
            alias = aliasState.value.trim(),
            values = values,
            createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis()
        )
    }

    private fun save() {
        ensureLocalNetwork { doSave() }
    }

    private fun ensureLocalNetwork(action: () -> Unit) {
        if (LocalNetworkPermission.isGranted(this)) {
            action()
            return
        }
        pendingLocalNetworkAction = action
        localNetworkLauncher.launch(LocalNetworkPermission.PERMISSION)
    }

    private fun doSave() {
        errorState.value = null
        testResultState.value = null
        if (aliasState.value.isBlank()) {
            errorState.value = getString(R.string.remote_source_error_alias)
            return
        }
        val config = buildConfig()
        protocol.validate(config.values)?.let {
            errorState.value = getString(it)
            return
        }
        lifecycleScope.launch {
            when (val result = RemoteSourceStore.save(this@RemoteSourceEditActivity, config)) {
                is TaskResult.Success -> finish()
                is TaskResult.Failure -> errorState.value = messageOf(result.error)
            }
        }
    }

    private fun testConnection() {
        if (testingState.value) {
            return
        }
        ensureLocalNetwork { doTestConnection() }
    }

    private fun doTestConnection() {
        errorState.value = null
        testResultState.value = null
        testingState.value = true
        lifecycleScope.launch {
            val result = protocol.test(this@RemoteSourceEditActivity, buildConfig())
            testResultState.value = when (result) {
                is TaskResult.Success -> getString(R.string.remote_source_test_ok)
                is TaskResult.Failure -> getString(R.string.remote_source_test_failed) +
                    (result.error.message?.let { ": $it" } ?: "")
            }
            testingState.value = false
        }
    }

    private fun messageOf(error: Throwable): String {
        if (error is RemoteSourceException) {
            return getString(error.messageRes)
        }
        return error.message ?: getString(R.string.remote_source_test_failed)
    }

    @Composable
    override fun Content(innerPadding: PaddingValues) {
        if (!ready) {
            return
        }
        val themeColor = currentThemeColor()
        val protocolName = stringResource(protocol.displayNameRes)
        val title = if (editingId.isEmpty()) {
            stringResource(R.string.remote_source_add_title, protocolName)
        } else {
            stringResource(R.string.remote_source_edit_title, protocolName)
        }
        ContentColumn(innerPadding = innerPadding) {
            item(key = "title") {
                Text(
                    text = title,
                    color = themeColor.buttonText,
                    style = plainTextStyle(18.sp),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            item(key = "fields") {
                PreferencesGroup {
                    PreferencesTextField(
                        name = stringResource(R.string.remote_source_alias),
                        value = aliasState.value,
                        onValueChange = { aliasState.value = it },
                        placeholder = protocolName
                    )
                    protocol.fields.forEach { field ->
                        PreferencesTextField(
                            name = stringResource(field.labelRes),
                            value = valuesState[field.key].orEmpty(),
                            onValueChange = { valuesState[field.key] = it },
                            isPassword = field.kind == RemoteField.Kind.Password,
                            placeholder = if (field.kind == RemoteField.Kind.Password) {
                                stringResource(R.string.remote_source_password_keep)
                            } else {
                                field.defaultValue
                            }
                        )
                    }
                }
            }
            errorState.value?.let { message ->
                item(key = "error") {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = plainTextStyle(13.sp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            testResultState.value?.let { message ->
                item(key = "test_result") {
                    Text(
                        text = message,
                        color = themeColor.buttonText,
                        style = plainTextStyle(13.sp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            item(key = "actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (protocol.supportsTest) {
                        OutlinedButton(
                            onClick = { testConnection() },
                            enabled = !testingState.value
                        ) {
                            Text(
                                text = if (testingState.value) {
                                    stringResource(R.string.remote_source_testing)
                                } else {
                                    stringResource(R.string.remote_source_test)
                                }
                            )
                        }
                    }
                    Button(onClick = { save() }) {
                        Text(text = stringResource(R.string.remote_source_save))
                    }
                }
            }
        }
    }
}
