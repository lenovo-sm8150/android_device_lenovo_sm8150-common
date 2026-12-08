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
import android.hardware.Sensor;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

/**
 * Shared plumbing for the gesture backends: sensor lookups and listener registration, plus the
 * short confirmation buzz every gesture gives.
 */
class SensorHelper {

    private static final String TAG = "UtouchSensorHelper";

    /*
     * Rate for the face-down accelerometer. The vendor gesture sensors are on-change and ignore
     * it, reporting only when they detect a gesture.
     */
    private static final int SAMPLING_PERIOD_US = 20_000;

    private final SensorManager mSensorManager;
    private final Vibrator mVibrator;

    SensorHelper(Context context) {
        mSensorManager = context.getSystemService(SensorManager.class);
        mVibrator = context.getSystemService(Vibrator.class);
    }

    /* Short click acknowledging a gesture, so it is felt even with the screen off. */
    void vibrate() {
        if (mVibrator == null || !mVibrator.hasVibrator()) {
            return;
        }
        mVibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
    }

    Sensor getSensor(int type) {
        if (mSensorManager == null) {
            return null;
        }
        /* Prefer the wake-up variant when the sensor offers one. */
        final Sensor sensor = mSensorManager.getDefaultSensor(type, true);
        return sensor != null ? sensor : mSensorManager.getDefaultSensor(type, false);
    }

    /*
     * Vendor gesture sensors have no public type constant, so they are looked up by the string
     * type their HAL reports, preferring the wake-up instance.
     */
    Sensor getSensor(String type) {
        if (mSensorManager == null) {
            return null;
        }

        Sensor sensor = null;
        for (Sensor candidate : mSensorManager.getSensorList(Sensor.TYPE_ALL)) {
            if (!type.equals(candidate.getStringType())) {
                continue;
            }
            if (candidate.isWakeUpSensor()) {
                return candidate;
            }
            sensor = candidate;
        }
        return sensor;
    }

    void registerListener(Sensor sensor, SensorEventListener listener) {
        if (mSensorManager == null) {
            return;
        }
        if (sensor == null) {
            Log.w(TAG, "Sensor not available, gesture disabled");
            return;
        }
        mSensorManager.registerListener(listener, sensor, SAMPLING_PERIOD_US);
    }

    void unregisterListener(SensorEventListener listener) {
        if (mSensorManager == null) {
            return;
        }
        mSensorManager.unregisterListener(listener);
    }
}
