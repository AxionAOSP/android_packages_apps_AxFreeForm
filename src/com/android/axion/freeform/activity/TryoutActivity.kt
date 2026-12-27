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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.axion.compose.preferences.ClickablePreference
import com.android.axion.compose.preferences.PreferenceGroup
import com.android.axion.compose.scaffold.AxionScaffold
import com.android.axion.compose.theme.AxionTheme
import com.android.axion.freeform.R
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint(ComponentActivity::class)
class TryoutActivity : Hilt_TryoutActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AxionTheme {
                TryoutScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun TryoutScreen(onBack: () -> Unit) {
    AxionScaffold(
        title = stringResource(R.string.button_learn_more),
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
            PreferenceGroup(title = stringResource(R.string.settings_group_guide)) {
                item {
                    ClickablePreference(
                        title = stringResource(R.string.tryout_step_1_title),
                        summary = stringResource(R.string.tryout_step_1_desc),
                        icon = Icons.AutoMirrored.Rounded.ViewSidebar,
                        showExternalIcon = false,
                        onClick = {}
                    )
                }
                item {
                    ClickablePreference(
                        title = stringResource(R.string.tryout_step_2_title),
                        summary = stringResource(R.string.tryout_step_2_desc),
                        icon = Icons.Rounded.PictureInPictureAlt,
                        showExternalIcon = false,
                        onClick = {}
                    )
                }
                item {
                    ClickablePreference(
                        title = stringResource(R.string.tryout_step_3_title),
                        summary = stringResource(R.string.tryout_step_3_desc),
                        icon = Icons.Rounded.OpenInFull,
                        showExternalIcon = false,
                        onClick = {}
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
