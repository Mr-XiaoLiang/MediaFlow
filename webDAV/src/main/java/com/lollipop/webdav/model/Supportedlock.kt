package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Supportedlock {
    var lockentryList: MutableList<Lockentry> = mutableListOf()
}

object SupportedlockXml : DavXmlBinding<Supportedlock>("supportedlock") {

    override fun read(reader: XmlReader): Supportedlock {
        val v = Supportedlock()
        v.lockentryList.addAll(reader.children("lockentry", LockentryXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Supportedlock) {
        DavXml.writeObjects(document, parent, "lockentry", value.lockentryList)
    }
}
