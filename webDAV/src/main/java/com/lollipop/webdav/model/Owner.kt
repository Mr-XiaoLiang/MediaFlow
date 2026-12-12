package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Owner {
    var href: String? = null
    var unauthenticated: Unauthenticated? = null
    /** JAXB 遗留的通配内容，不参与 WebDAV 语义映射。 */
    var content: MutableList<Any> = mutableListOf()
}

object OwnerXml : DavXmlBinding<Owner>("owner") {

    override fun read(reader: XmlReader): Owner {
        val v = Owner()
        v.href = reader.text("href")
        v.unauthenticated = reader.child("unauthenticated", UnauthenticatedXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Owner) {
        DavXml.writeText(document, parent, "href", value.href)
        DavXml.writeObject(document, parent, "unauthenticated", value.unauthenticated)
    }
}
