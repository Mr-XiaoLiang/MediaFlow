package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Inherited {
    var href: String? = null
}

object InheritedXml : DavXmlBinding<Inherited>("inherited") {

    override fun read(reader: XmlReader): Inherited {
        val v = Inherited()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Inherited) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
