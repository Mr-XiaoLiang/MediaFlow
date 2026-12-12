package com.lollipop.mediaflow.data.webdav

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.RemoteFolder
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 目录快照缓存（一个来源一个实例）。
 *
 * - 键为浏览路径（[WebDavPath.normalizeId] 之后）；
 * - 同一个路径复用同一个 `MutableState`，UI 直接订阅；
 * - 同一路径的并发加载合并为一个任务（首页多个分页会同时触发）；
 * - 已成功加载（`version >= 0`）且非强制时直接返回，不联网；
 * - 最多保留 [MAX_FOLDERS] 个目录，超出按最近最少使用淘汰（不淘汰加载中的）。
 *
 * 线程：状态写入固定在 [scope]（Main.immediate）；网络由 [loader] 自行切 IO。
 */
class WebDavFolderCache(
    private val loader: suspend (String) -> List<RemoteEntry>
) {

    private val log by lazy { registerLog() }

    private val states = HashMap<String, MutableState<RemoteFolder>>()

    /** 访问顺序（末尾为最近使用）。 */
    private val accessOrder = LinkedHashMap<String, Unit>()

    private val inFlight = HashMap<String, Deferred<Unit>>()

    private val loadMutex = Mutex()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var version = 0L

    /** 取某目录的快照（同一路径复用同一 State）。 */
    fun stateOf(path: String): State<RemoteFolder> {
        return mutableOf(WebDavPath.normalizeId(path))
    }

    /** 当前快照（组合期读取会订阅变化）。 */
    fun snapshotOf(path: String): RemoteFolder {
        return stateOf(path).value
    }

    /**
     * 加载目录。
     *
     * @param force true 时忽略缓存（下拉刷新 / 重试）。
     */
    suspend fun load(path: String, force: Boolean) {
        val id = WebDavPath.normalizeId(path)
        val state = mutableOf(id)
        val job = loadMutex.withLock {
            if (!force && state.value.version >= 0) {
                return
            }
            inFlight[id] ?: scope.async { runLoad(id, state) }.also { job ->
                inFlight[id] = job
                job.invokeOnCompletion {
                    synchronized(inFlight) {
                        if (inFlight[id] === job) {
                            inFlight.remove(id)
                        }
                    }
                }
            }
        }
        runCatching { job.await() }
    }

    private fun mutableOf(id: String): MutableState<RemoteFolder> {
        synchronized(states) {
            accessOrder.remove(id)
            accessOrder[id] = Unit
            return states.getOrPut(id) { mutableStateOf(RemoteFolder.initial(id)) }
        }
    }

    private suspend fun runLoad(id: String, state: MutableState<RemoteFolder>) {
        val previous = state.value
        state.value = RemoteFolder(
            path = id,
            entries = previous.entries,
            isLoading = true,
            error = null,
            version = previous.version
        )
        val result = runCatching { loader(id) }
        result.exceptionOrNull()?.let { error ->
            log.e("load folder failed: $id", error)
        }
        val nextVersion = ++version
        state.value = result.fold(
            onSuccess = { entries ->
                RemoteFolder(
                    path = id,
                    entries = entries,
                    isLoading = false,
                    error = null,
                    version = nextVersion
                )
            },
            onFailure = { error ->
                RemoteFolder(
                    path = id,
                    entries = previous.entries,
                    isLoading = false,
                    error = error,
                    version = nextVersion
                )
            }
        )
        trim()
    }

    /** 超出上限时按最久未使用淘汰（加载中的保留）。 */
    private fun trim() {
        synchronized(states) {
            if (states.size <= MAX_FOLDERS) {
                return
            }
            val evict = ArrayList<String>()
            for (key in accessOrder.keys) {
                if (states.size - evict.size <= MAX_FOLDERS) {
                    break
                }
                val state = states[key] ?: continue
                if (!state.value.isLoading) {
                    evict.add(key)
                }
            }
            evict.forEach { key ->
                states.remove(key)
                accessOrder.remove(key)
            }
        }
    }

    private companion object {
        const val MAX_FOLDERS = 64
    }
}
