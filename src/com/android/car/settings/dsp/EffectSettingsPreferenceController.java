/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.car.settings.dsp;

import android.car.CarNotConnectedException;
import android.car.drivingstate.CarUxRestrictions;
import android.car.media.CarAudioManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.UserHandle;
import android.os.Looper;
import android.util.SparseArray;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.XmlRes;
import androidx.preference.PreferenceGroup;
import android.os.UserManager;
import android.content.ContentResolver;
import android.provider.Settings;
import android.os.SystemProperties;

import com.android.car.settings.CarSettingsApplication;
import com.android.car.settings.R;
import com.android.car.settings.common.FragmentController;
import com.android.car.settings.common.Logger;
import com.android.car.settings.common.PreferenceController;
import com.android.car.settings.common.SeekBarPreference;
import com.android.car.settings.enterprise.EnterpriseUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Business logic which parses car effect items into groups, creates a seek bar preference for each
 * group, and interfaces with the ringtone manager and audio manager.
 *
 * @see EffectSettingsRingtoneManager
 * @see android.car.media.CarAudioManager
 */
public class EffectSettingsPreferenceController extends PreferenceController<PreferenceGroup> {
    private static final Logger LOG = new Logger(EffectSettingsPreferenceController.class);
    private static final String TAG = "EffectSettingsPreferenceController";

    private static final int BALANCE_LR_INDEX = 3;
    private static final int BALANCE_BF_INDEX = 4;
    private static final String EFFECT_ID_KEY = "effect_id_key";
    private static final String[] EFFECT_TITLE_ARRAY = {"Bass", "Mid", "Treble", "LeftRightBalance", "BackFrontBalance"};
    private static  int[] EFFECT_CONFIG_ARRAY = {19, 19, 19, 19, 19};
    private static final int[] MAX_EFFECT_CONFIG = {38, 38, 38, 38, 38};
    private static final int[] MIN_EFFECT_CONFIG = {0, 0, 0, 0, 0};

    private final List<EffectSeekBarPreference> mEffectPreferences = new ArrayList<>();
    private final Handler mUiHandler;
    private final Executor mExecutor;
    private CarAudioManager mCarAudioManager;
    private Context mContext;
    private final UserManager mUserManager;


    public EffectSettingsPreferenceController(Context context, String preferenceKey,
            FragmentController fragmentController, CarUxRestrictions uxRestrictions) {
        super(context, preferenceKey, fragmentController, uxRestrictions);
        mUiHandler = new Handler(Looper.getMainLooper());
        mExecutor = context.getMainExecutor();

        mCarAudioManager = getCarAudioManager();
        if (mCarAudioManager != null) {
            cleanUpEffectPreferences();
            // Populates volume slider items from volume groups to UI.
            for (int effectIndex = 0; effectIndex < EFFECT_TITLE_ARRAY.length; effectIndex++) {
                EffectSeekBarPreference effectPreference = createEffectSeekBarPreference(effectIndex);
                mEffectPreferences.add(effectPreference);
            }
        }
        mContext = context;
        mUserManager = UserManager.get(context);
    }

    @Override
    protected Class<PreferenceGroup> getPreferenceType() {
        return PreferenceGroup.class;
    }

    @Override
    public int getDefaultAvailabilityStatus() {
        return (mUserManager.isAdminUser() || mUserManager.isSystemUser()) ? AVAILABLE : DISABLED_FOR_PROFILE;
    }

    @Override
    protected void onStartInternal() {
        if (mCarAudioManager == null) {
            mCarAudioManager = getCarAudioManager();
            if (mCarAudioManager != null) {
                cleanUpEffectPreferences();
                // Populates volume slider items from volume groups to UI.
                for (int effectIndex = 0; effectIndex < EFFECT_TITLE_ARRAY.length; effectIndex++) {
                    EffectSeekBarPreference effectPreference = createEffectSeekBarPreference(effectIndex);
                    mEffectPreferences.add(effectPreference);
                }
            }
        }
    }

    @Override
    protected void onPauseInternal() {
        cleanUpEffectPreferences();
        refreshUi();
    }

