package com.doomscrollclock

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.doomscrollclock.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { updatePermissionUI() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnOverlay.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${requireContext().packageName}"))
            )
        }

        binding.btnAccessibility.setOnClickListener {
            if (TrackingAccess.allowed(requireContext())) {
                TrackingAccess.stop(requireActivity())
            } else TrackingAccess.request(requireActivity())
        }
        binding.btnBrowser.setOnClickListener {
            if (TrackingAccess.browserAllowed(requireContext())) {
                TrackingAccess.stop(requireActivity(), browserOnly = true)
            } else TrackingAccess.request(requireActivity(), browser = true)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.cardNotification.visibility = View.VISIBLE
            binding.btnNotification.setOnClickListener {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val currentMode = TimerManager.getDisplayMode()
        binding.togglePillMode.check(if (currentMode == Prefs.DISPLAY_MODE_TIME) R.id.btn_mode_time else R.id.btn_mode_distance)
        binding.togglePillMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val mode = if (checkedId == R.id.btn_mode_time) Prefs.DISPLAY_MODE_TIME else Prefs.DISPLAY_MODE_DISTANCE
                TimerManager.setDisplayMode(mode)
            }
        }

        setupAppToggles()
        setupRoastSlider()
    }

    private fun setupAppToggles() {
        val switches = listOf(
            "tiktok" to binding.switchTiktok,
            "instagram" to binding.switchInstagram,
            "twitter" to binding.switchTwitter,
            "reddit" to binding.switchReddit,
            "youtube" to binding.switchYoutube,
            "snapchat" to binding.switchSnapchat,
        )
        switches.forEach { (key, switch) ->
            switch.isChecked = TimerManager.isAppEnabled(key)
            switch.setOnCheckedChangeListener { _, isChecked ->
                TimerManager.setAppEnabled(key, isChecked)
            }
        }
    }

    private fun setupRoastSlider() {
        val currentIntensity = TimerManager.getRoastIntensity()
        binding.seekbarRoast.progress = currentIntensity
        updateRoastPreview(currentIntensity)

        binding.seekbarRoast.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    TimerManager.setRoastIntensity(progress)
                    updateRoastPreview(progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun updateRoastPreview(intensity: Int) {
        val level = FunFacts.getDailyLevel(TimerManager.getTotalSeconds())
        val quote = FunFacts.getRoastQuote(level, intensity)
        binding.tvRoastPreview.text = "\"$quote\""
    }

    override fun onResume() {
        super.onResume()
        updatePermissionUI()
        updateRoastPreview(binding.seekbarRoast.progress)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun updatePermissionUI() {
        val overlayGranted = Settings.canDrawOverlays(requireContext())
        val accessibilityGranted = TrackingAccess.enabled(requireContext())

        updateDot(binding.dotOverlay, overlayGranted)
        updateDot(binding.dotAccessibility, accessibilityGranted)
        binding.btnOverlay.isEnabled = !overlayGranted
        binding.btnOverlay.setText(if (overlayGranted) R.string.granted else R.string.btn_grant)
        binding.btnAccessibility.text = if (accessibilityGranted) "Stop" else "Review"
        binding.btnBrowser.text = if (TrackingAccess.browserAllowed(requireContext())) {
            "Stop browser tracking"
        } else "Review optional browser tracking"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            updateDot(binding.dotNotification, notifGranted)
            binding.btnNotification.isEnabled = !notifGranted
            binding.btnNotification.setText(if (notifGranted) R.string.granted else R.string.btn_grant)
        }

        binding.statusText.text = if (overlayGranted && accessibilityGranted) {
            getString(R.string.status_all_set)
        } else {
            getString(R.string.status_missing_permissions)
        }
    }

    private fun updateDot(dot: View, granted: Boolean) {
        val color = if (granted) R.color.colorGranted else R.color.colorNotGranted
        dot.backgroundTintList = ContextCompat.getColorStateList(requireContext(), color)
    }


}
