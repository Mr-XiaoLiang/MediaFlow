package com.lollipop.mediaflow.data.source

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.State
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.common.MediaSort
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.local.MediaVisibility

/**
 * 远程来源实例契约（**一个实例 = 一条来源**：协议 + 参数 + 可见性）。
 *
 * 与本地 [MediaBackend] 的区别（详见方案 §3.5）：
 * - 本地是「一次发布拍平列表 + 目录树 + 版本号」；
 * - 远程是「按目录懒加载」，目录即边界，没有目录树、没有全局版本号。
 *
 * 因此远程不继承 [MediaBackend]，也不使用 [MediaCatalog] / [MediaView]，
 * 避免把「空目录」误判成「没有来源」等本地语义带进远程。
 */
interface RemoteMediaBackend {

    /** 本实例对应的来源配置（用于实例复用判定与连接测试）。 */
    val config: RemoteSourceConfig

    val sourceId: SourceId.Remote

    val visibility: MediaVisibility

    /** 用户自定义别名（不含协议前缀）。 */
    val alias: String

    /** 协议展示名；首页来源行标题形如「协议名·别名」。 */
    @get:StringRes
    val protocolNameRes: Int

    /** 来源级浏览排序：详情页菜单与播放列表共用同一份。 */
    val sort: State<MediaSort>

    fun setSort(sort: MediaSort)

    /** 根目录快照：首页来源行直接观察。 */
    val root: State<RemoteFolder>

    /** 浏览根路径（面包屑与「返回上一层」都不越过它）。 */
    val rootPath: String

    /** 目录的展示名（末段名称；根返回协议约定的名字）。 */
    fun nameOf(path: String): String

    /** 上一级；已在浏览根时返回 null。 */
    fun parentOf(path: String): String?

    /** 祖先链：当前目录在前，逐级向上，止于 [rootPath]。 */
    fun ancestorsOf(path: String): List<String>

    /** 指定目录的快照：同一 `path` 复用同一 State 实例。 */
    fun folder(path: String): State<RemoteFolder>

    /** 缓存投影：不联网，只把已有快照推给 UI。 */
    suspend fun fill(context: Context)

    /** 刷新根目录。 */
    suspend fun refresh(context: Context)

    /** 加载指定目录；[force] 为 true 时忽略缓存。 */
    suspend fun load(context: Context, path: String, force: Boolean)

    /** 缓存优先：已加载则直接返回，否则联网一次。 */
    suspend fun ensureLoaded(context: Context, path: String)

    /**
     * 某目录下指定媒体类型的条目，已按浏览排序（不含文件夹）。
     *
     * 供播放页与侧栏使用；内部读取 [folder] 与 [sort] 两个 Compose State，
     * 因此调用方在组合期读取时会自动订阅变化。
     */
    fun mediaOf(path: String, mediaType: MediaType): List<LMedia>

    /** 播放 / 图片的鉴权头提供者；匿名访问返回 null。 */
    val authProvider: RemoteAuth.Provider?
}

/**
 * 来源连接性（运行期状态，不落盘）。
 */
sealed interface RemoteConnectivity {

    /** 尚未检测。 */
    data object Unknown : RemoteConnectivity

    /** 正在检测。 */
    data object Checking : RemoteConnectivity

    /** 连接正常。 */
    data object Ok : RemoteConnectivity

    /** 连接失败；[detail] 为可选的简短原因（如 "HTTP 401"）。 */
    class Failed(val detail: String?) : RemoteConnectivity
}

/**
 * 带资源 id 的来源错误，供配置页 / 来源管理页直接展示本地化文案。
 */
class RemoteSourceException(@StringRes val messageRes: Int) : Exception("remote source error: $messageRes")
