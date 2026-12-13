package com.lollipop.mediaflow.page.settings

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.ui.effect.EffectPalette
import com.lollipop.mediaflow.ui.effect.EffectTuning
import com.lollipop.mediaflow.ui.effect.applyEffectBlur
import com.lollipop.mediaflow.ui.effect.readVisualEffectParams
import com.lollipop.mediaflow.ui.home.plainTextStyle
import com.lollipop.mediaflow.ui.theme.DarkThemeColor
import com.lollipop.mediaflow.ui.theme.LightThemeColor
import com.lollipop.mediaflow.ui.theme.MediaFlowTheme
import com.lollipop.mediaflow.ui.theme.currentThemeColor
import com.lollipop.mediaflow.upgrade.GithubReleaseInfo

/**
 * 更新包选择（底部列表弹窗）。
 *
 * 样式与 [SourceTypeDialog] 一致：标题 + 文件列表 + 底部留白；
 * Release 中有多个 APK 分包时由用户选择具体下载项。
 */
class UpdatePackageDialog(
    context: Context,
    private val assets: List<GithubReleaseInfo.Assets>,
    private val onSelect: (GithubReleaseInfo.Assets) -> Unit
) : BottomSheetDialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            ComposeView(context).apply {
                setContent {
                    MediaFlowTheme {
                        UpdatePackageList(
                            assets = assets,
                            onSelect = { asset ->
                                onSelect(asset)
                                dismiss()
                            }
                        )
                    }
                }
            }
        )
        val effectParams = readVisualEffectParams()
        window?.applyEffectBlur(EffectTuning.systemBackgroundBlurRadius(effectParams))
        findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(
            EffectPalette.dialogContainerColor(mode = effectParams.mode, base = sheetBaseColor()).toArgb()
        )
    }

    private fun sheetBaseColor(): Color {
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DarkThemeColor.windowBackground else LightThemeColor.windowBackground
    }
}

@Composable
private fun UpdatePackageList(
    assets: List<GithubReleaseInfo.Assets>,
    onSelect: (GithubReleaseInfo.Assets) -> Unit
) {
    val textColor = currentThemeColor().buttonText
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.title_select_update_package),
                color = textColor,
                style = plainTextStyle(16.sp),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
            )
        }
        items(items = assets, key = { it.url }) { asset ->
            UpdatePackageItem(
                name = asset.name,
                textColor = textColor,
                onClick = { onSelect(asset) }
            )
        }
        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun UpdatePackageItem(
    name: String,
    textColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            color = textColor,
            style = plainTextStyle(17.sp)
        )
    }
}
