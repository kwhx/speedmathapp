package com.speedmath.app.ui.grid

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.speedmath.domain.modules.AdditionGridDrill
import com.speedmath.domain.modules.AdditionGridDrillGenerator
import com.speedmath.domain.modules.GridItemType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class GridDrillUiState(
    val drill: AdditionGridDrill = AdditionGridDrillGenerator.generate(),
    val currentIndex: Int = 0,
    val typedAnswer: String = "",
    val correctCount: Int = 0,
    val answeredCorrectly: Map<Int, Boolean> = emptyMap(),
    val lastRevealText: String? = null,
    val lastWasCorrect: Boolean? = null,
    val finished: Boolean = false,
    val elapsedMs: Long = 0L
)

class GridDrillViewModel(
    private val repository: SpeedMathRepository
) : ViewModel() {

    private var startedAtMs = System.currentTimeMillis()
    private val _state = MutableStateFlow(GridDrillUiState())
    val state: StateFlow<GridDrillUiState> = _state.asStateFlow()

    fun restart() {
        startedAtMs = System.currentTimeMillis()
        _state.value = GridDrillUiState(drill = AdditionGridDrillGenerator.generate())
    }

    fun onDigit(d: String) {
        if (_state.value.lastRevealText != null || _state.value.finished) return
        _state.update { if (it.typedAnswer.length >= 6) it else it.copy(typedAnswer = it.typedAnswer + d) }
    }

    fun onBackspace() {
        if (_state.value.lastRevealText != null || _state.value.finished) return
        _state.update { if (it.typedAnswer.isEmpty()) it else it.copy(typedAnswer = it.typedAnswer.dropLast(1)) }
    }

    fun submit(skip: Boolean = false) {
        val st = _state.value
        if (st.lastRevealText != null || st.finished) return
        val prompt = st.drill.prompts.getOrNull(st.currentIndex) ?: return
        val entered = if (skip) null else st.typedAnswer.toIntOrNull()
        val isCorrect = entered != null && entered == prompt.expectedAnswer

        val updatedMap = st.answeredCorrectly + (prompt.index to isCorrect)
        val newCorrect = st.correctCount + if (isCorrect) 1 else 0
        val reveal = if (isCorrect) "Correct · ${prompt.expectedAnswer}" else "Answer: ${prompt.expectedAnswer}"

        _state.update {
            it.copy(
                correctCount = newCorrect,
                answeredCorrectly = updatedMap,
                lastRevealText = reveal,
                lastWasCorrect = isCorrect
            )
        }

        viewModelScope.launch {
            delay(if (isCorrect) 650L else 1500L)
            val nextIdx = st.currentIndex + 1
            if (nextIdx >= st.drill.prompts.size) {
                val totalElapsed = System.currentTimeMillis() - startedAtMs
                repository.recordGridDrillSession(newCorrect, st.drill.prompts.size, totalElapsed)
                _state.update {
                    it.copy(
                        finished = true,
                        elapsedMs = totalElapsed,
                        lastRevealText = null,
                        lastWasCorrect = null
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        currentIndex = nextIdx,
                        typedAnswer = "",
                        lastRevealText = null,
                        lastWasCorrect = null
                    )
                }
            }
        }
    }

    class Factory(private val repository: SpeedMathRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GridDrillViewModel(repository) as T
    }
}

@Composable
fun GridDrillScreen(
    viewModel: GridDrillViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val colors = LocalSpeedMathColors.current
    var showMatrix by remember { mutableStateOf(false) }

    if (state.finished) {
        val total = state.drill.prompts.size
        val pct = (state.correctCount * 100) / total
        val mins = state.elapsedMs / 60_000L
        val secs = (state.elapsedMs % 60_000L) / 1000L
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.ground)
                .systemBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("10×10 Drill Complete", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                Text(
                    text = "${state.correctCount} / $total correct ($pct%) in ${String.format(Locale.US, "%d:%02d", mins, secs)}",
                    fontSize = 15.sp,
                    color = colors.muted
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.restart() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryFill, contentColor = colors.primaryInk),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text("New 10×10 Numbers", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to Home", color = colors.muted)
                }
            }
        }
        return
    }

    val prompt = state.drill.prompts[state.currentIndex]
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.text)
                }
                Column {
                    Text("10×10 Addition Drill", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.text)
                    Text(
                        "${state.currentIndex + 1} / ${state.drill.prompts.size} · ${prompt.label}",
                        fontSize = 12.sp,
                        color = colors.muted
                    )
                }
            }
            Row {
                TextButton(onClick = { showMatrix = !showMatrix }) {
                    Text(if (showMatrix) "Hide map" else "Map", fontSize = 13.sp, color = colors.dataAccent)
                }
                TextButton(onClick = { viewModel.submit(skip = true) }) {
                    Text("Skip", fontSize = 13.sp, color = colors.muted)
                }
            }
        }

        if (showMatrix) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (r in 0 until 10) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in 0 until 10) {
                            val idx = r * 11 + c
                            val res = state.answeredCorrectly[idx]
                            val isCur = state.currentIndex == idx
                            Surface(
                                shape = RoundedCornerShape(2.dp),
                                color = when {
                                    res == true -> colors.positive
                                    res == false -> colors.negative
                                    isCur -> colors.text
                                    else -> colors.raised
                                },
                                modifier = Modifier.size(16.dp)
                            ) {}
                        }
                    }
                }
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
            if (prompt.type != GridItemType.CELL_SUM) {
                Surface(shape = RoundedCornerShape(4.dp), color = colors.raised) {
                    Text(
                        text = if (prompt.type == GridItemType.ROW_TOTAL) "Row Sum" else "Column Sum",
                        fontSize = 12.sp,
                        color = colors.muted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = prompt.promptText,
                style = TextStyle(
                    fontSize = if (prompt.type == GridItemType.CELL_SUM) 38.sp else 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    color = colors.text,
                    textAlign = TextAlign.Center
                )
            )

            Spacer(Modifier.height(22.dp))
            val reveal = state.lastRevealText
            val wasCorrect = state.lastWasCorrect
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when (wasCorrect) {
                    true -> colors.positiveBg
                    false -> colors.negativeBg
                    null -> colors.surface
                },
                border = BorderStroke(
                    1.5.dp,
                    when (wasCorrect) {
                        true -> colors.positive
                        false -> colors.negative
                        null -> colors.controlBorder
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = reveal ?: state.typedAnswer.ifEmpty { "—" },
                        style = TextStyle(
                            fontSize = if (reveal != null) 22.sp else 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            color = when (wasCorrect) {
                                true -> colors.positiveInk
                                false -> colors.negativeInk
                                null -> if (state.typedAnswer.isEmpty()) colors.faint else colors.text
                            }
                        )
                    )
                }
            }
        }

        CustomNumericKeypad(
            allowDecimal = false,
            enabled = state.lastRevealText == null,
            submitEnabled = state.typedAnswer.isNotEmpty(),
            onDigit = viewModel::onDigit,
            onDecimal = {},
            onBackspace = viewModel::onBackspace,
            onSubmit = { viewModel.submit(skip = false) }
        )
    }
}

