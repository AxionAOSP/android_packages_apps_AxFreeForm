/*
 * Copyright (C) 2025-2026 AxionOS Project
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

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

private const val INVERTED_BUTTON_CONTAINER_ALPHA = 0.14f
private const val DRAG_HANDLE_ALPHA = 0.86f

data class LuminanceColorProvider(
    val backgroundColor: Color,
    val pillColor: Color,
    val contentColor: Color,
    val buttonContainerColor: Color = contentColor
)

@Composable
fun rememberLuminanceColors(
    isContentLight: Boolean,
    sampledTopColor: Color? = null
): LuminanceColorProvider {
    val isNight = isSystemInDarkTheme()
    val colorScheme = MaterialTheme.colorScheme
    return remember(isContentLight, sampledTopColor, isNight, colorScheme) {
        val effectiveLight = if (sampledTopColor != null) isContentLight else !isNight
        val matchesTheme = effectiveLight != isNight
        if (matchesTheme) {
            LuminanceColorProvider(
                backgroundColor = sampledTopColor ?: colorScheme.surfaceContainer,
                pillColor = colorScheme.onSurface,
                contentColor = if (effectiveLight) {
                    colorScheme.surfaceContainerLowest
                } else {
                    colorScheme.surfaceContainerHigh
                },
                buttonContainerColor = colorScheme.surfaceContainerHighest
            )
        } else {
            LuminanceColorProvider(
                backgroundColor = sampledTopColor ?: colorScheme.inverseSurface,
                pillColor = colorScheme.inverseOnSurface,
                contentColor = colorScheme.inverseSurface,
                buttonContainerColor = colorScheme.inverseOnSurface.copy(
                    alpha = INVERTED_BUTTON_CONTAINER_ALPHA
                )
            )
        }
    }
}

@Composable
internal fun rememberPillOverlayColors(
    isContentLight: Boolean,
    lightFillAlpha: Float,
    darkFillAlpha: Float,
    borderAlpha: Float
): Pair<Color, Color> {
    val isNight = isSystemInDarkTheme()
    val colorScheme = MaterialTheme.colorScheme
    return remember(
        isContentLight,
        isNight,
        colorScheme,
        lightFillAlpha,
        darkFillAlpha,
        borderAlpha
    ) {
        val matchesTheme = isContentLight != isNight
        val fillBase = if (matchesTheme) colorScheme.onSurface else colorScheme.inverseOnSurface
        val borderBase = if (matchesTheme) colorScheme.surface else colorScheme.inverseSurface
        val fillAlpha = if (isContentLight) lightFillAlpha else darkFillAlpha
        fillBase.copy(alpha = fillAlpha) to borderBase.copy(alpha = borderAlpha)
    }
}

@Composable
fun WindowDragHandle(
    color: Color,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(color.copy(alpha = DRAG_HANDLE_ALPHA))
    )
}
