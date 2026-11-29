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
import android.os.SystemProperties;

/**
 * Tracks whether the proximity sensor is covered, so a gesture can be ignored while the phone sits
 * in a pocket or bag. It stays registered for as long as either guarded gesture is enabled, so the
 * state is already known when a gesture fires instead of only being sampled on demand.
 */
class ProximityGuard implements SensorEventListener {

    /*
     * On a device whose proximity sensor sits behind a sliding screen, the sensor is covered for
     * as long as the slider is closed and reports "near" continuously. The readings then say
     * nothing about pockets, so they must not block the gestures; the slider handler publishes
     * the state. Devices without a slider never set the property and keep the old behaviour.
     */
    private static final String PROP_SLIDER_CLOSED = "persist.sys.slider_closed";

    private final SensorHelper mSensorHelper;

    private boolean mCovered;
    private boolean mEnabled;

    ProximityGuard(SensorHelper sensorHelper) {
        mSensorHelper = sensorHelper;
    }

    void updateState(boolean enabled) {
        if (enabled == mEnabled) {
            return;
        }
        mEnabled = enabled;

        if (enabled) {
            mSensorHelper.registerListener(mSensorHelper.getSensor(Sensor.TYPE_PROXIMITY), this);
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
        mCovered = !isSliderClosed() && event.values[0] < event.sensor.getMaximumRange();
    }

    private static boolean isSliderClosed() {
        return "1".equals(SystemProperties.get(PROP_SLIDER_CLOSED, "0"));
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
