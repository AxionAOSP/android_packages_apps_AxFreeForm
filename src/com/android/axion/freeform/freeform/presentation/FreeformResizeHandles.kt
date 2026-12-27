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
import android.view.WindowManager
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_MIN_HEIGHT_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_MIN_WIDTH_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_TASKBAR_HEIGHT_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.MIN_WINDOW_HEIGHT_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.MIN_WINDOW_WIDTH_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.WINDOW_SCREEN_MARGIN_DP
import com.android.axion.freeform.freeform.domain.coerceFreeformWindowSize
import com.android.axion.freeform.freeform.presentation.components.BottomResizeBar
import kotlin.math.roundToInt

internal data class FreeformResizeVisualState(
    val isContentLight: Boolean,
    val pillAlpha: Float = 1f,
    val isDesktopMode: Boolean = false
)

internal data class FreeformResizeCallbacks(
    val onBack: () -> Unit,
    val onPillInteracted: () -> Unit,
    val onResizeStarted: () -> Unit,
    val onResizeEnded: () -> Unit
)

private data class ResizeBounds(
    val minWidthPx: Int,
    val minHeightPx: Int,
    val maxWidthPx: Int,
    val maxHeightPx: Int
)

@Composable
internal fun BoxScope.FreeformResizeHandles(
    stateManager: FreeformStateManager,
    density: Density,
    visualState: FreeformResizeVisualState,
    callbacks: FreeformResizeCallbacks
) {
    val context = LocalContext.current
    val bounds = computeResizeBounds(
        context = context,
        density = density,
        isLandscape = stateManager.state.value.isLandscape,
        isDesktopMode = visualState.isDesktopMode
    )
    var initialWidth by remember { mutableIntStateOf(0) }
    var initialHeight by remember { mutableIntStateOf(0) }
    var initialX by remember { mutableFloatStateOf(0f) }

    BottomResizeBar(
        onRightResize = { dx, dy ->
            val (w, h) = coerceResizeSize(
                initialWidth + dx.roundToInt(),
                initialHeight + dy.roundToInt(),
                bounds,
                visualState.isDesktopMode
            )
            stateManager.onResize(w, h)
        },
        onLeftResize = { dx, dy ->
            val (w, h) = coerceResizeSize(
                initialWidth - dx.roundToInt(),
                initialHeight + dy.roundToInt(),
                bounds,
                visualState.isDesktopMode
            )
            stateManager.onResizeWithPosition(w, h, initialX + (initialWidth - w))
        },
        onBottomResize = { dy ->
            val (_, h) = coerceResizeSize(
                initialWidth,
                initialHeight + dy.roundToInt(),
                bounds,
                visualState.isDesktopMode
            )
            stateManager.onResize(initialWidth, h)
        },
        onBack = callbacks.onBack,
        isContentLight = visualState.isContentLight,
        pillAlpha = visualState.pillAlpha,
        onPillInteracted = callbacks.onPillInteracted,
        isDesktopMode = visualState.isDesktopMode,
        onResizeStart = {
            val snap = stateManager.state.value
            initialWidth = snap.width
            initialHeight = snap.height
            initialX = snap.x
            callbacks.onResizeStarted()
            stateManager.onResizeStart()
        },
        onResizeEnd = {
            callbacks.onResizeEnded()
            stateManager.onResizeEnd()
        }
    )
}

private fun computeResizeBounds(
    context: Context,
    density: Density,
    isLandscape: Boolean,
    isDesktopMode: Boolean
): ResizeBounds {
    val wm = context.getSystemService(WindowManager::class.java)
    val bounds = wm?.currentWindowMetrics?.bounds
    val screenW = bounds?.width() ?: context.resources.displayMetrics.widthPixels
    val screenH = bounds?.height() ?: context.resources.displayMetrics.heightPixels
    val minWdp = if (isDesktopMode) DESKTOP_MIN_WIDTH_DP.toFloat()
        else MIN_WINDOW_WIDTH_DP.toFloat()
    val minHdp = if (isDesktopMode) DESKTOP_MIN_HEIGHT_DP.toFloat()
        else MIN_WINDOW_HEIGHT_DP.toFloat()
    val baseMinW = with(density) { minWdp.dp.toPx().toInt() }
    val baseMinH = with(density) { minHdp.dp.toPx().toInt() }
    val minWidthPx = if (isLandscape) baseMinH else baseMinW
    val minHeightPx = if (isLandscape) baseMinW else baseMinH
    val marginPx = with(density) { WINDOW_SCREEN_MARGIN_DP.dp.toPx().roundToInt() }
    val taskbarPx = with(density) { DESKTOP_TASKBAR_HEIGHT_DP.dp.toPx().toInt() }
    val maxWidthPx = (if (isDesktopMode) screenW else screenW - marginPx * 2)
        .coerceAtLeast(minWidthPx)
    val maxHeightPx = (if (isDesktopMode) screenH - taskbarPx else screenH - marginPx)
        .coerceAtLeast(minHeightPx)
    return ResizeBounds(minWidthPx, minHeightPx, maxWidthPx, maxHeightPx)
}

private fun coerceResizeSize(
    width: Int,
    height: Int,
    bounds: ResizeBounds,
    isDesktopMode: Boolean
): Pair<Int, Int> {
    if (isDesktopMode) {
        return width.coerceIn(bounds.minWidthPx, bounds.maxWidthPx) to
            height.coerceIn(bounds.minHeightPx, bounds.maxHeightPx)
    }
    return coerceFreeformWindowSize(
        width,
        height,
        bounds.minWidthPx,
        bounds.minHeightPx,
        bounds.maxWidthPx,
        bounds.maxHeightPx
    )
}
