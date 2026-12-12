package com.lollipop.webdav.model
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader


class QuotaAvailableBytes {
    var content: MutableList<String> = mutableListOf()
}

object QuotaAvailableBytesXml : DavXmlBinding<QuotaAvailableBytes>("quota-available-bytes") {

    override fun read(reader: XmlReader): QuotaAvailableBytes {
        val v = QuotaAvailableBytes()
        v.content.addAll(reader.texts("content"))
        // 兼容服务端把标量写成带内联文本的元素（而非 <content> 子元素）
        if (v.content.isEmpty()) reader.inlineText()?.let { v.content.add(it) }
        return v
    }

    override fun write(document: org.w3c.dom.Document, parent: org.w3c.dom.Element, value: QuotaAvailableBytes) {
        // 标准写法是元素自身的文本内容，而非 <content> 子元素
        val text = value.content.firstOrNull()
        if (!text.isNullOrEmpty()) parent.textContent = text
    }
}
