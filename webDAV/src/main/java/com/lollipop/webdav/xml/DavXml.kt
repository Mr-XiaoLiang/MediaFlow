package com.lollipop.webdav.xml

import com.lollipop.webdav.model.Ace
import com.lollipop.webdav.model.AceXml
import com.lollipop.webdav.model.Acl
import com.lollipop.webdav.model.AclXml
import com.lollipop.webdav.model.Activelock
import com.lollipop.webdav.model.ActivelockXml
import com.lollipop.webdav.model.All
import com.lollipop.webdav.model.AllXml
import com.lollipop.webdav.model.Allprop
import com.lollipop.webdav.model.AllpropXml
import com.lollipop.webdav.model.Authenticated
import com.lollipop.webdav.model.AuthenticatedXml
import com.lollipop.webdav.model.Bind
import com.lollipop.webdav.model.BindXml
import com.lollipop.webdav.model.Collection
import com.lollipop.webdav.model.CollectionXml
import com.lollipop.webdav.model.CurrentUserPrivilegeSet
import com.lollipop.webdav.model.CurrentUserPrivilegeSetXml
import com.lollipop.webdav.model.Deny
import com.lollipop.webdav.model.DenyXml
import com.lollipop.webdav.model.Error
import com.lollipop.webdav.model.ErrorXml
import com.lollipop.webdav.model.Exclusive
import com.lollipop.webdav.model.ExclusiveXml
import com.lollipop.webdav.model.Grant
import com.lollipop.webdav.model.GrantXml
import com.lollipop.webdav.model.Group
import com.lollipop.webdav.model.GroupXml
import com.lollipop.webdav.model.Inherited
import com.lollipop.webdav.model.InheritedXml
import com.lollipop.webdav.model.Keepalive
import com.lollipop.webdav.model.KeepaliveXml
import com.lollipop.webdav.model.Limit
import com.lollipop.webdav.model.LimitXml
import com.lollipop.webdav.model.Link
import com.lollipop.webdav.model.LinkXml
import com.lollipop.webdav.model.Location
import com.lollipop.webdav.model.LocationXml
import com.lollipop.webdav.model.Lockdiscovery
import com.lollipop.webdav.model.LockdiscoveryXml
import com.lollipop.webdav.model.Lockentry
import com.lollipop.webdav.model.LockentryXml
import com.lollipop.webdav.model.Lockinfo
import com.lollipop.webdav.model.LockinfoXml
import com.lollipop.webdav.model.Lockscope
import com.lollipop.webdav.model.LockscopeXml
import com.lollipop.webdav.model.Locktoken
import com.lollipop.webdav.model.LocktokenXml
import com.lollipop.webdav.model.Locktype
import com.lollipop.webdav.model.LocktypeXml
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.MultistatusXml
import com.lollipop.webdav.model.Omit
import com.lollipop.webdav.model.OmitXml
import com.lollipop.webdav.model.Owner
import com.lollipop.webdav.model.OwnerXml
import com.lollipop.webdav.model.Principal
import com.lollipop.webdav.model.PrincipalXml
import com.lollipop.webdav.model.PrincipalCollectionSet
import com.lollipop.webdav.model.PrincipalCollectionSetXml
import com.lollipop.webdav.model.PrincipalURL
import com.lollipop.webdav.model.PrincipalURLXml
import com.lollipop.webdav.model.Privilege
import com.lollipop.webdav.model.PrivilegeXml
import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.model.PropXml
import com.lollipop.webdav.model.Property
import com.lollipop.webdav.model.PropertyXml
import com.lollipop.webdav.model.Propertybehavior
import com.lollipop.webdav.model.PropertybehaviorXml
import com.lollipop.webdav.model.Propertyupdate
import com.lollipop.webdav.model.PropertyupdateXml
import com.lollipop.webdav.model.Propfind
import com.lollipop.webdav.model.PropfindXml
import com.lollipop.webdav.model.Propname
import com.lollipop.webdav.model.PropnameXml
import com.lollipop.webdav.model.Propstat
import com.lollipop.webdav.model.PropstatXml
import com.lollipop.webdav.model.Protected
import com.lollipop.webdav.model.ProtectedXml
import com.lollipop.webdav.model.QuotaAvailableBytes
import com.lollipop.webdav.model.QuotaAvailableBytesXml
import com.lollipop.webdav.model.QuotaUsedBytes
import com.lollipop.webdav.model.QuotaUsedBytesXml
import com.lollipop.webdav.model.Read
import com.lollipop.webdav.model.ReadXml
import com.lollipop.webdav.model.ReadAcl
import com.lollipop.webdav.model.ReadAclXml
import com.lollipop.webdav.model.ReadCurrentUserPrivilegeSet
import com.lollipop.webdav.model.ReadCurrentUserPrivilegeSetXml
import com.lollipop.webdav.model.Remove
import com.lollipop.webdav.model.RemoveXml
import com.lollipop.webdav.model.Report
import com.lollipop.webdav.model.ReportXml
import com.lollipop.webdav.model.Resourcetype
import com.lollipop.webdav.model.ResourcetypeXml
import com.lollipop.webdav.model.Response
import com.lollipop.webdav.model.ResponseXml
import com.lollipop.webdav.model.SearchRequest
import com.lollipop.webdav.model.SearchRequestXml
import com.lollipop.webdav.model.Self
import com.lollipop.webdav.model.SelfXml
import com.lollipop.webdav.model.Set
import com.lollipop.webdav.model.SetXml
import com.lollipop.webdav.model.Shared
import com.lollipop.webdav.model.SharedXml
import com.lollipop.webdav.model.Source
import com.lollipop.webdav.model.SourceXml
import com.lollipop.webdav.model.SupportedReport
import com.lollipop.webdav.model.SupportedReportXml
import com.lollipop.webdav.model.SupportedReportSet
import com.lollipop.webdav.model.SupportedReportSetXml
import com.lollipop.webdav.model.Supportedlock
import com.lollipop.webdav.model.SupportedlockXml
import com.lollipop.webdav.model.SyncCollection
import com.lollipop.webdav.model.SyncCollectionXml
import com.lollipop.webdav.model.UnBind
import com.lollipop.webdav.model.UnBindXml
import com.lollipop.webdav.model.Unauthenticated
import com.lollipop.webdav.model.UnauthenticatedXml
import com.lollipop.webdav.model.Unlock
import com.lollipop.webdav.model.UnlockXml
import com.lollipop.webdav.model.Write
import com.lollipop.webdav.model.WriteXml
import com.lollipop.webdav.model.WriteAcl
import com.lollipop.webdav.model.WriteAclXml
import com.lollipop.webdav.model.WriteContent
import com.lollipop.webdav.model.WriteContentXml
import com.lollipop.webdav.model.WriteProperties
import com.lollipop.webdav.model.WritePropertiesXml

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.InputStream
import java.io.StringReader
import java.io.StringWriter
import java.math.BigInteger
import javax.xml.XMLConstants
import javax.xml.namespace.QName
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * WebDAV XML 编解码入口。
 *
 * 仅负责 DOM 文档/解析（含 XXE 防护）、按类型分派到各模型的 [DavXmlBinding]、序列化输出。
 * 字段映射全部由各模型旁置的 `XxxXml` 编解码器实现，无反射、无注解。
 */
