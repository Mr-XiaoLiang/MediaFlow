package com.lollipop.webdav

import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.model.Response

/** 资源配额与占用空间属性。 */
class DavQuota(response: Response) {

    val quotaAvailableBytes: Long = getAvailable(response)
    val quotaUsedBytes: Long = getUsed(response)

    private fun getAvailable(response: Response): Long {
        val list = response.propstat
        if (list.isEmpty()) return Long.MAX_VALUE
        for (propstat in list) {
            val prop: Prop = propstat.prop ?: continue
            val quota = prop.quotaAvailableBytes ?: continue
            if (quota.content.isEmpty()) continue
            return quota.content[0].toLong()
        }
        return Long.MAX_VALUE
    }

    private fun getUsed(response: Response): Long {
        val list = response.propstat
        if (list.isEmpty()) return 0L
        for (propstat in list) {
            val prop: Prop = propstat.prop ?: continue
            val quota = prop.quotaUsedBytes ?: continue
            if (quota.content.isEmpty()) continue
            return quota.content[0].toLong()
        }
        return 0L
    }
}
