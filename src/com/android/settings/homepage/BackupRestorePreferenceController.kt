/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.homepage

import android.content.Context

/**
 * Homepage preference controller for GMS backup and restore settings.
 */
class BackupRestorePreferenceController(context: Context, preferenceKey: String) :
    PackagePreferenceController(context, preferenceKey) {

    override fun getPackageName(): String = "com.google.android.gms"

    override fun getSettingsActivity(): String =
        "com.google.android.gms.backup.component.BackupOrRestoreSettingsActivity"
}