object DavXml {

    const val DAV_NAMESPACE = "DAV:"
    const val DAV_PREFIX = "D"
    const val CUSTOM_NAMESPACE = "SAR:"
    const val CUSTOM_PREFIX = "s"

    /** 类型到编解码器的集中注册表。新增模型必须在此登记。 */
    private val bindings: Map<Class<*>, DavXmlBinding<*>> = mapOf(
        Ace::class.java to AceXml,
        Acl::class.java to AclXml,
        Activelock::class.java to ActivelockXml,
        All::class.java to AllXml,
        Allprop::class.java to AllpropXml,
        Authenticated::class.java to AuthenticatedXml,
        Bind::class.java to BindXml,
        Collection::class.java to CollectionXml,
        CurrentUserPrivilegeSet::class.java to CurrentUserPrivilegeSetXml,
        Deny::class.java to DenyXml,
        Error::class.java to ErrorXml,
        Exclusive::class.java to ExclusiveXml,
        Grant::class.java to GrantXml,
        Group::class.java to GroupXml,
        Inherited::class.java to InheritedXml,
        Keepalive::class.java to KeepaliveXml,
        Limit::class.java to LimitXml,
        Link::class.java to LinkXml,
        Location::class.java to LocationXml,
        Lockdiscovery::class.java to LockdiscoveryXml,
        Lockentry::class.java to LockentryXml,
        Lockinfo::class.java to LockinfoXml,
        Lockscope::class.java to LockscopeXml,
        Locktoken::class.java to LocktokenXml,
        Locktype::class.java to LocktypeXml,
        Multistatus::class.java to MultistatusXml,
        Omit::class.java to OmitXml,
        Owner::class.java to OwnerXml,
        Principal::class.java to PrincipalXml,
        PrincipalCollectionSet::class.java to PrincipalCollectionSetXml,
        PrincipalURL::class.java to PrincipalURLXml,
        Privilege::class.java to PrivilegeXml,
        Prop::class.java to PropXml,
        Property::class.java to PropertyXml,
        Propertybehavior::class.java to PropertybehaviorXml,
        Propertyupdate::class.java to PropertyupdateXml,
        Propfind::class.java to PropfindXml,
        Propname::class.java to PropnameXml,
        Propstat::class.java to PropstatXml,
        Protected::class.java to ProtectedXml,
        QuotaAvailableBytes::class.java to QuotaAvailableBytesXml,
        QuotaUsedBytes::class.java to QuotaUsedBytesXml,
        Read::class.java to ReadXml,
        ReadAcl::class.java to ReadAclXml,
        ReadCurrentUserPrivilegeSet::class.java to ReadCurrentUserPrivilegeSetXml,
        Remove::class.java to RemoveXml,
        Report::class.java to ReportXml,
        Resourcetype::class.java to ResourcetypeXml,
        Response::class.java to ResponseXml,
        SearchRequest::class.java to SearchRequestXml,
        Self::class.java to SelfXml,
        Set::class.java to SetXml,
        Shared::class.java to SharedXml,
        Source::class.java to SourceXml,
        SupportedReport::class.java to SupportedReportXml,
        SupportedReportSet::class.java to SupportedReportSetXml,
        Supportedlock::class.java to SupportedlockXml,
        SyncCollection::class.java to SyncCollectionXml,
        UnBind::class.java to UnBindXml,
        Unauthenticated::class.java to UnauthenticatedXml,
        Unlock::class.java to UnlockXml,
        Write::class.java to WriteXml,
        WriteAcl::class.java to WriteAclXml,
        WriteContent::class.java to WriteContentXml,
        WriteProperties::class.java to WritePropertiesXml,
    )

