package com.lollipop.mediaflow.data.webdav

import android.content.Context
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.source.RemoteField
import com.lollipop.mediaflow.data.source.RemoteMediaBackend
import com.lollipop.mediaflow.data.source.RemoteSourceConfig
import com.lollipop.mediaflow.data.source.RemoteSourceProtocol
import com.lollipop.mediaflow.data.source.RemoteSourceStore
import com.lollipop.mediaflow.tools.TaskResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WebDAV 协议描述。
 *
 * 只声明「怎么配置、怎么判重、怎么创建实例」；具体读取在 [WebDavBackend]。
 * 页面通过 [RemoteSourceProtocol] 读取本对象，因此新增协议不会影响页面。
 */
object WebDavProtocol : RemoteSourceProtocol {

    const val PROTOCOL_ID = "webdav"

    override val id: String = PROTOCOL_ID

    override val displayNameRes: Int = R.string.source_webdav

    override val supportsTest: Boolean = true

    override val fields: List<RemoteField> = listOf(
        RemoteField(
            key = WebDavConfig.KEY_BASE_URL,
            labelRes = R.string.webdav_field_base_url,
            kind = RemoteField.Kind.Text,
            required = true
        ),
        RemoteField(
            key = WebDavConfig.KEY_USERNAME,
            labelRes = R.string.webdav_field_username,
            kind = RemoteField.Kind.Text,
            required = false
        ),
        RemoteField(
            key = WebDavConfig.KEY_PASSWORD,
            labelRes = R.string.webdav_field_password,
            kind = RemoteField.Kind.Password,
            required = false
        ),
        RemoteField(
            key = WebDavConfig.KEY_ROOT_PATH,
            labelRes = R.string.webdav_field_root_path,
            kind = RemoteField.Kind.Path,
            required = false,
            defaultValue = "/"
        )
    )

    override fun validate(values: Map<String, String>): Int? {
        val baseUrl = WebDavConfig.normalizeBaseUrl(values[WebDavConfig.KEY_BASE_URL].orEmpty())
        if (baseUrl.isEmpty()) {
            return R.string.webdav_error_base_url
        }
        val rootPath = values[WebDavConfig.KEY_ROOT_PATH].orEmpty().trim()
        if (rootPath.isNotEmpty() && !rootPath.startsWith("/")) {
            return R.string.webdav_error_root_path
        }
        return null
    }

    /**
     * 去重键：规范化地址 + 规范化根目录 + 用户名。
     *
     * 不含口令（改口令属于编辑同一条来源）与别名（别名只是展示）。
     */
    override fun identityOf(values: Map<String, String>): String {
        val baseUrl = WebDavConfig.normalizeBaseUrl(values[WebDavConfig.KEY_BASE_URL].orEmpty())
        val rootPath = WebDavConfig.normalizeRootPath(values[WebDavConfig.KEY_ROOT_PATH].orEmpty())
        val username = values[WebDavConfig.KEY_USERNAME].orEmpty().trim()
        return "$baseUrl|$rootPath|$username"
    }

    override fun summaryOf(values: Map<String, String>): String {
        val baseUrl = WebDavConfig.normalizeBaseUrl(values[WebDavConfig.KEY_BASE_URL].orEmpty())
        if (baseUrl.isEmpty()) {
            return values[WebDavConfig.KEY_BASE_URL].orEmpty()
        }
        val rootPath = WebDavConfig.normalizeRootPath(values[WebDavConfig.KEY_ROOT_PATH].orEmpty())
        return if (rootPath == "/") baseUrl else baseUrl + rootPath.trimStart('/')
    }

    override suspend fun test(context: Context, config: RemoteSourceConfig): TaskResult<Unit> {
        return withContext(Dispatchers.IO) {
            runCatching {
                WebDavClient(WebDavConfig.from(config.values)).test()
            }.fold(
                onSuccess = { TaskResult.Success(Unit) },
                onFailure = { TaskResult.Failure(it) }
            )
        }
    }

    override fun createBackend(config: RemoteSourceConfig): RemoteMediaBackend {
        return WebDavBackend(
            config = config,
            protocolNameRes = displayNameRes,
            initialSort = RemoteSourceStore.sortOf(config.sourceId),
            onSortChanged = { sort -> RemoteSourceStore.persistSort(config.sourceId, sort) }
        )
    }
}
