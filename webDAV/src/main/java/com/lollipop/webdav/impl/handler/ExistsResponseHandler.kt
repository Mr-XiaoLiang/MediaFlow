package com.lollipop.webdav.impl.handler

import com.lollipop.webdav.impl.SardineException
import okhttp3.Response

/** HEAD 请求的存在性判断：404 返回 false，其余按状态校验。 */
class ExistsResponseHandler : ValidatingResponseHandler<Boolean>() {
    @Throws(SardineException::class)
    override fun handleResponse(response: Response): Boolean {
        if (!response.isSuccessful && response.code == 404) return false
        validateResponse(response)
        return true
    }
}
