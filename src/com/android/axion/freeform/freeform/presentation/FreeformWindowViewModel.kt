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
package com.android.axion.freeform.freeform.presentation

import android.content.ComponentName
import android.app.ActivityOptions
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.net.Uri
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.*
import android.os.UserHandle
import com.android.axion.freeform.data.repository.FreeformSettingsRepository
import com.android.axion.freeform.freeform.*
import com.android.axion.freeform.freeform.data.*
import com.android.axion.freeform.freeform.domain.FreeformConstants
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot

class FreeformWindowViewModel(
    private val context: Context,
    private val packageName: String,
    private val activityName: String,
    private val userId: Int,
    val freeformWindowManager: FreeformWindowManager,
    val repository: FreeformRepository,
    private val settingsRepository: FreeformSettingsRepository,
    private val taskId: Int = -1,
    private val desktopMode: Boolean = false,
    private val onWindowDead: (() -> Unit)? = null,
    private val serviceScope: CoroutineScope? = null
) {
    companion object {
        private const val TAG = "FreeformWindowViewModel"
    }

    private val handler = Handler(Looper.getMainLooper())

    val scope = serviceScope?.plus(SupervisorJob() + Dispatchers.Main)
        ?: CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val inputInjector = InputInjector(context)

    private val displayMetrics = context.resources.displayMetrics

    val config = FreeformConfig(context = context, densityScale = 0.68f, isDesktopMode = desktopMode)

    val screenWidth: Int get() = freeformWindowManager.getScreenWidth().takeIf { it > 0 } ?: config.screenWidth
    val screenHeight: Int get() = freeformWindowManager.getScreenHeight().takeIf { it > 0 } ?: config.screenHeight
    val density: Float = displayMetrics.density
    val initialX: Float = ((screenWidth - config.width) / 2f).coerceAtLeast(0f)
    val initialY: Float = ((screenHeight - config.height) / 2f).coerceAtLeast(28f * density)

    private var displaySurface: Surface? = null
    private var textureViewRef: TextureView? = null
    private var appliedDisplayWidth = 0
    private var appliedDisplayHeight = 0
    private var appliedDisplayDensityDpi = 0

    private var retainedDragPermissions: DragAndDropPermissions? = null
    private var pendingDropPayload: Pair<ClipData, DragAndDropPermissions?>? = null
    var overlayView: View? = null

    val stateManager: FreeformStateManager by lazy {
        FreeformStateManager(
            context = context,
            repository = repository,
            scope = scope,
            windowPackageName = packageName,
            freeformWindowManager = freeformWindowManager,
            initialWidth = config.width,
            initialHeight = config.height,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            densityDpi = density,
            initialX = initialX,
            initialY = initialY,
            initialMode = if (desktopMode) WindowMode.DESKTOP else WindowMode.NORMAL,
            onCloseWindowRequested = { handler.post { onWindowDead?.invoke() } },
            onFullscreenRequested = {
                launchFullscreen {
                    handler.post { onWindowDead?.invoke() }
                }
            }
        )
    }
    
    private val windowEventListener = object : FreeformWindowManager.WindowEventListener {
        override fun onWindowOrientationChanged(packageName: String, isLandscape: Boolean) {
            if (packageName == this@FreeformWindowViewModel.packageName) {
                stateManager.onOrientationChanged(isLandscape)
                val currentState = stateManager.state.value
                if (currentState.mode == WindowMode.NORMAL || currentState.mode == WindowMode.DESKTOP) {
                    saveWindowState(currentState.width, currentState.height, isLandscape)
                }
            }
        }
    }
    
    init {
        scope.launch {
            stateManager.effect.collect { effect ->
                when (effect) {
                    is FreeformEffect.ResizeDisplay -> {
                        val result = try {
                            resizeVirtualDisplay(effect.width, effect.height)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                        effect.completion.complete(result)
                    }
                }
            }
        }
        freeformWindowManager.addListener(windowEventListener)
    }
    
    val windowState: StateFlow<WindowState> get() = stateManager.state
    val conciseCaptionEnabled: StateFlow<Boolean> get() = settingsRepository.conciseCaptionEnabled

    fun setupTextureViewTouch(view: View) {
        textureViewRef = view as? TextureView
        view.isClickable = true
        view.isFocusable = true
        view.isFocusableInTouchMode = true

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var miniStartRawX = 0f
        var miniStartRawY = 0f
        var miniLastRawX = 0f
        var miniLastRawY = 0f
        var isDraggingMini = false
        val clipboardManager = context.getSystemService(ClipboardManager::class.java)
        var touchDownTimeMs = 0L
        var touchDownX = 0f
        var touchDownY = 0f
        var stayedWithinSlopForLongPress = false
        var outwardDragTriggered = false
        var clipTimestampAtDown = 0L

        view.setOnTouchListener { v, event ->
            val currentState = stateManager.state.value
            if (currentState.mode == WindowMode.MINI) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        freeformWindowManager.bringToFront(packageName)
                        miniStartRawX = event.rawX
                        miniStartRawY = event.rawY
                        miniLastRawX = event.rawX
                        miniLastRawY = event.rawY
                        isDraggingMini = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val rawX = event.rawX
                        val rawY = event.rawY
                        if (!isDraggingMini &&
                            hypot(rawX - miniStartRawX, rawY - miniStartRawY) > touchSlop
                        ) {
                            isDraggingMini = true
                        }
                        if (isDraggingMini) {
                            val dx = rawX - miniLastRawX
                            val dy = rawY - miniLastRawY
                            miniLastRawX = rawX
                            miniLastRawY = rawY
                            if (dx != 0f || dy != 0f) {
                                stateManager.onDrag(dx, dy)
                            }
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (isDraggingMini) {
                            isDraggingMini = false
                            stateManager.onDragEnd()
                        } else {
                            stateManager.onRestoreFromMini()
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (isDraggingMini) {
                            isDraggingMini = false
                            stateManager.onDragEnd()
                        }
                    }
                }
                return@setOnTouchListener true
            }
            val displayId = currentState.displayId
            if (displayId != Display.INVALID_DISPLAY && displayId > 0) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        freeformWindowManager.bringToFront(packageName)
                        val (surfaceW, surfaceH) = stateManager.getAppSurfaceDimensions(
                            windowWidth = currentState.width,
                            windowHeight = currentState.height,
                            mode = currentState.mode
                        )
                        val targetW = if (appliedDisplayWidth > 0) appliedDisplayWidth else surfaceW
                        val targetH = if (appliedDisplayHeight > 0) appliedDisplayHeight else surfaceH
                        inputInjector.setScale(v.width, v.height, targetW, targetH)
                        touchDownTimeMs = System.currentTimeMillis()
                        touchDownX = event.x
                        touchDownY = event.y
                        stayedWithinSlopForLongPress = true
                        outwardDragTriggered = false
                        clipTimestampAtDown = clipboardManager?.primaryClipDescription?.timestamp ?: 0L
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val elapsed = System.currentTimeMillis() - touchDownTimeMs
                        val distFromStart = hypot(event.x - touchDownX, event.y - touchDownY)
                        if (elapsed < ViewConfiguration.getLongPressTimeout() && distFromStart > touchSlop * 1.5f) {
                            stayedWithinSlopForLongPress = false
                        }
                        val outsideBounds = event.x < -touchSlop ||
                            event.x > v.width + touchSlop ||
                            event.y < -touchSlop ||
                            event.y > v.height + touchSlop
                        if (!outwardDragTriggered &&
                            stayedWithinSlopForLongPress &&
                            elapsed >= ViewConfiguration.getLongPressTimeout() &&
                            outsideBounds
                        ) {
                            val primaryClip = clipboardManager?.primaryClip
                            val currentClipTimestamp = clipboardManager?.primaryClipDescription?.timestamp ?: 0L
                            if (primaryClip != null &&
                                primaryClip.itemCount > 0 &&
                                currentClipTimestamp >= clipTimestampAtDown
                            ) {
                                outwardDragTriggered = true
                                val cancelEvent = MotionEvent.obtain(event).apply {
                                    action = MotionEvent.ACTION_CANCEL
                                }
                                inputInjector.injectTouchEvent(cancelEvent)
                                cancelEvent.recycle()
                                runCatching {
                                    v.startDragAndDrop(
                                        primaryClip,
                                        View.DragShadowBuilder(v),
                                        "axfreeform_outward:$packageName",
                                        View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
                                    )
                                }
                                return@setOnTouchListener true
                            }
                        }
                    }
                }

                if (outwardDragTriggered) {
                    return@setOnTouchListener true
                }

                val result = inputInjector.injectTouchEvent(event)
                if (!result && event.actionMasked == MotionEvent.ACTION_DOWN) {
                    Log.w(TAG, "Failed to inject touch event to displayId=$displayId")
                }
            } else {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    Log.w(TAG, "Touch ignored - invalid displayId: $displayId")
                }
            }
            true
        }
    }

    private suspend fun resizeVirtualDisplay(width: Int, height: Int): Result<Unit> {
        val currentState = stateManager.state.value
        val displayId = currentState.displayId
        if (displayId < 0) {
            return Result.failure(IllegalStateException("Invalid displayId: $displayId"))
        }
        
        val token = (repository as? FreeformRepositoryImpl)?.getAppToken()
            ?: return Result.failure(IllegalStateException("Missing freeform app token"))

        val targetDensity = computeOptimalDensityDpi(width, height)
        textureViewRef?.let { view ->
            view.surfaceTexture?.setDefaultBufferSize(width, height)
            inputInjector.setScale(view.width, view.height, width, height)
        }
        if (appliedDisplayWidth == width &&
                appliedDisplayHeight == height &&
                appliedDisplayDensityDpi == targetDensity) {
            val latestState = stateManager.state.value
            if (latestState.mode == WindowMode.NORMAL || latestState.mode == WindowMode.DESKTOP) {
                saveWindowState(latestState.width, latestState.height, latestState.isLandscape)
            }
            return Result.success(Unit)
        }

        return repository.resizeDisplay(token, width, height, targetDensity)
            .onSuccess {
                val latestState = stateManager.state.value
                appliedDisplayWidth = width
                appliedDisplayHeight = height
                appliedDisplayDensityDpi = targetDensity
                Log.d(TAG, "Virtual display resized to ${width}x${height} at ${targetDensity}dpi")
                if (latestState.mode == WindowMode.NORMAL || latestState.mode == WindowMode.DESKTOP) {
                    saveWindowState(latestState.width, latestState.height, latestState.isLandscape)
                }
            }
            .onFailure { Log.e(TAG, "Failed to resize virtual display", it) }
    }

    private fun computeOptimalDensityDpi(winWidth: Int, winHeight: Int): Int {
        if (desktopMode) return config.densityDpi
        val shortEdgePx = minOf(winWidth, winHeight).coerceAtLeast(1)
        val longEdgePx = maxOf(winWidth, winHeight).coerceAtLeast(1)
        val isLandscapeWindow = winWidth > winHeight
        val targetShortEdgeDp = if (isLandscapeWindow) 380f else 360f
        val targetLongEdgeDp = if (isLandscapeWindow) 660f else 640f
        val dpiFromShortEdge = (shortEdgePx * 160f) / targetShortEdgeDp
        val dpiFromLongEdge = (longEdgePx * 160f) / targetLongEdgeDp
        val maxDpi = displayMetrics.densityDpi * 0.66f
        return minOf(dpiFromShortEdge, dpiFromLongEdge, maxDpi).toInt().coerceIn(110, displayMetrics.densityDpi)
    }

    private fun resolveInitialOrientation(packageName: String, activityName: String): Int {
        return try {
            val ensureComponent = ComponentName(packageName, activityName)
            val activityInfo = context.packageManager.getActivityInfo(ensureComponent, 0)
            activityInfo.screenOrientation
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve initial orientation for $packageName/$activityName", e)
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
    
    private fun isPortraitOrientation(orientation: Int): Boolean {
        return when (orientation) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT -> true
            else -> false
        }
    }
    

    
    private fun getPrefs() = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("freeform_window_prefs_v2", Context.MODE_PRIVATE)
    private fun getPrefKey(suffix: String): String {
        val modePrefix = if (desktopMode) "desktop_" else ""
        val screenPrefix = if (screenWidth > screenHeight) "land_" else "port_"
        return "${packageName}_${activityName}_${modePrefix}${screenPrefix}$suffix"
    }

    private fun saveWindowState(width: Int, height: Int, isLandscape: Boolean) {
        getPrefs().edit().apply {
            putInt(getPrefKey("width"), width)
            putInt(getPrefKey("height"), height)
            putBoolean(getPrefKey("is_landscape"), isLandscape)
            apply()
        }
    }
    

    private data class PersistedState(val width: Int, val height: Int, val isLandscape: Boolean)

    private fun restoreWindowState(): PersistedState? {
        val prefs = getPrefs()
        if (!prefs.contains(getPrefKey("width"))) return null
        
        val width = prefs.getInt(getPrefKey("width"), config.width)
        val height = prefs.getInt(getPrefKey("height"), config.height)
        val isLandscape = prefs.getBoolean(getPrefKey("is_landscape"), false)
        if (!isLandscape && (width < (config.width * 0.8f).toInt() || height < (config.height * 0.85f).toInt())) {
            return PersistedState(config.width, config.height, false)
        }
        return PersistedState(width, height, isLandscape)
    }

    fun onSurfaceTextureAvailable(
        surface: SurfaceTexture,
        width: Int,
        height: Int,
        onDisplayReady: (Int) -> Unit
    ) {
        var orientation = resolveInitialOrientation(packageName, activityName)
        var isLandscape = isLandscapeOrientation(orientation)
        var isPortrait = isPortraitOrientation(orientation)
        
        var windowWidth = config.width
        var windowHeight = config.height
        
        val persisted = restoreWindowState()
        if (persisted != null) {
            windowWidth = persisted.width
            windowHeight = persisted.height
            isLandscape = persisted.isLandscape
            Log.i(TAG, "Restored persisted state: ${windowWidth}x${windowHeight}, isLandscape=$isLandscape")
        } else {
            Log.i(TAG, "Resolved orientation: $orientation (landscape=$isLandscape, portrait=$isPortrait) for $packageName/$activityName")
            if (isLandscape && windowWidth < windowHeight) {
                val temp = windowHeight
                windowWidth = (windowHeight * 1.3f).toInt()
                windowHeight = temp.coerceAtMost(config.width)
                Log.i(TAG, "Landscape app detected, adjusted dimensions to ${windowWidth}x${windowHeight}")
            } else if (!isLandscape && windowWidth > windowHeight) {
                val temp = windowWidth
                windowWidth = windowHeight
                windowHeight = temp
                Log.i(TAG, "Portrait adjustment, swapped to ${windowWidth}x${windowHeight}")
            }
        }
        
        stateManager.restoreWindowSize(windowWidth, windowHeight, isLandscape)
        val restoredState = stateManager.state.value
        windowWidth = restoredState.width
        windowHeight = restoredState.height

        saveWindowState(windowWidth, windowHeight, isLandscape)
        
        if (isLandscape) {
            stateManager.onOrientationChanged(true)
        } else {
             stateManager.onOrientationChanged(false)
        }
        
        val (displayWidth, displayHeight) = stateManager.getAppSurfaceDimensions(
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            mode = restoredState.mode
        )

        Log.i(
            TAG,
            "onSurfaceTextureAvailable: window=${windowWidth}x${windowHeight}, " +
                "display=${displayWidth}x${displayHeight}, isLandscape=$isLandscape"
        )

        val initialDensityDpi = computeOptimalDensityDpi(windowWidth, windowHeight)
        surface.setDefaultBufferSize(displayWidth, displayHeight)
        appliedDisplayWidth = displayWidth
        appliedDisplayHeight = displayHeight
        appliedDisplayDensityDpi = initialDensityDpi
        inputInjector.setScale(width, height, displayWidth, displayHeight)

        val displaySurface = Surface(surface)
        this.displaySurface = displaySurface

        scope.launch {
            var attachFinished = false
            var attachTimeoutJob: Job? = null

            suspend fun finishAttach(displayId: Int, onDisplayReady: (Int) -> Unit) {
                if (attachFinished) return
                attachFinished = true
                attachTimeoutJob?.cancel()
                stateManager.markSurfaceReady()
                onDisplayReady(displayId)
                delay(FreeformConstants.DELAY_APP_LAUNCH_VEIL_MS)
                stateManager.dispatch(WindowEvent.AppLaunchComplete)
            }

            fun failAttach(message: String, throwable: Throwable? = null) {
                if (attachFinished) return
                attachFinished = true
                attachTimeoutJob?.cancel()
                if (throwable != null) {
                    Log.e(TAG, message, throwable)
                } else {
                    Log.e(TAG, message)
                }
                stateManager.dispatch(WindowEvent.AppLaunchComplete)
                handler.post { onWindowDead?.invoke() }
            }

            suspend fun launchAppOnDisplay(displayId: Int, onDisplayReady: (Int) -> Unit) {
                repository.launchApp(
                    packageName = packageName,
                    activityName = activityName,
                    displayId = displayId,
                    userId = userId
                ).onSuccess {
                    Log.i(TAG, "App launched: $packageName/$activityName on display $displayId")
                    delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
                    val launchedTaskId = repository.findRunningTaskId(packageName, activityName, userId)
                    if (launchedTaskId == -1 || !repository.isTaskOnDisplay(launchedTaskId, displayId)) {
                        failAttach("App launch did not attach $packageName to display $displayId")
                        return
                    }
                    finishAttach(displayId, onDisplayReady)
                    flushPendingDropIfNeeded(displayId)
                }.onFailure {
                    failAttach("Failed to launch app", it)
                }
            }

            attachTimeoutJob = launch {
                delay(FreeformConstants.DELAY_ATTACH_TIMEOUT_MS)
                failAttach("Timed out waiting for $packageName to attach to freeform display")
            }

            val callback = object : FreeformRepository.FreeformCallback {
                override fun onDisplayAdded(displayId: Int) {
                    Log.i(TAG, "onDisplayAdded: displayId=$displayId, taskId=$taskId, isLandscape=$isLandscape")
                    stateManager.setDisplayId(displayId)
                    inputInjector.setDisplayId(displayId)

                    scope.launch {
                        val resolvedTaskId = if (taskId != -1) {
                            taskId
                        } else {
                            repository.findRunningTaskId(packageName, activityName, userId)
                        }
                        if (resolvedTaskId != -1) {
                            repository.moveRootTaskToDisplay(resolvedTaskId, displayId)
                                .onSuccess {
                                    Log.i(TAG, "Moved task $resolvedTaskId to display $displayId")
                                    delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
                                    if (repository.isTaskOnDisplay(resolvedTaskId, displayId)) {
                                        finishAttach(displayId, onDisplayReady)
                                        flushPendingDropIfNeeded(displayId)
                                    } else {
                                        failAttach("Moved task $resolvedTaskId did not attach to display $displayId")
                                    }
                                }
                                .onFailure { e ->
                                    Log.e(TAG, "Failed to move task $resolvedTaskId, falling back to launch", e)
                                    launchAppOnDisplay(displayId, onDisplayReady)
                                }
                        } else {
                            launchAppOnDisplay(displayId, onDisplayReady)
                        }
                    }
                }

                override fun onDisplayPaused() {
                    Log.d(TAG, "Display paused")
                    stateManager.dispatch(WindowEvent.DisplayPaused)
                }

                override fun onDisplayResumed() {
                    Log.d(TAG, "Display resumed")
                    stateManager.dispatch(WindowEvent.DisplayResumed)
                }

                override fun onDisplayStopped() {
                    Log.d(TAG, "Display stopped - cleaning up window")
                    stateManager.dispatch(WindowEvent.DisplayStopped)
                    handler.post { onWindowDead?.invoke() }
                }
            }

            val result = repository.createDisplay(displaySurface, displayWidth, displayHeight, initialDensityDpi, callback)
            if (result < 0) {
                failAttach("Failed to create display")
            } else {
                Log.d(TAG, "Display creation initiated...")
            }
        }
    }

    fun onBackPress() {
        val currentState = stateManager.state.value
        val displayId = currentState.displayId
        
        if (displayId < 0) {
            Log.w(TAG, "Cannot inject back press: invalid displayId $displayId")
            return
        }
        
        scope.launch {
            repository.injectBackKey(displayId)
                .onSuccess { Log.d(TAG, "Injected back button press to display $displayId") }
                .onFailure { Log.w(TAG, "Failed to inject back button press to display $displayId", it) }
        }
    }

    fun requestFocus() {
        overlayView?.requestFocus()
    }
    fun handleExternalDrop(
        clipData: ClipData,
        dropX: Float,
        dropY: Float,
        permissions: DragAndDropPermissions? = null
    ) {
        if (permissions != null) {
            retainedDragPermissions = permissions
        }
        val currentState = stateManager.state.value
        if (currentState.mode == WindowMode.BUBBLE || currentState.mode == WindowMode.MINI) {
            freeformWindowManager.ensureNormalWindowCapacity(packageName)
            stateManager.onRestoreFromMini()
        }
        freeformWindowManager.bringToFront(packageName)

        val displayId = stateManager.state.value.displayId
        if (displayId == Display.INVALID_DISPLAY || displayId <= 0) {
            pendingDropPayload = clipData to permissions
            return
        }
        dispatchDropToDisplay(clipData, dropX, dropY, displayId)
    }

    private fun flushPendingDropIfNeeded(displayId: Int) {
        val pending = pendingDropPayload ?: return
        pendingDropPayload = null
        handler.postDelayed({
            dispatchDropToDisplay(pending.first, -1f, -1f, displayId)
        }, 280L)
    }

    private fun dispatchDropToDisplay(
        clipData: ClipData,
        dropX: Float,
        dropY: Float,
        displayId: Int
    ) {
        if (clipData.itemCount <= 0) return
        val uris = ArrayList<Uri>()
        val textBuilder = StringBuilder()
        for (i in 0 until clipData.itemCount) {
            val item = clipData.getItemAt(i)
            val uri = item.uri
            if (uri != null && (uri.scheme == "content" || uri.scheme == "file")) {
                uris.add(uri)
            }
            val text = item.text ?: item.coerceToText(context)
            if (!text.isNullOrBlank() && uri == null) {
                if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                textBuilder.append(text)
            }
        }

        val clipboard = context.getSystemService(ClipboardManager::class.java)
        runCatching { clipboard?.setPrimaryClip(clipData) }

        if (uris.isNotEmpty()) {
            val mimeType = resolveDroppedMimeType(clipData.description, uris.first())
            uris.forEach { uri ->
                runCatching {
                    context.grantUriPermission(
                        packageName,
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val sendIntent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    if (textBuilder.isNotEmpty()) {
                        putExtra(Intent.EXTRA_TEXT, textBuilder.toString())
                    }
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mimeType
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    if (textBuilder.isNotEmpty()) {
                        putExtra(Intent.EXTRA_TEXT, textBuilder.toString())
                    }
                }
            }.apply {
                setPackage(packageName)
                this.clipData = clipData
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val options = ActivityOptions.makeBasic().apply {
                launchDisplayId = displayId
            }
            val launched = runCatching {
                if (sendIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivityAsUser(
                        sendIntent,
                        options.toBundle(),
                        UserHandle.of(userId)
                    )
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (launched) {
                return
            }
        }

        val tv = textureViewRef
        if (tv != null && dropX >= 0f && dropY >= 0f && tv.width > 0 && tv.height > 0) {
            val currentState = stateManager.state.value
            val (surfaceW, surfaceH) = stateManager.getAppSurfaceDimensions(
                windowWidth = currentState.width,
                windowHeight = currentState.height,
                mode = currentState.mode
            )
            val targetW = if (appliedDisplayWidth > 0) appliedDisplayWidth else surfaceW
            val targetH = if (appliedDisplayHeight > 0) appliedDisplayHeight else surfaceH
            val scaledX = (dropX.coerceIn(0f, tv.width.toFloat()) / tv.width.coerceAtLeast(1)) * targetW
            val scaledY = (dropY.coerceIn(0f, tv.height.toFloat()) / tv.height.coerceAtLeast(1)) * targetH
            inputInjector.injectMotionEvent(MotionEvent.ACTION_DOWN, scaledX, scaledY)
            inputInjector.injectMotionEvent(MotionEvent.ACTION_UP, scaledX, scaledY)
            handler.postDelayed({
                inputInjector.injectKeyEvent(KeyEvent.KEYCODE_PASTE)
            }, 90L)
        } else {
            inputInjector.injectKeyEvent(KeyEvent.KEYCODE_PASTE)
        }
    }

    private fun resolveDroppedMimeType(description: ClipDescription?, firstUri: Uri): String {
        if (description != null && description.mimeTypeCount > 0) {
            val descMime = description.getMimeType(0)
            if (!descMime.isNullOrBlank() && descMime != ClipDescription.MIMETYPE_TEXT_PLAIN) {
                return descMime
            }
        }
        return runCatching { context.contentResolver.getType(firstUri) }.getOrNull() ?: "*/*"
    }


    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        stateManager.destroy()

        val token = (repository as? FreeformRepositoryImpl)?.getAppToken()
        token?.let {
            val releaseScope = serviceScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
            releaseScope.launch(NonCancellable) {
                try {
                    repository.releaseDisplay(it)
                        .onSuccess { Log.i(TAG, "Display released successfully") }
                        .onFailure { Log.e(TAG, "Failed to release display", it) }
                } finally {
                    if (serviceScope == null) {
                        releaseScope.cancel()
                    }
                }
            }
        }

        displaySurface?.let {
            it.release()
            displaySurface = null
        }
        textureViewRef = null
        overlayView = null

        scope.cancel()
        freeformWindowManager.removeListener(windowEventListener)
        freeformWindowManager.unregisterWindow(packageName)
    }

    fun register(window: FreeformWindowCompose) {
        freeformWindowManager.registerWindow(packageName, window)
    }
    
    fun launchFullscreen(onComplete: () -> Unit) {
        scope.launch {
            try {
                val runningTaskId = if (taskId != -1) {
                    taskId
                } else {
                    repository.findRunningTaskId(packageName, activityName, userId)
                }
                if (runningTaskId != -1) {
                    (repository as? FreeformRepositoryImpl)?.getAppToken()?.let { token ->
                        repository.resizeDisplay(
                            token,
                            displayMetrics.widthPixels,
                            displayMetrics.heightPixels,
                            displayMetrics.densityDpi
                        )
                    }
                    repository.moveRootTaskToDisplay(runningTaskId, Display.DEFAULT_DISPLAY)
                    Log.i(TAG, "Moved running task $runningTaskId for $packageName to DEFAULT_DISPLAY")
                } else {
                    val intent = Intent(Intent.ACTION_MAIN).apply {
                        component = ComponentName(packageName, activityName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    context.startActivityAsUser(intent, UserHandle.of(userId))
                    Log.i(TAG, "Launched $packageName/$activityName in fullscreen")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to transition activity to fullscreen", e)
            } finally {
                onComplete()
            }
        }
    }
}
