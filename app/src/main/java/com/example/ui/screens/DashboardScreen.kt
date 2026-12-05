package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AdActionType
import com.example.data.DiagnosticLogEntity
import com.example.data.MediaAppSource
import com.example.data.MonthlyStatsEntity
import com.example.data.ServiceOperationalState
import com.example.ui.SufiDashboardUiState
import com.example.ui.SufiScreenDestination
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LuminousEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SubtleBorderSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.YouTubeCoral
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: SufiDashboardUiState,
    onToggleServiceActive: (Boolean) -> Unit,
    onSimulateUpiSleep: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onSimulateAdEvent: (MediaAppSource, AdActionType) -> Unit,
    onToggleDiagnosticLog: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onNavigateToScreen: (SufiScreenDestination) -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onShowRestrictedGuideModal: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Service Status Banner (Active / Paused / Sleeping for UPI)
        item {
            ServiceStatusHeroCard(
                operationalState = uiState.preferences.operationalState,
                isServiceActive = uiState.preferences.isServiceActive,
                activeSleepingPackage = uiState.preferences.activeSleepingPackage,
                protectedCount = uiState.preferences.enabledProtectedPackages.size,
                onToggleServiceActive = onToggleServiceActive,
                onSimulateUpiSleep = onSimulateUpiSleep
            )
        }

        // 2. Android 13+ (API 33+) "Restricted Settings" Detector Card
        item {
            RestrictedSettingsDetectorCard(
                isAndroid13OrHigher = uiState.isAndroid13OrHigher,
                isAccessibilityEnabled = uiState.isAccessibilityEnabledInSystem,
                onOpenAppInfoSettings = onOpenAppInfoSettings,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onShowVisualGuide = onShowRestrictedGuideModal
            )
        }

        // 3. Monthly Analytics Header + Historical Month Selector Dropdown
        item {
            MonthlySelectorHeader(
                selectedStats = uiState.selectedMonthStats,
                allMonths = uiState.monthlyStatsList,
                onSelectMonth = onSelectMonth
            )
        }

        // 4. Current Month Stats Cards (Skipped vs. Muted + Quiet Time Saved)
        item {
            MonthlyStatsGrid(stats = uiState.selectedMonthStats)
        }

        // 5. App-Wise Breakdown (YouTube vs. Spotify) + Quick Simulation Triggers
        item {
            AppWiseBreakdownCard(
                stats = uiState.selectedMonthStats,
                onSimulateAdEvent = onSimulateAdEvent
            )
        }

        // 6. Smart Payment Guard Quick Summary & "+ Manage Protected Apps" Action
        item {
            PaymentGuardSummaryBanner(
                protectedAppsCount = uiState.preferences.enabledProtectedPackages.size,
                installedProtectedCount = uiState.protectedApps.count { it.isProtected && it.isInstalledOnDevice },
                onManageProtectedAppsClick = {
                    onNavigateToScreen(SufiScreenDestination.MANAGE_PROTECTED_APPS)
                }
            )
        }

        // 7. Collapsible "Live Diagnostic Log" Box (last 10 actions with timestamps)
        item {
            LiveDiagnosticLogCard(
                logs = uiState.recentLogs,
                isExpanded = uiState.isDiagnosticLogExpanded,
                onToggleExpand = onToggleDiagnosticLog,
                onClearLogs = onClearDiagnosticLogs
            )
        }
    }
}

