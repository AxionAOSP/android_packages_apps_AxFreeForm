/*
 * Copyright (C) 2025-2026 AxionOS
 * Copyright (C) 2026 SaiKrishna1504
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.axion.freeform.util

import android.Manifest
import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.app.axfreeform.AxFreeformManager
import android.app.WindowConfiguration
import android.app.contextualsearch.ContextualSearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.LauncherApps
import android.content.res.ThemeEngine
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.hardware.input.InputManager
import android.hardware.input.IInputManager
import android.os.ServiceManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserHandle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.AxFreeformWindowingHelper
import android.view.WindowManager
import com.android.internal.app.AssistUtils
import com.android.internal.util.ScreenshotHelper
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.AppInfo
import com.android.axion.platform.AxPlatformClient
import com.android.axion.platform.AxPlatformFeature
import com.android.axion.freeform.R
import com.android.axion.freeform.activity.V3SettingsActivity
import com.android.axion.freeform.freeform.domain.FreeformLauncher
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.service.FreeformMonitorService

data class SettingInfo(
    val type: Int = TYPE_APP,
    val packageName: String = "",
    val activityName: String = "",
    val label: String = "",
    val toolId: Int = 0,
    val contactId: Long = 0L,
    val phoneNumber: String = "",
    var position: Int = 0,
    var isSelected: Boolean = false,
    var edgeShortcutType: Int = TYPE_APP
) {
    companion object {
        const val TYPE_APP = 0
        const val TYPE_TOOL = 1
        const val TYPE_CONTACT = 2
        const val TYPE_ALL_APPS = 3

        const val TOOL_SCREENSHOT = 50
        const val TOOL_SCREEN_RECORD = 51
        const val TOOL_PARTIAL_SCREENSHOT = 52
        const val TOOL_TRANSLATE = 53
        const val TOOL_SWITCH_LAST_APP = 57
        const val TOOL_RECENT_CALLS = 63
        const val TOOL_HOME = 68
        const val TOOL_SETTINGS = 74
    }

    fun toStorageToken(): String {
        return "$type|$packageName|$activityName|$toolId|$contactId|$phoneNumber|$label"
    }

    fun uniqueKey(): String {
        return when (type) {
            TYPE_TOOL -> "tool:$toolId"
            TYPE_CONTACT -> "contact:$contactId:$phoneNumber"
            else -> "app:$packageName/$activityName"
        }
    }
}

object FreeformUtils {
    private const val TAG = "FreeformUtils"
    const val MAX_SHORTCUT_COUNT = 12
    const val DEFAULT_SHORTCUT_COUNT = 6

    private val DEFAULT_PACKAGES = listOf(
        "com.android.settings",
        "com.google.android.calculator",
        "com.android.calculator2",
        "com.android.chrome",
        "org.lineageos.etar",
        "com.google.android.apps.messaging",
        "com.android.messaging",
        "com.android.gallery3d",
        "com.google.android.youtube"
    )

    fun setSidebarEnabled(context: Context, enabled: Boolean) {
        SettingsProvider.setSidebarEnabled(context, enabled)
        val intent = Intent(context, FreeformMonitorService::class.java).apply {
            action = if (enabled) {
                AxFreeformManager.ACTION_SHOW_SIDEBAR
            } else {
                AxFreeformManager.ACTION_HIDE_SIDEBAR
            }
        }
        runCatching {
            context.startServiceAsUser(intent, UserHandle.CURRENT)
        }.onFailure {
            Log.e(TAG, "Failed to update FreeformMonitorService", it)
        }
    }

    fun vibrateIfEnabled(context: Context, durationMs: Long = 24L) {
        if (!SettingsProvider.isGestureVibrationEnabled(context)) return
        runCatching {
            val vibrator = context.getSystemService(Vibrator::class.java)
            vibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    fun getAvailableTools(context: Context): List<SettingInfo> {
        return listOf(
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_SCREENSHOT,
                packageName = "tool:screenshot",
                label = context.getString(R.string.tool_screenshot),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_PARTIAL_SCREENSHOT,
                packageName = "tool:partial_screenshot",
                label = context.getString(R.string.tool_partial_screenshot),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_TRANSLATE,
                packageName = "tool:translate",
                label = context.getString(R.string.tool_translate),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_SCREEN_RECORD,
                packageName = "tool:screen_record",
                label = context.getString(R.string.tool_screen_record),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_SWITCH_LAST_APP,
                packageName = "tool:switch_last_app",
                label = context.getString(R.string.tool_switch_last_app),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_RECENT_CALLS,
                packageName = "tool:recent_calls",
                label = context.getString(R.string.tool_recent_calls),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_HOME,
                packageName = "tool:home",
                label = context.getString(R.string.tool_home),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            ),
            SettingInfo(
                type = SettingInfo.TYPE_TOOL,
                toolId = SettingInfo.TOOL_SETTINGS,
                packageName = "tool:settings",
                label = context.getString(R.string.tool_settings),
                edgeShortcutType = SettingInfo.TYPE_TOOL
            )
        )
    }

    fun getInstalledLauncherApps(context: Context, appHelper: AppHelper): List<SettingInfo> {
        val cached = appHelper.loadAppsCached()
        if (cached.isNotEmpty()) {
            return buildAppShortcutsFromCache(cached)
        }
        queryLauncherApps(context)?.let { return it }
        return queryPackageManagerLauncherApps(context)
    }

    private fun buildAppShortcutsFromCache(cached: List<AppInfo>): List<SettingInfo> {
        val result = ArrayList<SettingInfo>(cached.size)
        val seen = HashSet<String>(cached.size * 2)
        for (app in cached) {
            if (AxFreeformWindowingHelper.isPackageBlacklisted(app.packageName)) continue
            if (!seen.add(app.iconKey)) continue
            result.add(
                SettingInfo(
                    type = SettingInfo.TYPE_APP,
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    edgeShortcutType = SettingInfo.TYPE_APP
                )
            )
        }
        return result
    }

    private fun queryLauncherApps(context: Context): List<SettingInfo>? {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return null
        val activities = runCatching {
            launcherApps.getActivityList(null, UserHandle.of(UserHandle.myUserId()))
        }.getOrNull()
        if (activities.isNullOrEmpty()) return null
        val result = ArrayList<SettingInfo>()
        val seen = HashSet<String>()
        for (info in activities) {
            val cn = info.componentName ?: continue
            val pkg = cn.packageName ?: continue
            if (AxFreeformWindowingHelper.isPackageBlacklisted(pkg)) continue
            if (!seen.add("$pkg/${cn.className}")) continue
            result.add(
                SettingInfo(
                    type = SettingInfo.TYPE_APP,
                    packageName = pkg,
                    activityName = cn.className ?: "",
                    label = info.label?.toString() ?: pkg,
                    edgeShortcutType = SettingInfo.TYPE_APP
                )
            )
        }
        result.sortBy { it.label.lowercase() }
        return result
    }

    private fun queryPackageManagerLauncherApps(context: Context): List<SettingInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val result = ArrayList<SettingInfo>()
        val seen = HashSet<String>()
        for (ri in pm.queryIntentActivities(mainIntent, 0)) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (AxFreeformWindowingHelper.isPackageBlacklisted(pkg)) continue
            if (!seen.add("$pkg/${ai.name}")) continue
            result.add(
                SettingInfo(
                    type = SettingInfo.TYPE_APP,
                    packageName = pkg,
                    activityName = ai.name ?: "",
                    label = ri.loadLabel(pm)?.toString() ?: pkg,
                    edgeShortcutType = SettingInfo.TYPE_APP
                )
            )
        }
        result.sortBy { it.label.lowercase() }
        return result
    }

    fun getAvailableContacts(context: Context): List<SettingInfo> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val list = ArrayList<SettingInfo>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = HashSet<Long>()
                while (cursor.moveToNext() && list.size < 50) {
                    val cid = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    if (!seen.add(cid)) continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx) ?: "" else ""
                    if (name.isNotBlank() && num.isNotBlank()) {
                        list.add(
                            SettingInfo(
                                type = SettingInfo.TYPE_CONTACT,
                                contactId = cid,
                                phoneNumber = num,
                                packageName = "contact:$cid",
                                label = name,
                                edgeShortcutType = SettingInfo.TYPE_CONTACT
                            )
                        )
                    }
                }
            }
        }
        return list
    }

    private const val PINNED_EMPTY_SENTINEL = "NONE"

    fun loadSelectedShortcuts(context: Context, appHelper: AppHelper): List<SettingInfo> {
        val raw = SettingsProvider.getPinnedItemsRaw(context)
        if (raw != null) {
            if (raw.isBlank() || raw == PINNED_EMPTY_SENTINEL) {
                return emptyList()
            }
            val parsed = parsePinnedShortcuts(raw)
            if (parsed.isEmpty()) {
                return emptyList()
            }
            val visiblePkgs = appHelper.getVisiblePackagesCached()
            val filtered = parsed.filter { item ->
                item.type != SettingInfo.TYPE_APP ||
                    visiblePkgs.isEmpty() ||
                    item.packageName in visiblePkgs
            }
            return filtered.take(MAX_SHORTCUT_COUNT)
        }
        val installed = getInstalledLauncherApps(context, appHelper)
        val result = loadLegacyPinnedShortcuts(context, installed)
            .ifEmpty { buildDefaultShortcuts(context, installed) }
        saveSelectedShortcuts(context, result)
        return result
    }

    private fun parsePinnedShortcuts(raw: String): List<SettingInfo> {
        return raw.split(";").mapNotNull { token ->
            val parts = token.split("|")
            if (parts.size < 7) return@mapNotNull null
            val type = parts[0].toIntOrNull() ?: SettingInfo.TYPE_APP
            SettingInfo(
                type = type,
                packageName = parts[1],
                activityName = parts[2],
                toolId = parts[3].toIntOrNull() ?: 0,
                contactId = parts[4].toLongOrNull() ?: 0L,
                phoneNumber = parts[5],
                label = parts[6],
                isSelected = true,
                edgeShortcutType = type
            )
        }
    }

    private fun loadLegacyPinnedShortcuts(
        context: Context,
        installed: List<SettingInfo>
    ): List<SettingInfo> {
        val legacyPinned = Settings.Secure.getStringForUser(
            context.contentResolver,
            "edge_launcher_pinned_apps",
            UserHandle.USER_CURRENT
        )
        if (legacyPinned.isNullOrBlank()) return emptyList()
        val result = ArrayList<SettingInfo>()
        for (pkg in legacyPinned.split(",").map { it.trim() }.filter { it.isNotEmpty() }) {
            val match = installed.firstOrNull { it.packageName == pkg } ?: continue
            result.add(match.copy(position = result.size, isSelected = true))
        }
        return result
    }

    private fun buildDefaultShortcuts(
        context: Context,
        installed: List<SettingInfo>
    ): List<SettingInfo> {
        val result = ArrayList<SettingInfo>()
        val screenshotTool = getAvailableTools(context).first()
        result.add(screenshotTool.copy(position = 0, isSelected = true))
        for (pkg in DEFAULT_PACKAGES) {
            if (result.size >= DEFAULT_SHORTCUT_COUNT) break
            val match = installed.firstOrNull { it.packageName == pkg } ?: continue
            if (result.none { it.packageName == match.packageName }) {
                result.add(match.copy(position = result.size, isSelected = true))
            }
        }
        for (app in installed) {
            if (result.size >= DEFAULT_SHORTCUT_COUNT) break
            if (result.none { it.packageName == app.packageName }) {
                result.add(app.copy(position = result.size, isSelected = true))
            }
        }
        return result
    }

    fun saveSelectedShortcuts(context: Context, items: List<SettingInfo>) {
        val limited = items.take(MAX_SHORTCUT_COUNT)
        val raw = if (limited.isEmpty()) {
            PINNED_EMPTY_SENTINEL
        } else {
            limited.joinToString(";") { it.toStorageToken() }
        }
        SettingsProvider.setPinnedItemsRaw(context, raw)
    }

    fun getRecentAppShortcuts(
        context: Context,
        appHelper: AppHelper,
        excludePackages: Set<String>,
        maxCount: Int = 3
    ): List<SettingInfo> {
        if (!SettingsProvider.isRecentAppsEnabled(context)) return emptyList()
        val result = ArrayList<SettingInfo>()
        runCatching {
            val tasks = ActivityTaskManager.getService().getTasks(15, false, false, Display.DEFAULT_DISPLAY)
            val pm = context.packageManager
            val visiblePkgs = appHelper.getVisiblePackagesCached()
            val seen = HashSet<String>(excludePackages)
            for (task in tasks) {
                if (result.size >= maxCount) break
                val winCfg = task.configuration.windowConfiguration
                if (winCfg.activityType != WindowConfiguration.ACTIVITY_TYPE_STANDARD) continue
                if (winCfg.windowingMode == WindowConfiguration.WINDOWING_MODE_FREEFORM) continue
                val top = task.topActivity ?: task.baseActivity ?: continue
                val pkg = top.packageName ?: continue
                if (AxFreeformWindowingHelper.isPackageBlacklisted(pkg)) continue
                if (visiblePkgs.isNotEmpty() && pkg !in visiblePkgs) continue
                if (!seen.add(pkg)) continue
                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
                val label = pm.getApplicationLabel(appInfo)?.toString() ?: pkg
                result.add(
                    SettingInfo(
                        type = SettingInfo.TYPE_APP,
                        packageName = pkg,
                        activityName = top.className ?: "",
                        label = label,
                        edgeShortcutType = SettingInfo.TYPE_APP
                    )
                )
            }
        }
        return result
    }

    fun executeShortcut(
        context: Context,
        item: SettingInfo,
        appHelper: AppHelper,
        freeformLauncher: FreeformLauncher? = null,
        startRect: android.graphics.Rect? = null,
        onCollapseSidebar: () -> Unit
    ) {
        onCollapseSidebar()
        when (item.type) {
            SettingInfo.TYPE_APP -> {
                when (SettingsProvider.getLaunchMode(context)) {
                    1 -> launchAppFullscreen(context, item.packageName, item.activityName)
                    2 -> {
                        val act = item.activityName.ifBlank {
                            context.packageManager.getLaunchIntentForPackage(item.packageName)
                                ?.component?.className ?: ""
                        }
                        appHelper.launchAsBubble(item.packageName, act)
                    }
                    else -> {
                        val launched = freeformLauncher?.launchFreeform(
                            packageName = item.packageName,
                            activityName = item.activityName.ifBlank { null },
                            startRect = startRect
                        ) == true
                        if (!launched) {
                            AxFreeformManager.from(context)?.launchInFreeform(
                                item.packageName,
                                item.activityName.ifBlank { null },
                                UserHandle.myUserId(),
                                startRect
                            )
                        }
                    }
                }
            }
            SettingInfo.TYPE_TOOL -> executeTool(context, item.toolId, appHelper, freeformLauncher)
            SettingInfo.TYPE_CONTACT -> {
                runCatching {
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.phoneNumber}")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                }
            }
        }
    }

    fun launchAppFullscreen(context: Context, packageName: String, activityName: String = "") {
        runCatching {
            val pm = context.packageManager
            val intent = if (activityName.isNotBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = ComponentName(packageName, activityName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                pm.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            if (intent != null) {
                context.startActivityAsUser(intent, UserHandle.CURRENT)
            }
        }.onFailure {
            Log.e(TAG, "Failed to launch fullscreen: $packageName", it)
        }
    }

    private fun executeTool(
        context: Context,
        toolId: Int,
        appHelper: AppHelper,
        freeformLauncher: FreeformLauncher? = null
    ) {
        when (toolId) {
            SettingInfo.TOOL_SCREENSHOT -> {
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching {
                        ScreenshotHelper(context).takeScreenshot(
                            WindowManager.TAKE_SCREENSHOT_FULLSCREEN,
                            WindowManager.ScreenshotSource.SCREENSHOT_OTHER,
                            Handler(Looper.getMainLooper()),
                            null
                        )
                    }.onFailure {
                        injectKeyEvent(context, KeyEvent.KEYCODE_SYSRQ)
                    }
                }, 300L)
            }
            SettingInfo.TOOL_PARTIAL_SCREENSHOT -> {
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching {
                        ScreenshotHelper(context).takeScreenshot(
                            WindowManager.TAKE_SCREENSHOT_SELECTED_REGION,
                            WindowManager.ScreenshotSource.SCREENSHOT_OTHER,
                            Handler(Looper.getMainLooper()),
                            null
                        )
                    }
                }, 300L)
            }
            SettingInfo.TOOL_TRANSLATE -> {
                Handler(Looper.getMainLooper()).postDelayed({
                    triggerScreenTranslate(context)
                }, 300L)
            }
            SettingInfo.TOOL_SCREEN_RECORD -> {
                Handler(Looper.getMainLooper()).postDelayed({
                    triggerScreenRecord(context)
                }, 300L)
            }
            SettingInfo.TOOL_SWITCH_LAST_APP -> {
                switchToLastApp(context)
            }
            SettingInfo.TOOL_RECENT_CALLS -> {
                openRecentCalls(context)
            }
            SettingInfo.TOOL_HOME -> {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivityAsUser(homeIntent, UserHandle.CURRENT) }
            }
            SettingInfo.TOOL_SETTINGS -> {
                openSystemSettings(context, appHelper, freeformLauncher)
            }
        }
    }

    private val CallsUri: Uri = Uri.parse("content://call_log/calls")

    private fun triggerScreenRecord(context: Context) {
        val platformClient = AxPlatformClient.getInstance()
        platformClient.init(context)
        if (platformClient.isAvailable) {
            runCatching {
                platformClient.toggle(AxPlatformFeature.SCREEN_RECORD)
                return
            }
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (platformClient.isAvailable) {
                runCatching {
                    platformClient.toggle(AxPlatformFeature.SCREEN_RECORD)
                    return@postDelayed
                }
            }
            runCatching {
                val intent = Intent("com.android.systemui.screenrecord.START").apply {
                    component = ComponentName(
                        "com.android.systemui",
                        "com.android.systemui.screenrecord.RecordingService"
                    )
                    putExtra("extra_useAudio", 1)
                }
                context.startForegroundServiceAsUser(intent, UserHandle.CURRENT)
            }.onFailure {
                Log.e(TAG, "Failed to start screen recording", it)
            }
        }, 120L)
    }

    private fun openSystemSettings(
        context: Context,
        appHelper: AppHelper,
        freeformLauncher: FreeformLauncher? = null
    ) {
        val settingsPkg = "com.android.settings"
        when (SettingsProvider.getLaunchMode(context)) {
            1 -> {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivityAsUser(intent, UserHandle.CURRENT) }
            }
            2 -> {
                val act = context.packageManager.getLaunchIntentForPackage(settingsPkg)
                    ?.component?.className ?: "com.android.settings.Settings"
                appHelper.launchAsBubble(settingsPkg, act)
            }
            else -> {
                val launched = freeformLauncher?.launchFreeform(settingsPkg, null) == true
                if (!launched) {
                    AxFreeformManager.from(context)?.launchInFreeform(
                        settingsPkg, null, UserHandle.myUserId(), null
                    )
                }
            }
        }
    }

    private fun openRecentCalls(context: Context) {
        val callLogIntent = Intent(Intent.ACTION_VIEW).apply {
            type = CallLog.Calls.CONTENT_TYPE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivityAsUser(callLogIntent, UserHandle.CURRENT) }.isSuccess) {
            return
        }
        val uriIntent = Intent(Intent.ACTION_VIEW, CallsUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivityAsUser(uriIntent, UserHandle.CURRENT) }.isSuccess) {
            return
        }
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivityAsUser(dialIntent, UserHandle.CURRENT) }
    }

    private fun switchToLastApp(context: Context) {
        runCatching {
            val tasks = ActivityTaskManager.getService().getTasks(
                16, false, false, Display.DEFAULT_DISPLAY
            )
            if (tasks.isNullOrEmpty()) return
            val nonFloating = tasks.filter { task ->
                val mode = task.configuration.windowConfiguration.windowingMode
                mode != WindowConfiguration.WINDOWING_MODE_FREEFORM &&
                    mode != WindowConfiguration.WINDOWING_MODE_PINNED &&
                    task.topActivity?.packageName != context.packageName
            }
            val topBgTask = nonFloating.firstOrNull() ?: return
            val topType = topBgTask.configuration.windowConfiguration.activityType
            val isTopHomeOrRecents = topType == WindowConfiguration.ACTIVITY_TYPE_HOME ||
                topType == WindowConfiguration.ACTIVITY_TYPE_RECENTS
            val standardTasks = nonFloating.filter { task ->
                val type = task.configuration.windowConfiguration.activityType
                type == WindowConfiguration.ACTIVITY_TYPE_STANDARD
            }
            val targetTask = if (isTopHomeOrRecents) {
                standardTasks.firstOrNull()
            } else {
                standardTasks.getOrNull(1)
            } ?: return
            val am = context.getSystemService(ActivityManager::class.java)
            am?.moveTaskToFront(targetTask.taskId, ActivityManager.MOVE_TASK_WITH_HOME)
        }
    }

    private fun triggerScreenTranslate(context: Context) {
        val csm = context.getSystemService(Context.CONTEXTUAL_SEARCH_SERVICE) as? ContextualSearchManager
        if (csm != null) {
            val started = runCatching {
                csm.startContextualSearch(ContextualSearchManager.ENTRYPOINT_LONG_PRESS_NAV_HANDLE)
                true
            }.getOrDefault(false)
            if (started) return
        }
        val assistShown = runCatching {
            val args = Bundle().apply {
                putInt("invocation_type", 1)
                putBoolean("ContextualSearch", true)
            }
            AssistUtils(context).showSessionForActiveService(
                args,
                4 /* SHOW_SOURCE_APPLICATION */,
                null,
                null
            )
        }.getOrDefault(false)
        if (assistShown) return

        val lensIntent = Intent("com.google.android.googlequicksearchbox.TEXT_ASSIST").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivityAsUser(lensIntent, UserHandle.CURRENT) }.isSuccess) {
            return
        }
        val translatePkg = listOf("com.google.ar.lens", "com.google.android.apps.translate")
            .firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
        if (translatePkg != null) {
            launchAppFullscreen(context, translatePkg)
        }
    }


    private fun injectKeyEvent(context: Context, keyCode: Int) {
        try {
            val now = SystemClock.uptimeMillis()
            val im = IInputManager.Stub.asInterface(
                ServiceManager.getService(Context.INPUT_SERVICE)
            ) ?: return
            val down = KeyEvent(
                now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD
            )
            val up = KeyEvent(
                now, now, KeyEvent.ACTION_UP, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD
            )
            im.injectInputEvent(down, InputManager.INJECT_INPUT_EVENT_MODE_ASYNC)
            im.injectInputEvent(up, InputManager.INJECT_INPUT_EVENT_MODE_ASYNC)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inject key event $keyCode", e)
        }
    }

    fun loadAppBitmap(
        context: Context,
        appHelper: AppHelper,
        packageName: String,
        sizePx: Int = 112,
        activityName: String = ""
    ): Bitmap? {
        appHelper.getCachedAppBitmap(packageName, activityName)?.let { return it }
        return runCatching {
            val pm = context.packageManager
            val component = if (activityName.isNotBlank()) {
                ComponentName(packageName, activityName)
            } else {
                pm.getLaunchIntentForPackage(packageName)?.component
            }
            val themed = if (component != null) {
                ThemeEngine.getInstance(context)?.getIconPackDrawable(component)
            } else null
            val drawable = themed
                ?: (if (component != null) runCatching { pm.getActivityIcon(component) }.getOrNull() else null)
                ?: pm.getApplicationIcon(packageName)
            drawableToBitmap(drawable, sizePx).also { bmp ->
                val key = if (component != null) "${component.packageName}/${component.className}" else packageName
                appHelper.putCachedAppBitmap(key, packageName, bmp)
            }
        }.getOrNull()
    }

    fun drawableToBitmap(drawable: Drawable, sizePx: Int = 112): Bitmap {
        val target = sizePx.coerceAtLeast(1)
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= target * 2 && src.height <= target * 2) {
                return src
            }
            return Bitmap.createScaledBitmap(src, target, target, true)
        }
        val bmp = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

