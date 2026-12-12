package com.lollipop.webdav.impl.handler

import okhttp3.Response
import java.io.IOException

/** 将 HTTP 响应转换为具体结果类型。 */
interface ResponseHandler<T> {
    /**
     * 处理完成后是否由调用方关闭 [Response]。
     *
     * 默认 `true`：一次性处理器读完 body 后立即释放连接。
     * 流式处理器（返回值本身是响应体流）应返回 `false`，由使用方关闭流时释放。
     */
    val closesResponse: Boolean get() = true

    @Throws(IOException::class)
    fun handleResponse(response: Response): T
}
