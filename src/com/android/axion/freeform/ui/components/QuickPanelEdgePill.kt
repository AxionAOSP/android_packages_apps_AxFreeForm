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

package com.android.axion.freeform.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.android.axion.compose.theme.AxionTheme

private const val DRAG_RAIL_ACTIVE_ALPHA = 0.55f
private const val DRAG_RAIL_IDLE_ALPHA_DARK = 0.40f
private const val DRAG_RAIL_IDLE_ALPHA_LIGHT = 0.33f
private const val DRAG_RAIL_HEIGHT_FRACTION = 0.82f
private const val EDGE_PILL_ALPHA_DARK = 0.90f
private const val EDGE_PILL_ALPHA_LIGHT = 0.85f
private const val EDGE_PILL_BORDER_ALPHA_DARK = 0.60f
private const val EDGE_PILL_BORDER_ALPHA_LIGHT = 0.80f
private const val EDGE_PILL_HIDDEN_ALPHA = 0f
private const val EDGE_PILL_MOVING_ALPHA = 1.0f
private const val EDGE_PILL_IDLE_ALPHA = 0.30f
private const val EDGE_PILL_ACTIVE_ALPHA = 0.88f

private val DragMaskVerticalPadding = 56.dp
private val DragRailActiveWidth = 7.dp
private val DragRailIdleWidth = 4.dp
private val DragRailCornerRadius = 8.dp
private val EdgePillWidth = 5.dp
private val EdgePillHeight = 78.dp
private val EdgePillCornerRadius = 6.dp
private val EdgePillBorderWidth = 1.dp

@Composable
internal fun DragMaskContent(
    isRightSide: Boolean,
    modifier: Modifier = Modifier,
) {
    AxionTheme(applySystemBars = false) {
        val isNight = isSystemInDarkTheme()
        val colorScheme = MaterialTheme.colorScheme
        val activeColor = colorScheme.primary.copy(alpha = DRAG_RAIL_ACTIVE_ALPHA)
        val idleRailColor = colorScheme.onSurface.copy(
            alpha = if (isNight) DRAG_RAIL_IDLE_ALPHA_DARK else DRAG_RAIL_IDLE_ALPHA_LIGHT
        )
        val startShape = RoundedCornerShape(
            topEnd = DragRailCornerRadius,
            bottomEnd = DragRailCornerRadius,
        )
        val endShape = RoundedCornerShape(
            topStart = DragRailCornerRadius,
            bottomStart = DragRailCornerRadius,
        )
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(vertical = DragMaskVerticalPadding)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(if (isRightSide) DragRailIdleWidth else DragRailActiveWidth)
                    .fillMaxHeight(DRAG_RAIL_HEIGHT_FRACTION)
                    .clip(startShape)
                    .background(if (isRightSide) idleRailColor else activeColor)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(if (isRightSide) DragRailActiveWidth else DragRailIdleWidth)
                    .fillMaxHeight(DRAG_RAIL_HEIGHT_FRACTION)
                    .clip(endShape)
                    .background(if (isRightSide) activeColor else idleRailColor)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EdgePillContent(
    isRightSide: Boolean,
    isHidden: Boolean,
    isMovingMode: Boolean,
    isEdgePillIdle: Boolean,
    modifier: Modifier = Modifier,
) {
    AxionTheme(applySystemBars = false) {
        val isNight = isSystemInDarkTheme()
        val colorScheme = MaterialTheme.colorScheme
        val pillShape = if (isRightSide) {
            RoundedCornerShape(
                topStart = EdgePillCornerRadius,
                bottomStart = EdgePillCornerRadius,
            )
        } else {
            RoundedCornerShape(
                topEnd = EdgePillCornerRadius,
                bottomEnd = EdgePillCornerRadius,
            )
        }
        val pillColor = if (isMovingMode) {
            colorScheme.primary
        } else {
            colorScheme.onSurface.copy(
                alpha = if (isNight) EDGE_PILL_ALPHA_DARK else EDGE_PILL_ALPHA_LIGHT
            )
        }
        val pillBorderColor = colorScheme.surfaceContainerLowest.copy(
            alpha = if (isNight) {
                EDGE_PILL_BORDER_ALPHA_DARK
            } else {
                EDGE_PILL_BORDER_ALPHA_LIGHT
            }
        )
        val pillAlpha by animateFloatAsState(
            targetValue = when {
                isHidden -> EDGE_PILL_HIDDEN_ALPHA
                isMovingMode -> EDGE_PILL_MOVING_ALPHA
                isEdgePillIdle -> EDGE_PILL_IDLE_ALPHA
                else -> EDGE_PILL_ACTIVE_ALPHA
            },
            animationSpec = if (isEdgePillIdle) {
                MaterialTheme.motionScheme.defaultEffectsSpec()
            } else {
                MaterialTheme.motionScheme.fastEffectsSpec()
            },
            label = "edgePillAlpha",
        )
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { alpha = pillAlpha },
            contentAlignment = if (isRightSide) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .width(EdgePillWidth)
                    .height(EdgePillHeight)
                    .clip(pillShape)
                    .background(pillColor)
                    .border(
                        width = EdgePillBorderWidth,
                        color = pillBorderColor,
                        shape = pillShape,
                    )
            )
        }
    }
}
