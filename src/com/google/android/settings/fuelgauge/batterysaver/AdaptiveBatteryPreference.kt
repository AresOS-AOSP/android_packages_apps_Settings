package com.google.android.settings.fuelgauge.batterysaver

import android.app.settings.SettingsEnums.ACTION_ADAPTIVE_BATTERY
import android.content.Context
import com.android.settings.R
import com.android.settings.metrics.PreferenceActionMetricsProvider
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsGlobalStore
import com.android.settingslib.metadata.BooleanValuePreference
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.widget.MainSwitchPreferenceBinding

class AdaptiveBatteryPreference(
    private val dataStore: KeyValueStore
) : BooleanValuePreference,
    MainSwitchPreferenceBinding,
    PreferenceActionMetricsProvider,
    PreferenceAvailabilityProvider {

    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.adaptive_battery_management_enabled_purpose

    override val title: Int
        get() = R.string.adaptive_battery_switch_title

    override val supportsWrite = true

    override val preferenceActionMetrics: Int
        get() = ACTION_ADAPTIVE_BATTERY

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    override val availabilityDescription: String = "The device must support adaptive battery."

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context) =
        AdaptiveBatteryScreen.isAdaptiveBatteryAvailable(context)

    override fun tags(context: Context) = arrayOf("adaptive_battery")

    override fun storage(context: Context): KeyValueStore = dataStore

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
        const val KEY = "adaptive_battery_management_enabled"

        fun getAdaptiveBatteryDataStore(context: Context): KeyValueStore {
            val store = SettingsGlobalStore.get(context)
            store.setDefaultValue(KEY, true)
            return store
        }
    }
}
