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


import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Parcel;
import android.os.Parcelable;
import android.view.View.BaseSavedState;

import com.android.car.settings.common.SeekBarPreference;

final class EffectSeekBarPreference extends SeekBarPreference {
    private Drawable mMutedIcon;
    private Drawable mUnMutedIcon;
    private boolean mIsMuted = false;

    EffectSeekBarPreference(Context context) {
        super(context);
    }

    Drawable getUnMutedIcon() {
        return mUnMutedIcon;
    }

    void setUnMutedIcon(Drawable unMutedIcon) {
        mUnMutedIcon = unMutedIcon;
        if (mIsMuted) {
            return;
        }
        setIcon(unMutedIcon);
    }

    Drawable getMutedIcon() {
        return mMutedIcon;
    }

    void setMutedIcon(Drawable mutedIcon) {
        mMutedIcon = mutedIcon;
        if (!mIsMuted) {
            return;
        }
        setIcon(mutedIcon);
    }

    void setIsMuted(boolean isMuted) {
        mIsMuted = isMuted;
        if (isMuted) {
            setIcon(mMutedIcon);
        } else {
            setIcon(mUnMutedIcon);
        }
    }

    public boolean isMuted() {
        return mIsMuted;
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        final Parcelable superState = super.onSaveInstanceState();
        if (isPersistent()) {
            // No need to save instance state since it's persistent
            return superState;
        }

        // Save the instance state
        final SavedEffectState myState = new SavedEffectState(superState);
        myState.setIsMuted(mIsMuted);
        return myState;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable state) {
        if (!state.getClass().equals(SavedEffectState.class)) {
            // Didn't save state for us in onSaveInstanceState
            super.onRestoreInstanceState(state);
            return;
        }

        // Restore the instance state
        SavedEffectState myState = (SavedEffectState) state;
        super.onRestoreInstanceState(myState.getSuperState());
        setIsMuted(myState.isMuted());
        notifyChanged();
    }

    /**
     * SavedEffectState, a subclass of {@link BaseSavedState}, will store the state
     * of Effect seek bar preferences, a subclass of SeekBarPreference.
     * <p>
     * It is important to always call through to super methods.
     */
    public static class SavedEffectState extends BaseSavedState {

        private boolean mIsMuted;

        public boolean isMuted() {
            return mIsMuted;
        }

        public void setIsMuted(boolean muted) {
            mIsMuted = muted;
        }

        SavedEffectState(Parcel source) {
            super(source);

            mIsMuted = source.readBoolean();
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            super.writeToParcel(dest, flags);

            dest.writeBoolean(mIsMuted);
        }

        private SavedEffectState(Parcelable superState) {
            super(superState);
        }

        @SuppressWarnings("unused")
        public static final Parcelable.Creator<SavedEffectState> CREATOR =
                new Parcelable.Creator<SavedEffectState>() {
                    @Override
                    public SavedEffectState createFromParcel(Parcel in) {
                        return new SavedEffectState(in);
                    }

                    @Override
                    public SavedEffectState[] newArray(int size) {
                        return new SavedEffectState[size];
                    }
                };
    }
}
