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

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.android.axion.freeform.freeform.FreeformWindowManager
import com.android.axion.freeform.freeform.data.FreeformRepository
import com.android.axion.freeform.freeform.domain.FreeformConstants
import com.android.axion.freeform.freeform.domain.coerceFreeformWindowSize
import com.android.axion.kotlin.math.dpToPx
import com.android.axion.freeform.util.FreeformUtils
import com.android.internal.R as InternalR
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

sealed class WindowEvent {
    data class DisplayCreated(val displayId: Int) : WindowEvent()
    object DisplayPaused : WindowEvent()
    object DisplayResumed : WindowEvent()
    object DisplayStopped : WindowEvent()
    
    object SurfaceSettled : WindowEvent()
    object AppLaunchComplete : WindowEvent()

    data class Drag(val deltaX: Float, val deltaY: Float) : WindowEvent()
    object DragEnd : WindowEvent()

    data class Minimize(val preferCurrentPosition: Boolean = false) : WindowEvent()
    object BubbleTap : WindowEvent()

    object EnterMini : WindowEvent()
    object RestoreFromMini : WindowEvent()

    object ResizeEnd : WindowEvent()


    object ResizeToFullscreen : WindowEvent()
    object ResizeToHalfLeft : WindowEvent()
    object ResizeToHalfRight : WindowEvent()

    data class IconLoaded(val icon: Bitmap) : WindowEvent()
    data class AppNameLoaded(val name: String) : WindowEvent()

    data class OrientationChanged(val isLandscape: Boolean) : WindowEvent()
}

sealed class FreeformEffect {
    data class ResizeDisplay(
        val width: Int,
        val height: Int,
        val completion: CompletableDeferred<Result<Unit>>
    ) : FreeformEffect()
}

enum class WindowMode {
    NORMAL,
    MINI,
    BUBBLE,
    DESKTOP
}

enum class FreeformDragOperation {
    NONE,
    NEED_MINIMIZE_BUBBLE,
    NEED_REMOVE_CLOSE,
    NEED_MINIATURIZE,
    NEED_MAXIMIZE_FULLSCREEN
}

data class WindowState(
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Int,
    val height: Int,
    
    val mode: WindowMode = WindowMode.NORMAL,
    
    val displayId: Int = -1,
    val isPaused: Boolean = false,
    
    val isSurfaceReady: Boolean = false,
    val isAppLaunching: Boolean = true,
    val isDestroyed: Boolean = false,
    
    val savedX: Float = 0f,
    val savedY: Float = 0f,
    val savedWidth: Int,
    val savedHeight: Int,
    val savedBubbleX: Float = -1f,
    val savedBubbleY: Float = -1f,
    
    val appIcon: Bitmap? = null,
    val appName: String = "",
    val isResizing: Boolean = false,
    val dragOperation: FreeformDragOperation = FreeformDragOperation.NONE,
    
    
    val isLandscape: Boolean = false
)

