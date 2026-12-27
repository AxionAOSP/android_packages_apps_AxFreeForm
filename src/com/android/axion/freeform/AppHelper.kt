/*
 * Copyright (C) 2025 AxionOS Project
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
package com.android.axion.freeform

import android.app.ActivityManager
import android.app.FreeformLauncher
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.LauncherApps
import android.content.res.ThemeEngine
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.IBinder
import android.os.Process
import android.os.UserHandle
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import com.android.axion.freeform.di.DefaultDispatcher
import com.android.wm.shell.bubbles.IBubbles
import com.android.wm.shell.shared.bubbles.BubbleAnythingFlagHelper
import com.android.wm.shell.shared.bubbles.logging.EntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

@Singleton
class AppHelper internal constructor(
    private val appContext: Context?,
    private val defaultDispatcher: CoroutineDispatcher,
    private val installedAppsLoader: () -> List<AppInfo>,
    private val bubbleSupportChecker: () -> Boolean
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
    ) : this(
        appContext = context,
        defaultDispatcher = defaultDispatcher,
        installedAppsLoader = { queryInstalledApps(context) },
        bubbleSupportChecker = { BubbleAnythingFlagHelper.enableCreateAnyBubble() }
    )

    private val loadLock = Any()
    private val preloadLock = Any()
    private val bubbleBindLock = Any()
    private val iconLoadLocks = ConcurrentHashMap<String, Any>()
    private val iconCache = object : LruCache<String, Painter>(MAX_CACHED_ICONS) {}
    private val iconBitmapCache = object : LruCache<String, Bitmap>(MAX_CACHED_ICONS) {}

    @Volatile
    private var bubblesService: IBubbles? = null
    @Volatile
    private var bubbleServiceBound = false
    @Volatile
    private var cachedApps: List<AppInfo>? = null
    @Volatile
    private var cachedVisiblePackages: Set<String>? = null
    @Volatile
    private var preloadJob: Job? = null

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private val bubbleServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            bubblesService = IBubbles.Stub.asInterface(service)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            bubblesService = null
        }
    }

    fun getCachedAppsOrEmpty(): List<AppInfo> = cachedApps ?: emptyList()

    fun preloadApps(scope: CoroutineScope, preloadAllBitmaps: Boolean = false): Job {
        synchronized(preloadLock) {
            preloadJob?.takeIf { it.isActive }?.let { return it }
            return scope.launch(defaultDispatcher) {
                val apps = loadAppsCached()
                if (preloadAllBitmaps) {
                    val context = appContext ?: return@launch
                    preloadAppIcons(context, apps.take(MAX_CACHED_ICONS))
                }
            }.also { preloadJob = it }
        }
    }

    fun trimIconMemory(clearAll: Boolean = false) {
        if (clearAll) {
            iconCache.evictAll()
            iconBitmapCache.evictAll()
        } else {
            iconCache.trimToSize(TRIMMED_CACHED_ICONS)
            iconBitmapCache.trimToSize(TRIMMED_CACHED_ICONS)
        }
    }

    fun loadAppsCached(): List<AppInfo> {
        cachedApps?.let { return it }
        return synchronized(loadLock) {
            cachedApps
                ?: installedAppsLoader().also { loaded ->
                    cachedApps = loaded
                    cachedVisiblePackages =
                        loaded.mapTo(HashSet(loaded.size * 2)) { it.packageName }
                    notifyAppsChanged()
                }
        }
    }

    suspend fun loadAppsCachedAsync(): List<AppInfo> = withContext(defaultDispatcher) {
        loadAppsCached()
    }

    fun getVisiblePackagesCached(): Set<String> {
        cachedVisiblePackages?.let { return it }
        val apps = loadAppsCached()
        return cachedVisiblePackages
            ?: apps.mapTo(HashSet(apps.size * 2)) { it.packageName }.also {
                cachedVisiblePackages = it
            }
    }

    fun getCachedAppBitmap(packageName: String, activityName: String = ""): Bitmap? {
        if (activityName.isNotBlank()) {
            iconBitmapCache.get("$packageName/$activityName")?.let { return it }
        }
        iconBitmapCache.get(packageName)?.let { return it }
        val prefix = "$packageName/"
        for ((key, bitmap) in iconBitmapCache.snapshot()) {
            if (key.startsWith(prefix)) {
                return bitmap
            }
        }
        return null
    }

    fun putCachedAppBitmap(key: String, packageName: String, bitmap: Bitmap) {
        iconBitmapCache.put(key, bitmap)
        if (iconBitmapCache.get(packageName) == null) {
            iconBitmapCache.put(packageName, bitmap)
        }
    }

    fun invalidateCache() {
        synchronized(loadLock) {
            synchronized(preloadLock) {
                preloadJob?.cancel()
                preloadJob = null
            }
            cachedApps = null
            iconCache.evictAll()
            cachedVisiblePackages = null
            iconBitmapCache.evictAll()
            iconLoadLocks.clear()
            notifyAppsChanged()
        }
    }

    private fun notifyAppsChanged() {
        _version.update { it + 1 }
    }

    fun bindBubbleService() {
        val context = appContext ?: return
        if (!isBubbleSupported()) {
            return
        }
        synchronized(bubbleBindLock) {
            if (bubbleServiceBound) {
                return
            }
            val intent = Intent(ACTION_BUBBLE_LAUNCHER).setPackage(SYSTEMUI_PACKAGE)
            bubbleServiceBound = runCatching {
                context.bindService(intent, bubbleServiceConnection, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
        }
    }

    fun unbindBubbleService() {
        val context = appContext ?: return
        synchronized(bubbleBindLock) {
            if (!bubbleServiceBound) {
                return
            }
            runCatching { context.unbindService(bubbleServiceConnection) }
            bubbleServiceBound = false
            bubblesService = null
        }
    }

    fun getInstalledApps(): List<AppInfo> = installedAppsLoader()

    fun launchApp(packageName: String) {
        FreeformLauncher.launch(packageName)
    }

    fun launchAppFull(packageName: String) {
        val context = appContext ?: return
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                Log.e(TAG, "Unable to find launch intent for $packageName")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch app: ${e.message}")
        }
    }

    fun isBubbleSupported(): Boolean = bubbleSupportChecker()

    fun launchAsBubble(packageName: String, activityName: String) {
        try {
            val bubbles = bubblesService ?: run {
                Log.e(TAG, "Bubble service not connected")
                return
            }
            val intent = Intent().apply {
                setClassName(packageName, activityName)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            bubbles.showAppBubble(
                intent,
                Process.myUserHandle(),
                EntryPoint.LAUNCHER_ICON_MENU,
                null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch as bubble: ${e.message}")
        }
    }

    fun killApp(packageName: String) {
        val context = appContext ?: return
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.forceStopPackage(packageName)
            Log.i(TAG, "Force stopped: $packageName")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to kill app: ${e.message}")
        }
    }

    fun getCachedAppPainter(appInfo: AppInfo): Painter? = iconCache.get(appInfo.iconKey)

    fun getAppPainter(appInfo: AppInfo): Painter {
        val context = requireNotNull(appContext) { "AppHelper requires Context to load icons" }
        return getAppPainter(context, appInfo)
    }

    suspend fun getAppPainterAsync(appInfo: AppInfo): Painter = withContext(defaultDispatcher) {
        getAppPainter(appInfo)
    }

    private fun getAppPainter(context: Context, appInfo: AppInfo): Painter {
        return getOrCreateAppPainter(
            context = context,
            cacheKey = appInfo.iconKey,
            icon = loadActivityIcon(context, appInfo)
        )
    }

    private suspend fun preloadAppIcons(context: Context, apps: List<AppInfo>) {
        var loadedAny = false
        apps.forEachIndexed { index, app ->
            if (getCachedAppPainter(app) == null) {
                getAppPainter(context, app)
                loadedAny = true
            }
            if (index % ICON_PRELOAD_YIELD_INTERVAL == 0) {
                yield()
            }
        }
        if (loadedAny) {
            notifyAppsChanged()
        }
    }

    private fun getOrCreateAppPainter(
        context: Context,
        cacheKey: String,
        icon: Drawable?
    ): Painter {
        iconCache.get(cacheKey)?.let { return it }

        val lock = iconLoadLocks.getOrPut(cacheKey) { Any() }
        return synchronized(lock) {
            iconCache.get(cacheKey) ?: createIconPainter(context, cacheKey, icon).also {
                iconCache.put(cacheKey, it)
                iconLoadLocks.remove(cacheKey)
            }
        }
    }

    private fun loadActivityIcon(context: Context, appInfo: AppInfo): Drawable? {
        return try {
            val component = if (appInfo.activityName.isNotBlank()) {
                ComponentName(appInfo.packageName, appInfo.activityName)
            } else {
                context.packageManager.getLaunchIntentForPackage(appInfo.packageName)?.component
            }
            val themed = if (component != null) {
                ThemeEngine.getInstance(context)?.getIconPackDrawable(component)
            } else {
                null
            }
            themed ?: if (component != null) {
                context.packageManager.getActivityIcon(component)
            } else {
                context.packageManager.getApplicationIcon(appInfo.packageName)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun createIconPainter(context: Context, cacheKey: String, icon: Drawable?): Painter {
        val drawable = icon?.constantState?.newDrawable(context.resources)?.mutate()
            ?: icon?.mutate()
            ?: context.packageManager.getDefaultActivityIcon()
        return try {
            val bitmap = Bitmap.createBitmap(
                ICON_BITMAP_SIZE_PX,
                ICON_BITMAP_SIZE_PX,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, ICON_BITMAP_SIZE_PX, ICON_BITMAP_SIZE_PX)
            drawable.draw(canvas)
            val pkg = cacheKey.substringBefore('/')
            putCachedAppBitmap(cacheKey, pkg, bitmap)
            BitmapPainter(bitmap.asImageBitmap())
        } catch (e: Exception) {
            val fallbackBitmap = Bitmap.createBitmap(
                FALLBACK_BITMAP_SIZE_PX,
                FALLBACK_BITMAP_SIZE_PX,
                Bitmap.Config.ARGB_8888
            )
            BitmapPainter(fallbackBitmap.asImageBitmap())
        }
    }

    companion object {
        private const val TAG = "AppHelper"
        private const val ACTION_BUBBLE_LAUNCHER = "com.android.systemui.action.BUBBLE_LAUNCHER"
        private const val SYSTEMUI_PACKAGE = "com.android.systemui"
        private const val ICON_BITMAP_SIZE_PX = 96
        private const val FALLBACK_BITMAP_SIZE_PX = 1
        private const val ICON_PRELOAD_YIELD_INTERVAL = 8
        private const val MAX_CACHED_ICONS = 64
        private const val TRIMMED_CACHED_ICONS = 18

        private fun queryInstalledApps(context: Context): List<AppInfo> {
            val launcherApps = context.getSystemService(LauncherApps::class.java)
            if (launcherApps != null) {
                val activities = runCatching {
                    launcherApps.getActivityList(null, UserHandle.of(UserHandle.myUserId()))
                }.getOrNull()
                if (!activities.isNullOrEmpty()) {
                    return activities.map {
                        AppInfo(
                            label = it.label?.toString() ?: it.componentName.packageName,
                            packageName = it.componentName.packageName,
                            activityName = it.componentName.className
                        )
                    }.sortedBy { it.label.lowercase() }
                }
            }
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(intent, 0)
            return resolveInfos.map {
                AppInfo(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName,
                    activityName = it.activityInfo.name
                )
            }.sortedBy { it.label.lowercase() }
        }
    }
}

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String = ""
) {
    val iconKey: String
        get() = if (activityName.isNotBlank()) {
            "$packageName/$activityName"
        } else {
            packageName
        }
}
