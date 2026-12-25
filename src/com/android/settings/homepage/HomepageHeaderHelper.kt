/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.homepage

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.IContentProvider
import android.content.Intent
import android.graphics.Outline
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemProperties
import android.os.UserHandle
import android.provider.Settings
import android.util.ArrayMap
import android.util.Log
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.dashboard.profileselector.ProfileSelectDialog
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider
import com.android.settingslib.drawer.ActivityTile
import com.android.settingslib.drawer.SwitchesProvider.METHOD_GET_PROVIDER_ICON
import com.android.settingslib.drawer.Tile
import com.android.settingslib.drawer.TileUtils
import com.android.settingslib.drawer.TileUtils.META_DATA_PREFERENCE_ICON_URI
import com.android.settingslib.utils.ThreadUtils
import com.google.common.collect.Iterables

/** Binds the homepage header Google circle action and expressive device entry. */
object HomepageHeaderHelper {

    private const val TAG = "HomepageHeaderHelper"
    private const val KEY_MARKET_NAME_PROP = "ro.product.marketname"
    private const val META_DATA_KEY_INTENT_ACTION = "com.android.settings.intent.action"

    @JvmStatic
    fun bind(activity: SettingsHomepageActivity) {
        val googleIcon = activity.findViewById<ImageView>(R.id.homepage_google_icon)
        googleIcon?.apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
    }

    @JvmStatic
    fun bindDevicePreference(context: Context, preference: Preference) {
        preference.title = resolveDeviceName(context)
        val androidVersion = Build.VERSION.RELEASE_OR_PREVIEW_DISPLAY
        preference.summary = if (!androidVersion.isNullOrBlank()) {
            context.getString(R.string.homepage_device_android_format, androidVersion)
        } else {
            null
        }
    }

    @JvmStatic
    fun bindAccountTile(activity: SettingsHomepageActivity, tile: Tile) {
        val googleButton = activity.findViewById<View>(R.id.homepage_google_button) ?: return
        val googleIcon = activity.findViewById<ImageView>(R.id.homepage_google_icon) ?: return

        val title = tile.getTitle(activity)?.toString()?.takeIf { it.isNotBlank() }
        googleButton.contentDescription =
            title ?: activity.getString(R.string.homepage_google_description)
        googleButton.visibility = View.VISIBLE
        googleButton.setOnClickListener { launchTile(activity, tile) }

        if (googleIcon.drawable == null || googleButton.tag !== tile) {
            googleButton.tag = tile
            loadTileIcon(activity, tile, googleIcon)
        }
    }

    @JvmStatic
    fun clearAccountTile(activity: SettingsHomepageActivity) {
        val googleButton = activity.findViewById<View>(R.id.homepage_google_button) ?: return
        val googleIcon = activity.findViewById<ImageView>(R.id.homepage_google_icon)
        googleButton.tag = null
        googleIcon?.setImageDrawable(null)
        googleButton.visibility = View.GONE
        googleButton.setOnClickListener(null)
    }

    private fun resolveDeviceName(context: Context): String {
        val customName = Settings.Global.getString(
            context.contentResolver,
            Settings.Global.DEVICE_NAME,
        )
        if (!customName.isNullOrBlank()) {
            return customName
        }
        val marketName = SystemProperties.get(KEY_MARKET_NAME_PROP, "")
        if (!marketName.isNullOrBlank()) {
            return marketName
        }
        return Build.MODEL ?: context.getString(R.string.about_settings)
    }

    private fun loadTileIcon(
        activity: SettingsHomepageActivity,
        tile: Tile,
        target: ImageView,
    ) {
        val metaData = tile.metaData
        if (metaData != null && metaData.containsKey(META_DATA_PREFERENCE_ICON_URI)) {
            val appContext = activity.applicationContext ?: activity
            ThreadUtils.postOnBackgroundThread {
                val intent = tile.intent
                val packageName = when {
                    !intent.getPackage().isNullOrEmpty() -> intent.getPackage()
                    intent.component != null -> intent.component?.packageName
                    else -> null
                }
                val providerMap = ArrayMap<String, IContentProvider>()
                val uri = TileUtils.getCompleteUri(
                    tile,
                    META_DATA_PREFERENCE_ICON_URI,
                    METHOD_GET_PROVIDER_ICON,
                )
                val iconInfo = TileUtils.getIconFromUri(appContext, packageName, uri, providerMap)
                val isRawAvatar = iconInfo == null
                val icon: Icon? = if (iconInfo != null) {
                    Icon.createWithResource(iconInfo.first, iconInfo.second)
                } else {
                    TileUtils.getRawIconFromUri(appContext, uri, providerMap)
                }
                if (icon != null) {
                    applyIconAsync(activity, icon, target, isRawAvatar)
                }
            }
            return
        }

        val tileIcon = tile.getIcon(activity)
        if (tileIcon != null) {
            applyIconAsync(activity, tileIcon, target, isRawAvatar = false)
        }
    }

