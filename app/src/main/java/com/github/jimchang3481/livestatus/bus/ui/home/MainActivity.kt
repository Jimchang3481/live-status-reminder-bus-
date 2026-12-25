package com.github.jimchang3481.livestatus.bus.ui.home

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.jimchang3481.livestatus.bus.BuildConfig
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationListenerService
import com.github.jimchang3481.livestatus.bus.LiveStatusReminder
import com.github.jimchang3481.livestatus.bus.clearMockBusUpdate
import com.github.jimchang3481.livestatus.bus.sendMockBusUpdate
import com.github.jimchang3481.livestatus.bus.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        LiveStatusReminder.createChannels(this)
        setContent {
            val prefs = getSharedPreferences("app_theme_mode", Context.MODE_PRIVATE)
            var themeMode by remember { mutableStateOf(prefs.getString("theme", "system") ?: "system") }
            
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
                        prefs.edit().putString("theme", newMode).apply()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 僅在已授權但監聽服務尚未連線時，透過官方 requestRebind 請求系統重新綁定，
        // 避免每次回到 App 都停用/重啟元件而中斷正在運作的監聽服務。
        if (isNotificationListenerGranted(this) && !LiveStatusNotificationListenerService.isListenerConnected) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(this, LiveStatusNotificationListenerService::class.java),
                )
            }
        }
    }
}

