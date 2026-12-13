package com.lollipop.mediaflow.page.remote

import android.view.Gravity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.common.MediaSort
import com.lollipop.mediaflow.data.local.MediaInfo
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.sizeFormat
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.RemoteMediaBackend
import com.lollipop.mediaflow.data.source.forBrowse
import com.lollipop.mediaflow.tools.Preferences
import com.lollipop.mediaflow.ui.effect.FloatingButtonHeight
import com.lollipop.mediaflow.ui.effect.FloatingButtonIconPadding
import com.lollipop.mediaflow.ui.effect.FloatingButtonShape
import com.lollipop.mediaflow.ui.effect.FloatingButtonWidth
import com.lollipop.mediaflow.ui.effect.FloatingSurfaceElevation
import com.lollipop.mediaflow.ui.effect.effectSurfaceFromContext
import com.lollipop.mediaflow.ui.home.CardPlaceholderIconSize
import com.lollipop.mediaflow.ui.home.MediaCardTag
import com.lollipop.mediaflow.ui.home.RemoteFolderCard
import com.lollipop.mediaflow.ui.home.plainTextStyle
import com.lollipop.mediaflow.ui.home.sortIconRes
import com.lollipop.mediaflow.ui.home.menu.ComposePopupMenu
import com.lollipop.mediaflow.ui.home.menu.ComposePopupMenuAnchor
import com.lollipop.mediaflow.ui.home.menu.ComposePopupMenuState
import com.lollipop.mediaflow.ui.home.menu.rememberComposePopupMenu
import com.lollipop.mediaflow.ui.image.MediaImage
import com.lollipop.mediaflow.ui.theme.currentThemeColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 顶栏高度（胶囊 36dp + 上下余量）。 */
private val TopBarHeight = 44.dp

/** 卡片目标宽度（与首页同一口径）。 */
private const val CARD_WIDTH_DP = 150F
private const val MIN_COLUMN_COUNT = 1
private const val MAX_COLUMN_COUNT = 5

/** 名称胶囊的最大宽度，避免长文件夹名把顶栏撑满。 */
private val NameCapsuleMaxWidth = 200.dp

