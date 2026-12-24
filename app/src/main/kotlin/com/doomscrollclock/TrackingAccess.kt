package com.doomscrollclock

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.appcompat.app.AlertDialog

object TrackingAccess {
    private const val CORE = "scroll_consent_v1"
    private const val WEB = "browser_consent_v1"

    private fun prefs(context: Context) =
        context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    fun allowed(context: Context) = prefs(context).getBoolean(CORE, false)
    fun browserAllowed(context: Context) = allowed(context) && prefs(context).getBoolean(WEB, false)

    fun enabled(context: Context): Boolean {
        if (!allowed(context)) return false
        val component = ComponentName(context, ScrollDetectorService::class.java)
        return context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.name == component.className &&
                it.resolveInfo.serviceInfo.packageName == component.packageName }
    }

    fun request(activity: Activity, browser: Boolean = false) {
        val message = if (browser) {
            """Optional Browser accessibility access can inspect the active window. On Chrome or Brave scrolls, Doom Scroll Clock checks the visible address bar to identify Instagram, YouTube, Reddit, Snapchat or X sites enabled in Settings.

Only the matched app and scroll measurement are counted. Addresses are processed on this device, never saved or sent. No page text or passwords are requested.

Stop browser tracking in Settings at any time. App tracking works without it. To continue, enable Doom Scroll Clock · Browser on the next screen."""
        } else {
            """Doom Scroll Clock uses Android Accessibility while other apps are open to detect scrolling in Instagram, YouTube, Reddit, Snapchat, TikTok and X. All six start enabled. You can turn off each in Settings.

It uses the app identifier, scroll timing and movement, plus YouTube content-change signals to estimate Shorts swipes. The app tracker cannot read window contents or control your phone.

Time, counts, estimated distance and milestones stay on this device. They power the floating clock and history. Only a summary you choose to share leaves the app.

Tap Stop in Settings to withdraw consent. To continue, enable Doom Scroll Clock on the next screen."""
        }
        AlertDialog.Builder(activity)
            .setTitle(if (browser) "Track browser scrolls?" else "Allow scroll tracking?")
            .setMessage(message)
            .setNegativeButton("Not now", null)
            .setPositiveButton("I agree") { _, _ ->
                prefs(activity).edit().putBoolean(if (browser) WEB else CORE, true).apply()
                activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.show()
    }

    fun stop(activity: Activity, browserOnly: Boolean = false) {
        val editor = prefs(activity).edit().remove(WEB)
        if (!browserOnly) editor.remove(CORE)
        editor.apply()
        activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}
