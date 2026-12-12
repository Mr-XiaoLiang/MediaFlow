package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Propertybehavior {
    var omit: Omit? = null
    var keepalive: Keepalive? = null
}

object PropertybehaviorXml : DavXmlBinding<Propertybehavior>("propertybehavior") {

    override fun read(reader: XmlReader): Propertybehavior {
        val v = Propertybehavior()
        v.omit = reader.child("omit", OmitXml)
        v.keepalive = reader.child("keepalive", KeepaliveXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Propertybehavior) {
        DavXml.writeObject(document, parent, "omit", value.omit)
        DavXml.writeObject(document, parent, "keepalive", value.keepalive)
    }
}
