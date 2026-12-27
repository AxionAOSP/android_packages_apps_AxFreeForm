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

package com.android.axion.freeform.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.util.FreeformUtils

class ShortcutsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val newState = !SettingsProvider.isSidebarEnabled(this)
        FreeformUtils.setSidebarEnabled(this, newState)
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val enabled = SettingsProvider.isSidebarEnabled(this)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
