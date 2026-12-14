/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.graphium.firewall.data.AppControlRepository
import com.graphium.firewall.model.AppDetailState
import com.graphium.firewall.model.AppFilter
import com.graphium.firewall.model.AppSort
import com.graphium.firewall.model.AppSummary
import com.graphium.firewall.model.ScopeType
import com.graphium.firewall.ui.ActivityLogScreen
import com.graphium.firewall.ui.AppDetailScreen
import com.graphium.firewall.ui.AppsScreen
import com.graphium.firewall.ui.ScopesOverviewScreen
import com.graphium.firewall.ui.theme.FirewallTheme
import com.graphium.firewall.util.LogManager
import kotlinx.coroutines.launch

private enum class FirewallTab(val label: String) {
    APPS("Apps"),
    SCOPES("Scopes"),
    LOG("Log"),
}

class MainActivity : ComponentActivity() {

    private lateinit var repository: AppControlRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = AppControlRepository(this)
        LogManager.i("Firewall", "GraphiumOS App Privacy & Firewall Hub started.")

        setContent {
            FirewallTheme {
                FirewallRoot(repository = repository)
            }
        }
    }
}

@Composable
private fun FirewallRoot(repository: AppControlRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableStateOf(FirewallTab.APPS) }
    var apps by remember { mutableStateOf<List<AppSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AppFilter.ALL) }
    var selectedSort by remember { mutableStateOf(AppSort.NAME) }

    var activeDetailPkg by remember { mutableStateOf<String?>(null) }
    var activeDetail by remember { mutableStateOf<AppDetailState?>(null) }
    var logs by remember { mutableStateOf<List<LogManager.LogEntry>>(LogManager.getLogs()) }

    fun refreshLogs() {
        logs = LogManager.getLogs()
    }

    fun reloadAll() {
        scope.launch {
            isLoading = true
            apps = repository.loadAllApps()
            activeDetailPkg?.let { pkg ->
                activeDetail = repository.loadAppDetail(pkg)
            }
            refreshLogs()
            isLoading = false
        }
    }

    fun refreshSinglePackage(pkg: String) {
        scope.launch {
            val updated = repository.loadAppSummary(pkg)
            if (updated != null) {
                apps = apps.map { if (it.packageName == pkg) updated else it }
            }
            if (activeDetailPkg == pkg) {
                activeDetail = repository.loadAppDetail(pkg)
            }
            refreshLogs()
        }
    }

    fun launchScopeActivity(scopeType: ScopeType, pkg: String) {
        try {
            val intent = scopeType.createConfigIntent(pkg)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            LogManager.i("Firewall", "Opened ${scopeType.title} for $pkg")
            refreshLogs()
        } catch (e: Exception) {
            LogManager.e("Firewall", "Unable to open ${scopeType.title} for $pkg: ${e.message}")
            Toast.makeText(context, "Unable to open ${scopeType.title}", Toast.LENGTH_SHORT).show()
            refreshLogs()
        }
    }

    LaunchedEffect(Unit) {
        reloadAll()
    }

    // Auto-refresh whenever returning from PermissionController Scope activities or System App Info
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && apps.isNotEmpty()) {
                reloadAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Detail screen takes over full screen with predictive back
    val currentDetailPkg = activeDetailPkg
    if (currentDetailPkg != null) {
        BackHandler {
            activeDetailPkg = null
            activeDetail = null
        }

        AppDetailScreen(
            detail = activeDetail,
            repository = repository,
            onBack = {
                activeDetailPkg = null
                activeDetail = null
            },
            onOpenSystemAppInfo = { pkg ->
                try {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", pkg, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "Unable to open App Info", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenSystemPermissions = { pkg ->
                try {
                    val intent = Intent(Intent.ACTION_MANAGE_APP_PERMISSIONS).apply {
                        putExtra(Intent.EXTRA_PACKAGE_NAME, pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "Unable to open App Permissions", Toast.LENGTH_SHORT).show()
                }
            },
            onForceStop = { pkg ->
                scope.launch {
                    repository.forceStopApp(pkg)
                    refreshLogs()
                    Toast.makeText(context, "Force stopped $pkg", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleInternet = { granted ->
                scope.launch {
                    repository.setInternetGranted(currentDetailPkg, granted)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onSetSensorsMode = { mode ->
                scope.launch {
                    repository.setSensorsMode(currentDetailPkg, mode)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onToggleWakeLock = { granted ->
                scope.launch {
                    repository.setWakeLockGranted(currentDetailPkg, granted)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onToggleNfc = { granted ->
                scope.launch {
                    repository.setNfcGranted(currentDetailPkg, granted)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onLaunchScopeConfig = { scopeType ->
                launchScopeActivity(scopeType, currentDetailPkg)
            },
            onToggleAccountVisibility = { account, visible ->
                scope.launch {
                    repository.setAccountVisibility(currentDetailPkg, account, visible)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onSetAppSwitch = { switchId, choice ->
                scope.launch {
                    repository.setAppSwitch(currentDetailPkg, switchId, choice)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onSetAppSwitchNotification = { switchId, enabled ->
                scope.launch {
                    repository.setAppSwitchNotification(currentDetailPkg, switchId, enabled)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onSelectTimeZone = { zoneId ->
                scope.launch {
                    repository.setAppTimeZone(currentDetailPkg, zoneId)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onToggleHideIndicator = { hide ->
                scope.launch {
                    repository.setHideIndicator(currentDetailPkg, hide)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onToggleTellAdvProtection = { tell ->
                scope.launch {
                    repository.setTellAdvancedProtection(currentDetailPkg, tell)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
            onToggleExploitCompatMode = { enabled ->
                scope.launch {
                    repository.setExploitProtectionCompatMode(currentDetailPkg, enabled)
                    refreshSinglePackage(currentDetailPkg)
                }
            },
        )
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == FirewallTab.APPS,
                    onClick = { selectedTab = FirewallTab.APPS },
                    icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                    label = { Text(FirewallTab.APPS.label) },
                )
                NavigationBarItem(
                    selected = selectedTab == FirewallTab.SCOPES,
                    onClick = { selectedTab = FirewallTab.SCOPES },
                    icon = { Icon(Icons.Rounded.Policy, contentDescription = null) },
                    label = { Text(FirewallTab.SCOPES.label) },
                )
                NavigationBarItem(
                    selected = selectedTab == FirewallTab.LOG,
                    onClick = {
                        refreshLogs()
                        selectedTab = FirewallTab.LOG
                    },
                    icon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                    label = { Text(FirewallTab.LOG.label) },
                )
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            FirewallTab.APPS -> AppsScreen(
                apps = apps,
                isLoading = isLoading,
                searchQuery = searchQuery,
                selectedFilter = selectedFilter,
                selectedSort = selectedSort,
                repository = repository,
                onSearchChange = { searchQuery = it },
                onFilterSelect = { selectedFilter = it },
                onSortSelect = { selectedSort = it },
                onRefresh = { reloadAll() },
                onToggleInternet = { app ->
                    scope.launch {
                        repository.setInternetGranted(app.packageName, !app.internetGranted)
                        refreshSinglePackage(app.packageName)
                    }
                },
                onOpenAppDetail = { app ->
                    activeDetailPkg = app.packageName
                    activeDetail = null
                    scope.launch {
                        activeDetail = repository.loadAppDetail(app.packageName)
                    }
                },
                modifier = Modifier.padding(innerPadding),
            )
            FirewallTab.SCOPES -> ScopesOverviewScreen(
                apps = apps,
                repository = repository,
                onRefresh = { reloadAll() },
                onLaunchScopeConfig = { scopeType, pkg -> launchScopeActivity(scopeType, pkg) },
                onOpenAppDetail = { app ->
                    activeDetailPkg = app.packageName
                    activeDetail = null
                    scope.launch {
                        activeDetail = repository.loadAppDetail(app.packageName)
                    }
                },
                modifier = Modifier.padding(innerPadding),
            )
            FirewallTab.LOG -> ActivityLogScreen(
                logs = logs,
                onClearLogs = {
                    LogManager.clear()
                    refreshLogs()
                },
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}
