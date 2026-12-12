package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Deny {
    var privilege: MutableList<Privilege> = mutableListOf()
    /** JAXB 遗留的通配内容，不参与 WebDAV 语义映射。 */
    var content: MutableList<Any> = mutableListOf()
}

object DenyXml : DavXmlBinding<Deny>("deny") {

    override fun read(reader: XmlReader): Deny {
        val v = Deny()
        v.privilege.addAll(reader.children("privilege", PrivilegeXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Deny) {
        DavXml.writeObjects(document, parent, "privilege", value.privilege)
    }
}
