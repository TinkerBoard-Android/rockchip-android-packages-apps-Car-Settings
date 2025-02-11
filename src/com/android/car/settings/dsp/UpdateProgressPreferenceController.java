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

import android.car.drivingstate.CarUxRestrictions;
import android.content.Context;
import android.content.res.Resources;
import android.icu.util.MeasureUnit;
import android.car.media.CarAudioManager;
import android.os.UserManager;
import android.car.media.CarUpdateDspCallback;
import android.util.Log;

import com.android.car.settings.R;
import com.android.car.settings.common.FragmentController;
import com.android.car.settings.common.Logger;
import com.android.car.settings.common.PreferenceController;
import com.android.car.settings.common.ProgressBarPreference;
import com.android.car.settings.CarSettingsApplication;


import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Controller which have the basic logic to determines the storage for different categories visible
 * in the storage preference screen.
 */
public class UpdateProgressPreferenceController extends
        PreferenceController<ProgressBarPreference> {

    private static final Logger LOG = new Logger(
            UpdateProgressPreferenceController.class);
    private static final String TAG = "UpdateProgressPreferenceController";

    private static final String MINI_LABEL = "0%";
    private static final String MAX_LABEL = "100%";
    private static final int PROGRESS_MAX = 100;
    private CarAudioManager mCarAudioManager;
    private final Executor mExecutor;
    private Context mContext;
    private final UserManager mUserManager;

    final CarUpdateDspCallback mCarUpdateDspCallback =
            new CarUpdateDspCallback() {
        @Override
        public void onDspUpdateProgress(int state, float progress) {
            updateCurrentDspUpdateProgress(state, progress);
        }

        @Override
        public void onDspVersionChanged(String version) {
            Log.d(TAG, "onDspVersionChanged version " + version);
        }
    };

    public void updateCurrentDspUpdateProgress(int state, float progress) {
        Log.d(TAG, "progress " + progress + " state " + state);
        int decimalPlaces = 2;
        String strProgress = String.format("%." + decimalPlaces + "f%%", progress);

        getPreference().setProgress((int)progress);
        getPreference().setTitle(strProgress);
    }

    public UpdateProgressPreferenceController(Context context, String preferenceKey,
            FragmentController fragmentController,
            CarUxRestrictions uxRestrictions) {
        super(context, preferenceKey, fragmentController, uxRestrictions);
        mContext = context;
        mCarAudioManager = getCarAudioManager();
        mExecutor = context.getMainExecutor();
        mCarAudioManager.registerCarDspUpdateProgressCallback(mExecutor,
                        mCarUpdateDspCallback);
        mUserManager = UserManager.get(context);
    }

    @Override
    protected Class<ProgressBarPreference> getPreferenceType() {
        return ProgressBarPreference.class;
    }

    @Override
    public int getDefaultAvailabilityStatus() {
        return (mUserManager.isAdminUser() || mUserManager.isSystemUser()) ? AVAILABLE : DISABLED_FOR_PROFILE;
    }

    @Override
    protected void onCreateInternal() {
        getPreference().setMax(PROGRESS_MAX);
        getPreference().setMinLabel(MINI_LABEL);
        getPreference().setMaxLabel(MAX_LABEL);
    }

    private CarAudioManager getCarAudioManager() {
        return ((CarSettingsApplication) getContext().getApplicationContext())
                .getCarAudioManager();
    }
}
