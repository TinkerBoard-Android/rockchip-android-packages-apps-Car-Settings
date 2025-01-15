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

import static com.android.car.settings.common.ActionButtonsPreference.ActionButtons;

import android.app.ActivityManager;
import android.car.drivingstate.CarUxRestrictions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.IPackageDataObserver;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Message;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;
import android.content.ContentResolver;
import android.provider.Settings;

import androidx.annotation.VisibleForTesting;
import androidx.loader.app.LoaderManager;

import com.android.car.settings.R;
import androidx.preference.PreferenceGroup;
import com.android.car.settings.common.ToggleButtonActionItem;
import com.android.car.settings.common.ActionButtonInfo;
import com.android.car.settings.common.ActionButtonsPreference;
import com.android.car.settings.common.GroupSelectionPreferenceController;
import com.android.car.settings.common.ConfirmationDialogFragment;
import com.android.car.settings.CarSettingsApplication;
import com.android.car.settings.common.FragmentController;
import com.android.car.settings.common.Logger;
import com.android.car.settings.common.PreferenceController;
import com.android.settingslib.RestrictedLockUtils;
import com.android.settingslib.RestrictedLockUtilsInternal;
import com.android.settingslib.applications.ApplicationsState;
import com.android.settingslib.applications.StorageStatsSource;
import com.android.car.settings.common.MultiActionPreference;
import com.android.car.settings.common.BaseActionItem;
import android.car.Car;
import android.car.Car.CarServiceLifecycleListener;
import android.car.media.CarAudioManager.CarVolumeCallback;
import android.car.CarNotConnectedException;
import android.car.drivingstate.CarUxRestrictions;
import android.car.media.CarAudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.util.SparseArray;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.preference.TwoStatePreference;
import android.os.SystemProperties;
import com.android.car.ui.preference.CarUiRadioButtonPreference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Arrays;


/**
 * Displays the action buttons to clear an applications cache and user data.
 */
public class EffectActionButtonsPreferenceController extends
        GroupSelectionPreferenceController {

    private static final Logger LOG = new Logger(
            EffectActionButtonsPreferenceController.class);
    private static final String TAG = "EffectActionButtonsPreferenceController";

    private final Handler mUiHandler;
    private CarAudioManager mCarAudioManager;
    private List<TwoStatePreference> mEffectEntries;
    private final UserManager mUserManager;

    public static final String effect_setting_key = "dsp_effect_key";
    public static final String default_key = "Custom";
    private String mSelectedKey = "Custom";
    public static final String[] EFFECT_TITLE_ARRAY = {"Custom", "Pop", "Jazz", "Classic", "Rock", "Vocal"};
    public static final String[] EFFECT_KEY_ARRAY = {"Custom", "Pop", "Jazz", "Classic", "Rock", "Vocal"};

    public enum DSPEffectMode {
        MODE_POP(0),
        MODE_JAZZ(1),
        MODE_CLASSIC(2),
        MODE_ROCK(3),
        MODE_VOCAL(4),
        MODE_CUSTOM(5);

        private final int value;

        DSPEffectMode(int value) {
            this.value = value;
        }

        public int getValue() {
            return this.value;
        }
    }

    public void createEffectEntries() {
        mEffectEntries = new ArrayList<>();
        for (int i = 0; i < EFFECT_TITLE_ARRAY.length; i++) {
            mEffectEntries.add(createEffectOption(i));
        }
    }

    public EffectActionButtonsPreferenceController(Context context,
            String preferenceKey, FragmentController fragmentController,
            CarUxRestrictions uxRestrictions) {
        super(context, preferenceKey, fragmentController, uxRestrictions);
        mUiHandler = new Handler(Looper.getMainLooper());
        mCarAudioManager = getCarAudioManager();
        createEffectEntries();
        mUserManager = UserManager.get(context);
    }

    @Override
    protected List<TwoStatePreference> getGroupPreferences() {
        return mEffectEntries;
    }

    private CarAudioManager getCarAudioManager() {
        return ((CarSettingsApplication) getContext().getApplicationContext())
                .getCarAudioManager();
    }

    public static int getEffectMode(String effect) {
        switch (effect) {
            case "Pop":
                return DSPEffectMode.MODE_POP.getValue();
            case "Jazz":
                return DSPEffectMode.MODE_JAZZ.getValue();
            case "Classic":
                return DSPEffectMode.MODE_CLASSIC.getValue();
            case "Rock":
                return DSPEffectMode.MODE_ROCK.getValue();
            case "Vocal":
                return DSPEffectMode.MODE_VOCAL.getValue();
            case "Custom":
                return DSPEffectMode.MODE_CUSTOM.getValue();
            default:
                throw new IllegalArgumentException("Unknown effect type: " + effect);
        }
    }

    protected void onCreateInternal() {
    }

    @Override
    public int getDefaultAvailabilityStatus() {
        return (mUserManager.isAdminUser() || mUserManager.isSystemUser()) ? AVAILABLE : DISABLED_FOR_PROFILE;
    }

    @Override
    protected void onStartInternal() {
        ContentResolver resolver = getContext().getContentResolver();
        String current_effect;
        if ("true".equals(SystemProperties.get("ro.fw.mu.headless_system_user"))) {
            current_effect = Settings.System.getStringForUser(resolver, effect_setting_key, UserHandle.MIN_SECONDARY_USER_ID);
        } else {
            current_effect = Settings.System.getStringForUser(resolver, effect_setting_key, UserHandle.myUserId());
        }

        mSelectedKey = current_effect;
        Log.d(TAG, " onStartInternal in curren effect "  + current_effect);
    }

    protected void handleSaveEffectSetting(String effect) {
        ContentResolver resolver = getContext().getContentResolver();
        if ("true".equals(SystemProperties.get("ro.fw.mu.headless_system_user"))) {
            Settings.System.putStringForUser(resolver, effect_setting_key, effect, UserHandle.MIN_SECONDARY_USER_ID);
        } else {
            Settings.System.putStringForUser(resolver, effect_setting_key, effect, UserHandle.myUserId());
        }

        Log.d(TAG, " save effect setting  " + effect);
    }

    @Override
    protected final boolean handleGroupItemSelected(TwoStatePreference preference) {
        String title = preference.getTitle().toString();
        mSelectedKey = preference.getKey();
        if (Arrays.asList(EFFECT_TITLE_ARRAY).contains(title)) {
            mCarAudioManager.setEffectMode(getEffectMode(title));
            handleSaveEffectSetting(title);
        }

        notifyCheckedKeyChanged();
        return true;
    }

    protected TwoStatePreference createEffectOption(int index) {
        CarUiRadioButtonPreference preference = new CarUiRadioButtonPreference(getContext());
        preference.setTitle(EFFECT_TITLE_ARRAY[index]);
        preference.setKey(EFFECT_KEY_ARRAY[index]);
        preference.setEnabled(true);
        return preference;
    }

    @Override
    protected final String getCurrentCheckedKey() {
        return mSelectedKey;
    }
}
