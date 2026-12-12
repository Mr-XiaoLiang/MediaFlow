package com.lollipop.webdav.impl.handler

import okhttp3.Response
import java.io.IOException

/** 只执行请求并校验响应，不返回结果。 */
class VoidResponseHandler : ValidatingResponseHandler<Void?>() {
    @Throws(IOException::class)
    override fun handleResponse(response: Response): Void? {
        validateResponse(response)
        return null
    }
}
