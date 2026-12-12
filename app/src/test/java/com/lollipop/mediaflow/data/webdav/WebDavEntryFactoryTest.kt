package com.lollipop.mediaflow.data.webdav

import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.webdav.DavResource
import com.lollipop.webdav.model.Multistatus
import com.lollipop.webdav.xml.DavXml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PROPFIND 结果 → 浏览条目 的映射（dufs 风格响应）。
 *
 * 覆盖线上实际形态：
 * - `href` 是纯路径（无主机名）、目录带尾斜杠、中文名以百分号编码；
 * - 文件夹靠 `resourcetype/collection` 判定；
 * - 文件没有 `getcontenttype`，只能按扩展名判定类型；
 * - 目录自身条目必须被剔除。
 */
class WebDavEntryFactoryTest {

    private val dufsResponse = """<?xml version="1.0" encoding="utf-8" ?>
<D:multistatus xmlns:D="DAV:">
<D:response>
<D:href>/</D:href>
<D:propstat>
<D:prop>
<D:displayname></D:displayname>
<D:getlastmodified>Mon, 24 Aug 2026 13:43:15 GMT</D:getlastmodified>
<D:resourcetype><D:collection/></D:resourcetype>
</D:prop>
<D:status>HTTP/1.1 200 OK</D:status>
</D:propstat>
</D:response>
<D:response>
<D:href>/%E7%9B%B8%E7%89%87/</D:href>
<D:propstat>
<D:prop>
<D:displayname>相片</D:displayname>
<D:getlastmodified>Sun, 01 Feb 2026 14:22:14 GMT</D:getlastmodified>
<D:resourcetype><D:collection/></D:resourcetype>
</D:prop>
<D:status>HTTP/1.1 200 OK</D:status>
</D:propstat>
</D:response>
<D:response>
<D:href>/clip.mp4</D:href>
<D:propstat>
<D:prop>
<D:displayname>clip.mp4</D:displayname>
<D:getcontentlength>1024</D:getcontentlength>
<D:getlastmodified>Fri, 26 Jun 2026 14:39:03 GMT</D:getlastmodified>
<D:resourcetype></D:resourcetype>
</D:prop>
<D:status>HTTP/1.1 200 OK</D:status>
</D:propstat>
</D:response>
<D:response>
<D:href>/notes.txt</D:href>
<D:propstat>
<D:prop>
<D:displayname>notes.txt</D:displayname>
<D:getcontentlength>12</D:getcontentlength>
<D:resourcetype></D:resourcetype>
</D:prop>
<D:status>HTTP/1.1 200 OK</D:status>
</D:propstat>
</D:response>
</D:multistatus>"""

    private val config = WebDavConfig(
        baseUrl = "http://127.0.0.1:8555/",
        username = "",
        password = "",
        rootPath = "/"
    )

    private fun entries(): List<RemoteEntry> {
        val multistatus = DavXml.parse(Multistatus::class.java, dufsResponse.byteInputStream())
        val resources = multistatus.response.map { DavResource(it) }
        return WebDavEntryFactory.create(config, resources, "/")
    }

    @Test
    fun skipsSelfAndNonMedia() {
        val entries = entries()
        // 目录自身 + notes.txt 被剔除，只剩 1 个文件夹 + 1 个视频。
        assertEquals(2, entries.size)
    }

    @Test
    fun folderKeepsEncodedPathAndDecodedName() {
        val folder = entries().filterIsInstance<RemoteEntry.Folder>().single()
        assertEquals("/%E7%9B%B8%E7%89%87", folder.id)
        assertEquals("相片", folder.name)
        assertEquals("http://127.0.0.1:8555/%E7%9B%B8%E7%89%87", config.urlOf(folder.id))
    }

    @Test
    fun fileTypeFallsBackToExtensionWithoutContentType() {
        val media = entries().filterIsInstance<RemoteEntry.Media>().single()
        assertEquals(MediaType.Video, media.media.mediaType)
        assertEquals(1024L, media.media.size)
        assertEquals("/clip.mp4", media.media.mediaId)
        assertEquals("http://127.0.0.1:8555/clip.mp4", (media.media as WebDavMedia).url)
        assertTrue(media.media.subtitleList.isEmpty())
    }
}