    /**
     * 构造解析器工厂。
     *
     * 安全加固逐项尝试：Android 的 DOM 实现（`org.apache.harmony.xml.parsers`）只支持其中一部分，
     * 不支持时 `setFeature` 会抛 `ParserConfigurationException`，其 message 就是特性 URI
     * （线上曾出现「`http://javax.xml.XMLConstants/feature/secure-processing`」这样的界面报错）。
     * 因此**任何一项设置失败都不得影响解析**，由 [EntityResolver][org.xml.sax.EntityResolver]
     * 兜底阻断外部实体。
     */
    private fun factory(): DocumentBuilderFactory {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.trySetFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.trySetFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.trySetFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        runCatching { factory.isXIncludeAware = false }
        runCatching { factory.isExpandEntityReferences = false }
        return factory
    }

    private fun DocumentBuilderFactory.trySetFeature(name: String, value: Boolean) {
        runCatching { setFeature(name, value) }
    }

    /**
     * 新建 `DocumentBuilder`，并挂上空实体解析器。
     *
     * 不依赖 `disallow-doctype-decl` 等特性是否被平台支持：外部实体一律解析为空流，
     * 从根源上阻断 XXE。
     */
    private fun newBuilder(): DocumentBuilder {
        return factory().newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
    }

    private fun newDocument(): Document = newBuilder().newDocument()

    /** 由输入流解析为指定类型。 */
    fun <T : Any> parse(type: Class<T>, input: InputStream): T {
        val document = newBuilder().parse(InputSource(input))
        document.documentElement.normalize()
        @Suppress("UNCHECKED_CAST")
        val binding = bindings[type] as? DavXmlBinding<T>
            ?: throw IllegalArgumentException("No DavXmlBinding registered for ${type.name}")
        return binding.read(XmlReader(document.documentElement))
    }

