package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Location {
    var href: String? = null
}

object LocationXml : DavXmlBinding<Location>("location") {

    override fun read(reader: XmlReader): Location {
        val v = Location()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Location) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
