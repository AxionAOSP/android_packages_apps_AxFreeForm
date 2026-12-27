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

import android.content.Context
import com.android.axion.freeform.data.repository.DefaultFreeformSettingsRepository
import com.android.axion.freeform.data.repository.FreeformSettingsRepository
import com.android.axion.freeform.freeform.data.FreeformRepository
import com.android.axion.freeform.freeform.data.FreeformRepositoryImpl
import com.android.axion.freeform.freeform.domain.FreeformLauncher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.annotation.AnnotationRetention.BINARY
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Qualifier
@Retention(BINARY)
annotation class IoScope

@Qualifier
@Retention(BINARY)
annotation class DefaultDispatcher

@Qualifier
@Retention(BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AxFreeFormModule {

    @Provides
    @Singleton
    @IoScope
    fun provideIoScope(
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    @Provides
    @Singleton
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    fun provideFreeformSettingsRepository(
        @ApplicationContext context: Context,
        @IoScope appScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): FreeformSettingsRepository = DefaultFreeformSettingsRepository(
        context = context,
        scope = appScope,
        ioDispatcher = ioDispatcher
    )

    @Provides
    fun provideFreeformRepository(
        @ApplicationContext context: Context
    ): FreeformRepository = FreeformRepositoryImpl(context)

    @Provides
    @Singleton
    fun provideFreeformLauncher(
        bridge: FreeformLauncherBridge
    ): FreeformLauncher = bridge
}
