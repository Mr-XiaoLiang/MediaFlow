package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Propertyupdate {
    var removeOrSet: MutableList<Any> = mutableListOf()
}

object PropertyupdateXml : DavXmlBinding<Propertyupdate>("propertyupdate") {
    private val entries: Map<String, DavXmlBinding<out Any>> =
    mapOf<String, DavXmlBinding<out Any>>(
    "set" to SetXml,
    "remove" to RemoveXml,
    )

    override fun read(reader: XmlReader): Propertyupdate {
        val v = Propertyupdate()
        v.removeOrSet.addAll(reader.polymorphic(entries))
        return v
    }

    override fun write(document: Document, parent: Element, value: Propertyupdate) {
        for (item in value.removeOrSet) {
            val binding = DavXml.bindingOf(item)
            val child = DavXml.createDavElement(document, binding.elementName)
            parent.appendChild(child)
            binding.write(document, child, item)
        }
    }
}
