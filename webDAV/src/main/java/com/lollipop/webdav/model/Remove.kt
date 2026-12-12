package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Remove {
    var prop: Prop? = null
}

object RemoveXml : DavXmlBinding<Remove>("remove") {

    override fun read(reader: XmlReader): Remove {
        val v = Remove()
        v.prop = reader.child("prop", PropXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Remove) {
        DavXml.writeObject(document, parent, "prop", value.prop)
    }
}
