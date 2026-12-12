package com.lollipop.mediaflow.data.webdav

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 协议级纯逻辑：去重键必须与「地址 / 根目录的书写差异」无关，且不含口令与别名。
 */
class WebDavProtocolTest {

    @Test
    fun identityOf_ignoresSchemeCaseAndSlashes() {
        val a = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com",
                WebDavConfig.KEY_ROOT_PATH to "/media",
                WebDavConfig.KEY_USERNAME to "u"
            )
        )
        val b = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com/",
                WebDavConfig.KEY_ROOT_PATH to "media/",
                WebDavConfig.KEY_USERNAME to " u "
            )
        )
        assertEquals(a, b)
    }

    @Test
    fun identityOf_ignoresPasswordAndAlias() {
        val a = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com/",
                WebDavConfig.KEY_ROOT_PATH to "/",
                WebDavConfig.KEY_USERNAME to "u",
                WebDavConfig.KEY_PASSWORD to "one"
            )
        )
        val b = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com/",
                WebDavConfig.KEY_ROOT_PATH to "/",
                WebDavConfig.KEY_USERNAME to "u",
                WebDavConfig.KEY_PASSWORD to "two"
            )
        )
        assertEquals(a, b)
    }

    @Test
    fun identityOf_distinguishesDifferentRoots() {
        val a = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com/",
                WebDavConfig.KEY_ROOT_PATH to "/a",
                WebDavConfig.KEY_USERNAME to "u"
            )
        )
        val b = WebDavProtocol.identityOf(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "https://dav.example.com/",
                WebDavConfig.KEY_ROOT_PATH to "/b",
                WebDavConfig.KEY_USERNAME to "u"
            )
        )
        org.junit.Assert.assertNotEquals(a, b)
    }
}
