package com.lollipop.mediaflow.data.source

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.common.MediaSort
import com.lollipop.mediaflow.data.local.ConfigHelper
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import com.lollipop.mediaflow.tools.TaskResult
import com.lollipop.mediaflow.tools.Tasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 远程来源仓库（协议中立）。
 *
 * 职责：
 * 1. **持久化**：全部来源配置写在 `files/config/remote_sources.json`，与本地数据（`Media.db`）完全隔离；
 * 2. **去重**：同一可见性分区内，协议相同且 [RemoteSourceProtocol.identityOf] 相同即视为同一条来源；
 * 3. **实例装配**：配置 → [RemoteMediaBackend]，按可见性分区注册进 [MediaBackends]，并登记鉴权头；
 * 4. **连接性**：进入来源管理页时按来源探测一次，结果只存运行期。
 *
 * 线程约定：文件读写与网络在 IO；Compose State 只在 Main 写入。
 */
object RemoteSourceStore {

    private const val FILE_NAME = "remote_sources.json"
    private const val KEY_VERSION = "version"
    private const val KEY_SOURCES = "sources"
    private const val KEY_SORTS = "sorts"
    private const val FORMAT_VERSION = 1

    private const val PROBE_TIMEOUT_MS = 15_000L
    private const val PROBE_CONCURRENCY = 2

    private val log by lazy { registerLog() }

    private val sourcesState = mutableStateOf<List<RemoteSourceConfig>>(emptyList())

    /** 全部来源配置（两分区合并；分区过滤在取用时做）。 */
    val sources: State<List<RemoteSourceConfig>> get() = sourcesState

    private val connectivityState = mutableStateOf<Map<SourceId.Remote, RemoteConnectivity>>(emptyMap())

    /** 连接性（运行期，不落盘）。 */
    val connectivity: State<Map<SourceId.Remote, RemoteConnectivity>> get() = connectivityState

    /** 排序单独存放，变更不产生新的配置对象，因此不会触发实例重建。 */
    private val sorts = ConcurrentHashMap<String, MediaSort>()

    /** 按 [SourceId.key] 持有实例（与探测、排序、删除使用同一套键）。 */
    private val backends = LinkedHashMap<String, RemoteMediaBackend>()

    private val probeJobs = HashMap<String, Job>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val initMutex = Mutex()
    private val writeMutex = Mutex()

    private var initialized = false
    private var appContext: Context? = null

    // ---------------------------------------------------------------------
    // 初始化
    // ---------------------------------------------------------------------

    /** 载入配置、创建实例并注册。可重复调用（只生效一次）。 */
    suspend fun init(context: Context) {
        initMutex.withLock {
            appContext = context.applicationContext
            if (initialized) {
                return
            }
            initialized = true
            val json = readConfig(context)
            val configs = decodeSources(json)
            decodeSorts(json).forEach { (key, sort) -> sorts[key] = sort }
            withContext(Dispatchers.Main.immediate) {
                sourcesState.value = configs
                rebuild(context)
            }
        }
    }

    // ---------------------------------------------------------------------
    // 增删改
    // ---------------------------------------------------------------------

    /**
     * 保存（新增或更新）一条来源。
     *
     * 顺序：协议校验 → 去重 → 落盘 → 提交内存 → 重建实例。
     * 落盘失败时内存不变，避免「界面有、文件没有」。
     */
    suspend fun save(context: Context, config: RemoteSourceConfig): TaskResult<Unit> {
        val protocol = RemoteProtocols.find(config.protocol)
            ?: return TaskResult.Failure(RemoteSourceException(R.string.remote_source_protocol_unknown))
        protocol.validate(config.values)?.let {
            return TaskResult.Failure(RemoteSourceException(it))
        }
        findDuplicate(config)?.let {
            return TaskResult.Failure(RemoteSourceException(R.string.remote_source_duplicate))
        }
        val newList = sourcesState.value.toMutableList().apply {
            val index = indexOfFirst { it.id == config.id }
            if (index >= 0) {
                set(index, config)
            } else {
                add(config)
            }
        }
        val result = persist(context, newList)
        if (result is TaskResult.Failure) {
            return result
        }
        withContext(Dispatchers.Main.immediate) {
            sourcesState.value = newList
            rebuild(context)
        }
        return TaskResult.Success(Unit)
    }

