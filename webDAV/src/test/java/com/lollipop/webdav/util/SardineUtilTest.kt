package com.lollipop.webdav.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SardineUtil 工具方法测试。 */
class SardineUtilTest {

    @Test
    fun parseDate_iso8601() {
        val date = SardineUtil.parseDate("2023-12-11T10:00:00Z")
        assertNotNull(date)
        assertEquals(2023, date!!.year + 1900)
    }

    @Test
    fun parseDate_rfc1123() {
        val date = SardineUtil.parseDate("Mon, 11 Dec 2023 10:00:00 GMT")
        assertNotNull(date)
    }

    @Test
    fun parseDate_null() {
        assertNull(SardineUtil.parseDate(null))
    }

    @Test
    fun parseDate_invalid() {
        assertNull(SardineUtil.parseDate("not a date"))
    }

    @Test
    fun qname_customNamespace() {
        val qname = SardineUtil.createQNameWithCustomNamespace("color")
        assertEquals("SAR:", qname.namespaceURI)
        assertEquals("color", qname.localPart)
        assertEquals("s", qname.prefix)
    }

    private fun assertNotNull(value: Any?) {
        org.junit.Assert.assertNotNull(value)
    }
}