    /** 序列化模型对象为 WebDAV XML 字符串。 */
    fun toXml(value: Any): String {
        @Suppress("UNCHECKED_CAST")
        val binding = bindings[value.javaClass] as? DavXmlBinding<Any>
            ?: throw IllegalArgumentException("No DavXmlBinding registered for ${value.javaClass.name}")
        val document = newDocument()
        val root = createDavElement(document, binding.elementName)
        root.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:$DAV_PREFIX", DAV_NAMESPACE)
        document.appendChild(root)
        binding.write(document, root, value)

        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "utf-8")
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "3")
        }
        return StringWriter().use { writer ->
            transformer.transform(DOMSource(document), StreamResult(writer))
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" + writer.toString()
        }
    }

    // ---------- 写入辅助：供各模型绑定的 write 实现调用 ----------

    fun writeText(document: Document, parent: Element, name: String, value: String?) {
        if (value == null) return
        val child = createDavElement(document, name)
        child.textContent = value
        parent.appendChild(child)
    }

    fun writeBigInteger(document: Document, parent: Element, name: String, value: BigInteger?) {
        if (value == null) return
        writeText(document, parent, name, value.toString())
    }

    /** 写入子对象：元素名取自其绑定。 */
    fun <T : Any> writeObject(document: Document, parent: Element, value: T?) {
        if (value == null) return
        val binding = bindingOf(value)
        val child = createDavElement(document, binding.elementName)
        parent.appendChild(child)
        binding.write(document, child, value)
    }

    /** 写入子对象：显式指定元素名。 */
    fun <T : Any> writeObject(document: Document, parent: Element, name: String, value: T?) {
        if (value == null) return
        val binding = bindingOf(value)
        val child = createDavElement(document, name)
        parent.appendChild(child)
        binding.write(document, child, value)
    }

    /** 写入多个子对象：元素名取自各自绑定。 */
    fun <T : Any> writeObjects(document: Document, parent: Element, values: Iterable<T>?) {
        if (values == null) return
        for (value in values) writeObject(document, parent, value)
    }

    /** 写入多个子对象：显式指定元素名。 */
    fun <T : Any> writeObjects(
        document: Document,
        parent: Element,
        name: String,
        values: Iterable<T>?
    ) {
        if (values == null) return
        for (value in values) writeObject(document, parent, name, value)
    }

    fun writeTexts(document: Document, parent: Element, name: String, values: Iterable<String>?) {
        if (values == null) return
        for (value in values) writeText(document, parent, name, value)
    }

    /** 写入 DOM 元素（扩展属性），保留其自身命名空间声明。 */
    fun writeAny(document: Document, parent: Element, elements: Iterable<Element>?) {
        if (elements == null) return
        for (element in elements) parent.appendChild(document.importNode(element, true))
    }

    /** 供 SardineUtil 使用的 DOM 文档工厂（仅创建空文档）。 */
    fun createDocument(): Document = newDocument()

    /** 由 QName 创建带命名空间的元素。 */
    fun createElement(qname: QName): Element {
        val document = createDocument()
        val prefix = when (qname.namespaceURI) {
            CUSTOM_NAMESPACE -> CUSTOM_PREFIX
            DAV_NAMESPACE -> DAV_PREFIX
            else -> qname.prefix.ifEmpty { "s" }
        }
        return document.createElementNS(qname.namespaceURI, "$prefix:${qname.localPart}")
    }

    /** 取某个值对应的绑定，供多态容器按元素类型写出。 */
    @Suppress("UNCHECKED_CAST")
    fun bindingOf(value: Any): DavXmlBinding<Any> =
        bindings[value.javaClass] as? DavXmlBinding<Any>
            ?: throw IllegalArgumentException("No DavXmlBinding registered for ${value.javaClass.name}")

    /** 创建 DAV 命名空间元素，名称由绑定的 [DavXmlBinding.elementName] 决定。 */
    fun createDavElement(document: Document, name: String): Element =
        document.createElementNS(DAV_NAMESPACE, "$DAV_PREFIX:$name")
}
