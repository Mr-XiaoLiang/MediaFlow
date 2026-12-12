package com.lollipop.webdav.impl.handler

import com.lollipop.webdav.impl.SardineException
import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.util.SardineUtil
import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/** 从 LOCK 响应中提取锁令牌。 */
open class LockResponseHandler : ValidatingResponseHandler<String>() {
    @Throws(IOException::class)
    override fun handleResponse(response: Response): String {
        validateResponse(response)
        val body = response.body ?: throw SardineException(
            "No entity found in response", response.code, response.message,
        )
        return getToken(body.byteStream())
    }

    @Throws(IOException::class)
    protected open fun getToken(stream: InputStream): String {
        val prop: Prop = SardineUtil.unmarshal(Prop::class.java, stream)
        return prop.lockdiscovery!!.activelock.iterator().next().locktoken!!.href!!
    }
}
