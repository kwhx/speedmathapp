package com.speedmath.app.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.speedmath.app.ui.components.CustomNumericKeypad
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.app.ui.theme.LocalSpeedMathMotion
import com.speedmath.domain.model.AnswerInputMode
import java.util.Locale

@Composable
fun SessionScreen(
    viewModel: SessionViewModel,
    onExitToHome: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Discard in-progress question when backgrounded; generate fresh question on return
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgroundedMidQuestion()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Strict lock: no going back or returning to Home until the routine reaches Summary
    BackHandler(enabled = state.stage != SessionStage.SUMMARY) {}

    val stageGroup = if (state.stage == SessionStage.REVEAL) SessionStage.QUESTION else state.stage
    AnimatedContent(
        targetState = stageGroup,
        transitionSpec = {
            (slideInHorizontally(animationSpec = motion.defaultSpatial()) { it / 5 } +
                fadeIn(animationSpec = motion.fastEffects())) togetherWith
                (slideOutHorizontally(animationSpec = motion.defaultSpatial()) { -it / 6 } +
                    fadeOut(animationSpec = motion.fastEffects()))
        },
        label = "sessionStageTransition"
    ) { activeStage ->
    when (activeStage) {
        SessionStage.LOADING -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.ground)
                    .systemBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Text("Preparing session…", color = colors.muted, fontSize = 15.sp)
            }
        }

        SessionStage.MODULE_INTRO -> {
            val item = state.currentModuleItem
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.ground)
                    .systemBarsPadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = colors.raised) {
                        Text(
                            text = "Module ${state.moduleIndex + 1} of ${state.totalModules}",
                            style = TextStyle(fontSize = 12.sp, color = colors.muted, fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (item != null) {
                    val spec = item.module.levelSpec(item.level)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = item.module.displayName,
                            style = TextStyle(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                                color = colors.text
                            )
                        )
                        Text(
                            text = "${spec.label} · ${spec.description}",
                            style = TextStyle(fontSize = 16.sp, color = colors.muted)
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Questions", fontSize = 12.sp, color = colors.faint)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "${item.questionCount}",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.text
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Target pace", fontSize = 12.sp, color = colors.faint)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "${item.targetSeconds}s / question",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.dataAccent
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.startCurrentModuleOrQuestion() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryFill,
                        contentColor = colors.primaryInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SessionStage.QUESTION, SessionStage.REVEAL -> {
            val item = state.currentModuleItem
            val question = state.currentQuestion
            val isReveal = state.stage == SessionStage.REVEAL
            val elapsedSec = String.format(Locale.US, "%.1fs", state.elapsedMs / 1000.0)
            val targetMs = (item?.targetSeconds ?: 10) * 1000f
            val rawRatio = (state.elapsedMs / targetMs).coerceIn(0f, 1f)
            val paceProgress by animateFloatAsState(
                targetValue = rawRatio,
                animationSpec = motion.fastEffects(),
                label = "paceBar"
            )
            val overTarget = item != null && state.elapsedMs > item.targetSeconds * 1000L

            // 2-second retrieval progress bar during REVEAL
            val revealCountdown = remember(question?.questionKey, isReveal) { Animatable(1f) }
            LaunchedEffect(isReveal, question?.questionKey) {
                if (isReveal) {
                    revealCountdown.snapTo(1f)
                    revealCountdown.animateTo(0f, animationSpec = tween(2000, easing = LinearEasing))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.ground)
                    .systemBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = item?.module?.displayName.orEmpty(),
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                            )
                            Text(
                                text = "Question ${state.questionIndexInModule + 1} of ${item?.questionCount ?: 0}",
                                style = TextStyle(fontSize = 12.sp, color = colors.muted, fontFeatureSettings = "tnum")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (overTarget) colors.warningBg else colors.surface,
                                border = BorderStroke(1.dp, if (overTarget) colors.warningBorder else colors.border)
                            ) {
                                Text(
                                    text = elapsedSec,
                                    style = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                        color = if (overTarget) colors.warningInk else colors.muted
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Thin pace indicator bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(colors.rule)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(paceProgress)
                                .fillMaxHeight()
                                .background(if (overTarget) colors.warningInk else colors.dataAccent)
                        )
                    }
                }

                // Question prompt + Answer field + 2s Reveal banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.discardedNotice) {
                        Text(
                            text = "Previous question discarded · fresh question ready",
                            style = TextStyle(fontSize = 12.sp, color = colors.muted),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }

                    AnimatedContent(
                        targetState = question?.questionKey ?: "",
                        transitionSpec = {
                            fadeIn(animationSpec = motion.fastEffects()) togetherWith
                                fadeOut(animationSpec = motion.fastEffects())
                        },
                        label = "questionPromptTransition"
                    ) { _ ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (question != null) {
                                val promptText = question.prompt
                                val promptFontSize = when {
                                    promptText.length > 34 -> 22.sp
                                    promptText.length > 18 -> 28.sp
                                    else -> 40.sp
                                }
                                Text(
                                    text = promptText,
                                    style = TextStyle(
                                        fontSize = promptFontSize,
                                        lineHeight = (promptFontSize.value + 8).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = colors.text,
                                        textAlign = TextAlign.Center
                                    )
                                )
                                question.hint?.let { hint ->
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = hint,
                                        style = TextStyle(fontSize = 13.sp, color = colors.muted)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Resuming question…",
                                    style = TextStyle(fontSize = 15.sp, color = colors.muted)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(26.dp))

                    val grade = state.lastGrade
                    val revealPop by animateFloatAsState(
                        targetValue = if (isReveal) 1.03f else 1f,
                        animationSpec = motion.expressivePop(),
                        label = "answerRevealPop"
                    )
                    val boxBg by animateColorAsState(
                        targetValue = when {
                            grade == null -> colors.surface
                            grade.isCorrect -> colors.positiveBg
                            else -> colors.negativeBg
                        },
                        animationSpec = motion.fastEffects(),
                        label = "answerBoxBg"
                    )
                    val boxBorder by animateColorAsState(
                        targetValue = when {
                            grade == null -> colors.controlBorder
                            grade.isCorrect -> colors.positive
                            else -> colors.negative
                        },
                        animationSpec = motion.fastEffects(),
                        label = "answerBoxBorder"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = boxBg,
                        border = BorderStroke(1.5.dp, boxBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .graphicsLayer {
                                scaleX = revealPop
                                scaleY = revealPop
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp)
                            ) {
                                if (grade == null) {
                                    Text(
                                        text = state.typedAnswer.ifEmpty { "—" },
                                        style = TextStyle(
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                            color = if (state.typedAnswer.isEmpty()) colors.faint else colors.text
                                        )
                                    )
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = if (grade.isCorrect) "Correct · ${grade.correctAnswerDisplay}"
                                            else "Answer: ${grade.correctAnswerDisplay}",
                                            style = TextStyle(
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                                color = if (grade.isCorrect) colors.positiveInk else colors.negativeInk
                                            )
                                        )
                                        if (!grade.isCorrect && !grade.gaveUp && grade.userInputNormalized.isNotEmpty()) {
                                            Text(
                                                text = "You entered ${grade.userInputNormalized}",
                                                style = TextStyle(
                                                    fontSize = 12.sp,
                                                    fontFeatureSettings = "tnum",
                                                    color = colors.negativeInk
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            if (isReveal && grade != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth(revealCountdown.value)
                                        .height(3.dp)
                                        .background(if (grade.isCorrect) colors.positive else colors.negative)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = isReveal && grade != null && !grade.isCorrect && state.workedSolution != null,
                        enter = expandVertically(motion.fastSpatial()) + fadeIn(motion.fastEffects()),
                        exit = shrinkVertically(motion.fastSpatial()) + fadeOut(motion.fastEffects())
                    ) {
                        Column {
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = { viewModel.openWorkedSolution() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.controlBorder)
                            ) {
                                Text("View Method (untimed)", color = colors.text, fontSize = 14.sp)
                            }
                        }
                    }
                }

                // Custom numeric keypad
                CustomNumericKeypad(
                    allowDecimal = question?.inputMode == AnswerInputMode.DECIMAL,
                    enabled = !isReveal && question != null,
                    submitEnabled = question != null && state.typedAnswer.isNotEmpty(),
                    onDigit = viewModel::onDigit,
                    onDecimal = viewModel::onDecimal,
                    onBackspace = viewModel::onBackspace,
                    onSubmit = { viewModel.submitAnswer(gaveUp = false) }
                )
            }
        }

        SessionStage.WORKED_SOLUTION -> {
            val sol = state.workedSolution
            val question = state.currentQuestion
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.ground)
                    .systemBarsPadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = sol?.methodTitle ?: "Worked Method",
                        style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.text)
                    )
                    if (question != null) {
                        Text(
                            text = "${question.prompt} = ${sol?.finalAnswer ?: question.correctAnswerDisplay}",
                            style = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                color = colors.dataAccent
                            )
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            sol?.steps?.forEachIndexed { idx, step ->
                                if (idx > 0) HorizontalDivider(color = colors.rule, thickness = 1.dp)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = step.expression,
                                        style = TextStyle(
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                            color = colors.text
                                        )
                                    )
                                    Text(
                                        text = step.note,
                                        style = TextStyle(fontSize = 13.sp, color = colors.muted)
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.continueFromWorkedSolution() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryFill,
                        contentColor = colors.primaryInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text("Next Question", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SessionStage.SUMMARY -> {
            val pct = if (state.totalQuestions == 0) 0 else (state.totalCorrect * 100) / state.totalQuestions
            val avgStr = String.format(Locale.US, "%.1fs", state.overallAvgSeconds)
            val medianStr = String.format(Locale.US, "%.1fs", state.overallMedianSeconds)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.ground)
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    Text(
                        text = if (state.isMinimumDay) "Minimum Day Complete" else "Session Complete",
                        style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.text)
                    )
                    Text(
                        text = "${state.totalCorrect} / ${state.totalQuestions} correct ($pct%) · avg $avgStr · median $medianStr",
                        style = TextStyle(fontSize = 14.sp, color = colors.muted, fontFeatureSettings = "tnum")
                    )
                }

                if (state.levelDecisions.isNotEmpty()) {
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
                            Text(
                                text = "Level updates",
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                            )
                            state.levelDecisions.forEach { d ->
                                val promoted = d.newLevel > d.previousLevel
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (promoted) colors.positiveBg else colors.negativeBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = d.reason.orEmpty(),
                                        style = TextStyle(
                                            fontSize = 13.sp,
                                            color = if (promoted) colors.positiveInk else colors.negativeInk
                                        ),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Module", fontSize = 12.sp, color = colors.faint, modifier = Modifier.weight(1.3f))
                            Text("Score", fontSize = 12.sp, color = colors.faint, textAlign = TextAlign.End, modifier = Modifier.weight(0.6f))
                            Text("Avg", fontSize = 12.sp, color = colors.faint, textAlign = TextAlign.End, modifier = Modifier.weight(0.6f))
                            Text("Median", fontSize = 12.sp, color = colors.faint, textAlign = TextAlign.End, modifier = Modifier.weight(0.6f))
                        }
                        state.summaryRows.forEach { row ->
                            HorizontalDivider(color = colors.rule, thickness = 1.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1.3f)) {
                                    Text(row.moduleName, fontSize = 14.sp, color = colors.text)
                                    Text(row.levelLabel, fontSize = 12.sp, color = colors.muted)
                                }
                                Text(
                                    text = "${row.correct}/${row.total}",
                                    fontSize = 14.sp,
                                    color = colors.text,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.6f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1fs", row.avgSeconds),
                                    fontSize = 14.sp,
                                    color = colors.dataAccent,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.6f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1fs", row.medianSeconds),
                                    fontSize = 14.sp,
                                    color = colors.muted,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.6f)
                                )
                            }
                        }
                    }
                }

                state.backupStatus?.let { status ->
                    Text(
                        text = status,
                        style = TextStyle(fontSize = 12.sp, color = colors.muted)
                    )
                }

                Button(
                    onClick = onExitToHome,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryFill,
                        contentColor = colors.primaryInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text("Done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        SessionStage.REVEAL -> Unit
    }
    }
}
