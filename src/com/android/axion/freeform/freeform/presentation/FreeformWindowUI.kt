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

import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.axion.freeform.R
import com.android.axion.freeform.freeform.FreeformWindowManager
import com.android.axion.freeform.freeform.InputInjector
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_CORNER_RADIUS_DP
import com.android.axion.freeform.freeform.presentation.components.DesktopTitleBar
import com.android.axion.freeform.freeform.presentation.components.FreeformDropTargetOverlay
import com.android.axion.freeform.freeform.presentation.components.FreeformResizeBorderOverlay
import com.android.axion.freeform.freeform.presentation.components.FreeformResizeBorderState
import com.android.axion.freeform.freeform.presentation.components.FreeformSurfaceSpec
import com.android.axion.freeform.freeform.presentation.components.FreeformWindowMenuActions
import com.android.axion.freeform.freeform.presentation.components.FreeformWindowMenuOverlay
import com.android.axion.freeform.freeform.presentation.components.FreeformWindowMenuState
import com.android.axion.freeform.freeform.presentation.components.FreeformWindowSurface
import com.android.axion.freeform.freeform.presentation.components.SurfaceLuminanceDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val DESKTOP_MODE_CORNER_RADIUS = 12.dp
private const val HANDLE_HIDE_DELAY_MS = 1500L
private const val MENU_AUTO_DISMISS_DELAY_MS = 4000L
private const val PILL_IDLE_DELAY_MS = 2500L
private const val PILL_IDLE_ALPHA = 0.25f
private const val PILL_ACTIVE_ALPHA = 1.0f
private const val PILL_IDLE_FADE_MS = 320
private const val PILL_ACTIVE_FADE_MS = 120
private val LUMINANCE_SAMPLE_DELAYS_MS = longArrayOf(80L, 250L, 600L, 1200L, 2200L)

private data class FullWindowActions(
    val onClose: () -> Unit,
    val onBack: () -> Unit,
    val onMaximizeFullscreen: () -> Unit,
    val onBringToFront: () -> Unit,
    val onSetupTextureView: (TextureView) -> Unit,
    val textureViewListener: TextureView.SurfaceTextureListener,
    val inputInjector: InputInjector
)

private data class WindowBodyUiState(
    val state: WindowState,
    val decorMetrics: FreeformDecorMetrics,
    val decorCornerRadius: Dp,
    val conciseCaption: Boolean,
    val isContentLight: Boolean,
    val sampledTopColor: Color?,
    val pillAlpha: Float,
    val isWindowMenuExpanded: Boolean
)

private data class WindowBodyCallbacks(
    val onSetupTextureView: (TextureView) -> Unit,
    val onPillInteracted: () -> Unit,
    val onResizeStarted: () -> Unit,
    val onResizeEnded: () -> Unit,
    val onDraggingChange: (Boolean) -> Unit,
    val onMenuExpandedChange: (Boolean) -> Unit,
    val onDropdownOffsetChanged: (Float) -> Unit
)

@Composable
fun FreeformWindowContent(
    stateManager: FreeformStateManager,
    stateFlow: StateFlow<WindowState>,
    freeformWindowManager: FreeformWindowManager,
    density: Float,
    scope: CoroutineScope,
    onCloseAndKill: () -> Unit,
    onBack: () -> Unit,
    onBringToFront: () -> Unit,
    onMaximizeFullscreen: () -> Unit,
    onUpdateWindowLayout: (Float, Float, Int, Int, WindowMode) -> Unit,
    onSetupTextureView: (TextureView) -> Unit,
    textureViewListener: TextureView.SurfaceTextureListener,
    inputInjector: InputInjector,
    outsideTouchTrigger: Int = 0,
    isDropTargetHovering: Boolean = false,
    conciseCaptionEnabled: Boolean = true
) {
    val state by stateFlow.collectAsState()
    if (state.isDestroyed) {
        return
    }
    val isBubbleMode = state.mode == WindowMode.BUBBLE
    val windowActions = FullWindowActions(
        onClose = onCloseAndKill,
        onBack = onBack,
        onMaximizeFullscreen = onMaximizeFullscreen,
        onBringToFront = onBringToFront,
        onSetupTextureView = onSetupTextureView,
        textureViewListener = textureViewListener,
        inputInjector = inputInjector
    )
    Box(
        modifier = Modifier
            .then(if (isBubbleMode) Modifier.size(0.dp) else Modifier.fillMaxSize())
            .graphicsLayer { alpha = if (isBubbleMode) 0f else 1f }
    ) {
        FullWindowView(
            state = state,
            stateManager = stateManager,
            scope = scope,
            actions = windowActions,
            outsideTouchTrigger = outsideTouchTrigger,
            isDropTargetHovering = isDropTargetHovering,
            conciseCaptionEnabled = conciseCaptionEnabled
        )
    }
    BubbleModeView(
        state = state,
        stateManager = stateManager,
        freeformWindowManager = freeformWindowManager,
        density = density,
        visible = isBubbleMode,
        onCloseAndKill = onCloseAndKill
    )
    LaunchedEffect(state.x, state.y, state.width, state.height, state.mode) {
        onUpdateWindowLayout(state.x, state.y, state.width, state.height, state.mode)
    }
}

