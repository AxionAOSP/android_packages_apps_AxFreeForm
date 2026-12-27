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

import android.view.AxFreeformWindowingHelper
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.axion.blur.AxBlurSurface
import com.android.axion.freeform.util.rememberFreeformBlurEnabled
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.AppIconImage
import com.android.axion.freeform.AppInfo
import com.android.axion.freeform.R
import com.android.axion.freeform.util.FreeformUtils
import com.android.axion.freeform.util.SettingInfo

private const val DRAWER_HEIGHT_FRACTION = 0.86f
private const val DRAWER_SURFACE_ALPHA = 0.97f
private const val GRID_COLUMN_COUNT = 4

private val DrawerMinWidth = 240.dp
private val DrawerMaxWidth = 300.dp
private val DrawerMinHeight = 200.dp
private val DrawerMaxHeight = 480.dp
private val DrawerCornerRadius = 28.dp
private val DrawerContentPadding = 14.dp
private val HeaderPadding = 4.dp
private val HeaderButtonSize = 32.dp
private val HeaderIconSize = 20.dp
private val SearchTopSpacer = 6.dp
private val SearchBottomPadding = 8.dp
private val SearchLeadingIconSize = 18.dp
private val SearchClearButtonSize = 28.dp
private val SearchClearIconSize = 16.dp
private val GridVerticalSpacing = 12.dp
private val GridHorizontalSpacing = 8.dp
private val GridCellCornerRadius = 12.dp
private val GridCellPadding = 4.dp
private val GridCellIconSize = 44.dp
private val GridCellLabelSpacer = 4.dp
private val SearchPlaceholderFontSize = 12.sp
private val GridCellLabelFontSize = 11.sp

@Composable
internal fun AllAppsDrawerCard(
    appHelper: AppHelper,
    refreshTrigger: Int,
    actions: QuickPanelScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appScope = rememberCoroutineScope()
    val appVersion by appHelper.version.collectAsStateWithLifecycle()
    var selectedSection by remember { mutableIntStateOf(0) }
    var allApps by remember { mutableStateOf(appHelper.getCachedAppsOrEmpty()) }
    val allTools = remember(context) { FreeformUtils.getAvailableTools(context) }
    var searchQuery by remember { mutableStateOf("") }
    val filteredApps = remember(allApps, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
    }
    val filteredTools = remember(allTools, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            allTools
        } else {
            allTools.filter { it.label.contains(query, ignoreCase = true) }
        }
    }

    LaunchedEffect(appVersion, refreshTrigger) {
        allApps = appHelper.loadAppsCachedAsync().filterNot {
            AxFreeformWindowingHelper.isPackageBlacklisted(it.packageName)
        }
        appHelper.preloadApps(appScope)
    }

    val blurEnabled = rememberFreeformBlurEnabled()
    val drawerShape = RoundedCornerShape(DrawerCornerRadius)
    AxBlurSurface(
        modifier = modifier
            .widthIn(min = DrawerMinWidth, max = DrawerMaxWidth)
            .heightIn(min = DrawerMinHeight, max = DrawerMaxHeight)
            .fillMaxHeight(DRAWER_HEIGHT_FRACTION)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = drawerShape,
            )
            .pointerInput(Unit) { detectTapGestures { } },
        shape = drawerShape,
        cornerRadius = DrawerCornerRadius,
        enabled = blurEnabled,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tintColor = com.android.axion.blur.AxBlurSurfaceDefaults.tintColor(),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(DrawerContentPadding)) {
            AllAppsDrawerHeader(
                selectedSection = selectedSection,
                onSelectSection = { selectedSection = it },
                onClose = actions.onCloseAllAppsDrawer,
                onOpenSettings = actions.onOpenSettings,
            )
            Spacer(modifier = Modifier.height(SearchTopSpacer))
            AllAppsSearchField(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
            )
            if (selectedSection == 0) {
                AllAppsGrid(
                    apps = filteredApps,
                    appHelper = appHelper,
                    railActions = actions.railActions,
                )
            } else {
                DrawerToolsGrid(
                    tools = filteredTools,
                    railActions = actions.railActions,
                )
            }
        }
    }
}

@Composable
private fun AllAppsDrawerHeader(
    selectedSection: Int,
    onSelectSection: (Int) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HeaderPadding, vertical = HeaderPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(HeaderButtonSize)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.freeform_window_back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(HeaderIconSize),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DrawerSectionPill(
                label = stringResource(R.string.tab_apps),
                selected = selectedSection == 0,
                onClick = { onSelectSection(0) },
            )
            DrawerSectionPill(
                label = stringResource(R.string.tab_tools),
                selected = selectedSection == 1,
                onClick = { onSelectSection(1) },
            )
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(HeaderButtonSize)) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.tool_settings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(HeaderIconSize),
            )
        }
    }
}

@Composable
private fun DrawerSectionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun AllAppsSearchField(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = SearchBottomPadding)
            .height(42.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SearchLeadingIconSize),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_apps_hint),
                        fontSize = SearchPlaceholderFontSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.size(SearchClearButtonSize),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.freeform_window_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(SearchClearIconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun AllAppsGrid(
    apps: List<AppInfo>,
    appHelper: AppHelper,
    railActions: SidebarRailActions,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMN_COUNT),
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(GridVerticalSpacing),
        horizontalArrangement = Arrangement.spacedBy(GridHorizontalSpacing),
    ) {
        items(apps, key = { it.iconKey }) { app ->
            val item = SettingInfo(
                type = SettingInfo.TYPE_APP,
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                edgeShortcutType = SettingInfo.TYPE_APP,
            )
            AllAppsGridCell(
                app = app,
                item = item,
                appHelper = appHelper,
                railActions = railActions,
            )
        }
    }
}

@Composable
private fun AllAppsGridCell(
    app: AppInfo,
    item: SettingInfo,
    appHelper: AppHelper,
    railActions: SidebarRailActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(GridCellCornerRadius))
            .sidebarAppDragGesture(
                enabled = true,
                allowImmediateHorizontalPull = false,
                onClick = { railActions.onShortcutClick(item) },
                onLongPressMenu = { railActions.onShortcutLongClick(item) },
                onDragStart = { x, y -> railActions.onDragLaunchStart(item, x, y) },
                onDragMove = railActions.onDragLaunchMove,
                onDragEnd = railActions.onDragLaunchEnd,
                onDragCancel = railActions.onDragLaunchCancel,
            )
            .padding(GridCellPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIconImage(
            appInfo = app,
            appHelper = appHelper,
            contentDescription = app.label,
            modifier = Modifier
                .size(GridCellIconSize)
                .clip(RoundedCornerShape(GridCellCornerRadius)),
        )
        Spacer(modifier = Modifier.height(GridCellLabelSpacer))
        Text(
            text = app.label,
            fontSize = GridCellLabelFontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DrawerToolsGrid(
    tools: List<SettingInfo>,
    railActions: SidebarRailActions,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMN_COUNT),
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(GridVerticalSpacing),
        horizontalArrangement = Arrangement.spacedBy(GridHorizontalSpacing),
    ) {
        items(tools, key = { it.uniqueKey() }) { tool ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(GridCellCornerRadius))
                    .clickable { railActions.onShortcutClick(tool) }
                    .padding(GridCellPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    modifier = Modifier.size(GridCellIconSize),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = quickPanelToolIconForId(tool.toolId),
                            contentDescription = tool.label,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(GridCellLabelSpacer))
                Text(
                    text = tool.label,
                    fontSize = GridCellLabelFontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
