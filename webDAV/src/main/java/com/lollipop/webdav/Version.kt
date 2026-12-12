package com.lollipop.webdav

/**
 * 从包元数据读取版本信息。
 *
 * 保留 `@JvmStatic`，使 Java 调用方可继续使用 `Version.getSpecification()` /
 * `Version.getImplementation()` 的静态方法形式。
 */
object Version {

    @JvmStatic
    val specification: String?
        get() = Version::class.java.`package`?.specificationVersion

    @JvmStatic
    val implementation: String?
        get() = Version::class.java.`package`?.implementationVersion

    @JvmStatic
    fun main(args: Array<String>) {
        println("Version: $specification")
        println("Implementation: $implementation")
    }
}
