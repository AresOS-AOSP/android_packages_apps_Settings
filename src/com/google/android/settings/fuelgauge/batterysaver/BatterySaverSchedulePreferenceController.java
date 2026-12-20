package com.google.android.settings.fuelgauge.batterysaver;

import android.content.Context;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.TwoStatePreference;

import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.fuelgauge.BatterySaverUtils;

public class BatterySaverSchedulePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {
    static final int DEFAULT_MIN_SCHEDULE_THRESHOLD = 20;
    static final int DEFAULT_THRESHOLD = 0;
    public static final String KEY_BATTERY_SAVER_SCHEDULE = "battery_saver_base_on_percentage";

    private PreferenceCategory mPreferenceCategory;
    BatterySaverSliderPreferenceController mSliderPreferenceController;
    private final int mThreshold;

    public BatterySaverSchedulePreferenceController(Context context, String key) {
        super(context, key);
        mSliderPreferenceController = new BatterySaverSliderPreferenceController(context);
        mThreshold =
                Settings.Global.getInt(
                        context.getContentResolver(), Settings.Global.LOW_POWER_MODE_TRIGGER_LEVEL, 0);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen preferenceScreen) {
        super.displayPreference(preferenceScreen);
        mPreferenceCategory = preferenceScreen.findPreference(getPreferenceKey());
        if (mPreferenceCategory != null) {
            initPreferences();
        }
    }

    private void initPreferences() {
        TwoStatePreference scheduleSwitch =
                mPreferenceCategory.findPreference(KEY_BATTERY_SAVER_SCHEDULE);
        if (scheduleSwitch != null) {
            scheduleSwitch.setOnPreferenceChangeListener(this);
            String scheduleKey = BatterySaverUtils.getBatterySaverScheduleKey(mContext);
            scheduleSwitch.setChecked(BatterySaverUtils.KEY_PERCENTAGE.equals(scheduleKey));
            mSliderPreferenceController.updateSliderPreference(
                    mPreferenceCategory, scheduleKey, mThreshold);
        }
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (!KEY_BATTERY_SAVER_SCHEDULE.equals(preference.getKey())) {
            return true;
        }
        boolean enabled = (Boolean) newValue;
        int threshold = enabled ? DEFAULT_MIN_SCHEDULE_THRESHOLD : DEFAULT_THRESHOLD;
        BatterySaverUtils.setBatterySaverScheduleMode(
                mContext, BatterySaverUtils.KEY_PERCENTAGE, threshold);
        mSliderPreferenceController.updateSliderPreference(
                mPreferenceCategory,
                enabled ? BatterySaverUtils.KEY_PERCENTAGE : BatterySaverUtils.KEY_NO_SCHEDULE,
                threshold);
        return true;
    }
}
