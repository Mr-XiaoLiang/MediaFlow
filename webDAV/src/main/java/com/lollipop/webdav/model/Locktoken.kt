package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Locktoken {
    var href: String? = null
}

object LocktokenXml : DavXmlBinding<Locktoken>("locktoken") {

    override fun read(reader: XmlReader): Locktoken {
        val v = Locktoken()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Locktoken) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
