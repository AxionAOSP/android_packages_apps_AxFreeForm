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

package com.android.axion.freeform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.service.FreeformMonitorService

class FreeformBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                runCatching {
                    context.startServiceAsUser(
                        Intent(context, FreeformMonitorService::class.java),
                        UserHandle.CURRENT
                    )
                }
            }
            "com.android.axion.freeform.ACTION_START_SIDEBAR",
            "com.android.edge.bar.ACTION_START_SIDEBAR" -> {
                SettingsProvider.setSidebarEnabled(context, true)
                runCatching {
                    context.startServiceAsUser(
                        Intent(context, FreeformMonitorService::class.java).apply {
                            this.action = action
                        },
                        UserHandle.CURRENT
                    )
                }
            }
            "com.android.axion.freeform.ACTION_STOP_SIDEBAR",
            "com.android.edge.bar.ACTION_STOP_SIDEBAR" -> {
                SettingsProvider.setSidebarEnabled(context, false)
                runCatching {
                    context.startServiceAsUser(
                        Intent(context, FreeformMonitorService::class.java).apply {
                            this.action = action
                        },
                        UserHandle.CURRENT
                    )
                }
            }
        }
    }
}
