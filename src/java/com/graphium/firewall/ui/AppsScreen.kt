/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.firewall.data.AppControlRepository
import com.graphium.firewall.model.AppFilter
import com.graphium.firewall.model.AppSort
import com.graphium.firewall.model.AppSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    apps: List<AppSummary>,
    isLoading: Boolean,
    searchQuery: String,
    selectedFilter: AppFilter,
    selectedSort: AppSort,
    repository: AppControlRepository,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (AppFilter) -> Unit,
    onSortSelect: (AppSort) -> Unit,
    onRefresh: () -> Unit,
    onToggleInternet: (AppSummary) -> Unit,
    onOpenAppDetail: (AppSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val internetBlockedCount = remember(apps) { apps.count { it.isInternetBlocked } }
    val scopedCount = remember(apps) { apps.count { it.isScoped } }
    val privacyCount = remember(apps) { apps.count { it.isSpoofedOrPrivate } }
    val hardenedCount = remember(apps) { apps.count { it.isHardenedOrCustom || it.hasRestrictedSpecialPerm } }

    val filteredApps = remember(apps, searchQuery, selectedFilter, selectedSort) {
        val q = searchQuery.trim().lowercase()
        val list = apps.filter { app ->
            val matchesFilter = when (selectedFilter) {
                AppFilter.ALL -> true
                AppFilter.USER -> !app.isSystemApp
                AppFilter.SYSTEM -> app.isSystemApp
                AppFilter.NO_INTERNET -> app.isInternetBlocked
                AppFilter.SCOPED -> app.isScoped
                AppFilter.PRIVACY -> app.isSpoofedOrPrivate
                AppFilter.SPECIAL_PERMS -> app.hasRestrictedSpecialPerm
                AppFilter.HARDENED -> app.isHardenedOrCustom
            }
            val matchesQuery = q.isEmpty()
                    || app.label.lowercase().contains(q)
                    || app.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        when (selectedSort) {
            AppSort.NAME -> list.sortedBy { it.label.lowercase() }
            AppSort.MOST_CONTROLS -> list.sortedWith(
                compareByDescending<AppSummary> { it.activeControlCount }
                    .thenBy { it.label.lowercase() }
            )
            AppSort.RECENTLY_UPDATED -> list.sortedByDescending { it.lastUpdateTime }
        }
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Header row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Firewall & Privacy",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${apps.size} apps · GraphiumOS per-app controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { sortMenuExpanded = true }) {
                    Icon(Icons.Rounded.Sort, contentDescription = "Sort apps")
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    AppSort.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sort.label,
                                    fontWeight = if (sort == selectedSort) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                onSortSelect(sort)
                                sortMenuExpanded = false
                            },
                        )
                    }
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
        }

        // Hero stats strip (2x2 interactive tiles)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                HeroStatCard(
                    title = "Internet Off",
                    count = internetBlockedCount,
                    icon = Icons.Rounded.PublicOff,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    selected = selectedFilter == AppFilter.NO_INTERNET,
                    onClick = {
                        onFilterSelect(
                            if (selectedFilter == AppFilter.NO_INTERNET) AppFilter.ALL
                            else AppFilter.NO_INTERNET
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                HeroStatCard(
                    title = "Scoped",
                    count = scopedCount,
                    icon = Icons.Rounded.Policy,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selected = selectedFilter == AppFilter.SCOPED,
                    onClick = {
                        onFilterSelect(
                            if (selectedFilter == AppFilter.SCOPED) AppFilter.ALL
                            else AppFilter.SCOPED
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                HeroStatCard(
                    title = "Spoofed / Private",
                    count = privacyCount,
                    icon = Icons.Rounded.VisibilityOff,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    selected = selectedFilter == AppFilter.PRIVACY,
                    onClick = {
                        onFilterSelect(
                            if (selectedFilter == AppFilter.PRIVACY) AppFilter.ALL
                            else AppFilter.PRIVACY
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                HeroStatCard(
                    title = "Hardened / Perms",
                    count = hardenedCount,
                    icon = Icons.Rounded.Security,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selected = selectedFilter == AppFilter.HARDENED,
                    onClick = {
                        onFilterSelect(
                            if (selectedFilter == AppFilter.HARDENED) AppFilter.ALL
                            else AppFilter.HARDENED
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Search box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            singleLine = true,
            placeholder = { Text("Search app name or package…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )

        // Filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(AppFilter.entries) { filter ->
                val isSelected = filter == selectedFilter
                FilterChip(
                    selected = isSelected,
                    onClick = { onFilterSelect(filter) },
                    label = { Text(filter.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        // App list
        if (isLoading && apps.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Loading installed apps…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (filteredApps.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No apps match this filter",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    AppControlRowCard(
                        app = app,
                        repository = repository,
                        onToggleInternet = { onToggleInternet(app) },
                        onClick = { onOpenAppDetail(app) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatCard(
    title: String,
    count: Int,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor.copy(alpha = if (selected) 1f else 0.72f),
        border = if (selected) BorderStroke(2.dp, contentColor) else null,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppControlRowCard(
    app: AppSummary,
    repository: AppControlRepository,
    onToggleInternet: () -> Unit,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            AppIcon(
                packageName = app.packageName,
                repository = repository,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.isSystemApp) {
                        SystemBadgeChip()
                    }
                }
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.badges.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        app.badges.take(4).forEach { badge ->
                            StatusBadgePill(badge = badge)
                        }
                        if (app.badges.size > 4) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = cs.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = "+${app.badges.size - 4}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (app.hasInternetPerm) {
                Spacer(Modifier.width(8.dp))
                val blocked = app.isInternetBlocked
                val pillBg = if (blocked) cs.errorContainer else cs.primaryContainer.copy(alpha = 0.7f)
                val pillFg = if (blocked) cs.onErrorContainer else cs.onPrimaryContainer
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleInternet()
                        },
                ) {
                    Icon(
                        imageVector = if (blocked) Icons.Rounded.PublicOff else Icons.Rounded.Language,
                        contentDescription = if (blocked) "Allow Internet" else "Block Internet",
                        tint = pillFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Spacer(Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHighest.copy(alpha = 0.5f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = "No network permission",
                        tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
