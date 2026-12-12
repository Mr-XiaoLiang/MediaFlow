package com.lollipop.webdav.util

import com.lollipop.webdav.xml.DavXml
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.xml.namespace.QName

/** 基础工具类：日期解析、XML 门面与 QName/Element 辅助方法。 */
object SardineUtil {

    private val supportedDateFormats = arrayOf(
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "EEE MMM dd HH:mm:ss zzz yyyy",
        "EEEEEE, dd-MMM-yy HH:mm:ss zzz",
        "EEE MMMM d HH:mm:ss yyyy",
    )

    const val CUSTOM_NAMESPACE_PREFIX = "s"
    const val CUSTOM_NAMESPACE_URI = "SAR:"
    const val DEFAULT_NAMESPACE_PREFIX = "D"
    const val DEFAULT_NAMESPACE_URI = "DAV:"

    /** 各日期格式独立持有 SimpleDateFormat，避免多线程竞争。 */
    private val dateTimeFormats: List<ThreadLocal<SimpleDateFormat>> =
        supportedDateFormats.map { ThreadLocal() }

    /** 轮询所有支持的格式解析日期；失败返回 null。 */
    @JvmStatic
    fun parseDate(value: String?): Date? {
        if (value == null) return null
        for (i in dateTimeFormats.indices) {
            val format = dateTimeFormats[i]
            var sdf = format.get()
            if (sdf == null) {
                sdf = SimpleDateFormat(supportedDateFormats[i], Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                format.set(sdf)
            }
            try {
                return sdf.parse(value)
            } catch (_: ParseException) {
                // 尝试下一种格式
            }
        }
        return null
    }

    /** 从输入流反序列化 WebDAV XML 为模型对象。 */
    @JvmStatic
    fun <T : Any> unmarshal(type: Class<out T>, input: InputStream): T = try {
        DavXml.parse(type, input)
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException("Not a valid DAV response", e)
    }

    /** 序列化模型对象为 WebDAV XML 字符串。 */
    @JvmStatic
    fun toXml(jaxbElement: Any): String = DavXml.toXml(jaxbElement)

    /** 创建空 XML 文档。 */
    @JvmStatic
    fun createDocument(): Document = DavXml.createDocument()

    @JvmStatic
    fun toQName(setProps: Map<String, String>?): Map<QName, String> =
        setProps?.map { createQNameWithCustomNamespace(it.key) to it.value }?.toMap() ?: emptyMap()

    @JvmStatic
    fun toQName(removeProps: List<String>?): List<QName> =
        removeProps?.map { createQNameWithCustomNamespace(it) } ?: emptyList()

    @JvmStatic
    fun toQName(element: Element): QName {
        val namespace = element.namespaceURI
        return when {
            namespace == null -> QName(DEFAULT_NAMESPACE_URI, element.localName, DEFAULT_NAMESPACE_PREFIX)
            element.prefix == null -> QName(element.namespaceURI, element.localName)
            else -> QName(element.namespaceURI, element.localName, element.prefix)
        }
    }

    @JvmStatic
    fun createQNameWithCustomNamespace(key: String): QName =
        QName(CUSTOM_NAMESPACE_URI, key, CUSTOM_NAMESPACE_PREFIX)

    @JvmStatic
    fun createQNameWithDefaultNamespace(key: String): QName =
        QName(DEFAULT_NAMESPACE_URI, key, DEFAULT_NAMESPACE_PREFIX)

    @JvmStatic
    fun createElement(key: QName): Element = DavXml.createElement(key)

    @JvmStatic
    fun createElement(parent: Element, key: QName): Element =
        parent.ownerDocument.createElementNS(key.namespaceURI, "${key.prefix}:${key.localPart}")

    /** 标准 UTF-8 字符集（minSdk 26 无需旧版本回退）。 */
    @JvmStatic
    fun standardUTF8(): Charset = StandardCharsets.UTF_8
}
