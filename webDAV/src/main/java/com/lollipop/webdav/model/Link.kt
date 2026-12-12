package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Link {
    var src: MutableList<String> = mutableListOf()
    var dst: MutableList<String> = mutableListOf()
}

object LinkXml : DavXmlBinding<Link>("link") {

    override fun read(reader: XmlReader): Link {
        val v = Link()
        v.src.addAll(reader.texts("src"))
        v.dst.addAll(reader.texts("dst"))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Link) {
        DavXml.writeTexts(document, parent, "src", value.src)
        DavXml.writeTexts(document, parent, "dst", value.dst)
    }
}
