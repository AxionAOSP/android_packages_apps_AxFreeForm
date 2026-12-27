/*
 * Copyright (C) 2025-2026 AxionOS
 * Copyright (C) 2026 Saikrishna1504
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

package com.android.axion.freeform.ui

import android.app.ActivityManager
import android.app.axfreeform.AxFreeformManager
import android.app.axfreeform.IAxFreeformStateListener
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import com.android.axion.compose.host.AxComposeView
import com.android.axion.compose.theme.AxionTheme
import com.android.axion.freeform.freeform.RemoveZoneOverlay
import com.android.axion.freeform.freeform.domain.FreeformConstants
import com.android.axion.freeform.freeform.presentation.components.BubbleView
import com.android.axion.freeform.util.FreeformUtils
import kotlin.math.roundToInt

class FlexibleMinimizedBubbleOverlay(
    private val context: Context
) {
    private data class BubbleEntry(
        val taskId: Int,
        val packageName: String,
        val userId: Int,
        val icon: Bitmap?,
        val layoutParams: LayoutParams
    ) {
        var view: AxComposeView? = null
        var isHovered by mutableStateOf(false)
        var isIdle by mutableStateOf(false)
        var idleRunnable: Runnable? = null
    }

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val freeformManager = AxFreeformManager.from(context)
    private val removeZoneOverlay = RemoveZoneOverlay(context)
    private val entries = LinkedHashMap<Int, BubbleEntry>()
    private var hiddenForKeyguard = false

    private val stateListener = object : IAxFreeformStateListener.Stub() {
        override fun onTaskOperate(type: Int, taskInfo: ActivityManager.RunningTaskInfo?) {
            if (taskInfo == null) return
            mainHandler.post { handleOperate(type, taskInfo) }
        }

        override fun onTaskOperateExt(
            type: Int,
            taskInfo: ActivityManager.RunningTaskInfo?,
            isFromMinimize: Boolean
        ) = Unit

        override fun onTaskWindowingModeChanged(
            prevMode: Int,
            currentMode: Int,
            taskInfo: ActivityManager.RunningTaskInfo?
        ) = Unit

        override fun onTaskRemoved(taskId: Int, packageName: String?, uid: Int) {
            mainHandler.post { removeBubble(taskId) }
        }

        override fun onSidebarExpandChanged(expanded: Boolean) = Unit
    }

    fun register() {
        freeformManager?.registerListener(stateListener)
    }

    fun unregister() {
        freeformManager?.unregisterListener(stateListener)
        clearAll()
        removeZoneOverlay.destroy()
    }

    fun setHiddenForKeyguard(hidden: Boolean) {
        mainHandler.post {
            hiddenForKeyguard = hidden
            entries.values.forEach { entry ->
                entry.view?.visibility = if (hidden) View.GONE else View.VISIBLE
            }
        }
    }

    fun onConfigurationChanged() {
        mainHandler.post { reflowBubblePositions() }
    }

    fun clearAll() {
        mainHandler.post {
            val ids = entries.keys.toList()
            ids.forEach { removeBubble(it) }
        }
    }

    private fun handleOperate(type: Int, taskInfo: ActivityManager.RunningTaskInfo) {
        when (type) {
            AxFreeformManager.OPERATE_MINIMIZE_TO_BUBBLE -> addOrUpdateBubble(taskInfo)
            AxFreeformManager.OPERATE_RESTORE_FROM_BUBBLE,
            AxFreeformManager.OPERATE_MAXIMIZE_TO_FULLSCREEN,
            AxFreeformManager.OPERATE_CLOSE_FREEFORM,
            AxFreeformManager.OPERATE_EXIT_FREEFORM -> removeBubble(taskInfo.taskId)
        }
    }

    private fun addOrUpdateBubble(taskInfo: ActivityManager.RunningTaskInfo) {
        if (entries.containsKey(taskInfo.taskId)) return
        val pkg = taskInfo.topActivity?.packageName
            ?: taskInfo.baseActivity?.packageName
            ?: taskInfo.baseIntent?.component?.packageName
            ?: return

        val density = context.resources.displayMetrics.density
        val sizePx = (FreeformConstants.BUBBLE_SIZE_DP * density).roundToInt()
        val marginPx = (8f * density).roundToInt()
        val screenBounds = windowManager?.currentWindowMetrics?.bounds
        val screenW = screenBounds?.width() ?: context.resources.displayMetrics.widthPixels
        val screenH = screenBounds?.height() ?: context.resources.displayMetrics.heightPixels

        val slotIndex = entries.size
        val topBase = (128f * density).roundToInt()
        val stepY = sizePx + (10f * density).roundToInt()
        val initialX = (screenW - sizePx - marginPx).coerceAtLeast(marginPx)
        val initialY = (topBase + slotIndex * stepY)
            .coerceIn((56f * density).roundToInt(), (screenH - sizePx - topBase).coerceAtLeast(64))

        val lp = LayoutParams(
            sizePx,
            sizePx,
            LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            title = "AxFlexibleBubble:${taskInfo.taskId}"
        }

        val icon = loadAppIcon(pkg, taskInfo.userId, (sizePx * 0.75f).roundToInt())
        val entry = BubbleEntry(
            taskId = taskInfo.taskId,
            packageName = pkg,
            userId = taskInfo.userId,
            icon = icon,
            layoutParams = lp
        )

        val composeView = AxComposeView(context).apply {
            visibility = if (hiddenForKeyguard) View.GONE else View.VISIBLE
            setContent {
                AxionTheme(applySystemBars = false) {
                    BubbleView(
                        appIcon = entry.icon,
                        isHovered = entry.isHovered,
                        isIdleAtEdge = entry.isIdle,
                        onClick = {
                            FreeformUtils.vibrateIfEnabled(context, 16L)
                            removeBubble(entry.taskId)
                            freeformManager?.restoreFreeformTask(entry.taskId)
                        },
                        onDragStart = {
                            cancelIdle(entry)
                            removeZoneOverlay.show()
                        },
                        onDrag = { dx, dy ->
                            moveBubble(entry, dx, dy)
                        },
                        onDragEnd = {
                            finishBubbleDrag(entry)
                        }
                    )
                }
            }
        }
        entry.view = composeView
        entries[taskInfo.taskId] = entry
        runCatching { windowManager?.addView(composeView, lp) }
        scheduleIdle(entry)
    }

    private fun moveBubble(entry: BubbleEntry, dx: Float, dy: Float) {
        val screenBounds = windowManager?.currentWindowMetrics?.bounds
        val screenW = screenBounds?.width() ?: context.resources.displayMetrics.widthPixels
        val screenH = screenBounds?.height() ?: context.resources.displayMetrics.heightPixels
        val lp = entry.layoutParams
        lp.x = (lp.x + dx.roundToInt()).coerceIn(0, (screenW - lp.width).coerceAtLeast(0))
        lp.y = (lp.y + dy.roundToInt()).coerceIn(0, (screenH - lp.height).coerceAtLeast(0))
        entry.view?.let { v ->
            runCatching { windowManager?.updateViewLayout(v, lp) }
        }

        val cx = lp.x + lp.width * 0.5f
        val cy = lp.y + lp.height * 0.5f
        val hovered = removeZoneOverlay.isInRemoveZone(cx, cy)
        if (hovered != entry.isHovered) {
            entry.isHovered = hovered
            removeZoneOverlay.setHovering(hovered)
            FreeformUtils.vibrateIfEnabled(context, 14L)
        }
    }

    private fun finishBubbleDrag(entry: BubbleEntry) {
        val shouldRemove = entry.isHovered
        removeZoneOverlay.setHovering(false)
        removeZoneOverlay.hide()
        if (shouldRemove) {
            FreeformUtils.vibrateIfEnabled(context, 22L)
            val id = entry.taskId
            removeBubble(id)
            freeformManager?.closeFreeformTask(id)
            return
        }

        val density = context.resources.displayMetrics.density
        val marginPx = (8f * density).roundToInt()
        val screenBounds = windowManager?.currentWindowMetrics?.bounds
        val screenW = screenBounds?.width() ?: context.resources.displayMetrics.widthPixels
        val screenH = screenBounds?.height() ?: context.resources.displayMetrics.heightPixels
        val lp = entry.layoutParams
        lp.x = if (lp.x + lp.width / 2 < screenW / 2) {
            marginPx
        } else {
            (screenW - lp.width - marginPx).coerceAtLeast(marginPx)
        }
        lp.y = lp.y.coerceIn(
            (48f * density).roundToInt(),
            (screenH - lp.height - (48f * density).roundToInt()).coerceAtLeast(48)
        )
        entry.view?.let { v ->
            runCatching { windowManager?.updateViewLayout(v, lp) }
        }
        scheduleIdle(entry)
    }

    private fun removeBubble(taskId: Int) {
        val entry = entries.remove(taskId) ?: return
        entry.idleRunnable?.let { mainHandler.removeCallbacks(it) }
        entry.idleRunnable = null
        entry.view?.let { v ->
            runCatching { windowManager?.removeViewImmediate(v) }
        }
        entry.view = null
        reflowBubblePositions()
    }

    private fun reflowBubblePositions() {
        val density = context.resources.displayMetrics.density
        val marginPx = (8f * density).roundToInt()
        val screenBounds = windowManager?.currentWindowMetrics?.bounds
        val screenW = screenBounds?.width() ?: context.resources.displayMetrics.widthPixels
        val screenH = screenBounds?.height() ?: context.resources.displayMetrics.heightPixels
        entries.values.forEach { entry ->
            val lp = entry.layoutParams
            val rightSide = lp.x + lp.width / 2 >= screenW / 2
            lp.x = if (rightSide) {
                (screenW - lp.width - marginPx).coerceAtLeast(marginPx)
            } else {
                marginPx
            }
            lp.y = lp.y.coerceIn(
                (48f * density).roundToInt(),
                (screenH - lp.height - (48f * density).roundToInt()).coerceAtLeast(48)
            )
            entry.view?.let { v ->
                runCatching { windowManager?.updateViewLayout(v, lp) }
            }
        }
    }

    private fun scheduleIdle(entry: BubbleEntry) {
        cancelIdle(entry)
        val r = Runnable { entry.isIdle = true }
        entry.idleRunnable = r
        mainHandler.postDelayed(r, 3000L)
    }

    private fun cancelIdle(entry: BubbleEntry) {
        entry.idleRunnable?.let { mainHandler.removeCallbacks(it) }
        entry.idleRunnable = null
        entry.isIdle = false
    }

    private fun loadAppIcon(packageName: String, userId: Int, iconSizePx: Int): Bitmap? {
        return runCatching {
            val la = context.getSystemService(LauncherApps::class.java)
            val drawable = la?.getActivityList(packageName, UserHandle.of(userId))
                ?.firstOrNull()
                ?.getBadgedIcon(0)
                ?: context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(iconSizePx, iconSizePx)
        }.getOrNull()
    }
}
