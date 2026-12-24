package com.doomscrollclock

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

object OverlayManager {

    private const val TAG = "DoomScrollClock"
    private const val HIDE_DELAY_MS = 1500L
    private const val ACHIEVEMENT_DISPLAY_MS = 4000L

    private lateinit var windowManager: WindowManager
    private lateinit var appContext: Context
    private var timerTextView: TextView? = null
    private var overlayView: GlowPillView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isShowing = false
    private var initialized = false
    private var achievementPending = false
    private var recentlyScrolled = false
    private val achievementQueue = ArrayDeque<FunFacts.Level>()

    // Timing and visibility are independent while an achievement is on screen.
    private val hideRunnable = Runnable {
        recentlyScrolled = false
        TimerManager.stopTicking()
        if (!achievementPending) removeOverlayView()
    }

    private val finishAchievementRunnable = Runnable {
        achievementPending = false
        if (achievementQueue.isNotEmpty()) {
            presentNextAchievement()
        } else {
            updateDisplay(TimerManager.getTotalSeconds())
            // Restore the compact counter, even if scrolling stopped during the card.
            if (!recentlyScrolled) {
                handler.removeCallbacks(hideRunnable)
                handler.postDelayed(hideRunnable, HIDE_DELAY_MS)
            }
        }
    }

    private class GlowPillView(ctx: Context) : FrameLayout(ctx) {

        private val density = ctx.resources.displayMetrics.density
        private val cornerRadius = 24 * density
        private val glowPad = (32 * density).toInt()

        private var glowAlpha = 0.45f

        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF8762")
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(36 * density, BlurMaskFilter.Blur.NORMAL)
        }
        private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(16 * density, BlurMaskFilter.Blur.NORMAL)
        }

        private val animator = ValueAnimator.ofFloat(0.45f, 1.0f).apply {
            duration = 1500
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { glowAlpha = it.animatedValue as Float; invalidate() }
        }

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            setWillNotDraw(false)
            setPadding(glowPad, glowPad, glowPad, glowPad)
        }

        fun startPulsing() {
            if (!animator.isRunning) animator.start()
        }

        fun stopPulsing() {
            animator.cancel()
            glowAlpha = 0.35f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val child = getChildAt(0) ?: return super.onDraw(canvas)
            val l = child.left.toFloat()
            val t = child.top.toFloat()
            val r = child.right.toFloat()
            val b = child.bottom.toFloat()
            val expand = 2 * density
            val outerRect = RectF(l - expand, t - expand, r + expand, b + expand)
            val pillRect = RectF(l, t, r, b)

            outerPaint.alpha = (glowAlpha * 0.85f * 255).toInt()
            canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, outerPaint)

            innerPaint.alpha = (glowAlpha * 0.70f * 255).toInt()
            canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, innerPaint)

            super.onDraw(canvas)
        }
    }

    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        overlayView = buildOverlayView()
        initialized = true
    }

    fun show() {
        if (!initialized) return
        if (isShowing) {
            TimerManager.startTicking()
            return
        }
        try {
            windowManager.addView(overlayView, buildLayoutParams())
            isShowing = true
            TimerManager.startTicking()
            overlayView?.startPulsing()
        } catch (e: Exception) {
            Log.w(TAG, "Could not add overlay view — SYSTEM_ALERT_WINDOW may not be granted", e)
        }
    }

    fun scheduleHide() {
        recentlyScrolled = true
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, HIDE_DELAY_MS)
    }

    fun showAchievement(level: FunFacts.Level) {
        if (!initialized) return
        achievementQueue.addLast(level)
        if (!achievementPending) presentNextAchievement()
    }

    private fun presentNextAchievement() {
        if (achievementQueue.isEmpty()) return
        val level = achievementQueue.removeFirst()
        achievementPending = true

        if (!isShowing) {
            try {
                windowManager.addView(overlayView, buildLayoutParams())
                isShowing = true
                overlayView?.startPulsing()
            } catch (e: Exception) {
                Log.w(TAG, "Could not show overlay for achievement", e)
                achievementPending = false
                achievementQueue.clear()
                return
            }
        }

        timerTextView?.apply {
            gravity = Gravity.CENTER
            text = "${level.emoji}  ${level.title}\n${TimerManager.formatSeconds(level.minSeconds)} · ${level.tagline}"
        }
        // The WRAP_CONTENT overlay expands to accommodate the multiline milestone.
        overlayView?.requestLayout()
        handler.removeCallbacks(finishAchievementRunnable)
        handler.postDelayed(finishAchievementRunnable, ACHIEVEMENT_DISPLAY_MS)
    }

    fun updateDisplay(@Suppress("UNUSED_PARAMETER") totalSeconds: Long) {
        // Timer ticks keep accumulating, but must not overwrite an achievement.
        if (achievementPending) return
        timerTextView?.text = if (TimerManager.getDisplayMode() == Prefs.DISPLAY_MODE_DISTANCE) {
            FunFacts.formatDistance(TimerManager.getScrollMetres())
        } else {
            TimerManager.getFormattedTime()
        }
    }

    fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        achievementPending = false
        recentlyScrolled = false
        achievementQueue.clear()
        TimerManager.stopTicking()
        if (isShowing) removeOverlayView()
        overlayView?.stopPulsing()
        initialized = false
        timerTextView = null
        overlayView = null
    }

    private fun removeOverlayView() {
        overlayView?.stopPulsing()
        try {
            windowManager.removeView(overlayView)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Overlay view already removed", e)
        }
        isShowing = false
        timerTextView?.text = TimerManager.getFormattedTime()
    }

    private fun buildOverlayView(): GlowPillView {
        val density = appContext.resources.displayMetrics.density
        val hPad = (14 * density).toInt()
        val vPad = (5 * density).toInt()
        val cornerRadius = 24 * density

        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            this.cornerRadius = cornerRadius
            setColor(0xF2151D1B.toInt())
        }

        val tv = TextView(appContext).apply {
            setPadding(hPad, vPad, hPad, vPad)
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 13f
            gravity = Gravity.CENTER
            maxWidth = (appContext.resources.displayMetrics.widthPixels - (80 * density).toInt())
                .coerceAtLeast((120 * density).toInt())
            typeface = Typeface.MONOSPACE
            text = "0s"
            setBackground(background)
        }

        return GlowPillView(appContext).also { wrapper ->
            wrapper.addView(tv)
            timerTextView = tv
        }
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams {
        val density = appContext.resources.displayMetrics.density
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (56 * density).toInt()
        }
    }
}
