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

import android.graphics.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.axion.blur.AxBlurSurface
import com.android.axion.freeform.util.rememberFreeformBlurEnabled
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.R
import com.android.axion.freeform.util.FreeformUtils
import com.android.axion.freeform.util.SettingInfo
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val PANEL_FADE_IN_MS = 160
private const val PANEL_SLIDE_IN_MS = 190
private const val PANEL_FADE_OUT_MS = 150
private const val PANEL_SLIDE_OUT_MS = 170
private const val DRAWER_FADE_IN_MS = 150
private const val DRAWER_SLIDE_IN_MS = 180
private const val DRAWER_FADE_OUT_MS = 130
private const val DRAWER_SLIDE_OUT_MS = 150

private val PanelHorizontalPadding = 10.dp
private val PanelVerticalPadding = 16.dp
private val PanelItemSpacing = 10.dp
private val LaunchModeHorizontalPadding = 88.dp
private val CardMinWidth = 180.dp
private val CardMaxWidth = 220.dp
private val CardCornerRadius = 22.dp
private val CardPadding = 14.dp

internal data class SidebarDragLaunchState(
    val item: SettingInfo,
    val pointerX: Float,
    val pointerY: Float,
)

internal data class QuickPanelScreenState(
    val isRightSide: Boolean,
    val isPanelVisible: Boolean,
    val showAllAppsDrawer: Boolean,
    val shortcuts: List<SettingInfo>,
    val recentApps: List<SettingInfo>,
    val hoveredDropPackage: String?,
    val launchModeMenuTarget: SettingInfo?,
    val dragLaunchState: SidebarDragLaunchState? = null,
    val refreshTrigger: Int,
)

internal data class QuickPanelScreenActions(
    val railActions: SidebarRailActions,
    val onBackdropTap: () -> Unit,
    val onCloseAllAppsDrawer: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onDismissLaunchModeMenu: () -> Unit,
    val onLaunchFreeform: (SettingInfo) -> Unit,
    val onLaunchFullscreen: (SettingInfo) -> Unit,
    val onLaunchBubble: (SettingInfo) -> Unit,
)

@Composable
internal fun QuickPanelScreen(
    state: QuickPanelScreenState,
    actions: QuickPanelScreenActions,
    appHelper: AppHelper,
    modifier: Modifier = Modifier,
) {
    val alignment = if (state.isRightSide) Alignment.CenterEnd else Alignment.CenterStart
    val currentOnBackdropTap by rememberUpdatedState(actions.onBackdropTap)
    val isDraggingToFloat = state.dragLaunchState != null
    val panelDragAlpha by animateFloatAsState(
        targetValue = if (isDraggingToFloat) 0.08f else 1f,
        animationSpec = tween(150),
        label = "panelDragAlpha",
    )
    val panelDragScale by animateFloatAsState(
        targetValue = if (isDraggingToFloat) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "panelDragScale",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { currentOnBackdropTap() }) },
        contentAlignment = alignment,
    ) {
        AnimatedVisibility(
            visible = state.isPanelVisible,
            enter = fadeIn(animationSpec = tween(PANEL_FADE_IN_MS)) +
                slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                ) {
                    if (state.isRightSide) it else -it
                },
            exit = fadeOut(animationSpec = tween(PANEL_FADE_OUT_MS)) +
                slideOutHorizontally(animationSpec = tween(PANEL_SLIDE_OUT_MS)) {
                    if (state.isRightSide) it else -it
                },
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = panelDragAlpha
                    scaleX = panelDragScale
                    scaleY = panelDragScale
                }
            ) {
                QuickPanelRow(state = state, actions = actions, appHelper = appHelper)
            }
        }

        state.launchModeMenuTarget?.let { targetApp ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = LaunchModeHorizontalPadding),
                contentAlignment = alignment,
            ) {
                LaunchModeOverrideCard(
                    item = targetApp,
                    appHelper = appHelper,
                    actions = actions,
                )
            }
        }

        state.dragLaunchState?.let { dragState ->
            FloatingWindowDragCard(
                dragState = dragState,
                isRightSide = state.isRightSide,
                appHelper = appHelper,
            )
        }
    }
}

@Composable
private fun QuickPanelRow(
    state: QuickPanelScreenState,
    actions: QuickPanelScreenActions,
    appHelper: AppHelper,
) {
    val railState = SidebarRailState(
        shortcuts = state.shortcuts,
        recentApps = state.recentApps,
        hoveredDropPackage = state.hoveredDropPackage,
        showAllAppsDrawer = state.showAllAppsDrawer,
    )
    Row(
        modifier = Modifier.padding(
            horizontal = PanelHorizontalPadding,
            vertical = PanelVerticalPadding,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PanelItemSpacing),
    ) {
        if (state.isRightSide) {
            AnimatedAllAppsDrawer(state = state, actions = actions, appHelper = appHelper)
            SidebarRail(state = railState, actions = actions.railActions, appHelper = appHelper)
        } else {
            SidebarRail(state = railState, actions = actions.railActions, appHelper = appHelper)
            AnimatedAllAppsDrawer(state = state, actions = actions, appHelper = appHelper)
        }
    }
}

