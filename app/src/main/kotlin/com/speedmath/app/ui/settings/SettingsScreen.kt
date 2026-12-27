package com.speedmath.app.ui.settings

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.speedmath.app.alarm.AlarmScheduler
import com.speedmath.app.alarm.AlarmSoundCatalog
import com.speedmath.app.alarm.AttachedAudioEffects
import com.speedmath.app.data.repository.AppSettings
import com.speedmath.app.data.repository.BackupRepository
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.data.repository.ThemeMode
import com.speedmath.app.ui.onboarding.DayOfWeekSelector
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.domain.config.RoutineConfig
import com.speedmath.domain.config.RoutineDefaults
import com.speedmath.domain.modules.ModuleRegistry
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

@Composable
fun SettingsScreen(
    repository: SpeedMathRepository,
    backupRepository: BackupRepository,
    alarmScheduler: AlarmScheduler,
    onOpenOnboardingChecklist: () -> Unit,
    onOpenPlacement: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.observeSettings().collectAsState(initial = AppSettings())
    val moduleStates by repository.observeModuleStates().collectAsState(initial = emptyMap())

    var statusNotice by remember { mutableStateOf<String?>(null) }
    var previewingKey by remember { mutableStateOf<String?>(null) }
    val previewHolder = remember {
        object {
            var player: MediaPlayer? = null
            var effects: AttachedAudioEffects? = null
            var prevVolume: Int? = null
            fun stop(ctx: Context) {
                runCatching { effects?.release() }
                effects = null
                runCatching {
                    player?.stop()
                    player?.release()
                }
                player = null
                prevVolume?.let { prev ->
                    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0) }
                }
                prevVolume = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            previewHolder.stop(context)
        }
    }

    fun togglePreview(key: String, uriStr: String?) {
        if (previewingKey == key) {
            previewHolder.stop(context)
            previewingKey = null
            return
        }
        previewHolder.stop(context)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        previewHolder.prevVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0) }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val uri = AlarmSoundCatalog.resolveUriCandidates(context, uriStr).first()
        val started = runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setVolume(1.0f, 1.0f)
                setOnCompletionListener {
                    previewHolder.stop(context)
                    previewingKey = null
                }
                prepare()
                previewHolder.effects = AlarmSoundCatalog.attachMaxSpeakerEffects(audioSessionId)
                start()
            }
            previewHolder.player = mp
        }.isSuccess
        previewingKey = if (started) key else null
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backupRepository.exportToUri(uri)
                statusNotice = if (res.isSuccess) "Backup exported successfully."
                else "Export failed: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backupRepository.importFromUri(uri)
                if (res.isSuccess) {
                    alarmScheduler.rescheduleDailyAlarm()
                    statusNotice = "Backup restored (${res.getOrNull()?.attempts?.size ?: 0} attempts)."
                } else {
                    statusNotice = "Restore failed: ${res.exceptionOrNull()?.message}"
                }
            }
        }
    }

    val alarmSoundLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val label = resolveDisplayName(context, uri) ?: "Custom audio"
            scope.launch {
                repository.updateSettings {
                    it.copy(customAlarmUri = uri.toString(), customAlarmLabel = label)
                }
                statusNotice = "Alarm sound updated to $label."
            }
        }
    }

    val autoFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            scope.launch {
                repository.updateSettings {
                    it.copy(
                        autoBackupTreeUri = uri.toString(),
                        lastBackupStatus = "Auto-backup folder connected"
                    )
                }
                statusNotice = "Auto-backup folder set. Every completed session will save a JSON backup there."
            }
        }
    }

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
                text = "Settings",
                style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
            )
        }

        statusNotice?.let { msg ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colors.positiveBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(msg, fontSize = 13.sp, color = colors.positiveInk, modifier = Modifier.padding(12.dp))
            }
        }

        // Alarm block
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Alarm", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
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
                        text = "Time: $timeStr",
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Alarm Sound (Max Boost)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.muted
                    )
                    val selectedBundled = AlarmSoundCatalog.selectedBundledKey(settings.customAlarmUri)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.ground,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AlarmSoundCatalog.bundledSounds.forEachIndexed { idx, sound ->
                                if (idx > 0) HorizontalDivider(color = colors.rule)
                                val isSelected = selectedBundled == sound.key
                                val isPlaying = previewingKey == sound.key
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val uriVal = AlarmSoundCatalog.bundledUriValue(sound.key)
                                            scope.launch {
                                                repository.updateSettings {
                                                    it.copy(
                                                        customAlarmUri = uriVal,
                                                        customAlarmLabel = sound.label
                                                    )
                                                }
                                                statusNotice = "Alarm sound set to ${sound.label}."
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(
                                                    if (isSelected) colors.dataAccent else colors.raised,
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = sound.label,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) colors.text else colors.muted
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            togglePreview(sound.key, AlarmSoundCatalog.bundledUriValue(sound.key))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                            contentDescription = if (isPlaying) "Stop preview" else "Preview ${sound.label}",
                                            tint = if (isPlaying) colors.dataAccent else colors.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasExternal = selectedBundled == null && settings.customAlarmUri != null
                        OutlinedButton(
                            onClick = { alarmSoundLauncher.launch(arrayOf("audio/*")) },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, if (hasExternal) colors.dataAccent else colors.controlBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (hasExternal) "Custom: ${settings.customAlarmLabel ?: "Audio"}" else "Pick custom audio file…",
                                fontSize = 13.sp,
                                color = colors.text,
                                maxLines = 1
                            )
                        }
                        if (hasExternal) {
                            IconButton(
                                onClick = { togglePreview("external", settings.customAlarmUri) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                val isPlaying = previewingKey == "external"
                                Icon(
                                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                    contentDescription = "Preview custom audio",
                                    tint = if (isPlaying) colors.dataAccent else colors.text
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            alarmScheduler.scheduleTestAlarmInOneMinute()
                            statusNotice = "Test alarm will ring in 1 minute."
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test in 1 min", fontSize = 13.sp, color = colors.text)
                    }
                    OutlinedButton(
                        onClick = onOpenOnboardingChecklist,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Permissions & OEM", fontSize = 13.sp, color = colors.text)
                    }
                }
            }
        }

        // Theme block
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) colors.primaryFill else colors.ground,
                            border = BorderStroke(1.dp, if (selected) colors.primaryFill else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clickable {
                                    scope.launch { repository.updateSettings { it.copy(themeMode = mode) } }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                    fontSize = 13.sp,
                                    color = if (selected) colors.primaryInk else colors.text
                                )
                            }
                        }
                    }
                }
            }
        }

        // Routine counts & target seconds editor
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Counts & Targets", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                    TextButton(
                        onClick = {
                            scope.launch {
                                repository.updateSettings { it.copy(routineConfig = RoutineConfig()) }
                                statusNotice = "Reset counts and targets to defaults."
                            }
                        }
                    ) {
                        Text("Reset", fontSize = 13.sp, color = colors.muted)
                    }
                }

                ModuleRegistry.modules.forEach { mod ->
                    val count = settings.routineConfig.countFor(mod.id, isMinimumDay = false, fallback = mod.defaultDailyCount)
                    val curLvl = moduleStates[mod.id]?.currentLevel ?: 0
                    val defaultTarget = mod.levelSpec(curLvl).targetSeconds
                    val targetSec = settings.routineConfig.targetSecondsFor(mod.id, curLvl, defaultTarget)

                    HorizontalDivider(color = colors.rule)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            text = "${mod.displayName} (${mod.levelSpec(curLvl).label})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.text
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StepperRow(
                                label = "Questions",
                                value = count,
                                onDecrement = {
                                    if (count > 1) {
                                        scope.launch {
                                            repository.updateSettings {
                                                val updated = it.routineConfig.dailyCounts + (mod.id to (count - 1))
                                                it.copy(routineConfig = it.routineConfig.copy(dailyCounts = updated))
                                            }
                                        }
                                    }
                                },
                                onIncrement = {
                                    if (count < 50) {
                                        scope.launch {
                                            repository.updateSettings {
                                                val updated = it.routineConfig.dailyCounts + (mod.id to (count + 1))
                                                it.copy(routineConfig = it.routineConfig.copy(dailyCounts = updated))
                                            }
                                        }
                                    }
                                }
                            )
                            StepperRow(
                                label = "Target (s)",
                                value = targetSec,
                                onDecrement = {
                                    if (targetSec > 2) {
                                        scope.launch {
                                            repository.updateSettings {
                                                val key = "${mod.id}:$curLvl"
                                                val updated = it.routineConfig.targetSecondsOverrides + (key to (targetSec - 1))
                                                it.copy(routineConfig = it.routineConfig.copy(targetSecondsOverrides = updated))
                                            }
                                        }
                                    }
                                },
                                onIncrement = {
                                    if (targetSec < 120) {
                                        scope.launch {
                                            repository.updateSettings {
                                                val key = "${mod.id}:$curLvl"
                                                val updated = it.routineConfig.targetSecondsOverrides + (key to (targetSec + 1))
                                                it.copy(routineConfig = it.routineConfig.copy(targetSecondsOverrides = updated))
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Placement & Backup
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Backup & Calibration", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)

                OutlinedButton(
                    onClick = { autoFolderLauncher.launch(null) },
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, colors.controlBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (settings.autoBackupTreeUri == null) "Choose Auto-Backup Folder" else "Change Auto-Backup Folder",
                        color = colors.text
                    )
                }

                settings.lastBackupStatus?.let { status ->
                    Text(status, fontSize = 12.sp, color = colors.muted)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            exportLauncher.launch("speedmath-backup-${LocalDate.now()}.json")
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export JSON", fontSize = 13.sp, color = colors.text)
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.controlBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Import JSON", fontSize = 13.sp, color = colors.text)
                    }
                }

                HorizontalDivider(color = colors.rule)

                OutlinedButton(
                    onClick = onOpenPlacement,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, colors.controlBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Re-run Placement Test", color = colors.text)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val colors = LocalSpeedMathColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, fontSize = 12.sp, color = colors.muted)
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = colors.ground,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.clickable { onDecrement() }
        ) {
            Text("−", fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Text(value.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = colors.ground,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.clickable { onIncrement() }
        ) {
            Text("+", fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}

