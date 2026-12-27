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

package com.android.axion.freeform.freeform.domain

import android.content.ClipData
import android.graphics.Rect
import android.os.Process
import android.view.DragAndDropPermissions

interface FreeformLauncher {

    fun launchFreeform(
        packageName: String,
        activityName: String? = null,
        userId: Int = Process.myUserHandle().identifier,
        startRect: Rect? = null
    ): Boolean

    fun launchFreeformWithDrop(
        packageName: String,
        activityName: String? = null,
        clipData: ClipData,
        permissions: DragAndDropPermissions? = null,
        userId: Int = Process.myUserHandle().identifier
    ): Boolean
}
