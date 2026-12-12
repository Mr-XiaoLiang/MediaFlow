package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Lockentry {
    var lockscope: Lockscope? = null
    var locktype: Locktype? = null
}

object LockentryXml : DavXmlBinding<Lockentry>("lockentry") {

    override fun read(reader: XmlReader): Lockentry {
        val v = Lockentry()
        v.lockscope = reader.child("lockscope", LockscopeXml)
        v.locktype = reader.child("locktype", LocktypeXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Lockentry) {
        DavXml.writeObject(document, parent, "lockscope", value.lockscope)
        DavXml.writeObject(document, parent, "locktype", value.locktype)
    }
}
