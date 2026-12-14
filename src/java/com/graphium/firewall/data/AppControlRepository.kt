/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall.data

import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.GosPackageState
import android.content.pm.GosPackageStateFlag
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.ext.settings.app.AppSwitch
import android.ext.settings.app.AppTimeZones
import android.ext.settings.app.AswAllowClipboardRead
import android.ext.settings.app.AswBlockPlayIntegrityApi
import android.ext.settings.app.AswDenyNativeDebug
import android.ext.settings.app.AswForceCoarseLocation
import android.ext.settings.app.AswRestrictMemoryDynCodeLoading
import android.ext.settings.app.AswRestrictStorageDynCodeLoading
import android.ext.settings.app.AswRestrictWebViewDynCodeLoading
import android.ext.settings.app.AswSpoofBatteryState
import android.ext.settings.app.AswUseExecSpawning
import android.ext.settings.app.AswUseExtendedVaSpace
import android.ext.settings.app.AswUseHardenedMalloc
import android.ext.settings.app.AswUseMemoryTagging
import android.ext.settings.app.AswUseUtcTimeZone
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.util.LruCache
import com.android.internal.os.Zygote
import com.graphium.firewall.model.AccountVisibilityItem
import com.graphium.firewall.model.AppDetailState
import com.graphium.firewall.model.AppSummary
import com.graphium.firewall.model.AppSwitchChoice
import com.graphium.firewall.model.AppSwitchId
import com.graphium.firewall.model.AppSwitchState
import com.graphium.firewall.model.BadgeTone
import com.graphium.firewall.model.ScopeType
import com.graphium.firewall.model.SensorsAccessMode
import com.graphium.firewall.model.StatusBadge
import com.graphium.firewall.model.TimeZoneOption
import com.graphium.firewall.util.LogManager
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@SuppressLint("WrongConstant", "MissingPermission")
class AppControlRepository(context: Context) {

    private val appContext = context.applicationContext
    private val pm = appContext.packageManager
    private val accountManager = AccountManager.get(appContext)
    private val activityManager = appContext.getSystemService(ActivityManager::class.java)
    private val userId = UserHandle.myUserId()
    private val userHandle = UserHandle.of(userId)

    private val isMemtagSupported: Boolean by lazy {
        try {
            Zygote.nativeSupportsMemoryTagging()
        } catch (_: Throwable) {
            false
        }
    }

    private val iconCache = object : LruCache<String, Bitmap>(256) {}

    private val cachedTimeZones: List<TimeZoneOption> by lazy {
        val now = Instant.now()
        val list = mutableListOf(
            TimeZoneOption(AppTimeZones.DEFAULT, "UTC (Coordinated Universal Time)", "GMT+00:00")
        )
        ZoneId.getAvailableZoneIds()
            .asSequence()
            .filter { it != AppTimeZones.DEFAULT && it != "Etc/UTC" && !it.startsWith("SystemV/") }
            .sorted()
            .forEach { id ->
                try {
                    val zoneId = ZoneId.of(id)
                    val offset = zoneId.rules.getOffset(now)
                    val totalSecs = offset.totalSeconds
                    val sign = if (totalSecs >= 0) "+" else "-"
                    val absSecs = kotlin.math.abs(totalSecs)
                    val hours = absSecs / 3600
                    val mins = (absSecs % 3600) / 60
                    val gmt = "GMT$sign%02d:%02d".format(hours, mins)
                    val displayName = TimeZone.getTimeZone(id).displayName
                    val cleanCity = id.replace('_', ' ')
                    list.add(TimeZoneOption(id, "$cleanCity · $displayName", gmt))
                } catch (_: Throwable) {
                }
            }
        list
    }

    fun getAvailableTimeZones(): List<TimeZoneOption> = cachedTimeZones

