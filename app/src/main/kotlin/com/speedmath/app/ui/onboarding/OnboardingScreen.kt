package com.speedmath.app.ui.onboarding

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.speedmath.app.alarm.AlarmScheduler
import com.speedmath.app.alarm.DeviceCompatibilityHelper
import com.speedmath.app.data.repository.AppSettings
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.util.Locale

@Composable
fun OnboardingScreen(
    repository: SpeedMathRepository,
    alarmScheduler: AlarmScheduler,
    onStartPlacement: () -> Unit,
    onSkipToHome: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.observeSettings().collectAsState(initial = AppSettings())

    var refreshTick by remember { mutableIntStateOf(0) }
    val readiness = remember(context, refreshTick) { DeviceCompatibilityHelper.inspectReadiness(context) }
    var testAlarmMessage by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Daily CAT SpeedMath",
                style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
            )
            Text(
                text = "Offline wake-up alarm and 15-minute mental-maths routine.",
                style = TextStyle(fontSize = 14.sp, color = colors.muted)
            )
        }

        // Alarm setup card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Daily Alarm", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                        Text("Wakes over lock screen, survives reboot", fontSize = 12.sp, color = colors.muted)
                    }
                    Switch(
                        checked = settings.alarmEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                repository.updateSettings { it.copy(alarmEnabled = enabled) }
                                alarmScheduler.rescheduleDailyAlarm()
                            }
                        }
                    )
                }

                val timeStr = String.format(Locale.US, "%02d:%02d", settings.alarmHour, settings.alarmMinute)
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                scope.launch {
                                    repository.updateSettings {
                                        it.copy(alarmEnabled = true, alarmHour = hour, alarmMinute = minute)
                                    }
                                    alarmScheduler.rescheduleDailyAlarm()
                                }
                            },
                            settings.alarmHour,
                            settings.alarmMinute,
                            false
                        ).show()
                    },
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, colors.controlBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Alarm time: $timeStr",
                        style = TextStyle(color = colors.text, fontFeatureSettings = "tnum")
                    )
                }

                DayOfWeekSelector(
                    daysMask = settings.alarmDaysMask,
                    onToggle = { day ->
                        scope.launch {
                            repository.updateSettings {
                                it.copy(alarmDaysMask = AlarmScheduler.toggleDay(it.alarmDaysMask, day))
                            }
                            alarmScheduler.rescheduleDailyAlarm()
                        }
                    }
                )
            }
        }

        // Permissions & OEM guard
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = "Reliability permissions (${readiness.manufacturer} API ${readiness.sdkInt})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                PermissionRow(
                    title = "Notifications",
                    granted = readiness.notificationsGranted,
                    onFix = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
                HorizontalDivider(color = colors.rule)
                PermissionRow(
                    title = "Exact alarms",
                    granted = readiness.exactAlarmAllowed,
                    onFix = { runCatching { context.startActivity(DeviceCompatibilityHelper.buildExactAlarmSettingsIntent(context)) } }
                )
                HorizontalDivider(color = colors.rule)
                PermissionRow(
                    title = "Full-screen alarm over lock",
                    granted = readiness.fullScreenIntentAllowed,
                    onFix = { runCatching { context.startActivity(DeviceCompatibilityHelper.buildFullScreenIntentSettings(context)) } }
                )
                HorizontalDivider(color = colors.rule)
                PermissionRow(
                    title = "Ignore battery optimization",
                    granted = readiness.batteryOptimizationIgnored,
                    onFix = {
                        runCatching { context.startActivity(DeviceCompatibilityHelper.buildBatteryOptimizationIntent(context)) }
                            .onFailure { context.startActivity(DeviceCompatibilityHelper.buildAppBatterySettingsIntent(context)) }
                    }
                )
                HorizontalDivider(color = colors.rule)
                PermissionRow(
                    title = "Max alarm volume / DND override",
                    granted = readiness.dndOverrideGranted,
                    onFix = {
                        runCatching { context.startActivity(DeviceCompatibilityHelper.buildDndPolicySettingsIntent()) }
                    }
                )

                if (readiness.isAggressiveOem) {
                    HorizontalDivider(color = colors.rule)
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = readiness.oemGuidanceTitle ?: "OEM Auto-start",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.warningInk
                        )
                        readiness.oemGuidanceSteps.forEach { step ->
                            Text("• $step", fontSize = 12.sp, color = colors.muted)
                        }
                        DeviceCompatibilityHelper.findAutoStartIntent(context)?.let { intent ->
                            OutlinedButton(
                                onClick = { runCatching { context.startActivity(intent) } },
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, colors.controlBorder)
                            ) {
                                Text("Open Auto-start Manager", fontSize = 13.sp, color = colors.text)
                            }
                        }
                    }
                }
            }
        }

        // Test alarm button
        OutlinedButton(
            onClick = {
                alarmScheduler.scheduleTestAlarmInOneMinute()
                testAlarmMessage = "Test alarm scheduled for 1 minute from now — lock your phone to verify."
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, colors.controlBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Test alarm in 1 minute", color = colors.text, fontSize = 14.sp)
        }
        testAlarmMessage?.let { msg ->
            Text(msg, fontSize = 12.sp, color = colors.dataAccent)
        }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = {
                scope.launch {
                    repository.updateSettings { it.copy(onboardingCompleted = true) }
                    onStartPlacement()
                }
            },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryFill,
                contentColor = colors.primaryInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text("Run Quick Placement Test", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        TextButton(
            onClick = {
                scope.launch {
                    repository.markPlacementSkipped()
                    onSkipToHome()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Skip placement (start all modules at Level 0)", color = colors.muted, fontSize = 14.sp)
        }
    }
}

@Composable
fun DayOfWeekSelector(
    daysMask: Int,
    onToggle: (DayOfWeek) -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val labels = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DayOfWeek.entries.forEachIndexed { idx, day ->
            val selected = AlarmScheduler.isDayEnabled(daysMask, day)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (selected) colors.primaryFill else colors.ground,
                border = BorderStroke(1.dp, if (selected) colors.primaryFill else colors.border),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clickable { onToggle(day) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = labels[idx],
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) colors.primaryInk else colors.muted
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onFix: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            color = colors.text,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Surface(shape = RoundedCornerShape(4.dp), color = colors.positiveBg) {
                Text(
                    text = "Ready",
                    fontSize = 12.sp,
                    color = colors.positiveInk,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        } else {
            OutlinedButton(
                onClick = onFix,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, colors.controlBorder)
            ) {
                Text("Allow", fontSize = 12.sp, color = colors.text, maxLines = 1, softWrap = false)
            }
        }
    }
}

