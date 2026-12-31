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

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.axion.blur.AxBlurSurface
import com.android.axion.freeform.util.rememberFreeformBlurEnabled
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.R
import com.android.axion.freeform.util.FreeformUtils
import com.android.axion.freeform.util.SettingInfo

private const val RAIL_MAX_HEIGHT_FRACTION = 0.82f
private const val RAIL_SURFACE_ALPHA = 0.96f
private const val HOVER_DROP_BG_ALPHA = 0.55f
private const val APP_BITMAP_SIZE_PX = 112
private const val RECENTS_DIVIDER_KEY = "recents_divider"
private const val RECENT_KEY_PREFIX = "recent_"
private const val CONTACT_FALLBACK_INITIAL = "#"

private val RailWidth = 68.dp
private val RailMinMaxHeight = 220.dp
private val RailMaxMaxHeight = 540.dp
private val RailCornerRadius = 28.dp
private val RailVerticalPadding = 12.dp
private val RailHorizontalPadding = 6.dp
private val RailItemSpacing = 10.dp
private val RailDividerWidth = 34.dp
private val RailDividerThickness = 1.dp
private val RecentsDividerPadding = 4.dp
private val FooterDividerTop = 8.dp
private val FooterDividerBottom = 6.dp
private val AllAppsButtonSize = 44.dp
private val CustomizeButtonSize = 40.dp
private val CustomizeIconSize = 20.dp
private val ShortcutSlotSize = 48.dp
private val ShortcutCornerRadius = 14.dp
private val HoverDropBorderWidth = 2.dp
private val ShortcutContentSize = 42.dp
private val ShortcutAppCornerRadius = 12.dp
private val ShortcutFallbackIconSize = 32.dp
private val ShortcutToolIconSize = 22.dp

internal data class SidebarRailState(
    val shortcuts: List<SettingInfo>,
    val recentApps: List<SettingInfo>,
    val hoveredDropPackage: String?,
    val showAllAppsDrawer: Boolean,
)

internal data class SidebarRailActions(
    val onShortcutClick: (SettingInfo) -> Unit,
    val onShortcutLongClick: (SettingInfo) -> Unit,
    val onDragLaunchStart: (SettingInfo, Float, Float) -> Unit = { _, _, _ -> },
    val onDragLaunchMove: (Float, Float) -> Unit = { _, _ -> },
    val onDragLaunchEnd: (Float, Float) -> Unit = { _, _ -> },
    val onDragLaunchCancel: () -> Unit = {},
    val onAppBoundsChanged: (String, ComposeRect) -> Unit,
    val onToggleAllAppsDrawer: () -> Unit,
    val onOpenCustomize: () -> Unit,
)

private data class ShortcutIconEnv(
    val context: Context,
    val appHelper: AppHelper,
    val appVersion: Int,
)

@Composable
internal fun SidebarRail(
    state: SidebarRailState,
    actions: SidebarRailActions,
    appHelper: AppHelper,
    modifier: Modifier = Modifier,
) {
    val maxRailHeight = (LocalConfiguration.current.screenHeightDp * RAIL_MAX_HEIGHT_FRACTION)
        .dp.coerceIn(RailMinMaxHeight, RailMaxMaxHeight)
    val blurEnabled = rememberFreeformBlurEnabled()
    val railShape = RoundedCornerShape(RailCornerRadius)
    AxBlurSurface(
        modifier = modifier
            .width(RailWidth)
            .wrapContentHeight()
            .heightIn(max = maxRailHeight)
            .animateContentSize()
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = railShape,
            )
            .pointerInput(Unit) { detectTapGestures { } },
        shape = railShape,
        cornerRadius = RailCornerRadius,
        enabled = blurEnabled,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tintColor = com.android.axion.blur.AxBlurSurfaceDefaults.tintColor(),
    ) {
        val hasRailShortcuts = state.shortcuts.isNotEmpty() || state.recentApps.isNotEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = RailVerticalPadding, horizontal = RailHorizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasRailShortcuts) {
                SidebarShortcutsList(
                    state = state,
                    actions = actions,
                    appHelper = appHelper,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            SidebarRailFooter(
                showTopDivider = hasRailShortcuts,
                showAllAppsDrawer = state.showAllAppsDrawer,
                onToggleAllAppsDrawer = actions.onToggleAllAppsDrawer,
                onOpenCustomize = actions.onOpenCustomize,
            )
        }
    }
}

@Composable
private fun SidebarShortcutsList(
    state: SidebarRailState,
    actions: SidebarRailActions,
    appHelper: AppHelper,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appVersion by appHelper.version.collectAsStateWithLifecycle()
    val iconEnv = ShortcutIconEnv(context = context, appHelper = appHelper, appVersion = appVersion)
    LazyColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RailItemSpacing),
    ) {
        items(state.shortcuts, key = { it.uniqueKey() }) { item ->
            ShortcutRailItem(
                item = item,
                isHovered = item.type == SettingInfo.TYPE_APP &&
                    state.hoveredDropPackage == item.packageName,
                actions = actions,
                iconEnv = iconEnv,
            )
        }
        if (state.recentApps.isNotEmpty()) {
            if (state.shortcuts.isNotEmpty()) {
                item(key = RECENTS_DIVIDER_KEY) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = RecentsDividerPadding)
                            .width(RailDividerWidth),
                        thickness = RailDividerThickness,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
            items(state.recentApps, key = { "$RECENT_KEY_PREFIX${it.packageName}" }) { recent ->
                ShortcutRailItem(
                    item = recent,
                    isHovered = recent.type == SettingInfo.TYPE_APP &&
                        state.hoveredDropPackage == recent.packageName,
                    actions = actions,
                    iconEnv = iconEnv,
                )
            }
        }
    }
}

