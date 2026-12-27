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

import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.axion.freeform.R

private const val RESIZE_BORDER_FADE_IN_MS = 150
private const val RESIZE_BORDER_FADE_OUT_MS = 300
private const val RESIZE_HINT_SURFACE_ALPHA = 0.86f
private const val DROP_HOVER_FADE_IN_MS = 120
private const val DROP_HOVER_FADE_OUT_MS = 180
private const val DROP_HOVER_BG_ALPHA = 0.14f
private const val DROP_HOVER_BADGE_ALPHA = 0.94f
private const val MENU_FADE_DURATION_MS = 150
private const val MENU_EXPAND_DURATION_MS = 200
private val HINT_BADGE_CORNER_RADIUS = 16.dp
private val RESIZE_HINT_HORIZONTAL_PADDING = 12.dp
private val RESIZE_HINT_VERTICAL_PADDING = 6.dp
private val DROP_HOVER_BORDER_WIDTH = 2.5.dp
private val DROP_HOVER_ELEVATION = 6.dp
private val DROP_HOVER_HORIZONTAL_PADDING = 14.dp
private val DROP_HOVER_VERTICAL_PADDING = 8.dp

data class FreeformResizeBorderState(
    val visible: Boolean,
    val sidePadding: Dp,
    val borderWidth: Dp,
    val cornerRadius: Dp,
    val borderColor: Color,
    val hintText: String?
)

data class FreeformWindowMenuState(
    val expanded: Boolean,
    val isDesktopMode: Boolean,
    val isContentLight: Boolean,
    val conciseCaption: Boolean,
    val dropdownStart: Dp,
    val titleBarHeight: Dp,
    val menuWidth: Dp
)

data class FreeformWindowMenuActions(
    val onDismiss: () -> Unit,
    val onResizeToFullscreen: () -> Unit,
    val onResizeToHalfLeft: () -> Unit,
    val onResizeToHalfRight: () -> Unit,
    val onMaximizeFullscreen: () -> Unit,
    val onMinimize: (() -> Unit)?,
    val onEnterMiniWindow: (() -> Unit)?,
    val onClose: (() -> Unit)?
)

@Composable
fun FreeformResizeBorderOverlay(state: FreeformResizeBorderState) {
    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn(animationSpec = tween(RESIZE_BORDER_FADE_IN_MS)),
        exit = fadeOut(animationSpec = tween(RESIZE_BORDER_FADE_OUT_MS))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = state.sidePadding, end = state.sidePadding)
                .border(
                    width = state.borderWidth,
                    color = state.borderColor,
                    shape = RoundedCornerShape(state.cornerRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            state.hintText?.let { hintText ->
                Surface(
                    shape = RoundedCornerShape(HINT_BADGE_CORNER_RADIUS),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(
                        alpha = RESIZE_HINT_SURFACE_ALPHA
                    ),
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(
                            horizontal = RESIZE_HINT_HORIZONTAL_PADDING,
                            vertical = RESIZE_HINT_VERTICAL_PADDING
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun FreeformDropTargetOverlay(
    visible: Boolean,
    cornerRadius: Dp
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(DROP_HOVER_FADE_IN_MS)),
        exit = fadeOut(animationSpec = tween(DROP_HOVER_FADE_OUT_MS))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = DROP_HOVER_BG_ALPHA),
                    shape = RoundedCornerShape(cornerRadius)
                )
                .border(
                    width = DROP_HOVER_BORDER_WIDTH,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(cornerRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(HINT_BADGE_CORNER_RADIUS),
                color = MaterialTheme.colorScheme.primaryContainer.copy(
                    alpha = DROP_HOVER_BADGE_ALPHA
                ),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = DROP_HOVER_ELEVATION
            ) {
                Text(
                    text = stringResource(R.string.freeform_drop_to_share),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(
                        horizontal = DROP_HOVER_HORIZONTAL_PADDING,
                        vertical = DROP_HOVER_VERTICAL_PADDING
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BoxScope.FreeformWindowMenuOverlay(
    state: FreeformWindowMenuState,
    actions: FreeformWindowMenuActions
) {
    if (state.expanded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInteropFilter { event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        actions.onDismiss()
                    }
                    true
                }
        )
    }
    AnimatedVisibility(
        visible = state.expanded,
        enter = fadeIn(animationSpec = tween(MENU_FADE_DURATION_MS)) + expandVertically(
            animationSpec = tween(MENU_EXPAND_DURATION_MS),
            expandFrom = Alignment.Top
        ),
        exit = fadeOut(animationSpec = tween(MENU_FADE_DURATION_MS)) + shrinkVertically(
            animationSpec = tween(MENU_EXPAND_DURATION_MS),
            shrinkTowards = Alignment.Top
        ),
        modifier = if (state.isDesktopMode) {
            Modifier
                .align(Alignment.TopStart)
                .padding(start = state.dropdownStart, top = state.titleBarHeight)
        } else {
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = state.titleBarHeight)
        }
    ) {
        DesktopMenuDropdown(
            onResizeToFullscreen = actions.onResizeToFullscreen,
            onResizeToHalfLeft = actions.onResizeToHalfLeft,
            onResizeToHalfRight = actions.onResizeToHalfRight,
            onMaximizeFullscreen = actions.onMaximizeFullscreen,
            onMinimize = actions.onMinimize,
            onEnterMiniWindow = actions.onEnterMiniWindow,
            onClose = actions.onClose,
            isContentLight = state.isContentLight,
            showDesktopResizeOptions = state.isDesktopMode,
            menuWidth = state.menuWidth
        )
    }
}
