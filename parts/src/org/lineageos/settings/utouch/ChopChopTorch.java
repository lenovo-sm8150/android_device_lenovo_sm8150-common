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
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.text.TextUtils;
import android.util.Log;

/**
 * Toggles the flashlight on the "chop chop" gesture, using the chopchop gesture sensor that
 * Lenovo's modified Qualcomm sensor HAL runs in the sensor DSP.
 */
class ChopChopTorch implements SensorEventListener {

    private static final String TAG = "UtouchChopTorch";

    private static final String SENSOR_TYPE = "com.lenovo.sensor.chopchop";
    private static final long COOLDOWN_NS = 1_500_000_000L;

    private final SensorHelper mSensorHelper;
    private final CameraManager mCameraManager;
    private final ProximityGuard mProximityGuard;
    private final CameraManager.TorchCallback mTorchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (TextUtils.equals(cameraId, mRearCameraId)) {
                mTorchEnabled = enabled;
            }
        }

        @Override
        public void onTorchModeUnavailable(String cameraId) {
            if (TextUtils.equals(cameraId, mRearCameraId)) {
                mTorchEnabled = false;
            }
        }
    };

    private String mRearCameraId;
    private boolean mTorchCallbackRegistered;
    private boolean mTorchEnabled;
    private long mLastTriggerTime;
    private boolean mEnabled;

    ChopChopTorch(Context context, SensorHelper sensorHelper, ProximityGuard proximityGuard) {
        mSensorHelper = sensorHelper;
        mCameraManager = context.getSystemService(CameraManager.class);
        mProximityGuard = proximityGuard;
    }

    void updateState(boolean enabled) {
        if (enabled == mEnabled) {
            return;
        }
        mEnabled = enabled;
        mLastTriggerTime = 0;

        if (!enabled) {
            mSensorHelper.unregisterListener(this);
            if (mTorchCallbackRegistered) {
                mCameraManager.unregisterTorchCallback(mTorchCallback);
                mTorchCallbackRegistered = false;
            }
            return;
        }

        /*
         * The sensor is registered even when the camera cannot be enumerated yet: a provider
         * that is still coming up must not disable the gesture, and the lookup is retried for
         * every chop until it succeeds.
         */
        mSensorHelper.registerListener(mSensorHelper.getSensor(SENSOR_TYPE), this);
        ensureRearCamera();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        /* The HAL hardcodes 1.0f in values[0] when it detects a chop, and sends nothing else. */
        if (event.values[0] != 1.0f) {
            return;
        }
        if (mProximityGuard.isCovered()) {
            Log.d(TAG, "Proximity sensor covered, ignoring chop chop");
            return;
        }
        if (event.timestamp - mLastTriggerTime < COOLDOWN_NS) {
            return;
        }
        mLastTriggerTime = event.timestamp;
        toggleTorch();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /*
     * The camera provider can still be coming up when the service is created at boot, so the rear
     * camera is looked up when the gesture is enabled instead of once in the constructor, and
     * again on a chop for as long as the lookup fails.
     */
    private String findRearCameraId() {
        if (mCameraManager == null) {
            return null;
        }

        try {
            for (String cameraId : mCameraManager.getCameraIdList()) {
                final CameraCharacteristics characteristics =
                        mCameraManager.getCameraCharacteristics(cameraId);
                final Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return cameraId;
                }
            }
        } catch (CameraAccessException e) {
            Log.w(TAG, "Failed to find the rear camera", e);
        }
        return null;
    }

    /* Resolves the rear camera id on demand, so a gesture fired before the provider is up works. */
    private boolean ensureRearCamera() {
        if (mRearCameraId == null) {
            mRearCameraId = findRearCameraId();
        }
        if (mRearCameraId == null) {
            Log.w(TAG, "No rear camera available");
            return false;
        }
        if (!mTorchCallbackRegistered) {
            mCameraManager.registerTorchCallback(mTorchCallback, null);
            mTorchCallbackRegistered = true;
        }
        return true;
    }

    private void toggleTorch() {
        Log.d(TAG, "Chop chop detected");

        if (!ensureRearCamera()) {
            return;
        }

        final boolean enable = !mTorchEnabled;
        try {
            mCameraManager.setTorchMode(mRearCameraId, enable);
            mTorchEnabled = enable;
        } catch (CameraAccessException e) {
            if (e.getReason() == CameraAccessException.CAMERA_IN_USE) {
                /* Another client owns the camera, so the torch stays unclaimed until it lets go. */
                Log.d(TAG, "Camera in use, ignoring chop chop");
                return;
            }
            Log.w(TAG, "Failed to toggle the flashlight", e);
            return;
        }

        /* Only once the torch changed: a chop nothing acted on is not worth confirming. */
        mSensorHelper.vibrate();
    }
}
