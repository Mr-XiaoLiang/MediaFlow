package com.lollipop.webdav.impl

import java.io.IOException
import java.util.Locale

/** Sardine 专用异常，便于提取服务端错误细节。 */
class SardineException : IOException {
    val statusCode: Int
    val responsePhrase: String?

    constructor(msg: String, statusCode: Int, responsePhrase: String?) : super(msg) {
        this.statusCode = statusCode
        this.responsePhrase = responsePhrase
    }

    override val message: String?
        get() = String.format(Locale.US, "%s (%d %s)", super.message, statusCode, responsePhrase)

    companion object {
        private const val serialVersionUID = -3900043433469104564L
    }
}
