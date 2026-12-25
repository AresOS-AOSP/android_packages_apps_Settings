/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.homepage

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.activityembedding.ActivityEmbeddingRulesController
import com.android.settings.core.BasePreferenceController

/**
 * Base controller for homepage entries backed by an external package activity.
 */
abstract class PackagePreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey) {

    protected abstract fun getPackageName(): String

    protected abstract fun getSettingsActivity(): String

    private fun targetComponent(): ComponentName =
        ComponentName(getPackageName(), getSettingsActivity())

    private fun targetIntent(): Intent = Intent().setComponent(targetComponent())

    override fun getAvailabilityStatus(): Int {
        val resolveInfos = mContext.packageManager.queryIntentActivities(targetIntent(), 0)
        return if (resolveInfos.isNotEmpty()) AVAILABLE_UNSEARCHABLE else UNSUPPORTED_ON_DEVICE
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        ActivityEmbeddingRulesController.registerTwoPanePairRuleForSettingsHome(
            mContext,
            targetComponent(),
            /* secondaryIntentAction= */ null,
            /* clearTop= */ true,
        )
    }

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != preferenceKey) {
            return false
        }
        return try {
            preference.context.startActivity(targetIntent())
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
