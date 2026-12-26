package com.lollipop.mediaflow.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.DocumentsContract
import androidx.core.database.sqlite.transaction
import androidx.core.net.toUri
import com.lollipop.mediaflow.playback.waveform.WaveformLocalFiles
import com.lollipop.mediaflow.tools.CursorColumn
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import com.lollipop.mediaflow.tools.optInt
import com.lollipop.mediaflow.tools.optLong
import com.lollipop.mediaflow.tools.optString
import com.lollipop.mediaflow.tools.put
import com.lollipop.mediaflow.data.MediaMetadata

class MediaDatabase(context: Context) : SQLiteOpenHelper(context, "Media.db", null, 6) {

    private val log = registerLog()

    private val appContext = context.applicationContext

    private val mediaMetadataCacheMap = mutableMapOf<String, MediaMetadata>()

    override fun onCreate(db: SQLiteDatabase?) {
        createTable(db)
    }

    override fun onUpgrade(
        db: SQLiteDatabase?,
        oldVersion: Int,
        newVersion: Int
    ) {
        if (oldVersion == newVersion) {
            return
        }
        createTable(db)
        if (oldVersion < 6) {
            // v5 的 WaveformRecord 表缺少 visibility 列，直接重建（曲线文件保留，扫描时会重新认领）
            try {
                db?.execSQL("DROP TABLE IF EXISTS ${WaveformRecordTable.TABLE_NAME}")
                db?.execSQL(WaveformRecordTable.CREATE_TABLE)
            } catch (_: Throwable) {
            }
        }
    }

    private fun createTable(db: SQLiteDatabase?) {
        db?.execSQL(MetadataTable.CREATE_TABLE)
        db?.execSQL(RootUriTable.CREATE_TABLE_PRIVATE)
        db?.execSQL(RootUriTable.CREATE_TABLE_PUBLIC)
        db?.execSQL(LocalCacheTable.CREATE_TABLE_PRIVATE)
        db?.execSQL(LocalCacheTable.CREATE_TABLE_PUBLIC)
        db?.execSQL(SubtitleCacheTable.CREATE_TABLE_PRIVATE)
        db?.execSQL(SubtitleCacheTable.CREATE_TABLE_PUBLIC)
        db?.execSQL(WaveformRecordTable.CREATE_TABLE)
    }

    fun fillingMetadataCache() {
        try {
            readableDatabase.query(
                MetadataTable.TABLE_NAME,
                MetadataTable.ALL_COLUMNS,
                null,
                null,
                null,
                null,
                null
            ).use {
                while (it.moveToNext()) {
                    val metadata = MediaMetadata(
                        docId = it.optString(MetadataColumn.DocId),
                        width = it.optInt(MetadataColumn.Width),
                        height = it.optInt(MetadataColumn.Height),
                        duration = it.optLong(MetadataColumn.Duration),
                        rotation = it.optInt(MetadataColumn.Rotation),
                        lastModified = it.optLong(MetadataColumn.LastModified),
                    )
                    mediaMetadataCacheMap[metadata.docId] = metadata
                }
            }
        } catch (e: Exception) {
            log.e("fillingMetadataCache", e)
        }
    }

    fun findMediaMetadata(docId: String): MediaMetadata? {
        val cache = mediaMetadataCacheMap[docId]
        if (cache != null) {
            return cache
        }
        try {
            readableDatabase.query(
                MetadataTable.TABLE_NAME,
                MetadataTable.ALL_COLUMNS,
                "${MetadataTable.COLUMN_DOC_ID} = ?",
                arrayOf(docId),
                null,
                null,
                null
            ).use {
                if (it.moveToFirst()) {
                    val metadata = MediaMetadata(
                        docId = it.optString(MetadataColumn.DocId),
                        width = it.optInt(MetadataColumn.Width),
                        height = it.optInt(MetadataColumn.Height),
                        duration = it.optLong(MetadataColumn.Duration),
                        rotation = it.optInt(MetadataColumn.Rotation),
                        lastModified = it.optLong(MetadataColumn.LastModified),
                    )
                    mediaMetadataCacheMap[docId] = metadata
                    return metadata
                }
            }
        } catch (e: Exception) {
            log.e("findMediaMetadata", e)
        }
        return null
    }

