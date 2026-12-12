package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.XmlReader


class SupportedReportSet {
    var supportedReport: MutableList<SupportedReport> = mutableListOf()
}

object SupportedReportSetXml : DavXmlBinding<SupportedReportSet>("supported-report-set") {

    override fun read(reader: XmlReader): SupportedReportSet {
        val v = SupportedReportSet()
        v.supportedReport.addAll(reader.children("supported-report", SupportedReportXml))
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: SupportedReportSet) {
        DavXml.writeObjects(document, parent, "supported-report", value.supportedReport)
    }
}