class FreeformStateManager(
    private val context: Context,
    private val repository: FreeformRepository,
    private val scope: CoroutineScope,
    private val windowPackageName: String,
    private val freeformWindowManager: FreeformWindowManager,
    initialWidth: Int,
    initialHeight: Int,
    private var screenWidth: Int,
    private var screenHeight: Int,
    private val densityDpi: Float,
    initialX: Float = 0f,
    initialY: Float = 0f,
    private val initialMode: WindowMode = WindowMode.NORMAL,
    private val onCloseWindowRequested: (() -> Unit)? = null,
    private val onFullscreenRequested: (() -> Unit)? = null
) {
    companion object {
        private const val TAG = "FreeformStateManager"
    }

    private val statusBarHeight: Int
        get() = if (screenWidth > screenHeight) {
            context.dpToPx(24)
        } else {
            context.resources.getDimensionPixelSize(InternalR.dimen.status_bar_height)
                .coerceAtLeast(context.dpToPx(28))
        }

    private val _effect = MutableSharedFlow<FreeformEffect>()
    val effect: SharedFlow<FreeformEffect> = _effect.asSharedFlow()

    private val surfaceEventsManager = SurfaceEventsManager(scope)

    private val eventFlow = MutableSharedFlow<WindowEvent>(extraBufferCapacity = 64)
    private var acceptsDisplayPauseCallback = false

    private var positionAnimJob: Job? = null

    private fun animatePositionTo(targetX: Float, targetY: Float, durationMs: Long = 190L) {
        positionAnimJob?.cancel()
        val startX = currentState.x
        val startY = currentState.y
        if (kotlin.math.abs(targetX - startX) < 1f && kotlin.math.abs(targetY - startY) < 1f) {
            updateState { copy(x = targetX, y = targetY) }
            return
        }
        positionAnimJob = scope.launch {
            val startTime = android.os.SystemClock.uptimeMillis()
            while (isActive) {
                val elapsed = android.os.SystemClock.uptimeMillis() - startTime
                val rawT = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
                val oneMinusT = 1f - rawT
                val eased = 1f - (oneMinusT * oneMinusT * oneMinusT)
                val curX = startX + (targetX - startX) * eased
                val curY = startY + (targetY - startY) * eased
                updateState { copy(x = curX, y = curY) }
                if (rawT >= 1f) break
                delay(8L)
            }
            updateState { copy(x = targetX, y = targetY) }
        }
    }
    private val _state = MutableStateFlow(WindowState(
        x = initialX,
        y = initialY,
        width = initialWidth,
        height = initialHeight,
        mode = initialMode,
        savedWidth = initialWidth,
        savedHeight = initialHeight,
        appName = windowPackageName
    ))
    val state: StateFlow<WindowState> = _state.asStateFlow()
    
    private val currentState: WindowState get() = _state.value
    
    val packageName: String get() = windowPackageName
    
    private val appSurfaceVerticalInset: Int
        get() = context.dpToPx(
            FreeformConstants.DESKTOP_TITLE_BAR_HEIGHT_DP +
                FreeformConstants.RESIZE_HANDLE_BOTTOM_HEIGHT_DP
        )
    fun getAppSurfaceDimensions(
        windowWidth: Int = currentState.width,
        windowHeight: Int = currentState.height,
        mode: WindowMode = currentState.mode
    ): Pair<Int, Int> {
        val surfaceWidth = windowWidth.coerceAtLeast(1)
        val surfaceHeight = if (mode == WindowMode.DESKTOP) {
            windowHeight - appSurfaceVerticalInset
        } else {
            windowHeight
        }.coerceAtLeast(1)

        return surfaceWidth to surfaceHeight
    }

    private fun getDisplayDimensions(): Pair<Int, Int> = getAppSurfaceDimensions()

    private suspend fun resizeDisplaySurface() {
        val (displayWidth, displayHeight) = getDisplayDimensions()
        val completion = CompletableDeferred<Result<Unit>>()
        _effect.emit(FreeformEffect.ResizeDisplay(displayWidth, displayHeight, completion))
        completion.await()
            .onFailure { Log.e(TAG, "Failed to resize display surface", it) }
    }
    
    init {
        scope.launch {
            eventFlow.collect { event ->
                processEvent(event)
            }
        }
        
        scope.launch {
            surfaceEventsManager.veilState.collect { veilState ->
                updateState { 
                    copy(isSurfaceReady = veilState is VeilState.Hidden) 
                }
            }
        }
        
        loadAppInfo()
    }
    
    fun dispatch(event: WindowEvent) {
        if (!eventFlow.tryEmit(event)) {
            scope.launch {
                eventFlow.emit(event)
            }
        }
    }
    
    private fun updateState(transform: WindowState.() -> WindowState) {
        _state.value = currentState.transform()
    }
    
    private suspend fun processEvent(event: WindowEvent) {
        Log.d(TAG, "Processing event: $event")
        
        when (event) {
            is WindowEvent.DisplayCreated -> handleDisplayCreated(event.displayId)
            is WindowEvent.DisplayPaused -> handleDisplayPaused()
            is WindowEvent.DisplayResumed -> handleDisplayResumed()
            is WindowEvent.DisplayStopped -> handleDisplayStopped()
            is WindowEvent.SurfaceSettled -> handleSurfaceSettled()
            is WindowEvent.AppLaunchComplete -> handleAppLaunchComplete()
            
            is WindowEvent.Drag -> handleDrag(event.deltaX, event.deltaY)
            is WindowEvent.DragEnd -> handleDragEnd()
            
            is WindowEvent.Minimize -> handleMinimize(event.preferCurrentPosition)
            is WindowEvent.BubbleTap -> handleBubbleExpand()
            is WindowEvent.EnterMini -> handleEnterMini()
            is WindowEvent.RestoreFromMini -> handleRestoreFromMini()
            
            is WindowEvent.ResizeEnd -> handleResizeEnd()
            is WindowEvent.ResizeToFullscreen -> handleResizeToFullscreen()
            is WindowEvent.ResizeToHalfLeft -> handleResizeToHalf(isLeft = true)
            is WindowEvent.ResizeToHalfRight -> handleResizeToHalf(isLeft = false)

            is WindowEvent.IconLoaded -> updateState { copy(appIcon = event.icon) }
            is WindowEvent.AppNameLoaded -> updateState { copy(appName = event.name) }
            
            is WindowEvent.OrientationChanged -> handleOrientationChanged(event.isLandscape)
        }
    }
    
    private fun handleDisplayCreated(displayId: Int) {
        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.DISPLAY_CREATED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("display_init"))
        updateState { copy(displayId = displayId) }
        freeformWindowManager.registerDisplayId(displayId, windowPackageName)
    }
    
    private suspend fun handleOrientationChanged(isLandscape: Boolean) {
        if (currentState.isLandscape == isLandscape) return
        
        Log.d(TAG, "Orientation changed to landscape=$isLandscape (mode=${currentState.mode})")
        
        updateState { copy(isLandscape = isLandscape) }

        when (currentState.mode) {
            WindowMode.BUBBLE -> snapBubbleToSafeZone()
            WindowMode.MINI -> snapMiniToCorner()
            WindowMode.NORMAL, WindowMode.DESKTOP -> { /* Handled below */ }
        }

        if (currentState.mode != WindowMode.NORMAL && currentState.mode != WindowMode.DESKTOP) return
        
        Log.d(TAG, "Handling window resize for orientation change")
        
        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.RESIZE_STARTED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("orientation_change"))
        
        val currentW = currentState.width
        val currentH = currentState.height
        val targetW = if (isLandscape) maxOf(currentW, currentH) else minOf(currentW, currentH)
        val targetH = if (isLandscape) minOf(currentW, currentH) else maxOf(currentW, currentH)
        val (newWidth, newHeight) = coerceWindowSizeForMode(
            targetW,
            targetH,
            isLandscape
        )

        updateState {
            copy(
                width = newWidth,
                height = newHeight,
                savedWidth = newWidth,
                savedHeight = newHeight,
                isLandscape = isLandscape,
                isPaused = true
            )
        }
        
        resizeDisplaySurface()
        
        delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
        surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("orientation_change"))
        dispatch(WindowEvent.SurfaceSettled)
    }
    
    private fun handleDisplayPaused() {
        if (!acceptsDisplayPauseCallback) {
            Log.d(TAG, "Ignoring stale display pause callback in mode=${currentState.mode}")
            return
        }
        acceptsDisplayPauseCallback = false
        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.DISPLAY_PAUSED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("display_paused"))
        updateState { copy(isPaused = true) }
    }
    
    private fun handleDisplayResumed() {
        acceptsDisplayPauseCallback = false
        updateState { copy(isPaused = false) }
    }
    
    private fun handleDisplayStopped() {
        Log.d(TAG, "Display stopped")
        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.DISPLAY_STOPPED))
    }

    private suspend fun handleSurfaceSettled() {
        Log.d(TAG, "Surface settled")
        updateState { copy(isPaused = false) }
        delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
        surfaceEventsManager.dispatch(SurfaceEvent.SurfaceReady)
        surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("*"))
        surfaceEventsManager.dispatch(SurfaceEvent.HideVeilRequested)
    }
    
    private fun handleAppLaunchComplete() {
        Log.d(TAG, "App launch complete - hiding launch veil")
        updateState { copy(isAppLaunching = false) }
    }
    
    private fun handleDrag(deltaX: Float, deltaY: Float) {
        positionAnimJob?.cancel()
        val minY = statusBarHeight.toFloat()
        val prevOp = currentState.dragOperation

        val nextX: Float
        val nextY: Float
        when (currentState.mode) {
            WindowMode.BUBBLE -> {
                val maxY = maxOf(minY, (screenHeight - currentState.height).toFloat())
                val maxBubbleX = maxOf(0f, (screenWidth - currentState.width).toFloat())
                nextX = (currentState.x + deltaX).coerceIn(0f, maxBubbleX)
                nextY = (currentState.y + deltaY).coerceIn(minY, maxY)
            }
            WindowMode.NORMAL -> {
                val minDragY = -context.dpToPx(24).toFloat()
                val maxY = maxOf(minY, (screenHeight - 36).toFloat())
                nextX = currentState.x + deltaX
                nextY = (currentState.y + deltaY).coerceIn(minDragY, maxY)
            }
            WindowMode.MINI, WindowMode.DESKTOP -> {
                val maxY = maxOf(minY, (screenHeight - 36).toFloat())
                nextX = currentState.x + deltaX
                nextY = (currentState.y + deltaY).coerceIn(minY, maxY)
            }
        }

        val newOp = if ((currentState.mode == WindowMode.NORMAL || currentState.mode == WindowMode.MINI) && !currentState.isResizing) {
            val removeThresholdY = screenHeight * FreeformConstants.REMOVE_Y_SCALE
            val windowTriggerY = if (screenWidth > screenHeight) {
                nextY + (currentState.height * 0.72f)
            } else {
                nextY + (currentState.height * 0.55f)
            }
            val outSizeX = currentState.width * FreeformConstants.OUT_SIZE_X_RATIO
            val topMiniThresholdY = statusBarHeight + context.dpToPx(28).toFloat()
            when {
                nextY >= removeThresholdY || windowTriggerY >= removeThresholdY -> {
                    FreeformDragOperation.NEED_REMOVE_CLOSE
                }
                currentState.mode == WindowMode.NORMAL && nextY <= topMiniThresholdY -> {
                    FreeformDragOperation.NEED_MINIATURIZE
                }
                nextX < -outSizeX || (nextX + currentState.width) > (screenWidth + outSizeX) -> {
                    FreeformDragOperation.NEED_MINIMIZE_BUBBLE
                }
                else -> FreeformDragOperation.NONE
            }
        } else {
            FreeformDragOperation.NONE
        }

        if (newOp == FreeformDragOperation.NEED_MINIATURIZE) {
            val isLand = currentState.isLandscape
            val miniW = context.dpToPx(
                if (isLand) FreeformConstants.MINI_WIDTH_LANDSCAPE_DP
                else FreeformConstants.MINI_WIDTH_PORTRAIT_DP
            )
            val miniH = context.dpToPx(
                if (isLand) FreeformConstants.MINI_HEIGHT_LANDSCAPE_DP
                else FreeformConstants.MINI_HEIGHT_PORTRAIT_DP
            )
            val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
            val centerX = nextX + currentState.width / 2f
            val targetX = if (centerX < screenWidth / 2f) margin else (screenWidth - miniW - margin)
            val targetY = statusBarHeight + margin
            val cornerFlipped = freeformWindowManager.showMiniPlaceholder(targetX, targetY, miniW, miniH)
            if (cornerFlipped) {
                performHapticFeedback()
            }
        } else if (prevOp == FreeformDragOperation.NEED_MINIATURIZE) {
            freeformWindowManager.hideMiniPlaceholder()
        }

        if (newOp != prevOp) {
            if (newOp != FreeformDragOperation.NONE) {
                performHapticFeedback()
            }
            if (newOp == FreeformDragOperation.NEED_REMOVE_CLOSE) {
                freeformWindowManager.showRemoveZone()
                freeformWindowManager.setRemoveZoneHovering(true)
            } else if (prevOp == FreeformDragOperation.NEED_REMOVE_CLOSE) {
                freeformWindowManager.setRemoveZoneHovering(false)
                freeformWindowManager.hideRemoveZone()
            }
        }

        updateState {
            copy(
                x = nextX,
                y = nextY,
                dragOperation = newOp,
            )
        }
    }

    private suspend fun handleDragEnd() {
        val op = currentState.dragOperation
        if (op == FreeformDragOperation.NEED_REMOVE_CLOSE) {
            freeformWindowManager.setRemoveZoneHovering(false)
            freeformWindowManager.hideRemoveZone()
            updateState { copy(dragOperation = FreeformDragOperation.NONE) }
            onCloseWindowRequested?.invoke()
            return
        }
        if (op == FreeformDragOperation.NEED_MINIMIZE_BUBBLE) {
            updateState { copy(dragOperation = FreeformDragOperation.NONE) }
            handleMinimize(preferCurrentPosition = true)
            return
        }
        if (op == FreeformDragOperation.NEED_MINIATURIZE) {
            freeformWindowManager.hideMiniPlaceholder()
            updateState { copy(dragOperation = FreeformDragOperation.NONE) }
            handleEnterMini()
            return
        }
        updateState { copy(dragOperation = FreeformDragOperation.NONE) }
        when (currentState.mode) {
            WindowMode.BUBBLE -> snapBubbleToSafeZone()
            WindowMode.MINI -> snapMiniToCorner()
            WindowMode.NORMAL, WindowMode.DESKTOP -> clampWindowToSafeZone()
        }
    }
    
    private suspend fun handleMinimize(preferCurrentPosition: Boolean) {
        if (currentState.mode != WindowMode.NORMAL && currentState.mode != WindowMode.MINI) {
            Log.d(TAG, "Minimize ignored for mode=${currentState.mode}")
            return
        }
        positionAnimJob?.cancel()
        val slot = freeformWindowManager.getNextBubbleSlot(windowPackageName)
        val bubbleSizePx = context.dpToPx(FreeformConstants.BUBBLE_SIZE_DP)
        val topOffset = statusBarHeight
        val slotSpacing = context.dpToPx(8)
        val edgeMargin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val safeBottom = context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        val maxBubbleY = maxOf(
            topOffset.toFloat(),
            (screenHeight - safeBottom - bubbleSizePx).toFloat()
        )

        val bubbleX: Float
        val bubbleY: Float

        if (preferCurrentPosition) {
            val windowCenterX = currentState.x + currentState.width / 2f
            val windowCenterY = currentState.y + currentState.height / 2f

            bubbleX = if (windowCenterX < screenWidth / 2f) {
                edgeMargin.toFloat()
            } else {
                (screenWidth - bubbleSizePx - edgeMargin).toFloat()
            }
            bubbleY = (windowCenterY - bubbleSizePx / 2f)
                .coerceIn(topOffset.toFloat(), maxBubbleY)
        } else {
            val windowCenterX = currentState.x + currentState.width / 2f
            bubbleX = if (currentState.savedBubbleX >= 0f) {
                currentState.savedBubbleX
            } else if (windowCenterX < screenWidth / 2f) {
                edgeMargin.toFloat()
            } else {
                (screenWidth - bubbleSizePx - edgeMargin).toFloat()
            }
            bubbleY = (topOffset + (slot * (bubbleSizePx + slotSpacing))).toFloat()
                .coerceIn(topOffset.toFloat(), maxBubbleY)
        }

        val preserveWidth = if (currentState.mode == WindowMode.MINI) currentState.savedWidth else currentState.width
        val preserveHeight = if (currentState.mode == WindowMode.MINI) currentState.savedHeight else currentState.height
        updateState {
            copy(
                mode = WindowMode.BUBBLE,
                savedX = x,
                savedY = y,
                savedWidth = preserveWidth,
                savedHeight = preserveHeight,
                x = bubbleX,
                y = bubbleY,
                width = bubbleSizePx,
                height = bubbleSizePx,
                dragOperation = FreeformDragOperation.NONE
            )
        }

        val displayId = currentState.displayId
        if (displayId >= 0) {
            acceptsDisplayPauseCallback = true
            repository.pauseDisplay(displayId)
        }
    }
    
    private suspend fun handleBubbleExpand() {
        positionAnimJob?.cancel()
        acceptsDisplayPauseCallback = false
        freeformWindowManager.ensureNormalWindowCapacity(windowPackageName)
        freeformWindowManager.releaseBubbleSlot(windowPackageName)

        val (targetWidth, targetHeight) = coerceWindowSizeForMode(
            currentState.savedWidth,
            currentState.savedHeight
        )

        val safeBottom = context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        val minY = statusBarHeight.toFloat()
        val maxY = maxOf(minY, (screenHeight - safeBottom - targetHeight).toFloat())

        val centeredX = ((screenWidth - targetWidth) / 2f).coerceAtLeast(0f)
        val centeredY = (
            minY + (screenHeight - safeBottom - minY - targetHeight) / 2f
        ).coerceIn(minY, maxY)
        updateState {
            copy(
                mode = WindowMode.NORMAL,
                x = centeredX,
                y = centeredY,
                width = targetWidth,
                height = targetHeight,
                savedBubbleX = x,
                savedBubbleY = y,
                isPaused = true
            )
        }

        val displayId = currentState.displayId
        if (displayId >= 0) {
            surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.BUBBLE_EXPAND))
            surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("bubble_expand"))
            
            val result = repository.resumeDisplay(displayId)
            result.onSuccess {
                resizeDisplaySurface()
                delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
                dispatch(WindowEvent.SurfaceSettled)
                surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("bubble_expand"))
            }.onFailure {
                Log.e(TAG, "Failed to resume display", it)
                surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("bubble_expand"))
                dispatch(WindowEvent.SurfaceSettled)
            }
        } else {
            dispatch(WindowEvent.SurfaceSettled)
        }
    }

    private suspend fun handleEnterMini() {
        if (currentState.mode != WindowMode.NORMAL) return
        positionAnimJob?.cancel()
        performHapticFeedback()
        val isLand = currentState.isLandscape
        val miniW = context.dpToPx(
            if (isLand) FreeformConstants.MINI_WIDTH_LANDSCAPE_DP
            else FreeformConstants.MINI_WIDTH_PORTRAIT_DP
        )
        val miniH = context.dpToPx(
            if (isLand) FreeformConstants.MINI_HEIGHT_LANDSCAPE_DP
            else FreeformConstants.MINI_HEIGHT_PORTRAIT_DP
        )
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val centerX = currentState.x + currentState.width / 2f
        val targetX = if (centerX < screenWidth / 2f) {
            margin.toFloat()
        } else {
            (screenWidth - miniW - margin).toFloat()
        }
        val minY = (statusBarHeight + margin).toFloat()
        val maxY = maxOf(minY, (screenHeight - context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP) - miniH - margin).toFloat())
        val centerY = currentState.y + currentState.height / 2f
        val targetY = if (currentState.y <= minY || centerY < screenHeight * 0.58f) minY else maxY

        val origX = currentState.x
        val origY = currentState.y
        val origW = currentState.width
        val origH = currentState.height
        updateState {
            copy(
                mode = WindowMode.MINI,
                savedX = origX,
                savedY = origY,
                savedWidth = origW,
                savedHeight = origH,
                x = targetX,
                y = targetY,
                width = miniW,
                height = miniH,
                isResizing = false,
                isPaused = false,
                dragOperation = FreeformDragOperation.NONE
            )
        }
        delay(220L)
        resizeDisplaySurface()
        dispatch(WindowEvent.SurfaceSettled)
    }

    private suspend fun handleRestoreFromMini() {
        if (currentState.mode == WindowMode.BUBBLE) {
            handleBubbleExpand()
            return
        }
        if (currentState.mode != WindowMode.MINI) return
        positionAnimJob?.cancel()
        freeformWindowManager.ensureNormalWindowCapacity(windowPackageName)
        performHapticFeedback()
        val (targetWidth, targetHeight) = coerceWindowSizeForMode(
            currentState.savedWidth,
            currentState.savedHeight
        )
        val safeBottom = context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        val minY = statusBarHeight.toFloat()
        val maxY = maxOf(minY, (screenHeight - safeBottom - targetHeight).toFloat())
        val centeredX = ((screenWidth - targetWidth) / 2f).coerceAtLeast(0f)
        val centeredY = (minY + (screenHeight - safeBottom - minY - targetHeight) / 2f).coerceIn(minY, maxY)

        updateState {
            copy(
                mode = WindowMode.NORMAL,
                x = centeredX,
                y = centeredY,
                width = targetWidth,
                height = targetHeight,
                dragOperation = FreeformDragOperation.NONE,
                isPaused = false
            )
        }
        resizeDisplaySurface()
        dispatch(WindowEvent.SurfaceSettled)
    }

    private fun snapMiniToCorner() {
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val miniW = currentState.width
        val miniH = currentState.height
        val centerX = currentState.x + miniW / 2f
        val snappedX = if (centerX < screenWidth / 2f) {
            margin.toFloat()
        } else {
            (screenWidth - miniW - margin).toFloat()
        }
        val minY = (statusBarHeight + margin).toFloat()
        val safeBottom = context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        val maxY = maxOf(minY, (screenHeight - safeBottom - miniH - margin).toFloat())
        val centerY = currentState.y + miniH / 2f
        val snappedY = if (centerY < screenHeight / 2f) minY else maxY
        animatePositionTo(snappedX, snappedY, 190L)
    }

    private fun handleResizeStart() {
        positionAnimJob?.cancel()
        updateState { copy(isResizing = true, dragOperation = FreeformDragOperation.NONE) }
        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.RESIZE_STARTED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("resize"))
        updateState { copy(isPaused = true) }
    }
    
    private fun coerceWindowSizeForMode(
        newWidth: Int,
        newHeight: Int,
        isLandscape: Boolean = currentState.isLandscape
    ): Pair<Int, Int> {
        if (currentState.mode == WindowMode.DESKTOP) {
            val minWidth = context.dpToPx(FreeformConstants.DESKTOP_MIN_WIDTH_DP)
            val minHeight = context.dpToPx(FreeformConstants.DESKTOP_MIN_HEIGHT_DP)
            val taskbarHeight = context.dpToPx(FreeformConstants.DESKTOP_TASKBAR_HEIGHT_DP)

            val maxWidth = screenWidth.coerceAtLeast(minWidth)
            val maxHeight = (screenHeight - taskbarHeight).coerceAtLeast(minHeight)

            return newWidth.coerceIn(minWidth, maxWidth) to newHeight.coerceIn(minHeight, maxHeight)
        }

        val baseMinWidth = context.dpToPx(FreeformConstants.MIN_WINDOW_WIDTH_DP)
        val baseMinHeight = context.dpToPx(FreeformConstants.MIN_WINDOW_HEIGHT_DP.toInt())
        val minWidth = if (isLandscape) baseMinHeight else baseMinWidth
        val minHeight = if (isLandscape) baseMinWidth else baseMinHeight
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val maxWidth = (screenWidth - margin * 2).coerceAtLeast(minWidth)
        val maxHeight = (screenHeight - statusBarHeight - margin).coerceAtLeast(minHeight)

        return coerceFreeformWindowSize(
            newWidth,
            newHeight,
            minWidth,
            minHeight,
            maxWidth,
            maxHeight
        )
    }

    private fun handleResize(newWidth: Int, newHeight: Int, newX: Float) {
        val baseMinWidth = context.dpToPx(FreeformConstants.MIN_WINDOW_WIDTH_DP)
        val baseMinHeight = context.dpToPx(FreeformConstants.MIN_WINDOW_HEIGHT_DP.toInt())
        val minW = if (currentState.isLandscape) baseMinHeight else baseMinWidth
        val minH = if (currentState.isLandscape) baseMinWidth else baseMinHeight
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val maxW = (screenWidth - margin * 2).coerceAtLeast(minW)
        val maxH = (screenHeight - statusBarHeight - margin).coerceAtLeast(minH)

        val nextOp = if (currentState.mode == WindowMode.NORMAL) {
            when {
                newWidth < (minW * 0.88f).toInt() || newHeight < (minH * 0.88f).toInt() -> {
                    FreeformDragOperation.NEED_MINIATURIZE
                }
                (newWidth >= (maxW * 0.96f).toInt() && newHeight >= (maxH * 0.92f).toInt()) ||
                    newHeight >= (maxH * 0.94f).toInt() -> {
                    FreeformDragOperation.NEED_MAXIMIZE_FULLSCREEN
                }
                else -> FreeformDragOperation.NONE
            }
        } else {
            FreeformDragOperation.NONE
        }
        if (nextOp == FreeformDragOperation.NEED_MINIATURIZE) {
            val isLand = currentState.isLandscape
            val miniW = context.dpToPx(
                if (isLand) FreeformConstants.MINI_WIDTH_LANDSCAPE_DP
                else FreeformConstants.MINI_WIDTH_PORTRAIT_DP
            )
            val miniH = context.dpToPx(
                if (isLand) FreeformConstants.MINI_HEIGHT_LANDSCAPE_DP
                else FreeformConstants.MINI_HEIGHT_PORTRAIT_DP
            )
            val effectiveX = if (newX.isNaN()) currentState.x else newX
            val centerX = effectiveX + currentState.width / 2f
            val targetX = if (centerX < screenWidth / 2f) margin else (screenWidth - miniW - margin)
            val minY = statusBarHeight + margin
            val safeBottom = context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
            val maxY = maxOf(minY, screenHeight - safeBottom - miniH - margin)
            val centerY = currentState.y + currentState.height / 2f
            val targetY = if (currentState.y <= minY || centerY < screenHeight * 0.58f) minY else maxY
            freeformWindowManager.showMiniPlaceholder(targetX, targetY, miniW, miniH)
        } else if (currentState.dragOperation == FreeformDragOperation.NEED_MINIATURIZE) {
            freeformWindowManager.hideMiniPlaceholder()
        }
        if (nextOp != currentState.dragOperation && nextOp != FreeformDragOperation.NONE) {
            performHapticFeedback()
        }

        val (width, height) = coerceWindowSizeForMode(newWidth, newHeight)

        if (newX.isNaN()) {
            updateState { copy(width = width, height = height, dragOperation = nextOp) }
        } else {
            updateState { copy(width = width, height = height, x = newX, dragOperation = nextOp) }
        }
    }

    private suspend fun handleResizeEnd() {
        val op = currentState.dragOperation
        freeformWindowManager.hideMiniPlaceholder()
        if (op == FreeformDragOperation.NEED_MINIATURIZE && currentState.mode == WindowMode.NORMAL) {
            surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("resize"))
            dispatch(WindowEvent.SurfaceSettled)
            handleEnterMini()
            return
        }
        if (op == FreeformDragOperation.NEED_MAXIMIZE_FULLSCREEN && currentState.mode == WindowMode.NORMAL && onFullscreenRequested != null) {
            updateState { copy(isResizing = false, dragOperation = FreeformDragOperation.NONE) }
            surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("resize"))
            onFullscreenRequested.invoke()
            return
        }
        updateState {
            copy(
                isResizing = false,
                dragOperation = FreeformDragOperation.NONE,
                savedWidth = width,
                savedHeight = height
            ) 
        }

        resizeDisplaySurface()
        surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("resize"))
        dispatch(WindowEvent.SurfaceSettled)
    }
    

    private suspend fun handleResizeToFullscreen() {
        if (currentState.mode != WindowMode.DESKTOP) return

        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.RESIZE_STARTED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("resize_fullscreen"))

        val taskbarHeight = context.dpToPx(FreeformConstants.DESKTOP_TASKBAR_HEIGHT_DP)
        val statusBarHeight = context.dpToPx(FreeformConstants.DESKTOP_STATUS_BAR_HEIGHT_DP)
        val targetWidth = screenWidth
        val targetHeight = screenHeight - taskbarHeight - statusBarHeight
        val targetX = 0f
        val targetY = statusBarHeight.toFloat()

        updateState {
            copy(
                x = targetX,
                y = targetY,
                width = targetWidth,
                height = targetHeight,
                isPaused = true
            )
        }

        resizeDisplaySurface()

        delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
        surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("resize_fullscreen"))
        dispatch(WindowEvent.SurfaceSettled)
    }

    private suspend fun handleResizeToHalf(isLeft: Boolean) {
        if (currentState.mode != WindowMode.DESKTOP) return

        surfaceEventsManager.dispatch(SurfaceEvent.ShowVeilRequested(VeilReason.RESIZE_STARTED))
        surfaceEventsManager.dispatch(SurfaceEvent.OperationStarted("resize_half"))

        val taskbarHeight = context.dpToPx(FreeformConstants.DESKTOP_TASKBAR_HEIGHT_DP)
        val statusBarHeight = context.dpToPx(FreeformConstants.DESKTOP_STATUS_BAR_HEIGHT_DP)
        val targetWidth = screenWidth / 2
        val targetHeight = screenHeight - taskbarHeight - statusBarHeight
        val targetX = if (isLeft) 0f else (screenWidth / 2).toFloat()
        val targetY = statusBarHeight.toFloat()

        updateState {
            copy(
                x = targetX,
                y = targetY,
                width = targetWidth,
                height = targetHeight,
                isPaused = true
            )
        }

        resizeDisplaySurface()

        delay(FreeformConstants.DELAY_SURFACE_SETTLE_MS)
        surfaceEventsManager.dispatch(SurfaceEvent.OperationCompleted("resize_half"))
        dispatch(WindowEvent.SurfaceSettled)
    }

    private fun snapBubbleToSafeZone() {
        val bubbleSize = currentState.width
        val isLandscape = currentState.isLandscape

        val safeTop = if (isLandscape) {
            context.dpToPx(16)
        } else {
            statusBarHeight
        }
        
        val safeBottom = if (isLandscape) {
            context.dpToPx(16)
        } else {
            context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        }
        
        val safeEdge = context.dpToPx(FreeformConstants.SAFE_ZONE_EDGE_DP)
        
        val minY = safeTop.toFloat()
        val maxY = maxOf(minY, (screenHeight - safeBottom - bubbleSize).toFloat())
        val clampedY = currentState.y.coerceIn(minY, maxY)
        
        val centerX = currentState.x + bubbleSize / 2f
        val screenCenter = screenWidth / 2f
        val snappedX = if (centerX < screenCenter) {
            safeEdge.toFloat()
        } else {
            (screenWidth - bubbleSize - safeEdge).toFloat()
        }
        
        animatePositionTo(snappedX, clampedY, 200L)
    }
    
    private fun clampWindowToSafeZone() {
        val isScreenLandscape = screenWidth > screenHeight
        val safeTop = statusBarHeight
        val safeBottom = if (isScreenLandscape) context.dpToPx(16) else context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)

        val minY = safeTop.toFloat()
        val maxY = maxOf(minY, (screenHeight - safeBottom - 56).toFloat())
        val clampedY = currentState.y.coerceIn(minY, maxY)

        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP).toFloat()
        val minX = if (isScreenLandscape) -(currentState.width / 5f) else -(currentState.width / 3f)
        val maxX = maxOf(minX, (screenWidth - currentState.width * (if (isScreenLandscape) 0.8f else 0.67f)))
        val clampedX = currentState.x.coerceIn(minX, maxX)

        animatePositionTo(clampedX, clampedY, 180L)
    }
    
    private fun performHapticFeedback() {
        FreeformUtils.vibrateIfEnabled(context, 24L)
    }
    
    private fun loadAppInfo() {
        scope.launch {
            repository.getAppIcon(windowPackageName)
                .onSuccess { dispatch(WindowEvent.IconLoaded(it)) }
            repository.getAppLabel(windowPackageName)
                .onSuccess { dispatch(WindowEvent.AppNameLoaded(it)) }
        }
    }
    
    fun loadAppIcon() {
        loadAppInfo()
    }
    
    fun onDrag(deltaX: Float, deltaY: Float) {
        if (!eventFlow.tryEmit(WindowEvent.Drag(deltaX, deltaY))) {
            dispatch(WindowEvent.Drag(deltaX, deltaY))
        }
    }
    
    fun onDragEnd() {
        dispatch(WindowEvent.DragEnd)
    }
    
    fun onMinimize() {
        dispatch(WindowEvent.Minimize())
    }
    
    fun onBubbleTap() {
        dispatch(WindowEvent.BubbleTap)
    }
    
    fun onEnterMini() {
        dispatch(WindowEvent.EnterMini)
    }

    fun onRestoreFromMini() {
        dispatch(WindowEvent.RestoreFromMini)
    }
    fun onResizeStart() {
        handleResizeStart()
    }
    
    fun onResize(width: Int, height: Int) {
        handleResize(width, height, Float.NaN)
    }

    fun onResizeWithPosition(width: Int, height: Int, x: Float) {
        handleResize(width, height, x)
    }

    fun restoreWindowSize(width: Int, height: Int, isLandscape: Boolean) {
        val (coercedWidth, coercedHeight) = coerceWindowSizeForMode(width, height, isLandscape)
        val isScreenLandscape = screenWidth > screenHeight
        val safeTop = statusBarHeight
        val safeBottom = if (isScreenLandscape) context.dpToPx(16) else context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
        val minY = safeTop.toFloat()
        val maxY = maxOf(minY, (screenHeight - safeBottom - coercedHeight).toFloat())
        val centeredX = ((screenWidth - coercedWidth) / 2f).coerceAtLeast(0f)
        val centeredY = (minY + (screenHeight - safeBottom - minY - coercedHeight) / 2f).coerceIn(minY, maxY)
        updateState {
            copy(
                x = centeredX,
                y = centeredY,
                width = coercedWidth,
                height = coercedHeight,
                savedWidth = coercedWidth,
                savedHeight = coercedHeight,
                isLandscape = isLandscape
            )
        }
    }
    private fun resolveNonOverlappingCenter(
        baseX: Float,
        baseY: Float,
        targetWidth: Int,
        targetHeight: Int,
        minY: Float,
        maxY: Float
    ): Pair<Float, Float> {
        val overlapThreshold = context.dpToPx(20).toFloat()
        val hasOverlappingSibling = freeformWindowManager.getAllWindows().any { (pkg, win) ->
            if (pkg == windowPackageName || win.desktopMode) return@any false
            val st = win.stateManager.state.value
            st.mode == WindowMode.NORMAL &&
                kotlin.math.abs(st.x - baseX) < overlapThreshold &&
                kotlin.math.abs(st.y - baseY) < overlapThreshold
        }
        if (!hasOverlappingSibling) return baseX to baseY
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP).toFloat()
        val maxX = maxOf(margin, (screenWidth - targetWidth - margin))
        val offsetX = (baseX + context.dpToPx(18)).coerceIn(margin, maxX)
        val offsetY = (baseY + context.dpToPx(24)).coerceIn(minY, maxY)
        return offsetX to offsetY
    }
    
    fun onResizeEnd() {
        dispatch(WindowEvent.ResizeEnd)
    }
    

    fun onResizeToFullscreen() {
        dispatch(WindowEvent.ResizeToFullscreen)
    }

    fun onResizeToHalfLeft() {
        dispatch(WindowEvent.ResizeToHalfLeft)
    }

    fun onResizeToHalfRight() {
        dispatch(WindowEvent.ResizeToHalfRight)
    }

    fun setDisplayId(displayId: Int) {
        dispatch(WindowEvent.DisplayCreated(displayId))
    }
    
    fun onOrientationChanged(isLandscape: Boolean) {
        dispatch(WindowEvent.OrientationChanged(isLandscape))
    }
    fun onBubblePositionUpdate(newY: Float) {
        animatePositionTo(currentState.x, newY, 170L)
    }
    

    fun onScreenDimensionsChanged(width: Int, height: Int) {
        if (this.screenWidth == width && this.screenHeight == height) return
        this.screenWidth = width
        this.screenHeight = height
        Log.d(TAG, "Screen dimensions updated in $windowPackageName: ${width}x${height}")
        scope.launch {
            when (currentState.mode) {
                WindowMode.BUBBLE -> snapBubbleToSafeZone()
                WindowMode.MINI -> snapMiniToCorner()
                WindowMode.NORMAL, WindowMode.DESKTOP -> {
                    val isScreenLandscape = width > height
                    val desiredH = if (isScreenLandscape && !currentState.isLandscape) {
                        (height * 0.80f).toInt()
                    } else if (!isScreenLandscape && !currentState.isLandscape) {
                        (maxOf(width, height) * FreeformConstants.SCALE_BASE_LANDSCAPE).toInt()
                    } else {
                        currentState.height
                    }
                    val desiredW = if (isScreenLandscape && !currentState.isLandscape) {
                        (desiredH * 0.58f).toInt()
                    } else if (!isScreenLandscape && !currentState.isLandscape) {
                        (minOf(width, height) * FreeformConstants.SCALE_BASE_PORTRAIT).toInt()
                    } else {
                        currentState.width
                    }
                    val (coercedWidth, coercedHeight) = coerceWindowSizeForMode(
                        desiredW,
                        desiredH,
                        currentState.isLandscape
                    )
                    val safeTop = statusBarHeight
                    val safeBottom = if (isScreenLandscape) context.dpToPx(16) else context.dpToPx(FreeformConstants.SAFE_ZONE_BOTTOM_DP)
                    val minY = safeTop.toFloat()
                    val maxY = maxOf(minY, (height - safeBottom - coercedHeight).toFloat())
                    val centeredX = ((width - coercedWidth) / 2f).coerceAtLeast(0f)
                    val centeredY = (minY + (height - safeBottom - minY - coercedHeight) / 2f).coerceIn(minY, maxY)
                    updateState {
                        copy(
                            x = centeredX,
                            y = centeredY,
                            width = coercedWidth,
                            height = coercedHeight,
                            savedWidth = coercedWidth,
                            savedHeight = coercedHeight
                        )
                    }
                    resizeDisplaySurface()
                    dispatch(WindowEvent.SurfaceSettled)
                }
            }
        }
    }
    
    fun isSurfaceReady(): Boolean = currentState.isSurfaceReady
    
    fun markSurfaceReady() {
        dispatch(WindowEvent.SurfaceSettled)
    }
    
    fun destroy() {
        positionAnimJob?.cancel()
        if (currentState.dragOperation == FreeformDragOperation.NEED_MINIATURIZE) {
            freeformWindowManager.hideMiniPlaceholder()
        } else if (currentState.dragOperation == FreeformDragOperation.NEED_REMOVE_CLOSE) {
            freeformWindowManager.setRemoveZoneHovering(false)
            freeformWindowManager.hideRemoveZone()
        }
        val displayId = currentState.displayId
        if (displayId >= 0) {
            freeformWindowManager.unregisterDisplayId(displayId)
        }
        updateState { copy(isDestroyed = true) }
    }
}
