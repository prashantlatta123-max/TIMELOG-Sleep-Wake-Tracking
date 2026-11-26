
package com.sarotech.timelog

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.sarotech.timelog.analytics.ActivityAnalytics
import com.sarotech.timelog.analytics.HumanClassifier
import com.sarotech.timelog.analytics.SleepWakeAnalytics
import com.sarotech.timelog.data.ActivityEvent
import com.sarotech.timelog.data.BackupManager
import com.sarotech.timelog.data.TimeLogDatabase
import com.sarotech.timelog.tracking.TrackingService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Accent = Color(0xFF16865B)

private enum class Page(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    TIMELINE("Timeline", Icons.Outlined.Timeline),
    REPORTS("Reports", Icons.Outlined.BarChart),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

private enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val exportBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            lifecycleScope.launch {
                runCatching {
                    BackupManager.export(this@MainActivity, uri)
                }
            }
        }
    }

    private val importBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            lifecycleScope.launch {
                runCatching {
                    BackupManager.restore(this@MainActivity, uri)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }

        if (
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_PHONE_STATE),
                200
            )
        }

        setContent {
            TimeLogApp(
                onEnableTracking = { enableTracking() },
                onStopTracking = { stopTracking() },
                onUsageAccess = {
                    startActivity(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    )
                },
                onNotificationAccess = {
                    startActivity(
                        Intent(
                            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
                        )
                    )
                },
                onExportBackup = {
                    exportBackup.launch("timelog-backup.json")
                },
                onImportBackup = {
                    importBackup.launch(
                        arrayOf("application/json", "text/*")
                    )
                }
            )
        }
    }

    private fun enableTracking() {
        val service = Intent(this, TrackingService::class.java)
        ContextCompat.startForegroundService(this, service)
    }

    private fun stopTracking() {
        val service = Intent(this, TrackingService::class.java).apply {
            action = TrackingService.ACTION_STOP
        }
        startService(service)
    }
}

