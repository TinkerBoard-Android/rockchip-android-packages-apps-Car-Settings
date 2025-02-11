/*
 * Copyright (C) 2020 The Android Open Source Project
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
import android.provider.Settings;
import android.util.Log;


import androidx.annotation.VisibleForTesting;
import androidx.loader.app.LoaderManager;
import androidx.preference.PreferenceGroup;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import com.android.car.ui.preference.CarUiPreference;
import com.android.car.settings.R;
import com.android.car.settings.common.ToggleButtonActionItem;
import com.android.car.settings.common.ActionButtonInfo;
import com.android.car.settings.common.ActionButtonsPreference;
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
import android.car.media.CarAudioManager;
import android.car.media.CarUpdateDspCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Displays the action buttons to clear an applications cache and user data.
 */
public class UpdateActionButtonsPreferenceController extends
        PreferenceController<PreferenceGroup> {
    private static final Logger LOG = new Logger(
            UpdateActionButtonsPreferenceController.class);
    private static final String TAG = "UpdateActionButtonsPreferenceController";

    @VisibleForTesting
    static final String CONFIRM_GET_VERSION_DIALOG_TAG =
            "com.android.car.settings.dsp.ConfirmGetVersionDialog";

    @VisibleForTesting
    static final String CONFIRM_UPDATE_VERSION_DIALOG_TAG =
            "com.android.car.settings.dsp.ConfirmUpdateVersionDialog";

    private ActionButtonInfo mGetVersionButton;
    private ActionButtonsPreference mGetVersionActionButtonsPreference;
    private ActionButtonsPreference mUpdateVersionActionButtonsPreference;
    private ActionButtonInfo mUpdateButton;
    private Preference mGetVersionPreference;
    private Preference mUpdateStatusPreference;

    private CarAudioManager mCarAudioManager;
    private final Executor mExecutor;
    private Context mContext;

    private int mUserId;
    private float currentDspUpdateProgress;

    private final String VERSION_UNKNOW = "unkown version";
    private final String STATUS_UNKNOW = "idel status";
    private final UserManager mUserManager;


    public enum DspUpdateStatus {
        upgrade_state_idle(0, "Idle State"),
        upgrade_state_check_file_failed(1, "Check file Failed"),
        upgrade_state_check_hash_failed(2, "Check Hash Failed"),
        upgrade_state_check_boot_failed(3, "Check Boot Failed"),
        upgrade_state_download_hash_failed(4, "Download Hash Failed"),
        upgrade_state_download_failed(5, "Download Failed"),
        upgrade_state_check_file(6, "check file"),
        upgrade_state_download_bin(7, "Download Bin"),
        upgrade_state_download_fw(8, "Download Firmware"),
        upgrade_state_download_success(9, "Download Success");

        private final int value;
        private final String description;

        DspUpdateStatus(int value, String description) {
            this.value = value;
            this.description = description;
        }

        public int getValue() {
            return this.value;
        }

        public String getDescription() {
            return this.description;
        }

        public static String getStateString(int state) {
            for (DspUpdateStatus mode : DspUpdateStatus.values()) {
                if (mode.getValue() == state) {
                   return mode.getDescription();
                }
            }
            return "Unknown State";
        }
    }

    private final ConfirmationDialogFragment.ConfirmListener mConfirmGetVersionDialog =
            arguments -> initiateVersionInfo();

    private final ConfirmationDialogFragment.ConfirmListener mConfirmUpdateVersionDialog =
            arguments -> mUpdateButton.setEnabled(true);

    @VisibleForTesting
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

    public UpdateActionButtonsPreferenceController(Context context,
            String preferenceKey, FragmentController fragmentController,
            CarUxRestrictions uxRestrictions) {
        super(context, preferenceKey, fragmentController, uxRestrictions);
        mUserId = UserHandle.myUserId();
        mContext = context;
        mCarAudioManager = getCarAudioManager();
        currentDspUpdateProgress = 0;
        mExecutor = context.getMainExecutor();
        mCarAudioManager.registerCarDspUpdateProgressCallback(mExecutor,
                        mCarUpdateDspCallback);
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
    protected void onCreateInternal() {
        mGetVersionActionButtonsPreference = new ActionButtonsPreference(mContext);
        mGetVersionButton = mGetVersionActionButtonsPreference.getButton(ActionButtons.BUTTON1);

        mUpdateVersionActionButtonsPreference = new ActionButtonsPreference(mContext);
        mUpdateButton = mUpdateVersionActionButtonsPreference.getButton(ActionButtons.BUTTON2);
        mGetVersionPreference = createPreference(VERSION_UNKNOW);
        mUpdateStatusPreference = createPreference(STATUS_UNKNOW);

        getPreference().addPreference(mGetVersionActionButtonsPreference);
        getPreference().addPreference(mGetVersionPreference);
        getPreference().addPreference(mUpdateVersionActionButtonsPreference);
        getPreference().addPreference(mUpdateStatusPreference);

        ConfirmationDialogFragment.resetListeners(
                (ConfirmationDialogFragment) getFragmentController().findDialogByTag(
                        CONFIRM_GET_VERSION_DIALOG_TAG),
                mConfirmGetVersionDialog,
                /* rejectListener= */ null,
                /* neutralListener= */ null);
        ConfirmationDialogFragment.resetListeners(
                (ConfirmationDialogFragment) getFragmentController().findDialogByTag(
                        CONFIRM_UPDATE_VERSION_DIALOG_TAG),
                mConfirmUpdateVersionDialog,
                /* rejectListener= */ null,
                /* neutralListener= */ null);

        mGetVersionButton
                .setText(R.string.dsp_version_info_text)
            .setIcon(R.drawable.ic_ota_update_current)
                .setOnClickListener(i -> handleGetVersionClick())
                .setEnabled(true);
        mUpdateButton
                .setText(R.string.dsp_update_version_btn_text)
                .setIcon(R.drawable.ic_ota_update_stale)
                .setOnClickListener(i -> handleUpdateVersionClick())
                .setEnabled(true);
    }

    public void updateCurrentDspUpdateProgress(int state, float progress) {
        currentDspUpdateProgress = progress;
        String strStatus = DspUpdateStatus.getStateString(state);
        Log.d(TAG, " state " + strStatus);
        mUpdateStatusPreference.setTitle(strStatus);
    }

    private void handleUpdateVersionClick() {
        int mode = 0;
        mCarAudioManager.updateDsp(mode);
    }

    private void handleGetVersionClick() {
        String version = "unkown";
        version = mCarAudioManager.getDspVersion();
        Log.d(TAG, " version " + version);
        mGetVersionPreference.setTitle(version);
    }

    /*
     * Private method to handle clear message notification from observer when
     * the async operation from PackageManager is complete
     */
    private void processClearMsg(Message msg) {
        mGetVersionButton.setEnabled(true);
    }

    /*
     * Private method to initiate clearing user data when the user clicks the clear data
     * button for a system package
     */
    private void initiateVersionInfo() {
        mGetVersionButton.setEnabled(true);
    }

    private void showGetVersionSuccessDialog() {
        ConfirmationDialogFragment confirmGetVersionDialog =
                new ConfirmationDialogFragment.Builder(getContext())
                        .setTitle(R.string.dsp_version_info_text)
                        .setMessage(getContext().getString(R.string.dsp_get_versin_info_dlg_text))
                        .setPositiveButton(R.string.okay, mConfirmGetVersionDialog)
                        .build();
        getFragmentController().showDialog(confirmGetVersionDialog,
                CONFIRM_GET_VERSION_DIALOG_TAG);
    }

    private void showUpdateVersionDialog() {
        ConfirmationDialogFragment dialogFragment =
                new ConfirmationDialogFragment.Builder(getContext())
                        .setTitle(R.string.dsp_update_version_btn_text)
                        .setMessage(getContext().getString(R.string.dsp_update_version_dlg_text))
                        .setPositiveButton(R.string.okay, mConfirmUpdateVersionDialog)
                        .build();
        getFragmentController().showDialog(dialogFragment, CONFIRM_UPDATE_VERSION_DIALOG_TAG);
    }

    private Preference createPreference(String title) {
        CarUiPreference preference = new CarUiPreference(getContext());
        preference.setTitle(title);
        return preference;
    }

    private CarAudioManager getCarAudioManager() {
        return ((CarSettingsApplication) getContext().getApplicationContext())
                .getCarAudioManager();
    }
}