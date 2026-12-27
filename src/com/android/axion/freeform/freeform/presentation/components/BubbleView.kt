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

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import com.android.axion.blur.AxBlurSurface
import com.android.axion.blur.AxBlurSurfaceDefaults
import com.android.axion.freeform.freeform.domain.FreeformConstants
import com.android.axion.freeform.freeform.domain.FreeformConstants.BUBBLE_ICON_SIZE_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.BUBBLE_SIZE_DP
import com.android.axion.freeform.util.rememberFreeformBlurEnabled
import kotlin.math.hypot

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BubbleView(
    appIcon: Bitmap?,
    onClick: () -> Unit,
    onDrag: ((Float, Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onDragStart: (() -> Unit)? = null,
    isHovered: Boolean = false,
    isIdleAtEdge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    var startRawX by remember { mutableFloatStateOf(0f) }
    var startRawY by remember { mutableFloatStateOf(0f) }
    var lastRawX by remember { mutableFloatStateOf(0f) }
    var lastRawY by remember { mutableFloatStateOf(0f) }
    var wasDragging by remember { mutableStateOf(false) }
    val alphaState = animateFloatAsState(
        targetValue = if (isIdleAtEdge && !isHovered) {
            FreeformConstants.BUBBLE_SHRUNK_ALPHA
        } else {
            1.0f
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "bubble_alpha"
    )
    val scaleState = animateFloatAsState(
        targetValue = if (isHovered) 0.85f else 1.0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "bubble_scale"
    )
    val blurEnabled = rememberFreeformBlurEnabled() && !isHovered
    val fallbackBgColor = if (isHovered) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f)
    } else {
        AxBlurSurfaceDefaults.surfaceColor(alpha = 0.92f)
    }

    AxBlurSurface(
        shape = CircleShape,
        cornerRadius = (BUBBLE_SIZE_DP * 0.5f).dp,
        enabled = blurEnabled,
        surfaceColor = fallbackBgColor,
        tintColor = AxBlurSurfaceDefaults.tintColor(),
        modifier = modifier
            .size(BUBBLE_SIZE_DP.dp)
            .graphicsLayer {
                val scale = scaleState.value
                scaleX = scale
                scaleY = scale
                this.alpha = alphaState.value
            }
            .border(
                width = 0.9.dp,
                color = if (isHovered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = CircleShape
            )
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startRawX = event.rawX
                        startRawY = event.rawY
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        wasDragging = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val rawX = event.rawX
                        val rawY = event.rawY
                        if (!wasDragging && hypot(rawX - startRawX, rawY - startRawY) > touchSlop) {
                            wasDragging = true
                            currentOnDragStart?.invoke()
                        }
                        if (wasDragging) {
                            val dx = rawX - lastRawX
                            val dy = rawY - lastRawY
                            lastRawX = rawX
                            lastRawY = rawY
                            if (dx != 0f || dy != 0f) {
                                currentOnDrag?.invoke(dx, dy)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (wasDragging) {
                            wasDragging = false
                            currentOnDragEnd?.invoke()
                        } else {
                            currentOnClick()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (wasDragging) {
                            wasDragging = false
                            currentOnDragEnd?.invoke()
                        }
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        appIcon?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Tap to expand",
                modifier = Modifier
                    .size(BUBBLE_ICON_SIZE_DP.dp)
                    .clip(CircleShape)
            )
        }
    }
}
