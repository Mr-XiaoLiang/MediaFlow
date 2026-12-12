package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Principal {
    var href: String? = null
    var property: Property? = null
    var all: All? = null
    var authenticated: Authenticated? = null
    var unauthenticated: Unauthenticated? = null
    var self: Self? = null
}

object PrincipalXml : DavXmlBinding<Principal>("principal") {

    override fun read(reader: XmlReader): Principal {
        val v = Principal()
        v.href = reader.text("href")
        v.property = reader.child("property", PropertyXml)
        v.all = reader.child("all", AllXml)
        v.authenticated = reader.child("authenticated", AuthenticatedXml)
        v.unauthenticated = reader.child("unauthenticated", UnauthenticatedXml)
        v.self = reader.child("self", SelfXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Principal) {
        DavXml.writeText(document, parent, "href", value.href)
        DavXml.writeObject(document, parent, "property", value.property)
        DavXml.writeObject(document, parent, "all", value.all)
        DavXml.writeObject(document, parent, "authenticated", value.authenticated)
        DavXml.writeObject(document, parent, "unauthenticated", value.unauthenticated)
        DavXml.writeObject(document, parent, "self", value.self)
    }
}
