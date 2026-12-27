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

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlin.math.hypot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.android.axion.freeform.R
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_CORNER_RADIUS_DP
import com.android.axion.freeform.freeform.domain.FreeformConstants.DESKTOP_TITLE_BAR_HEIGHT_DP
@OptIn(ExperimentalComposeUiApi::class)
private val desktopDecorTitleBarHeight = DESKTOP_TITLE_BAR_HEIGHT_DP.dp
private val desktopDecorMenuStartMargin = 8.dp
private val desktopDecorMenuContentStartPadding = 4.dp
private val desktopDecorMenuContentEndPadding = 6.dp
private val desktopDecorAppIconSize = 20.dp
private val desktopDecorAppNameStartMargin = 6.dp
private val desktopDecorChevronStartMargin = 6.dp
private val desktopDecorChevronEndMargin = 6.dp
private val desktopDecorChevronSize = 14.dp
private val minTouchTargetSize = 48.dp
private val desktopDecorControlWidth = minTouchTargetSize
private val desktopDecorControlIconSize = 18.dp
private val desktopDecorControlEndMargin = 4.dp
private val desktopDecorRequiredDragWidth = 40.dp
private val desktopDecorCompactDragWidth = 8.dp
private val desktopDecorMaxAppNameWidth = 130.dp
private val desktopDecorMinAppNameWidth = 48.dp
private const val CONCISE_PILL_FILL_ALPHA_LIGHT = 0.60f
private const val CONCISE_PILL_FILL_ALPHA_DARK = 0.70f
private const val CONCISE_PILL_BORDER_ALPHA = 0.40f

private val CaptionMinimizeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CaptionMinimize",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 18f,
        viewportHeight = 18f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd
        ) {
            moveTo(14.8505f, 8.03418f)
            horizontalLineTo(3.10645f)
            verticalLineTo(9.41584f)
            horizontalLineTo(14.8505f)
            close()
        }
    }.build()
}

private val CaptionMaximizeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CaptionMaximize",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 18f,
        viewportHeight = 18f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.4816f, 3.19824f)
            curveTo(13.8631f, 3.19824f, 14.1724f, 3.50754f, 14.1724f, 3.88907f)
            verticalLineTo(9.4157f)
            horizontalLineTo(12.7907f)
            verticalLineTo(5.55673f)
            lineTo(5.47763f, 12.8698f)
            horizontalLineTo(9.33659f)
            verticalLineTo(14.2515f)
            horizontalLineTo(3.80997f)
            curveTo(3.42843f, 14.2515f, 3.11914f, 13.9422f, 3.11914f, 13.5607f)
            verticalLineTo(8.03404f)
            horizontalLineTo(4.5008f)
            verticalLineTo(11.8916f)
            lineTo(11.8125f, 4.5799f)
            horizontalLineTo(7.95494f)
            verticalLineTo(3.19824f)
            horizontalLineTo(13.4816f)
            close()
        }
    }.build()
}

private val CaptionCloseIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CaptionClose",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 18f,
        viewportHeight = 18f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.3782f, 3.35156f)
            lineTo(14.3552f, 4.32854f)
            lineTo(9.9585f, 8.72482f)
            lineTo(14.3552f, 13.1213f)
            lineTo(13.3782f, 14.0983f)
            lineTo(8.98167f, 9.70166f)
            lineTo(4.58538f, 14.0983f)
            lineTo(3.6084f, 13.1213f)
            lineTo(8.00483f, 8.72482f)
            lineTo(3.6084f, 4.32854f)
            lineTo(4.58538f, 3.35156f)
            lineTo(8.98167f, 7.74799f)
            lineTo(13.3782f, 3.35156f)
            close()
        }
    }.build()
}

