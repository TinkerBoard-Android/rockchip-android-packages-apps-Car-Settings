/*
 * Copyright(C) 2025 Rockchip Electronics Co., Ltd. All rights reserved.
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

package com.android.car.settings.applications.specialaccess;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.AppGlobals;
import android.content.Context;
import android.content.pm.IPackageManager;
import android.content.pm.PackageManager;
import android.os.RemoteException;
import android.os.UserHandle;
import android.util.Log;

import com.android.internal.util.ArrayUtils;
import com.android.settingslib.applications.ApplicationsState;
import com.android.settingslib.applications.ApplicationsState.AppEntry;
import com.android.settingslib.applications.ApplicationsState.AppFilter;

import java.util.List;

/**
 * Retrieves information from {@link AppOpsManager} and {@link android.content.pm.PackageManager}
 * regarding {@link AppOpsManager#OP_MANAGE_EXTERNAL_STORAGE} and
 * {@link Manifest.permission#MANAGE_EXTERNAL_STORAGE}.
 */
public class AppStateManagerExternalStorageBridge implements AppEntryListManager.ExtraInfoBridge {

    private static final String TAG = AppStateManagerExternalStorageBridge.class.getSimpleName();

    private final IPackageManager mIpm;
    private final AppOpsManager mAppOpsManager;

    public AppStateManagerExternalStorageBridge(AppOpsManager appOpsManager, IPackageManager ipm) {
        mIpm = AppGlobals.getPackageManager();
        mAppOpsManager = appOpsManager;
    }

    @Override
    public void loadExtraInfo(List<ApplicationsState.AppEntry> entries) {
        for (ApplicationsState.AppEntry entry : entries) {
            entry.extraInfo = createManagerExternalStorageAppsStateFor(entry.info.packageName, entry.info.uid);
        }
    }

    private boolean hasRequestedAppOpPermission(String permission, String packageName, int userId) {
        try {
            String[] packages = mIpm.getAppOpPermissionPackages(permission, userId);
            return ArrayUtils.contains(packages, packageName);
        } catch (RemoteException exc) {
            Log.e(TAG, "PackageManager dead. Cannot get permission info");
            return false;
        }
    }

    private boolean hasPermission(String permission, int uid) {
        try {
            int result = mIpm.checkUidPermission(permission, uid);
            return result == PackageManager.PERMISSION_GRANTED;
        } catch (RemoteException e) {
            Log.e(TAG, "PackageManager dead. Cannot get permission info");
            return false;
        }
    }

    private int getAppOpMode(int appOpCode, int uid, String packageName) {
        return mAppOpsManager.checkOpNoThrow(appOpCode, uid, packageName);
    }

    public ManagerExternalStorageAppsState createManagerExternalStorageAppsStateFor(String packageName, int uid) {
        final ManagerExternalStorageAppsState appState = new ManagerExternalStorageAppsState();
        final int userId = UserHandle.getUserId(uid);
        appState.permissionRequested = hasRequestedAppOpPermission(
                Manifest.permission.MANAGE_EXTERNAL_STORAGE, packageName, userId);
        appState.appOpMode = getAppOpMode(AppOpsManager.OP_MANAGE_EXTERNAL_STORAGE, uid,
                packageName);
        return appState;
    }

    /**
     * Collection of information to be used as {@link AppEntry#extraInfo} objects
     */
    public static class ManagerExternalStorageAppsState {
        boolean permissionRequested;
        int appOpMode;

        public ManagerExternalStorageAppsState() {
            this.appOpMode = AppOpsManager.MODE_DEFAULT;
        }

        public boolean canManagerExternalStorageApps() {
            return appOpMode == AppOpsManager.MODE_ALLOWED;
        }

        public boolean isPotentialAppSource() {
            return appOpMode != AppOpsManager.MODE_DEFAULT || permissionRequested;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("[permissionRequested: " + permissionRequested);
            sb.append(", appOpMode: " + appOpMode);
            sb.append("]");
            return sb.toString();
        }
    }
}
