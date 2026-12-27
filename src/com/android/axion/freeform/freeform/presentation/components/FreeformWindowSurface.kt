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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.axion.freeform.freeform.InputInjector
import kotlin.math.roundToInt

private val VEIL_ICON_SIZE = 48.dp
private val VEIL_ICON_CORNER_RADIUS = 12.dp

data class FreeformSurfaceSpec(
    val fallbackWidth: Int,
    val fallbackHeight: Int,
    val sidePadding: Dp,
    val bottomPadding: Dp,
    val cornerRadius: Dp,
    val clipAllCorners: Boolean = false
)

@Composable
fun FreeformWindowSurface(
    spec: FreeformSurfaceSpec,
    showVeil: Boolean,
    appIcon: Bitmap?,
    onSetupTextureView: (TextureView) -> Unit,
    textureViewListener: TextureView.SurfaceTextureListener,
    inputInjector: InputInjector
) {
    val surfaceShape = if (spec.clipAllCorners) {
        RoundedCornerShape(spec.cornerRadius)
    } else {
        RoundedCornerShape(bottomStart = spec.cornerRadius, bottomEnd = spec.cornerRadius)
    }
    val cornerRadiusPx = with(LocalDensity.current) { spec.cornerRadius.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = spec.sidePadding,
                end = spec.sidePadding,
                bottom = spec.bottomPadding
            )
            .clip(surfaceShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll) {
                                dispatchScrollEvent(event.changes, inputInjector)
                            }
                        }
                    }
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    createWindowTextureView(
                        context = ctx,
                        spec = spec,
                        cornerRadiusPx = cornerRadiusPx,
                        textureViewListener = textureViewListener,
                        onSetupTextureView = onSetupTextureView
                    )
                },
                update = { view ->
                    view.invalidateOutline()
                },
                modifier = Modifier.fillMaxSize()
            )
            FreeformWindowVeil(visible = showVeil, appIcon = appIcon)
        }
    }
}

private fun dispatchScrollEvent(
    changes: List<PointerInputChange>,
    inputInjector: InputInjector
) {
    changes.forEach { change ->
        val scrollDelta = change.scrollDelta
        if (scrollDelta.x != 0f || scrollDelta.y != 0f) {
            inputInjector.injectScrollEvent(
                change.position.x,
                change.position.y,
                scrollDelta.x,
                scrollDelta.y
            )
            change.consume()
        }
    }
}

private fun createWindowTextureView(
    context: Context,
    spec: FreeformSurfaceSpec,
    cornerRadiusPx: Float,
    textureViewListener: TextureView.SurfaceTextureListener,
    onSetupTextureView: (TextureView) -> Unit
): TextureView {
    return TextureView(context).also { view ->
        view.isOpaque = false
        view.clipToOutline = true
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                val radiusInt = cornerRadiusPx.roundToInt()
                val width = (if (target.width > 0) target.width else spec.fallbackWidth)
                    .coerceAtLeast(1)
                val height = (if (target.height > 0) target.height else spec.fallbackHeight)
                    .coerceAtLeast(1)
                outline.setRoundRect(
                    0,
                    if (spec.clipAllCorners) 0 else -radiusInt,
                    width,
                    height,
                    cornerRadiusPx
                )
            }
        }
        view.addOnLayoutChangeListener { target, l, t, r, b, ol, ot, or, ob ->
            if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                target.invalidateOutline()
            }
        }
        view.surfaceTextureListener = textureViewListener
        onSetupTextureView(view)
    }
}

@Composable
private fun FreeformWindowVeil(
    visible: Boolean,
    appIcon: Bitmap?
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                appIcon?.let { icon ->
                    Image(
                        bitmap = icon.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(VEIL_ICON_SIZE)
                            .clip(RoundedCornerShape(VEIL_ICON_CORNER_RADIUS))
                    )
                }
            }
        }
    }
}
