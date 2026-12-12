package com.lollipop.webdav.report

import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.util.SardineUtil

/** WebDAV REPORT 请求的抽象模型。 */
abstract class SardineReport<T> {

    /** 生成请求 XML。 */
    open fun toXml(): String = SardineUtil.toXml(toJaxb())

    /** 生成请求对应的模型对象。 */
    abstract fun toJaxb(): Any

    /** 把 Multistatus 响应转换为结果。 */
    abstract fun fromMultistatus(multistatus: Multistatus): T
}
