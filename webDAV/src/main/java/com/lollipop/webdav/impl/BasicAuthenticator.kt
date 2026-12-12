package com.lollipop.webdav.impl

import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** 服务端返回 401 时补充 Basic 认证头。 */
class BasicAuthenticator(
    private val userName: String,
    private val password: String,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header("Authorization") != null) {
            return null // 已尝试过认证则放弃
        }
        val credential = Credentials.basic(userName, password)
        return response.request.newBuilder()
            .header("Authorization", credential)
            .build()
    }
}