/**
 * 远程详情页内容：顶栏（返回 / 文件夹名 / 排序）+ 全屏多列列表 + 下拉刷新。
 *
 * 数据来自 [RemoteMediaBackend] 的目录快照；排序与播放列表共用来源级的同一份 `sort`，
 * 因此播放顺序天然与页面一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteBrowseScreen(
    innerPadding: PaddingValues,
    backend: RemoteMediaBackend,
    path: String,
    mediaType: MediaType,
    autoPlay: String?,
    onPathChange: (String) -> Unit,
    onAutoPlayConsumed: () -> Unit,
    onPlay: (MediaType, Int) -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeColor = currentThemeColor()
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val folder = backend.folder(path).value
    val sort = backend.sort.value
    // 与首页入口分页一致：文件夹始终展示，媒体只保留该分页的类型。
    val entries = remember(folder, sort, mediaType) {
        folder.entries
            .filter { entry ->
                when (entry) {
                    is RemoteEntry.Folder -> true
                    is RemoteEntry.Media -> entry.media.mediaType == mediaType
                }
            }
            .forBrowse(sort)
    }

    val showSize by remember { Preferences.isDisplaySizeInList.state }
    val showLabel by remember { Preferences.isDisplayLabelInList.state }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columnCount = remember(screenWidthDp) {
        ((screenWidthDp / CARD_WIDTH_DP) + 0.5F).toInt().coerceIn(MIN_COLUMN_COUNT, MAX_COLUMN_COUNT)
    }
    val slotWidthPx = remember(screenWidthDp, columnCount, density) {
        with(density) { (screenWidthDp.toFloat() / columnCount).dp.roundToPx() }
    }

    // 进入 / 切换目录：缓存优先，未加载才联网。
    LaunchedEffect(backend, path) {
        backend.ensureLoaded(context, path)
    }

    // 首页点击视频 / 图片：目录就绪后自动拉起播放页（只消费一次）。
    LaunchedEffect(autoPlay, folder.version) {
        val target = autoPlay ?: return@LaunchedEffect
        if (folder.version < 0) {
            return@LaunchedEffect
        }
        val media = (entries.firstOrNull { it.id == target } as? RemoteEntry.Media)?.media
        if (media == null) {
            onAutoPlayConsumed()
            return@LaunchedEffect
        }
        val index = backend.mediaOf(path, media.mediaType)
            .indexOfFirst { it.mediaId == media.mediaId }
        if (index < 0) {
            onAutoPlayConsumed()
            return@LaunchedEffect
        }
        onAutoPlayConsumed()
        onPlay(media.mediaType, index)
    }

    val goUp: () -> Unit = {
        val parent = backend.parentOf(path)
        if (parent != null) {
            onPathChange(parent)
        } else {
            onFinish()
        }
    }

    BackHandler(enabled = backend.parentOf(path) != null) { goUp() }

    val topInset = innerPadding.calculateTopPadding()
    val startInset = innerPadding.calculateStartPadding(layoutDirection)
    val endInset = innerPadding.calculateEndPadding(layoutDirection)
    val bottomInset = innerPadding.calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeColor.windowBackground)
    ) {
        PullToRefreshBox(
            isRefreshing = folder.isLoading,
            onRefresh = {
                scope.launch { backend.load(context, path, force = true) }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = startInset + 4.dp,
                    end = endInset + 4.dp,
                    top = topInset + TopBarHeight + 8.dp,
                    bottom = bottomInset + 72.dp
                )
            ) {
                items(items = entries, key = { it.id }) { entry ->
                    when (entry) {
                        is RemoteEntry.Folder -> RemoteFolderCard(
                            name = entry.name,
                            onClick = { onPathChange(entry.id) }
                        )

                        is RemoteEntry.Media -> BrowseMediaCard(
                            media = entry.media,
                            slotWidthPx = slotWidthPx,
                            showLabel = showLabel,
                            showSize = showSize,
                            onClick = {
                                val index = backend.mediaOf(path, entry.media.mediaType)
                                    .indexOfFirst { it.mediaId == entry.media.mediaId }
                                if (index >= 0) {
                                    onPlay(entry.media.mediaType, index)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 顶栏：返回胶囊 + 文件夹名胶囊
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = startInset + 12.dp, top = topInset + 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackCapsule(onClick = goUp)
            key(path) {
                FolderNameCapsule(
                    backend = backend,
                    path = path,
                    onPathChange = onPathChange
                )
            }
        }

        // 排序胶囊
        SortCapsule(
            backend = backend,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = endInset + 12.dp, top = topInset + 8.dp)
        )

        // 空 / 加载 / 错误占位（仅在无条目时）
        if (entries.isEmpty()) {
            val statusText = when {
                folder.error != null -> stringResource(R.string.remote_source_load_failed)
                folder.isLoading -> stringResource(R.string.remote_source_loading)
                folder.version >= 0 -> stringResource(R.string.remote_source_empty_folder)
                else -> stringResource(R.string.remote_source_loading)
            }
            val retryable = folder.error != null && !folder.isLoading
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
                    .then(
                        if (retryable) {
                            Modifier.clickable {
                                scope.launch { backend.load(context, path, force = true) }
                            }
                        } else {
                            Modifier
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = statusText,
                    color = themeColor.buttonText,
                    style = plainTextStyle(15.sp)
                )
                if (retryable) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.remote_source_retry),
                        color = themeColor.buttonText,
                        style = plainTextStyle(14.sp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/** WebDAV 浏览页媒体卡片：固定 1:1，远程项缺少外部尺寸时不会造成网格错位。 */
