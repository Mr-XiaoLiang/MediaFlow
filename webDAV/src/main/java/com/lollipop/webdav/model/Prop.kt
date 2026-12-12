package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Prop : EntityWithAnyElement {
    var creationdate: String? = null
    var displayname: String? = null
    var getcontentlanguage: String? = null
    var getcontentlength: String? = null
    var getcontenttype: String? = null
    var getetag: String? = null
    var getlastmodified: String? = null
    var lockdiscovery: Lockdiscovery? = null
    var resourcetype: Resourcetype? = null
    var supportedlock: Supportedlock? = null
    var quotaAvailableBytes: QuotaAvailableBytes? = null
    var quotaUsedBytes: QuotaUsedBytes? = null
    override var any: MutableList<Element> = mutableListOf()
    var owner: Owner? = null
    var group: Group? = null
    var acl: Acl? = null
    var principalCollectionSet: PrincipalCollectionSet? = null
    var principalURL: PrincipalURL? = null
    var currentUserPrivilegeSet: CurrentUserPrivilegeSet? = null
}

object PropXml : DavXmlBinding<Prop>("prop") {
    override fun read(reader: XmlReader): Prop {
        val v = Prop()
        v.creationdate = reader.text("creationdate")
        v.displayname = reader.text("displayname")
        v.getcontentlanguage = reader.text("getcontentlanguage")
        v.getcontentlength = reader.text("getcontentlength")
        v.getcontenttype = reader.text("getcontenttype")
        v.getetag = reader.text("getetag")
        v.getlastmodified = reader.text("getlastmodified")
        v.lockdiscovery = reader.child("lockdiscovery", LockdiscoveryXml)
        v.resourcetype = reader.child("resourcetype", ResourcetypeXml)
        v.supportedlock = reader.child("supportedlock", SupportedlockXml)
        v.quotaAvailableBytes = reader.child("quota-available-bytes", QuotaAvailableBytesXml)
        v.quotaUsedBytes = reader.child("quota-used-bytes", QuotaUsedBytesXml)
        v.owner = reader.child("owner", OwnerXml)
        v.group = reader.child("group", GroupXml)
        v.acl = reader.child("acl", AclXml)
        v.principalCollectionSet = reader.child("principal-collection-set", PrincipalCollectionSetXml)
        v.principalURL = reader.child("current-user-principal", PrincipalURLXml)
        v.currentUserPrivilegeSet = reader.child("current-user-privilege-set", CurrentUserPrivilegeSetXml)
        // 必须在所有已知字段消费完之后收集，避免把 DAV 标准元素误当扩展属性
        v.any.addAll(reader.remaining())
        return v
    }

    override fun write(document: Document, parent: Element, value: Prop) {
        DavXml.writeText(document, parent, "creationdate", value.creationdate)
        DavXml.writeText(document, parent, "displayname", value.displayname)
        DavXml.writeText(document, parent, "getcontentlanguage", value.getcontentlanguage)
        DavXml.writeText(document, parent, "getcontentlength", value.getcontentlength)
        DavXml.writeText(document, parent, "getcontenttype", value.getcontenttype)
        DavXml.writeText(document, parent, "getetag", value.getetag)
        DavXml.writeText(document, parent, "getlastmodified", value.getlastmodified)
        DavXml.writeObject(document, parent, "lockdiscovery", value.lockdiscovery)
        DavXml.writeObject(document, parent, "resourcetype", value.resourcetype)
        DavXml.writeObject(document, parent, "supportedlock", value.supportedlock)
        DavXml.writeObject(document, parent, "quota-available-bytes", value.quotaAvailableBytes)
        DavXml.writeObject(document, parent, "quota-used-bytes", value.quotaUsedBytes)
        DavXml.writeObject(document, parent, "owner", value.owner)
        DavXml.writeObject(document, parent, "group", value.group)
        DavXml.writeObject(document, parent, "acl", value.acl)
        DavXml.writeObject(document, parent, "principal-collection-set", value.principalCollectionSet)
        DavXml.writeObject(document, parent, "current-user-principal", value.principalURL)
        DavXml.writeObject(document, parent, "current-user-privilege-set", value.currentUserPrivilegeSet)
        DavXml.writeAny(document, parent, value.any)
    }
}
