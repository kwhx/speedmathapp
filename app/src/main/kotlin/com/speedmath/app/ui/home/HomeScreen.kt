package com.speedmath.app.ui.home

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.alarm.DeviceCompatibilityHelper
import com.speedmath.app.data.db.SessionEntity
import com.speedmath.app.data.repository.AppSettings
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.session.StreakSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    repository: SpeedMathRepository,
    onStartDaily: (isMinimumDay: Boolean) -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGridDrill: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val context = LocalContext.current
    val settings by repository.observeSettings().collectAsState(initial = AppSettings())
    val streak by repository.observeStreakSummary().collectAsState(
        initial = StreakSummary(0, 0, false, null, 0, 0)
    )
    val activeSession by repository.observeActiveTodaySession().collectAsState(initial = null)
    val moduleStates by repository.observeModuleStates().collectAsState(initial = emptyMap())
    val readiness = remember(context) { DeviceCompatibilityHelper.inspectReadiness(context) }

    val todayLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMM"))
    }
    val fullQuestionCount = remember(settings.routineConfig) {
        ModuleRegistry.modules.sumOf {
            settings.routineConfig.countFor(it.id, isMinimumDay = false, fallback = it.defaultDailyCount)
        }
    }
    val minQuestionCount = remember(settings.routineConfig) {
        ModuleRegistry.modules.sumOf {
            settings.routineConfig.countFor(it.id, isMinimumDay = true, fallback = it.defaultDailyCount)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header row: product name + date + Stats / Settings icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SpeedMath",
                    style = TextStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        color = colors.text
                    )
                )
                Text(
                    text = todayLabel,
                    style = TextStyle(fontSize = 14.sp, color = colors.muted)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onOpenStats) {
                    Icon(
                        imageVector = Icons.Outlined.BarChart,
                        contentDescription = "Stats",
                        tint = colors.text
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = colors.text
                    )
                }
            }
        }

        // Divided hairline KPI strip (per app-screens.md: one container split by 1px dividers)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KpiCell(
                    label = "Today",
                    value = when {
                        streak.todayCompleted && streak.todayMode == SessionMode.MINIMUM -> "Minimum"
                        streak.todayCompleted -> "Done"
                        activeSession != null -> "Paused"
                        else -> "Pending"
                    },
                    accentPositive = streak.todayCompleted,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(modifier = Modifier.height(36.dp), thickness = 1.dp, color = colors.rule)
                KpiCell(
                    label = "Streak",
                    value = "${streak.currentStreak}d",
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(modifier = Modifier.height(36.dp), thickness = 1.dp, color = colors.rule)
                KpiCell(
                    label = "Best",
                    value = "${streak.longestStreak}d",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Primary action block
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val active = activeSession
                val headline = when {
                    active != null -> {
                        val modName = ModuleRegistry.modules.getOrNull(active.currentModuleIndex)?.displayName ?: "Routine"
                        "Resume at $modName"
                    }
                    streak.todayCompleted -> "Daily routine complete"
                    else -> "Daily CAT routine"
                }
                val subline = when {
                    active != null -> "Question ${active.currentQuestionInModule + 1} · picks up where you stopped"
                    streak.todayCompleted -> "Alarm won't ring again today. You can still run an extra session."
                    else -> "8 modules in order · $fullQuestionCount questions (~12–15 min)"
                }

                Text(
                    text = headline,
                    style = TextStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text
                    )
                )
                Text(
                    text = subline,
                    style = TextStyle(fontSize = 14.sp, color = colors.muted)
                )

                Button(
                    onClick = { onStartDaily(false) },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryFill,
                        contentColor = colors.primaryInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = when {
                            active != null -> "Resume Routine"
                            streak.todayCompleted -> "Practice Again"
                            else -> "Start Daily Routine"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (active == null && !streak.todayCompleted) {
                    OutlinedButton(
                        onClick = { onStartDaily(true) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            text = "Minimum Day · $minQuestionCount questions (keeps streak)",
                            fontSize = 13.sp,
                            color = colors.muted
                        )
                    }
                }
            }
        }

        // Alarm & readiness notice if not fully ready or disabled
        if (!readiness.allCoreReady || !settings.alarmEnabled) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (!readiness.allCoreReady && settings.alarmEnabled) colors.warningBg else colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (!readiness.allCoreReady && settings.alarmEnabled) colors.warningBorder else colors.border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!settings.onboardingCompleted) onOpenOnboarding() else onOpenSettings()
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (!readiness.allCoreReady && settings.alarmEnabled) colors.warningInk else colors.muted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = when {
                                    !settings.alarmEnabled -> "Daily alarm is off"
                                    !readiness.allCoreReady -> "Check alarm & battery permissions"
                                    else -> "Alarm ready"
                                },
                                style = TextStyle(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (!readiness.allCoreReady && settings.alarmEnabled) colors.warningInk else colors.text
                                )
                            )
                            Text(
                                text = if (!settings.alarmEnabled) {
                                    "Set wake-up time and days to keep daily consistency"
                                } else {
                                    "Tap to complete device setup for reliable lock-screen alarms"
                                },
                                style = TextStyle(fontSize = 12.sp, color = colors.muted)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            val timeStr = String.format(Locale.US, "%02d:%02d", settings.alarmHour, settings.alarmMinute)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSettings() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alarm set for $timeStr",
                        style = TextStyle(fontSize = 14.sp, color = colors.text, fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Edit",
                        style = TextStyle(fontSize = 13.sp, color = colors.dataAccent, fontWeight = FontWeight.Medium)
                    )
                }
            }
        }

        // Optional Extra Drill
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenGridDrill() }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridOn,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "10×10 Addition Drill",
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.text)
                        )
                        Text(
                            text = "Optional · 100 rapid 2-digit sums + row & column totals",
                            style = TextStyle(fontSize = 12.sp, color = colors.muted)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Current levels table (clean rules and alignment, zero tiles/icons)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Module",
                        style = TextStyle(fontSize = 12.sp, color = colors.faint)
                    )
                    Text(
                        text = "Current level",
                        style = TextStyle(fontSize = 12.sp, color = colors.faint)
                    )
                }
                ModuleRegistry.modules.forEachIndexed { idx, mod ->
                    val lvl = moduleStates[mod.id]?.currentLevel ?: 0
                    val spec = mod.levelSpec(lvl)
                    HorizontalDivider(color = colors.rule, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = mod.displayName,
                            style = TextStyle(fontSize = 14.sp, color = colors.text)
                        )
                        Text(
                            text = spec.label,
                            style = TextStyle(
                                fontSize = 13.sp,
                                color = colors.muted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun KpiCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentPositive: Boolean = false
) {
    val colors = LocalSpeedMathColors.current
    Column(
        modifier = modifier.padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = TextStyle(fontSize = 12.sp, color = colors.faint)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = TextStyle(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = if (accentPositive) colors.positive else colors.text
            )
        )
    }
}

