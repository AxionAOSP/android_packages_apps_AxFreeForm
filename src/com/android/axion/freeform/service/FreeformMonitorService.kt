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

package com.android.axion.freeform.service

import android.app.KeyguardManager
import android.app.Service
import android.app.axfreeform.AxFreeformManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.view.DragAndDropPermissions
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.di.FreeformLauncherBridge
import com.android.axion.freeform.freeform.domain.FreeformLauncher
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.ui.FlexibleMinimizedBubbleOverlay
import com.android.axion.freeform.ui.QuickPanelOverlay
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint(Service::class)
class FreeformMonitorService : Hilt_FreeformMonitorService(), FreeformLauncher {

    companion object {
        private const val TAG = "FreeformMonitorService"
    }

    @Inject lateinit var freeformLauncherBridge: FreeformLauncherBridge
    @Inject lateinit var appHelper: AppHelper

    private val mainHandler = Handler(Looper.getMainLooper())
    private var quickPanelOverlay: QuickPanelOverlay? = null
    private var minimizedBubbleOverlay: FlexibleMinimizedBubbleOverlay? = null
    private var lastCloseAllUptimeMs = 0L

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            quickPanelOverlay?.ensureEdgePillVisible()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    quickPanelOverlay?.hidePanel()
                    quickPanelOverlay?.removeEdgePill()
                    minimizedBubbleOverlay?.setHiddenForKeyguard(true)
                }
                Intent.ACTION_SCREEN_ON -> {
                    val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
                    minimizedBubbleOverlay?.setHiddenForKeyguard(locked)
                    if (!locked) {
                        quickPanelOverlay?.ensureEdgePillVisible()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    minimizedBubbleOverlay?.setHiddenForKeyguard(false)
                    quickPanelOverlay?.ensureEdgePillVisible()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            Settings.Secure.putIntForUser(
                contentResolver,
                AxFreeformManager.SETTING_FREEFORM_ENABLED,
                1,
                UserHandle.USER_CURRENT
            )
        }
        freeformLauncherBridge.attach(this)

        quickPanelOverlay = QuickPanelOverlay(this, freeformLauncherBridge, appHelper).also {
            it.ensureEdgePillVisible()
        }
        val initialLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        minimizedBubbleOverlay = FlexibleMinimizedBubbleOverlay(this).also {
            it.register()
            it.setHiddenForKeyguard(initialLocked)
        }

        registerSettingsObservers()
        registerScreenReceiver()
        Log.i(TAG, "FreeformMonitorService initialized")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            AxFreeformManager.ACTION_LAUNCH_FREEFORM,
            "com.android.edge.bar.ACTION_LAUNCH_FREEFORM" -> {
                val pkg = intent.getStringExtra(AxFreeformManager.EXTRA_PACKAGE_NAME)
                val act = intent.getStringExtra(AxFreeformManager.EXTRA_ACTIVITY_NAME)
                val userId = intent.getIntExtra(
                    AxFreeformManager.EXTRA_USER_ID,
                    Process.myUserHandle().identifier
                )
                val startBounds = intent.getParcelableExtra("start_bounds", Rect::class.java)
                val pendingIntent = intent.getParcelableExtra(
                    "pending_intent",
                    android.app.PendingIntent::class.java
                )
                val fillInIntent = intent.getParcelableExtra(
                    "fill_in_intent",
                    Intent::class.java
                )
                if (!pkg.isNullOrEmpty()) {
                    launchFreeformInternal(
                        packageName = pkg,
                        activityName = act,
                        userId = userId,
                        startRect = startBounds,
                        pendingIntent = pendingIntent,
                        fillInIntent = fillInIntent
                    )
                }
            }
            AxFreeformManager.ACTION_SHOW_SIDEBAR,
            "com.android.axion.freeform.ACTION_START_SIDEBAR",
            "com.android.edge.bar.ACTION_START_SIDEBAR" -> {
                quickPanelOverlay?.ensureEdgePillVisible()
                if (action == AxFreeformManager.ACTION_SHOW_SIDEBAR) {
                    quickPanelOverlay?.showPanel()
                }
            }
            AxFreeformManager.ACTION_HIDE_SIDEBAR,
            "com.android.axion.freeform.ACTION_STOP_SIDEBAR",
            "com.android.edge.bar.ACTION_STOP_SIDEBAR" -> {
                quickPanelOverlay?.hidePanel()
                quickPanelOverlay?.ensureEdgePillVisible()
            }
            AxFreeformManager.ACTION_TOGGLE_SIDEBAR -> {
                quickPanelOverlay?.togglePanel()
            }
            AxFreeformManager.ACTION_MINIMIZE_FREEFORM -> {
                val taskId = intent.getIntExtra(AxFreeformManager.EXTRA_TASK_ID, -1)
                if (taskId > 0) {
                    AxFreeformManager.from(this)?.minimizeFreeformTask(taskId)
                }
            }
            AxFreeformManager.ACTION_RESTORE_FREEFORM -> {
                val taskId = intent.getIntExtra(AxFreeformManager.EXTRA_TASK_ID, -1)
                if (taskId > 0) {
                    AxFreeformManager.from(this)?.restoreFreeformTask(taskId)
                }
            }
            AxFreeformManager.ACTION_CLOSE_ALL_FREEFORM -> {
                minimizedBubbleOverlay?.clearAll()
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastCloseAllUptimeMs > 500L) {
                    lastCloseAllUptimeMs = now
                    AxFreeformManager.from(this)?.closeAllFreeformTasks()
                }
            }
            else -> {
                quickPanelOverlay?.ensureEdgePillVisible()
            }
        }
        return START_STICKY
    }

    override fun launchFreeform(
        packageName: String,
        activityName: String?,
        userId: Int,
        startRect: Rect?
    ): Boolean = launchFreeformInternal(packageName, activityName, userId, startRect)

    private fun launchFreeformInternal(
        packageName: String,
        activityName: String?,
        userId: Int,
        startRect: Rect? = null,
        pendingIntent: android.app.PendingIntent? = null,
        fillInIntent: Intent? = null
    ): Boolean {
        if (packageName == this.packageName) {
            return false
        }
        mainHandler.post {
            if (pendingIntent != null) {
                AxFreeformManager.launchPendingIntent(
                    pendingIntent,
                    fillInIntent,
                    packageName,
                    userId,
                    startRect
                )
            } else {
                AxFreeformManager.launch(
                    packageName,
                    activityName?.takeIf { it.isNotBlank() },
                    userId,
                    startRect
                )
            }
        }
        return true
    }

    override fun launchFreeformWithDrop(
        packageName: String,
        activityName: String?,
        clipData: ClipData,
        permissions: DragAndDropPermissions?,
        userId: Int
    ): Boolean {
        if (packageName == this.packageName) {
            return false
        }
        mainHandler.post {
            permissions?.release()
            AxFreeformManager.launch(
                packageName,
                activityName?.takeIf { it.isNotBlank() },
                userId,
                null
            )
        }
        return true
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        quickPanelOverlay?.onConfigurationChanged()
        minimizedBubbleOverlay?.onConfigurationChanged()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        freeformLauncherBridge.detach(this)
        runCatching { contentResolver.unregisterContentObserver(settingsObserver) }
        runCatching { unregisterReceiver(screenReceiver) }
        minimizedBubbleOverlay?.unregister()
        minimizedBubbleOverlay = null
        quickPanelOverlay?.destroy()
        super.onDestroy()
    }

    private fun registerSettingsObservers() {
        val resolver = contentResolver
        val keys = listOf(
            SettingsProvider.KEY_SIDEBAR_ENABLED,
            SettingsProvider.KEY_LEGACY_SIDEBAR_ENABLED,
            SettingsProvider.KEY_HIDE_IN_GAME,
            SettingsProvider.KEY_PINNED_ITEMS,
            SettingsProvider.KEY_RECENT_APPS,
            SettingsProvider.KEY_CONCISE_CAPTION,
            SettingsProvider.KEY_PILL_X,
            SettingsProvider.KEY_PILL_Y
        )
        for (key in keys) {
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(key),
                false,
                settingsObserver
            )
        }
        resolver.registerContentObserver(
            Settings.System.getUriFor(AxFreeformManager.SETTING_GAMING_MODE_ACTIVE),
            false,
            settingsObserver
        )
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED)
    }
}