@Composable
private fun FullWindowView(
    state: WindowState,
    stateManager: FreeformStateManager,
    scope: CoroutineScope,
    actions: FullWindowActions,
    outsideTouchTrigger: Int,
    isDropTargetHovering: Boolean,
    conciseCaptionEnabled: Boolean
) {
    val density = LocalDensity.current
    val isDesktopMode = state.mode == WindowMode.DESKTOP
    val decorCornerRadius = if (isDesktopMode) {
        DESKTOP_MODE_CORNER_RADIUS
    } else {
        DESKTOP_CORNER_RADIUS_DP.dp
    }
    val decorMetrics = FreeformDecorMetricsProvider.provide(state.width, density)

    var isResizing by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var hideHandlesJob by remember { mutableStateOf<Job?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    val isNight = isSystemInDarkTheme()
    var isContentLight by remember { mutableStateOf(!isNight) }
    var sampledTopColor by remember { mutableStateOf<Color?>(null) }
    var isWindowMenuExpanded by remember { mutableStateOf(false) }
    var dropdownOffsetX by remember { mutableFloatStateOf(0f) }
    var pillInteractionTick by remember { mutableIntStateOf(0) }

    val conciseCaption = if (isDesktopMode) false else conciseCaptionEnabled
    val luminanceDetector = remember { SurfaceLuminanceDetector() }

    LuminanceSamplingEffect(textureViewRef, state, luminanceDetector) { color, light ->
        sampledTopColor = color
        isContentLight = light
    }
    MenuAutoDismissEffects(outsideTouchTrigger, isWindowMenuExpanded) {
        isWindowMenuExpanded = false
    }

    val pillAlpha = rememberPillAlpha(
        interactionTick = pillInteractionTick,
        isActive = isDragging || isResizing || isWindowMenuExpanded,
        mode = state.mode
    )
    val bodyUiState = WindowBodyUiState(
        state,
        decorMetrics,
        decorCornerRadius,
        conciseCaption,
        isContentLight,
        sampledTopColor,
        pillAlpha,
        isWindowMenuExpanded
    )
    val bodyCallbacks = WindowBodyCallbacks(
        onSetupTextureView = { view ->
            textureViewRef = view
            actions.onSetupTextureView(view)
        },
        onPillInteracted = { pillInteractionTick++ },
        onResizeStarted = {
            hideHandlesJob?.cancel()
            hideHandlesJob = null
            isResizing = true
        },
        onResizeEnded = {
            hideHandlesJob?.cancel()
            hideHandlesJob = scope.launch {
                delay(HANDLE_HIDE_DELAY_MS)
                isResizing = false
            }
        },
        onDraggingChange = { isDragging = it },
        onMenuExpandedChange = { isWindowMenuExpanded = it },
        onDropdownOffsetChanged = { dropdownOffsetX = it }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(decorCornerRadius))
    ) {
        WindowBodyContent(bodyUiState, stateManager, density, actions, bodyCallbacks)
        FullWindowOverlays(
            uiState = bodyUiState,
            stateManager = stateManager,
            density = density,
            actions = actions,
            showResizeBorder = isResizing ||
                isDragging ||
                state.dragOperation != FreeformDragOperation.NONE,
            isDropTargetHovering = isDropTargetHovering,
            dropdownOffsetX = dropdownOffsetX,
            onDismissMenu = {
                isWindowMenuExpanded = false
                pillInteractionTick++
            },
            onCloseMenu = { isWindowMenuExpanded = false }
        )
    }
}