private val MenuMinimizeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MenuMinimize",
        defaultWidth = 28.dp,
        defaultHeight = 28.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(17.5228f, 2f, 22f, 6.47715f, 22f, 12f)
            curveTo(22f, 17.5228f, 17.5228f, 22f, 12f, 22f)
            curveTo(6.47715f, 22f, 2f, 17.5228f, 2f, 12f)
            curveTo(2f, 6.47715f, 6.47715f, 2f, 12f, 2f)
            close()
            moveTo(12f, 4f)
            curveTo(7.58172f, 4f, 4f, 7.58172f, 4f, 12f)
            curveTo(4f, 16.4183f, 7.58172f, 20f, 12f, 20f)
            curveTo(16.4183f, 20f, 20f, 16.4183f, 20f, 12f)
            curveTo(20f, 7.58172f, 16.4183f, 4f, 12f, 4f)
            close()
            moveTo(17f, 11f)
            horizontalLineTo(7f)
            verticalLineTo(13f)
            horizontalLineTo(17f)
            verticalLineTo(11f)
            close()
        }
    }.build()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopTitleBar(
    onClose: () -> Unit,
    onBack: (() -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onMaximizeFullscreen: (() -> Unit)? = null,
    onDrag: (Float, Float) -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    isContentLight: Boolean,
    sampledTopColor: Color? = null,
    pillAlpha: Float = 1f,
    onPillInteracted: () -> Unit = {},
    isMenuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    conciseCaption: Boolean = true,
    isMiniWindow: Boolean = false,
    isDesktopMode: Boolean = false,
    onMiniWindowTap: (() -> Unit)? = null,
    showWindowMenu: Boolean = true,
    appIcon: Bitmap? = null,
    appName: String = "",
    onDropdownOffsetChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = rememberLuminanceColors(isContentLight, sampledTopColor)
    if (!isDesktopMode && (conciseCaption || isMiniWindow)) {
        val conciseDragModifier = rememberHeaderDragModifier(
            onDragStart = onDragStart,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            onDown = onPillInteracted,
            onTap = {
                if (isMiniWindow && onMiniWindowTap != null) {
                    onMiniWindowTap.invoke()
                } else {
                    onMenuExpandedChange(!isMenuExpanded)
                }
            },
            tapDescription = stringResource(conciseHandleLabelRes(isMiniWindow))
        )
        ConciseCaptionBar(
            isContentLight = isContentLight,
            isMiniWindow = isMiniWindow,
            pillAlpha = pillAlpha,
            dragModifier = conciseDragModifier,
            onDropdownOffsetChanged = onDropdownOffsetChanged,
            modifier = modifier
        )
        return
    }

    val topRadius = if (isDesktopMode) 12.dp else DESKTOP_CORNER_RADIUS_DP.dp
    val barHeight = if (isDesktopMode) desktopDecorTitleBarHeight else minTouchTargetSize
    val headerDragModifier = rememberHeaderDragModifier(
        onDragStart = onDragStart,
        onDrag = onDrag,
        onDragEnd = onDragEnd,
        onTap = if (!isDesktopMode) {
            { onMenuExpandedChange(!isMenuExpanded) }
        } else {
            null
        },
        tapDescription = if (!isDesktopMode) {
            stringResource(R.string.freeform_window_menu)
        } else {
            null
        }
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
            color = colors.backgroundColor,
            shape = RoundedCornerShape(topStart = topRadius, topEnd = topRadius)
        ) {
            if (!isDesktopMode) {
                FreeformCaptionRow(
                    colors = colors,
                    headerDragModifier = headerDragModifier,
                    onMinimize = onMinimize,
                    onMaximizeFullscreen = onMaximizeFullscreen,
                    onClose = onClose,
                    onDropdownOffsetChanged = onDropdownOffsetChanged
                )
            } else {
                DesktopDecorRow(
                    headerWidth = maxWidth,
                    colors = colors,
                    headerDragModifier = headerDragModifier,
                    onBack = onBack,
                    onMinimize = onMinimize,
                    onMaximizeFullscreen = onMaximizeFullscreen,
                    onClose = onClose,
                    showWindowMenu = showWindowMenu,
                    isMenuExpanded = isMenuExpanded,
                    onMenuExpandedChange = onMenuExpandedChange,
                    appIcon = appIcon,
                    appName = appName,
                    onDropdownOffsetChanged = onDropdownOffsetChanged
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun rememberHeaderDragModifier(
    onDragStart: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onDown: (() -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    tapDescription: String? = null
): Modifier {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDown by rememberUpdatedState(onDown)
    val currentOnTap by rememberUpdatedState(onTap)
    var startRawX by remember { mutableFloatStateOf(0f) }
    var startRawY by remember { mutableFloatStateOf(0f) }
    var lastRawX by remember { mutableFloatStateOf(0f) }
    var lastRawY by remember { mutableFloatStateOf(0f) }
    var isDraggingHeader by remember { mutableStateOf(false) }

    val baseModifier = if (tapDescription != null && onTap != null) {
        Modifier.windowHandleSemantics(tapDescription) {
            currentOnDown?.invoke()
            currentOnTap?.invoke()
        }
    } else {
        Modifier
    }
    return baseModifier.pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                currentOnDown?.invoke()
                startRawX = event.rawX
                startRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                isDraggingHeader = false
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val rawX = event.rawX
                val rawY = event.rawY
                if (!isDraggingHeader && hypot(rawX - startRawX, rawY - startRawY) > touchSlop) {
                    isDraggingHeader = true
                    currentOnDragStart()
                }
                if (isDraggingHeader) {
                    val dx = rawX - lastRawX
                    val dy = rawY - lastRawY
                    lastRawX = rawX
                    lastRawY = rawY
                    if (dx != 0f || dy != 0f) {
                        currentOnDrag(dx, dy)
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (isDraggingHeader) {
                    isDraggingHeader = false
                    currentOnDragEnd()
                } else {
                    currentOnTap?.invoke()
                }
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (isDraggingHeader) {
                    isDraggingHeader = false
                    currentOnDragEnd()
                }
                true
            }
            else -> false
        }
    }
}

@Composable
private fun ConciseCaptionBar(
    isContentLight: Boolean,
    isMiniWindow: Boolean,
    pillAlpha: Float,
    dragModifier: Modifier,
    onDropdownOffsetChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(100)
    val (pillFillColor, pillBorderColor) = rememberPillOverlayColors(
        isContentLight = isContentLight,
        lightFillAlpha = CONCISE_PILL_FILL_ALPHA_LIGHT,
        darkFillAlpha = CONCISE_PILL_FILL_ALPHA_DARK,
        borderAlpha = CONCISE_PILL_BORDER_ALPHA
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(minTouchTargetSize)
            .onGloballyPositioned { coordinates ->
                val centerOffset = (coordinates.size.width / 2f) - 110f
                onDropdownOffsetChanged(centerOffset.coerceAtLeast(0f))
            },
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .then(dragModifier)
                .width(if (isMiniWindow) 76.dp else 112.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(if (isMiniWindow) 28.dp else 42.dp)
                    .height(4.dp)
                    .graphicsLayer { alpha = pillAlpha }
                    .clip(pillShape)
                    .background(pillFillColor)
                    .border(width = 0.5.dp, color = pillBorderColor, shape = pillShape)
            )
        }
    }
}

@Composable
private fun FreeformCaptionRow(
    colors: LuminanceColorProvider,
    headerDragModifier: Modifier,
    onMinimize: (() -> Unit)?,
    onMaximizeFullscreen: (() -> Unit)?,
    onClose: () -> Unit,
    onDropdownOffsetChanged: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onMinimize?.let {
            CaptionCircleButton(
                onClick = it,
                icon = CaptionMinimizeIcon,
                contentDescription = stringResource(R.string.freeform_window_minimize),
                iconTint = colors.pillColor,
                containerColor = colors.buttonContainerColor
            )
        }
        onMaximizeFullscreen?.let {
            CaptionCircleButton(
                onClick = it,
                icon = CaptionMaximizeIcon,
                contentDescription = stringResource(R.string.freeform_window_fullscreen),
                iconTint = colors.pillColor,
                containerColor = colors.buttonContainerColor
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .then(headerDragModifier)
                .fillMaxHeight()
                .onGloballyPositioned { coordinates ->
                    onDropdownOffsetChanged(coordinates.positionInWindow().x)
                },
            contentAlignment = Alignment.Center
        ) {
            WindowDragHandle(
                color = colors.pillColor,
                width = 42.dp,
                height = 4.dp
            )
        }
        CaptionCircleButton(
            onClick = onClose,
            icon = CaptionCloseIcon,
            contentDescription = stringResource(R.string.freeform_window_close),
            iconTint = colors.pillColor,
            containerColor = colors.buttonContainerColor
        )
    }
}

@Composable
private fun DesktopDecorRow(
    headerWidth: Dp,
    colors: LuminanceColorProvider,
    headerDragModifier: Modifier,
    onBack: (() -> Unit)?,
    onMinimize: (() -> Unit)?,
    onMaximizeFullscreen: (() -> Unit)?,
    onClose: () -> Unit,
    showWindowMenu: Boolean,
    isMenuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    appIcon: Bitmap?,
    appName: String,
    onDropdownOffsetChanged: (Float) -> Unit
) {
    val menuInteractionSource = remember { MutableInteractionSource() }
    val rightControlCount = 1 + listOfNotNull(onMinimize, onMaximizeFullscreen).size
    val layout = calculateDesktopDecorLayout(
        headerWidth = headerWidth,
        hasBackButton = onBack != null,
        hasAppIcon = appIcon != null,
        hasAppName = appName.isNotBlank(),
        showWindowMenu = showWindowMenu,
        rightControlCount = rightControlCount
    )
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onBack?.let {
            DesktopTitleBarButton(
                onClick = it,
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.freeform_window_back),
                contentColor = colors.pillColor,
                modifier = Modifier.padding(end = desktopDecorControlEndMargin)
            )
        }
        WindowTitleMenu(
            appIcon = appIcon,
            appName = appName,
            showAppName = layout.showAppName,
            showWindowMenu = showWindowMenu,
            isMenuExpanded = isMenuExpanded,
            colors = colors,
            menuInteractionSource = menuInteractionSource,
            onMenuExpandedChange = onMenuExpandedChange,
            onDropdownOffsetChanged = onDropdownOffsetChanged,
            appNameMaxWidth = layout.appNameMaxWidth
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .widthIn(min = layout.dragWidth)
                .then(headerDragModifier)
        )
        onMinimize?.let {
            DesktopTitleBarButton(
                onClick = it,
                icon = Icons.Rounded.Remove,
                contentDescription = stringResource(R.string.freeform_window_minimize),
                contentColor = colors.pillColor,
                modifier = Modifier.padding(end = desktopDecorControlEndMargin)
            )
        }
        onMaximizeFullscreen?.let {
            DesktopTitleBarButton(
                onClick = it,
                icon = Icons.Rounded.OpenInFull,
                contentDescription = stringResource(R.string.freeform_window_fullscreen),
                contentColor = colors.pillColor,
                modifier = Modifier.padding(end = desktopDecorControlEndMargin)
            )
        }
        DesktopTitleBarButton(
            onClick = onClose,
            icon = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.freeform_window_close),
            contentColor = colors.pillColor,
            modifier = Modifier.padding(end = desktopDecorControlEndMargin)
        )
    }
}

@Composable
private fun CaptionCircleButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    iconTint: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minTouchTarget()
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun WindowTitleMenu(
    appIcon: Bitmap?,
    appName: String,
    showAppName: Boolean,
    showWindowMenu: Boolean,
    isMenuExpanded: Boolean,
    colors: LuminanceColorProvider,
    menuInteractionSource: MutableInteractionSource,
    onMenuExpandedChange: (Boolean) -> Unit,
    onDropdownOffsetChanged: (Float) -> Unit,
    appNameMaxWidth: Dp
) {
    if (appIcon == null && appName.isBlank() && !showWindowMenu) {
        return
    }

    Box(modifier = Modifier.padding(start = desktopDecorMenuStartMargin)) {
        Surface(
            modifier = Modifier
                .then(if (showWindowMenu) Modifier.minTouchTarget() else Modifier)
                .height(desktopDecorTitleBarHeight)
                .onGloballyPositioned { coordinates ->
                    onDropdownOffsetChanged(coordinates.positionInWindow().x)
                }
                .then(
                    if (showWindowMenu) {
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = menuInteractionSource,
                                indication = null,
                                role = Role.Button
                            ) {
                                onMenuExpandedChange(!isMenuExpanded)
                            }
                    } else {
                        Modifier
                    }
                ),
            color = Color.Transparent,
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(
                    start = desktopDecorMenuContentStartPadding,
                    end = desktopDecorMenuContentEndPadding
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                appIcon?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(desktopDecorAppIconSize)
                    )
                }
                if (showAppName) {
                    if (appIcon != null) {
                        Spacer(Modifier.width(desktopDecorAppNameStartMargin))
                    }
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.pillColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = appNameMaxWidth)
                    )
                }
                if (showWindowMenu) {
                    if (appIcon != null || showAppName) {
                        Spacer(Modifier.width(desktopDecorChevronStartMargin))
                    }
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(R.string.freeform_window_menu),
                        modifier = Modifier
                            .size(desktopDecorChevronSize)
                            .graphicsLayer(rotationZ = if (isMenuExpanded) 180f else 0f),
                        tint = colors.pillColor
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopTitleBarButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minTouchTarget()
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(desktopDecorControlIconSize)
        )
    }
}

