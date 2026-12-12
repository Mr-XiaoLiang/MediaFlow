package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Keepalive {
    var content: MutableList<String> = mutableListOf()
}

object KeepaliveXml : DavXmlBinding<Keepalive>("keepalive") {

    override fun read(reader: XmlReader): Keepalive {
        val v = Keepalive()
        v.content.addAll(reader.texts("content"))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Keepalive) {
        DavXml.writeTexts(document, parent, "content", value.content)
    }
}