@Composable
private fun SidebarRailFooter(
    showTopDivider: Boolean,
    showAllAppsDrawer: Boolean,
    onToggleAllAppsDrawer: () -> Unit,
    onOpenCustomize: () -> Unit,
) {
    if (showTopDivider) {
        HorizontalDivider(
            modifier = Modifier
                .padding(top = FooterDividerTop, bottom = FooterDividerBottom)
                .width(RailDividerWidth),
            thickness = RailDividerThickness,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
    val allAppsShape = if (showAllAppsDrawer) RoundedCornerShape(14.dp) else CircleShape
    Surface(
        onClick = onToggleAllAppsDrawer,
        modifier = Modifier.size(AllAppsButtonSize),
        shape = allAppsShape,
        color = if (showAllAppsDrawer) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Apps,
                contentDescription = stringResource(R.string.tool_all_apps),
                tint = if (showAllAppsDrawer) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    IconButton(onClick = onOpenCustomize, modifier = Modifier.size(CustomizeButtonSize)) {
        Icon(
            imageVector = Icons.Outlined.Tune,
            contentDescription = stringResource(R.string.sidebar_customize_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(CustomizeIconSize),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutRailItem(
    item: SettingInfo,
    isHovered: Boolean,
    actions: SidebarRailActions,
    iconEnv: ShortcutIconEnv,
    modifier: Modifier = Modifier,
) {
    val hoverScale by animateFloatAsState(
        targetValue = if (isHovered) 1.16f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "sidebarHoverScale",
    )
    val hoverMod = if (isHovered) {
        Modifier
            .graphicsLayer {
                scaleX = hoverScale
                scaleY = hoverScale
            }
            .background(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = HOVER_DROP_BG_ALPHA)
            )
            .border(
                width = HoverDropBorderWidth,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(ShortcutCornerRadius),
            )
    } else if (hoverScale != 1f) {
        Modifier.graphicsLayer {
            scaleX = hoverScale
            scaleY = hoverScale
        }
    } else {
        Modifier
    }
    val isAppItem = item.type == SettingInfo.TYPE_APP && item.packageName.isNotBlank()
    val clickOrDragModifier = if (isAppItem) {
        Modifier.sidebarAppDragGesture(
            enabled = true,
            allowImmediateHorizontalPull = true,
            onClick = { actions.onShortcutClick(item) },
            onLongPressMenu = { actions.onShortcutLongClick(item) },
            onDragStart = { x, y -> actions.onDragLaunchStart(item, x, y) },
            onDragMove = actions.onDragLaunchMove,
            onDragEnd = actions.onDragLaunchEnd,
            onDragCancel = actions.onDragLaunchCancel,
        )
    } else {
        Modifier.combinedClickable(
            onClick = { actions.onShortcutClick(item) },
            onLongClick = {},
        )
    }
    Box(
        modifier = modifier
            .size(ShortcutSlotSize)
            .clip(RoundedCornerShape(ShortcutCornerRadius))
            .then(hoverMod)
            .onGloballyPositioned { coords ->
                if (isAppItem) {
                    actions.onAppBoundsChanged(item.packageName, coords.boundsInWindow())
                }
            }
            .then(clickOrDragModifier),
        contentAlignment = Alignment.Center,
    ) {
        when (item.type) {
            SettingInfo.TYPE_APP -> AppShortcutIcon(item = item, iconEnv = iconEnv)
            SettingInfo.TYPE_TOOL -> ToolShortcutIcon(item = item)
            SettingInfo.TYPE_CONTACT -> ContactShortcutIcon(item = item)
        }
    }
}

@Composable
private fun AppShortcutIcon(
    item: SettingInfo,
    iconEnv: ShortcutIconEnv,
) {
    val bitmap = remember(item.packageName, item.activityName, iconEnv.appVersion) {
        FreeformUtils.loadAppBitmap(
            iconEnv.context,
            iconEnv.appHelper,
            item.packageName,
            APP_BITMAP_SIZE_PX,
            item.activityName,
        )
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = item.label,
            modifier = Modifier
                .size(ShortcutContentSize)
                .clip(RoundedCornerShape(ShortcutAppCornerRadius)),
        )
    } else {
        Icon(
            imageVector = Icons.Default.Android,
            contentDescription = item.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ShortcutFallbackIconSize),
        )
    }
}

@Composable
private fun ToolShortcutIcon(item: SettingInfo) {
    Surface(
        modifier = Modifier.size(ShortcutContentSize),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = quickPanelToolIconForId(item.toolId),
                contentDescription = item.label,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(ShortcutToolIconSize),
            )
        }
    }
}

@Composable
private fun ContactShortcutIcon(item: SettingInfo) {
    Surface(
        modifier = Modifier.size(ShortcutContentSize),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            val initial = item.label.trim().firstOrNull()?.uppercaseChar()?.toString()
                ?: CONTACT_FALLBACK_INITIAL
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

internal fun quickPanelToolIconForId(toolId: Int): ImageVector {
    return when (toolId) {
        SettingInfo.TOOL_SCREENSHOT -> Icons.Outlined.Screenshot
        SettingInfo.TOOL_PARTIAL_SCREENSHOT -> Icons.Outlined.Crop
        SettingInfo.TOOL_TRANSLATE -> Icons.Outlined.Translate
        SettingInfo.TOOL_SCREEN_RECORD -> Icons.Outlined.Videocam
        SettingInfo.TOOL_SWITCH_LAST_APP -> Icons.Default.SwapHoriz
        SettingInfo.TOOL_RECENT_CALLS -> Icons.Outlined.Call
        SettingInfo.TOOL_HOME -> Icons.Outlined.Home
        SettingInfo.TOOL_SETTINGS -> Icons.Outlined.Settings
        else -> Icons.Outlined.Build
    }
}
