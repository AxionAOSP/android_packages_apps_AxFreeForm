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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn as composeScaleIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.android.axion.freeform.freeform.FreeformWindowManager
import com.android.axion.freeform.freeform.domain.FreeformConstants
import com.android.axion.freeform.freeform.domain.FreeformConstants.BUBBLE_SIZE_DP
import com.android.axion.freeform.freeform.presentation.components.BubbleView
import kotlinx.coroutines.delay

private const val BUBBLE_SLOT_MARGIN_DP = 16f
private const val BUBBLE_SLOT_SPACING_DP = 8f
private const val BUBBLE_FADE_IN_MS = 160
private const val BUBBLE_SCALE_IN_MS = 180
private const val BUBBLE_INITIAL_SCALE = 0.75f

@Composable
internal fun BubbleModeView(
    state: WindowState,
    stateManager: FreeformStateManager,
    freeformWindowManager: FreeformWindowManager,
    density: Float,
    visible: Boolean,
    onCloseAndKill: () -> Unit
) {
    var isBubbleDragging by remember { mutableStateOf(false) }
    var isInRemoveZone by remember { mutableStateOf(false) }
    var isIdleAtEdge by remember { mutableStateOf(false) }

    BubbleDragTrackingEffects(
        state = state,
        stateManager = stateManager,
        freeformWindowManager = freeformWindowManager,
        density = density,
        visible = visible,
        isBubbleDragging = isBubbleDragging,
        onIdleAtEdgeChange = { isIdleAtEdge = it },
        onInRemoveZoneChange = { isInRemoveZone = it }
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(BUBBLE_FADE_IN_MS)) +
            composeScaleIn(
                animationSpec = tween(BUBBLE_SCALE_IN_MS),
                initialScale = BUBBLE_INITIAL_SCALE
            ),
        exit = ExitTransition.None
    ) {
        BubbleView(
            appIcon = state.appIcon,
            onClick = {
                isIdleAtEdge = false
                stateManager.onBubbleTap()
            },
            isHovered = isInRemoveZone,
            isIdleAtEdge = isIdleAtEdge,
            onDragStart = {
                isBubbleDragging = true
                isIdleAtEdge = false
                freeformWindowManager.showRemoveZone()
            },
            onDrag = { deltaX, deltaY -> stateManager.onDrag(deltaX, deltaY) },
            onDragEnd = {
                isBubbleDragging = false
                freeformWindowManager.hideRemoveZone()
                if (isInRemoveZone) {
                    onCloseAndKill()
                } else {
                    stateManager.onDragEnd()
                }
            }
        )
    }
}

@Composable
private fun BubbleDragTrackingEffects(
    state: WindowState,
    stateManager: FreeformStateManager,
    freeformWindowManager: FreeformWindowManager,
    density: Float,
    visible: Boolean,
    isBubbleDragging: Boolean,
    onIdleAtEdgeChange: (Boolean) -> Unit,
    onInRemoveZoneChange: (Boolean) -> Unit
) {
    val bubbleSizePx = BUBBLE_SIZE_DP * density
    val centerX = state.x + bubbleSizePx / 2f
    val centerY = state.y + bubbleSizePx / 2f

    LaunchedEffect(visible, isBubbleDragging) {
        if (visible && !isBubbleDragging) {
            onIdleAtEdgeChange(false)
            delay(FreeformConstants.BUBBLE_EDGE_SHRINK_DELAY_MS)
            onIdleAtEdgeChange(true)
        } else {
            onIdleAtEdgeChange(false)
        }
    }

    LaunchedEffect(state.y, isBubbleDragging) {
        if (isBubbleDragging) {
            val currentSlot = freeformWindowManager.getBubbleSlot(stateManager.packageName) ?: 0
            val targetSlot = bubbleSlotFromPosition(centerY, density, bubbleSizePx)
            if (targetSlot != currentSlot && targetSlot >= 0) {
                freeformWindowManager.reorderBubbleSlot(stateManager.packageName, targetSlot)
            }
        }
    }

    LaunchedEffect(state.x, state.y, isBubbleDragging) {
        if (isBubbleDragging) {
            val inZone = freeformWindowManager.isInRemoveZone(centerX, centerY)
            onInRemoveZoneChange(inZone)
            freeformWindowManager.setRemoveZoneHovering(inZone)
        } else {
            onInRemoveZoneChange(false)
        }
    }
}

private fun bubbleSlotFromPosition(y: Float, density: Float, bubbleSizePx: Float): Int {
    val margin = BUBBLE_SLOT_MARGIN_DP * density
    val slotSpacing = BUBBLE_SLOT_SPACING_DP * density
    return ((y - margin) / (bubbleSizePx + slotSpacing)).toInt().coerceAtLeast(0)
}
