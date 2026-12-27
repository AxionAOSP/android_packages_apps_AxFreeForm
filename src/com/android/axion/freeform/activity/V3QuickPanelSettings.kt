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

package com.android.axion.freeform.activity

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.axion.compose.preferences.ExpressiveShapes
import com.android.axion.compose.scaffold.AxionScaffold
import com.android.axion.compose.theme.AxionColors
import com.android.axion.compose.theme.AxionTheme
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.R
import com.android.axion.freeform.ui.QuickPanelOverlay
import com.android.axion.freeform.util.FreeformUtils
import com.android.axion.freeform.util.SettingInfo
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@AndroidEntryPoint(ComponentActivity::class)
class V3QuickPanelSettings : Hilt_V3QuickPanelSettings() {

    @Inject lateinit var appHelper: AppHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AxionTheme {
                V3QuickPanelSettingsScreen(
                    appHelper = appHelper,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun V3QuickPanelSettingsScreen(
    appHelper: AppHelper,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val appVersion by appHelper.version.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedShortcuts by remember {
        mutableStateOf(FreeformUtils.loadSelectedShortcuts(context, appHelper))
    }
    var searchQuery by remember { mutableStateOf("") }
    var allApps by remember { mutableStateOf<List<SettingInfo>>(emptyList()) }
    val allTools = remember(context) { FreeformUtils.getAvailableTools(context) }
    var allContacts by remember { mutableStateOf<List<SettingInfo>>(emptyList()) }
    var hasContactsPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val contactPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            allContacts = FreeformUtils.getAvailableContacts(context)
        }
    }

    LaunchedEffect(appVersion) {
        withContext(Dispatchers.IO) {
            val apps = FreeformUtils.getInstalledLauncherApps(context, appHelper)
            val contacts = if (hasContactsPermission) {
                FreeformUtils.getAvailableContacts(context)
            } else {
                emptyList()
            }
            val selected = FreeformUtils.loadSelectedShortcuts(context, appHelper)
            withContext(Dispatchers.Main) {
                allApps = apps
                allContacts = contacts
                selectedShortcuts = selected
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 2 && !hasContactsPermission) {
            contactPermLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    fun toggleShortcut(item: SettingInfo) {
        val key = item.uniqueKey()
        val exists = selectedShortcuts.any { it.uniqueKey() == key }
        if (exists) {
            val updated = selectedShortcuts.filterNot { it.uniqueKey() == key }
            selectedShortcuts = updated
            FreeformUtils.saveSelectedShortcuts(context, updated)
        } else {
            if (selectedShortcuts.size >= FreeformUtils.MAX_SHORTCUT_COUNT) {
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.shortcuts_limit_reached,
                        FreeformUtils.MAX_SHORTCUT_COUNT
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            val updated = selectedShortcuts + item.copy(isSelected = true)
            selectedShortcuts = updated
            FreeformUtils.saveSelectedShortcuts(context, updated)
        }
    }

    fun shiftShortcutForward(index: Int) {
        if (selectedShortcuts.size <= 1 || index !in selectedShortcuts.indices) return
        val toIndex = if (index == selectedShortcuts.lastIndex) 0 else index + 1
        val mutable = selectedShortcuts.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(toIndex, moved)
        selectedShortcuts = mutable
        FreeformUtils.saveSelectedShortcuts(context, mutable)
    }

    AxionScaffold(
        title = stringResource(R.string.sidebar_customize_title),
        onBackClick = onBack
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PinnedShortcutsSection(
                selectedShortcuts = selectedShortcuts,
                appHelper = appHelper,
                appVersion = appVersion,
                onRemove = ::toggleShortcut,
                onCycleOrder = ::shiftShortcutForward
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_shortcuts_hint)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.freeform_window_close)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = ExpressiveShapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = AxionColors.cardBackground
                )
            )

            CategoryTabRow(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )

            ShortcutCatalogGrid(
                selectedTab = selectedTab,
                searchQuery = searchQuery,
                allApps = allApps,
                allTools = allTools,
                allContacts = allContacts,
                selectedShortcuts = selectedShortcuts,
                hasContactsPermission = hasContactsPermission,
                onRequestContactsPermission = {
                    contactPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                appHelper = appHelper,
                appVersion = appVersion,
                onToggle = ::toggleShortcut,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedShortcutsSection(
    selectedShortcuts: List<SettingInfo>,
    appHelper: AppHelper,
    appVersion: Int,
    onRemove: (SettingInfo) -> Unit,
    onCycleOrder: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.large,
        color = AxionColors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.pinned_shortcuts_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${selectedShortcuts.size} / ${FreeformUtils.MAX_SHORTCUT_COUNT}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedShortcuts.isEmpty()) {
                Text(
                    text = stringResource(R.string.pinned_shortcuts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = selectedShortcuts,
                        key = { _, item -> item.uniqueKey() }
                    ) { index, item ->
                        Column(
                            modifier = Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = { onRemove(item) },
                                    onLongClick = { onCycleOrder(index) }
                                )
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                                ShortcutGlyph(
                                    item = item,
                                    appHelper = appHelper,
                                    appVersion = appVersion,
                                    sizeDp = 46
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTabRow(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabLabels = listOf(
        stringResource(R.string.tab_apps),
        stringResource(R.string.tab_tools),
        stringResource(R.string.tab_contacts)
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp),
        shape = CircleShape,
        color = AxionColors.cardBackground
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabLabels.forEachIndexed { index, label ->
                val active = selectedTab == index
                val pillBg by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 150),
                    label = "categoryTabBg"
                )
                val textColor = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable { onSelectTab(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutCatalogGrid(
    selectedTab: Int,
    searchQuery: String,
    allApps: List<SettingInfo>,
    allTools: List<SettingInfo>,
    allContacts: List<SettingInfo>,
    selectedShortcuts: List<SettingInfo>,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    appHelper: AppHelper,
    appVersion: Int,
    onToggle: (SettingInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val baseItems = when (selectedTab) {
        0 -> allApps
        1 -> allTools
        else -> allContacts
    }
    val currentItems = remember(baseItems, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            baseItems
        } else {
            baseItems.filter {
                it.label.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }
    }
    val selectedKeys = remember(selectedShortcuts) {
        selectedShortcuts.map { it.uniqueKey() }.toSet()
    }

    if (selectedTab == 2 && !hasContactsPermission) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            FilledTonalButton(onClick = onRequestContactsPermission) {
                Text(text = stringResource(R.string.allow_contacts_permission))
            }
        }
        return
    }

    if (currentItems.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.no_matching_items),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
    ) {
        items(currentItems, key = { it.uniqueKey() }) { item ->
            val isSelected = selectedKeys.contains(item.uniqueKey())
            val cellBg = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            } else {
                Color.Transparent
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(cellBg)
                    .clickable { onToggle(item) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                    ShortcutGlyph(
                        item = item,
                        appHelper = appHelper,
                        appVersion = appVersion,
                        sizeDp = 46
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ShortcutGlyph(
    item: SettingInfo,
    appHelper: AppHelper,
    appVersion: Int,
    sizeDp: Int
) {
    val context = LocalContext.current
    val size = sizeDp.dp
    when (item.type) {
        SettingInfo.TYPE_APP -> {
            val bmp = remember(item.packageName, item.activityName, appVersion) {
                FreeformUtils.loadAppBitmap(
                    context,
                    appHelper,
                    item.packageName,
                    112,
                    item.activityName
                )
            }
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.label,
                    modifier = Modifier
                        .size(size)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Surface(
                    modifier = Modifier.size(size),
                    shape = RoundedCornerShape(12.dp),
                    color = AxionColors.cardBackgroundHigher
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Android,
                            contentDescription = item.label,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
        SettingInfo.TYPE_TOOL -> {
            Surface(
                modifier = Modifier.size(size),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = QuickPanelOverlay.toolIconForId(item.toolId),
                        contentDescription = item.label,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        SettingInfo.TYPE_CONTACT -> {
            Surface(
                modifier = Modifier.size(size),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val ch = item.label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                    Text(
                        text = ch,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}
