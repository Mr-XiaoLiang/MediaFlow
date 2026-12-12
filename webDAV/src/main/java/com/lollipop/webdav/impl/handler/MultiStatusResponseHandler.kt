package com.lollipop.webdav.impl.handler

import com.lollipop.webdav.impl.SardineException
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.util.SardineUtil
import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/** 解析 WebDAV Multistatus 响应体。 */
open class MultiStatusResponseHandler : ValidatingResponseHandler<Multistatus>() {
    @Throws(IOException::class)
    override fun handleResponse(response: Response): Multistatus {
        validateResponse(response)
        val body = response.body ?: throw SardineException(
            "No entity found in response", response.code, response.message,
        )
        return getMultistatus(body.byteStream())
    }

    @Throws(IOException::class)
    protected open fun getMultistatus(stream: InputStream): Multistatus =
        SardineUtil.unmarshal(Multistatus::class.java, stream)
}
