package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class SupportedReport {
    var report: Report? = null
}

object SupportedReportXml : DavXmlBinding<SupportedReport>("supportedReport") {

    override fun read(reader: XmlReader): SupportedReport {
        val v = SupportedReport()
        v.report = reader.child("report", ReportXml)
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: SupportedReport) {
        DavXml.writeObject(document, parent, "report", value.report)
    }
}
