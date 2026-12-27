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
import android.view.TextureView
import androidx.compose.ui.graphics.Color

class SurfaceLuminanceDetector {
    companion object {
        private const val LUMINANCE_THRESHOLD = 0.5f
        private const val SAMPLE_WIDTH = 32
        private const val SAMPLE_HEIGHT = 8
        private val SAMPLE_X_INDICES = intArrayOf(
            2, 4, 6,
            SAMPLE_WIDTH - 7,
            SAMPLE_WIDTH - 5,
            SAMPLE_WIDTH - 3
        )
    }

    private var lastLuminance: Float = 0f
    private val reusableSampleBitmap: Bitmap =
        Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)

    fun isContentLight(bitmap: Bitmap?): Boolean {
        return sampleTopColorAndLuminance(bitmap).second
    }

    fun sampleTopColorAndLuminance(bitmap: Bitmap?): Pair<Color?, Boolean> {
        if (bitmap == null || bitmap.isRecycled) return null to false

        val sampleWidth = bitmap.width
        var totalLuminance = 0.0
        var totalR = 0L
        var totalG = 0L
        var totalB = 0L
        var sampleCount = 0

        for (x in SAMPLE_X_INDICES) {
            if (x in 0 until sampleWidth) {
                val pixel = bitmap.getPixel(x, 0)
                val aInt = pixel ushr 24 and 0xFF
                if (aInt < 200) continue
                val rInt = pixel shr 16 and 0xFF
                val gInt = pixel shr 8 and 0xFF
                val bInt = pixel and 0xFF
                val r = rInt / 255f
                val g = gInt / 255f
                val b = bInt / 255f

                val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
                totalLuminance += luminance
                totalR += rInt
                totalG += gInt
                totalB += bInt
                sampleCount++
            }
        }

        if (sampleCount <= 0) return null to false
        val avgR = (totalR / sampleCount).toInt().coerceIn(0, 255)
        val avgG = (totalG / sampleCount).toInt().coerceIn(0, 255)
        val avgB = (totalB / sampleCount).toInt().coerceIn(0, 255)
        if (avgR == 0 && avgG == 0 && avgB == 0) {
            return null to false
        }
        lastLuminance = (totalLuminance / sampleCount).toFloat()
        val sampledColor = Color(avgR, avgG, avgB, 255)
        return sampledColor to (lastLuminance > LUMINANCE_THRESHOLD)
    }

    fun captureBitmap(textureView: TextureView): Bitmap? {
        return try {
            if (!textureView.isAvailable || textureView.width <= 0 || textureView.height <= 0) {
                return null
            }
            textureView.getBitmap(reusableSampleBitmap)
        } catch (e: Exception) {
            null
        }
    }

    fun getOverlayColors(isContentLight: Boolean): Pair<Color, Color> {
        return if (isContentLight) {
            Color(0xFF1C1C1E) to Color(0x40FFFFFF)
        } else {
            Color(0xFFFFFFFF) to Color(0x40000000)
        }
    }

}

