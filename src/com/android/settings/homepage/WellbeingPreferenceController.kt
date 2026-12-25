/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.homepage

import android.content.Context

/**
 * Homepage preference controller for Digital Wellbeing.
 */
class WellbeingPreferenceController(context: Context, preferenceKey: String) :
    PackagePreferenceController(context, preferenceKey) {

    override fun getPackageName(): String = "com.google.android.apps.wellbeing"

    override fun getSettingsActivity(): String =
        "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity"
}
