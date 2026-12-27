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
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import com.android.axion.freeform.freeform.domain.FreeformConstants
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.android.axion.kotlin.math.dpToPx
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import com.android.axion.freeform.lifecycle.repeatWhenAttached

class RemoveZoneOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: ComposeView? = null
    private var isViewAdded = false
    
    private val _isVisible = mutableStateOf(false)
    private val _isHovering = mutableStateOf(false)

    private var miniOverlayView: ComposeView? = null
    private var isMiniViewAdded = false
    private val _isMiniVisible = mutableStateOf(false)
    private var lastMiniX = -1
    private var lastMiniY = -1
    private var lastMiniW = -1
    private var lastMiniH = -1
    private val pillWidth = FreeformConstants.REMOVE_PILL_WIDTH_DP
    private val pillHeight = FreeformConstants.REMOVE_PILL_HEIGHT_DP
    private val pillBottomOffset = 48
    
    private val layoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.WRAP_CONTENT
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        privateFlags = WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY
        title = "FreeFormRecycleIcon"
    }

    private val miniLayoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        width = context.dpToPx(FreeformConstants.MINI_WIDTH_PORTRAIT_DP)
        height = context.dpToPx(FreeformConstants.MINI_HEIGHT_PORTRAIT_DP)
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.TOP or Gravity.START
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        privateFlags = WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "FreeFormMiniPlaceholder"
    }

    fun show() {
        mainHandler.post {
            if (!isViewAdded) {
                createOverlayView()
                try {
                    windowManager.addView(overlayView, layoutParams)
                    isViewAdded = true
                } catch (e: Exception) {
                }
            }
            _isVisible.value = true
        }
    }
    
    fun hide() {
        mainHandler.post {
            _isVisible.value = false
            _isHovering.value = false
            mainHandler.postDelayed({
                removeViewIfAdded()
            }, 300)
        }
    }
    
    private fun removeViewIfAdded() {
        if (isViewAdded && !_isVisible.value) {
            try {
                windowManager.removeViewImmediate(overlayView)
                isViewAdded = false
                overlayView = null
            } catch (e: Exception) {
            }
        }
    }

    fun showMiniPlaceholder(x: Int, y: Int, width: Int, height: Int): Boolean {
        val cornerChanged = lastMiniX != x && lastMiniX != -1 && _isMiniVisible.value
        lastMiniX = x
        lastMiniY = y
        lastMiniW = width
        lastMiniH = height
        mainHandler.post {
            val layoutChanged = miniLayoutParams.x != x ||
                    miniLayoutParams.y != y ||
                    miniLayoutParams.width != width ||
                    miniLayoutParams.height != height
            miniLayoutParams.x = x
            miniLayoutParams.y = y
            miniLayoutParams.width = width
            miniLayoutParams.height = height
            if (!isMiniViewAdded) {
                createMiniOverlayView()
                try {
                    windowManager.addView(miniOverlayView, miniLayoutParams)
                    isMiniViewAdded = true
                } catch (e: Exception) {
                }
            } else if (layoutChanged) {
                try {
                    windowManager.updateViewLayout(miniOverlayView, miniLayoutParams)
                } catch (e: Exception) {
                }
            }
            _isMiniVisible.value = true
        }
        return cornerChanged
    }

    fun hideMiniPlaceholder() {
        lastMiniX = -1
        mainHandler.post {
            _isMiniVisible.value = false
            mainHandler.postDelayed({
                removeMiniViewIfAdded()
            }, 180)
        }
    }

    private fun removeMiniViewIfAdded() {
        if (isMiniViewAdded && !_isMiniVisible.value) {
            try {
                windowManager.removeViewImmediate(miniOverlayView)
                isMiniViewAdded = false
                miniOverlayView = null
            } catch (e: Exception) {
            }
        }
    }

    fun setHovering(hovering: Boolean) {
        _isHovering.value = hovering
    }

    fun isInRemoveZone(bubbleX: Float, bubbleY: Float): Boolean {
        val density = context.resources.displayMetrics.density
        val bounds = windowManager.currentWindowMetrics.bounds
        val screenWidth = bounds.width()
        val screenHeight = bounds.height()

        val pillWidthPx = pillWidth * density
        val pillHeightPx = pillHeight * density
        val pillBottomPx = pillBottomOffset * density
        val tolerance = (FreeformConstants.REMOVE_PILL_TOLERANCE_DP + 16) * density

        val centerX = screenWidth / 2f
        val halfZoneWidth = (pillWidthPx / 2f) + tolerance
        val removeThresholdY = screenHeight * FreeformConstants.REMOVE_Y_SCALE
        val pillTopPx = screenHeight - pillBottomPx - pillHeightPx - tolerance

        val inXRange = bubbleX >= (centerX - halfZoneWidth) && bubbleX <= (centerX + halfZoneWidth)
        val inYRange = bubbleY >= minOf(removeThresholdY, pillTopPx)

        return inXRange && inYRange
    }
    
    fun destroy() {
        mainHandler.post {
            _isVisible.value = false
            _isHovering.value = false
            _isMiniVisible.value = false
            if (isViewAdded) {
                try {
                    windowManager.removeViewImmediate(overlayView)
                } catch (e: Exception) {
                }
                isViewAdded = false
            }
            overlayView = null
            if (isMiniViewAdded) {
                try {
                    windowManager.removeViewImmediate(miniOverlayView)
                } catch (e: Exception) {
                }
                isMiniViewAdded = false
            }
            miniOverlayView = null
        }
    }
    
    private fun createOverlayView() {
        overlayView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            repeatWhenAttached {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    setContent {
                        MaterialTheme {
                            RemoveZoneContent(
                                isVisible = _isVisible.value,
                                isHovering = _isHovering.value
                            )
                        }
                    }
                }
            }
        }
    }

    private fun createMiniOverlayView() {
        miniOverlayView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            repeatWhenAttached {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    setContent {
                        MaterialTheme {
                            MiniWindowPlaceholderContent(
                                isVisible = _isMiniVisible.value
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun getAccentColor(): Color {
    val ctx = LocalContext.current
    return Color(ctx.getColor(android.R.color.system_accent1_100))
}

@Composable
private fun RemoveZoneContent(
    isVisible: Boolean,
    isHovering: Boolean
) {
    val accentColor = getAccentColor()
    val removeZoneColor = if (isHovering) {
                    accentColor
                } else {
                    Color.Transparent
                }
    val removeZoneElementColor = if (isHovering) {
                    Color.Black
                } else {
                    accentColor
                }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 48.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn() + slideInVertically { it } + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + slideOutVertically { it } + scaleOut(targetScale = 0.8f)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = removeZoneColor,
                contentColor = removeZoneColor,
                border = if (isHovering) null else BorderStroke(
                    width = 2.dp,
                    color = accentColor
                ),
                shadowElevation = if (isHovering) 4.dp else 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = removeZoneElementColor 
                    )
                    Text(
                        text = "Remove",
                        fontSize = 14.sp,
                        color = removeZoneElementColor
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniWindowPlaceholderContent(
    isVisible: Boolean
) {
    val accentColor = getAccentColor()
    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(150)) + scaleIn(animationSpec = tween(180), initialScale = 0.86f),
        exit = fadeOut(animationSpec = tween(130)) + scaleOut(animationSpec = tween(150), targetScale = 0.90f)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(FreeformConstants.DESKTOP_CORNER_RADIUS_DP.dp),
            color = accentColor.copy(alpha = 0.24f),
            border = BorderStroke(
                width = 2.dp,
                color = accentColor.copy(alpha = 0.85f)
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(4.dp)
                        .background(
                            color = accentColor.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(2.dp)
                        )
                )
            }
        }
    }
}
