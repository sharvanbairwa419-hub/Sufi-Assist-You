package com.example.service

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.content.ComponentName
import android.graphics.Rect
import android.os.Build
import android.service.quicksettings.TileService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.data.AdActionType
import com.example.data.MediaAppSource
import com.example.data.SufiPreferencesState
import com.example.data.SufiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * SufiAccessibilityService:
 *
 * 1. Smart Payment Guard (UPI & Banking Watchdog):
 *    - Instant O(1) package check on `TYPE_WINDOW_STATE_CHANGED`.
 *    - Immediately enters Sleep/Bypass Mode whenever any protected UPI or banking app is in the foreground,
 *      restoring volume and halting all node inspections.
 *
 * 2. Smart Volume Controller Integration:
 *    - Smooth 200ms volume fade down on ad start and 250ms fade up on ad end.
 *    - Hardware volume up/down override protection via `onKeyEvent` + `SmartVolumeController` broadcast/stream check.
 *    - Strict 300ms debounce on `TYPE_WINDOW_CONTENT_CHANGED` events and explicit `AccessibilityNodeInfo` recycling
 *      for near-zero battery drain.
 *
 * 3. YouTube Detection Engine (`com.google.android.youtube`):
 *    - Works across Full-Screen, Portrait, Swiped-Down Mini-Player, and Floating PiP (Picture-in-Picture) windows.
 *    - Auto-Skip: Searches active & PiP windows for clickable nodes or parents matching `"Skip"`, `"Skip Ad"`,
 *      `"Skip Ads"`, `"Skip trial"` (case-insensitive) -> clicks immediately, increments Skipped counter, and restores volume.
 *    - Auto-Mute: Triggers ONLY when an active video ad is playing inside the player container (verified via player view IDs
 *      or player-bounded indicators like `"Sponsored"`, `"Ad 1 of"`, `"Ad 2 of"`, `"Visit advertiser"`, or ad countdown timers).
 *    - Strict Ignore List: Never mutes or clicks on home-feed sponsored cards, search result ads, or companion banners
 *      below the video player when a regular video is playing.
 *
 * 4. Spotify Detection Engine (`com.spotify.music`):
 *    - Strict Ignore List: Never mutes solely because static visual banner cards labeled `"Advertisement"` or `"Sponsored"`
 *      appear on screen while a regular song is playing.
 *    - True Audio/Video Ad Trigger: Mutes ONLY when:
 *      (a) Primary Now-Playing track title node itself equals `"Advertisement"` or `"Spotify"`, OR
 *      (b) Playback controls show the Next/Skip button (`contentDescription` containing `"Next"`) is disabled
 *          (`isEnabled == false`) while playback is active, OR
 *      (c) A `"Learn More"` / `"Sponsored"` ad overlay replaces the standard album artwork player view.
 *    - Background / Screen-Off Support: Processes `TYPE_NOTIFICATION_STATE_CHANGED` media notifications and lightweight
 *      event updates even when the screen turns off so Spotify audio ads are muted and unmuted seamlessly in the background.
 */
class SufiAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: SufiRepository
    private lateinit var volumeController: SmartVolumeController

    @Volatile
    private var lastContentChangedProcessedMs: Long = 0L

    @Volatile
    private var lastSkipActionTimestampMs: Long = 0L

    companion object {
        const val YOUTUBE_PKG = "com.google.android.youtube"
        const val SPOTIFY_PKG = "com.spotify.music"

        const val CONTENT_CHANGED_DEBOUNCE_MS = 300L
        private const val SKIP_ACTION_COOLDOWN_MS = 1200L

        // Exact case-insensitive skip button text/contentDescription matches
        private val YOUTUBE_SKIP_EXACT_PHRASES = setOf(
            "skip",
            "skip ad",
            "skip ads",
            "skip trial"
        )

        // Known YouTube Skip button view IDs across Portrait, Fullscreen, Mini-Player, and PiP
        private val YOUTUBE_SKIP_VIEW_IDS = listOf(
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/modern_skip_ad_button",
            "com.google.android.youtube:id/ad_skip_button",
            "com.google.android.youtube:id/skip_ad_button_container"
        )

        // Known YouTube player-internal ad badge / countdown view IDs
        private val YOUTUBE_PLAYER_AD_VIEW_IDS = listOf(
            "com.google.android.youtube:id/ad_badge",
            "com.google.android.youtube:id/ad_progress_text",
            "com.google.android.youtube:id/ad_countdown",
            "com.google.android.youtube:id/player_learn_more_button",
            "com.google.android.youtube:id/ad_cta_button"
        )

        // Known YouTube player container view IDs (Portrait, Full-Screen, Swiped-Down Mini-Player)
        private val YOUTUBE_PLAYER_CONTAINER_VIEW_IDS = listOf(
            "com.google.android.youtube:id/player_view",
            "com.google.android.youtube:id/watch_player",
            "com.google.android.youtube:id/floaty_bar_controls_view",
            "com.google.android.youtube:id/miniplayer",
            "com.google.android.youtube:id/player_fragment_container"
        )

        // Known YouTube feed / below-player / search result containers that MUST BE IGNORED
        private val YOUTUBE_IGNORED_FEED_VIEW_IDS = listOf(
            "com.google.android.youtube:id/results",
            "com.google.android.youtube:id/watch_list",
            "com.google.android.youtube:id/engagement_panel_wrapper",
            "com.google.android.youtube:id/comments",
            "com.google.android.youtube:id/app_engagement_panel"
        )

        // Known Spotify Now-Playing track title view IDs
        private val SPOTIFY_TRACK_TITLE_VIEW_IDS = listOf(
            "com.spotify.music:id/track_info_view_title",
            "com.spotify.music:id/title",
            "com.spotify.music:id/now_playing_bar_title",
            "com.spotify.music:id/marquee_text"
        )

        // Known Spotify Next button view IDs
        private val SPOTIFY_NEXT_BUTTON_VIEW_IDS = listOf(
            "com.spotify.music:id/next_button",
            "com.spotify.music:id/now_playing_bar_next_button"
        )

        // Known Spotify album artwork / player overlay container view IDs
        private val SPOTIFY_ARTWORK_CONTAINER_VIEW_IDS = listOf(
            "com.spotify.music:id/cover_art",
            "com.spotify.music:id/album_art",
            "com.spotify.music:id/video_surface_view",
            "com.spotify.music:id/ad_overlay_container"
        )

        private val AD_COUNTDOWN_REGEX = Regex(
            pattern = "^(ad\\s+\\d+\\s+of\\s+\\d+|ad\\s*[·•:]\\s*\\d+:\\d+|\\d+:\\d+\\s*ad)$",
            option = RegexOption.IGNORE_CASE
        )

        /**
         * Pure helper for testing YouTube skip label matching.
         */
        fun isYouTubeSkipLabelMatch(rawText: String?, rawContentDesc: String?): Boolean {
            val candidates = listOfNotNull(rawText?.trim(), rawContentDesc?.trim())
            for (candidate in candidates) {
                if (candidate.isEmpty()) continue
                val normalized = candidate.lowercase()
                if (YOUTUBE_SKIP_EXACT_PHRASES.contains(normalized) ||
                    normalized.startsWith("skip ad") ||
                    normalized.startsWith("skip trial")
                ) {
                    return true
                }
            }
            return false
        }

        /**
         * Pure helper for testing YouTube player-bounded ad indicator text.
         */
        fun isYouTubePlayerAdIndicatorText(rawText: String?): Boolean {
            val text = rawText?.trim() ?: return false
            if (text.isEmpty()) return false
            val lower = text.lowercase()
            return lower == "sponsored" ||
                lower.startsWith("sponsored ·") ||
                lower.startsWith("sponsored •") ||
                lower.contains("ad 1 of") ||
                lower.contains("ad 2 of") ||
                lower.contains("visit advertiser") ||
                AD_COUNTDOWN_REGEX.matches(lower)
        }

        /**
         * Pure helper for testing Spotify true audio/video ad conditions vs static banner ads.
         */
        fun evaluateSpotifyTrueAdState(
            primaryTrackTitle: String?,
            isNextButtonFound: Boolean,
            isNextButtonEnabled: Boolean,
            isPlaybackActive: Boolean,
            hasAdOverlayInArtworkBounds: Boolean
        ): Boolean {
            val cleanTitle = primaryTrackTitle?.trim()?.lowercase() ?: ""
            // Rule 1: Primary Now-Playing track title node itself equals "Advertisement" or "Spotify"
            if (cleanTitle == "advertisement" || cleanTitle == "spotify") {
                return true
            }
            // Rule 2: Next/Skip button is disabled (isEnabled == false) while playback is active
            if (isNextButtonFound && !isNextButtonEnabled && isPlaybackActive) {
                return true
            }
            // Rule 3: A "Learn More" / "Sponsored" ad overlay replaces the standard album artwork player view
            if (hasAdOverlayInArtworkBounds) {
                return true
            }
            return false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = SufiRepository.getInstance(applicationContext)
        volumeController = SmartVolumeController(
            context = applicationContext,
            repository = repository,
            controllerScope = serviceScope
        )
        serviceScope.launch {
            repository.logDiagnosticEvent(
                eventType = "SYSTEM",
                appLabel = "Accessibility",
                details = "SufiAccessibilityService connected (300ms debounce • PiP & Screen-Off ready)"
            )
            requestTileUpdate()
        }
    }

    /**
     * Intercepts hardware volume up/down button presses while an ad is muted so
     * SmartVolumeController immediately cancels originalVolume auto-restoration.
     */
    override fun onKeyEvent(event: KeyEvent?): Boolean {
        val keyEvent = event ?: return false
        if (keyEvent.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyEvent.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyEvent.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            if (this::volumeController.isInitialized && volumeController.isCurrentlyMutedForAd()) {
                volumeController.onManualVolumeKeyPressedDuringAd()
            }
        }
        // Always return false so the system handles the physical volume key change normally
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        if (!this::repository.isInitialized || !this::volumeController.isInitialized) return

        val prefs = repository.preferencesFlow.value
        if (!prefs.isServiceActive) {
            if (volumeController.isCurrentlyMutedForAd()) {
                volumeController.onAdEnded(
                    reason = "Service paused by user",
                    recordAnalyticsOnEnd = false
                )
            }
            return
        }

        val eventType = ev.eventType
        val pkgName = ev.packageName?.toString() ?: ""

        // 0. Background / Screen-Off Spotify Media Notification Inspection
        if (eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            if (pkgName == SPOTIFY_PKG) {
                handleSpotifyBackgroundNotification(ev, prefs)
            }
            return
        }

        // 1. SMART PAYMENT GUARD WATCHDOG (Instant O(1) Check on TYPE_WINDOW_STATE_CHANGED)
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkgName.isNotEmpty()) {
            if (repository.isPackageProtectedForPaymentGuard(pkgName)) {
                if (volumeController.isCurrentlyMutedForAd()) {
                    volumeController.onAdEnded(
                        reason = "Payment Guard triggered ($pkgName)",
                        recordAnalyticsOnEnd = false
                    )
                }
                serviceScope.launch {
                    repository.setUpiSleepMode(sleeping = true, foregroundPackage = pkgName)
                    requestTileUpdate()
                }
                return // Do NOT inspect any UI nodes inside UPI/banking apps
            } else if (!isSystemUiOrKeyboardPackage(pkgName) && pkgName != applicationContext.packageName) {
                if (prefs.activeSleepingPackage.isNotEmpty()) {
                    serviceScope.launch {
                        repository.setUpiSleepMode(sleeping = false)
                        requestTileUpdate()
                    }
                }
            }
        }

        // Never inspect nodes if currently in UPI Sleep/Bypass Mode or if package is protected
        if (repository.isPackageProtectedForPaymentGuard(pkgName) ||
            prefs.activeSleepingPackage.isNotEmpty()
        ) {
            return
        }

        // 2. 300ms Debounce on TYPE_WINDOW_CONTENT_CHANGED for near-zero battery drain
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val now = System.currentTimeMillis()
            if (now - lastContentChangedProcessedMs < CONTENT_CHANGED_DEBOUNCE_MS) {
                return
            }
            lastContentChangedProcessedMs = now
        }

        // Check if user manually changed hardware volume during an active ad mute
        if (volumeController.isCurrentlyMutedForAd()) {
            volumeController.checkForManualHardwareVolumeOverride()
        }

        // 3. Route to YouTube or Spotify Detection Engine (including PiP windows)
        when {
            pkgName == YOUTUBE_PKG -> processYouTubeWindows(prefs)
            pkgName == SPOTIFY_PKG -> processSpotifyWindows(prefs)
            else -> {
                // Check if YouTube is running in a Floating Picture-in-Picture (PiP) overlay window
                val pipProcessed = tryProcessYouTubePipOverlay(prefs)
                if (!pipProcessed &&
                    eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                    pkgName.isNotEmpty() &&
                    !isSystemUiOrKeyboardPackage(pkgName)
                ) {
                    // User switched away from YouTube/Spotify with no PiP ad active -> restore volume
                    if (volumeController.isCurrentlyMutedForAd()) {
                        volumeController.onAdEnded(
                            reason = "Switched to $pkgName",
                            recordAnalyticsOnEnd = true
                        )
                    }
                }
            }
        }
    }

    // =============================================================================================
    // YOUTUBE DETECTION ENGINE (Full-Screen, Portrait, Swiped-Down Mini-Player, and Floating PiP)
    // =============================================================================================

    private fun processYouTubeWindows(prefs: SufiPreferencesState) {
        val rootsToInspect = collectTargetPackageWindowRoots(YOUTUBE_PKG)
        if (rootsToInspect.isEmpty()) return

        try {
            var skipClicked = false
            var activePlayerAdDetected = false
            var adDetectionReason = ""

            for ((rootNode, isPipWindow) in rootsToInspect) {
                // Step 1: Auto-Skip Action
                if (prefs.youtubeSkipEnabled && !skipClicked) {
                    val now = System.currentTimeMillis()
                    if (now - lastSkipActionTimestampMs >= SKIP_ACTION_COOLDOWN_MS) {
                        val clickedLabel = findAndClickYouTubeSkipNode(rootNode, isPipWindow)
                        if (clickedLabel != null) {
                            skipClicked = true
                            lastSkipActionTimestampMs = now
                            if (volumeController.isCurrentlyMutedForAd()) {
                                volumeController.onAdEnded(
                                    reason = "YouTube Ad Auto-Skipped ($clickedLabel)",
                                    recordAnalyticsOnEnd = false
                                )
                            }
                            serviceScope.launch {
                                repository.recordAdAction(
                                    appSource = MediaAppSource.YOUTUBE,
                                    actionType = AdActionType.SKIPPED,
                                    nodeDetails = clickedLabel
                                )
                            }
                            break
                        }
                    }
                }

                // Step 2: Auto-Mute Action (Unskippable & Mini/PiP Ads inside player bounds only)
                if (prefs.youtubeMuteEnabled && !activePlayerAdDetected) {
                    val detectedReason = detectYouTubeActivePlayerAd(rootNode, isPipWindow)
                    if (detectedReason != null) {
                        activePlayerAdDetected = true
                        adDetectionReason = detectedReason
                    }
                }
            }

            if (!skipClicked && prefs.youtubeMuteEnabled) {
                if (activePlayerAdDetected) {
                    volumeController.onAdStarted(
                        source = MediaAppSource.YOUTUBE,
                        targetVolumePercent = prefs.targetAdVolumePercent,
                        triggerReason = adDetectionReason
                    )
                } else if (volumeController.isCurrentlyMutedForAd()) {
                    volumeController.onAdEnded(
                        reason = "YouTube ad finished -> Regular video resumed",
                        recordAnalyticsOnEnd = true
                    )
                }
            }
        } finally {
            recycleRootList(rootsToInspect.map { it.first })
        }
    }

    /**
     * Checks interactive overlay windows for a Floating YouTube PiP window when the user is on
     * the launcher or another non-UPI app.
     */
    private fun tryProcessYouTubePipOverlay(prefs: SufiPreferencesState): Boolean {
        val pipRoots = collectTargetPackageWindowRoots(YOUTUBE_PKG, onlyPipOrMultiWindow = true)
        if (pipRoots.isEmpty()) return false

        try {
            for ((rootNode, _) in pipRoots) {
                if (prefs.youtubeSkipEnabled) {
                    val now = System.currentTimeMillis()
                    if (now - lastSkipActionTimestampMs >= SKIP_ACTION_COOLDOWN_MS) {
                        val clickedLabel = findAndClickYouTubeSkipNode(rootNode, isPipWindow = true)
                        if (clickedLabel != null) {
                            lastSkipActionTimestampMs = now
                            if (volumeController.isCurrentlyMutedForAd()) {
                                volumeController.onAdEnded(
                                    reason = "YouTube PiP Ad Auto-Skipped",
                                    recordAnalyticsOnEnd = false
                                )
                            }
                            serviceScope.launch {
                                repository.recordAdAction(
                                    appSource = MediaAppSource.YOUTUBE,
                                    actionType = AdActionType.SKIPPED,
                                    nodeDetails = "PiP Window ($clickedLabel)"
                                )
                            }
                            return true
                        }
                    }
                }

                if (prefs.youtubeMuteEnabled) {
                    val detectedReason = detectYouTubeActivePlayerAd(rootNode, isPipWindow = true)
                    if (detectedReason != null) {
                        volumeController.onAdStarted(
                            source = MediaAppSource.YOUTUBE,
                            targetVolumePercent = prefs.targetAdVolumePercent,
                            triggerReason = "PiP: $detectedReason"
                        )
                        return true
                    } else if (volumeController.isCurrentlyMutedForAd()) {
                        volumeController.onAdEnded(
                            reason = "YouTube PiP ad finished",
                            recordAnalyticsOnEnd = true
                        )
                    }
                }
            }
            return true
        } finally {
            recycleRootList(pipRoots.map { it.first })
        }
    }

    /**
     * Searches the active YouTube window or PiP window for clickable Skip button nodes or parent
     * containers matching view IDs or case-insensitive labels ("Skip", "Skip Ad", "Skip Ads", "Skip trial"),
     * strictly ignoring home-feed/search result/below-player nodes.
     */
    private fun findAndClickYouTubeSkipNode(
        rootNode: AccessibilityNodeInfo,
        isPipWindow: Boolean
    ): String? {
        val windowBounds = Rect()
        rootNode.getBoundsInScreen(windowBounds)
        val playerBounds = resolveYouTubePlayerBounds(rootNode, windowBounds, isPipWindow)

        // 1. Check explicit YouTube skip button view IDs first
        for (viewId in YOUTUBE_SKIP_VIEW_IDS) {
            val matchedNodes = rootNode.findAccessibilityNodeInfosByViewId(viewId) ?: continue
            var clickedInfo: String? = null
            for (node in matchedNodes) {
                if (clickedInfo == null && performClickOnNodeOrClickableParent(node)) {
                    clickedInfo = viewId.substringAfterLast('/')
                }
            }
            recycleNodeList(matchedNodes)
            if (clickedInfo != null) return clickedInfo
        }

        // 2. Search by text/contentDescription ("Skip", "Skip Ad", "Skip Ads", "Skip trial")
        val skipCandidates = rootNode.findAccessibilityNodeInfosByText("Skip") ?: emptyList()
        var clickedLabel: String? = null
        for (node in skipCandidates) {
            if (clickedLabel == null) {
                val text = node.text?.toString()
                val desc = node.contentDescription?.toString()
                if (isYouTubeSkipLabelMatch(text, desc) &&
                    isNodeInsideYouTubePlayerOrPip(node, playerBounds, windowBounds, isPipWindow) &&
                    !isNodeInsideYouTubeIgnoredFeed(node)
                ) {
                    if (performClickOnNodeOrClickableParent(node)) {
                        clickedLabel = (text ?: desc ?: "Skip Ad").trim()
                    }
                }
            }
        }
        recycleNodeList(skipCandidates)
        return clickedLabel
    }

    /**
     * Detects if an active video ad is playing inside the YouTube player container (Full-Screen,
     * Portrait top player, Swiped-Down Mini-Player bar, or Floating PiP window).
     * Strictly ignores home-feed sponsored cards, search result ads, and companion banners below the player.
     */
    private fun detectYouTubeActivePlayerAd(
        rootNode: AccessibilityNodeInfo,
        isPipWindow: Boolean
    ): String? {
        val windowBounds = Rect()
        rootNode.getBoundsInScreen(windowBounds)
        val playerBounds = resolveYouTubePlayerBounds(rootNode, windowBounds, isPipWindow)

        // 1. Check explicit player-internal ad badge / countdown view IDs
        for (viewId in YOUTUBE_PLAYER_AD_VIEW_IDS) {
            val matchedNodes = rootNode.findAccessibilityNodeInfosByViewId(viewId) ?: continue
            var foundInPlayer = false
            for (node in matchedNodes) {
                if (!foundInPlayer &&
                    node.isVisibleToUser &&
                    isNodeInsideYouTubePlayerOrPip(node, playerBounds, windowBounds, isPipWindow) &&
                    !isNodeInsideYouTubeIgnoredFeed(node)
                ) {
                    foundInPlayer = true
                }
            }
            recycleNodeList(matchedNodes)
            if (foundInPlayer) {
                return viewId.substringAfterLast('/')
            }
        }

        // 2. Search for player-bounded text patterns: "Sponsored", "Ad 1 of", "Ad 2 of", "Visit advertiser", countdowns
        val searchQueries = listOf("Sponsored", "Ad 1 of", "Ad 2 of", "Visit advertiser", "Ad ·", "Ad •")
        for (query in searchQueries) {
            val matches = rootNode.findAccessibilityNodeInfosByText(query) ?: continue
            var matchedIndicator: String? = null
            for (node in matches) {
                if (matchedIndicator == null && node.isVisibleToUser) {
                    val label = node.text?.toString() ?: node.contentDescription?.toString()
                    if (isYouTubePlayerAdIndicatorText(label) &&
                        isNodeInsideYouTubePlayerOrPip(node, playerBounds, windowBounds, isPipWindow) &&
                        !isNodeInsideYouTubeIgnoredFeed(node)
                    ) {
                        matchedIndicator = label?.trim() ?: query
                    }
                }
            }
            recycleNodeList(matches)
            if (matchedIndicator != null) {
                return matchedIndicator
            }
        }

        return null
    }

    /**
     * Determines the screen bounding rectangle of the active YouTube video player container
     * (Portrait top player, Full-Screen landscape player, Swiped-Down Mini-Player bar, or PiP window).
     */
    private fun resolveYouTubePlayerBounds(
        rootNode: AccessibilityNodeInfo,
        windowBounds: Rect,
        isPipWindow: Boolean
    ): Rect? {
        if (isPipWindow) {
            return Rect(windowBounds)
        }

        for (containerId in YOUTUBE_PLAYER_CONTAINER_VIEW_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(containerId) ?: continue
            var foundRect: Rect? = null
            for (node in nodes) {
                if (foundRect == null && node.isVisibleToUser) {
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    if (r.width() > 80 && r.height() > 40) {
                        foundRect = r
                    }
                }
            }
            recycleNodeList(nodes)
            if (foundRect != null) return foundRect
        }
        return null
    }

    /**
     * Verifies that a candidate ad/skip node is located inside the active video player container
     * (Full-Screen, Portrait top 42% region, Swiped-Down bottom mini-player strip, or PiP window)
     * and NOT inside the scrollable home feed, search results, or companion banner below the player.
     */
    private fun isNodeInsideYouTubePlayerOrPip(
        node: AccessibilityNodeInfo,
        playerBounds: Rect?,
        windowBounds: Rect,
        isPipWindow: Boolean
    ): Boolean {
        if (isPipWindow) return true

        val nodeBounds = Rect()
        node.getBoundsInScreen(nodeBounds)
        if (nodeBounds.isEmpty) return false

        // If we resolved an explicit player_view / miniplayer container, check intersection/containment
        if (playerBounds != null && !playerBounds.isEmpty) {
            return Rect.intersects(playerBounds, nodeBounds) ||
                playerBounds.contains(nodeBounds.centerX(), nodeBounds.centerY())
        }

        val winWidth = windowBounds.width().coerceAtLeast(1)
        val winHeight = windowBounds.height().coerceAtLeast(1)

        // Full-Screen Landscape Mode: width >= height -> entire screen is the player
        if (winWidth >= winHeight) {
            return true
        }

        val centerY = nodeBounds.centerY() - windowBounds.top
        val relativeY = centerY.toFloat() / winHeight.toFloat()

        // Portrait Mode: Top video player occupies top ~0.0..0.42 of screen
        // Swiped-Down Mini-Player Mode: Mini-player bar sits at bottom ~0.82..0.96 above bottom nav bar
        // Strict Ignore Zone: 0.43..0.81 is where companion banners below the player, comments, and home feed cards live
        val isInPortraitTopPlayer = relativeY in 0.0f..0.42f
        val isInSwipedDownMiniPlayer = relativeY in 0.82f..0.96f && nodeBounds.height() <= (winHeight * 0.16f)

        return isInPortraitTopPlayer || isInSwipedDownMiniPlayer
    }

    /**
     * Traverses up the ancestor chain (recycled properly) to verify the node is not inside a
     * RecyclerView feed, search results list, or below-player engagement/companion banner.
     */
    private fun isNodeInsideYouTubeIgnoredFeed(node: AccessibilityNodeInfo): Boolean {
        var parent: AccessibilityNodeInfo? = node.parent
        var depth = 0
        var isIgnored = false
        while (parent != null && depth < 6) {
            val viewId = parent.viewIdResourceName ?: ""
            val className = parent.className?.toString() ?: ""
            if (YOUTUBE_IGNORED_FEED_VIEW_IDS.any { viewId.equals(it, ignoreCase = true) } ||
                className.contains("RecyclerView", ignoreCase = true)
            ) {
                isIgnored = true
            }
            val nextParent = if (!isIgnored) parent.parent else null
            recycleNodeSafely(parent)
            parent = nextParent
            depth++
        }
        recycleNodeSafely(parent)
        return isIgnored
    }

    // =============================================================================================
    // SPOTIFY DETECTION ENGINE (True Audio/Video Ads vs. Ignored Static Banner Ads + Screen-Off)
    // =============================================================================================

    private fun processSpotifyWindows(prefs: SufiPreferencesState) {
        val rootNode = rootInActiveWindow ?: return
        try {
            // Optional Auto-Skip for clickable video/interstitial dismiss buttons inside player overlay
            if (prefs.spotifySkipEnabled) {
                val now = System.currentTimeMillis()
                if (now - lastSkipActionTimestampMs >= SKIP_ACTION_COOLDOWN_MS) {
                    val skipped = tryClickSpotifyInterstitialSkip(rootNode)
                    if (skipped) {
                        lastSkipActionTimestampMs = now
                        if (volumeController.isCurrentlyMutedForAd()) {
                            volumeController.onAdEnded(
                                reason = "Spotify Ad Skipped",
                                recordAnalyticsOnEnd = false
                            )
                        }
                        serviceScope.launch {
                            repository.recordAdAction(
                                appSource = MediaAppSource.SPOTIFY,
                                actionType = AdActionType.SKIPPED,
                                nodeDetails = "Spotify Ad Skip"
                            )
                        }
                        return
                    }
                }
            }

            if (!prefs.spotifyMuteEnabled) return

            val evaluation = inspectSpotifyTrueAudioOrVideoAd(rootNode)
            if (evaluation.isTrueAdPlaying) {
                volumeController.onAdStarted(
                    source = MediaAppSource.SPOTIFY,
                    targetVolumePercent = prefs.targetAdVolumePercent,
                    triggerReason = evaluation.triggerReason
                )
            } else if (volumeController.isCurrentlyMutedForAd()) {
                volumeController.onAdEnded(
                    reason = "Spotify track playback resumed",
                    recordAnalyticsOnEnd = true
                )
            }
        } finally {
            recycleNodeSafely(rootNode)
        }
    }

    private data class SpotifyAdEvaluation(
        val isTrueAdPlaying: Boolean,
        val triggerReason: String
    )

    /**
     * Evaluates the 3 strict true audio/video ad rules for Spotify while ignoring static visual
     * banner cards labeled "Advertisement" or "Sponsored" in the home/browse feed:
     * 1. Primary Now-Playing track title node itself equals "Advertisement" or "Spotify", OR
     * 2. Playback controls show the Next/Skip button (contentDescription containing "Next") is
     *    disabled (isEnabled == false) while playback is active, OR
     * 3. A "Learn More" / "Sponsored" ad overlay replaces the standard album artwork player view.
     */
    private fun inspectSpotifyTrueAudioOrVideoAd(rootNode: AccessibilityNodeInfo): SpotifyAdEvaluation {
        // Check 1: Primary Now-Playing track title node
        val primaryTrackTitle = extractSpotifyPrimaryTrackTitle(rootNode)

        // Check 2: Playback controls Next button disabled while playback is active
        val (isNextFound, isNextEnabled, isPlaybackActive) = inspectSpotifyPlaybackControls(rootNode)

        // Check 3: "Learn More" / "Sponsored" ad overlay replacing standard album artwork player view
        val hasAdOverlayInPlayer = detectSpotifyArtworkAdOverlay(rootNode, isPlaybackActive, isNextFound)

        val isTrueAd = evaluateSpotifyTrueAdState(
            primaryTrackTitle = primaryTrackTitle,
            isNextButtonFound = isNextFound,
            isNextButtonEnabled = isNextEnabled,
            isPlaybackActive = isPlaybackActive,
            hasAdOverlayInArtworkBounds = hasAdOverlayInPlayer
        )

        if (!isTrueAd) {
            return SpotifyAdEvaluation(isTrueAdPlaying = false, triggerReason = "")
        }

        val reason = when {
            primaryTrackTitle?.equals("Advertisement", ignoreCase = true) == true ||
                primaryTrackTitle?.equals("Spotify", ignoreCase = true) == true ->
                "Now-Playing title is '$primaryTrackTitle'"
            isNextFound && !isNextEnabled && isPlaybackActive ->
                "Next track button disabled during active playback"
            else ->
                "Ad overlay ('Learn More' / 'Sponsored') replaced album artwork player"
        }

        return SpotifyAdEvaluation(isTrueAdPlaying = true, triggerReason = reason)
    }

    private fun extractSpotifyPrimaryTrackTitle(rootNode: AccessibilityNodeInfo): String? {
        for (titleViewId in SPOTIFY_TRACK_TITLE_VIEW_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(titleViewId) ?: continue
            var resolvedTitle: String? = null
            for (node in nodes) {
                if (resolvedTitle == null) {
                    val txt = node.text?.toString()?.trim()
                    if (!txt.isNullOrEmpty()) {
                        resolvedTitle = txt
                    }
                }
            }
            recycleNodeList(nodes)
            if (resolvedTitle != null) return resolvedTitle
        }
        return null
    }

    /**
     * Returns Triple(isNextButtonFound, isNextButtonEnabled, isPlaybackActive).
     * Active playback is verified by presence of a Pause button (`contentDescription` containing "Pause").
     */
    private fun inspectSpotifyPlaybackControls(rootNode: AccessibilityNodeInfo): Triple<Boolean, Boolean, Boolean> {
        var isNextFound = false
        var isNextEnabled = true
        var isPlaybackActive = false

        // 1. Check Pause button to verify playback is active
        val pauseNodes = rootNode.findAccessibilityNodeInfosByText("Pause") ?: emptyList()
        for (node in pauseNodes) {
            val desc = node.contentDescription?.toString() ?: ""
            if (desc.contains("Pause", ignoreCase = true)) {
                isPlaybackActive = true
            }
        }
        recycleNodeList(pauseNodes)

        // 2. Check explicit Next button view IDs first
        for (nextId in SPOTIFY_NEXT_BUTTON_VIEW_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(nextId) ?: continue
            for (node in nodes) {
                if (!isNextFound) {
                    isNextFound = true
                    isNextEnabled = node.isEnabled
                }
            }
            recycleNodeList(nodes)
            if (isNextFound) break
        }

        // 3. Fallback to searching nodes whose contentDescription contains "Next"
        if (!isNextFound) {
            val nextNodes = rootNode.findAccessibilityNodeInfosByText("Next") ?: emptyList()
            for (node in nextNodes) {
                if (!isNextFound) {
                    val desc = node.contentDescription?.toString() ?: ""
                    if (desc.contains("Next", ignoreCase = true)) {
                        isNextFound = true
                        isNextEnabled = node.isEnabled
                    }
                }
            }
            recycleNodeList(nextNodes)
        }

        return Triple(isNextFound, isNextEnabled, isPlaybackActive)
    }

    /**
     * Checks if a full-player "Learn More" / "Sponsored" ad overlay has replaced the standard
     * album artwork player view (requiring that we are on the full Now-Playing player screen with
     * playback controls present, NOT scrolling a home/browse feed with static banner cards).
     */
    private fun detectSpotifyArtworkAdOverlay(
        rootNode: AccessibilityNodeInfo,
        isPlaybackActive: Boolean,
        hasPlaybackControlsOnScreen: Boolean
    ): Boolean {
        if (!isPlaybackActive && !hasPlaybackControlsOnScreen) {
            return false
        }

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val winHeight = winRect.height().coerceAtLeast(1)

        // Check if explicit artwork or ad overlay container exists in the upper-middle player region
        var hasFullPlayerSurface = false
        for (artId in SPOTIFY_ARTWORK_CONTAINER_VIEW_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(artId) ?: continue
            if (nodes.isNotEmpty()) {
                hasFullPlayerSurface = true
            }
            recycleNodeList(nodes)
        }

        val learnMoreNodes = rootNode.findAccessibilityNodeInfosByText("Learn More") ?: emptyList()
        var foundAdCtaInArtworkRegion = false
        for (node in learnMoreNodes) {
            if (!foundAdCtaInArtworkRegion && node.isVisibleToUser && !isNodeInsideScrollableFeedList(node)) {
                val r = Rect()
                node.getBoundsInScreen(r)
                val relY = (r.centerY() - winRect.top).toFloat() / winHeight.toFloat()
                // In Spotify's full Now-Playing ad view, the "Learn More" CTA sits inside the artwork/player zone (0.15..0.78)
                if (relY in 0.15f..0.78f && (hasFullPlayerSurface || hasPlaybackControlsOnScreen)) {
                    foundAdCtaInArtworkRegion = true
                }
            }
        }
        recycleNodeList(learnMoreNodes)

        return foundAdCtaInArtworkRegion
    }

    private fun isNodeInsideScrollableFeedList(node: AccessibilityNodeInfo): Boolean {
        var parent: AccessibilityNodeInfo? = node.parent
        var depth = 0
        var insideFeed = false
        while (parent != null && depth < 6) {
            val cls = parent.className?.toString() ?: ""
            if (cls.contains("RecyclerView", ignoreCase = true) ||
                cls.contains("ListView", ignoreCase = true) ||
                cls.contains("ScrollView", ignoreCase = true)
            ) {
                insideFeed = true
            }
            val next = if (!insideFeed) parent.parent else null
            recycleNodeSafely(parent)
            parent = next
            depth++
        }
        recycleNodeSafely(parent)
        return insideFeed
    }

    private fun tryClickSpotifyInterstitialSkip(rootNode: AccessibilityNodeInfo): Boolean {
        val skipMatches = rootNode.findAccessibilityNodeInfosByText("Skip") ?: return false
        var clicked = false
        for (node in skipMatches) {
            if (!clicked) {
                val txt = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                if (txt == "skip ad" || txt == "skip video" || desc == "skip ad") {
                    clicked = performClickOnNodeOrClickableParent(node)
                }
            }
        }
        recycleNodeList(skipMatches)
        return clicked
    }

    /**
     * Background / Screen-Off Support for Spotify:
     * When the screen is turned off or Spotify is playing in the background, Android dispatches
     * `TYPE_NOTIFICATION_STATE_CHANGED` whenever the Spotify media notification updates its track title.
     * We inspect the `Notification.EXTRA_TITLE` and event text to detect `"Advertisement"` or `"Spotify"`
     * ad tracks and seamlessly fade volume down/up even with the screen off.
     */
    private fun handleSpotifyBackgroundNotification(
        event: AccessibilityEvent,
        prefs: SufiPreferencesState
    ) {
        if (!prefs.spotifyMuteEnabled) return

        var notificationTitle = ""
        val parcelable = event.parcelableData
        if (parcelable is Notification) {
            val extras = parcelable.extras
            notificationTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        }

        if (notificationTitle.isEmpty() && event.text.isNotEmpty()) {
            notificationTitle = event.text.firstOrNull()?.toString()?.trim() ?: ""
        }

        if (notificationTitle.isEmpty()) return

        val lowerTitle = notificationTitle.lowercase()
        val isBackgroundAd = lowerTitle == "advertisement" ||
            lowerTitle == "spotify" ||
            lowerTitle.startsWith("advertisement •") ||
            lowerTitle.startsWith("advertisement -")

        if (isBackgroundAd) {
            volumeController.onAdStarted(
                source = MediaAppSource.SPOTIFY,
                targetVolumePercent = prefs.targetAdVolumePercent,
                triggerReason = "Background/Screen-Off Notification ('$notificationTitle')"
            )
        } else if (volumeController.isCurrentlyMutedForAd()) {
            volumeController.onAdEnded(
                reason = "Background Spotify track resumed ('$notificationTitle')",
                recordAnalyticsOnEnd = true
            )
        }
    }

    // =============================================================================================
    // WINDOW COLLECTION & SAFE NODE RECYCLING UTILITIES
    // =============================================================================================

    /**
     * Collects root `AccessibilityNodeInfo` instances for [targetPackage] across active and
     * interactive PiP / split-screen windows. Caller is responsible for recycling returned roots.
     */
    private fun collectTargetPackageWindowRoots(
        targetPackage: String,
        onlyPipOrMultiWindow: Boolean = false
    ): List<Pair<AccessibilityNodeInfo, Boolean>> {
        val result = mutableListOf<Pair<AccessibilityNodeInfo, Boolean>>()

        try {
            val interactiveWindows = windows
            if (!interactiveWindows.isNullOrEmpty()) {
                for (win in interactiveWindows) {
                    val isPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        win.isInPictureInPictureMode
                    } else {
                        false
                    }
                    if (onlyPipOrMultiWindow && !isPip && win.type != AccessibilityWindowInfo.TYPE_APPLICATION) {
                        continue
                    }
                    val root = win.root ?: continue
                    val rootPkg = root.packageName?.toString() ?: ""
                    if (rootPkg == targetPackage && (!onlyPipOrMultiWindow || isPip)) {
                        result.add(root to isPip)
                    } else {
                        recycleNodeSafely(root)
                    }
                }
            }
        } catch (e: Exception) {
            // Fallback to rootInActiveWindow below
        }

        if (result.isEmpty() && !onlyPipOrMultiWindow) {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                if (activeRoot.packageName?.toString() == targetPackage) {
                    result.add(activeRoot to false)
                } else {
                    recycleNodeSafely(activeRoot)
                }
            }
        }

        return result
    }

    /**
     * Clicks [node] if clickable, or walks up to 4 ancestor levels (properly recycling intermediate
     * parent nodes) to click its clickable container.
     */
    private fun performClickOnNodeOrClickableParent(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.isEnabled) {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        var parent: AccessibilityNodeInfo? = node.parent
        var depth = 0
        var clicked = false
        while (parent != null && depth < 4) {
            if (parent.isClickable && parent.isEnabled) {
                clicked = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (clicked) {
                    recycleNodeSafely(parent)
                    break
                }
            }
            val nextParent = parent.parent
            recycleNodeSafely(parent)
            parent = nextParent
            depth++
        }
        recycleNodeSafely(parent)
        return clicked
    }

    @Suppress("DEPRECATION")
    private fun recycleNodeSafely(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            node.recycle()
        } catch (e: IllegalStateException) {
            // Already recycled or managed by platform
        }
    }

    private fun recycleNodeList(nodes: List<AccessibilityNodeInfo>?) {
        if (nodes.isNullOrEmpty()) return
        for (n in nodes) {
            recycleNodeSafely(n)
        }
    }

    private fun recycleRootList(roots: List<AccessibilityNodeInfo>) {
        for (r in roots) {
            recycleNodeSafely(r)
        }
    }

    private fun isSystemUiOrKeyboardPackage(pkgName: String): Boolean {
        return pkgName == "com.android.systemui" ||
            pkgName.contains("inputmethod", ignoreCase = true) ||
            pkgName.contains("keyboard", ignoreCase = true) ||
            pkgName == "android"
    }

    private fun requestTileUpdate() {
        try {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, SufiTileService::class.java)
            )
        } catch (e: Exception) {
            // Ignore if Quick Settings Tile is not active in shade
        }
    }

    override fun onInterrupt() {
        if (this::volumeController.isInitialized && volumeController.isCurrentlyMutedForAd()) {
            volumeController.onAdEnded(
                reason = "Accessibility service interrupted",
                recordAnalyticsOnEnd = false
            )
        }
    }

    override fun onDestroy() {
        if (this::volumeController.isInitialized) {
            volumeController.shutdown()
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
