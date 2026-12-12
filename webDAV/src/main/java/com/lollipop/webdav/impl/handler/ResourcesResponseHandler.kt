package com.lollipop.webdav.impl.handler

import android.util.Log
import com.lollipop.webdav.DavResource
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.Response as ModelResponse
import okhttp3.Response
import java.io.IOException
import java.net.URISyntaxException

/** 把 Multistatus 中的每条响应转换为 DavResource。 */
class ResourcesResponseHandler : ResponseHandler<List<DavResource>> {
    companion object {
        private const val TAG = "ResourcesResponseHandler"
    }

    @Throws(IOException::class)
    override fun handleResponse(response: Response): List<DavResource> {
        val multistatus = MultiStatusResponseHandler().handleResponse(response)
        val davResponses = multistatus.response
        val resources = mutableListOf<DavResource>()
        for (davResponse: ModelResponse in davResponses) {
            try {
                resources.add(DavResource(davResponse))
            } catch (_: URISyntaxException) {
                Log.w(TAG, "Ignore resource with invalid URI ${davResponse.href}")
            }
        }
        return resources
    }
}
