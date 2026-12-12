package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class PrincipalURL {
    var href: String? = null
}

object PrincipalURLXml : DavXmlBinding<PrincipalURL>("principalURL") {

    override fun read(reader: XmlReader): PrincipalURL {
        val v = PrincipalURL()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: PrincipalURL) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
