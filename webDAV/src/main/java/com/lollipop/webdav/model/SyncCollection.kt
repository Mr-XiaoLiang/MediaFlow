package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class SyncCollection {
    var syncToken: String? = null
    var syncLevel: String? = null
    var limit: Limit? = null
    var prop: Prop? = null
}

object SyncCollectionXml : DavXmlBinding<SyncCollection>("sync-collection") {

    override fun read(reader: XmlReader): SyncCollection {
        val v = SyncCollection()
        v.syncToken = reader.text("sync-token")
        v.syncLevel = reader.text("sync-level")
        v.limit = reader.child("limit", LimitXml)
        v.prop = reader.child("prop", PropXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: SyncCollection) {
        DavXml.writeText(document, parent, "sync-token", value.syncToken)
        DavXml.writeText(document, parent, "sync-level", value.syncLevel)
        DavXml.writeObject(document, parent, "limit", value.limit)
        DavXml.writeObject(document, parent, "prop", value.prop)
    }
}
