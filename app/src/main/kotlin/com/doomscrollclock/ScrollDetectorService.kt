package com.doomscrollclock

import android.accessibilityservice.AccessibilityService
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

class ScrollDetectorService : AccessibilityService() {

    companion object {
        private const val TAG = "DoomScrollClock"
        var connected = false
            private set
        private const val YOUTUBE_DEBOUNCE_MS = 400L
        private val PACKAGE_TO_KEY = mapOf(
            "com.instagram.android" to "instagram",
            "com.google.android.youtube" to "youtube",
            "com.reddit.frontpage" to "reddit",
            "com.snapchat.android" to "snapchat",
            "com.zhiliaoapp.musically" to "tiktok",
            "com.twitter.android" to "twitter"
        )
    }

    private val midnightReceiver = MidnightResetReceiver()
    private var alarmManager: AlarmManager? = null
    private var lastYoutubeContentChangeMs = 0L
    override fun onServiceConnected() {
        try {
            TimerManager.init(applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "TimerManager init failed", e)
        }
        try {
            OverlayManager.init(applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "OverlayManager init failed", e)
        }
        try {
            NotificationHelper.init(applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "NotificationHelper init failed", e)
        }
        try {
            alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            scheduleMidnightAlarm()
        } catch (e: Exception) {
            Log.e(TAG, "Midnight alarm setup failed", e)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    midnightReceiver,
                    IntentFilter(Intent.ACTION_DATE_CHANGED),
                    RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(midnightReceiver, IntentFilter(Intent.ACTION_DATE_CHANGED))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register midnight receiver", e)
        }

        connected = true
        TimerManager.achievementListener = { level ->
            OverlayManager.showAchievement(level)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected || !TrackingAccess.allowed(this)) return
        val pkg = event.packageName?.toString() ?: return
        try {
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                    // YouTube Shorts swipe-navigation doesn't fire TYPE_VIEW_SCROLLED,
                    // so we use content changes debounced at 400ms as a proxy.
                    if (pkg == "com.google.android.youtube" && isPackageEnabled(pkg)) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastYoutubeContentChangeMs > YOUTUBE_DEBOUNCE_MS) {
                            lastYoutubeContentChangeMs = now
                            TimerManager.incrementScrollEvent(0, "youtube")
                            OverlayManager.show()
                            OverlayManager.scheduleHide()
                        }
                    }
                }
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                    val deltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        abs(event.scrollDeltaY)
                    } else 0

                    if (pkg in PACKAGE_TO_KEY && isPackageEnabled(pkg)) {
                        val appKey = PACKAGE_TO_KEY[pkg] ?: ""
                        TimerManager.incrementScrollEvent(deltaY, appKey)
                        OverlayManager.show()
                        OverlayManager.scheduleHide()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling scroll event", e)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent): Boolean {
        connected = false
        TimerManager.achievementListener = null
        try {
            unregisterReceiver(midnightReceiver)
        } catch (e: Exception) {
            // Not registered or already unregistered
        }
        alarmManager?.cancel(buildMidnightPendingIntent())
        OverlayManager.cleanup()
        NotificationHelper.cleanup()
        TimerManager.stopTicking()
        return super.onUnbind(intent)
    }

    private fun isPackageEnabled(pkg: String): Boolean {
        val key = PACKAGE_TO_KEY[pkg] ?: return true
        return TimerManager.isAppEnabled(key)
    }

    private fun scheduleMidnightAlarm() {
        val am = alarmManager ?: return
        val pendingIntent = buildMidnightPendingIntent()
        val midnight = nextMidnightMillis()
        am.setWindow(AlarmManager.RTC_WAKEUP, midnight, 10 * 60 * 1000L, pendingIntent)
    }

    private fun buildMidnightPendingIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            this, 0,
            Intent(this, MidnightResetReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun nextMidnightMillis(): Long =
        LocalDate.now().plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
}
