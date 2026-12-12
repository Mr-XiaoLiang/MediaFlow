package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Property {
    var property: Element? = null
}

object PropertyXml : DavXmlBinding<Property>("property") {
    override fun read(reader: XmlReader): Property {
        val v = Property()
        v.property = reader.anyElement()
        return v
    }

    override fun write(document: Document, parent: Element, value: Property) {
        value.property?.let { parent.appendChild(document.importNode(it, true)) }
    }
}
