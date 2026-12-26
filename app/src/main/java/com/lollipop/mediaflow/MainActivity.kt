package com.lollipop.mediaflow

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import com.lollipop.mediaflow.tools.BiometricAuthHelper
import androidx.compose.runtime.snapshotFlow
import com.lollipop.mediaflow.data.SourceLoader
import com.lollipop.mediaflow.data.local.MediaDirectoryTree
import com.lollipop.mediaflow.data.source.MediaBackends
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.RemoteSourceStore
import com.lollipop.mediaflow.data.source.SourceId
import com.lollipop.mediaflow.page.archive.ArchiveRenameActivity
import com.lollipop.mediaflow.page.remote.RemoteBrowseActivity
import com.lollipop.mediaflow.page.settings.PreferencesActivity
import com.lollipop.mediaflow.page.settings.SourceManagerActivity
import com.lollipop.mediaflow.page.sort.SortAssistantActivity
import com.lollipop.mediaflow.page.tools.VideoDuplicateFinderActivity
import com.lollipop.mediaflow.page.waveform.WaveformParseActivity
import com.lollipop.mediaflow.tools.MediaIndex
import com.lollipop.mediaflow.tools.LocalNetworkPermission
import com.lollipop.mediaflow.tools.MediaPlayLauncher
import com.lollipop.mediaflow.tools.Preferences
import com.lollipop.mediaflow.tools.PrivacyLock
import com.lollipop.mediaflow.upgrade.AppUpdateCenter
import com.lollipop.mediaflow.ui.BasicComposeActivity
import com.lollipop.mediaflow.ui.DirectoryChooseDialog
import com.lollipop.mediaflow.ui.HomePage
import com.lollipop.mediaflow.ui.home.HomeGuide
import com.lollipop.mediaflow.ui.home.HomePageActions
import com.lollipop.mediaflow.ui.home.HomeScreen
import com.lollipop.mediaflow.ui.home.HomeScrollBus
import com.lollipop.mediaflow.ui.home.menu.HomeMenuKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 首页宿主：纯 Compose 内容（[HomeScreen]）。
 * 保留 AppCompatActivity 是为了继续使用 supportFragmentManager 承载文件夹选择对话框。
 */
