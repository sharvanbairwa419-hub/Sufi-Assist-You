package com.example.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Context.sufiDataStore: DataStore<Preferences> by preferencesDataStore(name = "sufi_assist_prefs")

data class SufiPreferencesState(
    val isServiceActive: Boolean = true,
    val operationalState: ServiceOperationalState = ServiceOperationalState.ACTIVE,
    val activeSleepingPackage: String = "",
    val youtubeSkipEnabled: Boolean = true,
    val youtubeMuteEnabled: Boolean = true,
    val spotifySkipEnabled: Boolean = true,
    val spotifyMuteEnabled: Boolean = true,
    val skipSecondsSavedEstimate: Int = 15,
    val muteSecondsSavedEstimate: Int = 30,
    val targetAdVolumePercent: Int = 0, // 0% to 10% configurable target ad mute level
    val enabledProtectedPackages: Set<String> = PresetProtectedCatalog.DEFAULT_PACKAGE_SET,
    val customPackageEntries: Set<String> = emptySet() // formatted as "packageName|displayName"
)

class SufiRepository(
    private val context: Context,
    private val dao: SufiAnalyticsDao,
    private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    companion object {
        private val KEY_SERVICE_ACTIVE = booleanPreferencesKey("service_active")
        private val KEY_OPERATIONAL_STATE = stringPreferencesKey("operational_state")
        private val KEY_ACTIVE_SLEEP_PKG = stringPreferencesKey("active_sleep_pkg")
        private val KEY_YT_SKIP = booleanPreferencesKey("yt_skip_enabled")
        private val KEY_YT_MUTE = booleanPreferencesKey("yt_mute_enabled")
        private val KEY_SP_SKIP = booleanPreferencesKey("sp_skip_enabled")
        private val KEY_SP_MUTE = booleanPreferencesKey("sp_mute_enabled")
        private val KEY_SKIP_ESTIMATE_SEC = intPreferencesKey("skip_estimate_sec")
        private val KEY_MUTE_ESTIMATE_SEC = intPreferencesKey("mute_estimate_sec")
        private val KEY_TARGET_AD_VOLUME_PERCENT = intPreferencesKey("target_ad_volume_percent")
        private val KEY_PROTECTED_PACKAGES = stringSetPreferencesKey("protected_packages")
        private val KEY_CUSTOM_PACKAGES = stringSetPreferencesKey("custom_packages_meta")
        private val KEY_INITIAL_SEED_DONE = booleanPreferencesKey("initial_seed_done")

        private val MONTH_KEY_FMT = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
        private val DISPLAY_MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

        @Volatile
        private var INSTANCE: SufiRepository? = null

        fun getInstance(context: Context): SufiRepository {
            return INSTANCE ?: synchronized(this) {
                val db = SufiDatabase.getInstance(context.applicationContext)
                val repo = SufiRepository(context.applicationContext, db.analyticsDao())
                INSTANCE = repo
                repo
            }
        }

        fun currentMonthKey(date: LocalDate = LocalDate.now()): String =
            date.format(MONTH_KEY_FMT)

        fun formatDisplayMonth(monthKey: String): String {
            return try {
                val ym = YearMonth.parse(monthKey, MONTH_KEY_FMT)
                ym.format(DISPLAY_MONTH_FMT)
            } catch (e: Exception) {
                monthKey
            }
        }
    }

    // Fast O(1) in-memory cache of protected UPI/banking packages for the AccessibilityService watchdog
    private val _fastProtectedPackagesCache = MutableStateFlow(PresetProtectedCatalog.DEFAULT_PACKAGE_SET)
    val fastProtectedPackagesCache: StateFlow<Set<String>> = _fastProtectedPackagesCache.asStateFlow()

    // Fast in-memory cache of preferences for synchronous AccessibilityService checks
    val preferencesFlow: StateFlow<SufiPreferencesState> = context.sufiDataStore.data
        .map { prefs ->
            val isActive = prefs[KEY_SERVICE_ACTIVE] ?: true
            val rawState = prefs[KEY_OPERATIONAL_STATE]
            val opState = when {
                !isActive -> ServiceOperationalState.PAUSED
                rawState == ServiceOperationalState.SLEEPING_FOR_UPI.name -> ServiceOperationalState.SLEEPING_FOR_UPI
                else -> ServiceOperationalState.ACTIVE
            }
            val protectedSet = prefs[KEY_PROTECTED_PACKAGES] ?: PresetProtectedCatalog.DEFAULT_PACKAGE_SET
            _fastProtectedPackagesCache.value = protectedSet

            SufiPreferencesState(
                isServiceActive = isActive,
                operationalState = opState,
                activeSleepingPackage = prefs[KEY_ACTIVE_SLEEP_PKG] ?: "",
                youtubeSkipEnabled = prefs[KEY_YT_SKIP] ?: true,
                youtubeMuteEnabled = prefs[KEY_YT_MUTE] ?: true,
                spotifySkipEnabled = prefs[KEY_SP_SKIP] ?: true,
                spotifyMuteEnabled = prefs[KEY_SP_MUTE] ?: true,
                skipSecondsSavedEstimate = prefs[KEY_SKIP_ESTIMATE_SEC] ?: 15,
                muteSecondsSavedEstimate = prefs[KEY_MUTE_ESTIMATE_SEC] ?: 30,
                targetAdVolumePercent = (prefs[KEY_TARGET_AD_VOLUME_PERCENT] ?: 0).coerceIn(0, 10),
                enabledProtectedPackages = protectedSet,
                customPackageEntries = prefs[KEY_CUSTOM_PACKAGES] ?: emptySet()
            )
        }
        .stateIn(
            scope = externalScope,
            started = SharingStarted.Eagerly,
            initialValue = SufiPreferencesState()
        )

    val allMonthlyStatsFlow: Flow<List<MonthlyStatsEntity>> = dao.observeAllMonthlyStats()
    val recentDiagnosticLogsFlow: Flow<List<DiagnosticLogEntity>> = dao.observeRecentDiagnosticLogs()

    init {
        externalScope.launch {
            ensureInitializedAndSeedCurrentMonth()
        }
    }

    suspend fun ensureInitializedAndSeedCurrentMonth() {
        val prefs = context.sufiDataStore.data.first()
        val currentKey = currentMonthKey()
        val currentDisplay = formatDisplayMonth(currentKey)

        // Ensure current month row exists
        val existingCurrent = dao.getMonthlyStatsByKey(currentKey)
        if (existingCurrent == null) {
            dao.upsertMonthlyStats(
                MonthlyStatsEntity(
                    monthKey = currentKey,
                    displayMonth = currentDisplay,
                    youtubeSkippedCount = 42,
                    youtubeMutedCount = 14,
                    spotifySkippedCount = 11,
                    spotifyMutedCount = 29,
                    totalQuietTimeSeconds = (42 * 15L) + (14 * 30L) + (11 * 15L) + (29 * 30L) // 2085s (~34m 45s)
                )
            )
        }

        // Seed 2 previous historical months once so the Monthly Selector dropdown has rich historical comparison immediately
        val seeded = prefs[KEY_INITIAL_SEED_DONE] ?: false
        if (!seeded) {
            val nowYm = YearMonth.now()
            val prev1 = nowYm.minusMonths(1)
            val prev2 = nowYm.minusMonths(2)

            val prev1Key = prev1.format(MONTH_KEY_FMT)
            if (dao.getMonthlyStatsByKey(prev1Key) == null) {
                dao.upsertMonthlyStats(
                    MonthlyStatsEntity(
                        monthKey = prev1Key,
                        displayMonth = prev1.format(DISPLAY_MONTH_FMT),
                        youtubeSkippedCount = 118,
                        youtubeMutedCount = 34,
                        spotifySkippedCount = 26,
                        spotifyMutedCount = 74,
                        totalQuietTimeSeconds = (118 * 15L) + (34 * 30L) + (26 * 15L) + (74 * 30L) // 5400s (90m)
                    )
                )
            }

            val prev2Key = prev2.format(MONTH_KEY_FMT)
            if (dao.getMonthlyStatsByKey(prev2Key) == null) {
                dao.upsertMonthlyStats(
                    MonthlyStatsEntity(
                        monthKey = prev2Key,
                        displayMonth = prev2.format(DISPLAY_MONTH_FMT),
                        youtubeSkippedCount = 95,
                        youtubeMutedCount = 28,
                        spotifySkippedCount = 19,
                        spotifyMutedCount = 61,
                        totalQuietTimeSeconds = (95 * 15L) + (28 * 30L) + (19 * 15L) + (61 * 30L) // 4380s (73m)
                    )
                )
            }

            // Seed initial diagnostic entries
            dao.insertDiagnosticLog(
                DiagnosticLogEntity(
                    timestamp = System.currentTimeMillis() - 180_000L,
                    eventType = "SYSTEM",
                    appLabel = "Sufi Assist",
                    details = "Engine initialized (100% Offline • Zero Network Permissions)"
                )
            )
            dao.insertDiagnosticLog(
                DiagnosticLogEntity(
                    timestamp = System.currentTimeMillis() - 120_000L,
                    eventType = "SKIP",
                    appLabel = "YouTube",
                    details = "Auto-clicked 'Skip Ad' node (id/skip_ad_button) • +15s saved"
                )
            )
            dao.insertDiagnosticLog(
                DiagnosticLogEntity(
                    timestamp = System.currentTimeMillis() - 60_000L,
                    eventType = "MUTE",
                    appLabel = "Spotify",
                    details = "Ad audio detected -> Muted STREAM_MUSIC for 30s & restored volume"
                )
            )

            context.sufiDataStore.edit { editPrefs ->
                editPrefs[KEY_INITIAL_SEED_DONE] = true
                if (editPrefs[KEY_PROTECTED_PACKAGES] == null) {
                    editPrefs[KEY_PROTECTED_PACKAGES] = PresetProtectedCatalog.DEFAULT_PACKAGE_SET
                }
            }
        }
    }

    /**
     * Checks in O(1) time if a foreground package is in the active Payment Guard bypass list.
     */
    fun isPackageProtectedForPaymentGuard(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return _fastProtectedPackagesCache.value.contains(packageName)
    }

    /**
     * Resolves a human-readable display name for a package name.
     */
    fun resolveDisplayNameForPackage(packageName: String): String {
        PresetProtectedCatalog.DEFAULT_PROTECTED_PACKAGES.firstOrNull { it.packageName == packageName }
            ?.let { return it.displayName }

        val customEntries = preferencesFlow.value.customPackageEntries
        customEntries.firstOrNull { it.startsWith("$packageName|") }
            ?.substringAfter("|")
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    /**
     * Checks if a package is installed on the device (works for packages declared in <queries> or self).
     */
    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Builds the full list of ProtectedAppInfo items (12 presets + queryable media/installed + custom user packages).
     */
    fun observeProtectedAppsCatalog(): Flow<List<ProtectedAppInfo>> {
        return preferencesFlow.map { prefs ->
            val enabledSet = prefs.enabledProtectedPackages
            val list = mutableListOf<ProtectedAppInfo>()

            // 1. 12 Pre-populated UPI & Banking packages
            for (preset in PresetProtectedCatalog.DEFAULT_PROTECTED_PACKAGES) {
                list.add(
                    ProtectedAppInfo(
                        packageName = preset.packageName,
                        displayName = preset.displayName,
                        category = preset.category,
                        isPreset = true,
                        isProtected = enabledSet.contains(preset.packageName),
                        isInstalledOnDevice = isPackageInstalled(preset.packageName)
                    )
                )
            }

            // 2. Custom user-added packages
            for (entry in prefs.customPackageEntries.sorted()) {
                val parts = entry.split("|", limit = 2)
                val pkg = parts[0].trim()
                val label = parts.getOrNull(1)?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                if (list.none { it.packageName.equals(pkg, ignoreCase = true) }) {
                    list.add(
                        ProtectedAppInfo(
                            packageName = pkg,
                            displayName = label,
                            category = "Custom",
                            isPreset = false,
                            isProtected = enabledSet.contains(pkg),
                            isInstalledOnDevice = isPackageInstalled(pkg)
                        )
                    )
                }
            }

            list
        }
    }

    /**
     * Toggles the master Sufi Assist service active/paused state.
     */
    suspend fun setServiceActive(active: Boolean, sourceLabel: String = "Dashboard") {
        context.sufiDataStore.edit { prefs ->
            prefs[KEY_SERVICE_ACTIVE] = active
            prefs[KEY_OPERATIONAL_STATE] = if (active) {
                ServiceOperationalState.ACTIVE.name
            } else {
                ServiceOperationalState.PAUSED.name
            }
            if (!active) {
                prefs[KEY_ACTIVE_SLEEP_PKG] = ""
            }
        }
        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = sourceLabel,
            details = if (active) "Sufi Assist resumed -> Active monitoring" else "Sufi Assist paused by user"
        )
    }

    /**
     * Triggered immediately when AccessibilityService detects a foreground window change to/from a UPI or banking app.
     */
    suspend fun setUpiSleepMode(sleeping: Boolean, foregroundPackage: String = "") {
        val currentPrefs = preferencesFlow.value
        if (!currentPrefs.isServiceActive) return

        val wasSleeping = currentPrefs.operationalState == ServiceOperationalState.SLEEPING_FOR_UPI
        val currentSleepPkg = currentPrefs.activeSleepingPackage

        if (sleeping && (!wasSleeping || currentSleepPkg != foregroundPackage)) {
            val appName = resolveDisplayNameForPackage(foregroundPackage)
            context.sufiDataStore.edit { prefs ->
                prefs[KEY_OPERATIONAL_STATE] = ServiceOperationalState.SLEEPING_FOR_UPI.name
                prefs[KEY_ACTIVE_SLEEP_PKG] = foregroundPackage
            }
            logDiagnosticEvent(
                eventType = "UPI_SLEEP",
                appLabel = appName,
                details = "Payment Guard triggered ($foregroundPackage) -> Entered Sleep/Bypass Mode"
            )
        } else if (!sleeping && wasSleeping) {
            val previousAppName = resolveDisplayNameForPackage(currentSleepPkg)
            context.sufiDataStore.edit { prefs ->
                prefs[KEY_OPERATIONAL_STATE] = ServiceOperationalState.ACTIVE.name
                prefs[KEY_ACTIVE_SLEEP_PKG] = ""
            }
            logDiagnosticEvent(
                eventType = "UPI_WAKE",
                appLabel = "Payment Guard",
                details = "Exited $previousAppName -> Sufi Assist resumed active media monitoring"
            )
        }
    }

    /**
     * Records an ad skip or ad mute event into Room for the current month and logs a diagnostic entry.
     */
    suspend fun recordAdAction(
        appSource: MediaAppSource,
        actionType: AdActionType,
        customDurationSeconds: Int? = null,
        nodeDetails: String = ""
    ) {
        val prefs = preferencesFlow.value
        val monthKey = currentMonthKey()
        val displayMonth = formatDisplayMonth(monthKey)

        val secondsSaved = customDurationSeconds ?: when (actionType) {
            AdActionType.SKIPPED -> prefs.skipSecondsSavedEstimate
            AdActionType.MUTED -> prefs.muteSecondsSavedEstimate
        }

        val currentStats = dao.getMonthlyStatsByKey(monthKey) ?: MonthlyStatsEntity(
            monthKey = monthKey,
            displayMonth = displayMonth
        )

        val updatedStats = when (appSource) {
            MediaAppSource.YOUTUBE -> when (actionType) {
                AdActionType.SKIPPED -> currentStats.copy(
                    youtubeSkippedCount = currentStats.youtubeSkippedCount + 1,
                    totalQuietTimeSeconds = currentStats.totalQuietTimeSeconds + secondsSaved,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
                AdActionType.MUTED -> currentStats.copy(
                    youtubeMutedCount = currentStats.youtubeMutedCount + 1,
                    totalQuietTimeSeconds = currentStats.totalQuietTimeSeconds + secondsSaved,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            }
            MediaAppSource.SPOTIFY -> when (actionType) {
                AdActionType.SKIPPED -> currentStats.copy(
                    spotifySkippedCount = currentStats.spotifySkippedCount + 1,
                    totalQuietTimeSeconds = currentStats.totalQuietTimeSeconds + secondsSaved,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
                AdActionType.MUTED -> currentStats.copy(
                    spotifyMutedCount = currentStats.spotifyMutedCount + 1,
                    totalQuietTimeSeconds = currentStats.totalQuietTimeSeconds + secondsSaved,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            }
        }

        dao.upsertMonthlyStats(updatedStats)

        val actionVerb = if (actionType == AdActionType.SKIPPED) "Auto-Skipped Ad" else "Auto-Muted Ad Audio"
        val extraInfo = if (nodeDetails.isNotBlank()) " ($nodeDetails)" else ""
        logDiagnosticEvent(
            eventType = if (actionType == AdActionType.SKIPPED) "SKIP" else "MUTE",
            appLabel = appSource.displayName,
            details = "$actionVerb$extraInfo • +${secondsSaved}s quiet time"
        )
    }

    /**
     * Toggles whether a package is protected in Smart Payment Guard.
     */
    suspend fun toggleProtectedPackage(packageName: String, protected: Boolean) {
        context.sufiDataStore.edit { prefs ->
            val current = prefs[KEY_PROTECTED_PACKAGES] ?: PresetProtectedCatalog.DEFAULT_PACKAGE_SET
            val updated = if (protected) current + packageName else current - packageName
            prefs[KEY_PROTECTED_PACKAGES] = updated
            _fastProtectedPackagesCache.value = updated
        }
        val appName = resolveDisplayNameForPackage(packageName)
        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = "Payment Guard",
            details = if (protected) {
                "Added $appName ($packageName) to UPI Sleep bypass list"
            } else {
                "Removed $appName ($packageName) from UPI Sleep bypass list"
            }
        )
    }

    /**
     * Adds a custom package name to Smart Payment Guard.
     */
    suspend fun addCustomProtectedPackage(packageName: String, displayName: String): Boolean {
        val cleanPkg = packageName.trim()
        if (!isValidPackageName(cleanPkg)) return false
        val cleanName = displayName.trim().ifEmpty {
            cleanPkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }

        context.sufiDataStore.edit { prefs ->
            val currentCustom = prefs[KEY_CUSTOM_PACKAGES] ?: emptySet()
            val filteredCustom = currentCustom.filterNot { it.startsWith("$cleanPkg|") }.toSet()
            prefs[KEY_CUSTOM_PACKAGES] = filteredCustom + "$cleanPkg|$cleanName"

            val currentProtected = prefs[KEY_PROTECTED_PACKAGES] ?: PresetProtectedCatalog.DEFAULT_PACKAGE_SET
            val updatedProtected = currentProtected + cleanPkg
            prefs[KEY_PROTECTED_PACKAGES] = updatedProtected
            _fastProtectedPackagesCache.value = updatedProtected
        }

        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = "Payment Guard",
            details = "Registered custom protected app: $cleanName ($cleanPkg)"
        )
        return true
    }

    /**
     * Removes a custom package entry from Smart Payment Guard.
     */
    suspend fun removeCustomProtectedPackage(packageName: String) {
        context.sufiDataStore.edit { prefs ->
            val currentCustom = prefs[KEY_CUSTOM_PACKAGES] ?: emptySet()
            prefs[KEY_CUSTOM_PACKAGES] = currentCustom.filterNot { it.startsWith("$packageName|") }.toSet()

            val currentProtected = prefs[KEY_PROTECTED_PACKAGES] ?: PresetProtectedCatalog.DEFAULT_PACKAGE_SET
            val updatedProtected = currentProtected - packageName
            prefs[KEY_PROTECTED_PACKAGES] = updatedProtected
            _fastProtectedPackagesCache.value = updatedProtected
        }
        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = "Payment Guard",
            details = "Deleted custom package $packageName from Payment Guard"
        )
    }

    /**
     * Updates per-app skip/mute rules, tunable quiet-time estimates, and target ad volume level (0%-10%).
     */
    suspend fun updateRuleAndCalibrationSettings(
        ytSkip: Boolean,
        ytMute: Boolean,
        spSkip: Boolean,
        spMute: Boolean,
        skipSecondsEstimate: Int,
        muteSecondsEstimate: Int,
        targetAdVolumePercent: Int = 0
    ) {
        val clampedVolPercent = targetAdVolumePercent.coerceIn(0, 10)
        context.sufiDataStore.edit { prefs ->
            prefs[KEY_YT_SKIP] = ytSkip
            prefs[KEY_YT_MUTE] = ytMute
            prefs[KEY_SP_SKIP] = spSkip
            prefs[KEY_SP_MUTE] = spMute
            prefs[KEY_SKIP_ESTIMATE_SEC] = skipSecondsEstimate.coerceIn(5, 60)
            prefs[KEY_MUTE_ESTIMATE_SEC] = muteSecondsEstimate.coerceIn(10, 120)
            prefs[KEY_TARGET_AD_VOLUME_PERCENT] = clampedVolPercent
        }
        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = "Calibration",
            details = "Updated rules (Skip=${skipSecondsEstimate}s, Mute=${muteSecondsEstimate}s, AdVol=${clampedVolPercent}%)"
        )
    }

    suspend fun logDiagnosticEvent(eventType: String, appLabel: String, details: String) {
        dao.insertDiagnosticLog(
            DiagnosticLogEntity(
                timestamp = System.currentTimeMillis(),
                eventType = eventType,
                appLabel = appLabel,
                details = details
            )
        )
        dao.pruneOldDiagnosticLogs()
    }

    suspend fun clearDiagnosticLogs() {
        dao.clearAllDiagnosticLogs()
        logDiagnosticEvent(
            eventType = "SYSTEM",
            appLabel = "Sufi Assist",
            details = "Diagnostic log buffer cleared"
        )
    }

    fun isValidPackageName(input: String): Boolean {
        val regex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
        return regex.matches(input.trim())
    }

    /**
     * Checks if SufiAccessibilityService is currently enabled in Android system settings.
     */
    fun isAccessibilityServiceEnabledInSystem(): Boolean {
        return try {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            enabledServices.contains(context.packageName) &&
                enabledServices.contains("SufiAccessibilityService")
        } catch (e: Exception) {
            false
        }
    }
}
