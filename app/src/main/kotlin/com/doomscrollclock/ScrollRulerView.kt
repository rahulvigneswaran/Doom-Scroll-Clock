package com.doomscrollclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Fifty divisions between zero and the endpoint printed below the scale. */
class ScrollRulerView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val dp = resources.displayMetrics.density
    var fraction = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val span = width - 6 * dp
        val mid = height / 2f
        for (tick in 0..50) {
            val x = 3 * dp + span * tick / 50f
            val half = (if (tick % 5 == 0) 14 else 7) * dp
            ink.color = if (tick < fraction * 50) 0xFFFF8762.toInt() else 0xFF63716B.toInt()
            ink.strokeWidth = 2 * dp
            canvas.drawLine(x, mid - half, x, mid + half, ink)
        }
        ink.color = 0xFFFAFAF4.toInt()
        ink.strokeWidth = 4 * dp
        val marker = 3 * dp + span * fraction
        canvas.drawLine(marker, 3 * dp, marker, height - 3 * dp, ink)
    }
}
