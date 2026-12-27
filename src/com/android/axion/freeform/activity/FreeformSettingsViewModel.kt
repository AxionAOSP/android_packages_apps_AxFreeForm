/*
 * Copyright (C) 2025-2026 AxionOS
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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.axion.freeform.data.repository.FreeformSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class FreeformSettingsViewModel : ViewModel {

    private val settingsRepository: FreeformSettingsRepository

    @Inject
    constructor(settingsRepository: FreeformSettingsRepository) : super() {
        this.settingsRepository = settingsRepository
    }

    internal constructor(
        settingsRepository: FreeformSettingsRepository,
        scope: CoroutineScope,
    ) : super(scope) {
        this.settingsRepository = settingsRepository
    }

    val sidebarEnabled: StateFlow<Boolean>
        get() = settingsRepository.sidebarEnabled

    val launchMode: StateFlow<Int>
        get() = settingsRepository.launchMode

    fun setSidebarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSidebarEnabled(enabled)
        }
    }
}
