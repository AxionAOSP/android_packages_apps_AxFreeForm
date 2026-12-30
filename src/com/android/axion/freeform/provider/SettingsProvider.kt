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

package com.android.axion.freeform.provider

import android.app.axfreeform.AxFreeformManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity

class SettingsProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.android.axion.freeform.SettingsProvider"

        const val KEY_SIDEBAR_ENABLED = AxFreeformManager.SETTING_SIDEBAR_FEATURE_ENABLED
        const val KEY_FREEFORM_ENABLED = AxFreeformManager.SETTING_FREEFORM_ENABLED
        const val KEY_LEGACY_SIDEBAR_ENABLED = AxFreeformManager.SETTING_SIDEBAR_FEATURE_ENABLED
        const val KEY_HIDE_IN_GAME = AxFreeformManager.SETTING_HIDE_IN_GAMING_MODE
        const val KEY_SIDEBAR_EXPANDED = AxFreeformManager.SETTING_SIDEBAR_EXPANDED
        const val KEY_PILL_MOVING = AxFreeformManager.SETTING_PILL_IS_MOVING
        const val KEY_PILL_X = AxFreeformManager.SETTING_PILL_X_POSITION
        const val KEY_PILL_Y = AxFreeformManager.SETTING_PILL_Y_POSITION
        const val KEY_OPEN_IN_FULLSCREEN = AxFreeformManager.SETTING_OPEN_IN_FULLSCREEN
        const val KEY_LAUNCH_MODE = "edge_launcher_launch_mode"
        const val KEY_HUN_FREEFORM = AxFreeformManager.SETTING_HUN_FREEFORM_ENABLED
        const val KEY_GESTURE_VIBRATION = AxFreeformManager.SETTING_GESTURE_VIBRATION
        const val KEY_POWER_DOUBLE_TAP = AxFreeformManager.SETTING_POWER_DOUBLE_TAP
        const val KEY_RECENT_APPS = AxFreeformManager.SETTING_RECENT_APPS_ENABLED
        const val KEY_CONCISE_CAPTION = AxFreeformManager.SETTING_CONCISE_CAPTION
        const val KEY_AUTO_MINI_OUTSIDE = "ax_freeform_auto_mini_outside"
        const val KEY_LOCK_PILL_POSITION = "ax_freeform_lock_pill_position"
        const val KEY_PINNED_ITEMS = AxFreeformManager.SETTING_PINNED_ITEMS

        private const val CODE_SIDEBAR_ENABLED = 1
        private const val CODE_SIDEBAR_EXPANDED = 2
        private const val CODE_PILL_MOVING = 3
        private const val CODE_PILL_X = 4
        private const val CODE_PILL_Y = 5
        private const val CODE_OPEN_IN_FULLSCREEN = 6
        private const val CODE_HUN_FREEFORM = 7
        private const val CODE_GESTURE_VIBRATION = 8
        private const val CODE_POWER_DOUBLE_TAP = 9
        private const val CODE_RECENT_APPS = 10

        private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            for (auth in listOf(AUTHORITY)) {
                addURI(auth, KEY_SIDEBAR_ENABLED, CODE_SIDEBAR_ENABLED)
                addURI(auth, KEY_FREEFORM_ENABLED, CODE_SIDEBAR_ENABLED)
                addURI(auth, KEY_SIDEBAR_EXPANDED, CODE_SIDEBAR_EXPANDED)
                addURI(auth, KEY_PILL_MOVING, CODE_PILL_MOVING)
                addURI(auth, KEY_PILL_X, CODE_PILL_X)
                addURI(auth, KEY_PILL_Y, CODE_PILL_Y)
                addURI(auth, KEY_OPEN_IN_FULLSCREEN, CODE_OPEN_IN_FULLSCREEN)
                addURI(auth, KEY_HUN_FREEFORM, CODE_HUN_FREEFORM)
                addURI(auth, KEY_GESTURE_VIBRATION, CODE_GESTURE_VIBRATION)
                addURI(auth, KEY_POWER_DOUBLE_TAP, CODE_POWER_DOUBLE_TAP)
                addURI(auth, KEY_RECENT_APPS, CODE_RECENT_APPS)
            }
        }

        fun isSidebarEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_SIDEBAR_ENABLED,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setSidebarEnabled(context: Context, enabled: Boolean) {
            val v = if (enabled) 1 else 0
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_SIDEBAR_ENABLED,
                v,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_FREEFORM_ENABLED,
                1,
                UserHandle.USER_CURRENT
            )
        }

        fun isPillPositionLocked(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_LOCK_PILL_POSITION,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun isHideInGameEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_HIDE_IN_GAME,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun isGamingModeActive(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                AxFreeformManager.SETTING_GAMING_MODE_ACTIVE,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun isSidebarExpanded(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_SIDEBAR_EXPANDED,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setSidebarExpanded(context: Context, expanded: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_SIDEBAR_EXPANDED,
                if (expanded) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isPillMoving(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_PILL_MOVING,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setPillMoving(context: Context, moving: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_PILL_MOVING,
                if (moving) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun getPillGravity(context: Context): Int {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_PILL_X,
                Gravity.END,
                UserHandle.USER_CURRENT
            )
        }

        fun setPillGravity(context: Context, gravity: Int) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_PILL_X,
                gravity,
                UserHandle.USER_CURRENT
            )
        }

        fun getPillYFraction(context: Context): Float {
            return Settings.Secure.getFloatForUser(
                context.contentResolver,
                KEY_PILL_Y,
                0.35f,
                UserHandle.USER_CURRENT
            ).coerceIn(0.08f, 0.88f)
        }

        fun setPillYFraction(context: Context, fraction: Float) {
            Settings.Secure.putFloatForUser(
                context.contentResolver,
                KEY_PILL_Y,
                fraction.coerceIn(0.08f, 0.88f),
                UserHandle.USER_CURRENT
            )
        }

        fun getLaunchMode(context: Context): Int {
            val full = Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_OPEN_IN_FULLSCREEN,
                0,
                UserHandle.USER_CURRENT
            )
            val mode = Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_LAUNCH_MODE,
                if (full == 1) 1 else 0,
                UserHandle.USER_CURRENT
            )
            return mode.coerceIn(0, 2)
        }

        fun setLaunchMode(context: Context, mode: Int) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_LAUNCH_MODE,
                mode.coerceIn(0, 2),
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_OPEN_IN_FULLSCREEN,
                if (mode == 1) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isHunFreeformEnabled(context: Context): Boolean {
            return isSidebarEnabled(context) && Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_HUN_FREEFORM,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setHunFreeformEnabled(context: Context, enabled: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_HUN_FREEFORM,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isGestureVibrationEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_GESTURE_VIBRATION,
                1,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setGestureVibrationEnabled(context: Context, enabled: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_GESTURE_VIBRATION,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isPowerDoubleTapEnabled(context: Context): Boolean {
            return isSidebarEnabled(context) && Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_POWER_DOUBLE_TAP,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setPowerDoubleTapEnabled(context: Context, enabled: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_POWER_DOUBLE_TAP,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isRecentAppsEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_RECENT_APPS,
                1,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setRecentAppsEnabled(context: Context, enabled: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_RECENT_APPS,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT
            )
        }

        fun isConciseCaptionEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_CONCISE_CAPTION,
                1,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun isAutoMiniOnOutsideTapEnabled(context: Context): Boolean {
            return Settings.Secure.getIntForUser(
                context.contentResolver,
                KEY_AUTO_MINI_OUTSIDE,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        }

        fun setConciseCaptionEnabled(context: Context, enabled: Boolean) {
            Settings.Secure.putIntForUser(
                context.contentResolver,
                KEY_CONCISE_CAPTION,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT
            )
            Settings.Global.putInt(
                context.contentResolver,
                KEY_CONCISE_CAPTION,
                if (enabled) 1 else 0
            )
        }

        fun getPinnedItemsRaw(context: Context): String? {
            return Settings.Secure.getStringForUser(
                context.contentResolver,
                KEY_PINNED_ITEMS,
                UserHandle.USER_CURRENT
            )
        }

        fun setPinnedItemsRaw(context: Context, raw: String) {
            Settings.Secure.putStringForUser(
                context.contentResolver,
                KEY_PINNED_ITEMS,
                raw,
                UserHandle.USER_CURRENT
            )
        }
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val cursor = MatrixCursor(arrayOf("key", "value"))
        when (uriMatcher.match(uri)) {
            CODE_SIDEBAR_ENABLED -> cursor.addRow(arrayOf<Any>(KEY_SIDEBAR_ENABLED, if (isSidebarEnabled(ctx)) 1 else 0))
            CODE_SIDEBAR_EXPANDED -> cursor.addRow(arrayOf<Any>(KEY_SIDEBAR_EXPANDED, if (isSidebarExpanded(ctx)) 1 else 0))
            CODE_PILL_MOVING -> cursor.addRow(arrayOf<Any>(KEY_PILL_MOVING, if (isPillMoving(ctx)) 1 else 0))
            CODE_PILL_X -> cursor.addRow(arrayOf<Any>(KEY_PILL_X, getPillGravity(ctx)))
            CODE_PILL_Y -> cursor.addRow(arrayOf<Any>(KEY_PILL_Y, getPillYFraction(ctx)))
            CODE_OPEN_IN_FULLSCREEN -> cursor.addRow(arrayOf<Any>(KEY_OPEN_IN_FULLSCREEN, if (getLaunchMode(ctx) == 1) 1 else 0))
            CODE_HUN_FREEFORM -> cursor.addRow(arrayOf<Any>(KEY_HUN_FREEFORM, if (isHunFreeformEnabled(ctx)) 1 else 0))
            CODE_GESTURE_VIBRATION -> cursor.addRow(arrayOf<Any>(KEY_GESTURE_VIBRATION, if (isGestureVibrationEnabled(ctx)) 1 else 0))
            CODE_POWER_DOUBLE_TAP -> cursor.addRow(arrayOf<Any>(KEY_POWER_DOUBLE_TAP, if (isPowerDoubleTapEnabled(ctx)) 1 else 0))
            CODE_RECENT_APPS -> cursor.addRow(arrayOf<Any>(KEY_RECENT_APPS, if (isRecentAppsEnabled(ctx)) 1 else 0))
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/freeform_setting"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        val ctx = context ?: return 0
        val match = uriMatcher.match(uri)
        if (match == CODE_PILL_Y) {
            val f = values?.getAsFloat("value") ?: return 0
            setPillYFraction(ctx, f)
            ctx.contentResolver.notifyChange(uri, null)
            return 1
        }
        val v = values?.getAsInteger("value") ?: return 0
        when (match) {
            CODE_SIDEBAR_ENABLED -> setSidebarEnabled(ctx, v == 1)
            CODE_SIDEBAR_EXPANDED -> setSidebarExpanded(ctx, v == 1)
            CODE_PILL_MOVING -> setPillMoving(ctx, v == 1)
            CODE_PILL_X -> setPillGravity(ctx, v)
            CODE_OPEN_IN_FULLSCREEN -> setLaunchMode(ctx, if (v == 1) 1 else 0)
            CODE_HUN_FREEFORM -> setHunFreeformEnabled(ctx, v == 1)
            CODE_GESTURE_VIBRATION -> setGestureVibrationEnabled(ctx, v == 1)
            CODE_POWER_DOUBLE_TAP -> setPowerDoubleTapEnabled(ctx, v == 1)
            CODE_RECENT_APPS -> setRecentAppsEnabled(ctx, v == 1)
            else -> return 0
        }
        ctx.contentResolver.notifyChange(uri, null)
        return 1
    }
}