class MainActivity : BasicComposeActivity(), HomePageActions,
    DirectoryChooseDialog.OnFolderClickListener {

    /** 首页自行处理 insets（Pager 需铺满整屏），因此不套 Scaffold。 */
    override val useScaffold: Boolean = false

    private var currentPage = HomePage.PublicVideo

    private var folderTargetPage: HomePage? = null

    private var isPrivacyLockBiometric = false

    private val privateLockController = PrivacyLock.controller(::filterPrivacyLock)

    /**
     * 本地网络权限：Android 16+ 访问局域网内的远程来源需要该运行时权限。
     * 授予后强制重建来源实例，让之前挂起的连接改为重新发起。
     */
    private val localNetworkLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            lifecycleScope.launch {
                RemoteSourceStore.reload(this@MainActivity)
            }
        }
    }

    private val playLauncher by lazy {
        MediaPlayLauncher { result ->
            if (result != null) {
                onPlayResult(result)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playLauncher.register(this)
        ensureLocalNetworkPermission()
        checkUpdate()
    }

    @Composable
    override fun Content(innerPadding: PaddingValues) {
        // 特效上下文（ProvideVisualEffect）与页面级浮层宿主（OverlayHost）
        // 由 [BasicComposeActivity] 统一提供，页面无需重复搭建。
        // 首页引导套在最外层，使遮罩可以覆盖整页（判定与落盘都在 HomeGuide 内部）
        HomeGuide {
            HomeScreen(actions = this)
        }
    }

    override fun onResume() {
        super.onResume()
        isPrivacyLockBiometric = PrivacyLock.isPrivateLockBiometric(this)
    }

    /** 存在远程来源且尚未授权时申请一次（无远程来源则完全不打扰）。 */
    private fun ensureLocalNetworkPermission() {
        if (LocalNetworkPermission.isGranted(this)) {
            return
        }
        lifecycleScope.launch {
            val hasRemote = snapshotFlow { RemoteSourceStore.sources.value.isNotEmpty() }
                .first { it }
            if (!hasRemote || LocalNetworkPermission.isGranted(this@MainActivity)) {
                return@launch
            }
            localNetworkLauncher.launch(LocalNetworkPermission.PERMISSION)
        }
    }

    private fun checkUpdate() {
        // 统一入口：首页与设置页共享同一个更新中心，内部保证只请求一次
        AppUpdateCenter.checkIfNeeded()
    }

    private fun onPlayResult(index: MediaIndex) {
        HomeScrollBus.request(
            page = HomePage.findPage(index.visibility, index.type),
            position = index.position
        )
    }

    override fun onMediaClick(page: HomePage, index: Int) {
        currentPage = page
        openPlayPage(index = index)
    }

    override fun onSloganLongClick(page: HomePage) {
        currentPage = page
        if (PrivacyLock.isLocked && Preferences.isPrivateLockBySecretOnly.get()) {
            // 仅暗码模式：长按不再进入隐私模式，避免误触；退出（上锁）不受限制
            return
        }
        privateLockController.requestToggle()
    }

    override fun onFolderSelect(page: HomePage) {
        currentPage = page
        folderTargetPage = page
        DirectoryChooseDialog.create(page.visibility, page.mediaType)
            .show(supportFragmentManager, "DirectoryChooseDialog")
    }

    override fun onAddSource(page: HomePage) {
        currentPage = page
        SourceManagerActivity.start(this, visibility = page.visibility)
    }

    override fun onRemoteRootClick(page: HomePage, sourceId: SourceId) {
        currentPage = page
        RemoteBrowseActivity.start(this, sourceId, mediaType = page.mediaType)
    }

    override fun onRemoteEntryClick(page: HomePage, sourceId: SourceId, entry: RemoteEntry) {
        currentPage = page
        when (entry) {
            is RemoteEntry.Folder -> RemoteBrowseActivity.start(
                context = this,
                sourceId = sourceId,
                mediaType = page.mediaType,
                path = entry.id
            )

            is RemoteEntry.Media -> RemoteBrowseActivity.start(
                context = this,
                sourceId = sourceId,
                mediaType = page.mediaType,
                autoPlay = entry.id
            )
        }
    }

    override fun onMenuAction(page: HomePage, tag: String) {
        currentPage = page
        when (tag) {
            HomeMenuKeys.SOURCE_MANAGER -> {
                SourceManagerActivity.start(this, visibility = page.visibility)
            }

            HomeMenuKeys.PREFERENCES -> {
                PreferencesActivity.start(this)
            }

            HomeMenuKeys.VIDEO_DUPLICATE -> {
                VideoDuplicateFinderActivity.start(this, page = page)
            }

            HomeMenuKeys.WAVEFORM_PARSE -> {
                WaveformParseActivity.start(this)
            }

            HomeMenuKeys.ARCHIVE_RENAME -> {
                ArchiveRenameActivity.start(this)
            }

            HomeMenuKeys.SORT_ASSISTANT -> {
                SortAssistantActivity.start(this, page)
            }

            else -> {
                // Debug 等其它入口暂未绑定动作
            }
        }
    }

    private fun openPlayPage(index: Int = 0) {
        playLauncher.launch(
            visibility = currentPage.visibility,
            type = currentPage.mediaType,
            position = index
        )
    }

    private fun filterPrivacyLock(locked: Boolean, callback: (Boolean) -> Unit) {
        if (!isPrivacyLockBiometric) {
            // 关闭的情况下，或者不支持的情况下，就不验证了
            callback(locked)
            return
        }
        if (locked) {
            // 锁定不需要验证
            callback(true)
            return
        }
        // 否则就经过验证
        BiometricAuthHelper.authenticate(
            activity = this,
            title = getString(R.string.title_biometric_auth),
            subtitle = getString(R.string.app_name)
        ) {
            if (it is BiometricAuthHelper.AuthResult.Success) {
                callback(locked)
            }
        }
    }

    override fun onFolderClick(folder: MediaDirectoryTree?) {
        val page = folderTargetPage ?: currentPage
        folderTargetPage = null
        val state = page.localState
        // 只是变更范围筛选，重新投影即可（fill 从缓存筛选，不做扫描）
        state.setScopeId(folder?.id ?: "")
        lifecycleScope.launch {
            SourceLoader.Local.fill(this@MainActivity, state)
        }
    }

}