    /** 删除一条来源：注销鉴权 → 移除实例 → 落盘 → 提交内存。 */
    suspend fun remove(context: Context, sourceId: SourceId.Remote): TaskResult<Unit> {
        val newList = sourcesState.value.filterNot { it.sourceId == sourceId }
        // 先清掉排序，再落盘，避免文件里残留已删除来源的排序项。
        sorts.remove(sourceId.key)
        val result = persist(context, newList)
        if (result is TaskResult.Failure) {
            return result
        }
        probeJobs.remove(sourceId.key)?.cancel()
        withContext(Dispatchers.Main.immediate) {
            sourcesState.value = newList
            rebuild(context)
            connectivityState.value = connectivityState.value - sourceId
        }
        return TaskResult.Success(Unit)
    }

    /** 去重判定：同一分区、同一协议、同一 identity，且不是自己。 */
    fun findDuplicate(config: RemoteSourceConfig): RemoteSourceConfig? {
        val protocol = RemoteProtocols.find(config.protocol) ?: return null
        val identity = protocol.identityOf(config.values)
        return sourcesState.value.firstOrNull { item ->
            item.id != config.id &&
                item.visibility == config.visibility &&
                item.protocol == config.protocol &&
                protocol.identityOf(item.values) == identity
        }
    }

    /** 某来源的持久化排序（未记录时默认名称顺序）。 */
    fun sortOf(sourceId: SourceId.Remote): MediaSort {
        return sorts[sourceId.key] ?: MediaSort.NameAsc
    }

    /** 排序变更落盘（由 [RemoteSortState] 回调，不重建实例）。 */
    internal fun persistSort(sourceId: SourceId.Remote, sort: MediaSort) {
        sorts[sourceId.key] = sort
        val context = appContext ?: return
        Tasks.launch(Dispatchers.IO) {
            writeMutex.withLock {
                persist(context, sourcesState.value)
            }
        }
    }

    // ---------------------------------------------------------------------
    // 连接性
    // ---------------------------------------------------------------------

