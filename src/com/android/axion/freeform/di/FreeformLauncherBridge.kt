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

package com.android.axion.freeform.di

import android.content.ClipData
import android.graphics.Rect
import android.view.DragAndDropPermissions
import com.android.axion.freeform.freeform.domain.FreeformLauncher
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FreeformLauncherBridge @Inject constructor() : FreeformLauncher {

    private val delegate = AtomicReference<FreeformLauncher?>()

    fun attach(launcher: FreeformLauncher) {
        delegate.set(launcher)
    }

    fun detach(launcher: FreeformLauncher) {
        delegate.compareAndSet(launcher, null)
    }

    override fun launchFreeform(
        packageName: String,
        activityName: String?,
        userId: Int,
        startRect: Rect?
    ): Boolean = delegate.get()?.launchFreeform(packageName, activityName, userId, startRect) ?: false

    override fun launchFreeformWithDrop(
        packageName: String,
        activityName: String?,
        clipData: ClipData,
        permissions: DragAndDropPermissions?,
        userId: Int
    ): Boolean = delegate.get()?.launchFreeformWithDrop(
        packageName,
        activityName,
        clipData,
        permissions,
        userId
    ) ?: false
}
