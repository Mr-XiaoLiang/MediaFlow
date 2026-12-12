package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class SearchRequest {
    var language: String? = "davbasic"
    var query: String? = ""

    constructor()

    constructor(language: String, query: String) {
        this.language = language
        this.query = query
    }
}

object SearchRequestXml : DavXmlBinding<SearchRequest>("searchrequest") {
    // language/query 为 JAXB 遗留字段，旧库序列化时并不映射到 XML 子元素，
    // 输出始终是空的 <D:searchRequest/>。此处保持该行为。
    override fun read(reader: XmlReader): SearchRequest = SearchRequest()

    override fun write(document: Document, parent: Element, value: SearchRequest) = Unit
}
