package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class Ace {
    var principal: Principal? = null
    var grant: Grant? = null
    var deny: Deny? = null
    var inherited: Inherited? = null
    var protected1: Protected? = null
}

object AceXml : DavXmlBinding<Ace>("ace") {

    override fun read(reader: XmlReader): Ace {
        val v = Ace()
        v.principal = reader.child("principal", PrincipalXml)
        v.grant = reader.child("grant", GrantXml)
        v.deny = reader.child("deny", DenyXml)
        v.inherited = reader.child("inherited", InheritedXml)
        v.protected1 = reader.child("protected", ProtectedXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Ace) {
        DavXml.writeObject(document, parent, "principal", value.principal)
        DavXml.writeObject(document, parent, "grant", value.grant)
        DavXml.writeObject(document, parent, "deny", value.deny)
        DavXml.writeObject(document, parent, "inherited", value.inherited)
        DavXml.writeObject(document, parent, "protected", value.protected1)
    }
}