@Composable
private fun AnimatedAllAppsDrawer(
    state: QuickPanelScreenState,
    actions: QuickPanelScreenActions,
    appHelper: AppHelper,
) {
    AnimatedVisibility(
        visible = state.showAllAppsDrawer,
        enter = fadeIn(tween(DRAWER_FADE_IN_MS)) +
            scaleIn(
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 430f),
                initialScale = 0.90f
            ) +
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 430f)
            ) {
                if (state.isRightSide) it / 2 else -it / 2
            },
        exit = fadeOut(tween(DRAWER_FADE_OUT_MS)) +
            scaleOut(tween(DRAWER_FADE_OUT_MS), targetScale = 0.92f) +
            slideOutHorizontally(tween(DRAWER_SLIDE_OUT_MS)) {
                if (state.isRightSide) it / 2 else -it / 2
            },
    ) {
        AllAppsDrawerCard(
            appHelper = appHelper,
            refreshTrigger = state.refreshTrigger,
            actions = actions,
        )
    }
}

@Composable
internal fun LaunchModeOverrideCard(
    item: SettingInfo,
    appHelper: AppHelper,
    actions: QuickPanelScreenActions,
    modifier: Modifier = Modifier,
) {
    val bubbleSupported = remember(appHelper) { appHelper.isBubbleSupported() }
    val blurEnabled = rememberFreeformBlurEnabled()
    val cardShape = RoundedCornerShape(CardCornerRadius)
    AxBlurSurface(
        modifier = modifier
            .widthIn(min = CardMinWidth, max = CardMaxWidth)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = cardShape,
            )
            .pointerInput(Unit) { detectTapGestures { } },
        shape = cardShape,
        cornerRadius = CardCornerRadius,
        enabled = blurEnabled,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tintColor = com.android.axion.blur.AxBlurSurfaceDefaults.tintColor(),
    ) {
        Column(
            modifier = Modifier.padding(CardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = item.label.ifBlank { item.packageName },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            LaunchModeOptionButton(stringResource(R.string.settings_open_app_freeform)) {
                actions.onDismissLaunchModeMenu()
                actions.onLaunchFreeform(item)
            }
            LaunchModeOptionButton(stringResource(R.string.settings_open_app_fullscreen)) {
                actions.onDismissLaunchModeMenu()
                actions.onLaunchFullscreen(item)
            }
            if (bubbleSupported) {
                LaunchModeOptionButton(stringResource(R.string.settings_open_app_bubble)) {
                    actions.onDismissLaunchModeMenu()
                    actions.onLaunchBubble(item)
                }
            }
        }
    }
}

@Composable
private fun LaunchModeOptionButton(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        )
    }
}

internal fun computeFloatingDragCardRect(
    pointerX: Float,
    pointerY: Float,
    screenWidthPx: Int,
    screenHeightPx: Int,
    isRightSide: Boolean,
    density: Float,
): Rect {
    val distFromEdge = if (isRightSide) (screenWidthPx - pointerX) else pointerX
    val progress = ((distFromEdge - 36f * density) / (135f * density)).coerceIn(0f, 1f)
    val minSizePx = 68f * density
    val maxWidthPx = 188f * density
    val maxHeightPx = 288f * density
    val cardW = (minSizePx + (maxWidthPx - minSizePx) * progress).roundToInt()
    val cardH = (minSizePx + (maxHeightPx - minSizePx) * progress).roundToInt()
    val marginPx = (12f * density).roundToInt()
    val left = (pointerX - cardW / 2f).roundToInt()
        .coerceIn(marginPx, (screenWidthPx - cardW - marginPx).coerceAtLeast(marginPx))
    val top = (pointerY - cardH * 0.44f).roundToInt()
        .coerceIn(marginPx, (screenHeightPx - cardH - marginPx).coerceAtLeast(marginPx))
    return Rect(left, top, left + cardW, top + cardH)
}

