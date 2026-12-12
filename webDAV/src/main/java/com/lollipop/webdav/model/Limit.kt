package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader

import java.math.BigInteger

class Limit {
    var nresults: BigInteger? = null
}

object LimitXml : DavXmlBinding<Limit>("limit") {

    override fun read(reader: XmlReader): Limit {
        val v = Limit()
        v.nresults = reader.bigInteger("nresults")
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: Limit) {
        DavXml.writeBigInteger(document, parent, "nresults", value.nresults)
    }
}
