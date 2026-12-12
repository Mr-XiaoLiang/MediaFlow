package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Report {
    var any: Element? = null
}

object ReportXml : DavXmlBinding<Report>("report") {
    override fun read(reader: XmlReader): Report {
        val v = Report()
        v.any = reader.anyElement()
        return v
    }

    override fun write(document: Document, parent: Element, value: Report) {
        value.any?.let { parent.appendChild(document.importNode(it, true)) }
    }
}
