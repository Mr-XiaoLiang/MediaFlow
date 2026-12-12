package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Propstat {
    var prop: Prop? = null
    var status: String? = null
    var error: Error? = null
    var responsedescription: String? = null
}

object PropstatXml : DavXmlBinding<Propstat>("propstat") {

    override fun read(reader: XmlReader): Propstat {
        val v = Propstat()
        v.prop = reader.child("prop", PropXml)
        v.status = reader.text("status")
        v.error = reader.child("error", ErrorXml)
        v.responsedescription = reader.text("responsedescription")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Propstat) {
        DavXml.writeObject(document, parent, "prop", value.prop)
        DavXml.writeText(document, parent, "status", value.status)
        DavXml.writeObject(document, parent, "error", value.error)
        DavXml.writeText(document, parent, "responsedescription", value.responsedescription)
    }
}
