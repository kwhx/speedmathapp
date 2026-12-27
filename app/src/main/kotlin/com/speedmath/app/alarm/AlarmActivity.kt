package com.speedmath.app.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.data.repository.ThemeMode
import com.speedmath.app.di.SpeedMathApplication
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.app.ui.theme.LocalSpeedMathMotion
import com.speedmath.app.ui.theme.SpeedMathTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val allowSnooze = intent.getBooleanExtra(EXTRA_ALLOW_SNOOZE, true)
        val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
        val app = application as SpeedMathApplication

        setContent {
            val settings by app.container.repository.observeSettings().collectAsState(initial = null)
            SpeedMathTheme(themeMode = settings?.themeMode ?: ThemeMode.SYSTEM) {
                val colors = LocalSpeedMathColors.current
                val motion = LocalSpeedMathMotion.current
                var timeText by remember { mutableStateOf(currentClock()) }
                val dateText = remember {
                    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMM"))
                }

                LaunchedEffect(Unit) {
                    while (true) {
                        timeText = currentClock()
                        delay(1000L)
                    }
                }

                val pulse = if (motion.reduceMotion) {
                    1f
                } else {
                    val inf = rememberInfiniteTransition(label = "alarmBreath")
                    val animated by inf.animateFloat(
                        initialValue = 0.96f,
                        targetValue = 1.04f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1800),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "ringScale"
                    )
                    animated
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.ground)
                        .systemBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(shape = CircleShape, color = colors.raised) {
                        Text(
                            text = if (isTest) "Test Alarm" else "Daily SpeedMath",
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.muted
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(250.dp)
                                .graphicsLayer {
                                    scaleX = pulse
                                    scaleY = pulse
                                }
                                .border(1.5.dp, colors.dataAccent.copy(alpha = 0.45f), CircleShape)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = timeText,
                                style = TextStyle(
                                    fontSize = 60.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-1.0).sp,
                                    fontFeatureSettings = "tnum",
                                    color = colors.text
                                )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = dateText,
                                style = TextStyle(fontSize = 15.sp, color = colors.muted)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { handleStart() },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryFill,
                                contentColor = colors.primaryInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            Text(
                                text = "Start Routine",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (allowSnooze) {
                            OutlinedButton(
                                onClick = { handleSnooze() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.controlBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Text(
                                    text = "Snooze 10 min (once)",
                                    fontSize = 15.sp,
                                    color = colors.text
                                )
                            }
                        } else if (isTest) {
                            OutlinedButton(
                                onClick = { handleDismissOnly() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.controlBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Text(
                                    text = "Dismiss Test",
                                    fontSize = 15.sp,
                                    color = colors.text
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleStart() {
        val startServiceIntent = Intent(this, AlarmForegroundService::class.java).apply {
            action = AlarmForegroundService.ACTION_START_SESSION
        }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    startService(startServiceIntent)
                    finish()
                }

                override fun onDismissCancelled() {
                    startService(startServiceIntent)
                    finish()
                }
            })
        } else {
            startService(startServiceIntent)
            finish()
        }
    }

    private fun handleSnooze() {
        startService(
            Intent(this, AlarmForegroundService::class.java).apply {
                action = AlarmForegroundService.ACTION_SNOOZE
            }
        )
        finish()
    }

    private fun handleDismissOnly() {
        startService(
            Intent(this, AlarmForegroundService::class.java).apply {
                action = AlarmForegroundService.ACTION_DISMISS
            }
        )
        finish()
    }

    private fun currentClock(): String =
        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

    companion object {
        const val EXTRA_ALLOW_SNOOZE = "extra_allow_snooze"
        const val EXTRA_IS_TEST = "extra_is_test"
    }
}
