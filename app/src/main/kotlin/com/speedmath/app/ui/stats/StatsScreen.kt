package com.speedmath.app.ui.stats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.app.ui.theme.LocalSpeedMathMotion
import com.speedmath.domain.adaptive.AdaptiveDifficultyEngine
import com.speedmath.domain.model.ModuleIds
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.session.StreakSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class DailyPoint(
    val date: LocalDate,
    val accuracyPct: Double,
    val avgSec: Double,
    val medianSec: Double
)

private data class WeakFactItem(
    val label: String,
    val accuracyPct: Int,
    val medianSec: Double,
    val attempts: Int
)

@Composable
fun StatsScreen(
    repository: SpeedMathRepository,
    onBack: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val streak by repository.observeStreakSummary().collectAsState(
        initial = StreakSummary(0, 0, false, null, 0, 0)
    )
    val completedSessions by repository.observeCompletedSessions().collectAsState(initial = emptyList())
    val allAttempts by repository.observeAllValidAttempts().collectAsState(initial = emptyList())
    val dailyMetrics by repository.observeDailyModuleMetrics().collectAsState(initial = emptyList())
    val moduleStates by repository.observeModuleStates().collectAsState(initial = emptyMap())
    val levelHistory by repository.observeLevelHistory().collectAsState(initial = emptyList())

    // 0 = Avg (s), 1 = Accuracy (%), 2 = Median (s)
    var trendMetric by remember { mutableIntStateOf(0) }
    var selectedModuleId by remember { mutableStateOf<String?>(null) }

    val dayModeMap = remember(completedSessions) {
        val map = mutableMapOf<LocalDate, SessionMode>()
        completedSessions.forEach { s ->
            runCatching { LocalDate.parse(s.localDate) }.getOrNull()?.let { d ->
                val cur = map[d]
                if (cur == null || s.mode == SessionMode.FULL) map[d] = s.mode
            }
        }
        map
    }

    val trendPoints = remember(dailyMetrics, selectedModuleId) {
        val filtered = if (selectedModuleId == null) {
            dailyMetrics
        } else {
            dailyMetrics.filter { it.moduleId == selectedModuleId }
        }
        filtered.groupBy { it.localDate }
            .entries
            .mapNotNull { (dateStr, list) ->
                val d = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
                val totalAttempts = list.sumOf { it.attemptCount }
                if (totalAttempts <= 0) return@mapNotNull null
                val totalCorrect = list.sumOf { it.correctCount }
                val totalTime = list.sumOf { it.totalTimeMs }
                val acc = (totalCorrect * 100.0) / totalAttempts
                val avgSec = (totalTime.toDouble() / totalAttempts) / 1000.0
                val medSec = AdaptiveDifficultyEngine.medianLong(list.map { it.medianTimeMs }) / 1000.0
                DailyPoint(d, acc, avgSec, medSec)
            }
            .sortedBy { it.date }
            .takeLast(14)
    }

    val todayStr = remember { LocalDate.now().toString() }
    val todayMetricsByModule = remember(dailyMetrics, todayStr) {
        dailyMetrics.filter { it.localDate == todayStr }.associateBy { it.moduleId }
    }
    val dailyMetricsByModule = remember(dailyMetrics) {
        dailyMetrics.groupBy { it.moduleId }
    }

    val weakFacts = remember(allAttempts) {
        allAttempts
            .filter { it.moduleId == ModuleIds.SQUARES_RECALL || it.moduleId == ModuleIds.CUBES_RECALL }
            .groupBy { it.moduleId to it.questionDisplay }
            .map { (key, list) ->
                val acc = (list.count { it.isCorrect } * 100) / list.size
                val med = AdaptiveDifficultyEngine.medianLong(list.map { it.timeTakenMs }) / 1000.0
                val modShort = ModuleRegistry.find(key.first)?.shortName ?: key.first
                WeakFactItem("$modShort · ${key.second}", acc, med, list.size)
            }
            .sortedWith(compareBy<WeakFactItem> { it.accuracyPct }.thenByDescending { it.medianSec })
            .take(8)
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMM") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.text)
            }
            Text(
                text = "Stats",
                style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
            )
        }

        // Streak & days KPI strip
        Surface(
            shape = RoundedCornerShape(14.dp),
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
                StatCell("Streak", "${streak.currentStreak}d", Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(34.dp), color = colors.rule)
                StatCell("Best", "${streak.longestStreak}d", Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(34.dp), color = colors.rule)
                StatCell("Full", "${streak.totalFullDays}", Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(34.dp), color = colors.rule)
                StatCell("Minimum", "${streak.totalMinimumDays}", Modifier.weight(1f))
            }
        }

        // 35-day Completion Calendar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Last 35 days", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LegendSwatch(color = colors.dataAccent, outlineOnly = false, label = "Full")
                        LegendSwatch(color = colors.dataAccent, outlineOnly = true, label = "Minimum")
                    }
                }
                val today = LocalDate.now()
                val startDay = today.minusDays(34)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (week in 0 until 5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (dow in 0 until 7) {
                                val d = startDay.plusDays((week * 7 + dow).toLong())
                                val mode = dayModeMap[d]
                                val isToday = d == today
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = when (mode) {
                                        SessionMode.FULL -> colors.dataAccent
                                        SessionMode.MINIMUM -> colors.dataAccent.copy(alpha = 0.18f)
                                        else -> colors.ground
                                    },
                                    border = BorderStroke(
                                        width = if (isToday) 1.5.dp else 1.dp,
                                        color = when {
                                            mode == SessionMode.MINIMUM -> colors.dataAccent
                                            isToday -> colors.text
                                            else -> colors.rule
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1.2f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = d.dayOfMonth.toString(),
                                            fontSize = 11.sp,
                                            color = when (mode) {
                                                SessionMode.FULL -> colors.primaryInk
                                                SessionMode.MINIMUM -> colors.text
                                                else -> colors.faint
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily Average Speed / Accuracy / Median Trend Chart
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
                Text("Daily Trend", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.raised, RoundedCornerShape(8.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    TrendTab("Average (s)", selected = trendMetric == 0, modifier = Modifier.weight(1f)) {
                        trendMetric = 0
                    }
                    TrendTab("Accuracy (%)", selected = trendMetric == 1, modifier = Modifier.weight(1f)) {
                        trendMetric = 1
                    }
                    TrendTab("Median (s)", selected = trendMetric == 2, modifier = Modifier.weight(1f)) {
                        trendMetric = 2
                    }
                }

                // Module filter row for per-module daily average trend
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModuleFilterChip("All Modules", selected = selectedModuleId == null) {
                        selectedModuleId = null
                    }
                    ModuleRegistry.modules.forEach { mod ->
                        ModuleFilterChip(mod.shortName, selected = selectedModuleId == mod.id) {
                            selectedModuleId = mod.id
                        }
                    }
                }

                if (trendPoints.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Complete questions in a session to see daily trends.",
                            fontSize = 13.sp,
                            color = colors.muted
                        )
                    }
                } else {
                    val values = trendPoints.map {
                        when (trendMetric) {
                            0 -> it.avgSec
                            1 -> it.accuracyPct
                            else -> it.medianSec
                        }
                    }
                    val minVal = 0.0
                    val maxVal = if (trendMetric == 1) 100.0
                    else (values.maxOrNull()?.coerceAtLeast(5.0)?.times(1.2) ?: 30.0)
                    val unit = if (trendMetric == 1) "%" else "s"

                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .height(140.dp)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${maxVal.toInt()}$unit", fontSize = 11.sp, color = colors.faint)
                            Text("${((maxVal + minVal) / 2).toInt()}$unit", fontSize = 11.sp, color = colors.faint)
                            Text("${minVal.toInt()}$unit", fontSize = 11.sp, color = colors.faint)
                        }
                        val lineColor = colors.dataAccent
                        val gridColor = colors.gridLine
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(140.dp)
                        ) {
                            listOf(0f, 0.5f, 1f).forEach { frac ->
                                val y = size.height * frac
                                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                            }
                            if (values.size == 1) {
                                val y = size.height * (1f - ((values[0] - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f))
                                drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(size.width / 2f, y))
                            } else {
                                val path = Path()
                                values.forEachIndexed { idx, v ->
                                    val x = size.width * (idx.toFloat() / (values.size - 1))
                                    val norm = ((v - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
                                    val y = size.height * (1f - norm)
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, color = lineColor, style = Stroke(width = 2.dp.toPx()))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(trendPoints.first().date.format(dateFormatter), fontSize = 11.sp, color = colors.faint)
                        Text(
                            text = "Latest: ${String.format(Locale.US, "%.1f", values.last())}$unit",
                            fontSize = 11.sp,
                            color = colors.dataAccent
                        )
                        Text(trendPoints.last().date.format(dateFormatter), fontSize = 11.sp, color = colors.faint)
                    }
                }
            }
        }

        // Per-module breakdown table (3 clean non-wrapping columns: Module | Today Avg | All Avg)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Module", fontSize = 12.sp, color = colors.faint, maxLines = 1, modifier = Modifier.weight(1.5f))
                    Text("Today Avg", fontSize = 12.sp, color = colors.faint, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    Text("All Avg", fontSize = 12.sp, color = colors.faint, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                }
                ModuleRegistry.modules.forEach { mod ->
                    val modDaily = dailyMetricsByModule[mod.id].orEmpty()
                    val todayMetric = todayMetricsByModule[mod.id]
                    val lvl = moduleStates[mod.id]?.currentLevel ?: 0
                    val targetSec = mod.levelSpec(lvl).targetSeconds

                    val totalCount = modDaily.sumOf { it.attemptCount }
                    val totalCorrect = modDaily.sumOf { it.correctCount }
                    val totalTimeMs = modDaily.sumOf { it.totalTimeMs }

                    val todayAvgSec = todayMetric?.let { it.avgTimeMs / 1000.0 }
                    val allAvgSec = if (totalCount > 0) (totalTimeMs.toDouble() / totalCount) / 1000.0 else null
                    val accText = if (totalCount == 0) "no attempts yet" else "${(totalCorrect * 100) / totalCount}% accuracy"
                    val todayAvgStr = todayAvgSec?.let { String.format(Locale.US, "%.1fs", it) } ?: "—"
                    val allAvgStr = allAvgSec?.let { String.format(Locale.US, "%.1fs", it) } ?: "—"

                    HorizontalDivider(color = colors.rule)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.5f)) {
                                Text(mod.displayName, fontSize = 14.sp, color = colors.text)
                                Text(
                                    "${mod.levelSpec(lvl).label} · target ${targetSec}s · $accText",
                                    fontSize = 12.sp,
                                    color = colors.muted
                                )
                            }
                            Text(todayAvgStr, fontSize = 14.sp, color = colors.dataAccent, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                            Text(allAvgStr, fontSize = 14.sp, color = colors.text, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                        }

                        val barValue = todayAvgSec ?: allAvgSec
                        if (barValue != null) {
                            val scaleMax = (targetSec * 1.5f).coerceAtLeast(barValue.toFloat() * 1.1f)
                            val targetFrac = (targetSec.toFloat() / scaleMax).coerceIn(0f, 1f)
                            val animatedFill by animateFloatAsState(
                                targetValue = (barValue.toFloat() / scaleMax).coerceIn(0f, 1f),
                                animationSpec = motion.defaultSpatial(),
                                label = "bulletFill_${mod.id}"
                            )
                            val barColor = if (barValue <= targetSec) colors.positive else colors.negative
                            val trackBg = colors.raised
                            val tickColor = colors.text
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            ) {
                                val h = size.height
                                drawRect(color = trackBg, size = size)
                                drawRect(color = barColor, size = androidx.compose.ui.geometry.Size(size.width * animatedFill, h))
                                val tickX = size.width * targetFrac
                                drawLine(tickColor, Offset(tickX, 0f), Offset(tickX, h), strokeWidth = 1.5.dp.toPx())
                            }
                        }
                    }
                }
            }
        }

        // Daily Module Average Log
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Daily Module Average Log", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                if (dailyMetrics.isEmpty()) {
                    Text("No daily module records yet.", fontSize = 13.sp, color = colors.muted)
                } else {
                    dailyMetrics.take(16).forEachIndexed { idx, m ->
                        if (idx > 0) HorizontalDivider(color = colors.rule)
                        val modName = ModuleRegistry.find(m.moduleId)?.displayName ?: m.moduleId
                        val dLabel = runCatching { LocalDate.parse(m.localDate).format(dateFormatter) }.getOrElse { m.localDate }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("$dLabel · $modName", fontSize = 13.sp, color = colors.text)
                                Text(
                                    "${m.correctCount}/${m.attemptCount} correct",
                                    fontSize = 11.sp,
                                    color = colors.faint
                                )
                            }
                            Text(
                                text = "avg ${String.format(Locale.US, "%.1fs", m.avgTimeMs / 1000.0)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.dataAccent
                            )
                        }
                    }
                }
            }
        }

        // Weakest facts (Recall modules)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Weakest Recall Facts", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                if (weakFacts.isEmpty()) {
                    Text("No recall attempts yet.", fontSize = 13.sp, color = colors.muted)
                } else {
                    weakFacts.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = colors.rule)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.label, fontSize = 14.sp, color = colors.text)
                            Text(
                                text = "${item.accuracyPct}% · ${String.format(Locale.US, "%.1fs", item.medianSec)} (${item.attempts})",
                                fontSize = 13.sp,
                                color = if (item.accuracyPct < 70) colors.negative else colors.muted
                            )
                        }
                    }
                }
            }
        }

        // Level history
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Level History", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                if (levelHistory.isEmpty()) {
                    Text("No level changes yet.", fontSize = 13.sp, color = colors.muted)
                } else {
                    levelHistory.take(20).forEachIndexed { idx, h ->
                        if (idx > 0) HorizontalDivider(color = colors.rule)
                        val dateStr = Instant.ofEpochMilli(h.timestampMs)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .format(dateFormatter)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(h.reason, fontSize = 13.sp, color = colors.text)
                            Text(dateStr, fontSize = 11.sp, color = colors.faint)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalSpeedMathColors.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, color = colors.faint)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
    }
}

@Composable
private fun LegendSwatch(color: androidx.compose.ui.graphics.Color, outlineOnly: Boolean, label: String) {
    val colors = LocalSpeedMathColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = if (outlineOnly) color.copy(alpha = 0.18f) else color,
            border = if (outlineOnly) BorderStroke(1.dp, color) else null,
            modifier = Modifier.size(12.dp)
        ) {}
        Text(label, fontSize = 11.sp, color = colors.muted)
    }
}

@Composable
private fun TrendTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.surface else colors.raised,
        animationSpec = motion.fastEffects(),
        label = "trendTabBg"
    )
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier.clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.text else colors.muted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModuleFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryFill else colors.ground,
        animationSpec = motion.fastEffects(),
        label = "chipBg"
    )
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, if (selected) colors.primaryFill else colors.border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.primaryInk else colors.muted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
