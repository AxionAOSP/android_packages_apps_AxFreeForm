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
import android.view.Display
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.TextureView
import android.view.DragAndDropPermissions
import android.view.DragEvent
import android.view.SurfaceControl
import com.android.axion.freeform.freeform.presentation.FreeformStateManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import kotlin.math.roundToInt
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.axion.freeform.data.repository.FreeformSettingsRepository
import com.android.axion.freeform.freeform.data.FreeformRepository
import com.android.axion.freeform.freeform.presentation.FreeformWindowContent
import com.android.axion.freeform.freeform.presentation.FreeformWindowViewModel
import com.android.axion.freeform.lifecycle.repeatWhenAttached

class FreeformWindowCompose(
    private val context: Context,
    private val packageName: String,
    private val activityName: String,
    private val userId: Int,
    private val freeformWindowManager: FreeformWindowManager,
    private val repository: FreeformRepository,
    private val settingsRepository: FreeformSettingsRepository,
    private val taskId: Int = -1,
    val desktopMode: Boolean = false,
    private val targetDisplayId: Int = Display.DEFAULT_DISPLAY,
) : TextureView.SurfaceTextureListener {

    companion object {
        private const val TAG = "FreeformWindowCompose"
    }

    private lateinit var textureView: TextureView

    private var destroyed = false
    private var outsideTouchTrigger by mutableIntStateOf(0)
    private var isDropTargetHovering by mutableStateOf(false)

    private val windowController = WindowController(context, packageName, targetDisplayId)

    private val viewModel = FreeformWindowViewModel(
        context = context,
        packageName = packageName,
        activityName = activityName,
        userId = userId,
        freeformWindowManager = freeformWindowManager,
        repository = repository,
        settingsRepository = settingsRepository,
        taskId = taskId,
        desktopMode = desktopMode,
        onWindowDead = { destroy("App killed externally") }
    )

    val stateManager: FreeformStateManager get() = viewModel.stateManager

    init {
        viewModel.register(this)
        createFreeformView()
    }

    private fun createFreeformView() {
        windowController.initWindowParams(
            width = viewModel.config.width,
            height = viewModel.config.height,
            x = viewModel.initialX.roundToInt(),
            y = viewModel.initialY.roundToInt()
        )

        val composeView = ComposeView(context).apply {
            setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) {
                    outsideTouchTrigger++
                }
                false
            }
            setOnDragListener { _, event ->
                handleDragEvent(event)
            }
            repeatWhenAttached {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    setContent {
                        FreeformApp()
                    }
                }
            }
        }

        viewModel.overlayView = composeView

        windowController.createWindow(composeView) { success ->
            if (!success) {
                Log.e(TAG, "Failed to create freeform window")
            }
        }
    }

    @Composable
    private fun FreeformApp() {
        val isDark = isSystemInDarkTheme()
        val colorScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        val conciseCaptionEnabled by viewModel.conciseCaptionEnabled.collectAsStateWithLifecycle()
        
        LaunchedEffect(Unit) {
            viewModel.stateManager.loadAppIcon()
        }
        MaterialTheme(colorScheme = colorScheme) {
            FreeformWindowContent(
                stateManager = viewModel.stateManager,
                stateFlow = viewModel.windowState,
                freeformWindowManager = viewModel.freeformWindowManager,
                density = viewModel.density,
                scope = viewModel.scope,
                onCloseAndKill = { closeWindow() },
                onBack = { viewModel.onBackPress() },
                onBringToFront = { bringToFront() },
                onMaximizeFullscreen = {
                    windowController.scaleToFullscreen {
                        viewModel.launchFullscreen {
                            closeWindow()
                        }
                    }
                },
                onUpdateWindowLayout = { x, y, w, h, mode ->
                    windowController.updateLayout(x.roundToInt(), y.roundToInt(), w, h, mode)
                },
                onSetupTextureView = { view ->
                    textureView = view
                    viewModel.setupTextureViewTouch(view)
                },
                textureViewListener = this@FreeformWindowCompose,
                inputInjector = viewModel.inputInjector,
                outsideTouchTrigger = outsideTouchTrigger,
                isDropTargetHovering = isDropTargetHovering,
                conciseCaptionEnabled = conciseCaptionEnabled,
            )
        }
    }
    fun bringToFront() {
        windowController.bringToFront()
    }

    fun bringToBack() {
        windowController.bringToBack()
    }

    fun setHiddenForKeyguard(hidden: Boolean) {
        windowController.setHiddenForKeyguard(hidden)
    }

    fun onOutsideTouch() {
        windowController.onOutsideTouch()
        outsideTouchTrigger++
    }
    fun deliverExternalDrop(
        clipData: android.content.ClipData,
        permissions: DragAndDropPermissions? = null
    ) {
        viewModel.handleExternalDrop(
            clipData = clipData,
            dropX = -1f,
            dropY = -1f,
            permissions = permissions
        )
    }

    private fun handleDragEvent(event: DragEvent): Boolean {
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                if (event.localState == "axfreeform_outward:$packageName") {
                    return false
                }
                return event.clipDescription != null
            }
            DragEvent.ACTION_DRAG_ENTERED -> {
                isDropTargetHovering = true
                return true
            }
            DragEvent.ACTION_DRAG_LOCATION -> {
                return true
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                isDropTargetHovering = false
                return true
            }
            DragEvent.ACTION_DROP -> {
                isDropTargetHovering = false
                event.dragSurface?.let { surface ->
                    runCatching {
                        SurfaceControl.Transaction().remove(surface).apply()
                        surface.release()
                    }
                }
                val clipData = event.clipData ?: return false
                val permissions = runCatching {
                    DragAndDropPermissions.obtain(event)?.also { it.takeTransient() }
                }.getOrNull()
                viewModel.handleExternalDrop(
                    clipData = clipData,
                    dropX = event.x,
                    dropY = event.y,
                    permissions = permissions
                )
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                isDropTargetHovering = false
                return true
            }
            else -> return false
        }
    }

    private fun closeWindow() {
        destroy("User closed freeform window")
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        viewModel.onSurfaceTextureAvailable(surface, width, height) { displayId ->
            Log.i(TAG, "Display ready: $displayId")
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    fun requestFocus() {
        windowController.requestFocus()
    }

    fun destroy(reason: String) {
        if (destroyed) return
        destroyed = true
        Log.i(TAG, "destroy called: $reason")

        if (::textureView.isInitialized) {
            textureView.surfaceTextureListener = null
        }
        
        windowController.destroy(reason) {
            viewModel.destroy()
        }
    }
}
