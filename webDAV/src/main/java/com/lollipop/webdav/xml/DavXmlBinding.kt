package com.lollipop.webdav.xml

import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * 单个 WebDAV 模型的 XML 绑定基类。
 *
 * 每个模型配一个独立的 `XxxXml` 对象继承本类，与数据类放在同一文件、并排声明，
 * 职责分离：数据类只承载数据，本类负责读写。元素名由构造函数传入，无需逐个重写。
 * 无反射、无注解，映射一处定义。
 *
 * @param T 绑定的数据模型类型
 * @param elementName 该模型对应的 WebDAV XML 元素 localName
 */
abstract class DavXmlBinding<T : Any>(val elementName: String) {

    /** 从读取器组装模型对象。 */
    abstract fun read(reader: XmlReader): T

    /** 把模型内容写入已创建的父元素（父元素由调用方按 [elementName] 创建）。 */
    abstract fun write(document: Document, parent: Element, value: T)
}

/**
 * 空元素标记的通用绑定：读取时返回共享标记实例，写入时无子内容（自闭合标签）。
 *
 * 用于 `Protected`、`Read`、`All` 等只以"元素存在"表达语义的模型，
 * 把"无内容可写"的逻辑收敛到唯一一处，避免每个标记类重复实现 `write`。
 *
 * 标记绑定直接继承本类即可：`object ProtectedXml : EmptyElementBinding("protected", Protected)`。
 */
open class EmptyElementBinding<T : Any>(
    name: String,
    private val marker: T,
) : DavXmlBinding<T>(name) {
    override fun read(reader: XmlReader): T = marker
    override fun write(document: Document, parent: Element, value: T) = Unit
}
