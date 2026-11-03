package com.example.notificationhistory.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * 电池优化（Doze / 后台限制）白名单相关工具。
 *
 * [android.service.notification.NotificationListenerService] 由系统绑定，
 * 但应用一旦被划入「受限」的电池优化分组，系统会限制其后台运行，
 * 通知事件可能延迟甚至不再回调，表现为「漏录」。
 * 因此设置页提供一个把本应用加入「不优化」白名单的入口。
 *
 * 说明：REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 属于应用商店审核敏感权限，
 * 本项目通过 GitHub Releases 分发，不涉及商店政策限制。
 */
object BatteryOptimization {

    private const val TAG = "BatteryOptimization"

    /**
     * 是否已关闭电池优化（即已在「不优化」白名单内）。
     * 系统不提供该能力时返回 true，避免误引导用户去做无效操作。
     */
    fun isIgnoring(context: Context): Boolean = runCatching {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return@runCatching true
        powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }.onFailure { Log.w(TAG, "读取电池优化状态失败", it) }
        .getOrDefault(false)

    /**
     * 依次尝试：系统「是否允许不受电池优化限制」弹窗 -> 系统电池优化列表 -> 应用详情页。
     * 已加入白名单时直接打开列表页，便于用户复核其他设置。
     * @return 是否成功跳转
     */
    fun openSettings(activity: Activity): Boolean {
        val packageUri = Uri.fromParts("package", activity.packageName, null)
        val intents = buildList {
            if (!isIgnoring(activity)) {
                add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(packageUri))
            }
            add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }

        for (intent in intents) {
            try {
                activity.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "系统设置页不可用: ${intent.action}")
            } catch (e: SecurityException) {
                Log.w(TAG, "无权打开系统设置页: ${intent.action}")
            }
        }
        return false
    }
}
