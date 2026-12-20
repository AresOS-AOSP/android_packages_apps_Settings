package com.google.android.settings.fuelgauge.batterysaver

import android.content.Context
import com.android.settings.R
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsGlobalStore
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference

class BatterySaverRemindersPreference :
    SwitchPreference(
        KEY,
        R.string.low_power_mode_reminder_enabled_purpose,
        R.string.battery_saver_reminder_switch_title,
        R.string.battery_saver_reminder_switch_summary,
    ) {

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    override fun tags(context: Context) = arrayOf("battery_saver_reminders")

    override fun storage(context: Context): KeyValueStore =
        getBatterySaverRemindersDataStorage(context)

    override fun getReadPermissions(context: Context) = SettingsGlobalStore.getReadPermissions()

    override fun getWritePermissions(context: Context) = SettingsGlobalStore.getWritePermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermit(
        context: Context,
        value: Boolean?,
        callingPid: Int,
        callingUid: Int,
    ) = ReadWritePermit.ALLOW

    companion object {
        const val KEY = "low_power_mode_reminder_enabled"

        fun getBatterySaverRemindersDataStorage(context: Context): KeyValueStore {
            val store = SettingsGlobalStore.get(context)
            store.setDefaultValue(KEY, true)
            return store
        }
    }
}
