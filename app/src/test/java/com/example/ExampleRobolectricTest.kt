package com.example

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaAppSource
import com.example.data.PresetProtectedCatalog
import com.example.data.SufiRepository
import com.example.service.SmartVolumeController
import com.example.service.SufiAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read app name and verify Payment Guard defaults`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Sufi Assist", appName)

        // Verify all 12 pre-populated UPI and banking apps are registered in Payment Guard
        val defaultPackages = PresetProtectedCatalog.DEFAULT_PACKAGE_SET
        assertEquals(12, defaultPackages.size)
        assertTrue(defaultPackages.contains("com.google.android.apps.nbu.paisa.user"))
        assertTrue(defaultPackages.contains("com.phonepe.app"))
        assertTrue(defaultPackages.contains("net.one97.paytm"))
        assertTrue(defaultPackages.contains("in.org.npci.upiapp"))
        assertTrue(defaultPackages.contains("com.csam.icici.bank.imobile"))

        val repo = SufiRepository.getInstance(context)
        assertTrue(repo.isPackageProtectedForPaymentGuard("com.google.android.apps.nbu.paisa.user"))
        assertFalse(repo.isPackageProtectedForPaymentGuard("com.google.android.youtube"))
        assertTrue(repo.isValidPackageName("com.kotak.mobile.banking"))
        assertFalse(repo.isValidPackageName("invalid_package"))
    }

    @Test
    fun `verify YouTube skip and player ad indicator detection rules`() {
        // Skip phrases (case-insensitive)
        assertTrue(SufiAccessibilityService.isYouTubeSkipLabelMatch("Skip", null))
        assertTrue(SufiAccessibilityService.isYouTubeSkipLabelMatch("SKIP AD", null))
        assertTrue(SufiAccessibilityService.isYouTubeSkipLabelMatch(null, "Skip Ads"))
        assertTrue(SufiAccessibilityService.isYouTubeSkipLabelMatch("Skip trial", null))
        assertFalse(SufiAccessibilityService.isYouTubeSkipLabelMatch("Skip to next chapter", null))

        // Player ad indicator patterns
        assertTrue(SufiAccessibilityService.isYouTubePlayerAdIndicatorText("Sponsored"))
        assertTrue(SufiAccessibilityService.isYouTubePlayerAdIndicatorText("Ad 1 of 2 · 0:15"))
        assertTrue(SufiAccessibilityService.isYouTubePlayerAdIndicatorText("Ad 2 of 2"))
        assertTrue(SufiAccessibilityService.isYouTubePlayerAdIndicatorText("Visit advertiser"))
        assertFalse(SufiAccessibilityService.isYouTubePlayerAdIndicatorText("Subscribe"))
    }

    @Test
    fun `verify Spotify audio ad vs static banner ignore rules`() {
        // Static visual banner while normal song plays -> MUST NOT MUTE
        assertFalse(
            SufiAccessibilityService.evaluateSpotifyTrueAdState(
                primaryTrackTitle = "Kesariya",
                isNextButtonFound = true,
                isNextButtonEnabled = true,
                isPlaybackActive = true,
                hasAdOverlayInArtworkBounds = false
            )
        )

        // Condition 1: Primary Now-Playing track title equals "Advertisement" or "Spotify"
        assertTrue(
            SufiAccessibilityService.evaluateSpotifyTrueAdState(
                primaryTrackTitle = "Advertisement",
                isNextButtonFound = true,
                isNextButtonEnabled = true,
                isPlaybackActive = true,
                hasAdOverlayInArtworkBounds = false
            )
        )
        assertTrue(
            SufiAccessibilityService.evaluateSpotifyTrueAdState(
                primaryTrackTitle = "Spotify",
                isNextButtonFound = true,
                isNextButtonEnabled = true,
                isPlaybackActive = true,
                hasAdOverlayInArtworkBounds = false
            )
        )

        // Condition 2: Next button is disabled while playback is active
        assertTrue(
            SufiAccessibilityService.evaluateSpotifyTrueAdState(
                primaryTrackTitle = "Summer Promo",
                isNextButtonFound = true,
                isNextButtonEnabled = false,
                isPlaybackActive = true,
                hasAdOverlayInArtworkBounds = false
            )
        )

        // Condition 3: "Learn More" / "Sponsored" ad overlay replaces album artwork player view
        assertTrue(
            SufiAccessibilityService.evaluateSpotifyTrueAdState(
                primaryTrackTitle = "Brand Partner",
                isNextButtonFound = true,
                isNextButtonEnabled = true,
                isPlaybackActive = true,
                hasAdOverlayInArtworkBounds = true
            )
        )
    }

    @Test
    fun `verify SmartVolumeController user hardware volume override cancels restoration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 10, 0)

        val repo = SufiRepository.getInstance(context)
        val controller = SmartVolumeController(context, repo)

        controller.onAdStarted(
            source = MediaAppSource.YOUTUBE,
            targetVolumePercent = 0,
            triggerReason = "Ad 1 of 2"
        )
        assertTrue(controller.isCurrentlyMutedForAd())
        assertEquals(10, controller.getSavedOriginalVolume())
        assertFalse(controller.hasUserOverriddenVolume())

        // Simulate user pressing hardware volume up/down during the ad
        controller.onManualVolumeKeyPressedDuringAd()
        assertTrue(controller.hasUserOverriddenVolume())
        assertEquals(-1, controller.getSavedOriginalVolume())

        controller.onAdEnded(reason = "Ad finished", recordAnalyticsOnEnd = false)
        assertFalse(controller.isCurrentlyMutedForAd())
        controller.shutdown()
    }
}
