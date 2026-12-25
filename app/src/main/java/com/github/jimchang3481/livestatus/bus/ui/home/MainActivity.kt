package com.github.jimchang3481.livestatus.bus.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.jimchang3481.livestatus.bus.AlertMode
import com.github.jimchang3481.livestatus.bus.AppLanguage
import com.github.jimchang3481.livestatus.bus.BuildConfig
import com.github.jimchang3481.livestatus.bus.BusDiagnosticLog
import com.github.jimchang3481.livestatus.bus.BusPreferences
import com.github.jimchang3481.livestatus.bus.CapsuleStyle
import com.github.jimchang3481.livestatus.bus.ListenerHealthManager
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationListenerService
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusReminder
import com.github.jimchang3481.livestatus.bus.R
import com.github.jimchang3481.livestatus.bus.RenderEngine
import com.github.jimchang3481.livestatus.bus.clearMockBusUpdate
import com.github.jimchang3481.livestatus.bus.sendMockBusUpdate
import com.github.jimchang3481.livestatus.bus.testStandbyFilter
import com.github.jimchang3481.livestatus.bus.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        LiveStatusReminder.createChannels(this)
        setContent {
            val prefs = getSharedPreferences(BusPreferences.THEME_PREFS_NAME, Context.MODE_PRIVATE)
            var themeMode by remember {
                mutableStateOf(prefs.getString(BusPreferences.KEY_THEME, "system") ?: "system")
            }

            val isDark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                    WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
                }
            }

            AppTheme(darkTheme = isDark) {
                MainScreen(
                    themeMode = themeMode,
                    onThemeModeChange = { newMode ->
                        themeMode = newMode
                        prefs.edit { putString(BusPreferences.KEY_THEME, newMode) }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ListenerHealthManager.ensureListenerBoundOrSync(this)
    }
}

private fun canPostNotifications(context: Context): Boolean {
    val runtimeGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

private fun openActivitySafely(context: Context, intent: Intent, fallback: Intent? = null) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        if (fallback != null) {
            runCatching { context.startActivity(fallback) }
        }
    } catch (_: SecurityException) {
        if (fallback != null) {
            runCatching { context.startActivity(fallback) }
        }
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    openActivitySafely(context, intent)
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    openActivitySafely(context, intent, fallback)
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = "package:${context.packageName}".toUri()
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    openActivitySafely(context, directIntent, fallback)
}

private fun openXiaomiAutostartSettings(context: Context) {
    val miuiIntent = Intent().apply {
        component = ComponentName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    openActivitySafely(context, miuiIntent, fallback)
}

private fun openXiaomiBatteryPolicySettings(context: Context) {
    val miuiBatteryIntent = Intent().apply {
        component = ComponentName(
            "com.miui.powerkeeper",
            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
        )
        putExtra("package_name", context.packageName)
        putExtra("package_label", context.getString(R.string.app_name))
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    openActivitySafely(context, miuiBatteryIntent, fallback)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(themeMode: String, onThemeModeChange: (String) -> Unit) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (selectedTab == 0) {
                            stringResource(R.string.app_name)
                        } else {
                            stringResource(R.string.nav_settings)
                        },
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(300)) { width -> width } + fadeIn(tween(300)))
                            .togetherWith(slideOutHorizontally(tween(300)) { width -> -width } + fadeOut(tween(300)))
                    } else {
                        (slideInHorizontally(tween(300)) { width -> -width } + fadeIn(tween(300)))
                            .togetherWith(slideOutHorizontally(tween(300)) { width -> width } + fadeOut(tween(300)))
                    }
                },
                label = "TabTransition",
                modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
            ) { targetTab ->
                if (targetTab == 0) {
                    HomeTab()
                } else {
                    SettingsTab(themeMode, onThemeModeChange)
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 24.dp)
                    .height(64.dp)
                    .wrapContentWidth(),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                shadowElevation = 8.dp,
                tonalElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CustomTabItem(
                        selected = selectedTab == 0,
                        icon = Icons.Rounded.Home,
                        label = stringResource(R.string.nav_home),
                        onClick = {
                            if (selectedTab != 0) {
                                selectedTab = 0
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                    )
                    CustomTabItem(
                        selected = selectedTab == 1,
                        icon = Icons.Rounded.Settings,
                        label = stringResource(R.string.nav_settings),
                        onClick = {
                            if (selectedTab != 1) {
                                selectedTab = 1
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CustomTabItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "tab_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab_fg",
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
fun PreferenceGroupHeader(title: String) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
fun PreferenceItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit = {},
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        action()
    }
}

@Composable
fun StatusBadge(enabled: Boolean, enabledText: String, disabledText: String) {
    val containerColor = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val contentColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = if (enabled) enabledText else disabledText,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun ExpandablePermissionCard(
    icon: ImageVector,
    title: String,
    isGranted: Boolean,
    grantedText: String,
    deniedText: String,
    description: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    haptic: HapticFeedback,
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrowRotation")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        expanded = !expanded
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(
                    enabled = isGranted,
                    enabledText = grantedText,
                    disabledText = deniedText,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(arrowRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .padding(bottom = 8.dp),
                ) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onButtonClick()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(buttonText)
                    }
                }
            }
        }
    }
}

@Composable
fun HomeTab() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var isListenerEnabled by remember { mutableStateOf(ListenerHealthManager.isNotificationListenerGranted(context)) }
    var isListenerConnected by remember { mutableStateOf(LiveStatusNotificationListenerService.isListenerConnected) }
    var areNotificationsEnabled by remember { mutableStateOf(canPostNotifications(context)) }
    var canPostPromoted by remember { mutableStateOf(LiveStatusReminder.canPostPromotedNotifications(context)) }
    var isIgnoringBattery by remember { mutableStateOf(ListenerHealthManager.isIgnoringBatteryOptimizations(context)) }
    var logEntries by remember { mutableStateOf(BusDiagnosticLog.snapshot()) }

    fun refreshAllState() {
        isListenerEnabled = ListenerHealthManager.isNotificationListenerGranted(context)
        isListenerConnected = LiveStatusNotificationListenerService.isListenerConnected
        areNotificationsEnabled = canPostNotifications(context)
        canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
        isIgnoringBattery = ListenerHealthManager.isIgnoringBatteryOptimizations(context)
        logEntries = BusDiagnosticLog.snapshot()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        refreshAllState()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAllState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allReady = isListenerEnabled &&
        isListenerConnected &&
        areNotificationsEnabled &&
        canPostPromoted &&
        isIgnoringBattery

    val isCritical = !isListenerEnabled || !areNotificationsEnabled
    val statusContainerColor = when {
        isCritical -> Color(0xFFFFEBEE)
        !allReady -> Color(0xFFFFF8E1)
        else -> Color(0xFFE8F5E9)
    }
    val statusAccentColor = when {
        isCritical -> Color(0xFFF44336)
        !allReady -> Color(0xFFF57C00)
        else -> Color(0xFF4CAF50)
    }
    val statusTitleColor = when {
        isCritical -> Color(0xFFC62828)
        !allReady -> Color(0xFFE65100)
        else -> Color(0xFF2E7D32)
    }
    val statusTitle = when {
        !isListenerEnabled -> stringResource(R.string.status_no_listener_title)
        !areNotificationsEnabled -> stringResource(R.string.status_no_notif_title)
        !isListenerConnected -> stringResource(R.string.status_disconnected_title)
        !canPostPromoted -> stringResource(R.string.status_no_promoted_title)
        !isIgnoringBattery -> stringResource(R.string.status_battery_opt_title)
        else -> stringResource(R.string.status_ready_title)
    }
    val statusSubtitle = when {
        !isListenerEnabled -> stringResource(R.string.status_no_listener_subtitle)
        !areNotificationsEnabled -> stringResource(R.string.status_no_notif_subtitle)
        !isListenerConnected -> stringResource(R.string.status_disconnected_subtitle)
        !canPostPromoted -> stringResource(R.string.status_no_promoted_subtitle)
        !isIgnoringBattery -> stringResource(R.string.status_battery_opt_subtitle)
        else -> stringResource(R.string.status_ready_subtitle)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(
                top = 16.dp,
                bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = statusContainerColor),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = statusAccentColor,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusTitleColor,
                    )
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusAccentColor,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                when {
                    allReady -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    !isListenerEnabled -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openActivitySafely(
                                    context,
                                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Text(stringResource(R.string.action_grant))
                        }
                    }
                    !areNotificationsEnabled -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val runtimeGranted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!runtimeGranted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(context)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Text(stringResource(R.string.action_allow))
                        }
                    }
                    !isListenerConnected -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val synced = ListenerHealthManager.ensureListenerBoundOrSync(context)
                                refreshAllState()
                                val msg = if (synced) {
                                    context.getString(R.string.sync_feedback_synced)
                                } else {
                                    context.getString(R.string.sync_feedback_rebind)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE65100),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(stringResource(R.string.action_reconnect))
                        }
                    }
                    !canPostPromoted -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openAppNotificationSettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE65100),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(stringResource(R.string.action_settings))
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openBatteryOptimizationSettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE65100),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(stringResource(R.string.action_settings))
                        }
                    }
                }
            }
        }

        if (isListenerEnabled) {
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val synced = ListenerHealthManager.ensureListenerBoundOrSync(context)
                    refreshAllState()
                    val msg = if (synced) {
                        context.getString(R.string.sync_feedback_synced)
                    } else {
                        context.getString(R.string.sync_feedback_rebind)
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_sync_now))
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_guide))

        var expanded by remember { mutableStateOf(false) }
        val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrowRotation")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expanded = !expanded
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.guide_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.guide_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(arrowRotation),
                    )
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .padding(bottom = 8.dp),
                    ) {
                        Text(stringResource(R.string.guide_step_1), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stringResource(R.string.guide_step_2), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stringResource(R.string.guide_step_3), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stringResource(R.string.guide_step_4), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stringResource(R.string.guide_step_5), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val intent = context.packageManager.getLaunchIntentForPackage(
                                    LiveStatusNotificationListenerService.BUSPLUS_PACKAGE,
                                )
                                if (intent != null) {
                                    openActivitySafely(context, intent)
                                } else {
                                    val pkg = LiveStatusNotificationListenerService.BUSPLUS_PACKAGE
                                    openActivitySafely(
                                        context,
                                        Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri()),
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            "https://play.google.com/store/apps/details?id=$pkg".toUri(),
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Text(stringResource(R.string.action_open_busplus))
                        }
                    }
                }
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_dev_tools))

        var drawerExpanded by remember { mutableStateOf(false) }
        val drawerRotation by animateFloatAsState(if (drawerExpanded) 90f else 0f, label = "drawerRotation")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            drawerExpanded = !drawerExpanded
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dev_try_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.dev_try_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(drawerRotation),
                    )
                }

                AnimatedVisibility(
                    visible = drawerExpanded,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = stringResource(R.string.dev_mock_approaching_title),
                            subtitle = stringResource(R.string.dev_mock_approaching_subtitle),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!canPostNotifications(context)) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    LiveStatusReminder.sendMockBusUpdate(context, 0, true)
                                    logEntries = BusDiagnosticLog.snapshot()
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = stringResource(R.string.dev_mock_7m_title),
                            subtitle = stringResource(R.string.dev_mock_7m_subtitle),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!canPostNotifications(context)) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    LiveStatusReminder.sendMockBusUpdate(context, 7, false)
                                    logEntries = BusDiagnosticLog.snapshot()
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = stringResource(R.string.dev_mock_standby_title),
                            subtitle = stringResource(R.string.dev_mock_standby_subtitle),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val reason = LiveStatusReminder.testStandbyFilter(context)
                                logEntries = BusDiagnosticLog.snapshot()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.dev_standby_filtered_toast, reason),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = stringResource(R.string.dev_mock_clear_title),
                            subtitle = stringResource(R.string.dev_mock_clear_subtitle),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                LiveStatusReminder.clearMockBusUpdate(context)
                            },
                        )
                    }
                }
            }
        }

        // Collapsible diagnostic log card
        var logExpanded by remember { mutableStateOf(false) }
        val logRotation by animateFloatAsState(if (logExpanded) 90f else 0f, label = "logRotation")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            logExpanded = !logExpanded
                            if (logExpanded) {
                                logEntries = BusDiagnosticLog.snapshot()
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dev_log_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.dev_log_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(logRotation),
                    )
                }

                AnimatedVisibility(
                    visible = logExpanded,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 16.dp),
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))
                        if (logEntries.isEmpty()) {
                            Text(
                                text = stringResource(R.string.dev_log_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            logEntries.forEach { entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = "${entry.timeText} · ${entry.outcome}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (entry.title.isNotBlank()) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (entry.text.isNotBlank()) {
                                        Text(
                                            text = entry.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    BusDiagnosticLog.clear()
                                    logEntries = emptyList()
                                },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text(stringResource(R.string.dev_log_clear))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsulePreviewBanner(
    capsuleStyle: CapsuleStyle,
    includeRouteWhenApproaching: Boolean,
) {
    val context = LocalContext.current
    val sampleStation = stringResource(R.string.mock_station_name)
    val countdownPreview = LiveStatusReminder.formatCapsuleText(
        context = context,
        routeText = "5040A",
        station = sampleStation,
        event = BusEvent.ON_THE_WAY,
        remainingMinutes = 7,
        style = capsuleStyle,
        includeRouteWhenApproaching = includeRouteWhenApproaching,
    )
    val approachingPreview = LiveStatusReminder.formatCapsuleText(
        context = context,
        routeText = "5040A",
        station = sampleStation,
        event = BusEvent.APPROACHING,
        remainingMinutes = 0,
        style = capsuleStyle,
        includeRouteWhenApproaching = includeRouteWhenApproaching,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.capsule_preview_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleChipPreview(text = countdownPreview, accentColor = Color(0xFF06C167))
            CapsuleChipPreview(text = approachingPreview, accentColor = Color(0xFFFF5722))
        }
    }
}

@Composable
private fun CapsuleChipPreview(text: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF141619),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.DirectionsBus,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SettingsTab(themeMode: String, onThemeModeChange: (String) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var capsuleStyle by remember { mutableStateOf(BusPreferences.getCapsuleStyle(context)) }
    var renderEngine by remember { mutableStateOf(BusPreferences.getRenderEngine(context)) }
    var alertMode by remember { mutableStateOf(BusPreferences.getAlertMode(context)) }
    var appLanguage by remember { mutableStateOf(BusPreferences.getAppLanguage(context)) }
    var showProgressBar by remember { mutableStateOf(BusPreferences.isShowProgressBar(context)) }
    var hyperIslandFirstFloat by remember { mutableStateOf(BusPreferences.isHyperIslandFirstFloat(context)) }
    var includeRouteWhenApproaching by remember {
        mutableStateOf(BusPreferences.isIncludeRouteWhenApproaching(context))
    }

    var showThemeMenu by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showStyleMenu by remember { mutableStateOf(false) }
    var showEngineMenu by remember { mutableStateOf(false) }
    var showAlertMenu by remember { mutableStateOf(false) }

    var isListenerEnabled by remember { mutableStateOf(ListenerHealthManager.isNotificationListenerGranted(context)) }
    var areNotificationsEnabled by remember { mutableStateOf(canPostNotifications(context)) }
    var canPostPromoted by remember { mutableStateOf(LiveStatusReminder.canPostPromotedNotifications(context)) }
    var isIgnoringBattery by remember { mutableStateOf(ListenerHealthManager.isIgnoringBatteryOptimizations(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        areNotificationsEnabled = canPostNotifications(context)
        canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = ListenerHealthManager.isNotificationListenerGranted(context)
                areNotificationsEnabled = canPostNotifications(context)
                canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
                isIgnoringBattery = ListenerHealthManager.isIgnoringBatteryOptimizations(context)
                appLanguage = BusPreferences.getAppLanguage(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(
                top = 16.dp,
                bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
    ) {
        PreferenceGroupHeader(stringResource(R.string.section_appearance))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                // Theme Mode
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.ColorLens,
                        title = stringResource(R.string.pref_theme_title),
                        subtitle = when (themeMode) {
                            "light" -> stringResource(R.string.theme_light)
                            "dark" -> stringResource(R.string.theme_dark)
                            else -> stringResource(R.string.theme_system)
                        },
                        onClick = {
                            showThemeMenu = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    )

                    DropdownMenu(
                        expanded = showThemeMenu,
                        onDismissRequest = { showThemeMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_system)) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("system")
                                showThemeMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_light)) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("light")
                                showThemeMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.theme_dark)) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("dark")
                                showThemeMenu = false
                            },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                // Language Picker (Android 13+ LocaleManager)
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.pref_language_title),
                        subtitle = languageLabel(appLanguage),
                        onClick = {
                            showLanguageMenu = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    )

                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false },
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(languageLabel(lang)) },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    appLanguage = lang
                                    showLanguageMenu = false
                                    BusPreferences.setAppLanguage(context, lang)
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                // Capsule Text Format (6 styles)
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.FontDownload,
                        title = stringResource(R.string.pref_capsule_style_title),
                        subtitle = capsuleStyleLabel(capsuleStyle),
                        onClick = {
                            showStyleMenu = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    )

                    DropdownMenu(
                        expanded = showStyleMenu,
                        onDismissRequest = { showStyleMenu = false },
                    ) {
                        CapsuleStyle.entries.forEach { style ->
                            DropdownMenuItem(
                                text = { Text(capsuleStyleLabel(style)) },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    capsuleStyle = style
                                    BusPreferences.setCapsuleStyle(context, style)
                                    showStyleMenu = false
                                },
                            )
                        }
                    }
                }

                CapsulePreviewBanner(
                    capsuleStyle = capsuleStyle,
                    includeRouteWhenApproaching = includeRouteWhenApproaching,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                // Include Route When Approaching
                PreferenceItem(
                    icon = Icons.Rounded.DirectionsBus,
                    title = stringResource(R.string.pref_route_approaching_title),
                    subtitle = stringResource(R.string.pref_route_approaching_subtitle),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        includeRouteWhenApproaching = !includeRouteWhenApproaching
                        BusPreferences.setIncludeRouteWhenApproaching(context, includeRouteWhenApproaching)
                    },
                    action = {
                        Switch(
                            checked = includeRouteWhenApproaching,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                includeRouteWhenApproaching = it
                                BusPreferences.setIncludeRouteWhenApproaching(context, it)
                            },
                        )
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                // Progress Bar Toggle
                PreferenceItem(
                    icon = Icons.Rounded.LinearScale,
                    title = stringResource(R.string.pref_progress_bar_title),
                    subtitle = stringResource(R.string.pref_progress_bar_subtitle),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showProgressBar = !showProgressBar
                        BusPreferences.setShowProgressBar(context, showProgressBar)
                    },
                    action = {
                        Switch(
                            checked = showProgressBar,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showProgressBar = it
                                BusPreferences.setShowProgressBar(context, it)
                            },
                        )
                    },
                )
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_display_engine))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.pref_render_engine_title),
                        subtitle = renderEngineLabel(renderEngine),
                        onClick = {
                            showEngineMenu = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    )

                    DropdownMenu(
                        expanded = showEngineMenu,
                        onDismissRequest = { showEngineMenu = false },
                    ) {
                        RenderEngine.entries.forEach { engine ->
                            DropdownMenuItem(
                                text = { Text(renderEngineLabel(engine)) },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    renderEngine = engine
                                    BusPreferences.setRenderEngine(context, engine)
                                    showEngineMenu = false
                                },
                            )
                        }
                    }
                }

                if (renderEngine != RenderEngine.ANDROID_NATIVE) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    PreferenceItem(
                        icon = Icons.Rounded.Smartphone,
                        title = stringResource(R.string.pref_hyper_float_title),
                        subtitle = stringResource(R.string.pref_hyper_float_subtitle),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            hyperIslandFirstFloat = !hyperIslandFirstFloat
                            BusPreferences.setHyperIslandFirstFloat(context, hyperIslandFirstFloat)
                        },
                        action = {
                            Switch(
                                checked = hyperIslandFirstFloat,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    hyperIslandFirstFloat = it
                                    BusPreferences.setHyperIslandFirstFloat(context, it)
                                },
                            )
                        },
                    )
                }
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_notifications))

        ExpandablePermissionCard(
            icon = Icons.Rounded.Notifications,
            title = stringResource(R.string.perm_listener_title),
            isGranted = isListenerEnabled,
            grantedText = stringResource(R.string.badge_enabled),
            deniedText = stringResource(R.string.badge_disabled),
            description = stringResource(R.string.perm_listener_desc),
            buttonText = stringResource(R.string.perm_listener_btn),
            onButtonClick = {
                openActivitySafely(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            haptic = haptic,
        )

        ExpandablePermissionCard(
            icon = Icons.Rounded.NotificationsActive,
            title = stringResource(R.string.perm_post_notif_title),
            isGranted = areNotificationsEnabled,
            grantedText = stringResource(R.string.badge_allowed),
            deniedText = stringResource(R.string.badge_not_allowed),
            description = stringResource(R.string.perm_post_notif_desc),
            buttonText = stringResource(R.string.perm_post_notif_btn),
            onButtonClick = {
                val runtimeGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!runtimeGranted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            },
            haptic = haptic,
        )

        ExpandablePermissionCard(
            icon = Icons.Rounded.Smartphone,
            title = stringResource(R.string.perm_promoted_title),
            isGranted = canPostPromoted,
            grantedText = stringResource(R.string.badge_enabled),
            deniedText = stringResource(R.string.badge_disabled),
            description = stringResource(R.string.perm_promoted_desc),
            buttonText = stringResource(R.string.perm_promoted_btn),
            onButtonClick = {
                openAppNotificationSettings(context)
            },
            haptic = haptic,
        )

        ExpandablePermissionCard(
            icon = Icons.Rounded.BatteryChargingFull,
            title = stringResource(R.string.perm_battery_title),
            isGranted = isIgnoringBattery,
            grantedText = stringResource(R.string.badge_enabled),
            deniedText = stringResource(R.string.badge_disabled),
            description = stringResource(R.string.perm_battery_desc),
            buttonText = stringResource(R.string.perm_battery_btn),
            onButtonClick = {
                openBatteryOptimizationSettings(context)
            },
            haptic = haptic,
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Box {
                PreferenceItem(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.pref_alert_mode_title),
                    subtitle = alertModeLabel(alertMode),
                    onClick = {
                        showAlertMenu = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )

                DropdownMenu(
                    expanded = showAlertMenu,
                    onDismissRequest = { showAlertMenu = false },
                ) {
                    AlertMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(alertModeLabel(mode)) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                alertMode = mode
                                BusPreferences.setAlertMode(context, mode)
                                showAlertMenu = false
                            },
                        )
                    }
                }
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_xiaomi))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.xiaomi_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.xiaomi_card_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.xiaomi_step_1), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.xiaomi_step_2), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.xiaomi_step_3), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.xiaomi_step_4), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(16.dp))
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openXiaomiAutostartSettings(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_xiaomi_autostart))
                }
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openXiaomiBatteryPolicySettings(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_xiaomi_battery))
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openAppDetailsSettings(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_app_system_settings))
                }
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_privacy))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.privacy_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.privacy_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        PreferenceGroupHeader(stringResource(R.string.section_about))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column {
                PreferenceItem(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.about_version_title),
                    subtitle = stringResource(R.string.about_version_subtitle, BuildConfig.VERSION_NAME),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                PreferenceItem(
                    icon = Icons.Rounded.OpenInBrowser,
                    title = stringResource(R.string.about_github_title),
                    subtitle = stringResource(R.string.about_github_subtitle),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openActivitySafely(
                            context,
                            Intent(
                                Intent.ACTION_VIEW,
                                "https://github.com/Jimchang3481/live-status-reminder-bus-".toUri(),
                            ),
                        )
                    },
                    action = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun languageLabel(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.lang_system)
    AppLanguage.ZH_TW -> stringResource(R.string.lang_zh_tw)
    AppLanguage.ZH_CN -> stringResource(R.string.lang_zh_cn)
    AppLanguage.EN -> stringResource(R.string.lang_en)
    AppLanguage.JA -> stringResource(R.string.lang_ja)
}

