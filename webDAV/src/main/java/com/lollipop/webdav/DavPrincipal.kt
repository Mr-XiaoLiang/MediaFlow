package com.lollipop.webdav

import com.lollipop.webdav.model.Principal
import javax.xml.namespace.QName

/** HTTP principal 的标识信息。 */
class DavPrincipal {
    companion object {
        const val KEY_SELF = "self"
        const val KEY_UNAUTHENTICATED = "unauthenticated"
        const val KEY_AUTHENTICATED = "authenticated"
        const val KEY_ALL = "all"
    }

    enum class PrincipalType {
        /** 指向既有 principal 的 URL 引用。 */
        HREF,
        /** all / authenticated / unauthenticated / self 特殊值。 */
        KEY,
        /** 引用某个属性（如 DAV::owner）。 */
        PROPERTY,
    }

    val principalType: PrincipalType?
    val value: String?
    val property: QName?
    val displayName: String?

    constructor(principalType: PrincipalType, value: String, name: String?) :
        this(principalType, value, null, name)

    constructor(principalType: PrincipalType, property: QName?, name: String?) :
        this(principalType, null, property, name)

    protected constructor(principalType: PrincipalType?, value: String?, property: QName?, name: String?) {
        if (value != null && principalType == PrincipalType.PROPERTY) {
            throw IllegalArgumentException("Principal type property can't have a string value")
        }
        if (property != null && principalType != PrincipalType.PROPERTY) {
            throw IllegalArgumentException("Principal type $principalType property is not allowed to have a QName property")
        }
        this.principalType = principalType
        this.value = value
        this.property = property
        this.displayName = name
    }

    constructor(principal: Principal) {
        displayName = null
        when {
            principal.href != null -> {
                principalType = PrincipalType.HREF
                value = principal.href
                property = null
            }
            principal.property != null -> {
                principalType = PrincipalType.PROPERTY
                value = null
                val element = principal.property?.property
                property = if (element != null) QName(element.namespaceURI, element.localName) else null
            }
            principal.all != null || principal.authenticated != null ||
                principal.unauthenticated != null || principal.self != null -> {
                principalType = PrincipalType.KEY
                property = null
                value = when {
                    principal.all != null -> KEY_ALL
                    principal.authenticated != null -> KEY_AUTHENTICATED
                    principal.unauthenticated != null -> KEY_UNAUTHENTICATED
                    else -> KEY_SELF
                }
            }
            else -> {
                principalType = null
                value = null
                property = null
            }
        }
    }

    override fun toString(): String =
        "[principalType=$principalType, value=$value, property=$property, displayName=$displayName]"
}
