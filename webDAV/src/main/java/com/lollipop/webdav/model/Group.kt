package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Group {
    var href: String? = null
    /** JAXB 遗留的通配内容，不参与 WebDAV 语义映射。 */
    var content: MutableList<Any> = mutableListOf()
}

object GroupXml : DavXmlBinding<Group>("group") {

    override fun read(reader: XmlReader): Group {
        val v = Group()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Group) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