    /** 探测单条来源（同一来源在探测中时复用同一任务）。 */
    fun probe(context: Context, sourceId: SourceId.Remote) {
        if (probeJobs[sourceId.key]?.isActive == true) {
            return
        }
        val backend = backends[sourceId.key] ?: return
        val protocol = RemoteProtocols.find(sourceId.protocol) ?: return
        if (!protocol.supportsTest) {
            return
        }
        probeJobs[sourceId.key] = scope.launch {
            updateConnectivity(sourceId, RemoteConnectivity.Checking)
            val result = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                runCatching { protocol.test(context, backend.config) }.getOrNull()
            }
            val state = when {
                result == null -> RemoteConnectivity.Failed(null)
                result is TaskResult.Success -> RemoteConnectivity.Ok
                else -> RemoteConnectivity.Failed(result.errorOrNull()?.message)
            }
            updateConnectivity(sourceId, state)
        }
    }

    /** 探测某分区的全部来源（并发上限 [PROBE_CONCURRENCY]）。 */
    suspend fun probeAll(context: Context, visibility: MediaVisibility) {
        val targets = sourcesState.value.filter { it.visibility == visibility }
        if (targets.isEmpty()) {
            return
        }
        val semaphore = Semaphore(PROBE_CONCURRENCY)
        coroutineScope {
            targets.forEach { config ->
                launch {
                    semaphore.withPermit {
                        probeOne(context, config.sourceId)
                    }
                }
            }
        }
    }

    private suspend fun probeOne(context: Context, sourceId: SourceId.Remote) {
        val backend = backends[sourceId.key] ?: return
        // 探测期间来源可能已被删除：完成后不再回写状态。
        val protocol = RemoteProtocols.find(sourceId.protocol) ?: return
        if (!protocol.supportsTest) {
            return
        }
        withContext(Dispatchers.Main.immediate) {
            updateConnectivity(sourceId, RemoteConnectivity.Checking)
        }
        val result = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            runCatching { protocol.test(context, backend.config) }.getOrNull()
        }
        val state = when {
            result == null -> RemoteConnectivity.Failed(null)
            result is TaskResult.Success -> RemoteConnectivity.Ok
            else -> RemoteConnectivity.Failed(result.errorOrNull()?.message)
        }
        withContext(Dispatchers.Main.immediate) {
            if (backends.containsKey(sourceId.key)) {
                updateConnectivity(sourceId, state)
            }
        }
    }

    private fun updateConnectivity(sourceId: SourceId.Remote, state: RemoteConnectivity) {
        connectivityState.value = connectivityState.value.toMutableMap().apply {
            put(sourceId, state)
        }
    }

    // ---------------------------------------------------------------------
    // 实例装配
    // ---------------------------------------------------------------------

    /**
     * 按当前配置重建实例。
     *
     * 连接参数未变的实例**直接复用**（保住目录缓存）；被替换 / 移除的实例注销鉴权头。
     */
    private fun rebuild(context: Context, force: Boolean = false) {
        val previous = LinkedHashMap(backends)
        backends.clear()
        val byVisibility = HashMap<MediaVisibility, MutableList<RemoteMediaBackend>>()
        for (config in sourcesState.value) {
            val protocol = RemoteProtocols.find(config.protocol)
            if (protocol == null) {
                log.e("rebuild: unknown protocol ${config.protocol}, source=${config.id}")
                continue
            }
            val reused = previous.remove(config.sourceId.key)
            val backend = if (!force && reused != null && reused.config == config) {
                reused
            } else {
                reused?.let { dispose(it) }
                protocol.createBackend(config).also { it.setSort(sortOf(config.sourceId)) }
            }
            backends[config.sourceId.key] = backend
            byVisibility.getOrPut(config.visibility) { ArrayList() }.add(backend)
        }
        // 已删除的来源：注销鉴权头。
        previous.values.forEach { dispose(it) }
        // 现存实例：登记鉴权头（幂等），并预热根目录（首页来源行无需自行触发加载）。
        backends.values.forEach { backend ->
            backend.authProvider?.let { RemoteAuth.register(it) }
            scope.launch { backend.ensureLoaded(context, backend.rootPath) }
        }
        MediaBackends.setRemote(
            MediaVisibility.Public,
            byVisibility[MediaVisibility.Public] ?: emptyList()
        )
        MediaBackends.setRemote(
            MediaVisibility.Private,
            byVisibility[MediaVisibility.Private] ?: emptyList()
        )
    }

    /**
     * 强制重建全部来源实例（丢弃目录缓存与在途请求）。
     *
     * 用于「本地网络权限刚被授予」这类场景：之前的连接一直挂起直到超时，
     * 复用旧实例只会继续等同一个请求，必须换新实例重新发起。
     */
    suspend fun reload(context: Context) {
        withContext(Dispatchers.Main.immediate) {
            rebuild(context, force = true)
        }
    }

    private fun dispose(backend: RemoteMediaBackend) {
        backend.authProvider?.let { RemoteAuth.unregister(it) }
    }

    // ---------------------------------------------------------------------
    // 持久化
    // ---------------------------------------------------------------------

    private suspend fun readConfig(context: Context): JSONObject {
        return withContext(Dispatchers.IO) {
            ConfigHelper(FILE_NAME).load(context).getOrNull() ?: JSONObject()
        }
    }

    private suspend fun persist(
        context: Context,
        configs: List<RemoteSourceConfig>
    ): TaskResult<Unit> {
        return withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val helper = ConfigHelper(FILE_NAME)
                helper.jsonConfig.put(KEY_VERSION, FORMAT_VERSION)
                helper.jsonConfig.put(KEY_SOURCES, encodeSources(configs))
                helper.jsonConfig.put(KEY_SORTS, encodeSorts())
                helper.save(context)
            }
        }
    }

    private fun encodeSources(configs: List<RemoteSourceConfig>): JSONArray {
        val array = JSONArray()
        for (config in configs) {
            val values = JSONObject()
            config.values.forEach { (key, value) -> values.put(key, value) }
            array.put(
                JSONObject().apply {
                    put("id", config.id)
                    put("protocol", config.protocol)
                    put("visibility", config.visibility.key)
                    put("alias", config.alias)
                    put("values", values)
                    put("createdAt", config.createdAt)
                }
            )
        }
        return array
    }

    private fun encodeSorts(): JSONObject {
        val json = JSONObject()
        sorts.forEach { (key, sort) -> json.put(key, sort.key) }
        return json
    }

    private fun decodeSources(json: JSONObject): List<RemoteSourceConfig> {
        val array = json.optJSONArray(KEY_SOURCES) ?: return emptyList()
        val result = ArrayList<RemoteSourceConfig>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            val protocol = item.optString("protocol")
            if (id.isEmpty() || protocol.isEmpty()) {
                continue
            }
            val values = HashMap<String, String>()
            item.optJSONObject("values")?.let { valueJson ->
                valueJson.keys().forEach { key ->
                    values[key] = valueJson.optString(key)
                }
            }
            result.add(
                RemoteSourceConfig(
                    id = id,
                    protocol = protocol,
                    visibility = MediaVisibility.findByKey(item.optString("visibility")),
                    alias = item.optString("alias"),
                    values = values,
                    createdAt = item.optLong("createdAt", 0L)
                )
            )
        }
        return result
    }

    private fun decodeSorts(json: JSONObject): Map<String, MediaSort> {
        val sortJson = json.optJSONObject(KEY_SORTS) ?: return emptyMap()
        val result = HashMap<String, MediaSort>()
        sortJson.keys().forEach { key ->
            MediaSort.findByKey(sortJson.optString(key))?.let { result[key] = it }
        }
        return result
    }
}
