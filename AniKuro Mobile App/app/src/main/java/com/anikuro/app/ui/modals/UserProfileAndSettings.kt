package com.anikuro.app.ui.modals

import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import com.anikuro.app.data.local.AiringNotificationScheduler
import com.anikuro.app.data.local.AppLockHelper
import com.anikuro.app.data.local.findFragmentActivity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anikuro.app.R
import com.anikuro.app.data.local.AppReleaseInfo
import com.anikuro.app.data.local.AppUpdater
import com.anikuro.app.data.model.*
import com.anikuro.app.ui.screens.UserProfileBody
import com.anikuro.app.ui.theme.resolveColorScheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileSheet(
    user: UserProfile?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        if (isLoading || user == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            UserProfileBody(
                user = user,
                isOwnProfile = false,
                onOpenMedia = onOpenMedia
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val previewDark = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    var showAbout by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Appearance & Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Text(
                text = "Theme",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // System / Light / Dark Segmented Button
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                AppThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = AppThemeMode.entries.size
                        ),
                        label = {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    )
                }
            }

            // Horizontal Theme Preview Cards
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(AppThemeStyle.entries, key = { it.name }) { style ->
                    ThemePreviewCard(
                        style = style,
                        selected = settings.themeStyle == style,
                        isDark = previewDark,
                        pureBlack = settings.pureBlackDarkMode,
                        onClick = { onUpdateSettings { it.copy(themeStyle = style) } }
                    )
                }
            }

            // Pure black dark mode toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onUpdateSettings { it.copy(pureBlackDarkMode = !it.pureBlackDarkMode) }
                    }
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Pure black dark mode",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = settings.pureBlackDarkMode,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(pureBlackDarkMode = checked) }
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))

            // App Lock row
            val context = LocalContext.current
            var lockError by remember { mutableStateOf<String?>(null) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Lock",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = lockError ?: "Use fingerprint or device password to unlock",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lockError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.appLockEnabled,
                    onCheckedChange = { checked ->
                        lockError = null
                        val activity = context.findFragmentActivity()
                        if (activity == null) {
                            lockError = "Unable to launch fingerprint prompt from this screen"
                            return@Switch
                        }
                        val biometricError = AppLockHelper.checkBiometricReady(context)
                        if (biometricError != null) {
                            lockError = biometricError
                            return@Switch
                        }
                        AppLockHelper.authenticate(
                            activity = activity,
                            title = if (checked) "Enable App Lock" else "Disable App Lock",
                            subtitle = "Verify your fingerprint to continue",
                            requireBiometricOnly = true,
                            onSuccess = {
                                onUpdateSettings { it.copy(appLockEnabled = checked) }
                            },
                            onError = { err ->
                                lockError = err
                            }
                        )
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))

            // Background Episode Alerts Setup (for POCO / MIUI / Power Saving)
            val exactAlarmsAllowed = AiringNotificationScheduler.canScheduleExactAlarms(context)
            val batteryUnrestricted = AiringNotificationScheduler.isIgnoringBatteryOptimizations(context)
            val isPocoOrXiaomi = AiringNotificationScheduler.isXiaomiOrPoco()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Background Episode Alerts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (!exactAlarmsAllowed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AiringNotificationScheduler.openExactAlarmSettings(context) }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow Exact Alarms", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Required for on-time episode alerts in power saving mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (!batteryUnrestricted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AiringNotificationScheduler.openBatteryOptimizationSettings(context) }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Set Battery to Unrestricted", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Prevents system battery saver from blocking background alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (isPocoOrXiaomi) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AiringNotificationScheduler.openAutostartSettings(context) }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable POCO / MIUI Autostart", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Required on POCO/Xiaomi so alerts fire when app is closed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (exactAlarmsAllowed && batteryUnrestricted && !isPocoOrXiaomi) {
                    Text(
                        text = "Background alarms and battery settings are ready.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))

            // About row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAbout = true }
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "About",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "AniKuro v1.0.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
private fun ThemePreviewCard(
    style: AppThemeStyle,
    selected: Boolean,
    isDark: Boolean,
    pureBlack: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val scheme = resolveColorScheme(
        style = style,
        isDark = isDark,
        pureBlack = pureBlack,
        context = context
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(102.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.background)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            // Top bar pill + selected check badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(scheme.onSurface.copy(alpha = 0.9f))
                )
                if (selected) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(scheme.primary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            // Middle preview card with two-tone badge
            Box(
                modifier = Modifier
                    .padding(start = 10.dp, top = 36.dp)
                    .width(46.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceContainerHigh)
            ) {
                Row(
                    modifier = Modifier
                        .padding(6.dp)
                        .width(24.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(scheme.secondary)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(scheme.primary)
                    )
                }
            }

            // Bottom navigation bar preview
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(scheme.primary)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.7f))
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = style.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            lineHeight = MaterialTheme.typography.labelMedium.lineHeight
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (currentVersion, currentBuild) = remember { AppUpdater.getCurrentVersionInfo(context) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdates by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("About", fontWeight = FontWeight.Normal) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
            ) {
                // Centered App Icon + Name + Version
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                setImageResource(R.mipmap.ic_launcher_round)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }
                        },
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "AniKuro",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "v$currentVersion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                // Version
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { }
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Text("Version", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "AniKuro v$currentVersion (Build $currentBuild)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Check for updates
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isCheckingUpdates) {
                            isCheckingUpdates = true
                            scope.launch {
                                try {
                                    val info = AppUpdater.checkForUpdates(context)
                                    if (info.isUpdateAvailable) {
                                        availableRelease = info
                                    } else {
                                        statusMessage = "No updates available. You are on the latest version (v$currentVersion)."
                                    }
                                } catch (e: Exception) {
                                    statusMessage = e.message ?: "Could not check for updates."
                                } finally {
                                    isCheckingUpdates = false
                                }
                            }
                        }
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = if (isCheckingUpdates) "Checking for updates..." else "Check for updates",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                // What's new
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWhatsNew = true }
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Text("What's new", style = MaterialTheme.typography.bodyLarge)
                }

                // Open source licenses
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLicenses = true }
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Text("Open source licenses", style = MaterialTheme.typography.bodyLarge)
                }

                // Bottom Social / Links Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp)
                ) {
                    IconButton(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kurosensei2090/AniKuro"))
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = "GitHub",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://anilist.co"))
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = "AniList",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }

    availableRelease?.let { rel ->
        UpdateAvailableDialog(
            release = rel,
            onDismiss = { availableRelease = null }
        )
    }

    statusMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { statusMessage = null },
            title = { Text("Updates") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { statusMessage = null }) { Text("OK") }
            }
        )
    }

    if (showWhatsNew) {
        AlertDialog(
            onDismissRequest = { showWhatsNew = false },
            title = { Text("What's New in v$currentVersion") },
            text = {
                Text(
                    "• Full native Jetpack Compose & Material 3 (Material You) UI\n" +
                        "• 19 theme presets + Pure black dark mode\n" +
                        "• Pull-to-refresh across all screens & automatic AniList sync\n" +
                        "• Interactive Tags, Genres, Studios, Format & Season filters\n" +
                        "• Kuro-Sensei AI suggestions & episode airing notifications"
                )
            },
            confirmButton = {
                TextButton(onClick = { showWhatsNew = false }) { Text("OK") }
            }
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open Source Licenses") },
            text = {
                Text(
                    "AniKuro — MIT License\nCopyright (c) 2026 AniKuro\n\n" +
                        "Built with:\n" +
                        "• Jetpack Compose & Material 3 (Apache 2.0)\n" +
                        "• Coil Compose (Apache 2.0)\n" +
                        "• OkHttp (Apache 2.0)"
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun UpdateAvailableDialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Update Available", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = release.title.ifBlank { release.tagName },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("What's New:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    text = release.changelog,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Tapping Download opens Chrome to download the latest APK directly from GitHub. Install it from your browser's Downloads section.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AppUpdater.openUpdateInBrowser(context, release)
                    onDismiss()
                }
            ) {
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Later") }
        }
    )
}
