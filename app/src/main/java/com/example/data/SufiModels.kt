package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Operational state of the Sufi Assist engine.
 */
enum class ServiceOperationalState {
    ACTIVE,
    PAUSED,
    SLEEPING_FOR_UPI
}

/**
 * Supported media apps for ad skip/mute analytics.
 */
enum class MediaAppSource(val packageName: String, val displayName: String) {
    YOUTUBE("com.google.android.youtube", "YouTube"),
    SPOTIFY("com.spotify.music", "Spotify")
}

/**
 * Type of ad action performed.
 */
enum class AdActionType {
    SKIPPED,
    MUTED
}

/**
 * Room Entity storing aggregated monthly ad skip, ad mute, and quiet time statistics.
 * [monthKey] is formatted as "yyyy-MM" (e.g., "2026-12").
 * [displayMonth] is formatted as "MMMM yyyy" (e.g., "December 2026").
 */
@Entity(tableName = "monthly_stats")
data class MonthlyStatsEntity(
    @PrimaryKey
    val monthKey: String,
    val displayMonth: String,
    val youtubeSkippedCount: Int = 0,
    val youtubeMutedCount: Int = 0,
    val spotifySkippedCount: Int = 0,
    val spotifyMutedCount: Int = 0,
    val totalQuietTimeSeconds: Long = 0L,
    val lastUpdatedTimestamp: Long = System.currentTimeMillis()
) {
    val totalAdsSkipped: Int
        get() = youtubeSkippedCount + spotifySkippedCount

    val totalAdsMuted: Int
        get() = youtubeMutedCount + spotifyMutedCount

    val youtubeTotalActions: Int
        get() = youtubeSkippedCount + youtubeMutedCount

    val spotifyTotalActions: Int
        get() = spotifySkippedCount + spotifyMutedCount

    val totalActions: Int
        get() = totalAdsSkipped + totalAdsMuted
}

/**
 * Room Entity storing timestamped diagnostic log events for live troubleshooting.
 */
@Entity(tableName = "diagnostic_logs")
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val eventType: String, // "SKIP", "MUTE", "UNMUTE", "UPI_SLEEP", "UPI_WAKE", "SYSTEM"
    val appLabel: String,
    val details: String
)

/**
 * Domain model representing a payment, banking, or custom protected package in Smart Payment Guard.
 */
data class ProtectedAppInfo(
    val packageName: String,
    val displayName: String,
    val category: String, // "UPI", "Banking", "Custom", "Media"
    val isPreset: Boolean,
    val isProtected: Boolean,
    val isInstalledOnDevice: Boolean
)

/**
 * Catalog of pre-populated Indian UPI and banking apps as well as queryable packages.
 */
object PresetProtectedCatalog {
    data class PresetEntry(
        val packageName: String,
        val displayName: String,
        val category: String
    )

    val DEFAULT_PROTECTED_PACKAGES: List<PresetEntry> = listOf(
        PresetEntry("com.google.android.apps.nbu.paisa.user", "Google Pay (GPay)", "UPI"),
        PresetEntry("com.phonepe.app", "PhonePe", "UPI"),
        PresetEntry("net.one97.paytm", "Paytm", "UPI"),
        PresetEntry("in.org.npci.upiapp", "BHIM UPI", "UPI"),
        PresetEntry("in.amazon.mShop.android.shopping", "Amazon Pay", "UPI"),
        PresetEntry("com.dreamplug.androidapp", "CRED", "UPI"),
        PresetEntry("com.mobikwik_new", "MobiKwik", "UPI"),
        PresetEntry("com.freecharge.android", "Freecharge", "UPI"),
        PresetEntry("com.csam.icici.bank.imobile", "iMobile Pay (ICICI)", "Banking"),
        PresetEntry("com.sbi.lotusintouch", "YONO SBI", "Banking"),
        PresetEntry("com.snapwork.hdfc", "HDFC Bank MobileBanking", "Banking"),
        PresetEntry("com.axis.mobile", "Axis Mobile", "Banking")
    )

    val DEFAULT_PACKAGE_SET: Set<String> = DEFAULT_PROTECTED_PACKAGES.map { it.packageName }.toSet()
}
