package com.feldman.clock.ui.alarm

import androidx.compose.ui.platform.LocalConfiguration
import com.feldman.motion.MotionFonts
import com.feldman.clock.ui.components.Tile
import com.feldman.clock.ui.components.KeypadBlock
import com.feldman.clock.ui.components.dialogFieldColors
import com.feldman.clock.ui.components.NestedCorner
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.feldman.clock.core.alarm.AlarmChallenge
import com.feldman.clock.ui.components.ClockDialog
import com.feldman.clock.ui.components.ClockShapes
import com.feldman.motion.MotionArrivalDefaults
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionRollingText
import com.feldman.motion.MotionShapeFill
import com.feldman.motion.MotionTextField
import com.feldman.motion.motionShakeWhen
import com.feldman.motion.rememberMotionLevel
import kotlin.math.sqrt
import kotlin.random.Random

/** How many distinct shakes the shake challenge asks for. */
private const val SHAKES_REQUIRED = 12

/** Acceleration past gravity, in m/s², that counts as a shake. */
private const val SHAKE_THRESHOLD = 12f

/** Ignore samples this close together so one shake is not counted many times. */
private const val SHAKE_DEBOUNCE_MS = 250L

private val TYPING_PHRASES = listOf(
    "wide awake",
    "good morning",
    "out of bed",
    "rise and shine"
)

/**
 * Blocks dismissal until the challenge is completed.
 *
 * Shown as a dialog over the firing screen, so the alarm keeps ringing behind it — the point
 * is to make dismissing deliberate, not to give the user a quiet moment to fall back asleep.
 * [onGiveUp] returns to the firing screen without dismissing.
 */
@Composable
fun AlarmChallengeGate(
    challenge: AlarmChallenge,
    onSolved: () -> Unit,
    onGiveUp: () -> Unit
) {
    when (challenge) {
        AlarmChallenge.NONE -> LaunchedEffect(Unit) { onSolved() }
        AlarmChallenge.MATH -> MathChallenge(onSolved, onGiveUp)
        AlarmChallenge.SHAKE -> ShakeChallenge(onSolved, onGiveUp)
        AlarmChallenge.TYPE -> TypingChallenge(onSolved, onGiveUp)
    }
}

