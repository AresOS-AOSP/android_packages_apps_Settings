package com.google.android.settings.fuelgauge.batterysaver

import android.app.settings.SettingsEnums.ACTION_EXTREME_BATTERY_SAVER
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.metrics.PreferenceActionMetricsProvider
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.metadata.BooleanValuePreference
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.preference.PreferenceBinding
import com.android.settingslib.preference.forEachRecursively
import com.android.settingslib.widget.SelectorWithWidgetPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

abstract class BatterySaverModePreference(
    protected val dataStore: BatterySaverModeDataStore
) :
    BooleanValuePreference,
    PreferenceBinding,
    Preference.OnPreferenceClickListener,
    SelectorWithWidgetPreference.OnClickListener,
    PreferenceLifecycleProvider {

    override val supportsWrite = true

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermit(
        context: Context,
        value: Boolean?,
        callingPid: Int,
        callingUid: Int,
    ) = ReadWritePermit.ALLOW

    override fun onPreferenceClick(preference: Preference): Boolean = true

    override fun storage(context: Context): BatterySaverModeDataStore = dataStore

    override fun getReadPermissions(context: Context) = Permissions.EMPTY

    override fun getWritePermissions(context: Context) = Permissions.EMPTY

    override fun createWidget(context: Context): SelectorWithWidgetPreference =
        SelectorWithWidgetPreference(context)

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super<PreferenceBinding>.bind(preference, metadata)
        preference.isPersistent = false

        val selector = preference as SelectorWithWidgetPreference
        selector.isChecked = dataStore.getBoolean(key) == true
        selector.onPreferenceClickListener = this
        selector.setOnClickListener(this)
    }

    override fun onPause(context: PreferenceLifecycleContext) {
        context.findPreference<Preference>(key)?.isPersistent = true
    }

    override fun onRadioButtonClicked(emiter: SelectorWithWidgetPreference) {
        emiter.parent?.forEachRecursively { preference ->
            if (preference is SelectorWithWidgetPreference) {
                preference.isChecked = (preference == emiter)
            }
        }
    }
}

class BasicBatterySaverPreference(dataStore: BatterySaverModeDataStore) :
    BatterySaverModePreference(dataStore) {

    override val key: String
        get() = BatterySaverModeDataStore.KEY_BASIC_BATTERY_SAVER

    override val purpose: Int
        get() = R.string.basic_battery_saver_purpose

    override val title: Int
        get() = R.string.basic_battery_saver_title

    override val summary: Int
        get() = R.string.basic_battery_saver_summary
}

class ExtremeBatterySaverPreference(dataStore: BatterySaverModeDataStore) :
    BatterySaverModePreference(dataStore),
    PreferenceActionMetricsProvider,
    View.OnClickListener {

    override val preferenceActionMetrics: Int
        get() = ACTION_EXTREME_BATTERY_SAVER

    override val key: String
        get() = BatterySaverModeDataStore.KEY_EXTREME_BATTERY_SAVER

    override val purpose: Int
        get() = R.string.extreme_battery_saver_purpose

    override val title: Int
        get() = R.string.extreme_battery_saver_title

    override val summary: Int
        get() = R.string.extreme_battery_saver_summary

    override fun tags(context: Context) = arrayOf(KEY, "mustpass_set")

    override fun intent(context: Context): Intent =
        Intent("android.settings.batterysaver.flipendo")
            .setPackage(FlipendoUtils.FLIPENDO_PACKAGE_NAME)

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        (preference as SelectorWithWidgetPreference).setExtraWidgetOnClickListener(this)
    }

    override fun onClick(view: View) {
        try {
            val context = view.context
            context.startActivity(intent(context))
        } catch (e: Exception) {
            Log.e(TAG, "launch Flipendo failed", e)
        }
    }

    override fun onStart(context: PreferenceLifecycleContext) {
        dataStore.refreshFlipendoStates(true)
    }

    override fun onPause(context: PreferenceLifecycleContext) {
        super.onPause(context)
        persistBatterySaverMode(context)
    }

    private fun persistBatterySaverMode(context: PreferenceLifecycleContext) {
        val selector =
            context.findPreference<SelectorWithWidgetPreference>(KEY) ?: return
        val isChecked = selector.isChecked
        if (isChecked == dataStore.getBoolean(KEY)) {
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            Log.i(TAG, "Update $KEY to $isChecked")
            dataStore.setBoolean(KEY, isChecked)
        }
    }

    companion object {
        private const val TAG = "BatterySaverMode"
        const val KEY = BatterySaverModeDataStore.KEY_EXTREME_BATTERY_SAVER
    }
}