    fun updateMediaMetadata(metadataList: List<MediaMetadata>) {
        val database = writableDatabase
        database.transaction {
            for (item in metadataList) {
                mediaMetadataCacheMap[item.docId] = item
                try {
                    updateMediaMetadata(this, item)
                } catch (e: Exception) {
                    log.e("updateMediaMetadata", e)
                }
            }
        }
    }

    fun updateMediaMetadata(metadata: MediaMetadata) {
        val database = writableDatabase
        mediaMetadataCacheMap[metadata.docId] = metadata
        try {
            updateMediaMetadata(database, metadata)
        } catch (e: Exception) {
            log.e("updateMediaMetadata", e)
        }
    }

    fun loadRootUri(visibility: MediaVisibility): List<RootUri> {
        val result = mutableListOf<RootUri>()
        try {
            val tableName = when (visibility) {
                MediaVisibility.Public -> RootUriTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> RootUriTable.TABLE_NAME_PRIVATE
            }
            readableDatabase.query(
                tableName,
                arrayOf(
                    RootUriTable.COLUMN_ROOT_URI,
                    RootUriTable.COLUMN_NAME
                ),
                null,
                null,
                null,
                null,
                null
            ).use {
                while (it.moveToNext()) {
                    result.add(
                        RootUri(
                            uri = it.optString(RootUriTable.COLUMN_ROOT_URI).toUri(),
                            visibility = visibility,
                            name = it.optString(RootUriTable.COLUMN_NAME)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            log.e("loadRootUri", e)
        }
        return result
    }

    fun saveRootUri(info: RootUri) {
        try {
            val values = ContentValues().apply {
                put(RootUriTable.COLUMN_ROOT_URI, info.uri.toString())
                put(RootUriTable.COLUMN_NAME, info.name)
            }

            // CONFLICT_REPLACE 对应 INSERT OR REPLACE
            // 返回值是新插入行的 Row ID，如果失败返回 -1
            val tableName = when (info.visibility) {
                MediaVisibility.Public -> RootUriTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> RootUriTable.TABLE_NAME_PRIVATE
            }
            val rowId = writableDatabase.insertWithOnConflict(
                tableName,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            log.i("insertRootUri, tableName = $tableName, rowId = $rowId")
        } catch (e: Exception) {
            log.e("insertRootUri", e)
        }
    }

    fun updateCache(
        visibility: MediaVisibility,
        updateContent: (newLine: (CacheInfo) -> Unit) -> Unit
    ) {
        val tableName = when (visibility) {
            MediaVisibility.Public -> LocalCacheTable.TABLE_NAME_PUBLIC
            MediaVisibility.Private -> LocalCacheTable.TABLE_NAME_PRIVATE
        }
        val subtitleTableName = when (visibility) {
            MediaVisibility.Public -> SubtitleCacheTable.TABLE_NAME_PUBLIC
            MediaVisibility.Private -> SubtitleCacheTable.TABLE_NAME_PRIVATE
        }
        val database = writableDatabase
        var lineCount = 0
        var subtitleCount = 0
        val contentValues = ContentValues()
        val subtitleValues = ContentValues()
        database.transaction {
            updateContent { info ->
                lineCount++
                try {
                    contentValues.clear()
                    contentValues.apply {
                        put(CacheColumn.DocId, info.docId)
                        put(CacheColumn.ParentId, info.parentId)
                        put(CacheColumn.DisplayName, info.displayName)
                        put(CacheColumn.MimeType, info.mimeType)
                        put(CacheColumn.Size, info.size)
                        put(CacheColumn.ModeId, info.modeId)
                        put(CacheColumn.LastModified, info.lastModified)
                        put(CacheColumn.Uri, info.uri)
                        put(CacheColumn.RootUri, info.rootUri)
                        put(CacheColumn.FilePath, info.filePath)
                        put(CacheColumn.MediaType, info.mediaType)
                    }

                    // CONFLICT_REPLACE 对应 INSERT OR REPLACE
                    // 返回值是新插入行的 Row ID，如果失败返回 -1
                    writableDatabase.insertWithOnConflict(
                        tableName,
                        null,
                        contentValues,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                    info.subtitleList.forEach { subtitle ->
                        subtitleCount++
                        subtitleValues.clear()
                        subtitleValues.apply {
                            put(SubtitleColumn.DocId, subtitle.docId)
                            put(SubtitleColumn.DisplayName, subtitle.name)
                            put(SubtitleColumn.RootUri, subtitle.rootUri.toString())
                            put(SubtitleColumn.Uri, subtitle.uri.toString())
                            put(SubtitleColumn.ModeId, info.modeId)
                            put(SubtitleColumn.VideoId, subtitle.videoId)
                        }
                        writableDatabase.insertWithOnConflict(
                            subtitleTableName,
                            null,
                            subtitleValues,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }
                } catch (e: Exception) {
                    log.e("updateCache", e)
                }
            }
        }
        log.i("updateCache, lineCount = $lineCount, subtitleCount = $subtitleCount")
    }

    fun fillingCache(visibility: MediaVisibility, lineCallback: (CacheInfo) -> Unit) {
        try {
            val tableName = when (visibility) {
                MediaVisibility.Public -> LocalCacheTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> LocalCacheTable.TABLE_NAME_PRIVATE
            }
            var lineCount = 0
            readableDatabase.query(
                tableName,
                LocalCacheTable.ALL_COLUMNS,
                null,
                null,
                null,
                null,
                null
            ).use {
                val outInfo = CacheInfo()
                while (it.moveToNext()) {
                    lineCount++
                    outInfo.docId = it.optString(CacheColumn.DocId)
                    outInfo.parentId = it.optString(CacheColumn.ParentId)
                    outInfo.mimeType = it.optString(CacheColumn.MimeType)
                    outInfo.displayName = it.optString(CacheColumn.DisplayName)
                    outInfo.size = it.optLong(CacheColumn.Size)
                    outInfo.lastModified = it.optLong(CacheColumn.LastModified)
                    outInfo.modeId = it.optLong(CacheColumn.ModeId)
                    outInfo.uri = it.optString(CacheColumn.Uri)
                    outInfo.rootUri = it.optString(CacheColumn.RootUri)
                    outInfo.filePath = it.optString(CacheColumn.FilePath)
                    outInfo.mediaType = it.optString(CacheColumn.MediaType)
                    outInfo.metadata = mediaMetadataCacheMap[outInfo.docId]
                    outInfo.subtitleList.clear()
                    lineCallback(outInfo)
                }
            }
            log.i("fillingCache, lineCount = $lineCount")
        } catch (e: Exception) {
            log.e("fillingCache", e)
        }
    }

    fun loadSubtitle(visibility: MediaVisibility): List<SubtitleFile> {
        val result = ArrayList<SubtitleFile>()
        try {
            val tableName = when (visibility) {
                MediaVisibility.Public -> SubtitleCacheTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> SubtitleCacheTable.TABLE_NAME_PRIVATE
            }
            readableDatabase.query(
                tableName,
                SubtitleCacheTable.ALL_COLUMNS,
                null,
                null,
                null,
                null,
                null
            ).use { c ->
                while (c.moveToNext()) {
                    result.add(
                        SubtitleFile(
                            uri = c.optString(SubtitleColumn.Uri).toUri(),
                            name = c.optString(SubtitleColumn.DisplayName),
                            rootUri = c.optString(SubtitleColumn.RootUri).toUri(),
                            docId = c.optString(SubtitleColumn.DocId),
                        ).also {
                            it.videoId = c.optString(SubtitleColumn.VideoId)
                        }
                    )
                }
            }
        } catch (e: Exception) {
            log.e("loadSubtitle", e)
        }
        return result
    }

    fun deleteCache(visibility: MediaVisibility, minModeId: Long) {
        try {
            val tableName = when (visibility) {
                MediaVisibility.Public -> LocalCacheTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> LocalCacheTable.TABLE_NAME_PRIVATE
            }
            val subtitleTableName = when (visibility) {
                MediaVisibility.Public -> SubtitleCacheTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> SubtitleCacheTable.TABLE_NAME_PRIVATE
            }
            val database = writableDatabase
            // 先收集将被清理的旧记录标识，用于级联清理音量曲线记录与文件
            val removedDocIds = ArrayList<String>()
            readableDatabase.query(
                tableName,
                arrayOf(LocalCacheTable.COLUMN_DOCUMENT_ID),
                "${LocalCacheTable.COLUMN_MODE_ID} < ?",
                arrayOf(minModeId.toString()),
                null,
                null,
                null
            ).use { c ->
                while (c.moveToNext()) {
                    removedDocIds.add(c.optString(LocalCacheTable.COLUMN_DOCUMENT_ID))
                }
            }
            // 删除旧数据
            val count = database.delete(
                tableName,
                "${LocalCacheTable.COLUMN_MODE_ID} < ?",
                arrayOf(minModeId.toString())
            )
            val subtitleCount = database.delete(
                subtitleTableName,
                "${SubtitleCacheTable.COLUMN_MODE_ID} < ?",
                arrayOf(minModeId.toString())
            )
            deleteWaveformForDocIds(removedDocIds)
            log.i("deleteCache: minModeId = $minModeId, count = $count, subtitleCount = $subtitleCount")
        } catch (e: Throwable) {
            log.e("deleteCache", e)
        }
    }

    fun deleteRootUri(uriString: String, visibility: MediaVisibility) {
        try {
            val tableName = when (visibility) {
                MediaVisibility.Public -> RootUriTable.TABLE_NAME_PUBLIC
                MediaVisibility.Private -> RootUriTable.TABLE_NAME_PRIVATE
            }
            writableDatabase.delete(
                tableName,
                "${RootUriTable.COLUMN_ROOT_URI} = ?",
                arrayOf(uriString)
            )
        } catch (e: Exception) {
            log.e("deleteRootUri", e)
        }
    }

    // ---- 音量曲线记录（本地视频 docId 一一对应） ----

    /**
     * 读取指定可见性分区内的音量曲线记录。
     *
     * 锁定隐私模式时调用方只传 [MediaVisibility.Public]，不会读取隐私分区记录。
     */
    fun loadWaveformRecords(
        visibilities: Collection<MediaVisibility> = MediaVisibility.entries
    ): List<WaveformRecord> {
        val result = ArrayList<WaveformRecord>()
        if (visibilities.isEmpty()) {
            return result
        }
        try {
            val placeholders = visibilities.joinToString(",") { "?" }
            val args = visibilities.map { it.key }.toTypedArray()
            readableDatabase.query(
                WaveformRecordTable.TABLE_NAME,
                WaveformRecordTable.ALL_COLUMNS,
                "${WaveformRecordTable.COLUMN_VISIBILITY} IN ($placeholders)",
                args,
                null,
                null,
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val state = runCatching {
                        WaveformRecordState.valueOf(c.optString(WaveformRecordTable.COLUMN_STATE))
                    }.getOrDefault(WaveformRecordState.FAILED)
                    result.add(
                        WaveformRecord(
                            docId = c.optString(WaveformRecordTable.COLUMN_DOC_ID),
                            uri = c.optString(WaveformRecordTable.COLUMN_URI),
                            waveformKey = c.optString(WaveformRecordTable.COLUMN_WAVEFORM_KEY),
                            durationMs = c.optLong(WaveformRecordTable.COLUMN_DURATION_MS),
                            visibility = MediaVisibility.findByKey(
                                c.optString(WaveformRecordTable.COLUMN_VISIBILITY)
                            ),
                            state = state,
                            error = c.optString(WaveformRecordTable.COLUMN_ERROR).ifEmpty { null },
                            updatedAt = c.optLong(WaveformRecordTable.COLUMN_UPDATED_AT)
                        )
                    )
                }
            }
        } catch (e: Throwable) {
            log.e("loadWaveformRecords", e)
        }
        return result
    }

    fun upsertWaveformRecord(record: WaveformRecord) {
        try {
            val values = ContentValues().apply {
                put(WaveformRecordTable.COLUMN_DOC_ID, record.docId)
                put(WaveformRecordTable.COLUMN_URI, record.uri)
                put(WaveformRecordTable.COLUMN_WAVEFORM_KEY, record.waveformKey)
                put(WaveformRecordTable.COLUMN_DURATION_MS, record.durationMs)
                put(WaveformRecordTable.COLUMN_VISIBILITY, record.visibility.key)
                put(WaveformRecordTable.COLUMN_STATE, record.state.name)
                put(WaveformRecordTable.COLUMN_ERROR, record.error)
                put(WaveformRecordTable.COLUMN_UPDATED_AT, record.updatedAt)
            }
            writableDatabase.insertWithOnConflict(
                WaveformRecordTable.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        } catch (e: Throwable) {
            log.e("upsertWaveformRecord", e)
        }
    }

    fun deleteWaveformForDocIds(docIds: Collection<String>) {
        if (docIds.isEmpty()) {
            return
        }
        try {
            val keys = ArrayList<String>()
            val placeholders = docIds.joinToString(",") { "?" }
            val args = docIds.toTypedArray()
            readableDatabase.query(
                WaveformRecordTable.TABLE_NAME,
                arrayOf(WaveformRecordTable.COLUMN_WAVEFORM_KEY),
                "${WaveformRecordTable.COLUMN_DOC_ID} IN ($placeholders)",
                args,
                null,
                null,
                null
            ).use { c ->
                while (c.moveToNext()) {
                    keys.add(c.optString(WaveformRecordTable.COLUMN_WAVEFORM_KEY))
                }
            }
            writableDatabase.delete(
                WaveformRecordTable.TABLE_NAME,
                "${WaveformRecordTable.COLUMN_DOC_ID} IN ($placeholders)",
                args
            )
            keys.forEach { key ->
                if (key.isNotEmpty()) {
                    WaveformLocalFiles.delete(appContext, key)
                }
            }
        } catch (e: Throwable) {
            log.e("deleteWaveformForDocIds", e)
        }
    }

    /** 读取指定可见性分区的本地视频记录（含时长元数据），供后台解析队列扫描。 */
    fun loadLocalVideoRecords(
        visibilities: Collection<MediaVisibility> = MediaVisibility.entries
    ): List<LocalVideoRecord> {
        val result = ArrayList<LocalVideoRecord>()
        if (visibilities.isEmpty()) {
            return result
        }
        try {
            fillingMetadataCache()
            for (visibility in visibilities) {
                val tableName = when (visibility) {
                    MediaVisibility.Public -> LocalCacheTable.TABLE_NAME_PUBLIC
                    MediaVisibility.Private -> LocalCacheTable.TABLE_NAME_PRIVATE
                }
                readableDatabase.query(
                    tableName,
                    LocalCacheTable.ALL_COLUMNS,
                    null,
                    null,
                    null,
                    null,
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        val mimeType = c.optString(LocalCacheTable.COLUMN_MIME_TYPE)
                        if (!mimeType.startsWith("video/")) {
                            continue
                        }
                        val docId = c.optString(LocalCacheTable.COLUMN_DOCUMENT_ID)
                        result.add(
                            LocalVideoRecord(
                                docId = docId,
                                displayName = c.optString(LocalCacheTable.COLUMN_DISPLAY_NAME),
                                uri = c.optString(LocalCacheTable.COLUMN_URI),
                                size = c.optLong(LocalCacheTable.COLUMN_SIZE),
                                lastModified = c.optLong(LocalCacheTable.COLUMN_LAST_MODIFIED),
                                durationMs = mediaMetadataCacheMap[docId]?.duration ?: 0L,
                                visibility = visibility
                            )
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            log.e("loadLocalVideoRecords", e)
        }
        return result
    }

    /** 按本地文件 uri 查找视频 docId 与所属可见性分区（用于前台解析完成后回写记录）。 */
    fun findLocalVideoEntry(uri: String): Pair<String, MediaVisibility>? {
        if (uri.isEmpty()) {
            return null
        }
        try {
            for (visibility in MediaVisibility.entries) {
                val tableName = when (visibility) {
                    MediaVisibility.Public -> LocalCacheTable.TABLE_NAME_PUBLIC
                    MediaVisibility.Private -> LocalCacheTable.TABLE_NAME_PRIVATE
                }
                readableDatabase.query(
                    tableName,
                    arrayOf(LocalCacheTable.COLUMN_DOCUMENT_ID),
                    "${LocalCacheTable.COLUMN_URI} = ?",
                    arrayOf(uri),
                    null,
                    null,
                    null
                ).use { c ->
                    if (c.moveToFirst()) {
                        return c.optString(LocalCacheTable.COLUMN_DOCUMENT_ID) to visibility
                    }
                }
            }
        } catch (e: Throwable) {
            log.e("findLocalVideoEntry", e)
        }
        return null
    }

    /** 前台解析完成时回写 DONE 记录；本地视频不存在于缓存表时忽略。 */
    fun markWaveformDoneByUri(uri: String, waveformKey: String, durationMs: Long) {
        val entry = findLocalVideoEntry(uri) ?: return
        upsertWaveformRecord(
            WaveformRecord(
                docId = entry.first,
                uri = uri,
                waveformKey = waveformKey,
                durationMs = durationMs,
                visibility = entry.second,
                state = WaveformRecordState.DONE,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun updateMediaMetadata(database: SQLiteDatabase, metadata: MediaMetadata) {
        // 删除旧数据
        database.delete(
            MetadataTable.TABLE_NAME,
            "${MetadataTable.COLUMN_DOC_ID} = ?",
            arrayOf(metadata.docId)
        )
        // 插入新数据
        database.insert(
            MetadataTable.TABLE_NAME,
            null,
            ContentValues().apply {
                put(MetadataColumn.DocId.key, metadata.docId)
                put(MetadataColumn.Width.key, metadata.width)
                put(MetadataColumn.Height.key, metadata.height)
                put(MetadataColumn.Duration.key, metadata.duration)
                put(MetadataColumn.Rotation.key, metadata.rotation)
                put(MetadataColumn.LastModified.key, metadata.lastModified)
            }
        )
    }

    object MetadataTable {
        const val TABLE_NAME = "MediaMetadata"
        const val COLUMN_DOC_ID = "docId"
        const val COLUMN_WIDTH = "width"
        const val COLUMN_HEIGHT = "height"
        const val COLUMN_DURATION = "duration"
        const val COLUMN_ROTATION = "rotation"
        const val COLUMN_LAST_MODIFIED = "lastModified"

        val ALL_COLUMNS = arrayOf(
            COLUMN_DOC_ID,
            COLUMN_WIDTH,
            COLUMN_HEIGHT,
            COLUMN_DURATION,
            COLUMN_ROTATION,
            COLUMN_LAST_MODIFIED
        )

        const val CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME (
                $COLUMN_DOC_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_WIDTH INTEGER NOT NULL,
                $COLUMN_HEIGHT INTEGER NOT NULL,
                $COLUMN_DURATION INTEGER NOT NULL,
                $COLUMN_ROTATION INTEGER NOT NULL,
                $COLUMN_LAST_MODIFIED INTEGER NOT NULL
            )
        """

    }

    object RootUriTable {
        const val TABLE_NAME_PRIVATE = "RootUriPrivate"
        const val TABLE_NAME_PUBLIC = "RootUriPublic"
        const val COLUMN_ROOT_URI = "rootUri"
        const val COLUMN_NAME = "name"

        const val CREATE_TABLE_PUBLIC = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PUBLIC (
                $COLUMN_ROOT_URI TEXT PRIMARY KEY NOT NULL,
                $COLUMN_NAME TEXT NOT NULL
            )
        """

        const val CREATE_TABLE_PRIVATE = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PRIVATE (
                $COLUMN_ROOT_URI TEXT PRIMARY KEY NOT NULL,
                $COLUMN_NAME TEXT NOT NULL
            )
        """

    }

    object LocalCacheTable {
        const val TABLE_NAME_PUBLIC = "MediaCachePublic"
        const val TABLE_NAME_PRIVATE = "MediaCachePrivate"

        const val COLUMN_DOCUMENT_ID = DocumentsContract.Document.COLUMN_DOCUMENT_ID
        const val COLUMN_DISPLAY_NAME = DocumentsContract.Document.COLUMN_DISPLAY_NAME
        const val COLUMN_MIME_TYPE = DocumentsContract.Document.COLUMN_MIME_TYPE
        const val COLUMN_SIZE = DocumentsContract.Document.COLUMN_SIZE
        const val COLUMN_LAST_MODIFIED = DocumentsContract.Document.COLUMN_LAST_MODIFIED
        const val COLUMN_PARENT_ID = "parent_document_id"
        const val COLUMN_MODE_ID = "mode_id"
        const val COLUMN_URI = "file_uri"
        const val COLUMN_ROOT_URI = "root_uri"
        const val COLUMN_FILE_PATH = "file_path"
        const val COLUMN_MEDIA_TYPE = "media_type"

        val ALL_COLUMNS = arrayOf(
            COLUMN_DOCUMENT_ID,
            COLUMN_DISPLAY_NAME,
            COLUMN_MIME_TYPE,
            COLUMN_SIZE,
            COLUMN_LAST_MODIFIED,
            COLUMN_PARENT_ID,
            COLUMN_MODE_ID,
            COLUMN_URI,
            COLUMN_ROOT_URI,
            COLUMN_FILE_PATH,
            COLUMN_MEDIA_TYPE
        )

        const val CREATE_TABLE_PUBLIC = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PUBLIC (
                $COLUMN_DOCUMENT_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_DISPLAY_NAME TEXT NOT NULL,
                $COLUMN_MIME_TYPE TEXT NOT NULL,
                $COLUMN_SIZE INTEGER NOT NULL,
                $COLUMN_LAST_MODIFIED INTEGER NOT NULL,
                $COLUMN_PARENT_ID TEXT NOT NULL,
                $COLUMN_MODE_ID INTEGER NOT NULL,
                $COLUMN_URI TEXT NOT NULL,
                $COLUMN_ROOT_URI TEXT NOT NULL,
                $COLUMN_FILE_PATH TEXT NOT NULL,
                $COLUMN_MEDIA_TYPE TEXT NOT NULL
            )
        """

        const val CREATE_TABLE_PRIVATE = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PRIVATE (
                $COLUMN_DOCUMENT_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_DISPLAY_NAME TEXT NOT NULL,
                $COLUMN_MIME_TYPE TEXT NOT NULL,
                $COLUMN_SIZE INTEGER NOT NULL,
                $COLUMN_LAST_MODIFIED INTEGER NOT NULL,
                $COLUMN_PARENT_ID TEXT NOT NULL,
                $COLUMN_MODE_ID INTEGER NOT NULL,
                $COLUMN_URI TEXT NOT NULL,
                $COLUMN_ROOT_URI TEXT NOT NULL,
                $COLUMN_FILE_PATH TEXT NOT NULL,
                $COLUMN_MEDIA_TYPE TEXT NOT NULL
            )
        """

    }

    object SubtitleCacheTable {
        const val TABLE_NAME_PUBLIC = "SubtitleCachePublic"
        const val TABLE_NAME_PRIVATE = "SubtitleCachePrivate"

        const val COLUMN_DOCUMENT_ID = "document_id"
        const val COLUMN_DISPLAY_NAME = "display_name"
        const val COLUMN_URI = "file_uri"
        const val COLUMN_ROOT_URI = "root_uri"
        const val COLUMN_MODE_ID = "mode_id"
        const val COLUMN_VIDEO_ID = "video_id"

        val ALL_COLUMNS = arrayOf(
            COLUMN_DOCUMENT_ID,
            COLUMN_DISPLAY_NAME,
            COLUMN_URI,
            COLUMN_ROOT_URI,
            COLUMN_MODE_ID,
            COLUMN_VIDEO_ID
        )

        const val CREATE_TABLE_PUBLIC = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PUBLIC (
                $COLUMN_DOCUMENT_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_DISPLAY_NAME TEXT NOT NULL,
                $COLUMN_URI TEXT NOT NULL,
                $COLUMN_ROOT_URI TEXT NOT NULL,
                $COLUMN_MODE_ID INTEGER NOT NULL,
                $COLUMN_VIDEO_ID TEXT NOT NULL
            )
            """

        const val CREATE_TABLE_PRIVATE = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME_PRIVATE (
                $COLUMN_DOCUMENT_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_DISPLAY_NAME TEXT NOT NULL,
                $COLUMN_URI TEXT NOT NULL,
                $COLUMN_ROOT_URI TEXT NOT NULL,
                $COLUMN_MODE_ID INTEGER NOT NULL,
                $COLUMN_VIDEO_ID TEXT NOT NULL
            )
            """

    }

    object WaveformRecordTable {
        const val TABLE_NAME = "WaveformRecord"

        const val COLUMN_DOC_ID = "doc_id"
        const val COLUMN_URI = "uri"
        const val COLUMN_WAVEFORM_KEY = "waveform_key"
        const val COLUMN_DURATION_MS = "duration_ms"
        const val COLUMN_VISIBILITY = "visibility"
        const val COLUMN_STATE = "state"
        const val COLUMN_ERROR = "error"
        const val COLUMN_UPDATED_AT = "updated_at"

        val ALL_COLUMNS = arrayOf(
            COLUMN_DOC_ID,
            COLUMN_URI,
            COLUMN_WAVEFORM_KEY,
            COLUMN_DURATION_MS,
            COLUMN_VISIBILITY,
            COLUMN_STATE,
            COLUMN_ERROR,
            COLUMN_UPDATED_AT
        )

        const val CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME (
                $COLUMN_DOC_ID TEXT PRIMARY KEY NOT NULL,
                $COLUMN_URI TEXT NOT NULL,
                $COLUMN_WAVEFORM_KEY TEXT NOT NULL,
                $COLUMN_DURATION_MS INTEGER NOT NULL,
                $COLUMN_VISIBILITY TEXT NOT NULL DEFAULT 'public',
                $COLUMN_STATE TEXT NOT NULL,
                $COLUMN_ERROR TEXT,
                $COLUMN_UPDATED_AT INTEGER NOT NULL
            )
        """
    }

    enum class MetadataColumn(
        override val key: String
    ) : CursorColumn {
        DocId(MetadataTable.COLUMN_DOC_ID),
        Width(MetadataTable.COLUMN_WIDTH),
        Height(MetadataTable.COLUMN_HEIGHT),
        Duration(MetadataTable.COLUMN_DURATION),
        Rotation(MetadataTable.COLUMN_ROTATION),
        LastModified(MetadataTable.COLUMN_LAST_MODIFIED),
    }

    enum class CacheColumn(
        override val key: String
    ) : CursorColumn {
        DocId(LocalCacheTable.COLUMN_DOCUMENT_ID),
        DisplayName(LocalCacheTable.COLUMN_DISPLAY_NAME),
        MimeType(LocalCacheTable.COLUMN_MIME_TYPE),
        Size(LocalCacheTable.COLUMN_SIZE),
        ParentId(LocalCacheTable.COLUMN_PARENT_ID),
        LastModified(LocalCacheTable.COLUMN_LAST_MODIFIED),
        ModeId(LocalCacheTable.COLUMN_MODE_ID),
        Uri(LocalCacheTable.COLUMN_URI),
        RootUri(LocalCacheTable.COLUMN_ROOT_URI),
        FilePath(LocalCacheTable.COLUMN_FILE_PATH),
        MediaType(LocalCacheTable.COLUMN_MEDIA_TYPE)
    }

    enum class SubtitleColumn(
        override val key: String
    ) : CursorColumn {
        DocId(SubtitleCacheTable.COLUMN_DOCUMENT_ID),
        DisplayName(SubtitleCacheTable.COLUMN_DISPLAY_NAME),
        Uri(SubtitleCacheTable.COLUMN_URI),
        RootUri(SubtitleCacheTable.COLUMN_ROOT_URI),
        ModeId(SubtitleCacheTable.COLUMN_MODE_ID),
        VideoId(SubtitleCacheTable.COLUMN_VIDEO_ID)
    }


    class CacheInfo {
        var docId = ""
        var displayName = ""
        var mimeType = ""
        var size = 0L
        var parentId = ""
        var uri = ""
        var rootUri = ""
        var lastModified = 0L
        var modeId = 0L
        var filePath = ""
        var mediaType = ""
        var metadata: MediaMetadata? = null
        val subtitleList = mutableListOf<SubtitleFile>()
    }

}