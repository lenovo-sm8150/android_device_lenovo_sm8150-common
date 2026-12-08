/*
 * Copyright (C) 2026 The LineageOS Project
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

package org.lineageos.settings.utouch;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

public final class UtouchPrefs {

    public static final String KEY_ENABLED = "utouch_enabled";
    public static final String KEY_CHOP = "utouch_chop";
    public static final String KEY_TWIST = "utouch_twist";
    public static final String KEY_FLIP = "utouch_flip";

    private UtouchPrefs() {
    }

    private static SharedPreferences getSharedPreferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    public static boolean isEnabled(Context context) {
        return getSharedPreferences(context).getBoolean(KEY_ENABLED, false);
    }

    static boolean isGestureEnabled(Context context, String key) {
        return getSharedPreferences(context).getBoolean(key, true);
    }

    /**
     * Starts or stops the gesture service for the given state. The state is passed in rather than
     * read here because a preference change listener runs before the switch persists its new
     * value: reading {@link #isEnabled} from one still returns the state being switched away from.
     */
    public static void updateServiceState(Context context, boolean enabled) {
        final Intent intent = new Intent(context, UtouchService.class);
        if (enabled) {
            context.startService(intent);
        } else {
            context.stopService(intent);
        }
    }
}
