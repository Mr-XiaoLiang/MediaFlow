package com.lollipop.webdav.impl.handler

import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/** 返回响应体字节流，调用方负责关闭（关闭流即释放连接）。 */
class InputStreamResponseHandler : ValidatingResponseHandler<InputStream>() {

    /** 流交由调用方持有，不能在 execute 内关闭 Response。 */
    override val closesResponse: Boolean get() = false

    @Throws(IOException::class)
    override fun handleResponse(response: Response): InputStream {
        validateResponse(response)
        return response.body!!.byteStream()
    }
}
