package com.doomscrollclock

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.doomscrollclock.databinding.FragmentStatsBinding
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class StatsFragment : Fragment() {

    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private var isTimeMode = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toggleMode.check(R.id.btn_mode_time)
        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                isTimeMode = checkedId == R.id.btn_mode_time
                loadData()
            }
        }
    }

    private val refreshAfterOverlay = Runnable { loadData() }

    override fun onResume() {
        super.onResume()
        loadData()
        // A final scroll can still be ticking during the overlay's 1.5-second grace period.
        binding.root.postDelayed(refreshAfterOverlay, 2000L)
    }

    override fun onPause() {
        binding.root.removeCallbacks(refreshAfterOverlay)
        super.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun loadData() {
        binding.tvDate.text = LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEE, MMM d")).uppercase()

        updateDisplay()
        updateWeeklyChart()
    }

    private fun updateDisplay() {
        val totalSecs = TimerManager.getTotalSeconds()
        val metres = TimerManager.getScrollMetres()
        val history = TimerManager.getHistory()
        val weeklyMax = history.maxOfOrNull { it.seconds }?.coerceAtLeast(1L) ?: 1L
        val level = FunFacts.getDailyLevel(totalSecs)
        val levelProgress = FunFacts.getDailyLevelProgress(totalSecs)
        val minsToNext = FunFacts.getMinutesToNextLevel(totalSecs)

        binding.tvLevelBadge.text = "${level.emoji} ${level.title}"
        val time = TimerManager.formatSeconds(totalSecs)
        val distance = FunFacts.formatDistance(metres)
        binding.metricLabel.text = if (isTimeMode) "SCROLL TIME  /  HR : MIN" else "ESTIMATED DISTANCE"
        if (isTimeMode) {
            binding.reading.text = "%02d:%02d".format(totalSecs / 3600, totalSecs / 60 % 60)
            binding.reading.contentDescription = time
            binding.ruler.fraction = totalSecs.toFloat() / weeklyMax
            binding.scaleCaption.text = when {
                history.all { it.seconds == 0L } -> "No scrolling in the last 7 days"
                totalSecs in 1L..59L -> "$time today · 7-day high ${TimerManager.formatSeconds(weeklyMax)}"
                else -> "7-day high · ${TimerManager.formatSeconds(weeklyMax)}"
            }
        } else {
            // Next power of ten gives the ruler a round endpoint without implying a goal.
            var end = 1.0
            while (end < metres && end.isFinite()) end *= 10
            binding.reading.text = distance
            binding.reading.contentDescription = null
            binding.ruler.fraction = (metres / end).toFloat()
            val unit = if (end >= 1000) "${(end / 1000).toLong()} km" else "${end.toLong()} m"
            binding.scaleCaption.text = "Scale · 0 – $unit"
        }

        // Level progress bar
        binding.progressLevel.progress = (levelProgress * 100).toInt()
        if (minsToNext > 0) {
            binding.tvMinToNext.text = getString(R.string.min_to_next_level, minsToNext)
            binding.tvMinToNext.visibility = View.VISIBLE
        } else {
            binding.tvMinToNext.visibility = View.GONE
        }

        // Mini stat pills
        binding.tvScrollEvents.text = TimerManager.getScrollEvents().toString()
        binding.tvHeroSecondary.text = if (isTimeMode) distance else time
        binding.tvHeroSecondaryLabel.text = if (isTimeMode) "Est. distance" else "Scroll time"
        binding.appMetric.text = if (isTimeMode) "Scrolls today" else "Estimated distance today"
        updatePerAppBars()

        val fact = if (isTimeMode) {
            FunFacts.getTimeFact(totalSecs)?.let { "${it.emoji}  ${it.text}" }
        } else {
            FunFacts.getDistanceFact(metres)?.let { "${it.emoji}  ${it.text}" }
        }
        binding.fact.visibility = if (fact == null) View.GONE else View.VISIBLE
        binding.fact.text = fact

        // Weekly total label
        val weekTotal = history.sumOf { it.seconds }
        binding.tvWeeklyTotal.text = TimerManager.formatSeconds(weekTotal)
    }

    private fun updateWeeklyChart() {
        val history = TimerManager.getHistory()
        val bars = history.map { day ->
            val label = try {
                LocalDate.parse(day.date).format(DateTimeFormatter.ofPattern("EEE")).take(2)
            } catch (_: Exception) { "?" }
            HistoryChartView.Bar(label, day.seconds, day.date == LocalDate.now().toString())
        }
        binding.historyChart.setData(bars)
        binding.historyChart.contentDescription = bars.joinToString { "${it.label} ${TimerManager.formatSeconds(it.seconds)}" }
    }

    private fun updatePerAppBars() {
        val container = binding.containerAppBars
        container.removeAllViews()
        val appEvents = TimerManager.getAppEvents()
        val appMetres = TimerManager.getAppMetres()

        val appNames = mapOf(
            "instagram" to "Instagram",
            "youtube" to "YouTube",
            "reddit" to "Reddit",
            "snapchat" to "Snapchat",
            "tiktok" to "TikTok",
            "twitter" to "Twitter"
        )
        val appColors = mapOf(
            "instagram" to "#BB3914",
            "youtube" to "#C03922",
            "reddit" to "#F09E54",
            "snapchat" to "#16705A",
            "tiktok" to "#357266",
            "twitter" to "#357266"
        )

        // Build a unified numeric map for display regardless of mode
        val data: List<Pair<String, Double>> = if (isTimeMode) {
            appEvents.entries.sortedByDescending { it.value }.map { it.key to it.value.toDouble() }
        } else {
            appMetres.entries.sortedByDescending { it.value }.map { it.key to it.value }
        }

        if (data.isEmpty()) {
            val empty = TextView(requireContext())
            empty.text = "No scrolls recorded today."
            empty.textSize = 13f
            empty.setTextColor(Color.parseColor("#54615C"))
            container.addView(empty)
            return
        }

        val maxVal = data.maxOfOrNull { it.second }?.coerceAtLeast(0.001) ?: 1.0
        val d = resources.displayMetrics.density

        data.forEach { (key, value) ->
            val name = appNames[key] ?: key
            val color = try { Color.parseColor(appColors[key] ?: "#357266") } catch (_: Exception) { Color.parseColor("#357266") }

            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
            }

            // Colour chip
            val chip = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), (10 * d).toInt()).apply {
                    marginEnd = (10 * d).toInt()
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(color)
                }
            }
            row.addView(chip)

            // Name
            val tvName = TextView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams((90 * d).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
                text = name
                textSize = 13f
                setTextColor(Color.parseColor("#151D1B"))
            }
            row.addView(tvName)

            // ProgressBar (handles fraction layout without needing measured width)
            val bar = ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal).apply {
                layoutParams = LinearLayout.LayoutParams(0, (8 * d).toInt(), 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
                max = 100
                progress = ((value / maxVal) * 100).toInt()
                progressTintList = android.content.res.ColorStateList.valueOf(color)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E2E6DF"))
            }
            row.addView(bar)

            // Value label
            val tvValue = TextView(requireContext()).apply {
                text = if (isTimeMode) value.toLong().toString() else FunFacts.formatDistance(value)
                textSize = 12f
                setTextColor(Color.parseColor("#54615C"))
            }
            row.addView(tvValue)

            container.addView(row)
        }
    }
}