private fun isNotificationListenerGranted(context: Context): Boolean {
    val componentName = ComponentName(context, LiveStatusNotificationListenerService::class.java)
    val manager = context.getSystemService(NotificationManager::class.java)
    return runCatching {
        manager.isNotificationListenerAccessGranted(componentName)
    }.getOrElse {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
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
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    openActivitySafely(context, intent)
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    openActivitySafely(context, intent, fallback)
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
                        text = if (selectedTab == 0) "Bus+ 即時動態" else "設定",
                        fontWeight = FontWeight.Bold
                    ) 
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1. 主要內容滾動區（帶滑動過渡動畫）
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(300)) { width -> width } + fadeIn(tween(300))).togetherWith(slideOutHorizontally(tween(300)) { width -> -width } + fadeOut(tween(300)))
                    } else {
                        (slideInHorizontally(tween(300)) { width -> -width } + fadeIn(tween(300))).togetherWith(slideOutHorizontally(tween(300)) { width -> width } + fadeOut(tween(300)))
                    }
                },
                label = "TabTransition",
                modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
            ) { targetTab ->
                if (targetTab == 0) {
                    HomeTab()
                } else {
                    SettingsTab(themeMode, onThemeModeChange)
                }
            }

            // 2. 真正懸浮在畫面最底部的獨立膠囊 (完全不貼底！)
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
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CustomTabItem(
                        selected = selectedTab == 0,
                        icon = Icons.Rounded.Home,
                        label = "首頁",
                        onClick = {
                            if (selectedTab != 0) {
                                selectedTab = 0
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                    CustomTabItem(
                        selected = selectedTab == 1,
                        icon = Icons.Rounded.Settings,
                        label = "設定",
                        onClick = {
                            if (selectedTab != 1) {
                                selectedTab = 1
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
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
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab_fg"
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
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
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

@Composable
fun PreferenceItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit = {},
    action: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        action()
    }
}

@Composable
fun StatusBadge(enabled: Boolean, enabledText: String = "✓ 已開啟", disabledText: String = "未開啟") {
    val containerColor = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val contentColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (enabled) enabledText else disabledText,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ExpandablePermissionCard(
    icon: ImageVector,
    title: String,
    isGranted: Boolean,
    grantedText: String = "✓ 已開啟",
    deniedText: String = "未開啟",
    description: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    haptic: HapticFeedback
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrowRotation")

    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(
                    enabled = isGranted,
                    enabledText = grantedText,
                    disabledText = deniedText
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(arrowRotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).padding(bottom = 8.dp)) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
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
    var isListenerEnabled by remember { mutableStateOf(isNotificationListenerGranted(context)) }
    var areNotificationsEnabled by remember { mutableStateOf(canPostNotifications(context)) }
    var canPostPromoted by remember { mutableStateOf(LiveStatusReminder.canPostPromotedNotifications(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        areNotificationsEnabled = canPostNotifications(context)
        canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = isNotificationListenerGranted(context)
                areNotificationsEnabled = canPostNotifications(context)
                canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allReady = isListenerEnabled && areNotificationsEnabled && canPostPromoted
    val statusContainerColor = when {
        !isListenerEnabled || !areNotificationsEnabled -> Color(0xFFFFEBEE)
        !canPostPromoted -> Color(0xFFFFF8E1)
        else -> Color(0xFFE8F5E9)
    }
    val statusAccentColor = when {
        !isListenerEnabled || !areNotificationsEnabled -> Color(0xFFF44336)
        !canPostPromoted -> Color(0xFFF57C00)
        else -> Color(0xFF4CAF50)
    }
    val statusTitleColor = when {
        !isListenerEnabled || !areNotificationsEnabled -> Color(0xFFC62828)
        !canPostPromoted -> Color(0xFFE65100)
        else -> Color(0xFF2E7D32)
    }
    val statusTitle = when {
        !isListenerEnabled -> "尚未授權通知讀取"
        !areNotificationsEnabled -> "尚未允許顯示通知"
        !canPostPromoted -> "尚未開啟即時動態權限"
        else -> "監聽服務運作中"
    }
    val statusSubtitle = when {
        !isListenerEnabled -> "點擊右側按鈕開啟通知存取權限"
        !areNotificationsEnabled -> "開啟後才能顯示公車倒數動態"
        !canPostPromoted -> "請於系統設定允許即時動態 (Live Updates)"
        else -> "已授權讀取通知與即時動態"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = statusContainerColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = statusAccentColor,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusTitleColor
                    )
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusAccentColor
                    )
                }

                when {
                    allReady -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "已授權",
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(32.dp)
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
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Text("授權")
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
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Text("允許")
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openAppNotificationSettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE65100),
                                contentColor = Color.White
                            )
                        ) {
                            Text("設定")
                        }
                    }
                }
            }
        }

        PreferenceGroupHeader("使用教學")
        
        var expanded by remember { mutableStateOf(false) }
        val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrowRotation")

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bus+ 上車提醒",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "點擊展開詳細教學",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(arrowRotation)
                    )
                }
                
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).padding(bottom = 8.dp)) {
                        Text("1. 開啟 Bus+ App", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("2. 找到您要搭的路線與站牌並點選", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("3. 點擊「上車提醒」，進入「進階通知」", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("4. 設定「30 分鐘內持續通知」（依個人搭乘時段自訂）", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("5. 狀態列與即時動態 (Live Updates) 即會自動常駐倒數！", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")),
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://play.google.com/store/apps/details?id=$pkg"),
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("開啟 Bus+ App")
                        }
                    }
                }
            }
        }
        
        PreferenceGroupHeader("開發者工具")
        
        var drawerExpanded by remember { mutableStateOf(false) }
        val drawerRotation by animateFloatAsState(if (drawerExpanded) 90f else 0f, label = "drawerRotation")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "試用即時通知",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "發送測試用的即時動態",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(drawerRotation)
                    )
                }
                
                AnimatedVisibility(
                    visible = drawerExpanded,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = "模擬即將進站",
                            subtitle = "發送 0 分鐘進站動態",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!canPostNotifications(context)) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    LiveStatusReminder.sendMockBusUpdate(context, 0, true)
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = "模擬倒數 7 分鐘",
                            subtitle = "發送 7 分鐘抵達動態",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!canPostNotifications(context)) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    LiveStatusReminder.sendMockBusUpdate(context, 7, false)
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        PreferenceItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = "模擬清除動態",
                            subtitle = "清除目前畫面上的即時動態",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                LiveStatusReminder.clearMockBusUpdate(context)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(themeMode: String, onThemeModeChange: (String) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = context.getSharedPreferences(LiveStatusReminder.PREFS_NAME, Context.MODE_PRIVATE)
    
    var capsuleStyle by remember {
        mutableStateOf(prefs.getString(LiveStatusReminder.KEY_CAPSULE_STYLE, "minimal") ?: "minimal")
    }
    var soundVibration by remember {
        mutableStateOf(prefs.getBoolean(LiveStatusReminder.KEY_SOUND_VIBRATION, false))
    }
    
    var showThemeMenu by remember { mutableStateOf(false) }
    var showStyleMenu by remember { mutableStateOf(false) }

    var isListenerEnabled by remember { mutableStateOf(isNotificationListenerGranted(context)) }
    var areNotificationsEnabled by remember { mutableStateOf(canPostNotifications(context)) }
    var canPostPromoted by remember { mutableStateOf(LiveStatusReminder.canPostPromotedNotifications(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        areNotificationsEnabled = canPostNotifications(context)
        canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = isNotificationListenerGranted(context)
                areNotificationsEnabled = canPostNotifications(context)
                canPostPromoted = LiveStatusReminder.canPostPromotedNotifications(context)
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
            .padding(top = 16.dp, bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    ) {
        PreferenceGroupHeader("外觀")
        
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column {
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.ColorLens,
                        title = "主題模式",
                        subtitle = when (themeMode) {
                            "light" -> "淺色模式"
                            "dark" -> "深色模式"
                            else -> "遵循系統"
                        },
                        onClick = { 
                            showThemeMenu = true 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    
                    DropdownMenu(
                        expanded = showThemeMenu,
                        onDismissRequest = { showThemeMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("遵循系統") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("system")
                                showThemeMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("淺色模式") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("light")
                                showThemeMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("深色模式") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange("dark")
                                showThemeMenu = false
                            }
                        )
                    }
                }
                
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                
                Box {
                    PreferenceItem(
                        icon = Icons.Rounded.FontDownload,
                        title = "即時動態文字格式",
                        subtitle = when (capsuleStyle) {
                            "minimal" -> "精簡 (5040 · 7m)"
                            "chinese" -> "中文 (5040 · 7分)"
                            else -> "完整 (5040 7分到站)"
                        },
                        onClick = { 
                            showStyleMenu = true 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    
                    DropdownMenu(
                        expanded = showStyleMenu,
                        onDismissRequest = { showStyleMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("精簡 (5040 · 7m)") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                capsuleStyle = "minimal"
                                prefs.edit().putString(LiveStatusReminder.KEY_CAPSULE_STYLE, "minimal").apply()
                                showStyleMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("中文 (5040 · 7分)") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                capsuleStyle = "chinese"
                                prefs.edit().putString(LiveStatusReminder.KEY_CAPSULE_STYLE, "chinese").apply()
                                showStyleMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("完整 (5040 7分到站)") },
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                capsuleStyle = "full"
                                prefs.edit().putString(LiveStatusReminder.KEY_CAPSULE_STYLE, "full").apply()
                                showStyleMenu = false
                            }
                        )
                    }
                }
            }
        }
        
        PreferenceGroupHeader("系統通知")
        
        ExpandablePermissionCard(
            icon = Icons.Rounded.Notifications,
            title = "讀取狀態通知",
            isGranted = isListenerEnabled,
            description = "允許 App 監聽 Bus+ 的到站狀態通知，用以提取公車預估時間並升級為 Android 16 即時動態 (Live Updates)。",
            buttonText = "開啟通知存取權限 →",
            onButtonClick = {
                openActivitySafely(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            haptic = haptic
        )

        ExpandablePermissionCard(
            icon = Icons.Rounded.NotificationsActive,
            title = "顯示即時通知",
            isGranted = areNotificationsEnabled,
            grantedText = "✓ 已允許",
            deniedText = "未允許",
            description = "讓公車動態固定顯示在狀態列膠囊與鎖定螢幕通知中，隨時掌握進站時間。",
            buttonText = "允許提醒通知 →",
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
            haptic = haptic
        )

        ExpandablePermissionCard(
            icon = Icons.Rounded.Smartphone,
            title = "即時動態 (Live Updates)",
            isGranted = canPostPromoted,
            grantedText = "✓ 已開啟",
            deniedText = "未開啟",
            description = "Android 16+ 需要允許「即時動態 / 焦點通知」權限，才能將公車倒數以狀態列膠囊形式常駐顯示。",
            buttonText = "開啟系統通知設定 →",
            onButtonClick = {
                openAppNotificationSettings(context)
            },
            haptic = haptic
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            PreferenceItem(
                icon = Icons.Rounded.Vibration,
                title = "通知音效與震動",
                subtitle = if (soundVibration) "開啟" else "關閉",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    soundVibration = !soundVibration
                    prefs.edit().putBoolean(LiveStatusReminder.KEY_SOUND_VIBRATION, soundVibration).apply()
                },
                action = {
                    Switch(
                        checked = soundVibration,
                        onCheckedChange = { 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            soundVibration = it
                            prefs.edit().putBoolean(LiveStatusReminder.KEY_SOUND_VIBRATION, it).apply()
                        }
                    )
                }
            )
        }

        PreferenceGroupHeader("小米 / HyperOS 專屬設定")
        
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "背景執行與膠囊設定",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "為避免通知監聽在背景被停止，請依序檢查：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("1. 設定 → 應用程式 → 權限 → 背景自啟動，允許本 App。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text("2. 在安全中心的背景 App 鎖定功能鎖定本 App，避免清除最近使用的 App 時一併停止。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text("3. 省電策略改為「無限制」，避免被系統後台殺後台。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Text("4. 若通知已出現但膠囊沒有出現，確保已允許「浮動通知」與「焦點通知/即時動態」。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(16.dp))
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openAppDetailsSettings(context)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("開啟 App 系統設定 →")
                }
            }
        }
        
        PreferenceGroupHeader("運作原理與隱私安全")
        
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "純本機運行，無連網功能",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "本工具僅透過系統通知監聽服務，在手機端即時解析 Bus+ 的通知並轉發為 Android 16 即時動態。\n\n本 App 連網路權限都沒開，完全在裝置端運作，不會也不能上傳你的任何資料，請安心使用。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        PreferenceGroupHeader("關於")
        
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column {
                PreferenceItem(
                    icon = Icons.Rounded.Code,
                    title = "版本",
                    subtitle = "${BuildConfig.VERSION_NAME} (基於 Jimmy Huang (jimmy90109) MIT 開源專案精簡客製化)"
                )
                
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                
                PreferenceItem(
                    icon = Icons.Rounded.OpenInBrowser,
                    title = "GitHub",
                    subtitle = "瀏覽原始碼",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openActivitySafely(
                            context,
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Jimchang3481/live-status-reminder-bus-"),
                            ),
                        )
                    },
                    action = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }
    }
}