@Composable
private fun TimeLogApp(
    onEnableTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onUsageAccess: () -> Unit,
    onNotificationAccess: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val context = LocalContext.current

    var page by remember {
        mutableStateOf(Page.HOME)
    }

    var themeMode by remember {
        mutableStateOf(
            runCatching {
                ThemeMode.valueOf(
                    context.getSharedPreferences(
                        "timelog_settings",
                        0
                    ).getString("theme", "SYSTEM") ?: "SYSTEM"
                )
            }.getOrDefault(ThemeMode.SYSTEM)
        )
    }

    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF8BE0B4),
            secondary = Color(0xFFB6CCBE),
            background = Color.Black,
            surface = Color(0xFF101010),
            surfaceVariant = Color(0xFF202020)
        )
    } else {
        lightColorScheme(
            primary = Accent,
            secondary = Color(0xFF52665B),
            background = Color(0xFFF5F7F6),
            surface = Color.White,
            surfaceVariant = Color(0xFFE8EFEB)
        )
    }

    MaterialTheme(colorScheme = scheme) {

        var events by remember {
            mutableStateOf<List<ActivityEvent>>(emptyList())
        }

        LaunchedEffect(Unit) {
            val since =
                System.currentTimeMillis() - 24 * 60 * 60 * 1000L

            TimeLogDatabase.get(context)
                .eventDao()
                .observeSinceWithAnchor(since)
                .collectLatest {
                    events = it
                }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar {
                    Page.entries.forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = {
                                Icon(
                                    item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(item.label)
                            }
                        )
                    }
                }
            }
        ) { padding ->

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (page) {

                    Page.HOME -> HomeScreen(
                        events = events,
                        onEnableTracking = onEnableTracking,
                        onStopTracking = onStopTracking,
                        onUsageAccess = onUsageAccess
                    )

                    Page.TIMELINE -> TimelineScreen(events)

                    Page.REPORTS -> ReportsScreen(events)

                    Page.SETTINGS -> SettingsScreen(
                        themeMode = themeMode,
                        onThemeChange = {
                            themeMode = it

                            context.getSharedPreferences(
                                "timelog_settings",
                                0
                            ).edit()
                                .putString("theme", it.name)
                                .apply()
                        },
                        onUsageAccess = onUsageAccess,
                        onNotificationAccess = onNotificationAccess,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenTitle(
    title: String,
    subtitle: String
) {
    Column(
        Modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = 20.dp,
            bottom = 8.dp
        )
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HomeScreen(
    events: List<ActivityEvent>,
    onEnableTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onUsageAccess: () -> Unit
) {
    val summary = remember(events) {
        ActivityAnalytics.summarize(events)
    }

    val visibleEvents = remember(events) {
        events.filter {
            it.timestamp >=
                System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        item {
            ScreenTitle(
                "TIMELOG",
                "SMART ACTIVITY MONITOR"
            )
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    Modifier.padding(18.dp)
                ) {

                    Text(
                        "LOCAL MONITORING",
                        style = MaterialTheme.typography.labelMedium
                    )

                    Text(
                        "Your activity, understood better",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        "Enable tracking and grant Usage Access for keyguard history.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = onEnableTracking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start monitoring")
                    }

                    OutlinedButton(
                        onClick = onStopTracking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Stop, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop monitoring")
                    }

                    OutlinedButton(
                        onClick = onUsageAccess,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Usage Access")
                    }
                }
            }
        }

        item {
            SleepWakeCard(events)
        }

        item {
            SectionHeading("Last 24 hours")
        }

        item {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryCard(
                    "Confirmed locked",
                    ActivityAnalytics.formatDuration(
                        summary.confirmedLockedMillis
                    ),
                    Modifier.weight(1f)
                )

                SummaryCard(
                    "Unlock events",
                    visibleEvents.count {
                        it.eventType == "USER_PRESENT" ||
                            it.eventType == "KEYGUARD_HIDDEN"
                    }.toString(),
                    Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryCard(
                    "Recorded events",
                    visibleEvents.size.toString(),
                    Modifier.weight(1f)
                )

                SummaryCard(
                    "Last known state",
                    summary.lastKnownState,
                    Modifier.weight(1f)
                )
            }
        }

        item {
            SectionHeading("Recent events")
        }

        if (visibleEvents.isEmpty()) {
            item {
                EmptyState(
                    "No events recorded",
                    "Start monitoring to build your phone activity history."
                )
            }
        } else {
            items(visibleEvents.take(12)) {
                EventRow(it, events)
            }
        }
    }
}

@Composable
private fun SleepWakeCard(
    events: List<ActivityEvent>,
    compact: Boolean = true
) {
    val sleep = remember(events) {
        SleepWakeAnalytics.summarize(events)
    }

    fun timeLabel(value: Long?): String {
        return value?.let {
            SimpleDateFormat(
                "hh:mm a",
                Locale.getDefault()
            ).format(Date(it))
        } ?: "Not recorded"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.NightsStay,
                    null,
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(Modifier.width(8.dp))

                Column(
                    Modifier.weight(1f)
                ) {
                    Text(
                        "Sleep & wake-up",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Overnight phone activity estimate",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (sleep.inactiveMillis != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            ActivityAnalytics.formatDuration(
                                sleep.inactiveMillis
                            ),
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 7.dp
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Column(
                    Modifier.weight(1f)
                ) {
                    Text(
                        "Last night unlock / use",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        timeLabel(sleep.lastNightUse),
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        if (sleep.lastNightHasAppEvidence) {
                            "Unlock + app evidence"
                        } else {
                            "Unlock observed"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    Modifier.weight(1f)
                ) {
                    Text(
                        "First morning unlock / use",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        timeLabel(sleep.firstMorningUse),
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        if (sleep.morningHasAppEvidence) {
                            "Unlock + app evidence"
                        } else {
                            "Unlock observed"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!compact || sleep.nightUnlockCount > 0) {
                HorizontalDivider()

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Night unlocks (12 AM–4 AM)",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        sleep.nightUnlockCount.toString(),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            Text(
                sleep.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        modifier = Modifier.padding(
            start = 20.dp,
            top = 8.dp
        ),
        style = MaterialTheme.typography.titleLarge
    )
}

@Composable
private fun SummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            Modifier.padding(16.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(4.dp))

            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimelineScreen(events: List<ActivityEvent>) {
    val visibleEvents = remember(events) {
        events.filter {
            it.timestamp >=
                System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {

        item {
            ScreenTitle(
                "Timeline",
                "PHONE LOCK AND SYSTEM EVENTS"
            )
        }

        if (visibleEvents.isEmpty()) {
            item {
                EmptyState(
                    "No timeline yet",
                    "Events will appear after monitoring starts."
                )
            }
        }

        items(visibleEvents) {
            EventRow(it, events)
        }
    }
}

@Composable
private fun EventRow(
    event: ActivityEvent,
    nearby: List<ActivityEvent>
) {
    val time = remember(event.timestamp) {
        SimpleDateFormat(
            "dd MMM, hh:mm:ss a",
            Locale.getDefault()
        ).format(Date(event.timestamp))
    }

    val classification = remember(event, nearby) {
        HumanClassifier.classify(event, nearby)
    }

    val icon = when {
        event.eventType.contains("KEYGUARD") ||
            event.eventType == "SCREEN_OFF" ->
            Icons.Outlined.Lock

        event.eventType.contains("CALL") ->
            Icons.Outlined.Call

        event.eventType.contains("NOTIFICATION") ->
            Icons.Outlined.Notifications

        event.eventType.contains("MOTION") ->
            Icons.Outlined.Vibration

        event.eventType.contains("SCREEN") ->
            Icons.Outlined.PhoneAndroid

        else ->
            Icons.Outlined.Fingerprint
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.width(12.dp))

            Column(
                Modifier.weight(1f)
            ) {
                Text(
                    event.eventType.replace('_', ' '),
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    "$time • ${event.source}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (event.note.isNotBlank()) {
                    Text(
                        event.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    classification.classification.name.replace('_', ' ') +
                        " · ${classification.confidence}% evidence",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                "${event.confidence}%",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun ReportsScreen(events: List<ActivityEvent>) {
    val summary = remember(events) {
        ActivityAnalytics.summarize(events)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {

        item {
            ScreenTitle(
                "Reports",
                "24-HOUR ACTIVITY SUMMARY"
            )
        }

        item {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    Modifier.padding(18.dp)
                ) {
                    Text(
                        "Confirmed keyguard-locked time",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        ActivityAnalytics.formatDuration(
                            summary.confirmedLockedMillis
                        ),
                        style = MaterialTheme.typography.headlineLarge
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        "Only intervals bounded by observed keyguard events are counted. Missing history is not guessed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeading("Sleep & wake-up")
        }

        item {
            SleepWakeCard(
                events,
                compact = false
            )
        }

        item {
            SectionHeading("Event counts")
        }

        item {
            SummaryCard(
                "Screen ON events",
                events.count {
                    it.eventType == "SCREEN_ON" ||
                        it.eventType == "SCREEN_INTERACTIVE"
                }.toString(),
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }

        item {
            SummaryCard(
                "Screen OFF events",
                events.count {
                    it.eventType == "SCREEN_OFF" ||
                        it.eventType == "SCREEN_NON_INTERACTIVE"
                }.toString(),
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }

        item {
            SummaryCard(
                "System notifications",
                events.count {
                    it.eventType == "NOTIFICATION_POSTED"
                }.toString(),
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }

        item {
            SummaryCard(
                "Call state events",
                events.count {
                    it.eventType.startsWith("CALL_")
                }.toString(),
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onUsageAccess: () -> Unit,
    onNotificationAccess: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {

        item {
            ScreenTitle(
                "Settings",
                "PRIVACY AND PERSONALIZATION"
            )
        }

        item {
            SectionHeading("Appearance")
        }

        item {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    Modifier.padding(16.dp)
                ) {
                    Text(
                        "Theme",
                        style = MaterialTheme.typography.titleMedium
                    )

                    ThemeMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    onThemeChange(mode)
                                }
                            )

                            Text(
                                when (mode) {
                                    ThemeMode.SYSTEM -> "Follow System"
                                    ThemeMode.LIGHT -> "Light · Frost White"
                                    ThemeMode.DARK -> "Dark · Pure Black"
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeading("Permissions")
        }

        item {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    Modifier.padding(16.dp)
                ) {
                    Text(
                        "Usage Access",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Needed for Android keyguard and app activity events.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    OutlinedButton(
                        onClick = onUsageAccess,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Usage Access settings")
                    }

                    HorizontalDivider(
                        Modifier.padding(vertical = 8.dp)
                    )

                    Text(
                        "Notification Access (optional)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Stores only the posting app's package name. Notification text is never read or saved.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    OutlinedButton(
                        onClick = onNotificationAccess,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Notification Access settings")
                    }
                }
            }
        }

        item {
            SectionHeading("Backup & Restore")
        }

        item {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    Modifier.padding(16.dp)
                ) {
                    Text(
                        "Local backup",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Export or restore your event history as a TIMELOG JSON file.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.FileDownload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export backup")
                    }

                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.FileUpload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restore backup")
                    }
                }
            }
        }

        item {
            SectionHeading("Privacy")
        }

        item {
            Text(
                "All events are stored in the app's private Room database. TIMELOG does not upload activity, read SMS content, or store phone numbers.",
                Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        item {
            SectionHeading("About")
        }

        item {
            ListItem(
                headlineContent = {
                    Text("TIMELOG by SAROTECH")
                },
                supportingContent = {
                    Text("Version 1.0.0 · Android 10+")
                },
                leadingContent = {
                    Icon(Icons.Outlined.Info, null)
                }
            )
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    detail: String
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Icon(
            Icons.Outlined.HourglassEmpty,
            null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(10.dp))

        Text(
            title,
            style = MaterialTheme.typography.titleMedium
        )

        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
