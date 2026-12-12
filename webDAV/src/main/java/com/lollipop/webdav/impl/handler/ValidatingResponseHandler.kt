package com.lollipop.webdav.impl.handler

import com.lollipop.webdav.impl.SardineException
import okhttp3.Response

/** 校验响应状态（200-299），否则抛出 SardineException。 */
abstract class ValidatingResponseHandler<T> : ResponseHandler<T> {

    @Throws(SardineException::class)
    protected fun validateResponse(response: Response) {
        if (!response.isSuccessful) {
            val message = "Error contacting ${response.request.url}"
            throw SardineException(message, response.code, response.message)
        }
    }
}
