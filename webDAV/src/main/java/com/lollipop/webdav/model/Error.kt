package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

/** WebDAV 错误元素。其 any 字段为 JAXB 遗留，不参与序列化映射。 */
class Error {
    var any: Any? = null
}

object ErrorXml : DavXmlBinding<Error>("error") {
    override fun read(reader: XmlReader): Error = Error()

    override fun write(document: Document, parent: Element, value: Error) = Unit
}
