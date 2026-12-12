package com.lollipop.mediaflow.data.source

import android.content.Context
import android.net.Uri
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.LSubtitle
import com.lollipop.mediaflow.data.MediaMetadata
import com.lollipop.mediaflow.data.common.MediaSort
import com.lollipop.mediaflow.data.local.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSortingTest {

    @Test
    fun forHomeRow_putsMediaBeforeFolders() {
        val entries = listOf(
            folder("/b", "b"),
            media("a.mp4", 10),
            folder("/a", "a"),
            media("z.mp4", 20)
        )
        val result = entries.forHomeRow(MediaSort.NameAsc)
        assertTrue(result[0] is RemoteEntry.Media)
        assertTrue(result[1] is RemoteEntry.Media)
        assertTrue(result[2] is RemoteEntry.Folder)
        assertTrue(result[3] is RemoteEntry.Folder)
        assertEquals(listOf("a.mp4", "z.mp4", "a", "b"), result.map { it.name })
    }

    @Test
    fun forBrowse_putsFoldersBeforeMedia() {
        val entries = listOf(
            media("a.mp4", 10),
            folder("/b", "b"),
            folder("/a", "a")
        )
        val result = entries.forBrowse(MediaSort.NameAsc)
        assertEquals(listOf("a", "b", "a.mp4"), result.map { it.name })
    }

    @Test
    fun sorting_isAppliedInsideEachGroup() {
        val entries = listOf(
            media("a.mp4", 30),
            media("b.mp4", 10),
            folder("/x", "x", 5),
            folder("/y", "y", 1)
        )
        val byDateAsc = entries.forBrowse(MediaSort.DateAsc)
        assertEquals(listOf("y", "x", "b.mp4", "a.mp4"), byDateAsc.map { it.name })
    }

    private fun folder(path: String, name: String, modified: Long = 0L): RemoteEntry {
        return RemoteEntry.Folder(id = path, name = name, lastModified = modified)
    }

    private fun media(name: String, modified: Long): RemoteEntry {
        return RemoteEntry.Media(FakeMedia(name, modified))
    }

    /** 只实现排序与类型所需的成员；其余成员不会被测试触及。 */
    private class FakeMedia(
        override val name: String,
        override val lastModified: Long
    ) : LMedia {
        override val uri: Uri get() = error("not used in sorting tests")
        override val mediaType: MediaType get() = MediaType.Video
        override val mimeType: String get() = "video/mp4"
        override val size: Long get() = 0L
        override val mediaId: String get() = name
        override val subtitleList: List<LSubtitle> get() = emptyList()
        override fun loadMetadata(context: Context, callback: (MediaMetadata?) -> Unit) {
            callback(null)
        }
    }
}
