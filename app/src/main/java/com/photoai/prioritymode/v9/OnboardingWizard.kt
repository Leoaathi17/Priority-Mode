package com.photoai.prioritymode.v9

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.photoai.prioritymode.AppEntry

data class PermCheckItem(
    val key: String,
    val title: String,
    val reason: String,
    val icon: ImageVector,
    val required: Boolean,
    val granted: Boolean,
    val action: () -> Unit
)

@Composable
fun OnboardingWizard(
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    apps: List<AppEntry>,
    appsLoaded: Boolean,
    initialEssentials: Set<String>,
    onSaveEssentials: (Set<String>) -> Unit,
    onRequestHomeRole: () -> Unit,
    isHomeRoleHeld: () -> Boolean,
    hasUsageAccess: () -> Boolean,
    onFinish: () -> Unit
) {
    val c = LocalPmColors.current
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var selectedDock by remember(initialEssentials) { mutableStateOf(initialEssentials.take(5).toMutableSet()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick++
    }

    val perms = remember(refreshTick) {
        val notifOk = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val exactOk = Build.VERSION.SDK_INT < 31 ||
            (context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = Build.VERSION.SDK_INT < 23 || pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        val usageOk = hasUsageAccess()
        val overlayOk = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)
        val homeOk = isHomeRoleHeld()

        listOf(
            PermCheckItem(
                key = "notif",
                title = "Notifications",
                reason = "Task reminders, bill alerts & live Focus timer notification.",
                icon = Icons.Rounded.Notifications,
                required = true,
                granted = notifOk,
                action = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        safeStart(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                }
            ),
            PermCheckItem(
                key = "alarms",
                title = "Exact Alarms & Reminders",
                reason = "Ensures scheduled tasks and recurring bills fire on the dot.",
                icon = Icons.Rounded.Alarm,
                required = true,
                granted = exactOk,
                action = {
                    if (Build.VERSION.SDK_INT >= 31) {
                        safeStart(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                }
            ),
            PermCheckItem(
                key = "battery",
                title = "Unrestricted Battery",
                reason = "Keeps Focus timers & alarms reliable on POCO / Xiaomi / HyperOS.",
                icon = Icons.Rounded.BatteryChargingFull,
                required = true,
                granted = batteryOk,
                action = {
                    val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                    if (!safeStart(context, req)) {
                        safeStart(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            ),
            PermCheckItem(
                key = "usage",
                title = "Usage Access (Optional)",
                reason = "Detects distracting app switches during Focus & tracks screen time.",
                icon = Icons.Rounded.Visibility,
                required = false,
                granted = usageOk,
                action = { safeStart(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            ),
            PermCheckItem(
                key = "overlay",
                title = "Floating Bubble (Optional)",
                reason = "Allows the optional quick-task pill over other apps.",
                icon = Icons.Rounded.Layers,
                required = false,
                granted = overlayOk,
                action = {
                    safeStart(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                }
            ),
            PermCheckItem(
                key = "home",
                title = "Default Home Launcher (Optional)",
                reason = "Replaces your distracting home screen with Priority Mode.",
                icon = Icons.Rounded.Home,
                required = false,
                granted = homeOk,
                action = { onRequestHomeRole() }
            )
        )
    }

    val (grantedReq, totalReq) = OnboardingLogic.requiredCount(
        perms.map { OnboardingLogic.PermissionStatus(it.key, it.required, it.granted) }
    )
    val isXiaomi = remember {
        val m = Build.MANUFACTURER.orEmpty()
        m.equals("Xiaomi", true) || m.equals("POCO", true) || m.equals("Redmi", true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Progress header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "SETUP · STEP ${step + 1} OF 3",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                color = c.muted
            )
            if (step < 2) {
                Text(
                    "Skip setup",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.muted,
                    modifier = Modifier.clickable { onFinish() }.padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (step + 1) / 3f },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = c.accent,
            trackColor = c.border
        )
        Spacer(Modifier.height(18.dp))

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            label = "onboardingStep"
        ) { currentStep ->
            when (currentStep) {
                0 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        item {
                            Text(
                                "Make it yours.",
                                fontSize = 30.sp,
                                fontFamily = if (appearance.headerStyle == HeaderStyle.SERIF) FontFamily.Serif else FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                color = c.text
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Choose a starting theme. You can customize colors, dials, cards, and layout anytime in Appearance Studio.",
                                fontSize = 14.sp,
                                color = c.muted,
                                lineHeight = 20.sp
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        items(AppearanceCatalog.presets.chunked(2)) { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { preset ->
                                    val active = appearance.presetId == preset.id
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color(preset.bg),
                                        border = BorderStroke(
                                            if (active) 2.5.dp else 1.dp,
                                            if (active) c.accent else Color(preset.border)
                                        ),
                                        onClick = { onAppearanceChange(appearance.withPreset(preset)) }
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        Modifier
                                                            .size(16.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(preset.surface))
                                                            .border(1.dp, Color(preset.border), CircleShape)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                    Box(
                                                        Modifier
                                                            .size(12.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(preset.defaultAccent))
                                                    )
                                                }
                                                if (active) {
                                                    Icon(
                                                        Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = Color(preset.defaultAccent),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(14.dp))
                                            Text(
                                                preset.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(preset.text)
                                            )
                                            Text(
                                                preset.tag,
                                                fontSize = 11.sp,
                                                color = Color(preset.muted)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        item {
                            Text(
                                "Set up permissions",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.text
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "$grantedReq of $totalReq essential permissions ready. Privacy-first: zero SMS, Contacts, or Accessibility access is ever requested.",
                                fontSize = 13.sp,
                                color = c.muted,
                                lineHeight = 19.sp
                            )
                            if (isXiaomi) {
                                Spacer(Modifier.height(8.dp))
                                PmCard(softTint = true, padding = PaddingValues(12.dp)) {
                                    Text(
                                        "POCO / Xiaomi / HyperOS tip",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.text
                                    )
                                    Text(
                                        "For rock-solid reminders, also enable Autostart & \"No restrictions\" in App Info after finishing setup.",
                                        fontSize = 11.sp,
                                        color = c.muted
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        items(perms) { item ->
                            PmCard(
                                padding = PaddingValues(14.dp),
                                onClick = { if (!item.granted) item.action() }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(if (item.granted) c.accent.copy(alpha = 0.16f) else c.surfaceSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (item.granted) Icons.Rounded.CheckCircle else item.icon,
                                            contentDescription = null,
                                            tint = if (item.granted) c.accent else c.text,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.text
                                        )
                                        Text(
                                            item.reason,
                                            fontSize = 12.sp,
                                            color = c.muted,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (item.granted) c.accent.copy(alpha = 0.16f) else c.accent,
                                        onClick = { if (!item.granted) item.action() }
                                    ) {
                                        Text(
                                            text = if (item.granted) "DONE" else "ALLOW",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (item.granted) c.accent else c.onAccent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            "Pick essential apps",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.text
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Select up to 5 everyday apps for your Home dock (${selectedDock.size}/5 selected). You can change these anytime.",
                            fontSize = 13.sp,
                            color = c.muted
                        )
                        Spacer(Modifier.height(12.dp))
                        if (!appsLoaded) {
                            Text("Loading installed apps…", fontSize = 14.sp, color = c.muted)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(apps.take(80), key = { it.pkg }) { app ->
                                    val checked = app.pkg in selectedDock
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (checked) c.surfaceSoft else c.surface,
                                        border = BorderStroke(1.dp, if (checked) c.accent else c.border),
                                        onClick = {
                                            val next = selectedDock.toMutableSet()
                                            if (checked) next.remove(app.pkg)
                                            else if (next.size < 5) next.add(app.pkg)
                                            selectedDock = next
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = null,
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = c.accent,
                                                    checkmarkColor = c.onAccent
                                                )
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                app.label,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = c.text
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("Back", color = c.text, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onSaveEssentials(selectedDock)
                        onFinish()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text(
                    when (step) {
                        0 -> "Next: Permissions"
                        1 -> if (OnboardingLogic.allRequiredGranted(perms.map { OnboardingLogic.PermissionStatus(it.key, it.required, it.granted) })) "Next: Essential Apps" else "Continue"
                        else -> "Enter Priority Mode"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun safeStart(context: Context, intent: Intent): Boolean = try {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    true
} catch (_: Exception) {
    false
}
