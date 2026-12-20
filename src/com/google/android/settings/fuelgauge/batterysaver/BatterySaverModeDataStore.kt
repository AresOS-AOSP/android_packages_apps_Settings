package com.google.android.settings.fuelgauge.batterysaver

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.android.settingslib.datastore.AbstractKeyedDataObservable
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.metadata.PreferenceChangeReason

class BatterySaverModeDataStore(private val context: Context) :
    AbstractKeyedDataObservable<String>(), KeyValueStore {
    private var contentObserver: ContentObserver? = null
    private var isFlipendoAggressiveMode: Boolean = false
    private var isFlipendoEnabled: Boolean = false
    private val isFlipendoInstalled: Boolean = FlipendoUtils.isFlipendoInstalled(context)

    init {
        refreshFlipendoStates(false)
    }

    override fun contains(key: String): Boolean =
        key == KEY_BASIC_BATTERY_SAVER || key == KEY_EXTREME_BATTERY_SAVER

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getValue(key: String, valueType: Class<T>): T? {
        val result: Any? =
            when (key) {
                KEY_BASIC_BATTERY_SAVER -> !(isFlipendoAggressiveMode || isFlipendoEnabled)
                KEY_EXTREME_BATTERY_SAVER -> isFlipendoAggressiveMode || isFlipendoEnabled
                else -> null
            }
        return result as T?
    }

    override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) {
        if (value !is Boolean) {
            return
        }
        val updateFlipendoMode =
            when {
                key == KEY_BASIC_BATTERY_SAVER && !value -> 1
                key == KEY_EXTREME_BATTERY_SAVER && value -> 1
                key == KEY_BASIC_BATTERY_SAVER || key == KEY_EXTREME_BATTERY_SAVER -> 0
                else -> return
            }

        Log.i(TAG, "setValue ($key, $value) with $updateFlipendoMode")
        val bundle = Bundle().apply { putInt(UPDATE_FLIPENDO_MODE_KEY, updateFlipendoMode) }
        try {
            context.contentResolver.call(
                FlipendoUtils.FLIPENDO_STATE_AUTHORITY,
                UPDATE_FLIPENDO_MODE_METHOD,
                null,
                bundle,
            )
        } catch (e: Exception) {
            Log.e(TAG, "setValue failed", e)
        }
    }

    override fun onFirstObserverAdded() {
        if (!isFlipendoInstalled) {
            return
        }
        val observer =
            object : ContentObserver(HandlerExecutor.main) {
                override fun onChange(selfChange: Boolean) {
                    onChange(selfChange, null)
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    Log.i(TAG, "Flipendo state changed")
                    refreshFlipendoStates(true)
                }
            }
        contentObserver = observer
        context.contentResolver.registerContentObserver(
            FlipendoUtils.FLIPENDO_ENABLED_OBSERVABLE_URI,
            false,
            observer,
        )
    }

    override fun onLastObserverRemoved() {
        contentObserver?.let {
            context.contentResolver.unregisterContentObserver(it)
            contentObserver = null
        }
    }

    fun refreshFlipendoStates(notify: Boolean) {
        if (!isFlipendoInstalled) {
            return
        }
        val flipendoState = FlipendoUtils.getFlipendoState(context)
        isFlipendoAggressiveMode = flipendoState.first
        isFlipendoEnabled = flipendoState.second
        Log.i(TAG, "Flipendo aggressive=$isFlipendoAggressiveMode, enabled=$isFlipendoEnabled")
        if (notify && !isFlipendoAggressiveMode) {
            notifyChange(PreferenceChangeReason.VALUE)
        }
    }

    companion object {
        private const val TAG = "BatterySaverModeDataStore"
        const val KEY_BASIC_BATTERY_SAVER = "basic_battery_saver"
        const val KEY_EXTREME_BATTERY_SAVER = "extreme_battery_saver"
        private const val UPDATE_FLIPENDO_MODE_KEY = "update_flipendo_mode"
        private const val UPDATE_FLIPENDO_MODE_METHOD = "update_flipendo_mode_method"
    }
}