private data class DesktopDecorLayout(
    val showAppName: Boolean,
    val appNameMaxWidth: Dp,
    val dragWidth: Dp
)

private fun calculateDesktopDecorLayout(
    headerWidth: Dp,
    hasBackButton: Boolean,
    hasAppIcon: Boolean,
    hasAppName: Boolean,
    showWindowMenu: Boolean,
    rightControlCount: Int
): DesktopDecorLayout {
    val leftControlsWidth = if (hasBackButton) {
        desktopDecorControlWidth + desktopDecorControlEndMargin
    } else {
        0.dp
    }
    val rightControlsWidth =
        (desktopDecorControlWidth + desktopDecorControlEndMargin) * rightControlCount.toFloat()
    val compactChipWidth = calculateAppChipFixedWidth(
        hasAppIcon = hasAppIcon,
        showAppName = false,
        showWindowMenu = showWindowMenu
    )
    val spaciousDragAvailable =
        headerWidth - leftControlsWidth - rightControlsWidth - compactChipWidth
    val dragWidth = if (spaciousDragAvailable >= desktopDecorRequiredDragWidth) {
        desktopDecorRequiredDragWidth
    } else {
        desktopDecorCompactDragWidth
    }
    val expandedChipWidth = calculateAppChipFixedWidth(
        hasAppIcon = hasAppIcon,
        showAppName = hasAppName,
        showWindowMenu = showWindowMenu
    )
    val appNameMaxWidth =
        (headerWidth - leftControlsWidth - rightControlsWidth - dragWidth - expandedChipWidth)
            .coerceIn(0.dp, desktopDecorMaxAppNameWidth)
    val showAppName = hasAppName && appNameMaxWidth >= desktopDecorMinAppNameWidth
    return DesktopDecorLayout(
        showAppName = showAppName,
        appNameMaxWidth = if (showAppName) appNameMaxWidth else 0.dp,
        dragWidth = dragWidth
    )
}

