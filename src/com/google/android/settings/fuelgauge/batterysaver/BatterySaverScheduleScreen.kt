package com.google.android.settings.fuelgauge.batterysaver

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.fragment.app.Fragment
import com.android.settings.CatalystSettingsActivity
import com.android.settings.R
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.utils.makeLaunchIntent
import com.android.settingslib.metadata.PreferenceCategory
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import kotlinx.coroutines.CoroutineScope

@ProvidePreferenceScreen(BatterySaverScheduleScreen.KEY)
class BatterySaverScheduleScreen : PreferenceScreenMixin {
    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.battery_saver_schedule_purpose

    override val title: Int
        get() = R.string.battery_schedule_title

    override val summary: Int
        get() = R.string.battery_schedule_summary

    override val keywords: Int
        get() = R.string.keywords_battery_saver_schedule

    override fun getMetricsCategory() = SettingsEnums.FUELGAUGE_BATTERY_SAVER_SCHEDULE

    override val highlightMenuKey: Int
        get() = R.string.menu_key_battery

    override fun fragmentClass(): Class<out Fragment>? =
        BatterySaverScheduleAndRemindersSettings::class.java

    override fun hasCompleteHierarchy() = false

    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            +PreferenceCategory(
                key = "battery_saver_reminder_entry",
                purpose = R.string.battery_saver_reminder_entry_purpose,
                title = R.string.battery_saver_reminder_category,
            ) order 90 +=
                {
                    +BatterySaverRemindersPreference()
                }
        }

    override fun getLaunchIntent(context: Context, metadata: PreferenceMetadata?) =
        makeLaunchIntent(context, BatterySaverScheduleTrampoline::class.java, metadata?.key)

    companion object {
        const val KEY = "battery_saver_schedule"
    }
}

class BatterySaverScheduleTrampoline :
    CatalystSettingsActivity(
        BatterySaverScheduleScreen.KEY,
        BatterySaverScheduleAndRemindersSettings::class.java,
    )
