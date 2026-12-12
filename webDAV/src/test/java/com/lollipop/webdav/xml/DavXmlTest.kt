package com.lollipop.webdav.xml

import com.lollipop.webdav.DavResource
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.Privilege
import com.lollipop.webdav.model.Propfind
import com.lollipop.webdav.model.Allprop
import com.lollipop.webdav.util.SardineUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

/** DavXml 编解码行为测试。 */
class DavXmlTest {

    private fun stream(xml: String) = ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8))

    /** 典型的 PROPFIND 响应：标准属性 + 自定义属性 + 目录资源。 */
    private val propfindResponse = """<?xml version="1.0" encoding="utf-8"?>
<D:multistatus xmlns:D="DAV:" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns">
  <D:response>
    <D:href>/remote.php/dav/files/user/Movies/</D:href>
    <D:propstat>
      <D:prop>
        <D:displayname>Movies</D:displayname>
        <D:getcontenttype>httpd/unix-directory</D:getcontenttype>
        <D:getetag>&quot;abc123&quot;</D:getetag>
        <D:getlastmodified>Mon, 11 Dec 2023 10:00:00 GMT</D:getlastmodified>
        <D:resourcetype><D:collection/></D:resourcetype>
        <oc:fileid>42</oc:fileid>
        <nc:is-versioned>true</nc:is-versioned>
      </D:prop>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
</D:multistatus>"""

    @Test
    fun parsePropfind_standardProperties() {
        val multistatus = DavXml.parse(Multistatus::class.java, stream(propfindResponse))
        assertEquals(1, multistatus.response.size)
        val response = multistatus.response[0]
        assertEquals("/remote.php/dav/files/user/Movies/", response.href)
        assertEquals("HTTP/1.1 200 OK", response.propstat[0].status)

        val prop = response.propstat[0].prop!!
        assertEquals("Movies", prop.displayname)
        assertEquals("httpd/unix-directory", prop.getcontenttype)
        assertEquals("\"abc123\"", prop.getetag)
        assertNotNull(prop.getlastmodified)
        assertNotNull(prop.resourcetype)
        assertNotNull(prop.resourcetype!!.collection)
    }

    @Test
    fun parsePropfind_customPropertiesPreserved() {
        val multistatus = DavXml.parse(Multistatus::class.java, stream(propfindResponse))
        val prop = multistatus.response[0].propstat[0].prop!!
        assertEquals(2, prop.any.size)
        val qnames = prop.any.associate { it.localName to it.textContent }
        assertEquals("42", qnames["fileid"])
        assertEquals("true", qnames["is-versioned"])
        // 自定义属性必须保留命名空间 URI，DavResource.getCustomPropsNS 依赖此信息
        val fileid = prop.any.first { it.localName == "fileid" }
        assertEquals("http://owncloud.org/ns", fileid.namespaceURI)
    }

    @Test
    fun parsePropfind_davElementsNotMistakenForCustomProps() {
        val multistatus = DavXml.parse(Multistatus::class.java, stream(propfindResponse))
        val prop = multistatus.response[0].propstat[0].prop!!
        // DAV 标准元素（displayname、resourcetype 等）不能被收进 any
        assertTrue(prop.any.all { it.localName != "displayname" && it.localName != "resourcetype" })
    }

    @Test
    fun davResource_extractsProperties() {
        val multistatus = DavXml.parse(Multistatus::class.java, stream(propfindResponse))
        val resource = DavResource(multistatus.response[0])
        assertEquals("Movies", resource.getDisplayName())
        assertEquals("\"abc123\"", resource.getEtag())
        assertTrue(resource.isDirectory())
        assertNotNull(resource.getModified())
        val custom = resource.getCustomProps()
        assertEquals("42", custom["fileid"])
        assertEquals("true", custom["is-versioned"])
        assertTrue(resource.getResourceTypes().any { it.localPart == "collection" })
    }

    @Test
    fun toXml_propfindAllprop_matchesExpectedFormat() {
        val body = Propfind().apply { allprop = Allprop }
        val xml = SardineUtil.toXml(body)
        assertTrue(xml.contains("<?xml version=\"1.0\" encoding=\"utf-8\"?>"))
        assertTrue(xml.contains("<D:propfind xmlns:D=\"DAV:\">"))
        assertTrue(xml.contains("<D:allprop/>"))
    }

    @Test
    fun toXml_customPropertyUsesOwnNamespace() {
        val body = Propfind().apply {
            prop = com.lollipop.webdav.model.Prop().also { prop ->
                val element = SardineUtil.createElement(SardineUtil.createQNameWithCustomNamespace("color"))
                element.textContent = "blue"
                prop.any.add(element)
            }
        }
        val xml = SardineUtil.toXml(body)
        assertTrue(xml.contains("<s:color xmlns:s=\"SAR:\">blue</s:color>"))
    }

    @Test
    fun parsePrivilege_polymorphicEntries() {
        val xml = """<?xml version="1.0"?>
<D:privilege xmlns:D="DAV:">
  <D:read/><D:write/><D:write-properties/>
</D:privilege>"""
        val privilege = DavXml.parse(Privilege::class.java, stream(xml))
        assertEquals(3, privilege.content.size)
        assertEquals("read", privilege.content[0].javaClass.simpleName.lowercase()
            .replaceFirstChar { it.uppercase() }.lowercase())
        // 按具体类型断言
        assertTrue(privilege.content[0] is com.lollipop.webdav.model.Read)
        assertTrue(privilege.content[1] is com.lollipop.webdav.model.Write)
        assertTrue(privilege.content[2] is com.lollipop.webdav.model.WriteProperties)
    }

    @Test
    fun xxe_disabledDoctypeRejected() {
        val malicious = """<?xml version="1.0"?>
<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
<D:multistatus xmlns:D="DAV:"><D:response><D:href>&xxe;</D:href></D:response></D:multistatus>"""
        try {
            DavXml.parse(Multistatus::class.java, stream(malicious))
            assertFalse("含 DOCTYPE 的 XML 必须被拒绝", true)
        } catch (_: Exception) {
            // 预期抛出异常
            assertTrue(true)
        }
    }

    @Test
    fun parseQuota_inlineTextCompatible() {
        // 部分服务端把配额写成带内联文本的元素（而非 <content> 子元素）
        val xml = """<?xml version="1.0"?>
<D:multistatus xmlns:D="DAV:">
  <D:response>
    <D:href>/dav/files/user/</D:href>
    <D:propstat>
      <D:prop>
        <D:quota-available-bytes>1000</D:quota-available-bytes>
        <D:quota-used-bytes>250</D:quota-used-bytes>
      </D:prop>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
</D:multistatus>"""
        val multistatus = DavXml.parse(Multistatus::class.java, stream(xml))
        val quota = com.lollipop.webdav.DavQuota(multistatus.response[0])
        assertEquals(1000L, quota.quotaAvailableBytes)
        assertEquals(250L, quota.quotaUsedBytes)
    }

}
