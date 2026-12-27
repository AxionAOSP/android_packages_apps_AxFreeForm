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

import android.content.Context
import com.android.axion.kotlin.math.dpToPx
import com.android.axion.freeform.freeform.domain.FreeformConstants

class FreeformConfig(
    context: Context,
    densityScale: Float = 0.68f,
    val isDesktopMode: Boolean = false
) {
    private val windowManager = context.getSystemService(android.view.WindowManager::class.java)
    private val displayMetrics = context.resources.displayMetrics
    private val screenBounds = windowManager?.currentWindowMetrics?.bounds
    val screenWidth: Int = screenBounds?.width() ?: displayMetrics.widthPixels
    val screenHeight: Int = screenBounds?.height() ?: displayMetrics.heightPixels
    private val taskbarHeight = context.dpToPx(FreeformConstants.DESKTOP_TASKBAR_HEIGHT_DP)
    private val maxDesktopHeight = screenHeight - taskbarHeight
    private val isScreenLandscape: Boolean = screenWidth > screenHeight

    val width: Int = if (isDesktopMode) {
        context.dpToPx(FreeformConstants.DESKTOP_DEFAULT_WIDTH_DP)
    } else if (isScreenLandscape) {
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val maxLandHeight = (screenHeight - margin * 3).coerceAtLeast(context.dpToPx(240))
        val targetLandHeight = (screenHeight * 0.80f).toInt().coerceIn(context.dpToPx(240), maxLandHeight)
        (targetLandHeight * 0.58f).toInt()
            .coerceAtLeast(context.dpToPx(FreeformConstants.MIN_WINDOW_WIDTH_DP))
            .coerceAtMost((screenWidth * 0.45f).toInt())
    } else {
        val minDim = minOf(screenWidth, screenHeight)
        (minDim * FreeformConstants.SCALE_BASE_PORTRAIT).toInt()
            .coerceAtLeast(context.dpToPx(FreeformConstants.DEFAULT_WIDTH_DP))
    }

    val height: Int = if (isDesktopMode) {
        val desiredHeight = context.dpToPx(FreeformConstants.DESKTOP_DEFAULT_HEIGHT_DP)
        minOf(desiredHeight, (maxDesktopHeight * 0.9f).toInt())
    } else if (isScreenLandscape) {
        val margin = context.dpToPx(FreeformConstants.WINDOW_SCREEN_MARGIN_DP)
        val maxLandHeight = (screenHeight - margin * 3).coerceAtLeast(context.dpToPx(240))
        (screenHeight * 0.80f).toInt().coerceIn(context.dpToPx(240), maxLandHeight)
    } else {
        val maxDim = maxOf(screenWidth, screenHeight)
        (maxDim * FreeformConstants.SCALE_BASE_LANDSCAPE).toInt()
            .coerceAtLeast(context.dpToPx(FreeformConstants.DEFAULT_HEIGHT_DP))
    }
    val densityDpi: Int = if (isDesktopMode) {
        284
    } else {
        val shortEdgePx = minOf(width, height).coerceAtLeast(1)
        val longEdgePx = maxOf(width, height).coerceAtLeast(1)
        val dpiFromShort = (shortEdgePx * 160f) / 360f
        val dpiFromLong = (longEdgePx * 160f) / 640f
        val maxScaleDpi = displayMetrics.densityDpi * 0.65f
        minOf(dpiFromShort, dpiFromLong, maxScaleDpi).toInt().coerceIn(110, displayMetrics.densityDpi)
    }
    val titleBarHeight: Int = if (isDesktopMode) {
        context.dpToPx(FreeformConstants.DESKTOP_TITLE_BAR_HEIGHT_DP)
    } else {
        context.dpToPx(FreeformConstants.TITLE_BAR_HEIGHT_DP)
    }

    var secure: Boolean = false
    var ownContentOnly: Boolean = true
    var shouldShowSystemDecorations: Boolean = false
    var refreshRate: Float = 60f

}