@Composable
private fun BrowseMediaCard(
    media: LMedia,
    slotWidthPx: Int,
    showLabel: Boolean,
    showSize: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var metadata by remember(media) {
        mutableStateOf((media as? MediaInfo.File)?.metadata)
    }
    DisposableEffect(media) {
        media.loadMetadata(context) { result ->
            metadata = result
        }
        onDispose { }
    }

    val thumbnailSize = remember(slotWidthPx, density) {
        val paddingPx = BrowseCardPadding.value * density.density
        val side = (slotWidthPx - paddingPx * 2F).roundToInt().coerceAtLeast(1)
        IntSize(side, side)
    }
    val duration = metadata?.durationFormat ?: ""
    val sizeText = remember(media.size) { media.sizeFormat }
    val themeColor = currentThemeColor()
    val imageModel = media.imageModel

    Box(
        modifier = Modifier
            .padding(BrowseCardPadding)
            .fillMaxWidth()
            .aspectRatio(1F)
            .clip(RoundedCornerShape(12.dp))
            .background(themeColor.buttonMask)
            .clickable(onClick = onClick)
    ) {
        if (imageModel != null) {
            MediaImage(
                data = imageModel,
                contentDescription = media.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetSize = thumbnailSize,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    tint = themeColor.buttonText,
                    modifier = Modifier.size(CardPlaceholderIconSize)
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End,
        ) {
            if (media.mediaType == MediaType.Video && duration.isNotEmpty()) {
                MediaCardTag(text = duration, fontWeight = FontWeight.Medium)
            }
            if (showSize && sizeText.isNotEmpty()) {
                MediaCardTag(text = sizeText)
            }
            if (showLabel) {
                MediaCardTag(
                    text = media.name,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** 卡片四周内边距，与首页 / 文件夹卡片保持一致。 */
private val BrowseCardPadding = 4.dp

@Composable
private fun BackCapsule(onClick: () -> Unit) {
    val themeColor = currentThemeColor()
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = stringResource(R.string.content_desc_back),
        modifier = Modifier
            .size(width = FloatingButtonWidth, height = FloatingButtonHeight)
            .effectSurfaceFromContext(
                shape = FloatingButtonShape,
                fallbackColor = themeColor.buttonBackground,
                shadowElevation = FloatingSurfaceElevation,
            )
            .clickable(onClick = onClick)
            .padding(FloatingButtonIconPadding),
        tint = themeColor.buttonText,
    )
}

@Composable
private fun FolderNameCapsule(
    backend: RemoteMediaBackend,
    path: String,
    onPathChange: (String) -> Unit,
) {
    val themeColor = currentThemeColor()
    val density = LocalDensity.current
    val ancestors = remember(backend, path) { backend.ancestorsOf(path) }
    val menuState = remember(ancestors) {
        ComposePopupMenuState(
            ComposePopupMenu.Builder(density).apply {
                ancestors.forEach { ancestor ->
                    addMenu(
                        tag = ancestor,
                        title = folderNameOf(backend, ancestor),
                        iconRes = 0
                    )
                }
                gravity(Gravity.START)
            }.build()
        )
    }
    ComposePopupMenuAnchor(state = menuState) {
        Box(
            modifier = Modifier
                .height(FloatingButtonHeight)
                .effectSurfaceFromContext(
                    shape = FloatingButtonShape,
                    fallbackColor = themeColor.buttonBackground,
                    shadowElevation = FloatingSurfaceElevation,
                )
                .clickable { menuState.show() }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = folderNameOf(backend, path),
                color = themeColor.buttonText,
                style = plainTextStyle(14.sp),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = NameCapsuleMaxWidth)
            )
        }
    }
}

@Composable
private fun SortCapsule(
    backend: RemoteMediaBackend,
    modifier: Modifier = Modifier,
) {
    val themeColor = currentThemeColor()
    val sort = backend.sort.value
    val menuState = rememberComposePopupMenu { builder ->
        MediaSort.browseOptions.forEach { option ->
            builder.addMenu(
                tag = option.key,
                titleRes = sortTitleRes(option),
                iconRes = sortIconRes(option)
            )
        }
        builder.gravity(Gravity.END)
        builder.onClick { item ->
            MediaSort.findByKey(item.tag)?.let { backend.setSort(it) }
        }
    }
    Box(
        modifier = modifier
            .size(width = FloatingButtonWidth, height = FloatingButtonHeight)
            .effectSurfaceFromContext(
                shape = CircleShape,
                fallbackColor = themeColor.buttonBackground,
                shadowElevation = FloatingSurfaceElevation,
            )
    ) {
        ComposePopupMenuAnchor(state = menuState) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { menuState.show() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(sortIconRes(sort)),
                    contentDescription = stringResource(R.string.content_desc_sort),
                    tint = themeColor.buttonText,
                    modifier = Modifier
                        .size(24.dp)
                )
            }
        }
    }
}

/** 文件夹展示名：根用来源别名，其余取末段名称。 */
private fun folderNameOf(backend: RemoteMediaBackend, path: String): String {
    if (path == backend.rootPath) {
        return backend.alias.ifBlank { backend.nameOf(path) }
    }
    val name = backend.nameOf(path)
    return name.ifBlank { backend.alias }
}

private fun sortTitleRes(sort: MediaSort): Int {
    return when (sort) {
        MediaSort.NameAsc -> R.string.sort_text_asc
        MediaSort.NameDesc -> R.string.sort_text_desc
        MediaSort.DateAsc -> R.string.sort_date_asc
        MediaSort.DateDesc -> R.string.sort_date_desc
        MediaSort.Random -> R.string.sort_random
    }
}
