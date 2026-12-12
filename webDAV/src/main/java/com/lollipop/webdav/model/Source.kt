package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Source {
    var link: MutableList<Link> = mutableListOf()
}

object SourceXml : DavXmlBinding<Source>("source") {

    override fun read(reader: XmlReader): Source {
        val v = Source()
        v.link.addAll(reader.children("link", LinkXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Source) {
        DavXml.writeObjects(document, parent, "link", value.link)
    }
}
