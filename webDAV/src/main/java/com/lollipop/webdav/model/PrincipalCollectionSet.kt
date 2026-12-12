package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class PrincipalCollectionSet {
    var href: String? = null
}

object PrincipalCollectionSetXml : DavXmlBinding<PrincipalCollectionSet>("principalCollectionSet") {

    override fun read(reader: XmlReader): PrincipalCollectionSet {
        val v = PrincipalCollectionSet()
        v.href = reader.text("href")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: PrincipalCollectionSet) {
        DavXml.writeText(document, parent, "href", value.href)
    }
}
