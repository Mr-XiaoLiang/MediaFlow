package com.lollipop.mediaflow.page.settings

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import com.lollipop.mediaflow.data.source.RemoteProtocols
import com.lollipop.mediaflow.data.source.RemoteSourceProtocol
import com.lollipop.mediaflow.ui.effect.EffectPalette
import com.lollipop.mediaflow.ui.effect.EffectTuning
import com.lollipop.mediaflow.ui.effect.applyEffectBlur
import com.lollipop.mediaflow.ui.effect.readVisualEffectParams
import com.lollipop.mediaflow.ui.home.plainTextStyle
import com.lollipop.mediaflow.ui.theme.DarkThemeColor
import com.lollipop.mediaflow.ui.theme.LightThemeColor
import com.lollipop.mediaflow.ui.theme.MediaFlowTheme
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 来源类型选择（ListDialog 样式）。
 *
 * 列表内容由**协议注册表**驱动：「本地」固定第一项，其后按 [RemoteProtocols.all] 的顺序
 * 列出已注册的远程协议。新增协议只需在注册表登记，本对话框无需改动。
 */
class SourceTypeDialog(
    context: Context,
    private val onLocal: () -> Unit,
    private val onProtocol: (RemoteSourceProtocol) -> Unit
) : BottomSheetDialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            ComposeView(context).apply {
                setContent {
                    MediaFlowTheme {
                        SourceTypeList(
                            onLocal = {
                                onLocal()
                                dismiss()
                            },
                            onProtocol = { protocol ->
                                onProtocol(protocol)
                                dismiss()
                            }
                        )
                    }
                }
            }
        )
        // 与归档选择弹层同一套：独立 Window 用系统背景模糊，底色跟随主题。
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
private fun SourceTypeList(
    onLocal: () -> Unit,
    onProtocol: (RemoteSourceProtocol) -> Unit
) {
    val textColor = currentThemeColor().buttonText
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.remote_source_type_title),
                color = textColor,
                style = plainTextStyle(16.sp),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
            )
        }
        item(key = "local") {
            SourceTypeItem(
                name = stringResource(R.string.remote_source_list_local),
                textColor = textColor,
                onClick = onLocal
            )
        }
        val protocols = RemoteProtocols.all()
        items(items = protocols, key = { it.id }) { protocol ->
            SourceTypeItem(
                name = stringResource(protocol.displayNameRes),
                textColor = textColor,
                onClick = { onProtocol(protocol) }
            )
        }
        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SourceTypeItem(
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
