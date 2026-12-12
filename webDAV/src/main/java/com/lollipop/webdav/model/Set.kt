package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Set {
    var prop: Prop? = null
}

object SetXml : DavXmlBinding<Set>("set") {

    override fun read(reader: XmlReader): Set {
        val v = Set()
        v.prop = reader.child("prop", PropXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Set) {
        DavXml.writeObject(document, parent, "prop", value.prop)
    }
}
