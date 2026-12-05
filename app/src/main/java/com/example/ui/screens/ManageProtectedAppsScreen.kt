package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ProtectedAppInfo
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LuminousEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleBorderSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun ManageProtectedAppsScreen(
    protectedApps: List<ProtectedAppInfo>,
    searchQuery: String,
    selectedCategory: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleAppProtected: (String, Boolean) -> Unit,
    onAddCustomPackage: (String, String, (Boolean) -> Unit) -> Unit,
    onRemoveCustomPackage: (String) -> Unit,
    onBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToDashboard)

    var customPkgInput by remember { mutableStateOf("") }
    var customNameInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var addSuccessBanner by remember { mutableStateOf<String?>(null) }

    val categories = listOf("All", "UPI", "Banking", "Installed", "Custom")

    val filteredApps = remember(protectedApps, searchQuery, selectedCategory) {
        protectedApps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.displayName.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)

            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "Installed" -> app.isInstalledOnDevice
                else -> app.category.equals(selectedCategory, ignoreCase = true)
            }
            matchesQuery && matchesCategory
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("manage_protected_apps_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header Explanation Card (Zero QUERY_ALL_PACKAGES Architecture)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CyberCyan.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Smart Payment Guard",
                                tint = CyberCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Smart Payment Guard Watchdog",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Instant TYPE_WINDOW_STATE_CHANGED Bypass",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberCyan
                            )
                        }
                    }

                    Text(
                        text = "Whenever any protected app below enters the foreground, Sufi Assist immediately halts Accessibility node scanning and audio adjustments so UPI and banking security checks never block transactions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // 2. Add Custom Package Card (Sideload-Safe without QUERY_ALL_PACKAGES)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_custom_package_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, SubtleBorderSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "+ Add Custom Banking / UPI App Package",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Play Protect Safe: Sufi Assist omits QUERY_ALL_PACKAGES. Add any regional bank or wallet package ID below:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customNameInput,
                            onValueChange = {
                                customNameInput = it
                                validationError = null
                            },
                            label = { Text("App Label (e.g. Kotak)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("custom_app_name_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = SubtleBorderSlate
                            )
                        )

                        OutlinedTextField(
                            value = customPkgInput,
                            onValueChange = {
                                customPkgInput = it
                                validationError = null
                            },
                            label = { Text("Package (com.kotak.bank)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("custom_package_name_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = SubtleBorderSlate
                            )
                        )
                    }

                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmAmber
                        )
                    }

                    if (addSuccessBanner != null) {
                        Text(
                            text = addSuccessBanner!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = LuminousEmerald
                        )
                    }

                    Button(
                        onClick = {
                            onAddCustomPackage(customPkgInput, customNameInput) { success ->
                                if (success) {
                                    addSuccessBanner = "Added ${customPkgInput.trim()} to Payment Guard bypass list!"
                                    customPkgInput = ""
                                    customNameInput = ""
                                    validationError = null
                                } else {
                                    validationError = "Please enter a valid Android package name (e.g., com.bank.upiapp)"
                                    addSuccessBanner = null
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_custom_package_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminousEmerald,
                            contentColor = Color(0xFF022C22)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add to Protected Watchdog List",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3. Search & Category Filter Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search GPay, PhonePe, Paytm, BHIM, ICICI, SBI...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search protected apps",
                            tint = TextSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_protected_apps_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = SubtleBorderSlate,
                        focusedContainerColor = SlateSurface,
                        unfocusedContainerColor = SlateSurface
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { category ->
                        val selected = selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(category) },
                            label = {
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                                selectedLabelColor = CyberCyan
                            )
                        )
                    }
                }
            }
        }

        // 4. Protected Package Items List
        items(filteredApps, key = { it.packageName }) { app ->
            ProtectedAppItemCard(
                app = app,
                onToggleProtected = { enabled ->
                    onToggleAppProtected(app.packageName, enabled)
                },
                onDeleteCustom = {
                    onRemoveCustomPackage(app.packageName)
                }
            )
        }
    }
}

@Composable
private fun ProtectedAppItemCard(
    app: ProtectedAppInfo,
    onToggleProtected: (Boolean) -> Unit,
    onDeleteCustom: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("protected_app_row_${app.packageName}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (app.isProtected) CyberCyan.copy(alpha = 0.45f) else SubtleBorderSlate
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (app.isProtected) CyberCyan.copy(alpha = 0.16f) else ElevatedCardSurface
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (app.category == "Banking") {
                            Icons.Default.AccountBalance
                        } else {
                            Icons.Default.Payment
                        },
                        contentDescription = app.displayName,
                        tint = if (app.isProtected) CyberCyan else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElevatedCardSurface
                        ) {
                            Text(
                                text = app.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = app.packageName,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (app.isInstalledOnDevice) {
                                Icons.Default.CheckCircle
                            } else {
                                Icons.Default.VerifiedUser
                            },
                            contentDescription = null,
                            tint = if (app.isInstalledOnDevice) LuminousEmerald else TextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (app.isInstalledOnDevice) {
                                "Detected on Device • Auto-Sleep Ready"
                            } else {
                                "Pre-Guarded in Watchdog HashSet"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (app.isInstalledOnDevice) LuminousEmerald else TextMuted
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!app.isPreset) {
                    IconButton(
                        onClick = onDeleteCustom,
                        modifier = Modifier.testTag("delete_custom_pkg_${app.packageName}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete custom package",
                            tint = WarmAmber
                        )
                    }
                }

                Switch(
                    checked = app.isProtected,
                    onCheckedChange = onToggleProtected,
                    modifier = Modifier.testTag("switch_pkg_${app.packageName}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF042630),
                        checkedTrackColor = CyberCyan,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = ElevatedCardSurface
                    )
                )
            }
        }
    }
}
