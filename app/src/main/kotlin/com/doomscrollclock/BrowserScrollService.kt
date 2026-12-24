package com.doomscrollclock

import android.accessibilityservice.AccessibilityService
import android.net.Uri
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

/** Optional, separately enabled browser integration. Never cache or log addresses. */
class BrowserScrollService : AccessibilityService() {
    private val sites = mapOf(
        "instagram.com" to "instagram", "youtube.com" to "youtube",
        "reddit.com" to "reddit", "snapchat.com" to "snapchat",
        "twitter.com" to "twitter", "x.com" to "twitter"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            !ScrollDetectorService.connected || !TrackingAccess.browserAllowed(this)) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.android.chrome" && pkg != "com.brave.browser") return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/url_bar")
            .firstOrNull { it.isVisibleToUser && !it.isFocused && !it.isPassword } ?: return
        val address = bar.text?.toString()?.trim() ?: return
        if (address.any { it.isWhitespace() }) return
        val uri = Uri.parse(if ("://" in address) address else "https://$address")
        if (uri.scheme !in listOf("http", "https") || uri.userInfo != null) return
        val host = uri.host?.lowercase() ?: return
        val key = sites.entries.firstOrNull { host == it.key || host.endsWith(".${it.key}") }?.value ?: return
        if (!TimerManager.isAppEnabled(key)) return
        val delta = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) abs(event.scrollDeltaY) else 0
        TimerManager.incrementScrollEvent(delta, key)
        OverlayManager.show()
        OverlayManager.scheduleHide()
    }

    override fun onInterrupt() = Unit
}