@Composable
private fun FloatingWindowDragCard(
    dragState: SidebarDragLaunchState,
    isRightSide: Boolean,
    appHelper: AppHelper,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx().roundToInt() }.coerceAtLeast(1)
    val screenH = with(density) { config.screenHeightDp.dp.toPx().roundToInt() }.coerceAtLeast(1)
    val cardRect = computeFloatingDragCardRect(
        pointerX = dragState.pointerX,
        pointerY = dragState.pointerY,
        screenWidthPx = screenW,
        screenHeightPx = screenH,
        isRightSide = isRightSide,
        density = density.density,
    )
    val distFromEdge = if (isRightSide) (screenW - dragState.pointerX) else dragState.pointerX
    val progress = ((distFromEdge - with(density) { 36.dp.toPx() }) /
        with(density) { 135.dp.toPx() }).coerceIn(0f, 1f)
    val iconBitmap = remember(dragState.item.packageName, dragState.item.activityName) {
        FreeformUtils.loadAppBitmap(
            context,
            appHelper,
            dragState.item.packageName,
            128,
            dragState.item.activityName,
        )
    }
    val cornerDp = (18f + 6f * progress).dp
    val shape = RoundedCornerShape(cornerDp)
    val cardWidthDp = with(density) { cardRect.width().toDp() }
    val cardHeightDp = with(density) { cardRect.height().toDp() }
    val blurEnabled = rememberFreeformBlurEnabled()

    Box(modifier = Modifier.fillMaxSize()) {
        AxBlurSurface(
            modifier = Modifier
                .offset { IntOffset(cardRect.left, cardRect.top) }
                .size(width = cardWidthDp, height = cardHeightDp)
                .border(
                    width = 1.2.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.62f),
                    shape = shape,
                ),
            shape = shape,
            cornerRadius = cornerDp,
            enabled = blurEnabled,
            surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            tintColor = com.android.axion.blur.AxBlurSurfaceDefaults.tintColor(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                iconBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = dragState.item.label,
                        modifier = Modifier
                            .size((38f + 10f * progress).dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                if (progress > 0.28f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.freeform_floating_window),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = ((progress - 0.28f) / 0.72f).coerceIn(0f, 0.95f)
                        ),
                    )
                }
            }
        }
    }
}

internal fun Modifier.sidebarAppDragGesture(
    enabled: Boolean,
    allowImmediateHorizontalPull: Boolean,
    onClick: () -> Unit,
    onLongPressMenu: () -> Unit,
    onDragStart: (Float, Float) -> Unit,
    onDragMove: (Float, Float) -> Unit,
    onDragEnd: (Float, Float) -> Unit,
    onDragCancel: () -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val viewConfig = LocalViewConfiguration.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    var coordsRef by remember { mutableStateOf<LayoutCoordinates?>(null) }

    this
        .onGloballyPositioned { coordsRef = it }
        .pointerInput(allowImmediateHorizontalPull) {
            val slop = viewConfig.touchSlop
            val longPressMs = viewConfig.longPressTimeoutMillis
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downTime = System.currentTimeMillis()
                val startLocal = down.position
                fun toRoot(local: Offset): Offset =
                    coordsRef?.localToRoot(local) ?: local

                var isDragLaunching = false
                var longPressFired = false
                var cancelledToScroll = false
                var lastRoot = toRoot(startLocal)

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val curLocal = change.position
                    val curRoot = toRoot(curLocal)
                    lastRoot = curRoot
                    if (!change.pressed) {
                        if (isDragLaunching) {
                            change.consume()
                            currentOnDragEnd(curRoot.x, curRoot.y)
                        } else if (!longPressFired && !cancelledToScroll && !change.isConsumed) {
                            change.consume()
                            currentOnClick()
                        }
                        break
                    }
                    val dx = curLocal.x - startLocal.x
                    val dy = curLocal.y - startLocal.y
                    val dist = hypot(dx, dy)
                    val elapsed = System.currentTimeMillis() - downTime

                    if (isDragLaunching) {
                        change.consume()
                        currentOnDragMove(curRoot.x, curRoot.y)
                        continue
                    }

                    if (!cancelledToScroll) {
                        if (allowImmediateHorizontalPull &&
                            abs(dx) > slop * 1.15f &&
                            abs(dx) > abs(dy) * 0.9f
                        ) {
                            isDragLaunching = true
                            change.consume()
                            currentOnDragStart(curRoot.x, curRoot.y)
                            continue
                        }
                        if (!longPressFired && dist > slop) {
                            cancelledToScroll = true
                            continue
                        }
                        if (!longPressFired && elapsed >= longPressMs) {
                            longPressFired = true
                            currentOnLongPressMenu()
                        }
                        if (longPressFired && dist > slop * 1.1f) {
                            isDragLaunching = true
                            change.consume()
                            currentOnDragStart(curRoot.x, curRoot.y)
                        }
                    }
                }
                if (isDragLaunching && lastRoot == Offset.Zero) {
                    currentOnDragCancel()
                }
            }
        }
}
