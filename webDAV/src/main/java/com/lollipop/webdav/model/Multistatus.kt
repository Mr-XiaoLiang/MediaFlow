package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Multistatus {
    var response: MutableList<Response> = mutableListOf()
    var responsedescription: String? = null
    var syncToken: String? = null
}

object MultistatusXml : DavXmlBinding<Multistatus>("multistatus") {

    override fun read(reader: XmlReader): Multistatus {
        val v = Multistatus()
        v.response.addAll(reader.children("response", ResponseXml))
        v.responsedescription = reader.text("responsedescription")
        v.syncToken = reader.text("sync-token")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Multistatus) {
        DavXml.writeObjects(document, parent, "response", value.response)
        DavXml.writeText(document, parent, "responsedescription", value.responsedescription)
        DavXml.writeText(document, parent, "sync-token", value.syncToken)
    }
}
