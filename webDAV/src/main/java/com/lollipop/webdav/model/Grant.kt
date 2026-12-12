package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Grant {
    var privilege: MutableList<Privilege> = mutableListOf()
    /** JAXB 遗留的通配内容，不参与 WebDAV 语义映射。 */
    var content: MutableList<Any> = mutableListOf()
}

object GrantXml : DavXmlBinding<Grant>("grant") {

    override fun read(reader: XmlReader): Grant {
        val v = Grant()
        v.privilege.addAll(reader.children("privilege", PrivilegeXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Grant) {
        DavXml.writeObjects(document, parent, "privilege", value.privilege)
    }
}