    /** Disconnect from car on stop. */
    @Override
    protected void onStopInternal() {
        cleanUpEffectPreferences();
    }

    /** Disconnect from car on destroy. */
    @Override
    protected void onDestroyInternal() {
    }

    @Override
    protected void updateState(PreferenceGroup preferenceGroup) {
        preferenceGroup.removeAll();
        for (SeekBarPreference preference : mEffectPreferences) {
            preferenceGroup.addPreference(preference);
        }
    }


    private EffectSeekBarPreference createEffectSeekBarPreference(int effectIndex) {
        EffectSeekBarPreference preference = new EffectSeekBarPreference(getContext());
        CarAudioManager carAudioManager = getCarAudioManager();
        ContentResolver resolver = getContext().getContentResolver();
        int effect_value = EFFECT_CONFIG_ARRAY[effectIndex];


        try {
            if ("true".equals(SystemProperties.get("ro.fw.mu.headless_system_user"))) {
                effect_value = Settings.System.getIntForUser(resolver, EFFECT_TITLE_ARRAY[effectIndex], UserHandle.MIN_SECONDARY_USER_ID);
            } else {
                effect_value = Settings.System.getIntForUser(resolver, EFFECT_TITLE_ARRAY[effectIndex], UserHandle.myUserId());
            }
        } catch (Settings.SettingNotFoundException e) {
            Log.e(TAG, "system setting not found for effect index: " + effectIndex, e);
        }

        preference.setTitle(EFFECT_TITLE_ARRAY[effectIndex]);
        preference.setValue(effect_value);
        preference.setMin(MIN_EFFECT_CONFIG[effectIndex]);
        preference.setMax(MAX_EFFECT_CONFIG[effectIndex]);
        preference.setContinuousUpdate(true);
        preference.setShowSeekBarValue(false);
        Bundle bundle = preference.getExtras();
        bundle.putInt(EFFECT_ID_KEY, effectIndex);
        preference.setOnPreferenceChangeListener((pref, newValue) -> {
            int prefEffectIndex = pref.getExtras().getInt(EFFECT_ID_KEY);
            int newEffectValue = (Integer) newValue;
            EFFECT_CONFIG_ARRAY[prefEffectIndex] = newEffectValue;
            float relativeValue = (float)(newEffectValue - (MAX_EFFECT_CONFIG[prefEffectIndex] / 2)) / (float)(MAX_EFFECT_CONFIG[prefEffectIndex] / 2);

            if (carAudioManager != null ) {
                if (prefEffectIndex == BALANCE_LR_INDEX) {
                     Log.d(TAG, " left right value :" + relativeValue);
                     mCarAudioManager.setBalanceTowardRight(relativeValue);
                } else if (prefEffectIndex == BALANCE_BF_INDEX) {
                     Log.d(TAG, " back front value :" + relativeValue);
                     mCarAudioManager.setFadeTowardFront(relativeValue);
                } else {
                    Log.d(TAG, " bass " + EFFECT_CONFIG_ARRAY[0] + " mid " + EFFECT_CONFIG_ARRAY[1] + " treble " + EFFECT_CONFIG_ARRAY[2]);
                    mCarAudioManager.setEffectConfig(EFFECT_CONFIG_ARRAY[0], EFFECT_CONFIG_ARRAY[1], EFFECT_CONFIG_ARRAY[2]);
                }

                if ("true".equals(SystemProperties.get("ro.fw.mu.headless_system_user"))) {
                    Settings.System.putIntForUser(resolver, EFFECT_TITLE_ARRAY[effectIndex], newEffectValue, UserHandle.MIN_SECONDARY_USER_ID);
                } else {
                    Settings.System.putIntForUser(resolver,EFFECT_TITLE_ARRAY[effectIndex], newEffectValue, UserHandle.myUserId());
                }
            }
            return true;
        });
        return preference;
    }

    private void cleanUpEffectPreferences() {
        mEffectPreferences.clear();
    }

    private CarAudioManager getCarAudioManager() {
        return ((CarSettingsApplication) getContext().getApplicationContext())
                .getCarAudioManager();
    }
}