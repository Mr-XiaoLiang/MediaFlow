package com.lollipop.webdav.impl

import android.text.TextUtils
import com.lollipop.webdav.DavAce
import com.lollipop.webdav.DavAcl
import com.lollipop.webdav.DavPrincipal
import com.lollipop.webdav.DavQuota
import com.lollipop.webdav.DavResource
import com.lollipop.webdav.Sardine
import com.lollipop.webdav.impl.handler.ExistsResponseHandler
import com.lollipop.webdav.impl.handler.InputStreamResponseHandler
import com.lollipop.webdav.impl.handler.LockResponseHandler
import com.lollipop.webdav.impl.handler.MultiStatusResponseHandler
import com.lollipop.webdav.impl.handler.ResponseHandler
import com.lollipop.webdav.impl.handler.ResourcesResponseHandler
import com.lollipop.webdav.impl.handler.VoidResponseHandler
import com.lollipop.webdav.model.Ace
import com.lollipop.webdav.model.Acl
import com.lollipop.webdav.model.Allprop
import com.lollipop.webdav.model.Exclusive
import com.lollipop.webdav.model.Group
import com.lollipop.webdav.model.Lockinfo
import com.lollipop.webdav.model.Lockscope
import com.lollipop.webdav.model.Locktype
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.Owner
import com.lollipop.webdav.model.PrincipalCollectionSet
import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.model.Propertyupdate
import com.lollipop.webdav.model.Propfind
import com.lollipop.webdav.model.Propstat
import com.lollipop.webdav.model.QuotaAvailableBytes
import com.lollipop.webdav.model.QuotaUsedBytes
import com.lollipop.webdav.model.Remove
import com.lollipop.webdav.model.SearchRequest
import com.lollipop.webdav.model.Set as SetModel
import com.lollipop.webdav.model.Write
import com.lollipop.webdav.report.SardineReport
import com.lollipop.webdav.util.SardineUtil
import org.w3c.dom.Element
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.xml.namespace.QName
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** 基于 OkHttp 的 WebDAV 客户端实现。 */
class OkHttpSardine : Sardine {

    private var client: OkHttpClient

    constructor() {
        this.client = OkHttpClient.Builder().build()
    }

    constructor(client: OkHttpClient) {
        this.client = client
    }

    override fun setCredentials(username: String, password: String, isPreemptive: Boolean) {
        val builder = client.newBuilder()
        if (isPreemptive) {
            builder.addInterceptor(AuthenticationInterceptor(username, password))
        } else {
            builder.authenticator(BasicAuthenticator(username, password))
        }
        this.client = builder.build()
    }

    override fun setCredentials(username: String, password: String) {
        setCredentials(username, password, false)
    }