@Composable
private fun MathChallenge(onSolved: () -> Unit, onGiveUp: () -> Unit) {
    // Two-digit operands so it needs actual thought, but stays solvable half-awake.
    val a = remember { Random.nextInt(11, 40) }
    val b = remember { Random.nextInt(11, 40) }
    val c = remember { Random.nextInt(2, 9) }
    val answer = remember { a + b * c }
    var entry by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    ChallengeDialog(
        title = "Solve to stop",
        onGiveUp = onGiveUp,
        confirmEnabled = entry.isNotBlank(),
        onConfirm = {
            if (entry.toIntOrNull() == answer) onSolved() else {
                wrong = true
                entry = ""
                haptic.performHapticFeedback(HapticFeedbackType.Reject)
            }
        },
    ) {
        // Keys to hit with one eye open. The question mark becomes the answer as it is typed.
        KeypadBlock(
            canType = entry.length < 4, onType = { entry = (entry + it).take(4); wrong = false },
            canDelete = entry.isNotEmpty(), onDelete = { entry = entry.dropLast(1) },
        ) { modifier ->
            Tile(if (wrong) colorScheme.errorContainer else colorScheme.primary, modifier.motionShakeWhen(wrong), cap = NestedCorner) {
                val ink = if (wrong) colorScheme.onErrorContainer else colorScheme.onPrimary
                val style = typography.headlineMedium.copy(fontFamily = MotionFonts.feldman(weight = 700, round = 200f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$a + $b × $c = ", style = style, color = ink)
                    MotionRollingText(entry.ifEmpty { "?" }, style = style, color = ink)
                }
            }
        }
    }
}

@Composable
private fun TypingChallenge(onSolved: () -> Unit, onGiveUp: () -> Unit) {
    val phrase = remember { TYPING_PHRASES.random() }
    var entry by remember { mutableStateOf("") }
    val matches = entry.trim().equals(phrase, ignoreCase = true)
    val focus = remember { FocusRequester() }

    ChallengeDialog(
        title = "Type to stop",
        onGiveUp = onGiveUp,
        confirmEnabled = matches,
        onConfirm = onSolved
    ) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        WakingPhrase(phrase, entry.trimStart())
        Spacer(Modifier.height(16.dp))
        MotionTextField(
            value = entry,
            onValueChange = { entry = it },
            label = "Your words",
            done = matches,
            corner = NestedCorner, colors = dialogFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (matches) onSolved() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
    }
}

@Composable
private fun ShakeChallenge(onSolved: () -> Unit, onGiveUp: () -> Unit) {
    val context = LocalContext.current
    var shakes by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastShakeAt = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
                val magnitude = sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (magnitude > SHAKE_THRESHOLD && now - lastShakeAt > SHAKE_DEBOUNCE_MS) {
                    lastShakeAt = now
                    shakes++
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            // No accelerometer, so the challenge is impossible — do not trap the user.
            shakes = SHAKES_REQUIRED
        }
        onDispose { manager?.unregisterListener(listener) }
    }

    val haptic = LocalHapticFeedback.current
    val level = rememberMotionLevel()
    // The shape is thrown about with the phone.
    val jolt = remember { Animatable(0f) }
    LaunchedEffect(shakes) {
        if (shakes >= SHAKES_REQUIRED) { onSolved(); return@LaunchedEffect }
        if (shakes == 0) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        if (level < MotionLevel.MEDIUM) return@LaunchedEffect
        jolt.snapTo(if (shakes % 2 == 0) 1f else -1f)
        jolt.animateTo(0f, spring(0.25f, 500f))
    }

    ChallengeDialog(
        title = "Shake to stop",
        onGiveUp = onGiveUp,
        confirmEnabled = false,
        onConfirm = {}
    ) {
        // Fills up as the shakes add up.
        MotionShapeFill(
            shakes.toFloat() / SHAKES_REQUIRED, size = 176.dp, doneShape = ClockShapes.Cookie,
            modifier = Modifier.padding(8.dp).graphicsLayer {
                translationX = jolt.value * 22.dp.toPx()
                rotationZ = jolt.value * 14f
            },
        ) {
            val to = (SHAKES_REQUIRED - shakes).coerceAtLeast(0)
            MotionRollingText(
                "$to", Modifier.semantics { contentDescription = "$to to go" }, up = false,
                style = typography.displayMedium, fontWeight = FontWeight.Bold,
                // The number sits in the middle, under water from halfway on.
                color = if (shakes * 2 > SHAKES_REQUIRED) colorScheme.onPrimary else colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** The words to type, each letter waking up as it is typed. */
@Composable
private fun WakingPhrase(phrase: String, typed: String) {
    val level = rememberMotionLevel()
    val right = phrase.zip(typed).takeWhile { (a, b) -> a.equals(b, ignoreCase = true) }.size
    Row(Modifier.clearAndSetSemantics { text = AnnotatedString(phrase) }) {
        phrase.forEachIndexed { i, letter ->
            val awake by animateFloatAsState(if (i < right) 1f else 0f, MotionArrivalDefaults.pop(level), label = "letterAwake")
            Text(
                letter.toString(), style = typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = lerp(colorScheme.onSurface.copy(alpha = 0.8f), colorScheme.primary, awake.coerceIn(0f, 1f)),
                modifier = Modifier.graphicsLayer {
                    translationY = -awake * 5.dp.toPx()
                    val s = 1f + awake * 0.08f
                    scaleX = s
                    scaleY = s
                },
            )
        }
    }
}

@Composable
private fun ChallengeDialog(
    title: String,
    onGiveUp: () -> Unit,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit
) = ClockDialog(
    // Not dismissible by tapping outside; the whole point is that it must be completed. Back
    // returns to the ringing screen, like the button.
    onGiveUp, title.takeIf { LocalConfiguration.current.screenHeightDp >= 480 }, "Stop", onConfirm = onConfirm, enabled = confirmEnabled, dismiss = "Back", dismissOnConfirm = false,
    properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { content() }
}
