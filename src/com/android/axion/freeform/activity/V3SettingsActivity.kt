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

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.axion.compose.preferences.ClickablePreference
import com.android.axion.compose.preferences.ListPreference
import com.android.axion.compose.preferences.MainSwitchPreference
import com.android.axion.compose.preferences.PreferenceGroup
import com.android.axion.compose.preferences.SecureSettingSwitch
import com.android.axion.compose.scaffold.AxionScaffold
import com.android.axion.compose.theme.AxionTheme
import com.android.axion.freeform.AppHelper
import com.android.axion.freeform.R
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.util.FreeformUtils
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint(ComponentActivity::class)
class V3SettingsActivity : Hilt_V3SettingsActivity() {

    private val viewModel: FreeformSettingsViewModel by viewModels()
    @Inject lateinit var appHelper: AppHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val sidebarEnabled by viewModel.sidebarEnabled.collectAsStateWithLifecycle()
            val launchMode by viewModel.launchMode.collectAsStateWithLifecycle()
            AxionTheme {
                V3SettingsScreen(
                    sidebarEnabled = sidebarEnabled,
                    launchMode = launchMode,
                    appHelper = appHelper,
                    onSidebarEnabledChange = viewModel::setSidebarEnabled,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun V3SettingsScreen(
    sidebarEnabled: Boolean,
    launchMode: Int,
    appHelper: AppHelper,
    onSidebarEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pinnedCount by remember {
        mutableIntStateOf(FreeformUtils.loadSelectedShortcuts(context, appHelper).size)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pinnedCount = FreeformUtils.loadSelectedShortcuts(context, appHelper).size
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bubbleSupported = remember(appHelper) { appHelper.isBubbleSupported() }
    val launchOptions = buildList {
        add("0" to stringResource(R.string.settings_open_app_freeform))
        add("1" to stringResource(R.string.settings_open_app_fullscreen))
        if (bubbleSupported) {
            add("2" to stringResource(R.string.settings_open_app_bubble))
        }
    }

    AxionScaffold(
        title = stringResource(R.string.sidebar_title),
        onBackClick = onBack
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MainSwitchPreference(
                title = stringResource(R.string.sidebar_enable_switch),
                checked = sidebarEnabled,
                onCheckedChange = onSidebarEnabledChange
            )

            PreferenceGroup(title = stringResource(R.string.settings_group_sidebar)) {
                item {
                    ClickablePreference(
                        title = stringResource(R.string.sidebar_customize_title),
                        summary = stringResource(
                            R.string.sidebar_pinned_count_summary,
                            pinnedCount,
                            FreeformUtils.MAX_SHORTCUT_COUNT
                        ),
                        icon = Icons.Rounded.Edit,
                        enabled = sidebarEnabled,
                        onClick = {
                            context.startActivity(
                                Intent(context, V3QuickPanelSettings::class.java)
                            )
                        }
                    )
                }
                item {
                    ListPreference(
                        title = stringResource(R.string.settings_open_app_mode),
                        options = launchOptions,
                        value = launchMode.toString(),
                        onValueChange = { key ->
                            SettingsProvider.setLaunchMode(context, key.toIntOrNull() ?: 0)
                        },
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        enabled = sidebarEnabled
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_RECENT_APPS,
                        title = stringResource(R.string.settings_recent_apps_title),
                        summary = stringResource(R.string.settings_recent_apps_summary),
                        icon = Icons.Rounded.History,
                        defaultValue = true,
                        enabled = sidebarEnabled
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_LOCK_PILL_POSITION,
                        title = stringResource(R.string.settings_lock_pill_title),
                        summary = stringResource(R.string.settings_lock_pill_summary),
                        icon = Icons.Rounded.Lock,
                        defaultValue = false,
                        enabled = sidebarEnabled
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_HIDE_IN_GAME,
                        title = stringResource(R.string.settings_hide_in_game_title),
                        summary = stringResource(R.string.settings_hide_in_game_summary),
                        icon = Icons.Rounded.SportsEsports,
                        defaultValue = false,
                        enabled = sidebarEnabled
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_POWER_DOUBLE_TAP,
                        title = stringResource(R.string.settings_power_double_tap_title),
                        summary = stringResource(R.string.settings_power_double_tap_summary),
                        icon = Icons.Rounded.PowerSettingsNew,
                        defaultValue = false,
                        enabled = sidebarEnabled
                    )
                }
            }

            PreferenceGroup(title = stringResource(R.string.settings_group_windows)) {
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_CONCISE_CAPTION,
                        title = stringResource(R.string.settings_concise_caption_title),
                        summary = stringResource(R.string.settings_concise_caption_summary),
                        icon = Icons.Rounded.HorizontalRule,
                        defaultValue = true
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_AUTO_MINI_OUTSIDE,
                        title = stringResource(R.string.settings_auto_mini_outside_title),
                        summary = stringResource(R.string.settings_auto_mini_outside_summary),
                        icon = Icons.Rounded.PictureInPictureAlt,
                        defaultValue = false
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_HUN_FREEFORM,
                        title = stringResource(R.string.settings_hun_freeform_title),
                        summary = stringResource(R.string.settings_hun_freeform_summary),
                        icon = Icons.Rounded.NotificationsActive,
                        defaultValue = false
                    )
                }
                item {
                    SecureSettingSwitch(
                        settingKey = SettingsProvider.KEY_GESTURE_VIBRATION,
                        title = stringResource(R.string.settings_gesture_vibration_title),
                        summary = stringResource(R.string.settings_gesture_vibration_summary),
                        icon = Icons.Rounded.Vibration,
                        defaultValue = true
                    )
                }
            }

            PreferenceGroup(title = stringResource(R.string.settings_group_guide)) {
                item {
                    ClickablePreference(
                        title = stringResource(R.string.button_learn_more),
                        summary = stringResource(R.string.button_learn_more_subtitle),
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        onClick = {
                            context.startActivity(
                                Intent(context, TryoutActivity::class.java)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
