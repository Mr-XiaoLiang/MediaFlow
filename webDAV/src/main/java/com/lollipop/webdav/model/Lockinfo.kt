package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Lockinfo {
    var lockscope: Lockscope? = null
    var locktype: Locktype? = null
    var owner: Owner? = null
}

object LockinfoXml : DavXmlBinding<Lockinfo>("lockinfo") {

    override fun read(reader: XmlReader): Lockinfo {
        val v = Lockinfo()
        v.lockscope = reader.child("lockscope", LockscopeXml)
        v.locktype = reader.child("locktype", LocktypeXml)
        v.owner = reader.child("owner", OwnerXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Lockinfo) {
        DavXml.writeObject(document, parent, "lockscope", value.lockscope)
        DavXml.writeObject(document, parent, "locktype", value.locktype)
        DavXml.writeObject(document, parent, "owner", value.owner)
    }
}
