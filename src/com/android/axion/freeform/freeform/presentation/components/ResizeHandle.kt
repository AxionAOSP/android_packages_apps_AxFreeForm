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
package com.android.axion.freeform.freeform.presentation.components

import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot

private const val RESIZE_PILL_FILL_ALPHA_LIGHT = 0.55f
private const val RESIZE_PILL_FILL_ALPHA_DARK = 0.60f
private const val RESIZE_PILL_BORDER_ALPHA = 0.33f

@Composable
fun BottomResizeBar(
    onLeftResize: (Float, Float) -> Unit,
    onRightResize: (Float, Float) -> Unit,
    onBottomResize: (Float) -> Unit = {},
    onBack: (() -> Unit)? = null,
    isContentLight: Boolean = true,
    pillAlpha: Float = 1f,
    onPillInteracted: () -> Unit = {},
    isDesktopMode: Boolean = false,
    onResizeStart: () -> Unit,
    onResizeEnd: () -> Unit
) {
    val pillShape = RoundedCornerShape(100)
    val (pillFillColor, pillBorderColor) = rememberPillOverlayColors(
        isContentLight = isContentLight,
        lightFillAlpha = RESIZE_PILL_FILL_ALPHA_LIGHT,
        darkFillAlpha = RESIZE_PILL_FILL_ALPHA_DARK,
        borderAlpha = RESIZE_PILL_BORDER_ALPHA
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .align(Alignment.BottomStart)
                .resize2dInput(onLeftResize, onResizeStart, onResizeEnd)
        )
        if (!isDesktopMode) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(14.dp)
                    .align(Alignment.BottomCenter)
                    .bottomPillInput(
                        onBottomResize = onBottomResize,
                        onBack = onBack,
                        onPillInteracted = onPillInteracted,
                        onResizeStart = onResizeStart,
                        onResizeEnd = onResizeEnd
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .width(38.dp)
                        .height(3.5.dp)
                        .graphicsLayer { alpha = pillAlpha }
                        .clip(pillShape)
                        .background(pillFillColor)
                        .border(width = 0.5.dp, color = pillBorderColor, shape = pillShape)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .align(Alignment.BottomEnd)
                .resize2dInput(onRightResize, onResizeStart, onResizeEnd)
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.bottomPillInput(
    onBottomResize: (Float) -> Unit,
    onBack: (() -> Unit)?,
    onPillInteracted: () -> Unit,
    onResizeStart: () -> Unit,
    onResizeEnd: () -> Unit
): Modifier = composed {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnBottomResize by rememberUpdatedState(onBottomResize)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnPillInteracted by rememberUpdatedState(onPillInteracted)
    val currentOnResizeStart by rememberUpdatedState(onResizeStart)
    val currentOnResizeEnd by rememberUpdatedState(onResizeEnd)
    var startRawX by remember { mutableFloatStateOf(0f) }
    var startRawY by remember { mutableFloatStateOf(0f) }
    var isResizing by remember { mutableStateOf(false) }
    var swipedUpBack by remember { mutableStateOf(false) }

    pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                currentOnPillInteracted()
                startRawX = event.rawX
                startRawY = event.rawY
                isResizing = false
                swipedUpBack = false
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - startRawX
                val dy = event.rawY - startRawY
                if (!isResizing && !swipedUpBack) {
                    if (dy < -touchSlop * 0.9f && abs(dy) > abs(dx) && currentOnBack != null) {
                        swipedUpBack = true
                        currentOnBack?.invoke()
                    } else if (hypot(dx, dy) > touchSlop * 0.6f) {
                        isResizing = true
                        currentOnResizeStart()
                    }
                }
                if (isResizing) {
                    currentOnBottomResize(dy)
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (isResizing) {
                    isResizing = false
                    currentOnResizeEnd()
                } else if (!swipedUpBack) {
                    currentOnBack?.invoke()
                }
                swipedUpBack = false
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (isResizing) {
                    isResizing = false
                    currentOnResizeEnd()
                }
                swipedUpBack = false
                true
            }
            else -> false
        }
    }
}
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.resize2dInput(
    onResize: (Float, Float) -> Unit,
    onResizeStart: () -> Unit,
    onResizeEnd: () -> Unit
): Modifier = composed {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnResize by rememberUpdatedState(onResize)
    val currentOnResizeStart by rememberUpdatedState(onResizeStart)
    val currentOnResizeEnd by rememberUpdatedState(onResizeEnd)
    var startRawX by remember { mutableFloatStateOf(0f) }
    var startRawY by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf(false) }

    pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startRawX = event.rawX
                startRawY = event.rawY
                dragged = false
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - startRawX
                val dy = event.rawY - startRawY
                if (!dragged && hypot(dx, dy) > touchSlop * 0.5f) {
                    dragged = true
                    currentOnResizeStart()
                }
                if (dragged) {
                    currentOnResize(dx, dy)
                }
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragged) {
                    dragged = false
                    currentOnResizeEnd()
                }
                true
            }
            else -> false
        }
    }
}
