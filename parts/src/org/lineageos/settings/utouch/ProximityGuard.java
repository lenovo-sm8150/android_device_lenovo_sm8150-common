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

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;

/**
 * Tracks whether the proximity sensor is covered, so a gesture can be ignored while the phone sits
 * in a pocket or bag. It stays registered for as long as either guarded gesture is enabled, so the
 * state is already known when a gesture fires instead of only being sampled on demand.
 */
class ProximityGuard implements SensorEventListener {

    private final SensorHelper mSensorHelper;
    private final Sensor mProximitySensor;

    private boolean mCovered;
    private boolean mEnabled;

    ProximityGuard(SensorHelper sensorHelper) {
        mSensorHelper = sensorHelper;
        mProximitySensor = sensorHelper.getSensor(Sensor.TYPE_PROXIMITY);
    }

    void updateState(boolean enabled) {
        if (enabled == mEnabled) {
            return;
        }
        mEnabled = enabled;

        if (enabled && mProximitySensor != null) {
            mSensorHelper.registerListener(mProximitySensor, this);
            return;
        }
        mSensorHelper.unregisterListener(this);
        /* Nothing is listening, so the last reading would go stale: start over next time. */
        mCovered = false;
    }

    boolean isCovered() {
        return mCovered;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        mCovered = event.values[0] < event.sensor.getMaximumRange();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
