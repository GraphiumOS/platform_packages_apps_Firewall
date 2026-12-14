/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall.model

import android.accounts.Account
import android.app.StorageScope
import android.content.Intent
import android.content.pm.GosPackageStateFlag
import android.ext.callscopes.CallLogScopesApi
import android.ext.calscopes.CalendarScopesApi
import android.ext.cscopes.ContactScopesApi
import android.ext.locscopes.LocationScope
import android.ext.smsscopes.SmsScopesApi

enum class SensorsAccessMode(val label: String) {
    ALWAYS("Always"),
    WHILE_IN_USE("While in use"),
    DENIED("Blocked"),
}

enum class AppSwitchChoice(val label: String) {
    DEFAULT("Default"),
    ON("On"),
    OFF("Off"),
}

enum class AppSwitchId {
    CLIPBOARD_READ,
    FORCE_COARSE_LOCATION,
    SPOOF_BATTERY,
    PER_APP_TIME_ZONE,
    BLOCK_PLAY_INTEGRITY,
    HARDENED_MALLOC,
    MEMORY_TAGGING,
    EXTENDED_VA_SPACE,
    EXEC_SPAWNING,
    DENY_NATIVE_DEBUG,
    RESTRICT_WEBVIEW_DCL,
    RESTRICT_MEMORY_DCL,
    RESTRICT_STORAGE_DCL,
}

enum class ScopeType(
    val title: String,
    val shortLabel: String,
    val description: String,
    val gosFlag: Int,
) {
    STORAGE(
        title = "Storage Scopes",
        shortLabel = "Storage",
        description = "Grant access only to selected folders or files instead of broad storage",
        gosFlag = GosPackageStateFlag.STORAGE_SCOPES_ENABLED,
    ),
    CONTACTS(
        title = "Contact Scopes",
        shortLabel = "Contacts",
        description = "Share only chosen contacts, groups, or numbers with this app",
        gosFlag = GosPackageStateFlag.CONTACT_SCOPES_ENABLED,
    ),
    CALL_LOG(
        title = "Call Log Scopes",
        shortLabel = "Call Log",
        description = "Expose only specific call history entries instead of the full call log",
        gosFlag = GosPackageStateFlag.CALL_LOG_SCOPES_ENABLED,
    ),
    CALENDAR(
        title = "Calendar Scopes",
        shortLabel = "Calendar",
        description = "Restrict calendar visibility to selected calendars or events",
        gosFlag = GosPackageStateFlag.CALENDAR_SCOPES_ENABLED,
    ),
    SMS(
        title = "SMS Scopes",
        shortLabel = "SMS",
        description = "Share only chosen SMS/MMS threads with this app",
        gosFlag = GosPackageStateFlag.SMS_SCOPES_ENABLED,
    ),
    LOCATION(
        title = "Location Scopes",
        shortLabel = "Location",
        description = "Provide a fixed chosen location instead of real device coordinates",
        gosFlag = GosPackageStateFlag.LOCATION_SCOPES_ENABLED,
    );

    fun createConfigIntent(packageName: String): Intent = when (this) {
        STORAGE -> StorageScope.createConfigActivityIntent(packageName)
        CONTACTS -> ContactScopesApi.createConfigActivityIntent(packageName)
        CALL_LOG -> CallLogScopesApi.createConfigActivityIntent(packageName)
        CALENDAR -> CalendarScopesApi.createConfigActivityIntent(packageName)
        SMS -> SmsScopesApi.createConfigActivityIntent(packageName)
        LOCATION -> LocationScope.createConfigActivityIntent(packageName)
    }
}

enum class BadgeTone {
    ERROR,
    PRIMARY,
    TERTIARY,
    SECONDARY,
    NEUTRAL,
}

data class StatusBadge(
    val label: String,
    val tone: BadgeTone,
)

data class AppSwitchState(
    val id: AppSwitchId,
    val title: String,
    val description: String,
    val onLabel: String,
    val offLabel: String,
    val choice: AppSwitchChoice,
    val effectiveValue: Boolean,
    val defaultValue: Boolean,
    val isImmutable: Boolean,
    val immutabilityReason: String?,
    val hasNotification: Boolean,
    val notificationEnabled: Boolean,
    val notificationLabel: String?,
    val isHardening: Boolean,
    val warnsWhenDisabled: Boolean,
    val requiresUidKill: Boolean,
)

data class AccountVisibilityItem(
    val account: Account,
    val typeLabel: String,
    val isVisible: Boolean,
)

data class TimeZoneOption(
    val id: String,
    val displayLabel: String,
    val gmtOffset: String,
)

data class AppSummary(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystemApp: Boolean,
    val isSystemUid: Boolean,
    val versionName: String,
    val targetSdk: Int,
    val lastUpdateTime: Long,
    val hasInternetPerm: Boolean,
    val internetGranted: Boolean,
    val hasSensorsPerm: Boolean,
    val sensorsMode: SensorsAccessMode,
    val hasWakeLockPerm: Boolean,
    val wakeLockGranted: Boolean,
    val hasNfcPerm: Boolean,
    val nfcGranted: Boolean,
    val activeScopes: Set<ScopeType>,
    val playIntegrityUsed: Boolean,
    val isSpoofedOrPrivate: Boolean,
    val isHardenedOrCustom: Boolean,
    val activeControlCount: Int,
    val badges: List<StatusBadge>,
) {
    val isInternetBlocked: Boolean
        get() = hasInternetPerm && !internetGranted

    val isScoped: Boolean
        get() = activeScopes.isNotEmpty()

    val hasRestrictedSpecialPerm: Boolean
        get() = (hasSensorsPerm && sensorsMode != SensorsAccessMode.ALWAYS)
                || (hasWakeLockPerm && !wakeLockGranted)
                || (hasNfcPerm && !nfcGranted)
}

data class AppDetailState(
    val summary: AppSummary,
    val requestsLocation: Boolean,
    val scopesEnabled: Map<ScopeType, Boolean>,
    val accounts: List<AccountVisibilityItem>,
    val clipboardSwitch: AppSwitchState?,
    val coarseLocationSwitch: AppSwitchState?,
    val spoofBatterySwitch: AppSwitchState?,
    val timeZoneSwitch: AppSwitchState?,
    val chosenTimeZoneId: String,
    val hideRecordingIndicator: Boolean,
    val tellAdvancedProtection: Boolean,
    val playIntegritySwitch: AppSwitchState?,
    val exploitCompatMode: Boolean,
    val exploitSwitches: List<AppSwitchState>,
)

enum class AppFilter(val label: String) {
    ALL("All"),
    USER("User"),
    SYSTEM("System"),
    NO_INTERNET("No Internet"),
    SCOPED("Scoped"),
    PRIVACY("Privacy / Spoof"),
    SPECIAL_PERMS("Sensors / Wake / NFC"),
    HARDENED("Hardened"),
}

enum class AppSort(val label: String) {
    NAME("Name (A–Z)"),
    MOST_CONTROLS("Most Restricted"),
    RECENTLY_UPDATED("Recently Updated"),
}
