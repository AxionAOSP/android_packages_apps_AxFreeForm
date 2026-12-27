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

package com.android.axion.freeform

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ThemeEngine
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import com.android.axion.freeform.di.IoScope
import com.android.axion.freeform.service.FreeformMonitorService
import com.android.axion.platform.AxPlatformClient
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

@HiltAndroidApp(Application::class)
class AxFreeFormApplication : Hilt_AxFreeFormApplication() {

    @Inject
    @IoScope
    lateinit var appScope: CoroutineScope

    @Inject
    lateinit var appHelper: AppHelper

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            appHelper.invalidateCache()
            appHelper.preloadApps(appScope)
        }
    }

    private val themeAndHideObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            appHelper.invalidateCache()
            appHelper.preloadApps(appScope)
        }
    }
    override fun onCreate() {
        super.onCreate()
        if (UserHandle.getUserId(Process.myUid()) != UserHandle.USER_SYSTEM) return

        registerPackageChangeReceiver()
        registerThemeAndHideObservers()
        appHelper.preloadApps(appScope)
        appHelper.bindBubbleService()
        AxPlatformClient.getInstance().init(this)
        runCatching {
            startServiceAsUser(Intent(this, FreeformMonitorService::class.java), UserHandle.CURRENT)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::appHelper.isInitialized) {
            val clearAll = level >= TRIM_MEMORY_COMPLETE || level == TRIM_MEMORY_RUNNING_CRITICAL
            appHelper.trimIconMemory(clearAll = clearAll)
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        runCatching { unregisterReceiver(packageChangeReceiver) }
        runCatching { contentResolver.unregisterContentObserver(themeAndHideObserver) }
        if (::appHelper.isInitialized) {
            appHelper.unbindBubbleService()
        }
        if (::appScope.isInitialized) {
            appScope.cancel()
        }
    }

    private fun registerPackageChangeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(packageChangeReceiver, filter, Context.RECEIVER_EXPORTED)
        val themeFilter = IntentFilter(ThemeEngine.ACTION_THEME_CHANGED)
        registerReceiver(packageChangeReceiver, themeFilter, Context.RECEIVER_EXPORTED)
    }

    private fun registerThemeAndHideObservers() {
        val keys = listOf(
            ThemeEngine.SETTINGS_THEME_ENGINE_DATA,
            "pref_icon_pack_package",
            "themed_icon_pack",
            "launcher_icon_overrides",
            "ax_sandbox_hidden_packages",
            "ax_sandbox_launcher_hidden_packages"
        )
        for (key in keys) {
            runCatching {
                contentResolver.registerContentObserver(
                    Settings.Secure.getUriFor(key),
                    false,
                    themeAndHideObserver,
                    UserHandle.USER_ALL
                )
            }
        }
    }
}