object FreeformPerfProfile {

    private const val LOW_RAM_BYTES_THRESHOLD = 4_200_000_000L

    @Volatile
    private var cachedIsLowEndDevice: Boolean? = null

    fun isLowEndDevice(context: Context): Boolean {
        cachedIsLowEndDevice?.let { return it }
        val am = context.getSystemService(ActivityManager::class.java)
        val result = if (am == null) {
            false
        } else if (am.isLowRamDevice) {
            true
        } else {
            val memInfo = ActivityManager.MemoryInfo()
            runCatching { am.getMemoryInfo(memInfo) }
            memInfo.totalMem in 1 until LOW_RAM_BYTES_THRESHOLD
        }
        cachedIsLowEndDevice = result
        return result
    }

    fun allowLiveBlur(context: Context): Boolean {
        if (isLowEndDevice(context)) return false
        val wm = context.getSystemService(android.view.WindowManager::class.java)
        return wm?.isCrossWindowBlurEnabled != false
    }

    fun allowLuminanceReadback(context: Context): Boolean {
        return !isLowEndDevice(context)
    }

    fun areAnimationsEnabled(): Boolean {
        return ValueAnimator.areAnimatorsEnabled()
    }

    fun windowShadowRadiusDp(context: Context): Float {
        return if (isLowEndDevice(context)) 12f else 22f
    }