@Composable
private fun capsuleStyleLabel(style: CapsuleStyle): String = when (style) {
    CapsuleStyle.MINIMAL -> stringResource(R.string.style_minimal)
    CapsuleStyle.CHINESE -> stringResource(R.string.style_chinese)
    CapsuleStyle.FULL -> stringResource(R.string.style_full)
    CapsuleStyle.COMPACT -> stringResource(R.string.style_compact)
    CapsuleStyle.ETA_ONLY -> stringResource(R.string.style_eta_only)
    CapsuleStyle.ROUTE_STATION -> stringResource(R.string.style_route_station)
}

@Composable
private fun renderEngineLabel(engine: RenderEngine): String = when (engine) {
    RenderEngine.AUTO -> stringResource(R.string.engine_auto)
    RenderEngine.HYPER_ISLAND -> stringResource(R.string.engine_hyper_island)
    RenderEngine.ANDROID_NATIVE -> stringResource(R.string.engine_android_native)
}

@Composable
private fun alertModeLabel(mode: AlertMode): String = when (mode) {
    AlertMode.SILENT -> stringResource(R.string.alert_silent)
    AlertMode.APPROACHING_ONLY -> stringResource(R.string.alert_approaching_only)
    AlertMode.ALWAYS -> stringResource(R.string.alert_always)
}
