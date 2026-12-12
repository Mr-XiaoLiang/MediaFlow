package com.lollipop.mediaflow.data.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebDavConfigTest {

    @Test
    fun normalizeBaseUrl_completesSchemeAndTrailingSlash() {
        assertEquals("https://a.example.com/", WebDavConfig.normalizeBaseUrl("a.example.com"))
        assertEquals("http://a.example.com/dav/", WebDavConfig.normalizeBaseUrl("http://a.example.com/dav"))
        assertEquals("https://a.example.com/dav/", WebDavConfig.normalizeBaseUrl("https://a.example.com/dav/"))
    }

    @Test
    fun normalizeBaseUrl_rejectsOtherSchemesAndEmpty() {
        assertEquals("", WebDavConfig.normalizeBaseUrl(""))
        assertEquals("", WebDavConfig.normalizeBaseUrl("ftp://a.example.com"))
        assertEquals("", WebDavConfig.normalizeBaseUrl("not a url"))
    }

    @Test
    fun normalizeRootPath_addsSlashes() {
        assertEquals("/", WebDavConfig.normalizeRootPath(""))
        assertEquals("/media/", WebDavConfig.normalizeRootPath("media"))
        assertEquals("/media/", WebDavConfig.normalizeRootPath("/media/"))
    }

    @Test
    fun from_normalizesValues() {
        val config = WebDavConfig.from(
            mapOf(
                WebDavConfig.KEY_BASE_URL to "a.example.com/dav",
                WebDavConfig.KEY_USERNAME to " u ",
                WebDavConfig.KEY_PASSWORD to "p",
                WebDavConfig.KEY_ROOT_PATH to "media"
            )
        )
        assertEquals("https://a.example.com/dav/", config.baseUrl)
        assertEquals("u", config.username)
        assertEquals("p", config.password)
        assertEquals("/media/", config.rootPath)
    }

    @Test
    fun urlOf_joinsBaseAndPath() {
        val config = WebDavConfig(
            baseUrl = "https://a.example.com/dav/",
            username = "",
            password = "",
            rootPath = "/"
        )
        assertEquals("https://a.example.com/dav/media/a.mp4", config.urlOf("/media/a.mp4"))
        assertEquals("https://a.example.com/dav/media/", config.folderUrl("/media"))
        assertEquals("https://a.example.com/dav/media/", config.folderUrl("/media/"))
    }

    @Test
    fun authHeader_isNullForAnonymous() {
        val config = WebDavConfig(
            baseUrl = "https://a.example.com/",
            username = "",
            password = "",
            rootPath = "/"
        )
        assertNull(config.authHeader)
    }

    @Test
    fun parseDuration_supportsIsoAndNumeric() {
        assertEquals(3_723_000L, WebDavEntryFactory.parseDuration("PT1H2M3S"))
        assertEquals(45_000L, WebDavEntryFactory.parseDuration("PT45S"))
        assertEquals(90_000L, WebDavEntryFactory.parseDuration("90"))
        assertEquals(90_000L, WebDavEntryFactory.parseDuration("90000"))
        assertEquals(1_500L, WebDavEntryFactory.parseDuration("1.5"))
        assertNull(WebDavEntryFactory.parseDuration(""))
        assertNull(WebDavEntryFactory.parseDuration("abc"))
        assertNull(WebDavEntryFactory.parseDuration("0"))
    }
}
