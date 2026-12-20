package com.google.android.settings.fuelgauge.batterysaver;

import android.content.Context;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settingslib.Utils;
import com.android.settingslib.widget.SliderPreference;

class BatterySaverSliderPreferenceController implements Preference.OnPreferenceChangeListener {
    private static final int MIN_SLIDER_VALUE = 4;
    private static final int MAX_SLIDER_VALUE = 15;
    private static final int STEP_PERCENT = 5;

    private final Context mContext;
    int mPercentage;
    SliderPreference mSliderPreference;

    BatterySaverSliderPreferenceController(Context context) {
        mContext = context;
        mSliderPreference = new SliderPreference(context);
        mSliderPreference.setOrder(50);
        mSliderPreference.setMax(MAX_SLIDER_VALUE);
        mSliderPreference.setMin(MIN_SLIDER_VALUE);
        mSliderPreference.setKey("battery_saver_seek_bar");
        mSliderPreference.setSliderIncrement(1);
        mSliderPreference.setTickVisible(false);
        mSliderPreference.setHapticFeedbackMode(1);
        mSliderPreference.setUpdatesContinuously(true);
        mSliderPreference.setOnPreferenceChangeListener(this);
    }

    void updateSliderPreference(
            PreferenceCategory preferenceCategory, String scheduleKey, int threshold) {
        if ("key_battery_saver_percentage".equals(scheduleKey)) {
            mSliderPreference.setValue(Math.max(threshold / STEP_PERCENT, MIN_SLIDER_VALUE));
            mPercentage = mSliderPreference.getValue() * STEP_PERCENT;
            mSliderPreference.setTitle(formatStateDescription());
            preferenceCategory.addPreference(mSliderPreference);
            return;
        }
        preferenceCategory.removePreference(mSliderPreference);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        int percentage = ((Integer) newValue) * STEP_PERCENT;
        if (percentage <= 0 || percentage == mPercentage) {
            return true;
        }
        mPercentage = percentage;
        Settings.Global.putInt(
                mContext.getContentResolver(),
                Settings.Global.LOW_POWER_MODE_TRIGGER_LEVEL,
                mPercentage);
        mSliderPreference.setTitle(formatStateDescription());
        return true;
    }

    private CharSequence formatStateDescription() {
        return mContext.getString(
                R.string.battery_saver_seekbar_title, Utils.formatPercentage(mPercentage));
    }
}
