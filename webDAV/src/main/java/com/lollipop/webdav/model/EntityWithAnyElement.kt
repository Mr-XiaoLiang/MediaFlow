package com.lollipop.webdav.model

import org.w3c.dom.Element

/** 承载 WebDAV 扩展属性的模型接口。 */
interface EntityWithAnyElement {
    val any: MutableList<Element>
}
