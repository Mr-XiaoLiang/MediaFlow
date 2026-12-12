package com.lollipop.webdav.report

import com.lollipop.webdav.DavResource
import com.lollipop.webdav.model.Limit
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.model.Prop
import com.lollipop.webdav.model.Response
import com.lollipop.webdav.model.SyncCollection
import com.lollipop.webdav.util.SardineUtil
import org.w3c.dom.Element
import java.math.BigInteger
import java.net.URISyntaxException
import java.util.logging.Logger
import javax.xml.namespace.QName

/** 同步集合 REPORT：基于 sync-token 增量列举资源。 */
class SyncCollectionReport(
    private val syncToken: String?,
    private val syncLevel: SyncLevel,
    private val properties: Set<QName>,
    private val limit: Int?,
) : SardineReport<SyncCollectionReport.Result>() {

    companion object {
        private val log: Logger = Logger.getLogger(SardineReport::class.java.name)
    }

    enum class SyncLevel(val value: String) {
        /** 1 级同步。 */
        LEVEL_1("1"),
        /** 无限级同步。 */
        LEVEL_INFINITY("infinite"),
    }

    override fun toJaxb(): Any {
        val prop = Prop()
        val any: MutableList<Element> = prop.any
        for (entry in properties) any.add(SardineUtil.createElement(entry))

        val syncCollection = SyncCollection().apply {
            this.syncToken = if (this@SyncCollectionReport.syncToken == null) "" else this@SyncCollectionReport.syncToken
            this.syncLevel = this@SyncCollectionReport.syncLevel.value
            this.prop = prop
        }
        if (limit != null && limit > 0) {
            syncCollection.limit = Limit().apply { nresults = BigInteger.valueOf(limit.toLong()) }
        }
        return syncCollection
    }

    override fun fromMultistatus(multistatus: Multistatus): Result {
        val resources = mutableListOf<DavResource>()
        for (response: Response in multistatus.response) {
            try {
                resources.add(DavResource(response))
            } catch (_: URISyntaxException) {
                log.warning("Ignore resource with invalid URI ${response.href}")
            }
        }
        return Result(resources, multistatus.syncToken)
    }

    class Result(
        private val resources: List<DavResource>,
        private val syncToken: String?,
    ) {
        fun getResources(): List<DavResource> = resources
        fun getSyncToken(): String? = syncToken
    }
}
