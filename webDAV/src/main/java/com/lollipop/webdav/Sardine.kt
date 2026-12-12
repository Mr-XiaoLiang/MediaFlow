package com.lollipop.webdav

import com.lollipop.webdav.report.SardineReport
import org.w3c.dom.Element
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.xml.namespace.QName

/** WebDAV 客户端操作的主接口。 */
interface Sardine {

    /** 为所有请求设置认证信息。 */
    fun setCredentials(username: String, password: String, isPreemptive: Boolean)

    /** 设置认证信息（非抢占式）。 */
    fun setCredentials(username: String, password: String)

    /** 获取目录列举。 */
    @Deprecated("使用 list(String) 代替", ReplaceWith("list(url)"))
    @Throws(IOException::class)
    fun getResources(url: String): List<DavResource>

    @Throws(IOException::class)
    fun list(url: String): List<DavResource>

    @Throws(IOException::class)
    fun list(url: String, depth: Int): List<DavResource>

    @Throws(IOException::class)
    fun list(url: String, depth: Int, props: Set<QName>): List<DavResource>

    @Throws(IOException::class)
    fun list(url: String, depth: Int, allProp: Boolean): List<DavResource>

    @Throws(IOException::class)
    fun propfind(url: String, depth: Int, props: Set<QName>): List<DavResource>

    @Throws(IOException::class)
    fun <T> report(url: String, depth: Int, report: SardineReport<T>): T

    @Throws(IOException::class)
    fun search(url: String, language: String, query: String): List<DavResource>

    @Deprecated("使用 patch(String, Map, List) 代替")
    @Throws(IOException::class)
    fun setCustomProps(url: String, addProps: Map<String, String>, removeProps: List<String>)

    @Throws(IOException::class)
    fun patch(url: String, addProps: Map<QName, String>): List<DavResource>

    @Throws(IOException::class)
    fun patch(url: String, addProps: Map<QName, String>, removeProps: List<QName>): List<DavResource>

    @Throws(IOException::class)
    fun patch(url: String, addProps: List<Element>, removeProps: List<QName>): List<DavResource>

    @Throws(IOException::class)
    fun get(url: String): InputStream

    @Throws(IOException::class)
    fun get(url: String, headers: Map<String, String>): InputStream

    @Throws(IOException::class)
    fun put(url: String, data: ByteArray)

    @Throws(IOException::class)
    fun put(url: String, data: ByteArray, contentType: String?)

    @Throws(IOException::class)
    fun put(url: String, localFile: File, contentType: String?)

    @Throws(IOException::class)
    fun put(url: String, localFile: File, contentType: String?, expectContinue: Boolean)

    @Throws(IOException::class)
    fun put(url: String, localFile: File, contentType: String?, expectContinue: Boolean, lockToken: String?)

    @Throws(IOException::class)
    fun delete(url: String)

    @Throws(IOException::class)
    fun createDirectory(url: String)

    @Throws(IOException::class)
    fun move(sourceUrl: String, destinationUrl: String)

    @Throws(IOException::class)
    fun move(sourceUrl: String, destinationUrl: String, overwrite: Boolean)

    @Throws(IOException::class)
    fun move(sourceUrl: String, destinationUrl: String, overwrite: Boolean, lockToken: String?)

    @Throws(IOException::class)
    fun copy(sourceUrl: String, destinationUrl: String)

    @Throws(IOException::class)
    fun copy(sourceUrl: String, destinationUrl: String, overwrite: Boolean)

    @Throws(IOException::class)
    fun exists(url: String): Boolean

    @Throws(IOException::class)
    fun lock(url: String): String

    @Throws(IOException::class)
    fun lock(url: String, timeout: Int): String

    @Throws(IOException::class)
    fun refreshLock(url: String, token: String, file: String): String

    @Throws(IOException::class)
    fun unlock(url: String, token: String)

    @Throws(IOException::class)
    fun getAcl(url: String): DavAcl?

    @Throws(IOException::class)
    fun getQuota(url: String): DavQuota?

    @Throws(IOException::class)
    fun setAcl(url: String, aces: List<DavAce>)

    @Throws(IOException::class)
    fun getPrincipals(url: String): List<DavPrincipal>?

    @Throws(IOException::class)
    fun getPrincipalCollectionSet(url: String): List<String>?

    fun enableCompression()
    fun disableCompression()
    fun ignoreCookies()
}
