package com.lollipop.webdav

import com.lollipop.webdav.model.Lockdiscovery
import com.lollipop.webdav.model.Propstat
import com.lollipop.webdav.model.Resourcetype
import com.lollipop.webdav.model.Response
import com.lollipop.webdav.model.Supportedlock
import com.lollipop.webdav.util.SardineUtil
import org.w3c.dom.Element
import java.net.URI
import java.net.URISyntaxException
import android.util.Log
import java.util.Date
import java.util.HashMap
import javax.xml.namespace.QName

/** 远程服务器上的资源，可能是目录或文件。 */
class DavResource {
    companion object {
        private const val TAG = "DavResource"

        private val STATUS_SPACES = Regex("\\s+")

        const val DEFAULT_CONTENT_TYPE = "application/octet-stream"
        const val DEFAULT_CONTENT_LENGTH = -1L
        const val HTTPD_UNIX_DIRECTORY_CONTENT_TYPE = "httpd/unix-directory"
        const val DEFAULT_STATUS_CODE = 200

        private const val SEPARATOR = "/"

        /** 从 "HTTP/1.1 200 OK" 形式的状态行中解析状态码；失败返回 -1。 */
        private fun statusCodeOf(status: String): Int {
            val parts = status.trim().split(STATUS_SPACES, limit = 3)
            if (parts.size >= 2) {
                return parts[1].toIntOrNull() ?: -1
            }
            return -1
        }
    }

    private class DavProperties {
        val creation: Date?
        val modified: Date?
        val contentType: String?
        val contentLength: Long
        val etag: String?
        val displayName: String?
        val resourceTypes: List<QName>
        val contentLanguage: String?
        val customProps: Map<QName, String>?
        val lockDiscovery: Lockdiscovery?
        val supportedLock: Supportedlock?

        constructor(
            creation: Date?, modified: Date?, contentType: String?, contentLength: Long?,
            etag: String?, displayName: String?, resourceTypes: List<QName>?,
            contentLanguage: String?, customProps: Map<QName, String>?,
        ) {
            this.creation = creation
            this.modified = modified
            this.contentType = contentType
            this.contentLength = contentLength ?: DEFAULT_CONTENT_LENGTH
            this.etag = etag
            this.displayName = displayName
            this.resourceTypes = resourceTypes ?: emptyList()
            this.contentLanguage = contentLanguage
            this.customProps = customProps
            this.lockDiscovery = null
            this.supportedLock = null
        }

        constructor(response: Response) {
            this.creation = SardineUtil.parseDate(getCreationDate(response))
            this.modified = SardineUtil.parseDate(getModifiedDate(response))
            this.contentType = getContentType(response)
            this.contentLength = getContentLength(response)
            this.etag = getEtag(response)
            this.displayName = getDisplayName(response)
            this.resourceTypes = getResourceTypes(response)
            this.contentLanguage = getContentLanguage(response)
            this.customProps = getCustomProps(response)
            this.lockDiscovery = getLockDiscovery(response)
            this.supportedLock = getSupportedLock(response)
        }

        private fun allPropstat(response: Response): List<Propstat> = response.propstat

        private fun getModifiedDate(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                if (propstat.prop != null) return propstat.prop?.getlastmodified
            }
            return null
        }

