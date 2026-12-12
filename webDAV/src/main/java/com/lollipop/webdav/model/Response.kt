package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Response {
    var href: String? = null
    var status: String? = null
    var propstat: MutableList<Propstat> = mutableListOf()
    var error: Error? = null
    var responsedescription: String? = null
    var location: Location? = null
}

object ResponseXml : DavXmlBinding<Response>("response") {

    override fun read(reader: XmlReader): Response {
        val v = Response()
        v.href = reader.text("href")
        v.status = reader.text("status")
        v.propstat.addAll(reader.children("propstat", PropstatXml))
        v.error = reader.child("error", ErrorXml)
        v.responsedescription = reader.text("responsedescription")
        v.location = reader.child("location", LocationXml)
        return v
    }

    override fun write(document: Document, parent: Element, value: Response) {
        DavXml.writeText(document, parent, "href", value.href)
        DavXml.writeText(document, parent, "status", value.status)
        DavXml.writeObjects(document, parent, "propstat", value.propstat)
        DavXml.writeObject(document, parent, "error", value.error)
        DavXml.writeText(document, parent, "responsedescription", value.responsedescription)
        DavXml.writeObject(document, parent, "location", value.location)
    }
}
