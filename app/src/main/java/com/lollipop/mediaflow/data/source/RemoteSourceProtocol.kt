package com.lollipop.mediaflow.data.source

import android.content.Context
import androidx.annotation.StringRes
import com.lollipop.mediaflow.tools.TaskResult

/**
 * 远程协议描述（协议轴）。
 *
 * 一个实现 = 一种远程来源方式（WebDAV、自研协议……）。它负责「怎么配置、怎么判重、
 * 怎么展示摘要、怎么创建来源实例」，不负责具体的读取逻辑（那是 [RemoteMediaBackend]）。
 *
 * 页面只读本接口：类型对话框取 [displayNameRes]，配置页按 [fields] 渲染表单，
 * 保存前调 [validate] 与 [identityOf]，列表行取 [summaryOf]。
 * 因此新增一种协议**不需要改动任何页面代码**。
 */
interface RemoteSourceProtocol {

    /** 稳定标识，同时作为 [SourceId.Remote.protocol]。 */
    val id: String

    /** 展示名（类型对话框、配置页标题、首页来源行前缀）。 */
    @get:StringRes
    val displayNameRes: Int

    /** 配置页要渲染的字段，顺序即展示顺序。 */
    val fields: List<RemoteField>

    /** 是否支持连接测试；为 false 时配置页隐藏「测试连接」按钮。 */
    val supportsTest: Boolean get() = false

    /**
     * 校验配置。
     *
     * @return 通过返回 `null`；失败返回错误文案的资源 id。
     */
    fun validate(values: Map<String, String>): Int?

    /**
     * 去重键：同一可见性分区内，[protocol] 相同且本键相同即视为同一条来源。
     *
     * 约定：**不得包含口令与别名**——改口令属于编辑同一条来源，改别名同理。
     */
    fun identityOf(values: Map<String, String>): String

    /** 来源管理页的列表摘要（例如服务器地址）；由协议决定展示什么。 */
    fun summaryOf(values: Map<String, String>): String

    /**
     * 连接测试。仅当 [supportsTest] 为 true 时调用。
     *
     * 默认实现返回失败，协议实现必须覆盖。
     */
    suspend fun test(context: Context, config: RemoteSourceConfig): TaskResult<Unit> {
        return TaskResult.Failure(UnsupportedOperationException("test is not supported by $id"))
    }

    /** 用配置创建来源实例。 */
    fun createBackend(config: RemoteSourceConfig): RemoteMediaBackend
}

/**
 * 协议声明的一个配置字段。
 *
 * @param key 存储键，同时是 [RemoteSourceConfig.values] 的键。
 * @param labelRes 输入框标题。
 * @param kind 输入形态（普通文本 / 口令 / 路径）。
 * @param required 是否必填。
 * @param defaultValue 新建来源时的初始值。
 */
class RemoteField(
    val key: String,
    @get:StringRes val labelRes: Int,
    val kind: Kind,
    val required: Boolean,
    val defaultValue: String = ""
) {

    enum class Kind {
        /** 普通文本。 */
        Text,

        /** 口令：密码样式，编辑时留空表示不修改。 */
        Password,

        /** 路径：以 `/` 开头的绝对路径，输入时自动补首尾斜杠。 */
        Path
    }
}