@Composable
private fun MenuAutoDismissEffects(
    outsideTouchTrigger: Int,
    isWindowMenuExpanded: Boolean,
    onDismiss: () -> Unit
) {
    LaunchedEffect(outsideTouchTrigger) {
        if (outsideTouchTrigger > 0 && isWindowMenuExpanded) {
            onDismiss()
        }
    }
    LaunchedEffect(isWindowMenuExpanded) {
        if (isWindowMenuExpanded) {
            delay(MENU_AUTO_DISMISS_DELAY_MS)
            onDismiss()
        }
    }
}

@Composable
private fun BoxScope.FullWindowOverlays(
    uiState: WindowBodyUiState,
    stateManager: FreeformStateManager,
    density: Density,
    actions: FullWindowActions,
    showResizeBorder: Boolean,
    isDropTargetHovering: Boolean,
    dropdownOffsetX: Float,
    onDismissMenu: () -> Unit,
    onCloseMenu: () -> Unit
) {
    val state = uiState.state
    val isDesktopMode = state.mode == WindowMode.DESKTOP
    val isMiniMode = state.mode == WindowMode.MINI
    FreeformResizeBorderOverlay(
        state = FreeformResizeBorderState(
            visible = showResizeBorder,
            sidePadding = uiState.decorMetrics.sidePadding,
            borderWidth = uiState.decorMetrics.resizeBorderWidth,
            cornerRadius = uiState.decorCornerRadius,
            borderColor = resizeBorderColorFor(state.dragOperation),
            hintText = dragHintTextFor(state.dragOperation)
        )
    )
    FreeformDropTargetOverlay(
        visible = isDropTargetHovering,
        cornerRadius = uiState.decorCornerRadius
    )
    FreeformWindowMenuOverlay(
        state = FreeformWindowMenuState(
            expanded = uiState.isWindowMenuExpanded && !isMiniMode,
            isDesktopMode = isDesktopMode,
            isContentLight = uiState.isContentLight,
            conciseCaption = uiState.conciseCaption,
            dropdownStart = computeDropdownStart(
                density,
                dropdownOffsetX,
                state.width,
                uiState.decorMetrics
            ),
            titleBarHeight = uiState.decorMetrics.titleBarHeight,
            menuWidth = uiState.decorMetrics.menuWidth
        ),
        actions = buildWindowMenuActions(
            stateManager = stateManager,
            isDesktopMode = isDesktopMode,
            onMaximizeFullscreen = actions.onMaximizeFullscreen,
            onClose = actions.onClose,
            onDismiss = onDismissMenu,
            onCloseMenu = onCloseMenu
        )
    )
}

@Composable
private fun LuminanceSamplingEffect(
    textureView: TextureView?,
    state: WindowState,
    detector: SurfaceLuminanceDetector,
    onSampled: (Color, Boolean) -> Unit
) {
    LaunchedEffect(
        textureView,
        state.mode,
        state.isSurfaceReady,
        state.isPaused,
        state.isAppLaunching
    ) {
        val view = textureView ?: return@LaunchedEffect
        val skipSampling = state.mode == WindowMode.BUBBLE ||
            state.isPaused ||
            !state.isSurfaceReady ||
            state.isAppLaunching
        if (skipSampling) {
            return@LaunchedEffect
        }
        for (delayMs in LUMINANCE_SAMPLE_DELAYS_MS) {
            delay(delayMs)
            val bitmap = detector.captureBitmap(view)
            val (color, light) = detector.sampleTopColorAndLuminance(bitmap)
            if (color != null) {
                onSampled(color, light)
            }
        }
    }
}

