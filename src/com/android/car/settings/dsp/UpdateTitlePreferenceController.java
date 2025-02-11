/*
 * Copyright (C) 2019 The Android Open Source Project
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
import com.android.car.settings.R;
import androidx.preference.Preference;
import android.os.UserManager;
import android.provider.Settings;

import com.android.car.settings.common.PreferenceController;
import com.android.car.settings.common.FragmentController;

/**
 * Preference showing the application icon, title and version on the storage size application
 * details page.
 */
public class UpdateTitlePreferenceController extends PreferenceController<Preference> {

    private final UserManager mUserManager;
    public UpdateTitlePreferenceController(Context context,
            String preferenceKey, FragmentController fragmentController,
            CarUxRestrictions uxRestrictions) {
        super(context, preferenceKey, fragmentController, uxRestrictions);
        mUserManager = UserManager.get(context);
    }

    @Override
    protected Class<Preference> getPreferenceType() {
        return Preference.class;
    }

    @Override
    public int getDefaultAvailabilityStatus() {
        return (mUserManager.isAdminUser() || mUserManager.isSystemUser()) ? AVAILABLE : DISABLED_FOR_PROFILE;
    }

    @Override
    protected void updateState(Preference preference) {
        preference.setTitle(R.string.dsp_update_2118);
    }
}