@Composable
private fun ServiceStatusHeroCard(
    operationalState: ServiceOperationalState,
    isServiceActive: Boolean,
    activeSleepingPackage: String,
    protectedCount: Int,
    onToggleServiceActive: (Boolean) -> Unit,
    onSimulateUpiSleep: () -> Unit
) {
    val accentColor = when (operationalState) {
        ServiceOperationalState.ACTIVE -> LuminousEmerald
        ServiceOperationalState.SLEEPING_FOR_UPI -> CyberCyan
        ServiceOperationalState.PAUSED -> WarmAmber
    }

    val statusTitle = when (operationalState) {
        ServiceOperationalState.ACTIVE -> "Sufi Assist Active"
        ServiceOperationalState.SLEEPING_FOR_UPI -> "Sleeping for UPI Guard"
        ServiceOperationalState.PAUSED -> "Sufi Assist Paused"
    }

    val statusSubtitle = when (operationalState) {
        ServiceOperationalState.ACTIVE ->
            "Auto-skipping & muting ads on YouTube and Spotify • 100% Offline"
        ServiceOperationalState.SLEEPING_FOR_UPI ->
            "Bypass Mode active for ${activeSleepingPackage.ifBlank { "UPI / Banking App" }} • Zero UI scanning or volume changes"
        ServiceOperationalState.PAUSED ->
            "Ad skipping & muting paused • Toggle switch or Quick Settings Tile to resume"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_status_hero_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_sanctuary_1796478991812),
                contentDescription = "Sufi Assist background graphic",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(24.dp)),
                alpha = 0.22f
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                SlateSurface.copy(alpha = 0.65f),
                                SlateSurface.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.18f))
                                .border(1.dp, accentColor.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (operationalState) {
                                    ServiceOperationalState.ACTIVE -> Icons.Default.VerifiedUser
                                    ServiceOperationalState.SLEEPING_FOR_UPI -> Icons.Default.Shield
                                    ServiceOperationalState.PAUSED -> Icons.Default.PauseCircle
                                },
                                contentDescription = statusTitle,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Text(
                                    text = statusTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = "Zero-Network Anti-Flag Architecture • $protectedCount UPI/Bank Apps Guarded",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor
                            )
                        }
                    }

                    Switch(
                        checked = isServiceActive,
                        onCheckedChange = onToggleServiceActive,
                        modifier = Modifier.testTag("master_service_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF022C22),
                            checkedTrackColor = LuminousEmerald,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = ElevatedCardSurface
                        )
                    )
                }

                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                // State Selector / UPI Sleep Handover Test Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPillBadge(
                        label = "ACTIVE",
                        isSelected = operationalState == ServiceOperationalState.ACTIVE,
                        activeColor = LuminousEmerald,
                        onClick = { onToggleServiceActive(true) },
                        testTag = "status_pill_active"
                    )
                    StatusPillBadge(
                        label = "PAUSED",
                        isSelected = operationalState == ServiceOperationalState.PAUSED,
                        activeColor = WarmAmber,
                        onClick = { onToggleServiceActive(false) },
                        testTag = "status_pill_paused"
                    )
                    StatusPillBadge(
                        label = if (operationalState == ServiceOperationalState.SLEEPING_FOR_UPI) {
                            "UPI SLEEP (ON)"
                        } else {
                            "TEST UPI SLEEP"
                        },
                        isSelected = operationalState == ServiceOperationalState.SLEEPING_FOR_UPI,
                        activeColor = CyberCyan,
                        onClick = onSimulateUpiSleep,
                        testTag = "status_pill_upi_sleep"
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPillBadge(
    label: String,
    isSelected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = if (isSelected) activeColor.copy(alpha = 0.22f) else ElevatedCardSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) activeColor else SubtleBorderSlate
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) activeColor else TextSecondary,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun RestrictedSettingsDetectorCard(
    isAndroid13OrHigher: Boolean,
    isAccessibilityEnabled: Boolean,
    onOpenAppInfoSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onShowVisualGuide: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restricted_settings_detector_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAccessibilityEnabled) {
                ElevatedCardSurface.copy(alpha = 0.7f)
            } else {
                Color(0xFF231B10)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isAccessibilityEnabled) LuminousEmerald.copy(alpha = 0.4f) else WarmAmber.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isAccessibilityEnabled) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.WarningAmber
                        },
                        contentDescription = "Restricted Settings Detector",
                        tint = if (isAccessibilityEnabled) LuminousEmerald else WarmAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (isAccessibilityEnabled) {
                                "Accessibility Service Connected"
                            } else if (isAndroid13OrHigher) {
                                "Android 13+ Restricted Settings Detector"
                            } else {
                                "Accessibility Permission Required"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isAccessibilityEnabled) {
                                "Sideload safety verified • SufiAccessibilityService is active"
                            } else {
                                "Sideloaded APK detected? Unblock 'Restricted settings' in 1 tap before enabling Accessibility."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onShowVisualGuide,
                    modifier = Modifier.testTag("restricted_settings_guide_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "View Restricted Settings visual guide",
                        tint = WarmAmber
                    )
                }
            }

            if (!isAccessibilityEnabled) {
                // Visual 3-Step Micro-Guide inside card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, SubtleBorderSlate),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "HOW TO UNBLOCK ON ANDROID 13–16:",
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmAmber
                        )
                        Text(
                            text = "1. Tap '1-Tap Open App Info' below.\n2. Tap the ⋮ menu (top-right corner) → Select 'Allow restricted settings'.\n3. Return and tap 'Enable Accessibility'.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenAppInfoSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_app_info_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WarmAmber,
                        contentColor = Color(0xFF281100)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "1-Tap App Info",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_accessibility_settings_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ElevatedCardSurface,
                        contentColor = LuminousEmerald
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Accessibility",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlySelectorHeader(
    selectedStats: MonthlyStatsEntity,
    allMonths: List<MonthlyStatsEntity>,
    onSelectMonth: (String) -> Unit
) {
    var dropdownExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Local Monthly Analytics",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Text(
                text = "Stored 100% on-device via Room SQLite",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        Box {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { dropdownExpanded = true }
                    .testTag("month_selector_dropdown_button"),
                shape = RoundedCornerShape(14.dp),
                color = ElevatedCardSurface,
                border = BorderStroke(1.dp, LuminousEmerald.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Select month",
                        tint = LuminousEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = selectedStats.displayMonth,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = "Expand months",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = dropdownExpanded,
                onDismissRequest = { dropdownExpanded = false },
                modifier = Modifier.background(SlateSurface)
            ) {
                allMonths.forEach { monthItem ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = monthItem.displayMonth,
                                    color = if (monthItem.monthKey == selectedStats.monthKey) {
                                        LuminousEmerald
                                    } else {
                                        TextPrimary
                                    },
                                    fontWeight = if (monthItem.monthKey == selectedStats.monthKey) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    }
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "${monthItem.totalActions} actions",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        },
                        onClick = {
                            onSelectMonth(monthItem.monthKey)
                            dropdownExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyStatsGrid(stats: MonthlyStatsEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Primary Quiet Time Saved Highlight Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quiet_time_saved_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
            border = BorderStroke(1.dp, LuminousEmerald.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Estimated Quiet Time Saved",
                            tint = LuminousEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ESTIMATED QUIET TIME SAVED",
                            style = MaterialTheme.typography.labelMedium,
                            color = LuminousEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatQuietTimeDuration(stats.totalQuietTimeSeconds),
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                        modifier = Modifier.testTag("quiet_time_value_text")
                    )
                    Text(
                        text = "${stats.totalQuietTimeSeconds} total seconds of ad noise eliminated in ${stats.displayMonth}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // Skipped vs. Muted Dual Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricStatCard(
                title = "Ads Auto-Skipped",
                count = stats.totalAdsSkipped,
                subtitle = "YouTube: ${stats.youtubeSkippedCount} • Spotify: ${stats.spotifySkippedCount}",
                icon = Icons.Default.FastForward,
                accentColor = LuminousEmerald,
                testTag = "ads_skipped_stat_card",
                modifier = Modifier.weight(1f)
            )

            MetricStatCard(
                title = "Ads Auto-Muted",
                count = stats.totalAdsMuted,
                subtitle = "YouTube: ${stats.youtubeMutedCount} • Spotify: ${stats.spotifyMutedCount}",
                icon = Icons.AutoMirrored.Filled.VolumeOff,
                accentColor = CyberCyan,
                testTag = "ads_muted_stat_card",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricStatCard(
    title: String,
    count: Int,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SubtleBorderSlate)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
            }

            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayMedium,
                color = TextPrimary
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun AppWiseBreakdownCard(
    stats: MonthlyStatsEntity,
    onSimulateAdEvent: (MediaAppSource, AdActionType) -> Unit
) {
    val total = stats.totalActions.coerceAtLeast(1)
    val ytFraction = (stats.youtubeTotalActions.toFloat() / total.toFloat()).coerceIn(0.1f, 0.9f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_wise_breakdown_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SubtleBorderSlate)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "App-Wise Breakdown (YouTube vs. Spotify)",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "${stats.totalActions} Total",
                    style = MaterialTheme.typography.labelMedium,
                    color = LuminousEmerald
                )
            }

            // Proportional Horizontal Split Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(50))
            ) {
                Box(
                    modifier = Modifier
                        .weight(if (stats.totalActions == 0) 0.5f else ytFraction)
                        .fillMaxSize()
                        .background(YouTubeCoral)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .weight(if (stats.totalActions == 0) 0.5f else (1f - ytFraction))
                        .fillMaxSize()
                        .background(SpotifyGreen)
                )
            }

            // Detailed App Rows
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // YouTube Column
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedCardSurface
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(YouTubeCoral)
                            )
                            Text(
                                text = "YouTube",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "${stats.youtubeSkippedCount} Skipped • ${stats.youtubeMutedCount} Muted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                // Spotify Column
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedCardSurface
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen)
                            )
                            Text(
                                text = "Spotify",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "${stats.spotifySkippedCount} Skipped • ${stats.spotifyMutedCount} Muted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            HorizontalDivider(color = SubtleBorderSlate)

            // Interactive Engine Test Bar to verify Room & Diagnostic updates immediately
            Text(
                text = "QUICK DIAGNOSTIC TEST TRIGGERS:",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onSimulateAdEvent(MediaAppSource.YOUTUBE, AdActionType.SKIPPED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("simulate_yt_skip_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, YouTubeCoral.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = YouTubeCoral,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+YT Skip",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = { onSimulateAdEvent(MediaAppSource.YOUTUBE, AdActionType.MUTED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("simulate_yt_mute_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, YouTubeCoral.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "+YT Mute",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = { onSimulateAdEvent(MediaAppSource.SPOTIFY, AdActionType.SKIPPED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("simulate_sp_skip_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, SpotifyGreen.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "+SP Skip",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = { onSimulateAdEvent(MediaAppSource.SPOTIFY, AdActionType.MUTED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("simulate_sp_mute_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, SpotifyGreen.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "+SP Mute",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentGuardSummaryBanner(
    protectedAppsCount: Int,
    installedProtectedCount: Int,
    onManageProtectedAppsClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_guard_summary_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CyberCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Smart Payment Guard",
                        tint = CyberCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Payment Guard (UPI Auto-Pause)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "$protectedAppsCount UPI & banking packages guarded ($installedProtectedCount detected on device)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            Button(
                onClick = onManageProtectedAppsClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manage_protected_apps_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF042630)
                )
            ) {
                Icon(
                    imageVector = Icons.Default.AddModerator,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "+ Manage Protected Apps",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LiveDiagnosticLogCard(
    logs: List<DiagnosticLogEntity>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onClearLogs: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_diagnostic_log_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SubtleBorderSlate)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("diagnostic_log_header_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = "Live Diagnostic Log",
                        tint = LuminousEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Live Diagnostic Log (${logs.size}/10)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Real-time timestamped Accessibility & UPI watchdog trace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isExpanded && logs.isNotEmpty()) {
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_diagnostic_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear diagnostic logs",
                                tint = TextMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse log" else "Expand log",
                        tint = TextSecondary
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = SubtleBorderSlate)

                    if (logs.isEmpty()) {
                        Text(
                            text = "No diagnostic actions logged yet.",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        logs.forEach { log ->
                            val badgeColor = when (log.eventType) {
                                "SKIP" -> LuminousEmerald
                                "MUTE", "UNMUTE" -> CyberCyan
                                "UPI_SLEEP", "UPI_WAKE" -> WarmAmber
                                else -> TextSecondary
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0D131A),
                                border = BorderStroke(1.dp, SubtleBorderSlate.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "[${timeFormatter.format(Date(log.timestamp))}] ${log.eventType}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = badgeColor
                                        )
                                        Text(
                                            text = log.appLabel,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = log.details,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatQuietTimeDuration(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0m 0s"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "${hours}h ${minutes}m ${seconds}s"
    } else {
        "${minutes}m ${seconds}s"
    }
}
