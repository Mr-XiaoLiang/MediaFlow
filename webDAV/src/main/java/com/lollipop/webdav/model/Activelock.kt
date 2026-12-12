package com.lollipop.webdav.model

import com.lollipop.webdav.xml.DavXml
import com.lollipop.webdav.xml.DavXmlBinding
import com.lollipop.webdav.xml.XmlReader
import org.w3c.dom.Document
import org.w3c.dom.Element

/** 活动锁信息：描述某个资源的锁范围、类型、持有者与令牌。 */
class Activelock {
    var lockscope: Lockscope? = null
    var locktype: Locktype? = null
    var depth: String? = null
    var owner: Owner? = null
    var timeout: String? = null
    var locktoken: Locktoken? = null
}

/** [Activelock] 的 XML 编解码器。 */
object ActivelockXml : DavXmlBinding<Activelock>("activelock") {
    override fun read(reader: XmlReader): Activelock {
        val v = Activelock()
        v.lockscope = reader.child("lockscope", LockscopeXml)
        v.locktype = reader.child("locktype", LocktypeXml)
        v.depth = reader.text("depth")
        v.owner = reader.child("owner", OwnerXml)
        v.timeout = reader.text("timeout")
        v.locktoken = reader.child("locktoken", LocktokenXml)
        return v
    }

    override fun write(document: Document, parent: Element, value: Activelock) {
        DavXml.writeObject(document, parent, "lockscope", value.lockscope)
        DavXml.writeObject(document, parent, "locktype", value.locktype)
        DavXml.writeText(document, parent, "depth", value.depth)
        DavXml.writeObject(document, parent, "owner", value.owner)
        DavXml.writeText(document, parent, "timeout", value.timeout)
        DavXml.writeObject(document, parent, "locktoken", value.locktoken)
    }
}
