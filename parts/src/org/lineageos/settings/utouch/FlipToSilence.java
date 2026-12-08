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
import android.media.AudioManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.util.concurrent.Executor;

/**
 * Silences an incoming call when the device is placed face down and restores the previous ringer
 * mode once the call is answered or ends. The accelerometer is only listened to while a call is
 * ringing, so the gesture costs nothing the rest of the time.
 */
class FlipToSilence extends TelephonyCallback
        implements SensorEventListener, TelephonyCallback.CallStateListener {

    private static final String TAG = "UtouchFlipToSilence";

    /* Accelerometer Z reading that counts as facing down, and how long it must be held. */
    private static final float FACE_DOWN_THRESHOLD = -8.0f;
    private static final long FACE_DOWN_DEBOUNCE_NS = 300_000_000L;

    private final SensorHelper mSensorHelper;
    private final AudioManager mAudioManager;
    private final TelephonyManager mTelephonyManager;
    private final Executor mExecutor;

    private boolean mRinging;
    private long mFaceDownSince;
    private int mSavedRingerMode;
    private boolean mSilenced;
    private boolean mEnabled;

    FlipToSilence(Context context, SensorHelper sensorHelper) {
        mSensorHelper = sensorHelper;
        mAudioManager = context.getSystemService(AudioManager.class);
        mTelephonyManager = context.getSystemService(TelephonyManager.class);
        mExecutor = context.getMainExecutor();
    }

    void updateState(boolean enabled) {
        if (enabled == mEnabled) {
            return;
        }
        mEnabled = enabled;

        if (mTelephonyManager == null) {
            Log.w(TAG, "Telephony not available, gesture disabled");
            return;
        }

        if (enabled) {
            mTelephonyManager.registerTelephonyCallback(mExecutor, this);
        } else {
            mTelephonyManager.unregisterTelephonyCallback(this);
            endRinging();
        }
    }

    @Override
    public void onCallStateChanged(int state) {
        if (state == TelephonyManager.CALL_STATE_RINGING) {
            if (!mRinging) {
                mRinging = true;
                mFaceDownSince = 0;
                mSensorHelper.registerListener(
                        mSensorHelper.getSensor(Sensor.TYPE_ACCELEROMETER), this);
            }
        } else if (mRinging) {
            endRinging();
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.values[2] >= FACE_DOWN_THRESHOLD) {
            mFaceDownSince = 0;
            return;
        }

        if (mFaceDownSince == 0) {
            mFaceDownSince = event.timestamp;
        } else if (!mSilenced && event.timestamp - mFaceDownSince >= FACE_DOWN_DEBOUNCE_NS) {
            silenceRinger();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void endRinging() {
        mRinging = false;
        mFaceDownSince = 0;
        mSensorHelper.unregisterListener(this);
        restoreRinger();
    }

    private void silenceRinger() {
        if (mAudioManager == null) {
            return;
        }

        final int ringerMode = mAudioManager.getRingerMode();
        if (ringerMode != AudioManager.RINGER_MODE_SILENT
                && setRingerMode(AudioManager.RINGER_MODE_SILENT)) {
            mSavedRingerMode = ringerMode;
            mSilenced = true;
            mSensorHelper.vibrate();
            Log.d(TAG, "Device is face down, silencing the call");
        }
    }

    private void restoreRinger() {
        if (!mSilenced || mAudioManager == null) {
            return;
        }

        /* Only undo our own silence: a mode the user changed during the call is left alone. */
        if (mAudioManager.getRingerMode() == AudioManager.RINGER_MODE_SILENT) {
            setRingerMode(mSavedRingerMode);
        }
        mSilenced = false;
    }

    private boolean setRingerMode(int ringerMode) {
        try {
            mAudioManager.setRingerMode(ringerMode);
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "Not allowed to change the ringer mode", e);
            return false;
        }
    }
}
