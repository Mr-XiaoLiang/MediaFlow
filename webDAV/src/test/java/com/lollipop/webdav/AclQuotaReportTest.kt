package com.lollipop.webdav

import com.lollipop.webdav.impl.handler.InputStreamResponseHandler
import com.lollipop.webdav.impl.handler.MultiStatusResponseHandler
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.model.QuotaAvailableBytes
import com.lollipop.webdav.model.Read
import com.lollipop.webdav.model.SearchRequest
import com.lollipop.webdav.model.Write
import com.lollipop.webdav.report.SyncCollectionReport
import com.lollipop.webdav.util.SardineUtil
import com.lollipop.webdav.xml.DavXml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

/** ACL、配额、同步报告、SearchRequest 及响应关闭契约的测试。 */
class AclQuotaReportTest {

    private fun stream(xml: String) = ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8))

    private fun multistatus(body: String) =
        """<?xml version="1.0"?><D:multistatus xmlns:D="DAV:">$body</D:multistatus>"""

    @Test
    fun currentUserPrivilegeSet_parsesSingularPrivilege() {
        val xml = """<?xml version="1.0"?>
<D:prop xmlns:D="DAV:">
  <D:current-user-privilege-set>
    <D:privilege><D:read/></D:privilege>
    <D:privilege><D:write/></D:privilege>
  </D:current-user-privilege-set>
</D:prop>"""
        val prop = DavXml.parse(Prop::class.java, stream(xml))
        assertNotNull(prop.currentUserPrivilegeSet)
        assertEquals(2, prop.currentUserPrivilegeSet!!.privileges.size)
        assertTrue(prop.currentUserPrivilegeSet!!.privileges[0].content[0] is Read)
        assertTrue(prop.currentUserPrivilegeSet!!.privileges[1].content[0] is Write)
    }

    @Test
    fun acl_parsesGrantedAndDenied() {
        val body = """
            <D:response>
              <D:href>/dav/file</D:href>
              <D:propstat>
                <D:prop>
                  <D:acl>
                    <D:ace>
                      <D:principal><D:all/></D:principal>
                      <D:grant><D:privilege><D:read/><D:write/></D:privilege></D:grant>
                      <D:deny><D:privilege><D:write-content/></D:privilege></D:deny>
                    </D:ace>
                  </D:acl>
                </D:prop>
                <D:status>HTTP/1.1 200 OK</D:status>
              </D:propstat>
            </D:response>
        """
        val ms = DavXml.parse(Multistatus::class.java, stream(multistatus(body)))
        val acl = DavAcl(ms.response[0])
        assertNotNull(acl.aces)
        assertEquals(1, acl.aces!!.size)
        assertEquals(listOf("read", "write"), acl.aces!![0].granted)
        assertEquals(listOf("write-content"), acl.aces!![0].denied)
    }

    @Test
    fun davQuota_parsesInlineValues() {
        val body = """
            <D:response>
              <D:href>/dav/</D:href>
              <D:propstat>
                <D:prop>
                  <D:quota-available-bytes>1000</D:quota-available-bytes>
                  <D:quota-used-bytes>250</D:quota-used-bytes>
                </D:prop>
                <D:status>HTTP/1.1 200 OK</D:status>
              </D:propstat>
            </D:response>
        """
        val ms = DavXml.parse(Multistatus::class.java, stream(multistatus(body)))
        val quota = DavQuota(ms.response[0])
        assertEquals(1000L, quota.quotaAvailableBytes)
        assertEquals(250L, quota.quotaUsedBytes)
    }

    @Test
    fun quotaWrite_usesInlineText() {
        val prop = Prop().apply {
            quotaAvailableBytes = QuotaAvailableBytes().apply { content.add("100") }
        }
        val xml = SardineUtil.toXml(prop)
        assertTrue(xml, xml.contains("<D:quota-available-bytes>100</D:quota-available-bytes>"))
    }

    @Test
    fun syncCollectionReport_writesStandardRootAndParses() {
        val report = SyncCollectionReport(
            null,
            SyncCollectionReport.SyncLevel.LEVEL_1,
            setOf(SardineUtil.createQNameWithDefaultNamespace("getetag")),
            null,
        )
        val xml = report.toXml()
        assertTrue(xml, xml.contains("<D:sync-collection"))
        assertTrue(xml, xml.contains("<D:sync-level>1</D:sync-level>"))

        val body = """
            <D:response><D:href>/dav/file</D:href></D:response>
        """.trimIndent()
        val ms = DavXml.parse(
            Multistatus::class.java,
            stream("""<?xml version="1.0"?><D:multistatus xmlns:D="DAV:"><D:sync-token>tok-1</D:sync-token>$body</D:multistatus>"""),
        )
        val result = report.fromMultistatus(ms)
        assertEquals(1, result.getResources().size)
        assertEquals("tok-1", result.getSyncToken())
    }

    @Test
    fun searchRequest_usesStandardRootElement() {
        val xml = SardineUtil.toXml(SearchRequest("basic", "query"))
        assertTrue(xml, xml.contains("<D:searchrequest"))
    }

    @Test
    fun responseHandler_closeContract() {
        // 流式处理器把 body 交给调用方，不能由 execute 关闭
        assertFalse(InputStreamResponseHandler().closesResponse)
        // 一次性处理器读完即关闭
        assertTrue(MultiStatusResponseHandler().closesResponse)
    }
}
