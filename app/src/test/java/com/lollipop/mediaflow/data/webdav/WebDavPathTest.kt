package com.lollipop.mediaflow.data.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavPathTest {

    @Test
    fun normalizeRoot_addsLeadingAndTrailingSlash() {
        assertEquals("/", WebDavPath.normalizeRoot(""))
        assertEquals("/", WebDavPath.normalizeRoot("   "))
        assertEquals("/media/", WebDavPath.normalizeRoot("media"))
        assertEquals("/media/", WebDavPath.normalizeRoot("/media"))
        assertEquals("/media/", WebDavPath.normalizeRoot("media/"))
    }

    @Test
    fun normalizeId_trimsTrailingSlashButKeepsRoot() {
        assertEquals("/", WebDavPath.normalizeId("/"))
        assertEquals("/", WebDavPath.normalizeId(""))
        assertEquals("/media", WebDavPath.normalizeId("/media/"))
        assertEquals("/media", WebDavPath.normalizeId("media"))
        assertEquals("/a/b", WebDavPath.normalizeId("/a/b///"))
    }

    @Test
    fun parent_returnsNullAtRoot() {
        assertNull(WebDavPath.parent("/"))
        assertEquals("/", WebDavPath.parent("/a"))
        assertEquals("/a", WebDavPath.parent("/a/b"))
        assertEquals("/a", WebDavPath.parent("/a/b/"))
    }

    @Test
    fun nameOf_returnsLastSegment() {
        assertEquals("/", WebDavPath.nameOf("/"))
        assertEquals("b", WebDavPath.nameOf("/a/b"))
        assertEquals("a", WebDavPath.nameOf("/a/"))
    }

    @Test
    fun nameOf_decodesPercentEncodedSegment() {
        assertEquals("相片", WebDavPath.nameOf("/%E7%9B%B8%E7%89%87"))
        assertEquals("相片", WebDavPath.nameOf("/a/%E7%9B%B8%E7%89%87/"))
        assertEquals("a b", WebDavPath.nameOf("/a%20b"))
    }

    @Test
    fun nameOf_keepsLiteralPlusAndInvalidSequences() {
        // 路径里的 `+` 是字面量，不能按 URLDecoder 的规则变成空格。
        assertEquals("a+b", WebDavPath.nameOf("/a+b"))
        assertEquals("100%", WebDavPath.nameOf("/100%"))
        assertEquals("%ZZ", WebDavPath.nameOf("/%ZZ"))
    }

    @Test
    fun ancestors_stopsAtBoundary() {
        assertEquals(
            listOf("/media/2024/01", "/media/2024", "/media"),
            WebDavPath.ancestors("/media/2024/01", "/media")
        )
        assertEquals(listOf("/media"), WebDavPath.ancestors("/media", "/media"))
    }

    @Test
    fun ancestors_terminatesWhenPathIsOutsideBoundary() {
        assertEquals(
            listOf("/other/2024", "/other", "/"),
            WebDavPath.ancestors("/other/2024", "/media")
        )
    }

    @Test
    fun isUnder_matchesWholeSegments() {
        assertTrue(WebDavPath.isUnder("/a/b", "/"))
        assertTrue(WebDavPath.isUnder("/a/b", "/a"))
        assertTrue(WebDavPath.isUnder("/a", "/a"))
        assertFalse(WebDavPath.isUnder("/ab", "/a"))
        assertFalse(WebDavPath.isUnder("/a", "/a/b"))
    }
}
