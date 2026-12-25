package com.feldman.clock.ui.alarm

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.feldman.clock.R
import com.feldman.clock.ui.components.RingingShape
import com.feldman.clock.ui.components.RingingState
import com.feldman.motion.MotionBlurSwap
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionFlapText
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSymbol
import com.feldman.motion.MotionSymbolAxes
import com.feldman.motion.MotionTheme
import com.feldman.motion.rememberMotionLevel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay

/** How a ringing alarm ended. By the time the screen shows it, it is already done and silent. */
sealed interface AlarmOutcome {
    data object Stopped : AlarmOutcome
    /** Rings again at [until], already formatted. */
    data class Snoozed(val until: String) : AlarmOutcome
}

/** How long the end of an alarm is shown before the screen goes. */
private const val OutcomeMillis = 950L

/**
 * A ringing alarm. The time is on a big shape that rings; Snooze and Stop are there from the first
 * frame and act at once. Only after that does the screen say goodbye: the shape falls asleep until
 * the snooze is over, or opens up into the day.
 *
 * @param onLeft the goodbye is over and the screen can close.
 */
@Composable
fun AlarmFiringScreen(
    alarmLabel: String,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    outcome: AlarmOutcome? = null,
    onLeft: () -> Unit = {},
) {
    val level = rememberMotionLevel()
    val left by rememberUpdatedState(onLeft)
    LaunchedEffect(outcome) {
        if (outcome == null) return@LaunchedEffect
        delay(if (level == MotionLevel.NONE) 0L else OutcomeMillis)
        left()
    }
    RingingPage(
        state = when (outcome) {
            null -> RingingState.Ringing
            is AlarmOutcome.Snoozed -> RingingState.Asleep
            AlarmOutcome.Stopped -> RingingState.Over
        },
        face = { width ->
            MotionBlurSwap(outcome, key = { it?.javaClass }) { now ->
                when (now) {
                    null -> RingingTime(width)
                    is AlarmOutcome.Snoozed -> OutcomeText("bedtime", stringResource(R.string.alarm_alert_snooze_until, now.until), colorScheme.onSecondaryContainer)
                    AlarmOutcome.Stopped -> OutcomeText("check", stringResource(R.string.alarm_alert_off_text), colorScheme.onPrimary)
                }
            }
        },
        label = {
            if (alarmLabel.isNotEmpty()) Text(
                alarmLabel, style = typography.headlineLarge, fontFamily = MotionFonts.feldman(weight = 700, round = 200f),
                color = colorScheme.onBackground, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        },
        actions = {
            RingingButton(stringResource(R.string.alarm_alert_snooze_text), "snooze", onSnooze, main = true)
            RingingButton(stringResource(R.string.timer_stop), "alarm_off", onDismiss, main = false)
        },
    )
}

/**
 * The page of something ringing: the date, the shape with [face] on it (given the width it may
 * use), a [label], and the [actions] side by side at the bottom.
 */
@Composable
fun RingingPage(
    state: RingingState,
    face: @Composable (Dp) -> Unit,
    label: @Composable ColumnScope.() -> Unit,
    color: Color = colorScheme.primary,
    actions: @Composable RowScope.() -> Unit,
) {
    val here by animateFloatAsState(if (state == RingingState.Ringing) 1f else 0f, tween(180), label = "ringingRest")
    BoxWithConstraints(Modifier.fillMaxSize().background(colorScheme.background).safeDrawingPadding()) {
        val tall = maxHeight
        val wide = maxWidth
        val beside = wide > tall && tall < 560.dp
        val size = if (beside) minOf(tall * 0.78f, wide * 0.4f) else minOf(wide * 0.8f, tall * 0.44f, 440.dp)

        @Composable
        fun Date(modifier: Modifier = Modifier) = Text(
            SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd"), Locale.getDefault()).format(Calendar.getInstance().time),
            modifier.graphicsLayer { alpha = here }, style = typography.titleLarge, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )

        @Composable
        fun Buttons() = Row(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { alpha = here; translationY = (1f - here) * 24.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions,
        )
        if (beside) Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).zIndex(-1f), contentAlignment = Alignment.Center) { RingingShape(state, size, color = color) { face(size * 0.78f) } }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Date()
                Spacer(Modifier.height(12.dp))
                Column(Modifier.graphicsLayer { alpha = here }, horizontalAlignment = Alignment.CenterHorizontally, content = label)
                Spacer(Modifier.height(24.dp))
                Buttons()
            }
        } else Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Date()
            Box(Modifier.weight(1f).zIndex(-1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RingingShape(state, size, Modifier.zIndex(-1f), color = color) { face(size * 0.78f) }
                    Spacer(Modifier.height(32.dp))
                    Column(Modifier.graphicsLayer { alpha = here }, horizontalAlignment = Alignment.CenterHorizontally, content = label)
                }
            }
            Buttons()
        }
    }
}