    private fun applyIconAsync(
        activity: SettingsHomepageActivity,
        icon: Icon,
        target: ImageView,
        isRawAvatar: Boolean,
    ) {
        icon.loadDrawableAsync(
            activity,
            { drawable ->
                if (!activity.isFinishing && !activity.isDestroyed && drawable != null) {
                    val pad = if (isRawAvatar) 0 else (4 * target.resources.displayMetrics.density).toInt()
                    target.setPadding(pad, pad, pad, pad)
                    target.scaleType = if (isRawAvatar) {
                        ImageView.ScaleType.CENTER_CROP
                    } else {
                        ImageView.ScaleType.FIT_CENTER
                    }
                    val rendered = if (isRawAvatar) {
                        drawable
                    } else {
                        drawable.mutate().apply {
                            setTint(
                                activity.getColor(
                                    com.android.settingslib.widget.theme.R.color
                                        .settingslib_materialColorOnSurface
                                )
                            )
                        }
                    }
                    target.setImageDrawable(rendered)
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    private fun launchTile(activity: SettingsHomepageActivity, tile: Tile) {
        val appContext = activity.applicationContext ?: activity
        val metrics = FeatureFactory.featureFactory.metricsFeatureProvider

        if (tile.hasPendingIntent()) {
            ProfileSelectDialog.updatePendingIntentsIfNeeded(appContext, tile)
            if (tile.pendingIntentMap.isEmpty()) {
                Log.w(TAG, "Cannot resolve pendingIntent for tile: ${tile.intent}")
                return
            }
            metrics.logSettingsTileClick(tile.getKey(appContext), SettingsEnums.DASHBOARD_SUMMARY)
            if (tile.pendingIntentMap.size == 1) {
                val pendingIntent = Iterables.getOnlyElement(tile.pendingIntentMap.values)
                try {
                    pendingIntent.send()
                } catch (e: PendingIntent.CanceledException) {
                    Log.w(TAG, "Failed executing pendingIntent: ${pendingIntent.intent}", e)
                }
                return
            }
            ProfileSelectDialog.show(
                activity.supportFragmentManager,
                tile,
                SettingsEnums.DASHBOARD_SUMMARY,
                null,
                null,
                null,
            )
            return
        }

        if (tile is ActivityTile) {
            val metaData = tile.metaData
            val fragmentClass = metaData?.getString(SettingsActivity.META_DATA_KEY_FRAGMENT_CLASS)
            if (!fragmentClass.isNullOrEmpty()) {
                ActivityEmbeddingRulesController.registerSubSettingsPairRule(activity, true)
                SubSettingLauncher(activity)
                    .setDestination(fragmentClass)
                    .setSourceMetricsCategory(SettingsEnums.DASHBOARD_SUMMARY)
                    .setIsSecondLayerPage(true)
                    .launch()
                return
            }

            val action = metaData?.getString(META_DATA_KEY_INTENT_ACTION)
            val intent = Intent(tile.intent).apply {
                putExtra(
                    MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY,
                    SettingsEnums.DASHBOARD_SUMMARY,
                )
                if (action != null) {
                    setAction(action)
                }
            }
            if (activity.packageManager.resolveActivity(intent, 0) == null) {
                Log.w(TAG, "Cannot resolve intent for tile: $intent")
                return
            }

            ActivityEmbeddingRulesController.registerTwoPanePairRuleForSettingsHome(
                appContext,
                ComponentName(tile.packageName, tile.componentName),
                action,
                true,
            )

            ProfileSelectDialog.updateUserHandlesIfNeeded(appContext, tile)
            val handles = tile.userHandle
            if (handles == null || tile.isPrimaryProfileOnly) {
                metrics.logStartedIntent(intent, SettingsEnums.DASHBOARD_SUMMARY)
                activity.startActivity(intent)
            } else if (handles.size == 1) {
                metrics.logStartedIntent(intent, SettingsEnums.DASHBOARD_SUMMARY)
                activity.startActivityAsUser(intent, handles[0])
            } else {
                val explicitUser = intent.getParcelableExtra(Intent.EXTRA_USER, UserHandle::class.java)
                if (explicitUser != null && handles.contains(explicitUser)) {
                    metrics.logStartedIntent(intent, SettingsEnums.DASHBOARD_SUMMARY)
                    activity.startActivityAsUser(intent, explicitUser)
                    return
                }
                metrics.logStartedIntent(intent, SettingsEnums.DASHBOARD_SUMMARY)
                ProfileSelectDialog.show(
                    activity.supportFragmentManager,
                    tile,
                    SettingsEnums.DASHBOARD_SUMMARY,
                    null,
                    null,
                    null,
                )
            }
        }
    }
}
