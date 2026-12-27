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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Outline
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import kotlin.math.roundToInt
import android.view.animation.PathInterpolator
import androidx.compose.ui.platform.ComposeView
import com.android.axion.freeform.freeform.presentation.WindowMode

class WindowController(
    private val context: Context,
    private val packageName: String,
    private val targetDisplayId: Int = Display.DEFAULT_DISPLAY,
) {
    companion object {
        private const val TAG = "WindowController"
        private const val ENTER_DURATION_MS = 260L
        private const val EXIT_DURATION_MS = 180L
        private val EMPHASIZED_DECELERATE = PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)
        private val EMPHASIZED_ACCELERATE = PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val windowManager: WindowManager = resolveWindowManager()
    
    val windowParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.TOP or Gravity.START
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        privateFlags = WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY or
                WindowManager.LayoutParams.PRIVATE_FLAG_INTERCEPT_GLOBAL_DRAG_AND_DROP
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        val maxRefreshRate = context.display?.supportedModes
            ?.maxByOrNull { it.refreshRate }?.refreshRate ?: 0f
        if (maxRefreshRate > 0f) {
            preferredRefreshRate = maxRefreshRate
        }
        title = "FreeformWindow_$packageName"
    }
    var composeView: ComposeView? = null
        private set
    private var pendingX = 0
    private var pendingY = 0
    private var pendingWidth = 0
    private var pendingHeight = 0
    private var hasPendingLayout = false
    private var layoutUpdateScheduled = false
    private var currentWindowMode: WindowMode? = null
    private var morphAnimator: ValueAnimator? = null
    private var morphTargetX = 0
    private var morphTargetY = 0
    private var imeOffsetY = 0
    private var imeAnimator: ValueAnimator? = null
    private var isHiddenForKeyguard = false
    private val frameCallback = Choreographer.FrameCallback {
        applyPendingLayout()
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post { block() }
        }
    }

    fun initWindowParams(width: Int, height: Int, x: Int, y: Int) = runOnMain {
        pendingX = x
        pendingY = y
        pendingWidth = width
        pendingHeight = height
        windowParams.apply {
            this.width = width
            this.height = height
            this.x = x
            this.y = y
            this.title = "FreeformWindow_$packageName"
        }
    }

    fun createWindow(view: ComposeView, onResult: ((Boolean) -> Unit)? = null) = runOnMain {
        composeView = view
        val cornerRadiusPx = 24f * context.resources.displayMetrics.density
        view.clipToOutline = true
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                val w = (if (v.width > 0) v.width else windowParams.width).coerceAtLeast(1)
                val h = (if (v.height > 0) v.height else windowParams.height).coerceAtLeast(1)
                outline.setRoundRect(0, 0, w, h, cornerRadiusPx)
            }
        }
        view.addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                v.invalidateOutline()
            }
        }
        val marginPx = (16f * context.resources.displayMetrics.density).roundToInt()
        val minTopPx = (28f * context.resources.displayMetrics.density).roundToInt()
        view.visibility = if (isHiddenForKeyguard) View.GONE else View.VISIBLE
        view.setOnApplyWindowInsetsListener { v, insets ->
            val mode = currentWindowMode ?: WindowMode.NORMAL
            val imeVisible = insets.isVisible(WindowInsets.Type.ime()) && mode == WindowMode.NORMAL
            val imeBottom = if (imeVisible) insets.getInsets(WindowInsets.Type.ime()).bottom else 0
            val screenH = windowManager.currentWindowMetrics.bounds.height()
            val baseY = if (pendingHeight > 0) pendingY else windowParams.y
            val baseH = if (pendingHeight > 0) pendingHeight else windowParams.height
            val windowBottom = baseY + baseH
            val maxAllowedBottom = screenH - imeBottom - marginPx
            val targetOffsetY = if (imeVisible && imeBottom > 0 && windowBottom > maxAllowedBottom) {
                (maxAllowedBottom - windowBottom).coerceAtLeast(minTopPx - baseY)
            } else {
                0
            }
            animateImeOffset(v, targetOffsetY)
            insets
        }
        try {
            windowManager.addView(view, windowParams)
            scaleInInternal()
            onResult?.invoke(true)
        } catch (e: Exception) {
            Log.e(TAG, "addView failed", e)
            onResult?.invoke(false)
        }
    }

    fun bringToFront() = runOnMain {
        try {
            composeView?.let { view ->
                if (view.isAttachedToWindow) {
                    windowManager.bringViewToFront(view)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "bringToFront failed", e)
        }
    }

    fun bringToBack() = runOnMain {
        try {
            composeView?.let { view ->
                if (view.isAttachedToWindow) {
                    windowManager.bringToBack(view, null)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "bringToBack failed", e)
        }
    }

    fun updateLayout(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        mode: WindowMode = currentWindowMode ?: WindowMode.NORMAL
    ) = runOnMain {
        val prevMode = currentWindowMode
        currentWindowMode = mode
        if (prevMode != null && prevMode != mode) {
            val fromX = windowParams.x
            val fromY = windowParams.y
            val fromW = windowParams.width
            val fromH = windowParams.height
            pendingX = x
            pendingY = y
            pendingWidth = width
            pendingHeight = height
            hasPendingLayout = false
            if (layoutUpdateScheduled) {
                Choreographer.getInstance().removeFrameCallback(frameCallback)
                layoutUpdateScheduled = false
            }
            startModeMorphAnimation(prevMode, mode, fromX, fromY, fromW, fromH, x, y, width, height)
            return@runOnMain
        }
        if (morphAnimator?.isRunning == true) {
            morphTargetX = x
            morphTargetY = y
            pendingX = x
            pendingY = y
            pendingWidth = width
            pendingHeight = height
            return@runOnMain
        }
        if (imeOffsetY != 0 && pendingY != y) {
            imeAnimator?.cancel()
            imeOffsetY = 0
        }
        val targetWindowY = y + imeOffsetY
        if (windowParams.x == x && windowParams.y == targetWindowY && windowParams.width == width && windowParams.height == height) {
            return@runOnMain
        }
        pendingX = x
        pendingY = y
        pendingWidth = width
        pendingHeight = height
        hasPendingLayout = true
        if (!layoutUpdateScheduled) {
            layoutUpdateScheduled = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    private fun startModeMorphAnimation(
        fromMode: WindowMode,
        toMode: WindowMode,
        fromX: Int,
        fromY: Int,
        fromW: Int,
        fromH: Int,
        toX: Int,
        toY: Int,
        toW: Int,
        toH: Int
    ) {
        morphAnimator?.cancel()
        val view = composeView
        if (view == null || !view.isAttachedToWindow || toW <= 0 || toH <= 0 || fromW <= 0 || fromH <= 0) {
            pendingX = toX
            pendingY = toY
            pendingWidth = toW
            pendingHeight = toH
            hasPendingLayout = true
            applyPendingLayout()
            return
        }

        morphTargetX = toX
        morphTargetY = toY
        val isExpanding = toW > fromW || toH > fromH
        val isContinuousShrinkToMini = !isExpanding && toMode == WindowMode.MINI
        val startX: Float
        val startY: Float
        val startScaleX: Float
        val startScaleY: Float
        val endScaleX: Float
        val endScaleY: Float
        val startAlpha: Float

        if (isExpanding) {
            view.pivotX = 0f
            view.pivotY = 0f
            startX = fromX.toFloat()
            startY = fromY.toFloat()
            startScaleX = (fromW.toFloat() / toW).coerceIn(0.12f, 1f)
            startScaleY = (fromH.toFloat() / toH).coerceIn(0.12f, 1f)
            endScaleX = 1f
            endScaleY = 1f
            startAlpha = if (fromMode == WindowMode.BUBBLE) 0.72f else 0.88f
            windowParams.width = toW
            windowParams.height = toH
            windowParams.x = startX.roundToInt()
            windowParams.y = startY.roundToInt()
        } else if (isContinuousShrinkToMini) {
            view.pivotX = 0f
            view.pivotY = 0f
            startX = fromX.toFloat()
            startY = fromY.toFloat()
            startScaleX = 1f
            startScaleY = 1f
            endScaleX = (toW.toFloat() / fromW).coerceIn(0.15f, 1f)
            endScaleY = (toH.toFloat() / fromH).coerceIn(0.15f, 1f)
            startAlpha = 1f
            windowParams.width = fromW
            windowParams.height = fromH
            windowParams.x = startX.roundToInt()
            windowParams.y = startY.roundToInt()
        } else {
            view.pivotX = toW / 2f
            view.pivotY = toH / 2f
            startX = toX.toFloat()
            startY = toY.toFloat()
            startScaleX = 0.65f
            startScaleY = 0.65f
            endScaleX = 1f
            endScaleY = 1f
            startAlpha = 0.72f
            windowParams.width = toW
            windowParams.height = toH
            windowParams.x = toX
            windowParams.y = toY
        }

        view.scaleX = startScaleX
        view.scaleY = startScaleY
        view.alpha = startAlpha
        try {
            windowManager.updateViewLayout(view, windowParams)
            view.invalidateOutline()
        } catch (e: Exception) {
            Log.e(TAG, "initial morph updateViewLayout failed", e)
        }

        val durationMs = if (isExpanding) 250L else 220L
        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = EMPHASIZED_DECELERATE
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                view.scaleX = startScaleX + (endScaleX - startScaleX) * t
                view.scaleY = startScaleY + (endScaleY - startScaleY) * t
                view.alpha = startAlpha + (1f - startAlpha) * t
                val curX = (startX + (morphTargetX - startX) * t).roundToInt()
                val curY = (startY + (morphTargetY - startY) * t).roundToInt()
                if (windowParams.x != curX || windowParams.y != curY) {
                    windowParams.x = curX
                    windowParams.y = curY
                    if (view.isAttachedToWindow) {
                        try {
                            windowManager.updateViewLayout(view, windowParams)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    morphAnimator = null
                    view.scaleX = 1f
                    view.scaleY = 1f
                    view.alpha = 1f
                    view.pivotX = toW / 2f
                    view.pivotY = toH / 2f
                    if (windowParams.x != morphTargetX || windowParams.y != morphTargetY ||
                        windowParams.width != pendingWidth || windowParams.height != pendingHeight
                    ) {
                        windowParams.x = morphTargetX
                        windowParams.y = morphTargetY
                        if (pendingWidth > 0) windowParams.width = pendingWidth
                        if (pendingHeight > 0) windowParams.height = pendingHeight
                        if (view.isAttachedToWindow) {
                            try {
                                windowManager.updateViewLayout(view, windowParams)
                                view.invalidateOutline()
                                view.requestApplyInsets()
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
            })
            start()
        }
    }

    private fun applyPendingLayout() {
        layoutUpdateScheduled = false
        if (!hasPendingLayout) return
        hasPendingLayout = false
        windowParams.x = pendingX
        windowParams.y = pendingY + imeOffsetY
        windowParams.width = pendingWidth
        windowParams.height = pendingHeight
        try {
            composeView?.let { view ->
                if (view.isAttachedToWindow) {
                    windowManager.updateViewLayout(view, windowParams)
                    view.invalidateOutline()
                    view.requestApplyInsets()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "updateViewLayout failed", e)
        }
    }

    private fun animateImeOffset(view: View, targetOffsetY: Int) {
        if (imeOffsetY == targetOffsetY && imeAnimator == null) return
        imeAnimator?.cancel()
        val startOffset = imeOffsetY
        if (!view.isAttachedToWindow || morphAnimator?.isRunning == true) {
            imeOffsetY = targetOffsetY
            return
        }
        imeAnimator = ValueAnimator.ofInt(startOffset, targetOffsetY).apply {
            duration = 180L
            interpolator = EMPHASIZED_DECELERATE
            addUpdateListener { anim ->
                imeOffsetY = anim.animatedValue as Int
                val baseY = if (pendingHeight > 0) pendingY else windowParams.y
                val desiredY = baseY + imeOffsetY
                if (windowParams.y != desiredY && view.isAttachedToWindow) {
                    windowParams.y = desiredY
                    try {
                        windowManager.updateViewLayout(view, windowParams)
                    } catch (_: Exception) {
                    }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    imeAnimator = null
                }
            })
            start()
        }
    }

    fun setHiddenForKeyguard(hidden: Boolean) = runOnMain {
        isHiddenForKeyguard = hidden
        composeView?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    private fun scaleInInternal() {
        composeView?.let { view ->
            view.pivotX = windowParams.width / 2f
            view.pivotY = windowParams.height / 2f
            val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 0.84f, 1f)
            val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.84f, 1f)
            val alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f)

            AnimatorSet().apply {
                playTogether(scaleX, scaleY, alpha)
                duration = ENTER_DURATION_MS
                interpolator = EMPHASIZED_DECELERATE
                start()
            }
        }
    }

    fun animateModePulse(fromScale: Float = 0.86f) = runOnMain {
        composeView?.let { view ->
            view.pivotX = windowParams.width / 2f
            view.pivotY = windowParams.height / 2f
            val sx = ObjectAnimator.ofFloat(view, View.SCALE_X, fromScale, 1f)
            val sy = ObjectAnimator.ofFloat(view, View.SCALE_Y, fromScale, 1f)
            val a = ObjectAnimator.ofFloat(view, View.ALPHA, 0.72f, 1f)
            AnimatorSet().apply {
                playTogether(sx, sy, a)
                duration = 220L
                interpolator = EMPHASIZED_DECELERATE
                start()
            }
        }
    }

    fun scaleToFullscreen(onComplete: () -> Unit) = runOnMain {
        composeView?.let { view ->
            if (!view.isAttachedToWindow) {
                onComplete()
                return@runOnMain
            }
            view.pivotX = view.width / 2f
            view.pivotY = view.height / 2f
            val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.18f)
            val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 1.18f)
            val alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f)

            AnimatorSet().apply {
                playTogether(scaleX, scaleY, alpha)
                duration = 200L
                interpolator = EMPHASIZED_DECELERATE
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        onComplete()
                    }
                })
                start()
            }
        } ?: onComplete()
    }

    fun scaleOut(onComplete: () -> Unit) = runOnMain {
        composeView?.let { view ->
            view.pivotX = view.width / 2f
            view.pivotY = view.height / 2f
            val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 0.82f)
            val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.82f)
            val alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f)

            AnimatorSet().apply {
                playTogether(scaleX, scaleY, alpha)
                duration = EXIT_DURATION_MS
                interpolator = EMPHASIZED_ACCELERATE
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        onComplete()
                    }
                })
                start()
            }
        } ?: onComplete()
    }

    fun requestFocus() = runOnMain {
        composeView?.requestFocus()
    }

    fun onOutsideTouch() = runOnMain {
    }

    fun destroy(reason: String, onDestroyed: () -> Unit) = runOnMain {
        Log.i(TAG, "destroy: $reason")
        composeView?.let { view ->
            if (view.isAttachedToWindow) {
                scaleOut {
                    removeWindowInternal()
                    onDestroyed()
                }
            } else {
                onDestroyed()
            }
        } ?: onDestroyed()
    }

    private fun removeWindowInternal() {
        try {
            morphAnimator?.cancel()
            imeAnimator?.cancel()
            imeAnimator = null
            morphAnimator = null
            if (layoutUpdateScheduled) {
                Choreographer.getInstance().removeFrameCallback(frameCallback)
                layoutUpdateScheduled = false
            }
            composeView?.let { view ->
                view.animate().cancel()
                view.setOnApplyWindowInsetsListener(null)
                view.outlineProvider = null
                if (view.isAttachedToWindow) {
                    windowManager.removeViewImmediate(view)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "removeView failed", e)
        }
        composeView = null
    }

    fun removeWindow() = runOnMain {
        removeWindowInternal()
    }

    private fun resolveWindowManager(): WindowManager {
        if (targetDisplayId != Display.DEFAULT_DISPLAY
            && targetDisplayId != Display.INVALID_DISPLAY) {
            val dm = context.getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(targetDisplayId)
            if (display != null) {
                val displayContext = context.createWindowContext(
                    display,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    null)
                return displayContext.getSystemService(WindowManager::class.java)
            }
        }
        return context.getSystemService(WindowManager::class.java)
    }
}
