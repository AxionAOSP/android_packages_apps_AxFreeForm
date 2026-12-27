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
package com.android.axion.freeform.freeform

import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.app.TaskStackListener
import android.content.Context
import android.content.pm.ActivityInfo
import android.util.Log
import android.os.Handler
import android.os.Looper

class FreeformTaskStackListener(
    private val context: Context,
    private val windowManager: FreeformWindowManager
) : TaskStackListener() {

    companion object {
        private const val TAG = "FreeformTaskStackListener"
    }

    private val activityTaskManager: ActivityTaskManager by lazy {
        context.getSystemService(Context.ACTIVITY_TASK_SERVICE) as ActivityTaskManager
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isRegistered = false

    fun register() {
        if (!isRegistered) {
            try {
                activityTaskManager.registerTaskStackListener(this)
                isRegistered = true
                Log.d(TAG, "Task stack listener registered")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register task stack listener", e)
            }
        }
    }

    fun unregister() {
        if (isRegistered) {
            try {
                activityTaskManager.unregisterTaskStackListener(this)
                isRegistered = false
                Log.d(TAG, "Task stack listener unregistered")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unregister task stack listener", e)
            }
        }
    }

    override fun onTaskRemovalStarted(taskInfo: ActivityManager.RunningTaskInfo?) {
        super.onTaskRemovalStarted(taskInfo)
        if (windowManager.getWindowCount() == 0) return
        val task = taskInfo ?: return
        val pkg = task.topActivity?.packageName
            ?: task.baseActivity?.packageName
            ?: task.baseIntent?.component?.packageName
            ?: windowManager.getPackageForDisplayId(task.displayId)
            ?: return
        val window = windowManager.getWindow(pkg) ?: return
        val freeformDisplayId = window.stateManager.state.value.displayId
        if (freeformDisplayId < 0 || task.displayId == freeformDisplayId || task.displayId == -1) {
            Log.i(TAG, "Task removal started for $pkg (taskId=${task.taskId}) — closing freeform window immediately")
            mainHandler.post { windowManager.closeWindow(pkg) }
        }
    }
    override fun onTaskRemoved(taskId: Int) {
        super.onTaskRemoved(taskId)
        Log.d(TAG, "Task removed: $taskId")
        if (windowManager.getWindowCount() == 0) return
        try {
            val tasks = activityTaskManager.getTasks(100)
            val trackedPackages = windowManager.getWindowPackages()
            for (packageName in trackedPackages) {
                var isStillActive = false
                for (i in 0 until tasks.size) {
                    val task = tasks[i]
                    if (task.topActivity?.packageName == packageName ||
                        task.baseActivity?.packageName == packageName ||
                        task.baseIntent?.component?.packageName == packageName
                    ) {
                        isStillActive = true
                        break
                    }
                }
                if (!isStillActive) {
                    Log.i(TAG, "Closing freeform window for removed task: $packageName")
                    mainHandler.post { windowManager.closeWindow(packageName) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling task removal", e)
        }
    }

    override fun onActivityPinned(packageName: String?, userId: Int, taskId: Int, stackId: Int) {
        super.onActivityPinned(packageName, userId, taskId, stackId)
        Log.d(TAG, "Activity pinned: $packageName (taskId=$taskId)")
        val pkg = packageName ?: return
        val window = windowManager.getWindow(pkg) ?: return
        val freeformDisplayId = window.stateManager.state.value.displayId
        if (freeformDisplayId > 0) {
            val stillOnFreeformDisplay = runCatching {
                activityTaskManager.getTasks(50).any { task ->
                    task.displayId == freeformDisplayId && (
                        task.topActivity?.packageName == pkg ||
                            task.baseActivity?.packageName == pkg ||
                            task.baseIntent?.component?.packageName == pkg
                        )
                }
            }.getOrDefault(false)
            if (!stillOnFreeformDisplay) {
                Log.i(TAG, "Closing empty freeform window for $pkg after PiP transition")
                mainHandler.post { windowManager.closeWindow(pkg) }
            }
        }
    }

    override fun onActivityUnpinned() {
        super.onActivityUnpinned()
        Log.d(TAG, "Activity unpinned")
    }


    override fun onTaskMovedToFront(taskInfo: ActivityManager.RunningTaskInfo?) {
        super.onTaskMovedToFront(taskInfo)
        if (windowManager.getWindowCount() == 0) return
        val task = taskInfo ?: return
        val packageName = task.topActivity?.packageName ?: task.baseActivity?.packageName ?: return
        val window = windowManager.getWindow(packageName) ?: return
        val freeformDisplayId = window.stateManager.state.value.displayId

        if (freeformDisplayId >= 0 && task.displayId != freeformDisplayId) {
            Log.i(
                TAG,
                "Closing stale freeform window for $packageName: task moved to display ${task.displayId}, freeform display is $freeformDisplayId"
            )
            mainHandler.post { windowManager.closeWindow(packageName) }
        } else {
            Log.d(TAG, "Freeform window task moved to front: $packageName")
            mainHandler.post { windowManager.bringToFront(packageName) }
        }
    }

    override fun onTaskRequestedOrientationChanged(taskId: Int, requestedOrientation: Int) {
        super.onTaskRequestedOrientationChanged(taskId, requestedOrientation)
        if (windowManager.getWindowCount() == 0) return
        try {
            val tasks = activityTaskManager.getTasks(100)
            val taskInfo = tasks.find { it.taskId == taskId }
            val displayId = taskInfo?.displayId ?: return
            
            val isLandscape = isLandscapeOrientation(requestedOrientation)
            Log.d(TAG, "Task $taskId orientation changed: $requestedOrientation (landscape=$isLandscape) on display $displayId")
            
            windowManager.notifyOrientationChanged(displayId, isLandscape)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling orientation change", e)
        }
    }

    private fun isLandscapeOrientation(orientation: Int): Boolean {
        return when (orientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> true
            else -> false
        }
    }
}
