package com.lollipop.webdav

import com.lollipop.webdav.model.Ace
import com.lollipop.webdav.model.All
import com.lollipop.webdav.model.Authenticated
import com.lollipop.webdav.model.Bind
import com.lollipop.webdav.model.Deny
import com.lollipop.webdav.model.Grant
import com.lollipop.webdav.model.Principal
import com.lollipop.webdav.model.Privilege
import com.lollipop.webdav.model.Property
import com.lollipop.webdav.model.Read
import com.lollipop.webdav.model.ReadAcl
import com.lollipop.webdav.model.ReadCurrentUserPrivilegeSet
import com.lollipop.webdav.model.Self
import com.lollipop.webdav.model.SimplePrivilege
import com.lollipop.webdav.model.UnBind
import com.lollipop.webdav.model.Unauthenticated
import com.lollipop.webdav.model.Unlock
import com.lollipop.webdav.model.Write
import com.lollipop.webdav.model.WriteAcl
import com.lollipop.webdav.model.WriteContent
import com.lollipop.webdav.model.WriteProperties
import com.lollipop.webdav.util.SardineUtil

/** 单条访问控制项（ACE）：为特定 principal 授予或拒绝一组权限。 */
class DavAce {

    companion object {
        /** 权限单例到 WebDAV 元素名的显式映射。 */
        private val privilegeNames: Map<SimplePrivilege, String> = mapOf(
            All to "all",
            Bind to "bind",
            Read to "read",
            ReadAcl to "read-acl",
            ReadCurrentUserPrivilegeSet to "read-current-user-privilege-set",
            UnBind to "unbind",
            Unlock to "unlock",
            Write to "write",
            WriteAcl to "write-acl",
            WriteContent to "write-content",
            WriteProperties to "write-properties",
        )

        /** WebDAV 元素名到权限单例的反向映射。 */
        private val privilegesByName: Map<String, SimplePrivilege> =
            privilegeNames.entries.associate { (key, value) -> value to key }
    }

    val principal: DavPrincipal
    val granted: MutableList<String> = mutableListOf()
    val denied: MutableList<String> = mutableListOf()
    val inherited: String?
    val isProtected: Boolean

    constructor(principal: DavPrincipal) {
        this.principal = principal
        this.inherited = null
        this.isProtected = false
    }

    constructor(ace: Ace) {
        principal = DavPrincipal(ace.principal ?: Principal())
        ace.grant?.privilege?.let { privileges ->
            for (p in privileges) {
                for (o in p.content) {
                    privilegeNames[o]?.let { granted.add(it) }
                }
            }
        }
        ace.deny?.privilege?.let { privileges ->
            for (p in privileges) {
                for (o in p.content) {
                    privilegeNames[o]?.let { denied.add(it) }
                }
            }
        }
        inherited = ace.inherited?.href
        isProtected = ace.protected1 != null
    }

    fun toModel(): Ace {
        val ace = Ace()
        val principalModel = Principal()
        when (principal.principalType) {
            DavPrincipal.PrincipalType.HREF -> principalModel.href = principal.value
            DavPrincipal.PrincipalType.PROPERTY -> {
                val property = Property()
                principal.property?.let { property.property = SardineUtil.createElement(it) }
                principalModel.property = property
            }
            DavPrincipal.PrincipalType.KEY -> when (principal.value) {
                DavPrincipal.KEY_ALL -> principalModel.all = All
                DavPrincipal.KEY_AUTHENTICATED -> principalModel.authenticated = Authenticated
                DavPrincipal.KEY_UNAUTHENTICATED -> principalModel.unauthenticated = Unauthenticated
                DavPrincipal.KEY_SELF -> principalModel.self = Self
            }
            null -> Unit
        }
        ace.principal = principalModel
        if (granted.isNotEmpty()) {
            val grant = Grant()
            grant.privilege = toPrivilege(granted)
            ace.grant = grant
        }
        if (denied.isNotEmpty()) {
            val deny = Deny()
            deny.privilege = toPrivilege(denied)
            ace.deny = deny
        }
        return ace
    }

    private fun toPrivilege(rights: List<String>): MutableList<Privilege> {
        val privileges = mutableListOf<Privilege>()
        for (right in rights) {
            val instance = privilegesByName[right] ?: continue
            privileges.add(Privilege().apply { content.add(instance) })
        }
        return privileges
    }
}
