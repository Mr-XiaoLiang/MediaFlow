package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Propfind {
    var allprop: Allprop? = null
    var propname: Propname? = null
    var prop: Prop? = null
}

object PropfindXml : DavXmlBinding<Propfind>("propfind") {

    override fun read(reader: XmlReader): Propfind {
        val v = Propfind()
        v.allprop = reader.child("allprop", AllpropXml)
        v.propname = reader.child("propname", PropnameXml)
        v.prop = reader.child("prop", PropXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Propfind) {
        DavXml.writeObject(document, parent, "allprop", value.allprop)
        DavXml.writeObject(document, parent, "propname", value.propname)
        DavXml.writeObject(document, parent, "prop", value.prop)
    }
}
