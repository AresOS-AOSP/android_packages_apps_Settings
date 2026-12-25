/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: GPL-3.0
 */

package com.android.settings.deviceinfo.firmwareversion

import android.app.Activity
import android.app.ActivityManager
import android.app.settings.SettingsEnums
import android.app.usage.StorageStatsManager
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.FileUtils
import android.os.SystemProperties
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.view.Display
import android.view.View
import android.widget.TextView
import com.android.internal.os.PowerProfile
import com.android.settings.R
import com.android.settings.applications.ProcStatsData
import com.android.settings.applications.ProcessStatsBase
import com.android.settings.core.SubSettingLauncher
import com.android.settings.deviceinfo.hardwareinfo.HardwareInfoFragment
import com.android.settings.slices.Sliceable
import com.android.settingslib.fuelgauge.BatteryUtils
import com.android.settingslib.utils.ThreadUtils
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Loads and binds device hardware specifications for the About Phone info card. */
object DeviceSpecHelper {

    private val bindGeneration = AtomicInteger(0)

    data class DeviceSpecs(
        val deviceName: String?,
        val processor: String?,
        val memory: String?,
        val battery: String?,
        val screen: String?,
    ) {
        fun toClipboardText(context: Context): String = buildString {
            appendSpec(context.getString(R.string.ares_device_title), deviceName)
            appendSpec(context.getString(R.string.ares_processor_code_title), processor)
            appendSpec(context.getString(R.string.ares_memory_title), memory)
            appendSpec(context.getString(R.string.ares_battery_type_title), battery)
            appendSpec(context.getString(R.string.ares_screen_title), screen)
        }.trim()

        private fun StringBuilder.appendSpec(label: String, value: String?) {
            if (!value.isNullOrBlank()) {
                append(label).append(": ").append(value).append('\n')
            }
        }
    }

    @JvmStatic
    fun bindAsync(root: View) {
        val context = root.context
        val appContext = context.applicationContext ?: context
        val generation = bindGeneration.incrementAndGet()
        root.setTag(R.id.ares_phone_info_card, generation)

        // Bind fast properties synchronously to prevent layout flicker before async data arrives.
        bindRow(
            root.findViewById(R.id.device_title),
            root.findViewById(R.id.device_message),
            getDeviceName(appContext),
        )

        ThreadUtils.postOnBackgroundThread {
            val specs = loadSpecs(appContext)
            ThreadUtils.postOnMainThread {
                if (root.getTag(R.id.ares_phone_info_card) != generation) {
                    return@postOnMainThread
                }
                bindSpecs(root, specs)
                setupCardActions(root, specs)
            }
        }
    }

    private fun bindSpecs(root: View, specs: DeviceSpecs) {
        bindRow(
            root.findViewById(R.id.device_title),
            root.findViewById(R.id.device_message),
            specs.deviceName,
        )
        bindRow(
            root.findViewById(R.id.processor_code_title),
            root.findViewById(R.id.processor_code_message),
            specs.processor,
        )
        bindRow(
            root.findViewById(R.id.memory_title),
            root.findViewById(R.id.memory_message),
            specs.memory,
        )
        bindRow(
            root.findViewById(R.id.battery_type_title),
            root.findViewById(R.id.battery_type_message),
            specs.battery,
        )
        bindRow(
            root.findViewById(R.id.screen_title),
            root.findViewById(R.id.screen_message),
            specs.screen,
        )
    }

    private fun bindRow(titleView: TextView?, valueView: TextView?, value: String?) {
        if (titleView == null || valueView == null) return
        if (value.isNullOrBlank()) {
            titleView.visibility = View.GONE
            valueView.visibility = View.GONE
        } else {
            titleView.visibility = View.VISIBLE
            valueView.visibility = View.VISIBLE
            valueView.text = value
        }
    }

    private fun setupCardActions(root: View, specs: DeviceSpecs) {
        val card = root.findViewById<View>(R.id.ares_phone_info_card) ?: return
        val context = root.context

        card.setOnClickListener {
            try {
                if (context.resources.getBoolean(R.bool.config_show_device_model)) {
                    val launcher = SubSettingLauncher(context)
                        .setDestination(HardwareInfoFragment::class.java.name)
                        .setTitleRes(R.string.model_info)
                        .setSourceMetricsCategory(SettingsEnums.DEVICEINFO)
                    if (findActivity(context) == null) {
                        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    launcher.launch()
                }
            } catch (_: Exception) {
                // Ignore if target activity cannot be launched from this context.
            }
        }

        card.setOnLongClickListener {
            val text = specs.toClipboardText(context)
            if (text.isNotEmpty() && context.getSystemService(ClipboardManager::class.java) != null) {
                try {
                    Sliceable.setCopyContent(
                        context,
                        text,
                        context.getString(R.string.model_info),
                    )
                } catch (_: Exception) {
                    // Ignore clipboard failures in restricted contexts.
                }
            }
            true
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) {
                return current
            }
            current = current.baseContext
        }
        return null
    }

    private fun loadSpecs(context: Context): DeviceSpecs =
        DeviceSpecs(
            deviceName = getDeviceName(context),
            processor = getProcessorInfo(),
            memory = getMemoryInfo(context),
            battery = getBatteryCapacity(context),
            screen = getScreenInfo(context),
        )

    private val STANDARD_RAM_TIERS_GB = intArrayOf(1, 2, 3, 4, 6, 8, 12, 16, 24, 32)

    private fun getDeviceName(context: Context): String? {
        val baseName = getBaseDeviceName(context) ?: return null
        val codename = SystemProperties.get("ro.product.device")
            .trim()
            .ifEmpty { Build.DEVICE?.trim().orEmpty() }
        return if (codename.isNotEmpty() && !codename.equals(Build.UNKNOWN, ignoreCase = true)) {
            "$baseName | $codename"
        } else {
            baseName
        }
    }

