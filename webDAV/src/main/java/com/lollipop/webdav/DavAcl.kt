package com.lollipop.webdav

import com.lollipop.webdav.model.Ace
import com.lollipop.webdav.model.Acl
import com.lollipop.webdav.model.Group
import com.lollipop.webdav.model.Owner
import com.lollipop.webdav.model.Propstat
import com.lollipop.webdav.model.Response

/** 资源的访问控制列表（ACL）。 */
class DavAcl(response: Response) {

    val owner: String? = getOwner(response)
    val group: String? = getGroup(response)
    val aces: List<DavAce>? = getAces(response)

    private fun getOwner(response: Response): String? {
        val list = response.propstat
        if (list.isEmpty()) return null
        for (propstat in list) {
            val owner: Owner = propstat.prop?.owner ?: continue
            if (owner.unauthenticated != null) return "unauthenticated"
            if (owner.href != null) return owner.href
        }
        return null
    }

    private fun getGroup(response: Response): String? {
        val list = response.propstat
        if (list.isEmpty()) return null
        for (propstat in list) {
            val group: Group = propstat.prop?.group ?: continue
            if (group.href != null) return group.href
        }
        return null
    }

    private fun getAces(response: Response): List<DavAce>? {
        val result = mutableListOf<DavAce>()
        val list = response.propstat
        if (list.isEmpty()) return null
        for (propstat: Propstat in list) {
            val acl: Acl = propstat.prop?.acl ?: continue
            val aceList: List<Ace> = acl.ace ?: continue
            for (ace in aceList) result.add(DavAce(ace))
        }
        return result
    }
}
