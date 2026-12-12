package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Locktype {
    var write: Write? = null
}

object LocktypeXml : DavXmlBinding<Locktype>("locktype") {

    override fun read(reader: XmlReader): Locktype {
        val v = Locktype()
        v.write = reader.child("write", WriteXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Locktype) {
        DavXml.writeObject(document, parent, "write", value.write)
    }
}
