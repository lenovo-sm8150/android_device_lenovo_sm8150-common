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
import android.content.SharedPreferences;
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
public class FlipToSilence extends TelephonyCallback
        implements SensorEventListener, TelephonyCallback.CallStateListener {

    private static final String TAG = "UtouchFlipToSilence";

    /* Accelerometer Z reading that counts as facing down, and how long it must be held. */
    private static final float FACE_DOWN_THRESHOLD = -8.0f;
    private static final long FACE_DOWN_DEBOUNCE_NS = 300_000_000L;

    /*
     * The ringer mode is a system setting and outlives this process, but mSilenced does not: a
     * service killed between silencing a call and the call ending would leave the phone silent
     * with nothing left to undo it. The mode to go back to is persisted in a file of its own, so
     * that a settings reset does not take the record with it; its presence is the record.
     */
    private static final String PREFS_NAME = "utouch_flip";
    private static final String KEY_SAVED_MODE = "saved_ringer_mode";

    private final SensorHelper mSensorHelper;
    private final AudioManager mAudioManager;
    private final TelephonyManager mTelephonyManager;
    private final Executor mExecutor;
    private final SharedPreferences mPrefs;

    private boolean mRinging;
    private long mFaceDownSince;
    private int mSavedRingerMode = AudioManager.RINGER_MODE_NORMAL;
    private boolean mSilenced;
    private boolean mEnabled;

    FlipToSilence(Context context, SensorHelper sensorHelper) {
        mSensorHelper = sensorHelper;
        mAudioManager = context.getSystemService(AudioManager.class);
        mTelephonyManager = context.getSystemService(TelephonyManager.class);
        mExecutor = context.getMainExecutor();
        mPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        restorePersistedRinger(context);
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
            startRinging();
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

    /* A call is ringing, so watch the accelerometer until it is answered or missed. */
    private void startRinging() {
        mRinging = true;
        mFaceDownSince = 0;
        mSensorHelper.registerListener(
                mSensorHelper.getSensor(Sensor.TYPE_ACCELEROMETER), this);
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
        if (ringerMode == AudioManager.RINGER_MODE_SILENT || mSilenced) {
            return;
        }

        /*
         * Written and committed before the mode changes: a process killed in between then still
         * has a record to restore from, whereas muting first would leave nothing behind.
         */
        if (!mPrefs.edit().putInt(KEY_SAVED_MODE, ringerMode).commit()) {
            Log.w(TAG, "Failed to persist the ringer mode to restore, not silencing");
            return;
        }

        if (!setRingerMode(mAudioManager, AudioManager.RINGER_MODE_SILENT)) {
            mPrefs.edit().remove(KEY_SAVED_MODE).commit();
            return;
        }

        mSavedRingerMode = ringerMode;
        mSilenced = true;
        mSensorHelper.vibrate();
        Log.d(TAG, "Device is face down, silencing the call");
    }

    private void restoreRinger() {
        if (!mSilenced) {
            return;
        }
        mSilenced = false;
        undoSilence(mPrefs, mAudioManager, mSavedRingerMode);
    }

    /*
     * The ringer mode outlives this process, so a silence left behind when one died is undone
     * here. It is undone at boot too, where it may be the only place that runs: the gesture can
     * have been switched off since.
     */
    public static void restorePersistedRinger(Context context) {
        final SharedPreferences prefs =
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_SAVED_MODE)) {
            return;
        }
        undoSilence(prefs, context.getSystemService(AudioManager.class),
                prefs.getInt(KEY_SAVED_MODE, AudioManager.RINGER_MODE_NORMAL));
    }

    /*
     * Undoes a silence, dropping the record only once the ringer is back so that a failed attempt
     * is retried by the next start. Only a mode that is still silent is undone: anything else is
     * a mode the user chose afterwards.
     */
    private static void undoSilence(SharedPreferences prefs, AudioManager audioManager,
            int savedMode) {
        if (audioManager == null) {
            Log.w(TAG, "No audio manager to restore the ringer mode with");
            return;
        }

        final boolean silent =
                audioManager.getRingerMode() == AudioManager.RINGER_MODE_SILENT;
        if (silent && !setRingerMode(audioManager, savedMode)) {
            Log.w(TAG, "Failed to restore the ringer mode, keeping it for the next start");
            return;
        }
        prefs.edit().remove(KEY_SAVED_MODE).commit();
        if (silent) {
            Log.i(TAG, "Restored the ringer mode a silenced call changed");
        }
    }

    private static boolean setRingerMode(AudioManager audioManager, int ringerMode) {
        try {
            audioManager.setRingerMode(ringerMode);
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "Not allowed to change the ringer mode", e);
            return false;
        }
    }
}