    suspend fun loadIconBitmap(packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        iconCache.get(packageName)?.let { return@withContext it }
        try {
            val drawable = pm.getApplicationIcon(packageName)
            val bmp = drawableToBitmap(drawable, 96)
            iconCache.put(packageName, bmp)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val b = drawable.bitmap
            if (b.width <= sizePx * 2 && b.height <= sizePx * 2) return b
            return Bitmap.createScaledBitmap(b, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    suspend fun loadAllApps(): List<AppSummary> = withContext(Dispatchers.IO) {
        val hiddenIndicators = readPackageSetSetting(SETTING_HIDDEN_INDICATOR_APPS)
        val hiddenAdvProt = readPackageSetSetting(SETTING_ADV_PROT_HIDDEN_APPS)
        val packages = pm.getInstalledPackagesAsUser(
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
            userId,
        )
        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            buildSummary(pkgInfo, appInfo, hiddenIndicators, hiddenAdvProt)
        }.sortedBy { it.label.lowercase() }
    }

    suspend fun loadAppSummary(packageName: String): AppSummary? = withContext(Dispatchers.IO) {
        try {
            val pkgInfo = pm.getPackageInfoAsUser(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                userId,
            )
            val appInfo = pkgInfo.applicationInfo ?: return@withContext null
            val hiddenIndicators = readPackageSetSetting(SETTING_HIDDEN_INDICATOR_APPS)
            val hiddenAdvProt = readPackageSetSetting(SETTING_ADV_PROT_HIDDEN_APPS)
            buildSummary(pkgInfo, appInfo, hiddenIndicators, hiddenAdvProt)
        } catch (e: Exception) {
            LogManager.w(TAG, "Failed loading summary for $packageName: ${e.message}")
            null
        }
    }

    suspend fun loadAppDetail(packageName: String): AppDetailState? = withContext(Dispatchers.IO) {
        try {
            val pkgInfo = pm.getPackageInfoAsUser(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                userId,
            )
            val appInfo = pkgInfo.applicationInfo ?: return@withContext null
            val hiddenIndicators = readPackageSetSetting(SETTING_HIDDEN_INDICATOR_APPS)
            val hiddenAdvProt = readPackageSetSetting(SETTING_ADV_PROT_HIDDEN_APPS)
            val summary = buildSummary(pkgInfo, appInfo, hiddenIndicators, hiddenAdvProt)
            val requestedPerms = pkgInfo.requestedPermissions?.toSet().orEmpty()
            val requestsLocation = Manifest.permission.ACCESS_FINE_LOCATION in requestedPerms
                    || Manifest.permission.ACCESS_COARSE_LOCATION in requestedPerms
            val ps = GosPackageState.get(packageName, userId)
            val isSystemUid = summary.isSystemUid

            val scopesMap = ScopeType.entries.associateWith { scope ->
                !isSystemUid && ps.hasFlag(scope.gosFlag)
            }

            val accounts = if (!appInfo.isSystemApp) {
                loadAccountsForApp(packageName)
            } else {
                emptyList()
            }

            val clipboardSwitch = if (!isSystemUid) buildSwitchState(AppSwitchId.CLIPBOARD_READ, appInfo, ps) else null
            val coarseLocationSwitch = if (!appInfo.isSystemApp && !isSystemUid && requestsLocation) {
                buildSwitchState(AppSwitchId.FORCE_COARSE_LOCATION, appInfo, ps)
            } else null
            val spoofBatterySwitch = if (!appInfo.isSystemApp && !isSystemUid) {
                buildSwitchState(AppSwitchId.SPOOF_BATTERY, appInfo, ps)
            } else null
            val timeZoneSwitch = if (!appInfo.isSystemApp && !isSystemUid) {
                buildSwitchState(AppSwitchId.PER_APP_TIME_ZONE, appInfo, ps)
            } else null
            val chosenTz = AppTimeZones.get(appContext, userId, packageName) ?: AppTimeZones.DEFAULT
            val playIntegritySwitch = if (!appInfo.isSystemApp && !isSystemUid) {
                buildSwitchState(AppSwitchId.BLOCK_PLAY_INTEGRITY, appInfo, ps)
            } else null

            val exploitCompatMode = !appInfo.isSystemApp && !isSystemUid
                    && ps.hasFlag(GosPackageStateFlag.ENABLE_EXPLOIT_PROTECTION_COMPAT_MODE)

            val exploitSwitches = if (!isSystemUid) {
                buildList {
                    add(buildSwitchState(AppSwitchId.HARDENED_MALLOC, appInfo, ps))
                    if (isMemtagSupported) {
                        add(buildSwitchState(AppSwitchId.MEMORY_TAGGING, appInfo, ps))
                    }
                    add(buildSwitchState(AppSwitchId.EXTENDED_VA_SPACE, appInfo, ps))
                    add(buildSwitchState(AppSwitchId.EXEC_SPAWNING, appInfo, ps))
                    add(buildSwitchState(AppSwitchId.DENY_NATIVE_DEBUG, appInfo, ps))
                    add(buildSwitchState(AppSwitchId.RESTRICT_WEBVIEW_DCL, appInfo, ps))
                    add(buildSwitchState(AppSwitchId.RESTRICT_MEMORY_DCL, appInfo, ps))
                    add(buildSwitchState(AppSwitchId.RESTRICT_STORAGE_DCL, appInfo, ps))
                }
            } else {
                emptyList()
            }

            AppDetailState(
                summary = summary,
                requestsLocation = requestsLocation,
                scopesEnabled = scopesMap,
                accounts = accounts,
                clipboardSwitch = clipboardSwitch,
                coarseLocationSwitch = coarseLocationSwitch,
                spoofBatterySwitch = spoofBatterySwitch,
                timeZoneSwitch = timeZoneSwitch,
                chosenTimeZoneId = chosenTz,
                hideRecordingIndicator = packageName in hiddenIndicators,
                tellAdvancedProtection = packageName !in hiddenAdvProt,
                playIntegritySwitch = playIntegritySwitch,
                exploitCompatMode = exploitCompatMode,
                exploitSwitches = exploitSwitches,
            )
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed loading detail for $packageName: ${e.message}")
            null
        }
    }

    private fun buildSummary(
        pkgInfo: PackageInfo,
        appInfo: ApplicationInfo,
        hiddenIndicators: Set<String>,
        hiddenAdvProt: Set<String>,
    ): AppSummary {
        val pkg = pkgInfo.packageName
        val label = appInfo.loadLabel(pm).toString().ifBlank { pkg }
        val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isSystemUid = UserHandle.getAppId(appInfo.uid) == Process.SYSTEM_UID
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()

        val hasInternet = Manifest.permission.INTERNET in perms
        val internetGranted = if (hasInternet) isPermGranted(pkg, Manifest.permission.INTERNET) else true

        val hasSensors = Manifest.permission.OTHER_SENSORS in perms
        val sensorsMode = if (hasSensors) {
            val fgGranted = isPermGranted(pkg, Manifest.permission.OTHER_SENSORS)
            val bgGranted = isPermGranted(pkg, Manifest.permission.OTHER_SENSORS_BACKGROUND)
            when {
                fgGranted && bgGranted -> SensorsAccessMode.ALWAYS
                fgGranted -> SensorsAccessMode.WHILE_IN_USE
                else -> SensorsAccessMode.DENIED
            }
        } else {
            SensorsAccessMode.ALWAYS
        }

        val hasWakeLock = Manifest.permission.WAKE_LOCK in perms
        val wakeLockGranted = if (hasWakeLock) isPermGranted(pkg, Manifest.permission.WAKE_LOCK) else true

        val hasNfc = Manifest.permission.NFC in perms
        val nfcGranted = if (hasNfc) isPermGranted(pkg, Manifest.permission.NFC) else true

        val ps = if (!isSystemUid) GosPackageState.get(pkg, userId) else GosPackageState.NONE

        val activeScopes = ScopeType.entries.filterTo(LinkedHashSet()) { scope ->
            !isSystemUid && ps.hasFlag(scope.gosFlag)
        }

        val playIntegrityUsed = !isSystemUid
                && ps.hasFlag(GosPackageStateFlag.PLAY_INTEGRITY_API_USED_AT_LEAST_ONCE)

        val badges = mutableListOf<StatusBadge>()
        var privacyCount = 0
        var hardeningCount = 0

        if (hasInternet && !internetGranted) {
            badges.add(StatusBadge("No Internet", BadgeTone.ERROR))
        }
        if (hasSensors && sensorsMode == SensorsAccessMode.DENIED) {
            badges.add(StatusBadge("No Sensors", BadgeTone.ERROR))
            hardeningCount++
        } else if (hasSensors && sensorsMode == SensorsAccessMode.WHILE_IN_USE) {
            badges.add(StatusBadge("Sensors: In-Use", BadgeTone.SECONDARY))
            hardeningCount++
        }
        if (hasWakeLock && !wakeLockGranted) {
            badges.add(StatusBadge("No WakeLock", BadgeTone.SECONDARY))
            hardeningCount++
        }
        if (hasNfc && !nfcGranted) {
            badges.add(StatusBadge("No NFC", BadgeTone.SECONDARY))
            hardeningCount++
        }

        for (scope in activeScopes) {
            badges.add(StatusBadge("${scope.shortLabel} Scope", BadgeTone.PRIMARY))
        }

        if (!isSystemUid && !isSystemApp) {
            val coarseOn = AswForceCoarseLocation.I.get(appContext, userId, appInfo, ps)
            if (coarseOn && (Manifest.permission.ACCESS_FINE_LOCATION in perms
                        || Manifest.permission.ACCESS_COARSE_LOCATION in perms)) {
                badges.add(StatusBadge("Coarse Loc", BadgeTone.TERTIARY))
                privacyCount++
            }
            val spoofBatOn = AswSpoofBatteryState.I.get(appContext, userId, appInfo, ps)
            if (spoofBatOn) {
                badges.add(StatusBadge("Battery Spoof", BadgeTone.TERTIARY))
                privacyCount++
            }
            val customTzOn = AswUseUtcTimeZone.I.get(appContext, userId, appInfo, ps)
            if (customTzOn) {
                val tz = AppTimeZones.get(appContext, userId, pkg) ?: AppTimeZones.DEFAULT
                val shortTz = tz.substringAfterLast('/').replace('_', ' ')
                badges.add(StatusBadge("TZ: $shortTz", BadgeTone.TERTIARY))
                privacyCount++
            }
            val clipAllowed = AswAllowClipboardRead.I.get(appContext, userId, appInfo, ps)
            if (!clipAllowed && !AswAllowClipboardRead.I.isImmutable(appContext, userId, appInfo, ps)) {
                val si = AppSwitch.StateInfo()
                AswAllowClipboardRead.I.get(appContext, userId, appInfo, ps, si)
                if (!si.isUsingDefaultValue) {
                    badges.add(StatusBadge("No Clipboard", BadgeTone.TERTIARY))
                    privacyCount++
                }
            }
            if (pkg in hiddenIndicators) {
                badges.add(StatusBadge("Indicator Hidden", BadgeTone.TERTIARY))
                privacyCount++
            }
            if (pkg in hiddenAdvProt) {
                badges.add(StatusBadge("AdvProt Hidden", BadgeTone.TERTIARY))
                privacyCount++
            }
            if (playIntegrityUsed) {
                val blocked = AswBlockPlayIntegrityApi.I.get(appContext, userId, appInfo, ps)
                badges.add(
                    StatusBadge(
                        if (blocked) "Integrity Blocked" else "Integrity Used",
                        if (blocked) BadgeTone.TERTIARY else BadgeTone.NEUTRAL,
                    )
                )
                if (blocked) privacyCount++
            }
            if (ps.hasFlag(GosPackageStateFlag.ENABLE_EXPLOIT_PROTECTION_COMPAT_MODE)) {
                badges.add(StatusBadge("Compat Mode", BadgeTone.NEUTRAL))
                hardeningCount++
            }
            if (hasCustomExploitOverride(appInfo, ps)) {
                badges.add(StatusBadge("Custom Hardening", BadgeTone.SECONDARY))
                hardeningCount++
            }
        }

        val totalControls = (if (hasInternet && !internetGranted) 1 else 0) +
                activeScopes.size + privacyCount + hardeningCount

        return AppSummary(
            packageName = pkg,
            label = label,
            uid = appInfo.uid,
            isSystemApp = isSystemApp,
            isSystemUid = isSystemUid,
            versionName = pkgInfo.versionName ?: "",
            targetSdk = appInfo.targetSdkVersion,
            lastUpdateTime = pkgInfo.lastUpdateTime,
            hasInternetPerm = hasInternet,
            internetGranted = internetGranted,
            hasSensorsPerm = hasSensors,
            sensorsMode = sensorsMode,
            hasWakeLockPerm = hasWakeLock,
            wakeLockGranted = wakeLockGranted,
            hasNfcPerm = hasNfc,
            nfcGranted = nfcGranted,
            activeScopes = activeScopes,
            playIntegrityUsed = playIntegrityUsed,
            isSpoofedOrPrivate = privacyCount > 0,
            isHardenedOrCustom = hardeningCount > 0,
            activeControlCount = totalControls,
            badges = badges,
        )
    }

    private fun hasCustomExploitOverride(appInfo: ApplicationInfo, ps: GosPackageState): Boolean {
        val switches = listOf(
            AswUseHardenedMalloc.I,
            AswUseMemoryTagging.I,
            AswUseExtendedVaSpace.I,
            AswUseExecSpawning.I,
            AswDenyNativeDebug.I,
            AswRestrictWebViewDynCodeLoading.I,
            AswRestrictMemoryDynCodeLoading.I,
            AswRestrictStorageDynCodeLoading.I,
        )
        return switches.any { asw ->
            val si = AppSwitch.StateInfo()
            asw.get(appContext, userId, appInfo, ps, si)
            !si.isImmutable && !si.isUsingDefaultValue
        }
    }

    private fun isPermGranted(pkg: String, permission: String): Boolean {
        return try {
            pm.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    private fun loadAccountsForApp(pkg: String): List<AccountVisibilityItem> {
        return try {
            val accounts = accountManager.getAccountsAsUser(userId)
            val authenticators = accountManager.authenticatorTypes
            accounts.map { account ->
                val v = accountManager.getAccountVisibility(account, pkg)
                val visible = v == AccountManager.VISIBILITY_VISIBLE
                        || v == AccountManager.VISIBILITY_USER_MANAGED_VISIBLE
                val desc = authenticators.firstOrNull { it.type == account.type }
                val typeLabel = if (desc != null) {
                    try {
                        val pkgCtx = appContext.createPackageContextAsUser(desc.packageName, 0, userHandle)
                        pkgCtx.getText(desc.labelId).toString()
                    } catch (_: Exception) {
                        account.type
                    }
                } else {
                    account.type
                }
                AccountVisibilityItem(account, typeLabel, visible)
            }
        } catch (e: Exception) {
            LogManager.w(TAG, "AccountManager read failed for $pkg: ${e.message}")
            emptyList()
        }
    }

    // --- Mutations ---

    suspend fun setInternetGranted(packageName: String, granted: Boolean): Boolean =
        setRuntimePermission(packageName, Manifest.permission.INTERNET, granted, "Internet")

    suspend fun setWakeLockGranted(packageName: String, granted: Boolean): Boolean =
        setRuntimePermission(packageName, Manifest.permission.WAKE_LOCK, granted, "Wake Lock")

    suspend fun setNfcGranted(packageName: String, granted: Boolean): Boolean =
        setRuntimePermission(packageName, Manifest.permission.NFC, granted, "NFC")

    suspend fun setSensorsMode(packageName: String, mode: SensorsAccessMode): Boolean =
        withContext(Dispatchers.IO) {
            try {
                when (mode) {
                    SensorsAccessMode.ALWAYS -> {
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS, true)
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS_BACKGROUND, true)
                    }
                    SensorsAccessMode.WHILE_IN_USE -> {
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS, true)
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS_BACKGROUND, false)
                    }
                    SensorsAccessMode.DENIED -> {
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS_BACKGROUND, false)
                        applyPerm(packageName, Manifest.permission.OTHER_SENSORS, false)
                    }
                }
                LogManager.i(TAG, "Sensors for $packageName -> ${mode.label}")
                true
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed updating Sensors for $packageName: ${e.message}")
                false
            }
        }

    private suspend fun setRuntimePermission(
        packageName: String,
        permission: String,
        granted: Boolean,
        friendlyName: String,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            applyPerm(packageName, permission, granted)
            LogManager.i(TAG, "$friendlyName for $packageName -> ${if (granted) "Allowed" else "Blocked"}")
            true
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed updating $friendlyName for $packageName: ${e.message}")
            false
        }
    }

    private fun applyPerm(packageName: String, permission: String, granted: Boolean) {
        if (granted) {
            pm.grantRuntimePermission(packageName, permission, userHandle)
        } else {
            pm.revokeRuntimePermission(packageName, permission, userHandle)
        }
        try {
            pm.updatePermissionFlags(
                permission,
                packageName,
                PackageManager.FLAG_PERMISSION_USER_SET,
                PackageManager.FLAG_PERMISSION_USER_SET,
                userHandle,
            )
        } catch (_: Throwable) {
        }
    }

    suspend fun setAccountVisibility(packageName: String, account: Account, visible: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val visibility = if (visible) {
                    AccountManager.VISIBILITY_USER_MANAGED_VISIBLE
                } else {
                    AccountManager.VISIBILITY_USER_MANAGED_NOT_VISIBLE
                }
                val ok = accountManager.setAccountVisibility(account, packageName, visibility)
                LogManager.i(TAG, "Account '${account.name}' visibility for $packageName -> $visible")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting account visibility for $packageName: ${e.message}")
                false
            }
        }

    suspend fun setAppSwitch(packageName: String, id: AppSwitchId, choice: AppSwitchChoice): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val spec = switchSpec(id)
                val ed = GosPackageState.edit(packageName, userId)
                when (choice) {
                    AppSwitchChoice.DEFAULT -> spec.asw.setUseDefaultValue(ed)
                    AppSwitchChoice.ON -> spec.asw.set(ed, true)
                    AppSwitchChoice.OFF -> spec.asw.set(ed, false)
                }
                if (spec.requiresUidKill) {
                    ed.killUidAfterApply()
                }
                val ok = ed.apply()
                LogManager.i(TAG, "${spec.title} for $packageName -> ${choice.label} (ok=$ok)")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting $id for $packageName: ${e.message}")
                false
            }
        }

    suspend fun setAppSwitchNotification(packageName: String, id: AppSwitchId, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val spec = switchSpec(id)
                val ed = GosPackageState.edit(packageName, userId)
                spec.asw.setNotificationEnabled(ed, enabled)
                val ok = ed.apply()
                LogManager.i(TAG, "${spec.title} notifications for $packageName -> $enabled")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting notification for $id on $packageName: ${e.message}")
                false
            }
        }

    suspend fun setAppTimeZone(packageName: String, zoneId: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val ok = AppTimeZones.put(appContext, packageName, zoneId)
                // Restart the app if per-app timezone is currently active so the new zone applies cleanly
                val appInfo = pm.getApplicationInfoAsUser(packageName, 0, userId)
                val ps = GosPackageState.get(packageName, userId)
                if (AswUseUtcTimeZone.I.get(appContext, userId, appInfo, ps)) {
                    activityManager?.forceStopPackage(packageName)
                }
                LogManager.i(TAG, "Per-app time zone for $packageName -> $zoneId")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting time zone for $packageName: ${e.message}")
                false
            }
        }

    suspend fun setHideIndicator(packageName: String, hide: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val set = readPackageSetSetting(SETTING_HIDDEN_INDICATOR_APPS).toMutableSet()
                if (hide) set.add(packageName) else set.remove(packageName)
                val ok = Settings.Secure.putString(
                    appContext.contentResolver,
                    SETTING_HIDDEN_INDICATOR_APPS,
                    set.sorted().joinToString(","),
                )
                LogManager.i(TAG, "Hide privacy indicator for $packageName -> $hide")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting hidden indicator for $packageName: ${e.message}")
                false
            }
        }

    suspend fun setTellAdvancedProtection(packageName: String, tell: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val set = readPackageSetSetting(SETTING_ADV_PROT_HIDDEN_APPS).toMutableSet()
                if (tell) set.remove(packageName) else set.add(packageName)
                val ok = Settings.Secure.putString(
                    appContext.contentResolver,
                    SETTING_ADV_PROT_HIDDEN_APPS,
                    set.sorted().joinToString(","),
                )
                LogManager.i(TAG, "Tell Advanced Protection state to $packageName -> $tell")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting Advanced Protection visibility for $packageName: ${e.message}")
                false
            }
        }

    suspend fun setExploitProtectionCompatMode(packageName: String, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val ok = GosPackageState.edit(packageName, userId)
                    .setFlagState(GosPackageStateFlag.ENABLE_EXPLOIT_PROTECTION_COMPAT_MODE, enabled)
                    .killUidAfterApply()
                    .apply()
                LogManager.i(TAG, "Exploit Protection Compat Mode for $packageName -> $enabled")
                ok
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed setting Exploit Compat Mode for $packageName: ${e.message}")
                false
            }
        }

    suspend fun forceStopApp(packageName: String) = withContext(Dispatchers.IO) {
        try {
            activityManager?.forceStopPackage(packageName)
            LogManager.i(TAG, "Force stopped $packageName")
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to force stop $packageName: ${e.message}")
        }
    }

    private fun readPackageSetSetting(key: String): Set<String> {
        return (Settings.Secure.getString(appContext.contentResolver, key) ?: "")
            .split(',')
            .filter { it.isNotEmpty() }
            .toSet()
    }

    // --- AppSwitch metadata ---

    private data class SwitchSpec(
        val asw: AppSwitch,
        val title: String,
        val description: String,
        val onLabel: String,
        val offLabel: String,
        val notificationLabel: String? = null,
        val isHardening: Boolean = false,
        val warnsWhenDisabled: Boolean = false,
        val requiresUidKill: Boolean = true,
    )

    private fun switchSpec(id: AppSwitchId): SwitchSpec = when (id) {
        AppSwitchId.CLIPBOARD_READ -> SwitchSpec(
            asw = AswAllowClipboardRead.I,
            title = "Clipboard Read Access",
            description = "Control whether the app can read the clipboard without a manual paste",
            onLabel = "Allowed",
            offLabel = "Blocked",
            notificationLabel = "Notify when clipboard read is blocked",
            requiresUidKill = false,
        )
        AppSwitchId.FORCE_COARSE_LOCATION -> SwitchSpec(
            asw = AswForceCoarseLocation.I,
            title = "Approximate Location Only",
            description = "Downgrade precise location requests to approximate coordinates",
            onLabel = "Coarse only",
            offLabel = "Precise OK",
            requiresUidKill = false,
        )
        AppSwitchId.SPOOF_BATTERY -> SwitchSpec(
            asw = AswSpoofBatteryState.I,
            title = "Spoof Battery State",
            description = "Report a fixed neutral battery level and status to reduce fingerprinting",
            onLabel = "Spoofed",
            offLabel = "Real",
            requiresUidKill = true,
        )
        AppSwitchId.PER_APP_TIME_ZONE -> SwitchSpec(
            asw = AswUseUtcTimeZone.I,
            title = "Per-App Time Zone",
            description = "Report a custom time zone (default UTC) instead of the device time zone",
            onLabel = "Custom",
            offLabel = "System",
            requiresUidKill = true,
        )
        AppSwitchId.BLOCK_PLAY_INTEGRITY -> SwitchSpec(
            asw = AswBlockPlayIntegrityApi.I,
            title = "Play Integrity API",
            description = "Block hardware attestation / Play Integrity requests from this app",
            onLabel = "Blocked",
            offLabel = "Allowed",
            notificationLabel = "Notify when Play Integrity API is used",
            requiresUidKill = false,
        )
        AppSwitchId.HARDENED_MALLOC -> SwitchSpec(
            asw = AswUseHardenedMalloc.I,
            title = "Hardened Memory Allocator",
            description = "Use GrapheneOS hardened_malloc to mitigate heap memory corruption",
            onLabel = "Enabled",
            offLabel = "Disabled",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.MEMORY_TAGGING -> SwitchSpec(
            asw = AswUseMemoryTagging.I,
            title = "Memory Tagging (MTE)",
            description = "Enable hardware ARM Memory Tagging Extension checks",
            onLabel = "Enabled",
            offLabel = "Disabled",
            notificationLabel = "Notify on memory tagging violations",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.EXTENDED_VA_SPACE -> SwitchSpec(
            asw = AswUseExtendedVaSpace.I,
            title = "Extended Virtual Address Space",
            description = "Increase ASLR entropy with a larger 48-bit virtual address space",
            onLabel = "Enabled",
            offLabel = "Disabled",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.EXEC_SPAWNING -> SwitchSpec(
            asw = AswUseExecSpawning.I,
            title = "Exec-Based Spawning",
            description = "Spawn fresh exec processes for stronger ASLR isolation",
            onLabel = "Enabled",
            offLabel = "Disabled",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.DENY_NATIVE_DEBUG -> SwitchSpec(
            asw = AswDenyNativeDebug.I,
            title = "Native Debugging",
            description = "Block ptrace / native debugging of this app's processes",
            onLabel = "Blocked",
            offLabel = "Allowed",
            notificationLabel = "Notify when native debugging is blocked",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.RESTRICT_WEBVIEW_DCL -> SwitchSpec(
            asw = AswRestrictWebViewDynCodeLoading.I,
            title = "WebView JIT",
            description = "Disable WebView JIT compilation to shrink the attack surface",
            onLabel = "Disabled",
            offLabel = "Enabled",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.RESTRICT_MEMORY_DCL -> SwitchSpec(
            asw = AswRestrictMemoryDynCodeLoading.I,
            title = "Dynamic Code Loading (Memory)",
            description = "Block executing dynamically generated code from writable memory",
            onLabel = "Restricted",
            offLabel = "Allowed",
            notificationLabel = "Notify when memory DCL is blocked",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
        AppSwitchId.RESTRICT_STORAGE_DCL -> SwitchSpec(
            asw = AswRestrictStorageDynCodeLoading.I,
            title = "Dynamic Code Loading (Storage)",
            description = "Block loading executable code from writable app storage",
            onLabel = "Restricted",
            offLabel = "Allowed",
            notificationLabel = "Notify when storage DCL is blocked",
            isHardening = true,
            warnsWhenDisabled = true,
            requiresUidKill = true,
        )
    }

    private fun buildSwitchState(
        id: AppSwitchId,
        appInfo: ApplicationInfo,
        ps: GosPackageState,
    ): AppSwitchState {
        val spec = switchSpec(id)
        val si = AppSwitch.StateInfo()
        val effective = spec.asw.get(appContext, userId, appInfo, ps, si)
        val defaultVal = spec.asw.getDefaultValue(appContext, userId, appInfo, ps)
        val choice = when {
            si.isImmutable -> if (effective) AppSwitchChoice.ON else AppSwitchChoice.OFF
            si.isUsingDefaultValue -> AppSwitchChoice.DEFAULT
            effective -> AppSwitchChoice.ON
            else -> AppSwitchChoice.OFF
        }
        val reason = if (si.isImmutable) immutabilityLabel(si.immutabilityReason) else null
        return AppSwitchState(
            id = id,
            title = spec.title,
            description = spec.description,
            onLabel = spec.onLabel,
            offLabel = spec.offLabel,
            choice = choice,
            effectiveValue = effective,
            defaultValue = defaultVal,
            isImmutable = si.isImmutable,
            immutabilityReason = reason,
            hasNotification = spec.asw.hasNotification(),
            notificationEnabled = spec.asw.isNotificationEnabled(ps),
            notificationLabel = spec.notificationLabel,
            isHardening = spec.isHardening,
            warnsWhenDisabled = spec.warnsWhenDisabled,
            requiresUidKill = spec.requiresUidKill,
        )
    }

    private fun immutabilityLabel(reason: Int): String = when (reason) {
        AppSwitch.IR_IS_SYSTEM_APP -> "Managed by system app policy"
        AppSwitch.IR_NO_NATIVE_CODE -> "App has no native code"
        AppSwitch.IR_NON_64_BIT_NATIVE_CODE -> "App uses 32-bit native code"
        AppSwitch.IR_OPTED_IN_VIA_MANIFEST -> "Enforced by app manifest"
        AppSwitch.IR_IS_DEBUGGABLE_APP -> "Debuggable app"
        AppSwitch.IR_EXPLOIT_PROTECTION_COMPAT_MODE -> "Overridden by Exploit Protection Compat Mode"
        AppSwitch.IR_REQUIRED_BY_HARDENED_MALLOC -> "Required by Hardened Malloc"
        AppSwitch.IR_REQUIRED_BY_ZYGOTE_SPAWNING -> "Required by Zygote spawning"
        AppSwitch.IR_IS_DEFAULT_IME -> "Active default keyboard"
        else -> "Locked by OS policy"
    }

    companion object {
        private const val TAG = "AppControlRepo"
        private const val SETTING_HIDDEN_INDICATOR_APPS = "hidden_indicator_apps"
        private const val SETTING_ADV_PROT_HIDDEN_APPS = "advanced_protection_hidden_apps"
    }
}