    /** 抢占式认证：为每个请求直接附加 Authorization 头。 */
    private class AuthenticationInterceptor(
        private val userName: String,
        private val password: String,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request().newBuilder()
                .addHeader("Authorization", Credentials.basic(userName, password, SardineUtil.standardUTF8()))
                .build()
            return chain.proceed(request)
        }
    }

    override fun getResources(url: String): List<DavResource> = list(url)

    override fun list(url: String): List<DavResource> = list(url, 1)

    override fun list(url: String, depth: Int): List<DavResource> = list(url, depth, true)

    override fun list(url: String, depth: Int, props: Set<QName>): List<DavResource> {
        val body = Propfind().apply {
            prop = Prop().also { addCustomProperties(it, props) }
        }
        return propfind(url, depth, body)
    }

    override fun list(url: String, depth: Int, allProp: Boolean): List<DavResource> {
        if (allProp) {
            return propfind(url, depth, Propfind().apply { allprop = Allprop })
        }
        return list(url, depth, emptySet())
    }

    override fun propfind(url: String, depth: Int, props: Set<QName>): List<DavResource> {
        val body = Propfind().apply {
            prop = Prop().also { addCustomProperties(it, props) }
        }
        return propfind(url, depth, body)
    }

    private fun addCustomProperties(prop: Prop, props: Set<QName>) {
        for (entry in props) {
            prop.any.add(SardineUtil.createElement(entry))
        }
    }

    protected fun propfind(url: String, depth: Int, body: Propfind): List<DavResource> {
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", if (depth < 0) "infinity" else depth.toString())
            .method("PROPFIND", requestBody)
            .build()
        return execute(request, ResourcesResponseHandler())
    }

    override fun <T> report(url: String, depth: Int, report: SardineReport<T>): T {
        val requestBody = report.toXml().toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", if (depth < 0) "infinity" else depth.toString())
            .method("REPORT", requestBody)
            .build()
        val multistatus = execute(request, MultiStatusResponseHandler())
        return report.fromMultistatus(multistatus)
    }

    override fun search(url: String, language: String, query: String): List<DavResource> {
        val body = SardineUtil.toXml(SearchRequest(language, query))
        val requestBody = body.toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .method("SEARCH", requestBody)
            .build()
        return execute(request, ResourcesResponseHandler())
    }

    override fun setCustomProps(url: String, set: Map<String, String>, remove: List<String>) {
        patch(url, SardineUtil.toQName(set), SardineUtil.toQName(remove))
    }

    override fun patch(url: String, setProps: Map<QName, String>): List<DavResource> =
        patch(url, setProps, emptyList())

    override fun patch(url: String, setProps: Map<QName, String>, removeProps: List<QName>): List<DavResource> {
        val setPropsElements = mutableListOf<Element>()
        for ((key, value) in setProps) {
            val element = SardineUtil.createElement(key)
            element.textContent = value
            setPropsElements.add(element)
        }
        return patch(url, setPropsElements, removeProps)
    }

    override fun patch(url: String, setProps: List<Element>, removeProps: List<QName>): List<DavResource> {
        val body = Propertyupdate()
        // 设置属性
        val set = SetModel().apply {
            prop = Prop().also { it.any.addAll(setProps) }
        }
        body.removeOrSet.add(set)
        // 删除属性
        val remove = Remove().apply {
            prop = Prop().also { prop ->
                for (entry in removeProps) prop.any.add(SardineUtil.createElement(entry))
            }
        }
        body.removeOrSet.add(remove)

        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .method("PROPPATCH", requestBody)
            .build()
        return execute(request, ResourcesResponseHandler())
    }

    override fun get(url: String): InputStream = get(url, emptyMap())

    override fun get(url: String, headers: Map<String, String>): InputStream {
        val builder = Headers.Builder()
        for ((name, value) in headers) builder.add(name, value)
        return get(url, builder.build())
    }

    fun get(url: String, headers: Headers): InputStream {
        val request = Request.Builder()
            .url(url)
            .get()
            .headers(headers)
            .build()
        return execute(request, InputStreamResponseHandler())
    }

    override fun put(url: String, data: ByteArray) = put(url, data, null)

    override fun put(url: String, data: ByteArray, contentType: String?) {
        val mediaType = contentType?.toMediaType()
        put(url, data.toRequestBody(mediaType))
    }

    override fun put(url: String, localFile: File, contentType: String?) {
        // 不对可重复读取的 FileEntity 使用 ExpectContinue，
        // 部分 Web 服务（如 IIS）在重试后可能返回 400。
        put(url, localFile, contentType, false)
    }

    override fun put(url: String, localFile: File, contentType: String?, expectContinue: Boolean) {
        put(url, localFile, contentType, expectContinue, null)
    }

    override fun put(
        url: String,
        localFile: File,
        contentType: String?,
        expectContinue: Boolean,
        lockToken: String?,
    ) {
        val mediaType = contentType?.toMediaType()
        val requestBody = localFile.asRequestBody(mediaType)
        val headersBuilder = Headers.Builder()
        if (expectContinue) headersBuilder.add("Expect", "100-Continue")
        if (!TextUtils.isEmpty(lockToken)) addLockTokenToHeaders(headersBuilder, url, lockToken!!)
        put(url, requestBody, headersBuilder.build())
    }

    private fun put(url: String, requestBody: RequestBody) =
        put(url, requestBody, Headers.Builder().build())

    private fun put(url: String, requestBody: RequestBody, headers: Headers) {
        val request = Request.Builder()
            .url(url)
            .put(requestBody)
            .headers(headers)
            .build()
        execute(request)
    }

    override fun delete(url: String) {
        val request = Request.Builder().url(url).delete().build()
        execute(request)
    }

    override fun createDirectory(url: String) {
        val request = Request.Builder().url(url).method("MKCOL", null).build()
        execute(request)
    }

    override fun move(sourceUrl: String, destinationUrl: String) = move(sourceUrl, destinationUrl, true)

    override fun move(sourceUrl: String, destinationUrl: String, overwrite: Boolean) =
        move(sourceUrl, destinationUrl, overwrite, null)

    override fun move(sourceUrl: String, destinationUrl: String, overwrite: Boolean, lockToken: String?) {
        val headersBuilder = Headers.Builder()
            .add("DESTINATION", destinationUrl)
            .add("OVERWRITE", if (overwrite) "T" else "F")
        if (lockToken != null) addLockTokenToHeaders(headersBuilder, destinationUrl, lockToken)
        val request = Request.Builder()
            .url(sourceUrl)
            .method("MOVE", null)
            .headers(headersBuilder.build())
            .build()
        execute(request)
    }

    private fun addLockTokenToHeaders(headersBuilder: Headers.Builder, destinationUrl: String, lockToken: String) {
        headersBuilder.add("If", "<$destinationUrl> (<$lockToken>)")
    }

    override fun copy(sourceUrl: String, destinationUrl: String) = copy(sourceUrl, destinationUrl, true)

    override fun copy(sourceUrl: String, destinationUrl: String, overwrite: Boolean) {
        val request = Request.Builder()
            .url(sourceUrl)
            .method("COPY", null)
            .header("DESTINATION", URI.create(destinationUrl).toASCIIString())
            .header("OVERWRITE", if (overwrite) "T" else "F")
            .build()
        execute(request)
    }

    override fun exists(url: String): Boolean {
        val request = Request.Builder().url(url).method("HEAD", null).build()
        return execute(request, ExistsResponseHandler())
    }

    override fun lock(url: String): String = lock(url, 0)

    override fun lock(url: String, timeout: Int): String {
        val body = Lockinfo().apply {
            lockscope = Lockscope().apply { exclusive = Exclusive }
            locktype = Locktype().apply { write = Write }
        }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val builder = Request.Builder().url(url).method("LOCK", requestBody)
        if (timeout > 0) builder.header("Timeout", "Second-$timeout")
        return execute(builder.build(), LockResponseHandler())
    }

    override fun refreshLock(url: String, token: String, file: String): String {
        val request = Request.Builder()
            .url(url)
            .method("LOCK", null)
            .header("If", "<$file> (<$token>)")
            .build()
        return execute(request, LockResponseHandler())
    }

    override fun unlock(url: String, token: String) {
        val request = Request.Builder()
            .url(url)
            .method("UNLOCK", null)
            .header("Lock-Token", "<$token>")
            .build()
        execute(request, VoidResponseHandler())
    }

    override fun getAcl(url: String): DavAcl? {
        val body = Propfind().apply {
            prop = Prop().apply {
                owner = Owner()
                group = Group()
                acl = Acl()
            }
        }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", "0")
            .method("PROPFIND", requestBody)
            .build()
        val multistatus = execute(request, MultiStatusResponseHandler())
        val responses = multistatus.response
        return if (responses.isEmpty()) null else DavAcl(responses[0])
    }

    override fun getQuota(url: String): DavQuota? {
        val body = Propfind().apply {
            prop = Prop().apply {
                quotaAvailableBytes = QuotaAvailableBytes()
                quotaUsedBytes = QuotaUsedBytes()
            }
        }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", "0")
            .method("PROPFIND", requestBody)
            .build()
        val multistatus = execute(request, MultiStatusResponseHandler())
        val responses = multistatus.response
        return if (responses.isEmpty()) null else DavQuota(responses[0])
    }

    override fun setAcl(url: String, aces: List<DavAce>) {
        val body = Acl().apply { this.ace = mutableListOf() }
        for (davAce in aces) {
            // protected 与 inherited 的 ACE 不参与 ACL 请求
            if (davAce.inherited != null || davAce.isProtected) continue
            body.ace!!.add(davAce.toModel())
        }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder().url(url).method("ACL", requestBody).build()
        execute(request, VoidResponseHandler())
    }

    override fun getPrincipals(url: String): List<DavPrincipal>? {
        val body = Propfind().apply { prop = Prop() }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", "1")
            .method("PROPFIND", requestBody)
            .build()
        val multistatus = execute(request, MultiStatusResponseHandler())
        val responses = multistatus.response
        if (responses.isEmpty()) return null
        val collections = mutableListOf<DavPrincipal>()
        for (r in responses) {
            for (propstat: Propstat in r.propstat) {
                val resourcetype = propstat.prop?.resourcetype
                val href = r.href
                if (resourcetype?.principal != null && href != null) {
                    collections.add(
                        DavPrincipal(DavPrincipal.PrincipalType.HREF, href, propstat.prop?.displayname),
                    )
                }
            }
        }
        return collections
    }

    override fun getPrincipalCollectionSet(url: String): List<String>? {
        val body = Propfind().apply {
            prop = Prop().apply { principalCollectionSet = PrincipalCollectionSet() }
        }
        val requestBody = SardineUtil.toXml(body).toRequestBody(TEXT_XML)
        val request = Request.Builder()
            .url(url)
            .header("Depth", "0")
            .method("PROPFIND", requestBody)
            .build()
        val multistatus = execute(request, MultiStatusResponseHandler())
        val responses = multistatus.response
        if (responses.isEmpty()) return null
        val collections = mutableListOf<String>()
        for (r: com.lollipop.webdav.model.Response in responses) {
            for (propstat in r.propstat) {
                val href = propstat.prop?.principalCollectionSet?.href
                if (href != null) collections.add(href)
            }
        }
        return collections
    }

    // OkHttp 默认发送 Accept-Encoding: gzip 并透明解压，无需额外开关。
    override fun enableCompression() = Unit

    // OkHttp 无法关闭透明 gzip，保持默认行为即可。
    override fun disableCompression() = Unit

    /** 忽略 Cookies：以空 CookieJar 重建客户端。 */
    override fun ignoreCookies() {
        client = client.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
    }

    private fun execute(request: Request) {
        execute(request, VoidResponseHandler())
    }

    private fun <T> execute(request: Request, responseHandler: ResponseHandler<T>): T {
        val response = client.newCall(request).execute()
        // 一次性处理器读完即关闭，释放连接；流式处理器把 body 交给调用方，不能在此关闭。
        return if (responseHandler.closesResponse) {
            response.use { responseHandler.handleResponse(it) }
        } else {
            responseHandler.handleResponse(response)
        }
    }

    companion object {
        private val TEXT_XML = "text/xml".toMediaType()
    }
}
