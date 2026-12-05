package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ServiceOperationalState
import com.example.data.SufiRepository
import com.example.ui.SufiScreenDestination
import com.example.ui.SufiViewModel
import com.example.ui.screens.CalibrationAndSafetyScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ManageProtectedAppsScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.LuminousEmerald
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleBorderSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SufiRepository.getInstance(applicationContext)

        setContent {
            MyApplicationTheme {
                val sufiViewModel: SufiViewModel = viewModel(
                    factory = SufiViewModel.provideFactory(repository)
                )
                SufiAssistRootContent(viewModel = sufiViewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SufiAssistRootContent(viewModel: SufiViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Automatically refresh system AccessibilityService status whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessibilityStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val openAppInfoSettings: () -> Unit = {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Ignore in test environment if activity cannot resolve
        }
    }

    val openAccessibilitySettings: () -> Unit = {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Ignore in test environment if activity cannot resolve
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(LuminousEmerald.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Sufi Assist Emblem",
                                tint = LuminousEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Sufi Assist",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "100% Offline • Ad Skip/Mute & UPI Guard",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    val statusColor = when (uiState.preferences.operationalState) {
                        ServiceOperationalState.ACTIVE -> LuminousEmerald
                        ServiceOperationalState.SLEEPING_FOR_UPI -> CyberCyan
                        ServiceOperationalState.PAUSED -> WarmAmber
                    }
                    val statusLabel = when (uiState.preferences.operationalState) {
                        ServiceOperationalState.ACTIVE -> "ACTIVE"
                        ServiceOperationalState.SLEEPING_FOR_UPI -> "UPI SLEEP"
                        ServiceOperationalState.PAUSED -> "PAUSED"
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("top_bar_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBackground
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = SlateSurface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = uiState.currentScreen == SufiScreenDestination.DASHBOARD,
                    onClick = { viewModel.navigateTo(SufiScreenDestination.DASHBOARD) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Dashboard,
                            contentDescription = "Dashboard"
                        )
                    },
                    label = { Text("Dashboard") },
                    modifier = Modifier.testTag("nav_tab_dashboard"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LuminousEmerald,
                        selectedTextColor = LuminousEmerald,
                        indicatorColor = LuminousEmerald.copy(alpha = 0.16f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )

                NavigationBarItem(
                    selected = uiState.currentScreen == SufiScreenDestination.MANAGE_PROTECTED_APPS,
                    onClick = { viewModel.navigateTo(SufiScreenDestination.MANAGE_PROTECTED_APPS) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Payment Guard"
                        )
                    },
                    label = { Text("Payment Guard") },
                    modifier = Modifier.testTag("nav_tab_payment_guard"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberCyan,
                        selectedTextColor = CyberCyan,
                        indicatorColor = CyberCyan.copy(alpha = 0.16f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )

                NavigationBarItem(
                    selected = uiState.currentScreen == SufiScreenDestination.CALIBRATION_AND_SAFETY,
                    onClick = { viewModel.navigateTo(SufiScreenDestination.CALIBRATION_AND_SAFETY) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Calibration"
                        )
                    },
                    label = { Text("Calibration") },
                    modifier = Modifier.testTag("nav_tab_calibration"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LuminousEmerald,
                        selectedTextColor = LuminousEmerald,
                        indicatorColor = LuminousEmerald.copy(alpha = 0.16f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { innerPadding ->
        when (uiState.currentScreen) {
            SufiScreenDestination.DASHBOARD -> {
                DashboardScreen(
                    uiState = uiState,
                    onToggleServiceActive = viewModel::setServiceActive,
                    onSimulateUpiSleep = viewModel::simulateUpiSleepToggle,
                    onSelectMonth = viewModel::selectMonth,
                    onSimulateAdEvent = viewModel::simulateAdEvent,
                    onToggleDiagnosticLog = viewModel::toggleDiagnosticLogExpanded,
                    onClearDiagnosticLogs = viewModel::clearDiagnosticLogs,
                    onNavigateToScreen = viewModel::navigateTo,
                    onOpenAppInfoSettings = openAppInfoSettings,
                    onOpenAccessibilitySettings = openAccessibilitySettings,
                    onShowRestrictedGuideModal = { viewModel.setRestrictedSettingsModalVisible(true) },
                    modifier = Modifier.padding(innerPadding)
                )
            }

            SufiScreenDestination.MANAGE_PROTECTED_APPS -> {
                ManageProtectedAppsScreen(
                    protectedApps = uiState.protectedApps,
                    searchQuery = uiState.searchQueryProtectedApps,
                    selectedCategory = uiState.selectedProtectedCategory,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectCategory = viewModel::updateSelectedCategory,
                    onToggleAppProtected = viewModel::toggleProtectedApp,
                    onAddCustomPackage = viewModel::addCustomProtectedPackage,
                    onRemoveCustomPackage = viewModel::removeCustomProtectedPackage,
                    onBackToDashboard = { viewModel.navigateTo(SufiScreenDestination.DASHBOARD) },
                    modifier = Modifier.padding(innerPadding)
                )
            }

            SufiScreenDestination.CALIBRATION_AND_SAFETY -> {
                CalibrationAndSafetyScreen(
                    preferences = uiState.preferences,
                    onSaveCalibration = viewModel::updateCalibrationSettings,
                    onOpenAppInfoSettings = openAppInfoSettings,
                    onOpenAccessibilitySettings = openAccessibilitySettings,
                    onBackToDashboard = { viewModel.navigateTo(SufiScreenDestination.DASHBOARD) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        // Visual Guide Modal for Android 13+ "Allow restricted settings"
        if (uiState.showRestrictedSettingsGuideModal) {
            RestrictedSettingsVisualGuideDialog(
                onDismiss = { viewModel.setRestrictedSettingsModalVisible(false) },
                onOpenAppInfo = {
                    viewModel.setRestrictedSettingsModalVisible(false)
                    openAppInfoSettings()
                },
                onOpenAccessibility = {
                    viewModel.setRestrictedSettingsModalVisible(false)
                    openAccessibilitySettings()
                }
            )
        }
    }
}

@Composable
private fun RestrictedSettingsVisualGuideDialog(
    onDismiss: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = WarmAmber
                )
                Text(
                    text = "Android 13+ Sideload Guide",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "When an APK is installed outside the Play Store on Android 13, 14, 15, or 16, Android disables the Accessibility switch with a 'Restricted setting' popup until you authorize it once:",
                    style = MaterialTheme.typography.bodyMedium
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedCardSurface,
                    border = BorderStroke(1.dp, SubtleBorderSlate)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = WarmAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Step 1: Open Sufi Assist App Info",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Step 2: Tap ⋮ (top-right) → 'Allow restricted settings'",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = LuminousEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Step 3: Open Accessibility → Turn ON Sufi Assist",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenAppInfo,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WarmAmber,
                    contentColor = Color(0xFF281100)
                )
            ) {
                Text("1-Tap Open App Info")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenAccessibility) {
                    Text("Accessibility", color = LuminousEmerald)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = TextSecondary)
                }
            }
        }
    )
}
