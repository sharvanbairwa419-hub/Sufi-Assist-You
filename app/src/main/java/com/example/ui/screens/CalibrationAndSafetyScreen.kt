package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SufiPreferencesState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.LuminousEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SubtleBorderSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.YouTubeCoral
import kotlin.math.roundToInt

@Composable
fun CalibrationAndSafetyScreen(
    preferences: SufiPreferencesState,
    onSaveCalibration: (
        ytSkip: Boolean,
        ytMute: Boolean,
        spSkip: Boolean,
        spMute: Boolean,
        skipSeconds: Int,
        muteSeconds: Int,
        targetAdVolumePercent: Int
    ) -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToDashboard)

    var ytSkip by remember(preferences.youtubeSkipEnabled) { mutableStateOf(preferences.youtubeSkipEnabled) }
    var ytMute by remember(preferences.youtubeMuteEnabled) { mutableStateOf(preferences.youtubeMuteEnabled) }
    var spSkip by remember(preferences.spotifySkipEnabled) { mutableStateOf(preferences.spotifySkipEnabled) }
    var spMute by remember(preferences.spotifyMuteEnabled) { mutableStateOf(preferences.spotifyMuteEnabled) }
    var skipSlider by remember(preferences.skipSecondsSavedEstimate) {
        mutableFloatStateOf(preferences.skipSecondsSavedEstimate.toFloat())
    }
    var muteSlider by remember(preferences.muteSecondsSavedEstimate) {
        mutableFloatStateOf(preferences.muteSecondsSavedEstimate.toFloat())
    }
    var targetAdVolSlider by remember(preferences.targetAdVolumePercent) {
        mutableFloatStateOf(preferences.targetAdVolumePercent.toFloat())
    }
    var savedToastVisible by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("calibration_and_safety_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Per-App Skip & Mute Rules (YouTube + Spotify)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SubtleBorderSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Ad Handling Rules",
                            tint = LuminousEmerald
                        )
                        Column {
                            Text(
                                text = "Dual Ad Handling Rules",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Configure Auto-Skip and Auto-Mute across YouTube & Spotify",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = SubtleBorderSlate)

                    RuleSwitchRow(
                        title = "YouTube Auto-Skip Ads",
                        subtitle = "Clicks 'Skip Ad' / 'Skip Ads' buttons as soon as they appear",
                        checked = ytSkip,
                        accentColor = YouTubeCoral,
                        onCheckedChange = {
                            ytSkip = it
                            savedToastVisible = false
                        },
                        testTag = "switch_yt_skip"
                    )

                    RuleSwitchRow(
                        title = "YouTube Auto-Mute Unskippable Ads",
                        subtitle = "Mutes STREAM_MUSIC when Sponsored badge is active & restores prior volume",
                        checked = ytMute,
                        accentColor = YouTubeCoral,
                        onCheckedChange = {
                            ytMute = it
                            savedToastVisible = false
                        },
                        testTag = "switch_yt_mute"
                    )

                    HorizontalDivider(color = SubtleBorderSlate)

                    RuleSwitchRow(
                        title = "Spotify Auto-Skip Ads",
                        subtitle = "Clicks dismiss/skip controls on eligible video/interstitial ads",
                        checked = spSkip,
                        accentColor = SpotifyGreen,
                        onCheckedChange = {
                            spSkip = it
                            savedToastVisible = false
                        },
                        testTag = "switch_sp_skip"
                    )

                    RuleSwitchRow(
                        title = "Spotify Auto-Mute Audio Ads",
                        subtitle = "Mutes STREAM_MUSIC during 'Advertisement' playback & unmutes on next track",
                        checked = spMute,
                        accentColor = SpotifyGreen,
                        onCheckedChange = {
                            spMute = it
                            savedToastVisible = false
                        },
                        testTag = "switch_sp_mute"
                    )
                }
            }
        }

        // 2. Dynamic Quiet Time Saved Calibration Sliders
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SubtleBorderSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Quiet Time Saved Calibration",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Tune how many seconds of ad noise each Auto-Skip and Auto-Mute saves in your monthly analytics.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Estimated Time Saved per Auto-Skip",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${skipSlider.roundToInt()} sec",
                            style = MaterialTheme.typography.labelLarge,
                            color = LuminousEmerald
                        )
                    }
                    Slider(
                        value = skipSlider,
                        onValueChange = {
                            skipSlider = it
                            savedToastVisible = false
                        },
                        valueRange = 5f..60f,
                        steps = 10,
                        colors = SliderDefaults.colors(
                            thumbColor = LuminousEmerald,
                            activeTrackColor = LuminousEmerald
                        ),
                        modifier = Modifier.testTag("slider_skip_estimate")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Estimated Time Saved per Auto-Mute",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${muteSlider.roundToInt()} sec",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberCyan
                        )
                    }
                    Slider(
                        value = muteSlider,
                        onValueChange = {
                            muteSlider = it
                            savedToastVisible = false
                        },
                        valueRange = 10f..90f,
                        steps = 15,
                        colors = SliderDefaults.colors(
                            thumbColor = CyberCyan,
                            activeTrackColor = CyberCyan
                        ),
                        modifier = Modifier.testTag("slider_mute_estimate")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Target Ad Mute Volume Level (200ms Smooth Fade)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${targetAdVolSlider.roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmAmber
                        )
                    }
                    Slider(
                        value = targetAdVolSlider,
                        onValueChange = {
                            targetAdVolSlider = it
                            savedToastVisible = false
                        },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = WarmAmber,
                            activeTrackColor = WarmAmber
                        ),
                        modifier = Modifier.testTag("slider_target_ad_volume")
                    )

                    if (savedToastVisible) {
                        Text(
                            text = "Calibration & ad rules saved to local DataStore!",
                            style = MaterialTheme.typography.labelLarge,
                            color = LuminousEmerald
                        )
                    }

                    Button(
                        onClick = {
                            onSaveCalibration(
                                ytSkip,
                                ytMute,
                                spSkip,
                                spMute,
                                skipSlider.roundToInt(),
                                muteSlider.roundToInt(),
                                targetAdVolSlider.roundToInt()
                            )
                            savedToastVisible = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_calibration_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminousEmerald,
                            contentColor = Color(0xFF022C22)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Save Rules & Calibration",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3. Play Protect & Sideload Safety Audit Card (Android 10 to Android 16)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("play_protect_safety_audit_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, LuminousEmerald.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Play Protect Compliant",
                            tint = LuminousEmerald
                        )
                        Text(
                            text = "Play Protect & Anti-Flag Audit",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                    }

                    SafetyCheckRow("Zero INTERNET Permission (100% Offline APK)")
                    SafetyCheckRow("Zero QUERY_ALL_PACKAGES (Explicit <queries> only)")
                    SafetyCheckRow("Zero SYSTEM_ALERT_WINDOW (No screen overlays)")
                    SafetyCheckRow("Zero VPN / DNS Interception Services")
                    SafetyCheckRow("Android 10 (API 29) to Android 16 (API 35) V2/V3 Signed")

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenAppInfoSettings,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarmAmber,
                                contentColor = Color(0xFF281100)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("App Info (API 33+)")
                        }

                        Button(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = Color(0xFF042630)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Accessibility")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF051912),
                checkedTrackColor = accentColor,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = ElevatedCardSurface
            )
        )
    }
}

@Composable
private fun SafetyCheckRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = LuminousEmerald,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
    }
}
