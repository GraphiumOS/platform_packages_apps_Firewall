/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall.ui

import android.accounts.Account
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.firewall.data.AppControlRepository
import com.graphium.firewall.model.AccountVisibilityItem
import com.graphium.firewall.model.AppDetailState
import com.graphium.firewall.model.AppSwitchChoice
import com.graphium.firewall.model.AppSwitchId
import com.graphium.firewall.model.AppSwitchState
import com.graphium.firewall.model.ScopeType
import com.graphium.firewall.model.SensorsAccessMode
import com.graphium.firewall.model.TimeZoneOption

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDetailScreen(
    detail: AppDetailState?,
    repository: AppControlRepository,
    onBack: () -> Unit,
    onOpenSystemAppInfo: (String) -> Unit,
    onOpenSystemPermissions: (String) -> Unit,
    onForceStop: (String) -> Unit,
    onToggleInternet: (Boolean) -> Unit,
    onSetSensorsMode: (SensorsAccessMode) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onToggleNfc: (Boolean) -> Unit,
    onLaunchScopeConfig: (ScopeType) -> Unit,
    onToggleAccountVisibility: (Account, Boolean) -> Unit,
    onSetAppSwitch: (AppSwitchId, AppSwitchChoice) -> Unit,
    onSetAppSwitchNotification: (AppSwitchId, Boolean) -> Unit,
    onSelectTimeZone: (String) -> Unit,
    onToggleHideIndicator: (Boolean) -> Unit,
    onToggleTellAdvProtection: (Boolean) -> Unit,
    onToggleExploitCompatMode: (Boolean) -> Unit,
) {
    var showTimeZoneDialog by remember { mutableStateOf(false) }
    var showAccountsDialog by remember { mutableStateOf(false) }
    var pendingWarningAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = detail?.summary?.label ?: "App Controls",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    detail?.summary?.packageName?.let { pkg ->
                        IconButton(onClick = { onOpenSystemAppInfo(pkg) }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "System App Info")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        if (detail == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val summary = detail.summary
        val cs = MaterialTheme.colorScheme

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // App Hero Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(
                            packageName = summary.packageName,
                            repository = repository,
                            size = 56.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = summary.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (summary.isSystemApp) {
                                    SystemBadgeChip()
                                }
                            }
                            Text(
                                text = summary.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildString {
                                if (summary.versionName.isNotBlank()) append("v${summary.versionName} · ")
                                append("UID ${summary.uid} · API ${summary.targetSdk}")
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    if (summary.badges.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            summary.badges.forEach { badge ->
                                StatusBadgePill(badge = badge)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilledTonalButton(
                            onClick = { onOpenSystemPermissions(summary.packageName) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Permissions", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onForceStop(summary.packageName) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.StopCircle, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Force Stop", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (summary.isSystemUid) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "This package shares android.uid.system. Scopes and GosPackageState hardening controls are locked by the OS for system UID packages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer,
                        )
                    }
                }
            }

            // Section 1: Network & Special Runtime Permissions
            val hasAnySpecialPerm = summary.hasInternetPerm || summary.hasSensorsPerm
                    || summary.hasWakeLockPerm || summary.hasNfcPerm
            if (hasAnySpecialPerm) {
                ControlSectionCard(
                    title = "Network & Special Permissions",
                    subtitle = "GraphiumOS revocable runtime controls",
                    icon = Icons.Rounded.Language,
                ) {
                    var itemCount = 0
                    if (summary.hasInternetPerm) {
                        ToggleControlRow(
                            icon = if (summary.internetGranted) Icons.Rounded.Language else Icons.Rounded.PublicOff,
                            title = "Internet Access",
                            subtitle = if (summary.internetGranted) {
                                "App can access Wi-Fi and mobile networks"
                            } else {
                                "All network sockets blocked via android.permission.INTERNET"
                            },
                            checked = summary.internetGranted,
                            onCheckedChange = onToggleInternet,
                        )
                        itemCount++
                    }

                    if (summary.hasSensorsPerm) {
                        if (itemCount > 0) SectionDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Sensors,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Sensors (Accelerometer, Gyro, etc.)",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = when (summary.sensorsMode) {
                                            SensorsAccessMode.ALWAYS -> "Allowed in foreground and background"
                                            SensorsAccessMode.WHILE_IN_USE -> "Only while using the app (background blocked)"
                                            SensorsAccessMode.DENIED -> "Motion and environment sensors blocked"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            SegmentedChoiceBar(
                                options = listOf(
                                    SensorsAccessMode.ALWAYS to "Always",
                                    SensorsAccessMode.WHILE_IN_USE to "In-Use Only",
                                    SensorsAccessMode.DENIED to "Blocked",
                                ),
                                selected = summary.sensorsMode,
                                onSelect = onSetSensorsMode,
                            )
                        }
                        itemCount++
                    }

                    if (summary.hasWakeLockPerm) {
                        if (itemCount > 0) SectionDivider()
                        ToggleControlRow(
                            icon = Icons.Rounded.PowerSettingsNew,
                            title = "Wake Lock",
                            subtitle = if (summary.wakeLockGranted) {
                                "App can keep the CPU or screen awake"
                            } else {
                                "Prevented from holding wake locks"
                            },
                            checked = summary.wakeLockGranted,
                            onCheckedChange = onToggleWakeLock,
                        )
                        itemCount++
                    }

                    if (summary.hasNfcPerm) {
                        if (itemCount > 0) SectionDivider()
                        ToggleControlRow(
                            icon = Icons.Rounded.Nfc,
                            title = "NFC Access",
                            subtitle = if (summary.nfcGranted) {
                                "App can communicate with NFC tags and readers"
                            } else {
                                "NFC hardware access blocked"
                            },
                            checked = summary.nfcGranted,
                            onCheckedChange = onToggleNfc,
                        )
                    }
                }
            }

            // Section 2: GraphiumOS Scopes
            if (!summary.isSystemUid) {
                ControlSectionCard(
                    title = "Scopes",
                    subtitle = "Feed curated data instead of full system permissions",
                    icon = Icons.Rounded.Policy,
                ) {
                    ScopeType.entries.forEachIndexed { idx, scope ->
                        val active = detail.scopesEnabled[scope] == true
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLaunchScopeConfig(scope) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = scopeIcon(scope),
                                contentDescription = null,
                                tint = if (active) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = scope.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = scope.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) cs.primaryContainer else cs.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = if (active) "Active" else "Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                            )
                        }
                        if (idx < ScopeType.entries.lastIndex || !summary.isSystemApp) {
                            SectionDivider()
                        }
                    }

                    // Account Access (Account Scopes)
                    if (!summary.isSystemApp) {
                        val totalAccounts = detail.accounts.size
                        val visibleAccounts = detail.accounts.count { it.isVisible }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAccountsDialog = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = if (visibleAccounts > 0) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Account Access",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = if (totalAccounts == 0) {
                                        "No accounts added on this device"
                                    } else {
                                        "$visibleAccounts of $totalAccounts accounts visible to this app"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Section 3: Privacy & Anti-Fingerprinting
            if (!summary.isSystemUid) {
                ControlSectionCard(
                    title = "Privacy & Anti-Fingerprinting",
                    subtitle = "Per-app spoofing, clipboard, indicators & attestation",
                    icon = Icons.Rounded.Fingerprint,
                ) {
                    var count = 0
                    detail.clipboardSwitch?.let { sw ->
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.ContentPasteOff,
                            onChoiceSelected = { onSetAppSwitch(sw.id, it) },
                            onNotificationToggle = { onSetAppSwitchNotification(sw.id, it) },
                        )
                        count++
                    }

                    detail.coarseLocationSwitch?.let { sw ->
                        if (count > 0) SectionDivider()
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.LocationSearching,
                            onChoiceSelected = { onSetAppSwitch(sw.id, it) },
                            onNotificationToggle = null,
                        )
                        count++
                    }

                    detail.spoofBatterySwitch?.let { sw ->
                        if (count > 0) SectionDivider()
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.BatteryChargingFull,
                            onChoiceSelected = { onSetAppSwitch(sw.id, it) },
                            onNotificationToggle = null,
                        )
                        count++
                    }

                    detail.timeZoneSwitch?.let { sw ->
                        if (count > 0) SectionDivider()
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.Schedule,
                            onChoiceSelected = { onSetAppSwitch(sw.id, it) },
                            onNotificationToggle = null,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTimeZoneDialog = true }
                                .padding(start = 50.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chosen Time Zone",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.primary,
                                )
                                Text(
                                    text = detail.chosenTimeZoneId.replace('_', ' '),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        count++
                    }

                    if (!summary.isSystemApp) {
                        if (count > 0) SectionDivider()
                        ToggleControlRow(
                            icon = Icons.Rounded.VisibilityOff,
                            title = "Hide Privacy Indicator",
                            subtitle = "Hide camera, microphone, and location status bar dot for this app",
                            checked = detail.hideRecordingIndicator,
                            onCheckedChange = onToggleHideIndicator,
                        )
                        SectionDivider()
                        ToggleControlRow(
                            icon = Icons.Rounded.Shield,
                            title = "Tell App Advanced Protection Is On",
                            subtitle = if (detail.tellAdvancedProtection) {
                                "App sees the real Advanced Protection state"
                            } else {
                                "Hidden: app is told Advanced Protection is off"
                            },
                            checked = detail.tellAdvancedProtection,
                            onCheckedChange = onToggleTellAdvProtection,
                        )
                        count++
                    }

                    detail.playIntegritySwitch?.let { sw ->
                        if (count > 0) SectionDivider()
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.VerifiedUser,
                            extraTag = if (summary.playIntegrityUsed) "Used by app" else null,
                            onChoiceSelected = { onSetAppSwitch(sw.id, it) },
                            onNotificationToggle = { onSetAppSwitchNotification(sw.id, it) },
                        )
                    }
                }
            }

            // Section 4: Exploit Protection
            if (!summary.isSystemUid && detail.exploitSwitches.isNotEmpty()) {
                ControlSectionCard(
                    title = "Exploit Protection",
                    subtitle = "Hardening switches (changes restart the app)",
                    icon = Icons.Rounded.Security,
                ) {
                    if (!summary.isSystemApp) {
                        ToggleControlRow(
                            icon = Icons.Rounded.Warning,
                            title = "Exploit Protection Compatibility Mode",
                            subtitle = "Disable multiple memory & code hardening features for incompatible apps",
                            checked = detail.exploitCompatMode,
                            onCheckedChange = { enableCompat ->
                                if (enableCompat) {
                                    pendingWarningAction =
                                        "Enabling Exploit Protection Compatibility Mode reduces security hardening for ${summary.label}. Proceed?" to {
                                            onToggleExploitCompatMode(true)
                                        }
                                } else {
                                    onToggleExploitCompatMode(false)
                                }
                            },
                        )
                        SectionDivider()
                    }

                    detail.exploitSwitches.forEachIndexed { idx, sw ->
                        AppSwitchControlRow(
                            state = sw,
                            icon = Icons.Rounded.Lock,
                            onChoiceSelected = { newChoice ->
                                val newEffective = when (newChoice) {
                                    AppSwitchChoice.ON -> true
                                    AppSwitchChoice.OFF -> false
                                    AppSwitchChoice.DEFAULT -> sw.defaultValue
                                }
                                if (sw.warnsWhenDisabled && sw.effectiveValue && !newEffective) {
                                    pendingWarningAction =
                                        "Disabling ${sw.title} reduces exploit protection for ${summary.label}. Proceed?" to {
                                            onSetAppSwitch(sw.id, newChoice)
                                        }
                                } else {
                                    onSetAppSwitch(sw.id, newChoice)
                                }
                            },
                            onNotificationToggle = if (sw.hasNotification) {
                                { onSetAppSwitchNotification(sw.id, it) }
                            } else null,
                        )
                        if (idx < detail.exploitSwitches.lastIndex) {
                            SectionDivider()
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showTimeZoneDialog && detail != null) {
        TimeZonePickerDialog(
            currentZoneId = detail.chosenTimeZoneId,
            options = repository.getAvailableTimeZones(),
            onDismiss = { showTimeZoneDialog = false },
            onSelect = { zoneId ->
                showTimeZoneDialog = false
                onSelectTimeZone(zoneId)
            },
        )
    }

    if (showAccountsDialog && detail != null) {
        AccountAccessDialog(
            appLabel = detail.summary.label,
            accounts = detail.accounts,
            onToggle = onToggleAccountVisibility,
            onDismiss = { showAccountsDialog = false },
        )
    }

    pendingWarningAction?.let { (message, action) ->
        AlertDialog(
            onDismissRequest = { pendingWarningAction = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
            title = { Text("Reduce Exploit Protection?") },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingWarningAction = null
                        action()
                    },
                ) {
                    Text("Proceed")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarningAction = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun ToggleControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) cs.primary else cs.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AppSwitchControlRow(
    state: AppSwitchState,
    icon: ImageVector,
    extraTag: String? = null,
    onChoiceSelected: (AppSwitchChoice) -> Unit,
    onNotificationToggle: ((Boolean) -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val defaultText = if (state.defaultValue) state.onLabel else state.offLabel

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (state.effectiveValue) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (extraTag != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cs.tertiaryContainer,
                        ) {
                            Text(
                                text = extraTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = state.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                if (state.isImmutable && !state.immutabilityReason.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Locked: ${state.immutabilityReason} (${if (state.effectiveValue) state.onLabel else state.offLabel})",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.tertiary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        SegmentedChoiceBar(
            options = listOf(
                AppSwitchChoice.DEFAULT to "Default ($defaultText)",
                AppSwitchChoice.ON to state.onLabel,
                AppSwitchChoice.OFF to state.offLabel,
            ),
            selected = state.choice,
            enabled = !state.isImmutable,
            onSelect = onChoiceSelected,
        )

        if (state.hasNotification && onNotificationToggle != null && !state.notificationLabel.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNotificationToggle(!state.notificationEnabled) }
                    .padding(start = 4.dp, top = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = state.notificationLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.notificationEnabled,
                    onCheckedChange = onNotificationToggle,
                )
            }
        }
    }
}

@Composable
private fun TimeZonePickerDialog(
    currentZoneId: String,
    options: List<TimeZoneOption>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(options, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) options
        else options.filter {
            it.id.lowercase().contains(q)
                    || it.displayLabel.lowercase().contains(q)
                    || it.gmtOffset.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Per-App Time Zone") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search city, zone, or GMT offset…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                ) {
                    items(filtered, key = { it.id }) { tz ->
                        val selected = tz.id == currentZoneId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(tz.id) }
                                .padding(vertical = 2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tz.id.replace('_', ' '),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                    Text(
                                        text = tz.displayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tz.gmtOffset,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun AccountAccessDialog(
    appLabel: String,
    accounts: List<AccountVisibilityItem>,
    onToggle: (Account, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account Access · $appLabel") },
        text = {
            if (accounts.isEmpty()) {
                Text(
                    text = "No accounts are currently configured on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                ) {
                    items(accounts, key = { "${it.account.type}/${it.account.name}" }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(item.account, !item.isVisible) }
                                .padding(vertical = 6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.account.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.typeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = item.isVisible,
                                onCheckedChange = { onToggle(item.account, it) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
