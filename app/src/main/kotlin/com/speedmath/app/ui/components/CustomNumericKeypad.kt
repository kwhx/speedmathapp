package com.speedmath.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.app.ui.theme.LocalSpeedMathMotion

@Composable
fun CustomNumericKeypad(
    allowDecimal: Boolean,
    enabled: Boolean,
    submitEnabled: Boolean,
    onDigit: (String) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    submitLabel: String = "Submit"
) {
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val haptic = LocalHapticFeedback.current

    Surface(
        color = colors.surfaceLowest,
        border = BorderStroke(1.dp, colors.rule),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { digit ->
                        KeypadKey(
                            label = digit,
                            enabled = enabled,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDigit(digit)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadKey(
                    label = if (allowDecimal) "." else "",
                    enabled = enabled && allowDecimal,
                    dimmed = !allowDecimal,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDecimal()
                    },
                    modifier = Modifier.weight(1f)
                )
                KeypadKey(
                    label = "0",
                    enabled = enabled,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDigit("0")
                    },
                    modifier = Modifier.weight(1f)
                )

                val backInteraction = remember { MutableInteractionSource() }
                val backPressed by backInteraction.collectIsPressedAsState()
                val backScale by animateFloatAsState(
                    targetValue = if (backPressed && enabled) 0.94f else 1f,
                    animationSpec = motion.fastSpatial(),
                    label = "backspaceScale"
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (backPressed) colors.active else colors.raised,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .graphicsLayer {
                            scaleX = backScale
                            scaleY = backScale
                        }
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null,
                            enabled = enabled
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackspace()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Backspace,
                            contentDescription = "Delete",
                            tint = if (enabled) colors.text else colors.faint
                        )
                    }
                }
            }

            val submitInteraction = remember { MutableInteractionSource() }
            val submitPressed by submitInteraction.collectIsPressedAsState()
            val submitScale by animateFloatAsState(
                targetValue = if (submitPressed && enabled && submitEnabled) 0.97f else 1f,
                animationSpec = motion.fastSpatial(),
                label = "submitScale"
            )
            Surface(
                shape = CircleShape,
                color = if (enabled && submitEnabled) colors.primaryFill else colors.raised,
                border = if (enabled && submitEnabled) null else BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .height(56.dp)
                    .graphicsLayer {
                        scaleX = submitScale
                        scaleY = submitScale
                    }
                    .clickable(
                        enabled = enabled && submitEnabled,
                        interactionSource = submitInteraction,
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSubmit()
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = submitLabel,
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled && submitEnabled) colors.primaryInk else colors.faint
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadKey(
    label: String,
    enabled: Boolean,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpeedMathColors.current
    val motion = LocalSpeedMathMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = motion.fastSpatial(),
        label = "keyScale"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            dimmed -> colors.ground
            pressed -> colors.active
            else -> colors.surface
        },
        border = BorderStroke(1.dp, if (dimmed) colors.rule else colors.border),
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = TextStyle(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = when {
                        dimmed -> colors.border
                        enabled -> colors.text
                        else -> colors.faint
                    }
                )
            )
        }
    }
}