private fun calculateAppChipFixedWidth(
    hasAppIcon: Boolean,
    showAppName: Boolean,
    showWindowMenu: Boolean
): Dp {
    var contentWidth = desktopDecorMenuContentStartPadding
    if (hasAppIcon) {
        contentWidth += desktopDecorAppIconSize
    }
    if (showAppName && hasAppIcon) {
        contentWidth += desktopDecorAppNameStartMargin
    }
    if (showWindowMenu) {
        if (hasAppIcon || showAppName) {
            contentWidth += desktopDecorChevronStartMargin
        }
        contentWidth += desktopDecorChevronSize + desktopDecorChevronEndMargin
        contentWidth = maxOf(contentWidth, minTouchTargetSize)
    } else {
        contentWidth += desktopDecorMenuContentEndPadding
    }
    return desktopDecorMenuStartMargin + contentWidth
}

@Composable
fun DesktopMenuDropdown(
    onResizeToFullscreen: () -> Unit,
    onResizeToHalfLeft: () -> Unit,
    onResizeToHalfRight: () -> Unit,
    onMaximizeFullscreen: () -> Unit,
    onMinimize: (() -> Unit)? = null,
    onEnterMiniWindow: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isContentLight: Boolean,
    showDesktopResizeOptions: Boolean = true,
    menuWidth: Dp = 210.dp,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val menuBgColor = colorScheme.surfaceContainerHigh
    val menuIconColor = colorScheme.onSurfaceVariant
    val menuTextColor = colorScheme.onSurface

    val menuItems = if (showDesktopResizeOptions) {
        listOf(
            DesktopMenuItemData(
                stringResource(R.string.freeform_window_fill_screen),
                Icons.Rounded.Fullscreen,
                onResizeToFullscreen
            ),
            DesktopMenuItemData(
                stringResource(R.string.freeform_window_left_half),
                Icons.Rounded.VerticalSplit,
                onResizeToHalfLeft
            ),
            DesktopMenuItemData(
                stringResource(R.string.freeform_window_right_half),
                Icons.Rounded.VerticalSplit,
                onResizeToHalfRight,
                mirrored = true
            ),
            DesktopMenuItemData(
                stringResource(R.string.freeform_window_open_fullscreen),
                CaptionMaximizeIcon,
                onMaximizeFullscreen
            )
        )
    } else {
        buildList {
            add(
                DesktopMenuItemData(
                    stringResource(R.string.freeform_window_fullscreen),
                    CaptionMaximizeIcon,
                    onMaximizeFullscreen
                )
            )
            onMinimize?.let {
                add(
                    DesktopMenuItemData(
                        stringResource(R.string.freeform_window_minimize),
                        MenuMinimizeIcon,
                        it
                    )
                )
            }
            onEnterMiniWindow?.let {
                add(
                    DesktopMenuItemData(
                        stringResource(R.string.freeform_window_mini),
                        Icons.Rounded.PictureInPictureAlt,
                        it
                    )
                )
            }
            onClose?.let {
                add(
                    DesktopMenuItemData(
                        stringResource(R.string.freeform_window_close),
                        CaptionCloseIcon,
                        it
                    )
                )
            }
        }
    }

    Surface(
        modifier = modifier
            .width(menuWidth)
            .padding(4.dp),
        shape = RoundedCornerShape(24.dp),
        color = menuBgColor,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp)
        ) {
            menuItems.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = minTouchTargetSize)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button, onClick = item.onClick)
                        .padding(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = menuIconColor,
                        modifier = Modifier
                            .size(22.dp)
                            .then(if (item.mirrored) Modifier.mirrorHorizontally() else Modifier)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = menuTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class DesktopMenuItemData(
    val text: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val mirrored: Boolean = false
)

private fun Modifier.mirrorHorizontally(): Modifier {
    return this.then(
        Modifier.graphicsLayer(scaleX = -1f)
    )
}

private fun Modifier.windowHandleSemantics(
    description: String,
    onActivate: () -> Unit
): Modifier =
    minTouchTarget().semantics {
        contentDescription = description
        role = Role.Button
        onClick(label = description) {
            onActivate()
            true
        }
    }

private fun conciseHandleLabelRes(isMiniWindow: Boolean): Int =
    if (isMiniWindow) R.string.freeform_window_mini else R.string.freeform_window_menu

private fun Modifier.minTouchTarget(): Modifier =
    minimumInteractiveComponentSize()
        .sizeIn(minWidth = minTouchTargetSize, minHeight = minTouchTargetSize)
