package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class CurrentUserPrivilegeSet {
    var privileges: MutableList<Privilege> = mutableListOf()
}

object CurrentUserPrivilegeSetXml : DavXmlBinding<CurrentUserPrivilegeSet>("current-user-privilege-set") {
    override fun read(reader: XmlReader): CurrentUserPrivilegeSet {
        val v = CurrentUserPrivilegeSet()
        // 标准元素为单数 <D:privilege>，可重复出现
        v.privileges.addAll(reader.children("privilege", PrivilegeXml))
        return v
    }

    override fun write(document: Document, parent: Element, value: CurrentUserPrivilegeSet) {
        DavXml.writeObjects(document, parent, "privilege", value.privileges)
    }
}
