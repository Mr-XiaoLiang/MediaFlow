package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Resourcetype : EntityWithAnyElement {
    var collection: Collection? = null
    var principal: Principal? = null
    override var any: MutableList<Element> = mutableListOf()
}

object ResourcetypeXml : DavXmlBinding<Resourcetype>("resourcetype") {
    override fun read(reader: XmlReader): Resourcetype {
        val v = Resourcetype()
        v.collection = reader.child("collection", CollectionXml)
        v.principal = reader.child("principal", PrincipalXml)
        v.any.addAll(reader.remaining())
        return v
    }

    override fun write(document: Document, parent: Element, value: Resourcetype) {
        DavXml.writeObject(document, parent, "collection", value.collection)
        DavXml.writeObject(document, parent, "principal", value.principal)
        DavXml.writeAny(document, parent, value.any)
    }
}