@Composable
private fun rememberPillAlpha(
    interactionTick: Int,
    isActive: Boolean,
    mode: WindowMode
): Float {
    var isPillIdle by remember { mutableStateOf(false) }
    LaunchedEffect(interactionTick, isActive, mode) {
        if (isActive) {
            isPillIdle = false
        } else {
            isPillIdle = false
            delay(PILL_IDLE_DELAY_MS)
            isPillIdle = true
        }
    }
    val pillAlpha by animateFloatAsState(
        targetValue = if (isPillIdle && !isActive) PILL_IDLE_ALPHA else PILL_ACTIVE_ALPHA,
        animationSpec = tween(
            durationMillis = if (isPillIdle) PILL_IDLE_FADE_MS else PILL_ACTIVE_FADE_MS
        ),
        label = "pillAlpha"
    )
    return pillAlpha
}

@Composable
private fun WindowBodyContent(
    uiState: WindowBodyUiState,
    stateManager: FreeformStateManager,
    density: Density,
    actions: FullWindowActions,
    callbacks: WindowBodyCallbacks
) {
    val state = uiState.state
    val isDesktopMode = state.mode == WindowMode.DESKTOP
    val isMiniMode = state.mode == WindowMode.MINI
    val useOverlayHeader = !isDesktopMode && (uiState.conciseCaption || isMiniMode)
    if (useOverlayHeader) {
        Box(modifier = Modifier.fillMaxSize()) {
            WindowSurfaceAndHandles(
                uiState = uiState,
                stateManager = stateManager,
                density = density,
                actions = actions,
                callbacks = callbacks,
                clipAllCorners = true
            )
            WindowTitleBar(
                uiState = uiState,
                stateManager = stateManager,
                actions = actions,
                callbacks = callbacks,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = uiState.decorMetrics.sidePadding)
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            WindowTitleBar(
                uiState = uiState,
                stateManager = stateManager,
                actions = actions,
                callbacks = callbacks,
                modifier = Modifier.padding(horizontal = uiState.decorMetrics.sidePadding)
            )
            Box(modifier = Modifier.weight(1f)) {
                WindowSurfaceAndHandles(
                    uiState = uiState,
                    stateManager = stateManager,
                    density = density,
                    actions = actions,
                    callbacks = callbacks,
                    clipAllCorners = false
                )
            }
        }
    }
}

@Composable
private fun BoxScope.WindowSurfaceAndHandles(
    uiState: WindowBodyUiState,
    stateManager: FreeformStateManager,
    density: Density,
    actions: FullWindowActions,
    callbacks: WindowBodyCallbacks,
    clipAllCorners: Boolean
) {
    val state = uiState.state
    val isDesktopMode = state.mode == WindowMode.DESKTOP
    val isMiniMode = state.mode == WindowMode.MINI
    val showVeil = state.isPaused || !state.isSurfaceReady || state.isAppLaunching
    val surfaceSpec = FreeformSurfaceSpec(
        fallbackWidth = state.width,
        fallbackHeight = state.height,
        sidePadding = uiState.decorMetrics.sidePadding,
        bottomPadding = uiState.decorMetrics.bottomPadding,
        cornerRadius = uiState.decorCornerRadius,
        clipAllCorners = clipAllCorners
    )
    FreeformWindowSurface(
        spec = surfaceSpec,
        showVeil = showVeil,
        appIcon = state.appIcon,
        onSetupTextureView = callbacks.onSetupTextureView,
        textureViewListener = actions.textureViewListener,
        inputInjector = actions.inputInjector
    )
    if (!isMiniMode) {
        FreeformResizeHandles(
            stateManager = stateManager,
            density = density,
            visualState = FreeformResizeVisualState(
                isContentLight = uiState.isContentLight,
                pillAlpha = uiState.pillAlpha,
                isDesktopMode = isDesktopMode
            ),
            callbacks = FreeformResizeCallbacks(
                onBack = actions.onBack,
                onPillInteracted = callbacks.onPillInteracted,
                onResizeStarted = callbacks.onResizeStarted,
                onResizeEnded = callbacks.onResizeEnded
            )
        )
    }
}

