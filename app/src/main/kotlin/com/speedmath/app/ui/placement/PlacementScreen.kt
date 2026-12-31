package com.speedmath.app.ui.placement

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.ui.components.CustomNumericKeypad
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.domain.adaptive.ModulePlacementProbe
import com.speedmath.domain.model.AnswerInputMode
import com.speedmath.domain.model.Question
import com.speedmath.domain.modules.ModuleRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlacementUiState(
    val probeIndex: Int = 0,
    val totalProbes: Int = 0,
    val moduleName: String = "",
    val probeLevelLabel: String = "",
    val question: Question? = null,
    val typedAnswer: String = "",
    val finished: Boolean = false,
    val placedLevels: Map<String, Int> = emptyMap()
)

class PlacementViewModel(
    private val repository: SpeedMathRepository
) : ViewModel() {

    private val probeModules = ModuleRegistry.modules.filter { it.levels.size > 1 }
    private var probeIndex = 0
    private var probe = ModulePlacementProbe(probeModules.first(), questionsPerLevel = 2)
    private val results = mutableMapOf<String, Int>()
    private var startTimeMs = 0L
    private var isCompleting = false

    private val _state = MutableStateFlow(PlacementUiState(totalProbes = probeModules.size))
    val state: StateFlow<PlacementUiState> = _state.asStateFlow()

    init {
        presentCurrentProbeQuestion()
    }

    fun onDigit(d: String) {
        if (isCompleting || _state.value.finished) return
        _state.update { if (it.typedAnswer.length >= 14) it else it.copy(typedAnswer = it.typedAnswer + d) }
    }

    fun onDecimal() {
        if (isCompleting || _state.value.finished) return
        _state.update {
            if (it.typedAnswer.contains('.')) it
            else it.copy(typedAnswer = it.typedAnswer + if (it.typedAnswer.isEmpty()) "0." else ".")
        }
    }

    fun onBackspace() {
        if (isCompleting || _state.value.finished) return
        _state.update { if (it.typedAnswer.isEmpty()) it else it.copy(typedAnswer = it.typedAnswer.dropLast(1)) }
    }

    fun submit(gaveUp: Boolean = false) {
        if (isCompleting || _state.value.finished) return
        val q = _state.value.question ?: return
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(100L)
        val raw = if (gaveUp) "" else _state.value.typedAnswer
        val grade = probe.module.grade(q, raw)

        probe.recordAnswer(grade.isCorrect, elapsed)
        if (probe.isFinished) {
            results[probe.module.id] = probe.placedLevel ?: 0
            probeIndex += 1
            if (probeIndex >= probeModules.size) {
                finishPlacement()
                return
            } else {
                probe = ModulePlacementProbe(probeModules[probeIndex], questionsPerLevel = 2)
            }
        }
        presentCurrentProbeQuestion()
    }

    fun skipAndSave() {
        if (isCompleting || _state.value.finished) return
        finishPlacement()
    }

    private fun presentCurrentProbeQuestion() {
        val q = probe.module.generate(probe.currentProbeLevel)
        startTimeMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                probeIndex = probeIndex,
                totalProbes = probeModules.size,
                moduleName = probe.module.displayName,
                probeLevelLabel = probe.module.levelSpec(probe.currentProbeLevel).label,
                question = q,
                typedAnswer = ""
            )
        }
    }

    private fun finishPlacement() {
        if (isCompleting) return
        isCompleting = true
        viewModelScope.launch {
            val completeMap = ModuleRegistry.modules.associate { it.id to (results[it.id] ?: 0) }
            runCatching { repository.applyPlacementResults(completeMap) }
            _state.update { it.copy(finished = true, placedLevels = completeMap) }
        }
    }

    class Factory(private val repository: SpeedMathRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PlacementViewModel(repository) as T
    }
}

@Composable
fun PlacementScreen(
    viewModel: PlacementViewModel,
    onDone: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val colors = LocalSpeedMathColors.current

    if (state.finished) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.ground)
                .systemBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Starting Levels Set",
                    style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                )
                Text(
                    text = "Each module adapts separately from here as you practice.",
                    style = TextStyle(fontSize = 14.sp, color = colors.muted)
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        ModuleRegistry.modules.forEachIndexed { idx, mod ->
                            if (idx > 0) HorizontalDivider(color = colors.rule, thickness = 1.dp)
                            val lvl = state.placedLevels[mod.id] ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(mod.displayName, fontSize = 14.sp, color = colors.text)
                                Text(mod.levelSpec(lvl).label, fontSize = 14.sp, color = colors.dataAccent)
                            }
                        }
                    }
                }
            }
            Button(
                onClick = onDone,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryFill,
                    contentColor = colors.primaryInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Go to Home", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    val q = state.question
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground)
            .systemBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Placement · ${state.moduleName}",
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.text)
                )
                Text(
                    text = "Module ${state.probeIndex + 1} of ${state.totalProbes} · ${state.probeLevelLabel}",
                    style = TextStyle(fontSize = 12.sp, color = colors.muted)
                )
            }
            TextButton(onClick = { viewModel.skipAndSave() }) {
                Text("Skip", color = colors.muted)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (q != null) {
                Text(
                    text = q.prompt,
                    style = TextStyle(
                        fontSize = if (q.prompt.length > 22) 24.sp else 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = colors.text,
                        textAlign = TextAlign.Center
                    )
                )
                q.hint?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 13.sp, color = colors.muted)
                }
            }

            Spacer(Modifier.height(24.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.5.dp, colors.controlBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = state.typedAnswer.ifEmpty { "—" },
                        style = TextStyle(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            color = if (state.typedAnswer.isEmpty()) colors.faint else colors.text
                        )
                    )
                }
            }
        }

        CustomNumericKeypad(
            allowDecimal = q?.inputMode == AnswerInputMode.DECIMAL,
            enabled = true,
            submitEnabled = state.typedAnswer.isNotEmpty(),
            onDigit = viewModel::onDigit,
            onDecimal = viewModel::onDecimal,
            onBackspace = viewModel::onBackspace,
            onSubmit = { viewModel.submit(gaveUp = false) }
        )
    }
}

