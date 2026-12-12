package com.lollipop.webdav.model

import com.lollipop.webdav.xml.EmptyElementBinding

/** 无状态标记模型：仅以元素存在表达语义。 */
object Unauthenticated

/** [Unauthenticated] 的 XML 编解码器（空元素，无子内容）。 */
object UnauthenticatedXml : EmptyElementBinding<Unauthenticated>("unauthenticated", Unauthenticated)
