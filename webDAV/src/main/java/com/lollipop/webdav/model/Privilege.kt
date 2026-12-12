package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

class Privilege {
    var content: MutableList<SimplePrivilege> = mutableListOf()
}

object PrivilegeXml : DavXmlBinding<Privilege>("privilege") {
    /**
    * 按 WebDAV 元素名分派到具体权限编解码器。全部为编译期对象引用，
    * 不存在字符串类名，也不会被混淆破坏。
    */
    private val entries: Map<String, DavXmlBinding<out SimplePrivilege>> =
    mapOf<String, DavXmlBinding<out SimplePrivilege>>(
    "read" to ReadXml,
    "write" to WriteXml,
    "write-properties" to WritePropertiesXml,
    "write-content" to WriteContentXml,
    "unlock" to UnlockXml,
    "read-acl" to ReadAclXml,
    "write-acl" to WriteAclXml,
    "bind" to BindXml,
    "unbind" to UnBindXml,
    "read-current-user-privilege-set" to ReadCurrentUserPrivilegeSetXml,
    "all" to AllXml,
    // 坚果云 WebDAV 服务的下划线变体
    "write_acl" to WriteAclXml,
    "read_acl" to ReadAclXml,
    )

    override fun read(reader: XmlReader): Privilege {
        val v = Privilege()
        v.content.addAll(reader.polymorphic(entries))
        return v
    }

    override fun write(document: Document, parent: Element, value: Privilege) {
        for (item in value.content) {
            val binding = DavXml.bindingOf(item)
            val child = DavXml.createDavElement(document, binding.elementName)
            parent.appendChild(child)
            @Suppress("UNCHECKED_CAST")
            (binding as DavXmlBinding<SimplePrivilege>).write(document, child, item)
        }
    }
}
