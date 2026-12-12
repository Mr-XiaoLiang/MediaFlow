package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Lockdiscovery {
    var activelock: MutableList<Activelock> = mutableListOf()
}

object LockdiscoveryXml : DavXmlBinding<Lockdiscovery>("lockdiscovery") {

    override fun read(reader: XmlReader): Lockdiscovery {
        val v = Lockdiscovery()
        v.activelock.addAll(reader.children("activelock", ActivelockXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Lockdiscovery) {
        DavXml.writeObjects(document, parent, "activelock", value.activelock)
    }
}