    private fun getBaseDeviceName(context: Context): String? {
        val marketName = SystemProperties.get("ro.product.marketname").trim()
        if (marketName.isNotEmpty()) {
            return marketName
        }
        val deviceName = Settings.Global.getString(
            context.contentResolver,
            Settings.Global.DEVICE_NAME,
        )?.trim()
        if (!deviceName.isNullOrEmpty()) {
            return deviceName
        }
        return Build.MODEL?.takeIf { it.isNotBlank() }
    }

    private fun getProcessorInfo(): String? {
        val candidates = listOf(
            Build.SOC_MODEL,
            SystemProperties.get("ro.soc.model"),
            SystemProperties.get("ro.board.platform"),
            readCpuInfoHardware(),
            Build.HARDWARE,
        )
        return candidates
            .mapNotNull { it?.trim() }
            .firstOrNull { it.isNotEmpty() && !it.equals(Build.UNKNOWN, ignoreCase = true) }
    }

    private fun readCpuInfoHardware(): String? =
        try {
            File("/proc/cpuinfo").useLines { lines ->
                lines.firstOrNull { it.startsWith("Hardware") }
                    ?.substringAfter(':')
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }

    private fun getMemoryInfo(context: Context): String? {
        val storageBytes = getTotalStorageBytes(context)
        val ramBytes = getTotalRamBytes(context)

        val storageText = formatStorageSize(context, storageBytes)
        val ramText = formatRamSize(context, ramBytes)

        return when {
            storageText != null && ramText != null ->
                context.getString(R.string.ares_phone_info_memory_summary, storageText, ramText)
            storageText != null -> storageText
            ramText != null -> ramText
            else -> null
        }
    }

    private fun formatStorageSize(context: Context, bytes: Long): String? {
        if (bytes <= 0L) return null
        if (bytes >= 1_000_000_000_000L) {
            val tb = (bytes / 1_000_000_000_000.0).roundToInt()
            return "$tb TB"
        }
        if (bytes >= 1_000_000_000L) {
            val gb = (bytes / 1_000_000_000.0).roundToInt()
            return "$gb GB"
        }
        return Formatter.formatShortFileSize(context, bytes)
    }

    private fun formatRamSize(context: Context, bytes: Long): String? {
        if (bytes <= 0L) return null
        val gib = bytes / 1_073_741_824.0
        if (gib < 1.0) {
            return Formatter.formatShortFileSize(context, bytes)
        }
        val tierGb = STANDARD_RAM_TIERS_GB.firstOrNull { gib <= it } ?: ceil(gib).toInt()
        return "$tierGb GB"
    }

    private fun getTotalRamBytes(context: Context): Long {
        try {
            val procStatsData = ProcStatsData(context, false)
            procStatsData.setDuration(ProcessStatsBase.sDurations[0])
            procStatsData.refreshStats(true)
            val realTotalRam = procStatsData.memInfo.realTotalRam.toLong()
            if (realTotalRam > 0L) {
                return realTotalRam
            }
        } catch (_: Exception) {
            // Fall back to ActivityManager totalMem below.
        }
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return 0L
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        return memInfo.totalMem
    }

    private fun getTotalStorageBytes(context: Context): Long {
        val roundedBlockBytes = try {
            val blockBytes = context.getSystemService(StorageManager::class.java)
                ?.getInternalStorageBlockDeviceSize() ?: 0L
            if (blockBytes > 0L) FileUtils.roundStorageSize(blockBytes) else 0L
        } catch (_: Exception) {
            0L
        }

        val statsBytes = try {
            context.getSystemService(StorageStatsManager::class.java)
                ?.getTotalBytes(StorageManager.UUID_DEFAULT) ?: 0L
        } catch (_: Exception) {
            0L
        }

        return maxOf(roundedBlockBytes, statsBytes)
    }

    private fun getBatteryCapacity(context: Context): String? {
        var designCapacityUah = try {
            BatteryUtils.getBatteryIntent(context)
                ?.getIntExtra(BatteryManager.EXTRA_DESIGN_CAPACITY, -1)
                ?: -1
        } catch (_: Exception) {
            -1
        }
        if (designCapacityUah <= 0) {
            designCapacityUah = try {
                (PowerProfile(context).batteryCapacity * 1_000.0).toInt()
            } catch (_: Exception) {
                -1
            }
        }
        if (designCapacityUah <= 0) {
            return null
        }
        val designCapacityMah = designCapacityUah / 1_000
        return context.getString(R.string.battery_design_capacity_summary, designCapacityMah)
    }

    private fun getScreenInfo(context: Context): String? =
        try {
            val displayManager = context.getSystemService(DisplayManager::class.java)
            val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            val mode = display?.mode
            if (display == null || mode == null) {
                null
            } else {
                val width = min(mode.physicalWidth, mode.physicalHeight)
                val height = max(mode.physicalWidth, mode.physicalHeight)
                val maxRefreshRate = display.supportedModes
                    .filter {
                        it.physicalWidth == mode.physicalWidth &&
                            it.physicalHeight == mode.physicalHeight
                    }
                    .maxOfOrNull { it.refreshRate }
                    ?: mode.refreshRate
                val refreshRate = maxRefreshRate.roundToInt()
                if (width <= 0 || height <= 0 || refreshRate <= 0) {
                    null
                } else {
                    context.getString(
                        R.string.ares_phone_info_screen_summary,
                        width,
                        height,
                        refreshRate,
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
}
