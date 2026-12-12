package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Acl {
    var ace: MutableList<Ace> = mutableListOf()
}

object AclXml : DavXmlBinding<Acl>("acl") {

    override fun read(reader: XmlReader): Acl {
        val v = Acl()
        v.ace.addAll(reader.children("ace", AceXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Acl) {
        DavXml.writeObjects(document, parent, "ace", value.ace)
    }
}
