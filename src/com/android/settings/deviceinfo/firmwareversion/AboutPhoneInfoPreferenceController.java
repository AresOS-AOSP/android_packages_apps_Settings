/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: GPL-3.0
 */

package com.android.settings.deviceinfo.firmwareversion;

import android.content.Context;
import android.view.View;

import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.widget.LayoutPreference;

/** Legacy XML preference controller that populates the About Phone hardware card. */
public class AboutPhoneInfoPreferenceController extends BasePreferenceController {

    public AboutPhoneInfoPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        LayoutPreference preference = screen.findPreference(getPreferenceKey());
        if (preference == null) {
            return;
        }
        View root = preference.findViewById(R.id.ares_phone_info_root);
        if (root != null) {
            DeviceSpecHelper.bindAsync(root);
        }
    }
}
