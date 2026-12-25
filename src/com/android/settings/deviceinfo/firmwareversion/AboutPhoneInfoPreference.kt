/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: GPL-3.0
 */

package com.android.settings.deviceinfo.firmwareversion

import android.content.Context
import android.view.View
import androidx.preference.Preference
import com.android.settings.R
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.preference.PreferenceBinding
import com.android.settingslib.widget.LayoutPreference

/** Catalyst header card displaying a wallpaper device preview and hardware specs. */
class AboutPhoneInfoPreference : PreferenceMetadata, PreferenceBinding {

    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.my_device_info_pref_screen_purpose

    override val indexable: Boolean
        get() = false

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun createWidget(context: Context): Preference =
        LayoutPreference(context, R.layout.about_phone_info).apply {
            isSelectable = false
        }

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        val layoutPref = preference as? LayoutPreference ?: return
        val root: View = layoutPref.findViewById(R.id.ares_phone_info_root) ?: return
        DeviceSpecHelper.bindAsync(root)
    }

    companion object {
        const val KEY = "ares_phone_info"
    }
}
