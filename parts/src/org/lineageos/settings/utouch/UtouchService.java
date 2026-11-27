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

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.util.Log;

import androidx.preference.PreferenceManager;

public class UtouchService extends Service
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "UtouchService";

    private SharedPreferences mSharedPreferences;

    private ProximityGuard mProximityGuard;
    private ChopChopTorch mChopChopTorch;
    private TwistForCamera mTwistForCamera;
    private FlipToSilence mFlipToSilence;

    @Override
    public void onCreate() {
        super.onCreate();

        final SensorHelper sensorHelper = new SensorHelper(this);
        mSharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);
        mSharedPreferences.registerOnSharedPreferenceChangeListener(this);

        mProximityGuard = new ProximityGuard(sensorHelper);
        mChopChopTorch = new ChopChopTorch(this, sensorHelper, mProximityGuard);
        mTwistForCamera = new TwistForCamera(this, sensorHelper, mProximityGuard);
        mFlipToSilence = new FlipToSilence(this, sensorHelper);

        updateState();
    }

    @Override
    public void onDestroy() {
        mSharedPreferences.unregisterOnSharedPreferenceChangeListener(this);
        /* Also releases the torch callback that chop chop pairs with its sensor. */
        mChopChopTorch.updateState(false);
        mTwistForCamera.updateState(false);
        mFlipToSilence.updateState(false);
        mProximityGuard.updateState(false);
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        /*
         * onCreate() already registered every gesture the preferences ask for, so a service
         * brought back after the process was killed needs nothing more than to stay around.
         */
        Log.i(TAG, "Started, gestures were registered by onCreate()");
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        updateState();
    }

    private void updateState() {
        final boolean enabled = UtouchPrefs.isEnabled(this);
        final boolean chop = enabled && UtouchPrefs.isGestureEnabled(this, UtouchPrefs.KEY_CHOP);
        final boolean twist = enabled && UtouchPrefs.isGestureEnabled(this, UtouchPrefs.KEY_TWIST);

        mChopChopTorch.updateState(chop);
        mTwistForCamera.updateState(twist);
        mFlipToSilence.updateState(enabled
                && UtouchPrefs.isGestureEnabled(this, UtouchPrefs.KEY_FLIP));
        mProximityGuard.updateState(chop || twist);
    }
}