@Composable
private fun WindowTitleBar(
    uiState: WindowBodyUiState,
    stateManager: FreeformStateManager,
    actions: FullWindowActions,
    callbacks: WindowBodyCallbacks,
    modifier: Modifier = Modifier
) {
    val state = uiState.state
    val isDesktopMode = state.mode == WindowMode.DESKTOP
    val isMiniMode = state.mode == WindowMode.MINI
    DesktopTitleBar(
        onClose = actions.onClose,
        onBack = actions.onBack,
        onMinimize = if (isDesktopMode) null else ({ stateManager.onMinimize() }),
        onMaximizeFullscreen = if (isDesktopMode) null else actions.onMaximizeFullscreen,
        onDrag = { deltaX, deltaY -> stateManager.onDrag(deltaX, deltaY) },
        onDragStart = {
            actions.onBringToFront()
            callbacks.onDraggingChange(true)
        },
        onDragEnd = {
            stateManager.onDragEnd()
            callbacks.onDraggingChange(false)
        },
        isContentLight = uiState.isContentLight,
        sampledTopColor = uiState.sampledTopColor,
        pillAlpha = uiState.pillAlpha,
        onPillInteracted = callbacks.onPillInteracted,
        isMenuExpanded = uiState.isWindowMenuExpanded,
        onMenuExpandedChange = callbacks.onMenuExpandedChange,
        conciseCaption = uiState.conciseCaption,
        isMiniWindow = isMiniMode,
        isDesktopMode = isDesktopMode,
        onMiniWindowTap = { stateManager.onRestoreFromMini() },
        showWindowMenu = !isMiniMode,
        appIcon = state.appIcon,
        appName = state.appName,
        onDropdownOffsetChanged = callbacks.onDropdownOffsetChanged,
        modifier = modifier
    )
}

@Composable
private fun resizeBorderColorFor(operation: FreeformDragOperation): Color {
    return when (operation) {
        FreeformDragOperation.NEED_REMOVE_CLOSE -> MaterialTheme.colorScheme.error
        FreeformDragOperation.NEED_MAXIMIZE_FULLSCREEN,
        FreeformDragOperation.NEED_MINIATURIZE,
        FreeformDragOperation.NEED_MINIMIZE_BUBBLE -> MaterialTheme.colorScheme.tertiary
        FreeformDragOperation.NONE -> MaterialTheme.colorScheme.primary
    }
}

@Composable
private fun dragHintTextFor(operation: FreeformDragOperation): String? = null

private fun computeDropdownStart(
    density: Density,
    dropdownOffsetX: Float,
    windowWidth: Int,
    decorMetrics: FreeformDecorMetrics
): Dp {
    return with(density) {
        val requestedStart = dropdownOffsetX.toDp()
        val maxStart = (windowWidth.toDp() - decorMetrics.menuWidth - decorMetrics.sidePadding)
            .coerceAtLeast(decorMetrics.sidePadding)
        requestedStart.coerceIn(decorMetrics.sidePadding, maxStart)
    }
}

private fun buildWindowMenuActions(
    stateManager: FreeformStateManager,
    isDesktopMode: Boolean,
    onMaximizeFullscreen: () -> Unit,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
    onCloseMenu: () -> Unit
): FreeformWindowMenuActions {
    fun runAndClose(action: () -> Unit): () -> Unit = {
        action()
        onCloseMenu()
    }
    val freeformOnly: (() -> Unit) -> (() -> Unit)? = { action ->
        if (isDesktopMode) null else runAndClose(action)
    }
    return FreeformWindowMenuActions(
        onDismiss = onDismiss,
        onResizeToFullscreen = runAndClose(stateManager::onResizeToFullscreen),
        onResizeToHalfLeft = runAndClose(stateManager::onResizeToHalfLeft),
        onResizeToHalfRight = runAndClose(stateManager::onResizeToHalfRight),
        onMaximizeFullscreen = runAndClose(onMaximizeFullscreen),
        onMinimize = freeformOnly(stateManager::onMinimize),
        onEnterMiniWindow = freeformOnly(stateManager::onEnterMini),
        onClose = freeformOnly(onClose)
    )
}
