package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Lockscope {
    var exclusive: Exclusive? = null
    var shared: Shared? = null
}

object LockscopeXml : DavXmlBinding<Lockscope>("lockscope") {

    override fun read(reader: XmlReader): Lockscope {
        val v = Lockscope()
        v.exclusive = reader.child("exclusive", ExclusiveXml)
        v.shared = reader.child("shared", SharedXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Lockscope) {
        DavXml.writeObject(document, parent, "exclusive", value.exclusive)
        DavXml.writeObject(document, parent, "shared", value.shared)
    }
}
