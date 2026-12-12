package com.lollipop.webdav.xml

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.math.BigInteger

/**
 * WebDAV XML 元素读取器。
 *
 * 内部维护「已消费子元素」集合：各模型按顺序读取已知字段，未消费的子元素即为
 * 服务端扩展属性（any）。这替代了旧实现中反射扫描字段 + 排序 any 字段的逻辑。
 */
class XmlReader(val element: Element) {

    private val children = childElements(element)
    private val consumed = HashSet<Element>()

    /** 读取简单文本子元素。 */
    fun text(name: String): String? {
        val child = take(name) ?: return null
        return child.textContent
    }

    /** 读取 BigInteger 子元素。 */
    fun bigInteger(name: String): BigInteger? {
        val child = take(name) ?: return null
        return child.textContent?.trim()?.toBigIntegerOrNull()
    }

    /** 读取多个同名文本子元素。 */
    fun texts(name: String): List<String> = children
        .filter { it.localName == name && it !in consumed }
        .also { consumed.addAll(it) }
        .map { it.textContent ?: "" }

    /** 读取单个子对象，元素名取自绑定的 [DavXmlBinding.elementName]。 */
    fun <T : Any> child(binding: DavXmlBinding<T>): T? {
        val child = take(binding.elementName) ?: return null
        return binding.read(XmlReader(child))
    }

    /** 读取单个子对象，显式指定元素名（用于根元素名与属性名不一致的场景）。 */
    fun <T : Any> child(name: String, binding: DavXmlBinding<T>): T? {
        val child = take(name) ?: return null
        return binding.read(XmlReader(child))
    }

    /** 读取多个同名子对象。 */
    fun <T : Any> children(name: String, binding: DavXmlBinding<T>): List<T> = children
        .filter { it.localName == name && it !in consumed }
        .also { consumed.addAll(it) }
        .map { binding.read(XmlReader(it)) }

    /** 读取多个子对象，元素名取自各自绑定。 */
    fun <T : Any> children(binding: DavXmlBinding<T>): List<T> =
        children(binding.elementName, binding)

    /**
     * 读取任意单个未消费子元素（Property.property / Report.any 的透传场景）。
     */
    fun anyElement(): Element? {
        val child = children.firstOrNull { it !in consumed } ?: return null
        consumed.add(child)
        return child
    }

    /**
     * 读取多态子元素：按 localName 从映射表选择对应绑定。
     */
    fun <T : Any> polymorphic(bindings: Map<String, DavXmlBinding<out T>>): List<T> {
        val result = mutableListOf<T>()
        for (child in children) {
            if (child in consumed) continue
            val binding = bindings[child.localName] ?: continue
            @Suppress("UNCHECKED_CAST")
            result.add((binding as DavXmlBinding<T>).read(XmlReader(child)))
            consumed.add(child)
        }
        return result
    }

    /**
     * 内联文本兜底：若当前元素没有已知子元素，返回其自身文本。
     * 兼容服务端将标量属性写成 <quota-available-bytes>123</...> 的写法。
     */
    fun inlineText(): String? {
        if (consumed.isEmpty() && children.isEmpty()) {
            return element.textContent?.trim()?.takeIf { it.isNotEmpty() }
        }
        return null
    }

    /** 剩余未消费的子元素，作为扩展属性 any。 */
    fun remaining(): List<Element> = children.filter { it !in consumed }

    private fun take(name: String): Element? {
        val child = children.firstOrNull { it.localName == name && it !in consumed } ?: return null
        consumed.add(child)
        return child
    }

    private fun childElements(element: Element): List<Element> {
        val result = mutableListOf<Element>()
        var node = element.firstChild
        while (node != null) {
            if (node.nodeType == Node.ELEMENT_NODE) result.add(node as Element)
            node = node.nextSibling
        }
        return result
    }
}
