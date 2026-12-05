package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import com.example.data.AdActionType
import com.example.data.MediaAppSource
import com.example.data.SufiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * SmartVolumeController:
 * - Manages `AudioManager.STREAM_MUSIC` volume transitions for Sufi Assist.
 * - On Ad Start: Saves `originalVolume`, then smoothly fades volume down to `0` (or user-configured
 *   0%-10% target level) over `200ms` using coroutines so media players do not pause playback.
 * - User Override Rule: While muted during an ad, if the user manually presses the hardware
 *   volume up/down buttons (detected via both `android.media.VOLUME_CHANGED_ACTION` broadcast and
 *   live stream volume divergence checks), cancels `originalVolume` restoration so the user's
 *   manual volume choice is strictly respected.
 * - On Ad End: Smoothly fades volume back to `originalVolume` over `250ms` (unless user overrode)
 *   and records the completed ad mute event with actual duration in the Monthly Analytics counter.
 */
class SmartVolumeController(
    private val context: Context,
    private val repository: SufiRepository,
    private val controllerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {

    companion object {
        const val FADE_DOWN_DURATION_MS = 200L
        const val FADE_UP_DURATION_MS = 250L
        private const val FADE_STEPS = 5
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
    }

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile
    private var isAdMuted: Boolean = false

    @Volatile
    private var activeAdSource: MediaAppSource? = null

    @Volatile
    private var activeAdTriggerReason: String = ""

    @Volatile
    private var originalVolume: Int = -1

    @Volatile
    private var targetMutedVolume: Int = 0

    @Volatile
    private var lastProgrammaticVolume: Int = -1

    @Volatile
    private var lastProgrammaticSetTimestampMs: Long = 0L

    @Volatile
    private var userOverrodeVolumeDuringAd: Boolean = false

    @Volatile
    private var adMuteStartTimestampMs: Long = 0L

    private var activeFadeJob: Job? = null
    private var isReceiverRegistered: Boolean = false

    private val volumeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != VOLUME_CHANGED_ACTION) return
            if (!isAdMuted) return

            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType != AudioManager.STREAM_MUSIC) return

            val am = audioManager ?: return
            val newVol = intent.getIntExtra(
                EXTRA_VOLUME_STREAM_VALUE,
                am.getStreamVolume(AudioManager.STREAM_MUSIC)
            )
            checkForManualHardwareVolumeOverride(newVol)
        }
    }

    init {
        registerVolumeBroadcastReceiver()
    }

    private fun registerVolumeBroadcastReceiver() {
        if (isReceiverRegistered) return
        try {
            val filter = IntentFilter(VOLUME_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(
                    volumeChangeReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                context.registerReceiver(volumeChangeReceiver, filter)
            }
            isReceiverRegistered = true
        } catch (e: Exception) {
            // Safe fallback: polling inside notifyHardwareKeyOrCheckOverride still detects overrides
        }
    }

    /**
     * Returns whether an ad is currently being muted/attenuated by Sufi Assist.
     */
    fun isCurrentlyMutedForAd(): Boolean = isAdMuted

    /**
     * Returns whether the user manually overrode hardware volume during the current ad session.
     */
    fun hasUserOverriddenVolume(): Boolean = userOverrodeVolumeDuringAd

    /**
     * Returns the saved original volume before the ad started, or -1 if none.
     */
    fun getSavedOriginalVolume(): Int = originalVolume

    /**
     * Inspects current `STREAM_MUSIC` volume to verify if the user manually pressed hardware
     * volume buttons during an active ad mute session.
     */
    fun checkForManualHardwareVolumeOverride(observedVolume: Int? = null): Boolean {
        if (!isAdMuted || userOverrodeVolumeDuringAd) return userOverrodeVolumeDuringAd
        val am = audioManager ?: return false
        val currentVol = observedVolume ?: am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val now = System.currentTimeMillis()

        // Ignore volume changes caused by our own 200ms fade down coroutine within 120ms window
        val isWithinProgrammaticWindow = (now - lastProgrammaticSetTimestampMs) < 120L &&
            (currentVol == lastProgrammaticVolume || currentVol == targetMutedVolume)

        if (!isWithinProgrammaticWindow && currentVol != lastProgrammaticVolume && currentVol != targetMutedVolume) {
            markUserHardwareVolumeOverride(currentVol)
            return true
        }
        return false
    }

    /**
     * Explicitly notifies the controller that a hardware volume key was pressed during an ad.
     */
    fun onManualVolumeKeyPressedDuringAd() {
        if (!isAdMuted || userOverrodeVolumeDuringAd) return
        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
        markUserHardwareVolumeOverride(currentVol)
    }

    private fun markUserHardwareVolumeOverride(userChosenVolume: Int) {
        if (userOverrodeVolumeDuringAd) return
        userOverrodeVolumeDuringAd = true
        originalVolume = -1 // Cancel saved originalVolume restoration
        activeFadeJob?.cancel()
        val srcName = activeAdSource?.displayName ?: "Media"
        controllerScope.launch {
            repository.logDiagnosticEvent(
                eventType = "SYSTEM",
                appLabel = srcName,
                details = "Hardware volume button pressed during ad (vol=$userChosenVolume) -> Cancelled originalVolume auto-restore"
            )
        }
    }

    /**
     * Called when an active YouTube or Spotify ad is detected.
     * Saves `originalVolume` and smoothly fades `STREAM_MUSIC` down to 0 (or 0%-10% configured level)
     * over 200ms using a coroutine.
     */
    fun onAdStarted(
        source: MediaAppSource,
        targetVolumePercent: Int = repository.preferencesFlow.value.targetAdVolumePercent,
        triggerReason: String = "Active Ad Detected"
    ) {
        val am = audioManager ?: return

        // If already in an active ad session, check if user manually changed volume in the meantime
        if (isAdMuted) {
            checkForManualHardwareVolumeOverride()
            return
        }

        val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clampedPercent = targetVolumePercent.coerceIn(0, 10)
        val computedTargetVol = ((maxVol * clampedPercent) / 100.0).roundToInt().coerceIn(0, currentVol)

        originalVolume = currentVol
        targetMutedVolume = computedTargetVol
        lastProgrammaticVolume = currentVol
        userOverrodeVolumeDuringAd = false
        isAdMuted = true
        activeAdSource = source
        activeAdTriggerReason = triggerReason
        adMuteStartTimestampMs = System.currentTimeMillis()

        activeFadeJob?.cancel()
        activeFadeJob = controllerScope.launch {
            repository.logDiagnosticEvent(
                eventType = "MUTE",
                appLabel = source.displayName,
                details = "Ad started ($triggerReason) -> Fading volume $currentVol → $computedTargetVol over ${FADE_DOWN_DURATION_MS}ms"
            )
            smoothFadeVolume(
                fromVolume = currentVol,
                toVolume = computedTargetVol,
                durationMs = FADE_DOWN_DURATION_MS,
                respectUserOverride = true
            )
        }
    }

    /**
     * Called when an ad ends (either natural playback resumption, auto-skip, app exit, or UPI guard sleep).
     * Smoothly fades volume back to `originalVolume` over 250ms (unless cancelled by user override)
     * and logs the event in the Monthly Analytics counter when [recordAnalyticsOnEnd] is true.
     */
    fun onAdEnded(
        reason: String = "Ad playback ended",
        recordAnalyticsOnEnd: Boolean = true
    ) {
        if (!isAdMuted) return
        val am = audioManager

        // Final check if user adjusted volume right before ad ended
        checkForManualHardwareVolumeOverride()

        val source = activeAdSource ?: MediaAppSource.YOUTUBE
        val triggerInfo = activeAdTriggerReason
        val wasOverridden = userOverrodeVolumeDuringAd
        val volumeToRestore = originalVolume
        val currentVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val elapsedSeconds = ((System.currentTimeMillis() - adMuteStartTimestampMs) / 1000L)
            .toInt()
            .coerceIn(1, 300)

        // Reset active ad session state prior to launching fade-up coroutine
        isAdMuted = false
        activeAdSource = null
        activeAdTriggerReason = ""
        originalVolume = -1
        userOverrodeVolumeDuringAd = false

        activeFadeJob?.cancel()
        activeFadeJob = controllerScope.launch {
            if (!wasOverridden && volumeToRestore >= 0 && am != null) {
                smoothFadeVolume(
                    fromVolume = currentVol,
                    toVolume = volumeToRestore,
                    durationMs = FADE_UP_DURATION_MS,
                    respectUserOverride = false
                )
                repository.logDiagnosticEvent(
                    eventType = "UNMUTE",
                    appLabel = source.displayName,
                    details = "$reason -> Faded volume back to $volumeToRestore over ${FADE_UP_DURATION_MS}ms"
                )
            } else if (wasOverridden) {
                repository.logDiagnosticEvent(
                    eventType = "UNMUTE",
                    appLabel = source.displayName,
                    details = "$reason -> Kept user manual volume ($currentVol)"
                )
            }

            if (recordAnalyticsOnEnd) {
                val configuredEstimate = repository.preferencesFlow.value.muteSecondsSavedEstimate
                val effectiveQuietSeconds = if (elapsedSeconds >= 3) elapsedSeconds else configuredEstimate
                repository.recordAdAction(
                    appSource = source,
                    actionType = AdActionType.MUTED,
                    customDurationSeconds = effectiveQuietSeconds,
                    nodeDetails = triggerInfo.ifBlank { "STREAM_MUSIC smooth fade" }
                )
            }
        }
    }

    private suspend fun smoothFadeVolume(
        fromVolume: Int,
        toVolume: Int,
        durationMs: Long,
        respectUserOverride: Boolean
    ) {
        val am = audioManager ?: return
        if (fromVolume == toVolume) {
            setStreamVolumeSafely(am, toVolume)
            return
        }

        val steps = FADE_STEPS.coerceAtLeast(1)
        val stepDelayMs = (durationMs / steps).coerceAtLeast(15L)
        val delta = toVolume - fromVolume

        for (step in 1..steps) {
            if (respectUserOverride && userOverrodeVolumeDuringAd) {
                return
            }
            val fraction = step.toFloat() / steps.toFloat()
            val intermediateVolume = fromVolume + (delta * fraction).roundToInt()
            setStreamVolumeSafely(am, intermediateVolume)
            if (step < steps) {
                delay(stepDelayMs)
            }
        }
    }

    private fun setStreamVolumeSafely(am: AudioManager, targetVol: Int) {
        try {
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val safeVol = targetVol.coerceIn(0, maxVol)
            lastProgrammaticVolume = safeVol
            lastProgrammaticSetTimestampMs = System.currentTimeMillis()
            // Flag 0 ensures no system volume UI popup is shown and playback is never paused
            am.setStreamVolume(AudioManager.STREAM_MUSIC, safeVol, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb policy lock fallback
        } catch (e: Exception) {
            // Ignore unexpected hardware audio errors
        }
    }

    fun shutdown() {
        if (isAdMuted && !userOverrodeVolumeDuringAd && originalVolume >= 0) {
            audioManager?.let { setStreamVolumeSafely(it, originalVolume) }
        }
        isAdMuted = false
        activeFadeJob?.cancel()
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(volumeChangeReceiver)
            } catch (e: Exception) {
                // Ignore if already unregistered
            }
            isReceiverRegistered = false
        }
        controllerScope.cancel()
    }
}
