package com.lollipop.mediaflow.data.source

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.lollipop.mediaflow.data.common.MediaSort

/**
 * 来源级浏览排序状态（协议中立）。
 *
 * 详情页的排序菜单与播放页的集合顺序共用这一份，因此「播放顺序与页面一致」由结构保证，
 * 不需要跨页搬运列表。
 *
 * @param persist 排序变更的落盘回调（由 [RemoteSourceStore] 注入，写入来源自己的配置文件）。
 */
class RemoteSortState(
    initial: MediaSort,
    private val persist: (MediaSort) -> Unit
) {

    private val stateImpl = mutableStateOf(initial)

    val sort: State<MediaSort> get() = stateImpl

    fun set(sort: MediaSort) {
        if (stateImpl.value == sort) {
            return
        }
        stateImpl.value = sort
        persist(sort)
    }
}
