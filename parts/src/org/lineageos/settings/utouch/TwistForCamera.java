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

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.provider.MediaStore;
import android.util.Log;

/**
 * Opens the camera on the "twist" gesture, using the twisttwice gesture sensor that Lenovo's
 * modified Qualcomm sensor HAL runs in the sensor DSP.
 */
class TwistForCamera implements SensorEventListener {

    private static final String TAG = "UtouchTwistCamera";

    private static final String SENSOR_TYPE = "com.lenovo.sensor.twisttwice";
    private static final long COOLDOWN_NS = 3_000_000_000L;

    private final Context mContext;
    private final SensorHelper mSensorHelper;
    private final ProximityGuard mProximityGuard;

    private long mLastTriggerTime;
    private boolean mEnabled;

    TwistForCamera(Context context, SensorHelper sensorHelper, ProximityGuard proximityGuard) {
        mContext = context;
        mSensorHelper = sensorHelper;
        mProximityGuard = proximityGuard;
    }

    void updateState(boolean enabled) {
        if (enabled == mEnabled) {
            return;
        }
        mEnabled = enabled;
        mLastTriggerTime = 0;

        if (enabled) {
            mSensorHelper.registerListener(mSensorHelper.getSensor(SENSOR_TYPE), this);
        } else {
            mSensorHelper.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        /*
         * The HAL hardcodes 1.0f in values[0] when it detects a twist and reports the gesture
         * duration in milliseconds in values[1].
         */
        if (event.values[0] != 1.0f) {
            return;
        }
        if (mProximityGuard.isCovered()) {
            Log.d(TAG, "Proximity sensor covered, ignoring twist");
            return;
        }
        if (event.timestamp - mLastTriggerTime < COOLDOWN_NS) {
            return;
        }
        mLastTriggerTime = event.timestamp;
        launchCamera();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void launchCamera() {
        Log.d(TAG, "Twist detected");

        final Intent intent = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            mContext.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "No camera app available", e);
            return;
        }

        /* Only once something took the intent, so the buzz never confirms a no-op. */
        mSensorHelper.vibrate();
    }
}
