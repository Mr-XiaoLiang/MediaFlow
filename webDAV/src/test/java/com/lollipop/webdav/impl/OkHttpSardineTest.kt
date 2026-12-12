package com.lollipop.webdav.impl

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import javax.xml.namespace.QName

/** OkHttpSardine 请求构造测试：用拦截器捕获 Request，验证 WebDAV 方法与头。 */
class OkHttpSardineTest {

    /** 捕获请求后返回一个虚拟的空 207 响应，避免真实网络访问。 */
    private class CapturingInterceptor(
        private val onRequest: (Request) -> Unit,
        private val responseXml: String = "",
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            onRequest(chain.request())
            return Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(207)
                .message("Multi-Status")
                .body(responseXml.toResponseBody())
                .build()
        }
    }

    private fun sardine(capture: (Request) -> Unit, xml: String = ""): OkHttpSardine {
        val client = OkHttpClient.Builder()
            .addInterceptor(CapturingInterceptor(capture, xml))
            .build()
        return OkHttpSardine(client)
    }

    @Test
    fun list_usesPropfindWithDepthHeader() {
        var request: Request? = null
        val sardine = sardine({ request = it }, EMPTY_MULTISTATUS)
        sardine.list("http://example.com/dav/", 1)
        val req = request!!
        assertEquals("PROPFIND", req.method)
        assertEquals("1", req.header("Depth"))
        assertEquals("/dav/", req.url.encodedPath)
        val body = req.body!!
        val buffer = okio.Buffer()
        body.writeTo(buffer)
        val bodyText = buffer.readUtf8()
        assertTrue(bodyText.contains("<D:propfind"))
        assertTrue(bodyText.contains("<D:allprop/>"))
    }

    @Test
    fun createDirectory_usesMkcol() {
        var request: Request? = null
        val sardine = sardine({ request = it })
        sardine.createDirectory("http://example.com/dav/newdir/")
        assertEquals("MKCOL", request!!.method)
    }

    @Test
    fun delete_usesDelete() {
        var request: Request? = null
        val sardine = sardine({ request = it })
        sardine.delete("http://example.com/dav/file.txt")
        assertEquals("DELETE", request!!.method)
    }

    @Test
    fun move_setsDestinationAndOverwriteHeaders() {
        var request: Request? = null
        val sardine = sardine({ request = it })
        sardine.move("http://example.com/dav/a", "http://example.com/dav/b", false)
        val req = request!!
        assertEquals("MOVE", req.method)
        assertEquals("http://example.com/dav/b", req.header("DESTINATION"))
        assertEquals("F", req.header("OVERWRITE"))
    }

    @Test
    fun copy_setsDestinationAndOverwriteHeaders() {
        var request: Request? = null
        val sardine = sardine({ request = it })
        sardine.copy("http://example.com/dav/a", "http://example.com/dav/b", true)
        val req = request!!
        assertEquals("COPY", req.method)
        assertEquals("http://example.com/dav/b", req.header("DESTINATION"))
        assertEquals("T", req.header("OVERWRITE"))
    }

    @Test
    fun exists_usesHead() {
        var request: Request? = null
        // 让拦截器返回 200，使 ExistsResponseHandler 返回 true
        val client = OkHttpClient.Builder().addInterceptor(object : Interceptor {
            override fun intercept(chain: Interceptor.Chain): Response {
                request = chain.request()
                return Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .build()
            }
        }).build()
        val exists = OkHttpSardine(client).exists("http://example.com/dav/file")
        assertTrue(exists)
        assertEquals("HEAD", request!!.method)
    }

    @Test
    fun patch_customPropertySerialization() {
        var request: Request? = null
        val sardine = sardine({ request = it }, EMPTY_MULTISTATUS)
        sardine.patch(
            "http://example.com/dav/file",
            mapOf(SardineUtilTestHelper.customQName() to "blue"),
        )
        val req = request!!
        assertEquals("PROPPATCH", req.method)
        val buffer = okio.Buffer()
        req.body!!.writeTo(buffer)
        val bodyText = buffer.readUtf8()
        assertTrue(bodyText.contains("<D:propertyupdate"))
        assertTrue(bodyText.contains("<s:color"))
        assertTrue(bodyText.contains("blue"))
    }

    companion object {
        const val EMPTY_MULTISTATUS = """<?xml version="1.0"?>
<D:multistatus xmlns:D="DAV:"></D:multistatus>"""

        object SardineUtilTestHelper {
            fun customQName(): QName = com.lollipop.webdav.util.SardineUtil
                .createQNameWithCustomNamespace("color")
        }
    }
}
