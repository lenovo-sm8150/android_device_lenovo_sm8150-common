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
import android.os.Bundle;

import androidx.preference.PreferenceFragment;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.MainSwitchPreference;

import org.lineageos.settings.R;

public class UtouchSettingsFragment extends PreferenceFragment {

    private SwitchPreferenceCompat[] mGesturePreferences;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.utouch_settings);

        /*
         * Every preference persists itself, the service reacts to the changes. This is the
         * platform-fragment PreferenceFragment, so the context comes from getContext() and can
         * be null while the fragment is detached.
         */
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final boolean enabled = UtouchPrefs.isEnabled(context);
        final MainSwitchPreference switchBar = findPreference(UtouchPrefs.KEY_ENABLED);
        switchBar.setChecked(enabled);
        switchBar.setOnPreferenceChangeListener((preference, newValue) -> {
            final boolean value = (Boolean) newValue;
            setGesturesEnabled(value);
            UtouchPrefs.updateServiceState(context, value);
            return true;
        });

        mGesturePreferences = new SwitchPreferenceCompat[]{
                findPreference(UtouchPrefs.KEY_CHOP),
                findPreference(UtouchPrefs.KEY_TWIST),
                findPreference(UtouchPrefs.KEY_FLIP),
        };
        setGesturesEnabled(enabled);
    }

    private void setGesturesEnabled(boolean enabled) {
        for (SwitchPreferenceCompat preference : mGesturePreferences) {
            preference.setEnabled(enabled);
        }
    }
}