/** Tall enough to hit half asleep. */
@Composable
fun RowScope.RingingButton(text: String, icon: String, onClick: () -> Unit, main: Boolean) = MotionButton(
    onClick = onClick, modifier = Modifier.weight(1f), text = text, icon = MotionSymbol(icon, fill = 1f),
    sizes = MotionButtonDefaults.sizes(height = 96.dp, fontSize = 20.sp, iconSize = 28.dp),
    states = MotionButtonDefaults.states(default = MotionButtonState(
        backgroundColor = if (main) colorScheme.primary else colorScheme.secondaryContainer,
        contentColor = if (main) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
        cornerPercent = 50f,
    ), defaultPressed = MotionButtonState(
        backgroundColor = if (main) colorScheme.primary else colorScheme.secondaryContainer,
        contentColor = if (main) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
        cornerPercent = 32f,
    )),
)

/** The time now, in the user's own 12 or 24 hours. Its digits flip when the minute does. */
@Composable
private fun RingingTime(width: Dp) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Calendar.getInstance().time) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            now = Calendar.getInstance().time
        }
    }
    val day = remember { DateFormat.is24HourFormat(context) }
    val time = SimpleDateFormat(if (day) "H:mm" else "h:mm", Locale.getDefault()).format(now)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MotionFlapText(time, style = ringingNumber(width, time.length), color = colorScheme.onPrimary, settle = false)
        if (!day) Text(SimpleDateFormat("a", Locale.getDefault()).format(now), style = typography.titleLarge,
            fontFamily = MotionFonts.feldman(weight = 600, round = 200f), color = colorScheme.onPrimary)
    }
}

/** A number of [length] characters filling [width], whatever the user's font size. */
@Composable
fun ringingNumber(width: Dp, length: Int): TextStyle {
    val size = with(LocalDensity.current) { (width / (length * 0.56f)).coerceAtMost(132.dp).toSp() }
    return typography.displayLarge.copy(fontSize = size, lineHeight = size, fontFamily = MotionFonts.feldman(weight = 700, round = 200f))
}

@Composable
private fun OutcomeText(icon: String, text: String, color: Color) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    MotionIcon(MotionSymbol(icon, fill = 1f), null, Modifier.size(56.dp), tint = color, axes = MotionSymbolAxes(fill = 1f, opsz = 48f))
    Spacer(Modifier.height(8.dp))
    Text(text, style = typography.headlineMedium, fontFamily = MotionFonts.feldman(weight = 700, round = 200f), color = color, textAlign = TextAlign.Center)
}

@Preview(
    name = "Alarm Firing Screen",
    showBackground = true,
    backgroundColor = 0xFF000000
)
@Composable
fun AlarmFiringScreenPreview() {
    MotionTheme {
        AlarmFiringScreen(
            alarmLabel = "Morning Alarm",
            onSnooze = {},
            onDismiss = {}
        )
    }
}