    fun maxNormalWindows(context: Context): Int {
        return if (isLowEndDevice(context)) 2 else com.android.axion.freeform.freeform.domain.FreeformConstants.MAX_FREEFORM_WINDOWS
    }

    fun maxMiniWindows(context: Context): Int {
        return if (isLowEndDevice(context)) 1 else 2
    }
}

fun isSystemWindowBlurActive(context: Context): Boolean {
    if (android.os.SystemProperties.getBoolean("persist.sysui.disableBlur", false)) return false
    if (!FreeformPerfProfile.allowLiveBlur(context)) return false
    val defaultEnabled = android.os.SystemProperties.getBoolean("ro.custom.blur.enable", true)
    val defaultDisabled = if (defaultEnabled) 0 else 1
    val globalDisabled = runCatching {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.DISABLE_WINDOW_BLURS,
            defaultDisabled,
        ) != 0
    }.getOrDefault(defaultDisabled != 0)
    if (globalDisabled) return false
    return com.android.axion.blur.AxBlurConfig.getSystemBlurRadiusPx(context) >= 1f
}

@androidx.compose.runtime.Composable
fun rememberFreeformBlurEnabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val hostView = androidx.compose.ui.platform.LocalView.current
    val axBlur = com.android.axion.blur.rememberAxBlurEnabled()
    val state = androidx.compose.runtime.remember(context) {
        androidx.compose.runtime.mutableStateOf(isSystemWindowBlurActive(context))
    }
    androidx.compose.runtime.DisposableEffect(context, hostView) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val refresh = { state.value = isSystemWindowBlurActive(context) }
        refresh()

        val observer = object : android.database.ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                refresh()
            }
        }
        val cr = context.contentResolver
        runCatching {
            cr.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.DISABLE_WINDOW_BLURS),
                false,
                observer,
            )
            cr.registerContentObserver(
                Settings.Secure.getUriFor(com.android.axion.blur.AxBlurConfig.KEY_SYSTEM_BLUR_RADIUS_PCT),
                false,
                observer,
            )
        }

        val wm = context.getSystemService(WindowManager::class.java)
        val crossBlurConsumer = java.util.function.Consumer<Boolean> { refresh() }
        runCatching {
            wm?.addCrossWindowBlurEnabledListener(context.mainExecutor, crossBlurConsumer)
        }

        val windowVisListener = android.view.ViewTreeObserver.OnWindowVisibilityChangeListener {
            refresh()
        }
        val vto = hostView.viewTreeObserver
        if (vto.isAlive) {
            vto.addOnWindowVisibilityChangeListener(windowVisListener)
        }

        onDispose {
            runCatching { cr.unregisterContentObserver(observer) }
            runCatching { wm?.removeCrossWindowBlurEnabledListener(crossBlurConsumer) }
            val currentVto = hostView.viewTreeObserver
            if (currentVto.isAlive) {
                runCatching { currentVto.removeOnWindowVisibilityChangeListener(windowVisListener) }
            }
        }
    }
    return axBlur && state.value && isSystemWindowBlurActive(context)
}
