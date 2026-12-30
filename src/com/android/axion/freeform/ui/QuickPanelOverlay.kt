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

package com.android.axion.freeform.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.DragAndDropPermissions
import android.view.DragEvent
import android.view.SurfaceControl
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.android.axion.compose.theme.AxionTheme
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.activity.V3QuickPanelSettings
import com.android.axion.freeform.activity.V3SettingsActivity
import com.android.axion.freeform.freeform.domain.FreeformLauncher
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.ui.components.DragMaskContent
import com.android.axion.freeform.ui.components.EdgePillContent
import com.android.axion.freeform.ui.components.QuickPanelScreen
import com.android.axion.freeform.ui.components.QuickPanelScreenActions
import com.android.axion.freeform.ui.components.QuickPanelScreenState
import com.android.axion.freeform.ui.components.SidebarDragLaunchState
import com.android.axion.freeform.ui.components.SidebarRailActions
import com.android.axion.freeform.ui.components.computeFloatingDragCardRect
import com.android.axion.freeform.ui.components.quickPanelToolIconForId
import com.android.axion.freeform.util.FreeformUtils
import com.android.axion.freeform.util.SettingInfo
import kotlin.math.abs
import kotlin.math.roundToInt

class QuickPanelOverlay(
    private val context: Context,
    private val freeformLauncher: FreeformLauncher,
    private val appHelper: AppHelper
) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pillView: View? = null
    private var panelView: com.android.axion.compose.host.AxComposeView? = null
    private var pillAdded = false
    private var dragMaskView: com.android.axion.compose.host.AxComposeView? = null
    private var dragMaskAdded = false
    private var panelAdded = false

    private var isRightSide by mutableStateOf(SettingsProvider.getPillGravity(context) != Gravity.START)
    private var isMovingMode by mutableStateOf(false)
    private var showAllAppsDrawer by mutableStateOf(false)
    private var isPanelVisible by mutableStateOf(false)
    private var hidePanelRunnable: Runnable? = null
    private var isEdgePillIdle by mutableStateOf(false)
    private val edgePillIdleRunnable = Runnable {
        isEdgePillIdle = true
    }
    private var shortcuts by mutableStateOf<List<SettingInfo>>(emptyList())
    private var launchModeMenuTarget by mutableStateOf<SettingInfo?>(null)
    private var dragLaunchState by mutableStateOf<SidebarDragLaunchState?>(null)
    private var recentApps by mutableStateOf<List<SettingInfo>>(emptyList())
    private var refreshTrigger by mutableIntStateOf(0)

    private var isDragHoveringPanel by mutableStateOf(false)
    private var hoveredDropPackage by mutableStateOf<String?>(null)
    private val appShortcutBounds = mutableMapOf<String, androidx.compose.ui.geometry.Rect>()
    private var edgeDragOpenRunnable: Runnable? = null
    private val pillLayoutParams = LayoutParams().apply {
        type = LayoutParams.TYPE_APPLICATION_OVERLAY
        width = dpToPx(16f)
        height = dpToPx(104f)
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.TOP or if (SettingsProvider.getPillGravity(context) == Gravity.START) {
            Gravity.START
        } else {
            Gravity.END
        }
        flags = LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED
        privateFlags = LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY or
                LayoutParams.PRIVATE_FLAG_IS_ROUNDED_CORNERS_OVERLAY or
                LayoutParams.PRIVATE_FLAG_INTERCEPT_GLOBAL_DRAG_AND_DROP
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "AxFreeFormEdgePill"
    }

    private val panelLayoutParams = LayoutParams().apply {
        type = LayoutParams.TYPE_APPLICATION_OVERLAY
        width = LayoutParams.MATCH_PARENT
        height = LayoutParams.MATCH_PARENT
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.TOP or Gravity.START
        flags = LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED
        privateFlags = LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY or
                LayoutParams.PRIVATE_FLAG_INTERCEPT_GLOBAL_DRAG_AND_DROP
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "AxFreeFormQuickPanel"
    }
    private val dragMaskLayoutParams = LayoutParams().apply {
        type = LayoutParams.TYPE_APPLICATION_OVERLAY
        width = LayoutParams.MATCH_PARENT
        height = LayoutParams.MATCH_PARENT
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.TOP or Gravity.START
        flags = LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED
        privateFlags = LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "AxFreeFormDragMask"
    }


    fun ensureEdgePillVisible() {
        mainHandler.post {
            if (!SettingsProvider.isSidebarEnabled(context)) {
                hidePanel()
                removeEdgePill()
                return@post
            }
            if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) {
                removeEdgePill()
                return@post
            }
            if (SettingsProvider.isHideInGameEnabled(context) &&
                SettingsProvider.isGamingModeActive(context)
            ) {
                hidePanel()
                removeEdgePill()
                return@post
            }
            isRightSide = SettingsProvider.getPillGravity(context) != Gravity.START
            if (pillView == null) {
                pillView = createEdgePillView()
            }
            updatePillCoordinates()
            if (!pillAdded) {
                runCatching {
                    windowManager?.addView(pillView, pillLayoutParams)
                    pillAdded = true
                    scheduleEdgePillIdle()
                }
            } else {
                runCatching {
                    windowManager?.updateViewLayout(pillView, pillLayoutParams)
                }
            }
        }
    }

    fun removeEdgePill() {
        mainHandler.post {
            mainHandler.removeCallbacks(edgePillIdleRunnable)
            isEdgePillIdle = false
            hideDragMask()
            if (pillAdded && pillView != null) {
                runCatching { windowManager?.removeViewImmediate(pillView) }
                pillAdded = false
            }
            pillView = null
        }
    }

    private val dataExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun setPanelWindowInteractive(interactive: Boolean) {
        panelLayoutParams.flags = if (interactive) {
            LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED
        } else {
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED
        }
    }

    fun showPanel() {
        mainHandler.post {
            if (!SettingsProvider.isSidebarEnabled(context)) return@post
            if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return@post
            if (SettingsProvider.isHideInGameEnabled(context) &&
                SettingsProvider.isGamingModeActive(context)
            ) {
                return@post
            }
            hidePanelRunnable?.let { mainHandler.removeCallbacks(it) }
            hidePanelRunnable = null
            mainHandler.removeCallbacks(edgePillIdleRunnable)
            isEdgePillIdle = false
            showAllAppsDrawer = false
            launchModeMenuTarget = null
            dragLaunchState = null
            isRightSide = SettingsProvider.getPillGravity(context) != Gravity.START
            setPanelWindowInteractive(true)

            if (panelView == null) {
                panelView = createPanelComposeView()
            }
            if (!panelAdded) {
                isPanelVisible = false
                panelView?.visibility = View.VISIBLE
                runCatching {
                    windowManager?.addView(panelView, panelLayoutParams)
                    panelAdded = true
                    SettingsProvider.setSidebarExpanded(context, true)
                }
                panelView?.postOnAnimation {
                    if (panelAdded && SettingsProvider.isSidebarEnabled(context)) {
                        isPanelVisible = true
                    }
                }
            } else {
                val wasHidden = panelView?.visibility != View.VISIBLE
                if (wasHidden) {
                    isPanelVisible = false
                    panelView?.visibility = View.VISIBLE
                }
                runCatching { windowManager?.updateViewLayout(panelView, panelLayoutParams) }
                SettingsProvider.setSidebarExpanded(context, true)
                if (wasHidden) {
                    panelView?.postOnAnimation {
                        if (panelAdded && SettingsProvider.isSidebarEnabled(context)) {
                            isPanelVisible = true
                        }
                    }
                } else {
                    isPanelVisible = true
                }
            }
            refreshPanelDataAsync()
        }
    }

    fun hidePanel() {
        mainHandler.post {
            if (!panelAdded || panelView == null) return@post
            showAllAppsDrawer = false
            launchModeMenuTarget = null
            dragLaunchState = null
            isDragHoveringPanel = false
            hoveredDropPackage = null
            appShortcutBounds.clear()
            isPanelVisible = false
            setPanelWindowInteractive(false)
            runCatching { windowManager?.updateViewLayout(panelView, panelLayoutParams) }
            SettingsProvider.setSidebarExpanded(context, false)
            hidePanelRunnable?.let { mainHandler.removeCallbacks(it) }
            val runnable = Runnable {
                if (panelAdded && !isPanelVisible && panelView != null) {
                    panelView?.visibility = View.INVISIBLE
                }
                hidePanelRunnable = null
            }
            hidePanelRunnable = runnable
            mainHandler.postDelayed(runnable, 260L)
            scheduleEdgePillIdle()
        }
    }

    fun togglePanel() {
        if (isPanelVisible) {
            hidePanel()
        } else {
            showPanel()
        }
    }

    fun onConfigurationChanged() {
        mainHandler.post {
            if (panelAdded && !isPanelVisible && panelView != null) {
                runCatching { windowManager?.removeViewImmediate(panelView) }
                panelAdded = false
                panelView = null
            }
            ensureEdgePillVisible()
            refreshTrigger++
        }
    }

    fun destroy() {
        hidePanelRunnable?.let { mainHandler.removeCallbacks(it) }
        hidePanelRunnable = null
        if (panelAdded && panelView != null) {
            runCatching { windowManager?.removeViewImmediate(panelView) }
            panelAdded = false
            panelView = null
        }
        runCatching { dataExecutor.shutdownNow() }
        removeEdgePill()
        hideDragMask()
    }

    private fun refreshPanelDataAsync() {
        dataExecutor.execute {
            val selected = FreeformUtils.loadSelectedShortcuts(context, appHelper)
            val excluded = selected.filter { it.type == SettingInfo.TYPE_APP }
                .map { it.packageName }
                .toSet()
            val recents = FreeformUtils.getRecentAppShortcuts(
                context,
                appHelper,
                excluded,
                maxCount = 3
            )
            mainHandler.post {
                shortcuts = selected
                recentApps = recents
                refreshTrigger++
            }
        }
    }

    private fun updatePillCoordinates() {
        val bounds = getScreenBounds()
        val yFraction = SettingsProvider.getPillYFraction(context)
        pillLayoutParams.gravity = Gravity.TOP or if (isRightSide) Gravity.END else Gravity.START
        pillLayoutParams.x = 0
        pillLayoutParams.y = ((bounds.height() - pillLayoutParams.height) * yFraction).roundToInt()
            .coerceIn(dpToPx(48f), (bounds.height() - pillLayoutParams.height - dpToPx(48f)).coerceAtLeast(dpToPx(48f)))
        pillView?.systemGestureExclusionRects = listOf(
            Rect(0, 0, pillLayoutParams.width, pillLayoutParams.height)
        )
    }

    private fun scheduleEdgePillIdle() {
        mainHandler.removeCallbacks(edgePillIdleRunnable)
        isEdgePillIdle = false
        mainHandler.postDelayed(edgePillIdleRunnable, 3000L)
    }

    private fun onTouchInEdgePill(isUp: Boolean) {
        mainHandler.removeCallbacks(edgePillIdleRunnable)
        isEdgePillIdle = false
        if (isUp && !isPanelVisible) {
            mainHandler.postDelayed(edgePillIdleRunnable, 3000L)
        }
    }

    private class EdgePillGestureState(
        var downRawX: Float = 0f,
        var downRawY: Float = 0f,
        var downTime: Long = 0L,
        var startY: Int = 0,
        var draggingPosition: Boolean = false,
        var swipedOpen: Boolean = false
    )

    private fun showDragMask() {
        if (dragMaskAdded) {
            return
        }
        val view = com.android.axion.compose.host.AxComposeView(context).apply {
            setContent {
                AxionTheme(applySystemBars = false) {
                    DragMaskContent(isRightSide = isRightSide)
                }
            }
        }
        dragMaskView = view
        runCatching {
            windowManager?.addView(view, dragMaskLayoutParams)
            dragMaskAdded = true
        }
    }

    private fun hideDragMask() {
        if (dragMaskAdded && dragMaskView != null) {
            runCatching { windowManager?.removeViewImmediate(dragMaskView) }
        }
        dragMaskView = null
        dragMaskAdded = false
    }

    private fun createEdgePillView(): View {
        val view = com.android.axion.compose.host.AxComposeView(context).apply {
            setContent {
                AxionTheme(applySystemBars = false) {
                    EdgePillContent(
                        isRightSide = isRightSide,
                        isHidden = isPanelVisible,
                        isMovingMode = isMovingMode,
                        isEdgePillIdle = isEdgePillIdle
                    )
                }
            }
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                v.systemGestureExclusionRects = listOf(Rect(0, 0, v.width, v.height))
            }
        }
        view.setOnTouchListener(createEdgePillTouchListener())
        view.setOnDragListener(createEdgePillDragListener())
        return view
    }

    private fun createEdgePillTouchListener(): View.OnTouchListener {
        val state = EdgePillGestureState()
        val longPressRunnable = Runnable {
            if (!state.swipedOpen) {
                state.draggingPosition = true
                isMovingMode = true
                SettingsProvider.setPillMoving(context, true)
                showDragMask()
                FreeformUtils.vibrateIfEnabled(context, 36L)
            }
        }
        return View.OnTouchListener { _, event ->
            val bounds = getScreenBounds()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onTouchInEdgePill(isUp = false)
                    state.downRawX = event.rawX
                    state.downRawY = event.rawY
                    state.downTime = System.currentTimeMillis()
                    state.startY = pillLayoutParams.y
                    state.draggingPosition = false
                    state.swipedOpen = false
                    if (!SettingsProvider.isPillPositionLocked(context)) {
                        mainHandler.postDelayed(longPressRunnable, 380L)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    onTouchInEdgePill(isUp = false)
                    handleEdgePillMove(event, bounds, state, longPressRunnable)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    onTouchInEdgePill(isUp = true)
                    mainHandler.removeCallbacks(longPressRunnable)
                    handleEdgePillRelease(event, bounds, state)
                    true
                }
                else -> false
            }
        }
    }

    private fun handleEdgePillMove(
        event: MotionEvent,
        bounds: Rect,
        state: EdgePillGestureState,
        longPressRunnable: Runnable
    ) {
        val dx = event.rawX - state.downRawX
        val dy = event.rawY - state.downRawY
        if (state.draggingPosition) {
            val minMargin = dpToPx(48f)
            val maxY = (bounds.height() - pillLayoutParams.height - minMargin)
                .coerceAtLeast(minMargin)
            val newY = (state.startY + dy.roundToInt()).coerceIn(minMargin, maxY)
            val newRightSide = event.rawX >= bounds.width() / 2f
            if (newRightSide != isRightSide) {
                isRightSide = newRightSide
                pillLayoutParams.gravity =
                    Gravity.TOP or if (isRightSide) Gravity.END else Gravity.START
            }
            pillLayoutParams.y = newY
            runCatching { windowManager?.updateViewLayout(pillView, pillLayoutParams) }
            return
        }
        if (!state.swipedOpen) {
            val inwardSwipe = if (isRightSide) -dx else dx
            if (inwardSwipe > dpToPx(18f) && abs(dx) > abs(dy) * 0.8f) {
                mainHandler.removeCallbacks(longPressRunnable)
                state.swipedOpen = true
                FreeformUtils.vibrateIfEnabled(context, 20L)
                showPanel()
            }
        }
    }

    private fun handleEdgePillRelease(
        event: MotionEvent,
        bounds: Rect,
        state: EdgePillGestureState
    ) {
        if (state.draggingPosition) {
            state.draggingPosition = false
            isMovingMode = false
            hideDragMask()
            SettingsProvider.setPillMoving(context, false)
            SettingsProvider.setPillGravity(
                context,
                if (isRightSide) Gravity.END else Gravity.START
            )
            val frac = pillLayoutParams.y.toFloat() /
                (bounds.height() - pillLayoutParams.height).coerceAtLeast(1)
            SettingsProvider.setPillYFraction(context, frac)
            return
        }
        val isTap = !state.swipedOpen &&
            System.currentTimeMillis() - state.downTime < 260L &&
            abs(event.rawX - state.downRawX) < dpToPx(12f) &&
            abs(event.rawY - state.downRawY) < dpToPx(12f)
        if (isTap) {
            FreeformUtils.vibrateIfEnabled(context, 18L)
            showPanel()
        }
    }

    private fun createEdgePillDragListener(): View.OnDragListener {
        return View.OnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> event.clipDescription != null
                DragEvent.ACTION_DRAG_ENTERED -> {
                    onTouchInEdgePill(isUp = false)
                    edgeDragOpenRunnable?.let { mainHandler.removeCallbacks(it) }
                    val runnable = Runnable {
                        FreeformUtils.vibrateIfEnabled(context, 18L)
                        showPanel()
                    }
                    edgeDragOpenRunnable = runnable
                    mainHandler.postDelayed(runnable, 200L)
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                    onTouchInEdgePill(isUp = true)
                    edgeDragOpenRunnable?.let { mainHandler.removeCallbacks(it) }
                    edgeDragOpenRunnable = null
                    true
                }
                else -> true
            }
        }
    }

    private fun createPanelComposeView(): com.android.axion.compose.host.AxComposeView {
        return com.android.axion.compose.host.AxComposeView(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == android.view.KeyEvent.KEYCODE_BACK &&
                    event.action == android.view.KeyEvent.ACTION_UP
                ) {
                    if (launchModeMenuTarget != null) {
                        launchModeMenuTarget = null
                    } else if (showAllAppsDrawer) {
                        showAllAppsDrawer = false
                    } else {
                        hidePanel()
                    }
                    true
                } else {
                    false
                }
            }
            setOnDragListener { _, event ->
                handlePanelDragEvent(event)
            }
            setContent {
                val hostOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                val backOwner = remember(hostOwner) {
                    object : OnBackPressedDispatcherOwner {
                        override val lifecycle: Lifecycle = hostOwner.lifecycle
                        override val onBackPressedDispatcher = OnBackPressedDispatcher {
                            if (launchModeMenuTarget != null) {
                                launchModeMenuTarget = null
                            } else if (showAllAppsDrawer) {
                                showAllAppsDrawer = false
                            } else {
                                hidePanel()
                            }
                        }
                    }
                }
                CompositionLocalProvider(
                    LocalOnBackPressedDispatcherOwner provides backOwner
                ) {
                    AxionTheme(applySystemBars = false) {
                        QuickPanelScreen(
                            state = buildScreenState(),
                            actions = screenActions,
                            appHelper = appHelper
                        )
                    }
                }
            }
        }
    }

    private fun hidePanelImmediate() {
        mainHandler.post {
            showAllAppsDrawer = false
            launchModeMenuTarget = null
            dragLaunchState = null
            isDragHoveringPanel = false
            hoveredDropPackage = null
            appShortcutBounds.clear()
            isPanelVisible = false
            SettingsProvider.setSidebarExpanded(context, false)
            hidePanelRunnable?.let { mainHandler.removeCallbacks(it) }
            if (panelAdded && panelView != null) {
                setPanelWindowInteractive(false)
                runCatching { windowManager?.updateViewLayout(panelView, panelLayoutParams) }
                val runnable = Runnable {
                    if (panelAdded && !isPanelVisible) {
                        panelView?.visibility = View.INVISIBLE
                    }
                    hidePanelRunnable = null
                }
                hidePanelRunnable = runnable
                mainHandler.postDelayed(runnable, 48L)
            }
            scheduleEdgePillIdle()
        }
    }

    private fun finishDragOutLaunch(item: SettingInfo, screenX: Float, screenY: Float) {
        val bounds = getScreenBounds()
        val screenW = bounds.width().coerceAtLeast(1)
        val screenH = bounds.height().coerceAtLeast(1)
        val distFromEdge = if (isRightSide) (screenW - screenX) else screenX
        if (distFromEdge < dpToPx(36f)) {
            dragLaunchState = null
            return
        }
        val density = context.resources.displayMetrics.density
        val cardRect = computeFloatingDragCardRect(
            pointerX = screenX,
            pointerY = screenY,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isRightSide = isRightSide,
            density = density
        )
        FreeformUtils.vibrateIfEnabled(context, 24L)
        hidePanelImmediate()
        freeformLauncher.launchFreeform(
            packageName = item.packageName,
            activityName = item.activityName,
            startRect = cardRect
        )
    }

    private val screenActions = QuickPanelScreenActions(
        railActions = SidebarRailActions(
            onShortcutClick = ::executePanelShortcut,
            onShortcutLongClick = ::selectLaunchModeTarget,
            onDragLaunchStart = { item, x, y ->
                launchModeMenuTarget = null
                FreeformUtils.vibrateIfEnabled(context, 20L)
                dragLaunchState = SidebarDragLaunchState(item, x, y)
            },
            onDragLaunchMove = { x, y ->
                dragLaunchState = dragLaunchState?.copy(pointerX = x, pointerY = y)
            },
            onDragLaunchEnd = { x, y ->
                val active = dragLaunchState
                dragLaunchState = null
                if (active != null) {
                    finishDragOutLaunch(active.item, x, y)
                }
            },
            onDragLaunchCancel = { dragLaunchState = null },
            onAppBoundsChanged = { pkg, rect -> appShortcutBounds[pkg] = rect },
            onToggleAllAppsDrawer = { showAllAppsDrawer = !showAllAppsDrawer },
            onOpenCustomize = { openPanelActivity(V3QuickPanelSettings::class.java) }
        ),
        onBackdropTap = ::dismissTopLayer,
        onCloseAllAppsDrawer = { showAllAppsDrawer = false },
        onOpenSettings = { openPanelActivity(V3SettingsActivity::class.java) },
        onDismissLaunchModeMenu = { launchModeMenuTarget = null },
        onLaunchFreeform = { item ->
            val iconRect = appShortcutBounds[item.packageName]?.let { b ->
                Rect(
                    b.left.roundToInt(),
                    b.top.roundToInt(),
                    b.right.roundToInt(),
                    b.bottom.roundToInt()
                )
            }
            hidePanel()
            freeformLauncher.launchFreeform(
                packageName = item.packageName,
                activityName = item.activityName,
                startRect = iconRect
            )
        },
        onLaunchFullscreen = { item ->
            hidePanel()
            FreeformUtils.launchAppFullscreen(context, item.packageName, item.activityName)
        },
        onLaunchBubble = { item ->
            hidePanel()
            appHelper.launchAsBubble(item.packageName, item.activityName)
        }
    )

    private fun buildScreenState(): QuickPanelScreenState {
        return QuickPanelScreenState(
            isRightSide = isRightSide,
            isPanelVisible = isPanelVisible,
            showAllAppsDrawer = showAllAppsDrawer,
            shortcuts = shortcuts,
            recentApps = recentApps,
            hoveredDropPackage = hoveredDropPackage,
            launchModeMenuTarget = launchModeMenuTarget,
            dragLaunchState = dragLaunchState,
            refreshTrigger = refreshTrigger
        )
    }

    private fun dismissTopLayer() {
        if (launchModeMenuTarget != null) {
            launchModeMenuTarget = null
        } else if (showAllAppsDrawer) {
            showAllAppsDrawer = false
        } else {
            hidePanel()
        }
    }

    private fun executePanelShortcut(item: SettingInfo) {
        launchModeMenuTarget = null
        val iconRect = appShortcutBounds[item.packageName]?.let { b ->
            Rect(
                b.left.roundToInt(),
                b.top.roundToInt(),
                b.right.roundToInt(),
                b.bottom.roundToInt()
            )
        }
        FreeformUtils.executeShortcut(
            context = context,
            item = item,
            appHelper = appHelper,
            freeformLauncher = freeformLauncher,
            startRect = iconRect
        ) {
            hidePanel()
        }
    }

    private fun selectLaunchModeTarget(item: SettingInfo) {
        FreeformUtils.vibrateIfEnabled(context, SHORTCUT_LONG_PRESS_VIBRATE_MS)
        launchModeMenuTarget = item
    }

    private fun openPanelActivity(activityClass: Class<*>) {
        hidePanel()
        val intent = Intent(context, activityClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun handlePanelDragEvent(event: DragEvent): Boolean {
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> return event.clipDescription != null
            DragEvent.ACTION_DRAG_ENTERED -> {
                isDragHoveringPanel = true
                return true
            }
            DragEvent.ACTION_DRAG_LOCATION -> {
                isDragHoveringPanel = true
                hoveredDropPackage = findAppShortcutAt(event.x, event.y)?.packageName
                return true
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                hoveredDropPackage = null
                return true
            }
            DragEvent.ACTION_DROP -> {
                val targetItem = findAppShortcutAt(event.x, event.y)
                isDragHoveringPanel = false
                hoveredDropPackage = null
                if (targetItem == null) {
                    return false
                }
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
                FreeformUtils.vibrateIfEnabled(context, 22L)
                hidePanel()
                freeformLauncher.launchFreeformWithDrop(
                    packageName = targetItem.packageName,
                    activityName = targetItem.activityName,
                    clipData = clipData,
                    permissions = permissions
                )
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                isDragHoveringPanel = false
                hoveredDropPackage = null
                return true
            }
            else -> return false
        }
    }

    private fun findAppShortcutAt(x: Float, y: Float): SettingInfo? {
        val hitPkg = appShortcutBounds.entries.firstOrNull { (_, rect) ->
            x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom
        }?.key ?: return null
        return (shortcuts + recentApps).firstOrNull {
            it.type == SettingInfo.TYPE_APP && it.packageName == hitPkg
        }
    }

    private fun getScreenBounds(): Rect {
        return windowManager?.currentWindowMetrics?.bounds ?: Rect(0, 0, 1080, 2400)
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * context.resources.displayMetrics.density).roundToInt()
    }

    companion object {
        private const val SHORTCUT_LONG_PRESS_VIBRATE_MS = 24L

        fun toolIconForId(toolId: Int): ImageVector = quickPanelToolIconForId(toolId)
    }
}