        private fun getCreationDate(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                if (propstat.prop != null) return propstat.prop?.creationdate
            }
            return null
        }

        private fun getContentType(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                val prop = propstat.prop ?: continue
                val resourcetype: Resourcetype? = prop.resourcetype
                if (resourcetype != null && resourcetype.collection != null) {
                    return HTTPD_UNIX_DIRECTORY_CONTENT_TYPE
                }
                if (prop.getcontenttype != null) return prop.getcontenttype
            }
            return DEFAULT_CONTENT_TYPE
        }

        private fun getContentLength(response: Response): Long {
            val list = allPropstat(response)
            if (list.isEmpty()) return DEFAULT_CONTENT_LENGTH
            for (propstat in list) {
                val gcl = propstat.prop?.getcontentlength ?: continue
                try {
                    return gcl.toLong()
                } catch (_: NumberFormatException) {
                    Log.w(TAG, "Failed to parse content length $gcl")
                }
            }
            return DEFAULT_CONTENT_LENGTH
        }

        private fun getEtag(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                propstat.prop?.let { return it.getetag }
            }
            return null
        }

        private fun getContentLanguage(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                val prop = propstat.prop ?: continue
                val resourcetype: Resourcetype? = prop.resourcetype
                if (resourcetype != null && resourcetype.collection != null) {
                    return HTTPD_UNIX_DIRECTORY_CONTENT_TYPE
                }
                return prop.getcontentlanguage
            }
            return null
        }

        private fun getDisplayName(response: Response): String? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                propstat.prop?.let { return it.displayname }
            }
            return null
        }

        private fun getResourceTypes(response: Response): List<QName> {
            val list = allPropstat(response)
            if (list.isEmpty()) return emptyList()
            val resourceTypes = mutableListOf<QName>()
            for (propstat in list) {
                val prop = propstat.prop ?: continue
                val rt: Resourcetype = prop.resourcetype ?: continue
                if (rt.collection != null) {
                    resourceTypes.add(SardineUtil.createQNameWithDefaultNamespace("collection"))
                }
                if (rt.principal != null) {
                    resourceTypes.add(SardineUtil.createQNameWithDefaultNamespace("principal"))
                }
                for (element in rt.any) {
                    resourceTypes.add(SardineUtil.toQName(element))
                }
            }
            return resourceTypes
        }

        private fun getCustomProps(response: Response): Map<QName, String>? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            val customPropsMap = HashMap<QName, String>()
            for (propstat in list) {
                val props: MutableList<Element> = propstat.prop?.any ?: continue
                for (element in props) {
                    customPropsMap[SardineUtil.toQName(element)] = element.textContent
                }
            }
            return customPropsMap
        }

        private fun getLockDiscovery(response: Response): Lockdiscovery? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                propstat.prop?.let { return it.lockdiscovery }
            }
            return null
        }

        private fun getSupportedLock(response: Response): Supportedlock? {
            val list = allPropstat(response)
            if (list.isEmpty()) return null
            for (propstat in list) {
                propstat.prop?.let { return it.supportedlock }
            }
            return null
        }
    }

    private val href: URI
    private val status: Int
    private val props: DavProperties

    @Throws(URISyntaxException::class)
    protected constructor(
        href: String,
        creation: Date?,
        modified: Date?,
        contentType: String?,
        contentLength: Long?,
        etag: String?,
        displayName: String?,
        resourceTypes: List<QName>?,
        contentLanguage: String?,
        customProps: Map<QName, String>?,
    ) {
        this.href = URI(href)
        this.status = DEFAULT_STATUS_CODE
        this.props = DavProperties(
            creation, modified, contentType, contentLength, etag, displayName,
            resourceTypes, contentLanguage, customProps,
        )
    }

    @Throws(URISyntaxException::class)
    constructor(response: Response) {
        this.href = URI(response.href)
        this.status = getStatusCode(response)
        this.props = DavProperties(response)
    }

    private fun getStatusCode(response: Response): Int {
        val status = response.status
        if (status.isNullOrEmpty()) return DEFAULT_STATUS_CODE
        val code = statusCodeOf(status)
        if (code < 0) Log.w(TAG, "Failed to parse status line: $status")
        return code
    }

    fun getCreation(): Date? = props.creation
    fun getModified(): Date? = props.modified
    fun getContentType(): String? = props.contentType
    fun getContentLength(): Long = props.contentLength
    fun getEtag(): String? = props.etag
    fun getContentLanguage(): String? = props.contentLanguage
    fun getDisplayName(): String? = props.displayName
    fun getResourceTypes(): List<QName> = props.resourceTypes

    val hrefUri: URI get() = href

    fun isDirectory(): Boolean = HTTPD_UNIX_DIRECTORY_CONTENT_TYPE == props.contentType

    fun getCustomProps(): Map<String, String> {
        val local = HashMap<String, String>()
        val properties = getCustomPropsNS() ?: return local
        for (key in properties.keys) {
            properties[key]?.let { local[key.localPart] = it }
        }
        return local
    }

    fun getCustomPropsNS(): Map<QName, String>? = props.customProps

    fun getLockDiscovery(): Lockdiscovery? = props.lockDiscovery
    fun getSupportedlock(): Supportedlock? = props.supportedLock

    fun getHref(): URI = href

    fun getName(): String? {
        var path = href.path ?: return null
        try {
            if (path.endsWith(SEPARATOR)) path = path.substring(0, path.length - 1)
            return path.substring(path.lastIndexOf('/') + 1)
        } catch (_: StringIndexOutOfBoundsException) {
            Log.w(TAG, "Failed to parse name from path $path")
            return null
        }
    }

    fun getPath(): String? = href.path

    override fun toString(): String = getPath() ?: ""
}
