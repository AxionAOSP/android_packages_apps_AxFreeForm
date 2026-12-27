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

package com.android.axion.freeform.data.repository

import android.content.Context
import android.database.ContentObserver
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import com.android.axion.freeform.provider.SettingsProvider
import com.android.axion.freeform.util.FreeformUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

interface FreeformSettingsRepository {

    companion object {
        const val DEFAULT_SIDEBAR_ENABLED = false
        const val DEFAULT_LAUNCH_MODE = 0
        const val DEFAULT_CONCISE_CAPTION = true
        const val DEFAULT_AUTO_MINI_OUTSIDE = false
    }

    val sidebarEnabled: StateFlow<Boolean>
    val launchMode: StateFlow<Int>
    val conciseCaptionEnabled: StateFlow<Boolean>
    val autoMiniOnOutsideTapEnabled: StateFlow<Boolean>

    suspend fun setSidebarEnabled(enabled: Boolean)
}

internal interface FreeformSettingsDataSource {
    fun isSidebarEnabled(): Boolean
    fun setSidebarEnabled(enabled: Boolean)
    fun getLaunchMode(): Int
    fun isConciseCaptionEnabled(): Boolean
    fun isAutoMiniOnOutsideTapEnabled(): Boolean
    fun observeKeys(keys: List<String>): Flow<Unit>
}

internal class AndroidFreeformSettingsDataSource(
    context: Context,
) : FreeformSettingsDataSource {

    companion object {
        private const val TAG = "FreeformSettingsDataSrc"
    }

    private val appContext: Context = context.applicationContext

    override fun isSidebarEnabled(): Boolean = SettingsProvider.isSidebarEnabled(appContext)

    override fun setSidebarEnabled(enabled: Boolean) {
        FreeformUtils.setSidebarEnabled(appContext, enabled)
    }

    override fun getLaunchMode(): Int = SettingsProvider.getLaunchMode(appContext)

    override fun isConciseCaptionEnabled(): Boolean =
        SettingsProvider.isConciseCaptionEnabled(appContext)

    override fun isAutoMiniOnOutsideTapEnabled(): Boolean =
        SettingsProvider.isAutoMiniOnOutsideTapEnabled(appContext)

    override fun observeKeys(keys: List<String>): Flow<Unit> = callbackFlow {
        val resolver = appContext.contentResolver
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        var registered = false
        try {
            for (key in keys) {
                resolver.registerContentObserver(
                    Settings.Secure.getUriFor(key),
                    false,
                    observer,
                    UserHandle.USER_ALL,
                )
                registered = true
            }
        } catch (e: CancellationException) {
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
            throw e
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to register secure settings observer for $keys", e)
        }
        trySend(Unit)
        awaitClose {
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }
    }
}

class DefaultFreeformSettingsRepository internal constructor(
    private val dataSource: FreeformSettingsDataSource,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) : FreeformSettingsRepository {

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        private val SIDEBAR_KEYS = listOf(
            SettingsProvider.KEY_SIDEBAR_ENABLED,
        )

        private val LAUNCH_MODE_KEYS = listOf(
            SettingsProvider.KEY_LAUNCH_MODE,
            SettingsProvider.KEY_OPEN_IN_FULLSCREEN,
        )

        private val CONCISE_CAPTION_KEYS = listOf(
            SettingsProvider.KEY_CONCISE_CAPTION,
        )

        private val AUTO_MINI_OUTSIDE_KEYS = listOf(
            SettingsProvider.KEY_AUTO_MINI_OUTSIDE,
        )
    }

    constructor(
        context: Context,
        scope: CoroutineScope,
        ioDispatcher: CoroutineDispatcher,
    ) : this(
        dataSource = AndroidFreeformSettingsDataSource(context),
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val sidebarRefresh = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override val sidebarEnabled: StateFlow<Boolean> = observeSetting(
        keys = SIDEBAR_KEYS,
        defaultValue = FreeformSettingsRepository.DEFAULT_SIDEBAR_ENABLED,
        extraTriggers = sidebarRefresh,
        reader = dataSource::isSidebarEnabled,
    )

    override val launchMode: StateFlow<Int> = observeSetting(
        keys = LAUNCH_MODE_KEYS,
        defaultValue = FreeformSettingsRepository.DEFAULT_LAUNCH_MODE,
        reader = dataSource::getLaunchMode,
    )

    override val conciseCaptionEnabled: StateFlow<Boolean> = observeSetting(
        keys = CONCISE_CAPTION_KEYS,
        defaultValue = FreeformSettingsRepository.DEFAULT_CONCISE_CAPTION,
        reader = dataSource::isConciseCaptionEnabled,
    )

    override val autoMiniOnOutsideTapEnabled: StateFlow<Boolean> = observeSetting(
        keys = AUTO_MINI_OUTSIDE_KEYS,
        defaultValue = FreeformSettingsRepository.DEFAULT_AUTO_MINI_OUTSIDE,
        reader = dataSource::isAutoMiniOnOutsideTapEnabled,
    )

    override suspend fun setSidebarEnabled(enabled: Boolean) {
        withContext(ioDispatcher) {
            dataSource.setSidebarEnabled(enabled)
        }
        sidebarRefresh.tryEmit(Unit)
    }

    private fun <T> observeSetting(
        keys: List<String>,
        defaultValue: T,
        extraTriggers: Flow<Unit>? = null,
        reader: () -> T,
    ): StateFlow<T> {
        val base = dataSource.observeKeys(keys)
        val triggers = if (extraTriggers != null) {
            merge(base, extraTriggers)
        } else {
            base
        }
        return triggers
            .conflate()
            .map { reader() }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
            .stateIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = defaultValue,
            )
    }
}
