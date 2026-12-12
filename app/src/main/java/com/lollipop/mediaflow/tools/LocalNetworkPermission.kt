package com.lollipop.mediaflow.tools

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * 本地网络访问权限（Android 16 / API 36 起为运行时权限）。
 *
 * 远程来源（WebDAV 等）通常部署在局域网内（如 `192.168.x.x`）。目标 SDK 达到 36 后，
 * 访问局域网地址需要 `ACCESS_LOCAL_NETWORK`，否则连接会一直挂起到超时
 * （表现为「加载失败」而不是明确的权限错误）。
 *
 * 低版本系统没有该权限，[isRequired] 为 false，调用方直接放行。
 */
object LocalNetworkPermission {

    const val PERMISSION: String = "android.permission.ACCESS_LOCAL_NETWORK"

    /** Android 16（API 36）起引入该权限。 */
    private const val MIN_SDK = 36

    /** 当前系统是否需要该权限。 */
    fun isRequired(): Boolean {
        return Build.VERSION.SDK_INT >= MIN_SDK
    }

    /** 是否已授予（不需要该权限时恒为 true）。 */
    fun isGranted(context: Context): Boolean {
        if (!isRequired()) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            PERMISSION
        ) == PackageManager.PERMISSION_GRANTED
    }
}
