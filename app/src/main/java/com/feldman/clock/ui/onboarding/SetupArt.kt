package com.feldman.clock.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.feldman.clock.ui.components.ClockShapes
import com.feldman.motion.MotionHeroShape
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSymbol
import com.feldman.motion.MotionSymbolAxes
import com.feldman.motion.motionLean
import com.feldman.motion.rememberMotionLevel
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val BellShapes by lazy { ClockShapes.Faces.drop(1) + ClockShapes.Faces.first() }
private val PhoneShapes by lazy { ClockShapes.Faces.drop(2) + ClockShapes.Faces.take(2) }

/** Whether something may go on moving here: the motion level and the system's animations both say. */
private suspend fun mayLoop(level: MotionLevel) =
    level >= MotionLevel.MEDIUM && currentCoroutineContext()[MotionDurationScale]?.scaleFactor != 0f

private fun minuteOfDay() = Calendar.getInstance().run { get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) }

/**
 * The first page's shape is a clock face. Its hands start at twelve and wind through the hours to
 * the time it is now, a little past it and back, like a clock being set. Touching the face winds
 * it once more.
 */
@Composable
fun WindingClock(modifier: Modifier = Modifier, size: Dp = 232.dp) {
    val level = rememberMotionLevel()
    var minute by remember { mutableIntStateOf(minuteOfDay() % 720) }
    // In minutes since twelve; the hour hand follows from it.
    val hands = remember { Animatable(if (level < MotionLevel.MEDIUM) minute.toFloat() else 0f) }
    val scope = rememberCoroutineScope()
    val wind = remember(level) { spring<Float>(dampingRatio = if (level == MotionLevel.HIGH) 0.62f else 0.85f, stiffness = 26f, visibilityThreshold = 0.05f) }
    LaunchedEffect(Unit) {
        if (level >= MotionLevel.MEDIUM) {
            delay(620)
            hands.animateTo(minute.toFloat(), wind)
        }
        while (isActive) {
            delay(1000)
            val now = minuteOfDay() % 720
            if (now != minute) {
                minute = now
                hands.animateTo(now.toFloat(), spring(0.5f, 300f))
            }
        }
    }
    val hour = colorScheme.onPrimaryContainer
    val long = colorScheme.primary
    val dot = colorScheme.tertiary
    MotionHeroShape(
        modifier.pointerInput(level) {
            if (level < MotionLevel.MEDIUM) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                scope.launch { hands.animateTo(hands.targetValue + 720f, wind) }
            }
        }.motionLean(),
        shapes = ClockShapes.Faces, size = size,
        colors = listOf(colorScheme.primaryContainer, colorScheme.primaryContainer),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            fun hand(turns: Float, length: Float, width: Float, color: Color) {
                val a = (turns * 2 * PI - PI / 2).toFloat()
                drawLine(color, center, center + Offset(cos(a), sin(a)) * (r * length), width, StrokeCap.Round)
            }
            hand(hands.value / 720f, 0.36f, r * 0.15f, hour)
            hand(hands.value / 60f, 0.58f, r * 0.11f, long)
            drawCircle(dot, r * 0.095f)
        }
    }
}

/** A bell that rings: it swings from its top, and each swing sends its sound out as two arcs. */
@Composable
fun RingingBell(modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val level = rememberMotionLevel()
    // 1 at the start of a ring, dying away to 0.
    val swing = remember { Animatable(0f) }
    val sound = remember { Animatable(1f) }
    LaunchedEffect(level) {
        if (!mayLoop(level)) return@LaunchedEffect
        delay(900)
        while (isActive) {
            launch { sound.snapTo(0f); sound.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
            swing.snapTo(1f)
            swing.animateTo(0f, tween(1400, easing = LinearEasing))
            delay(1500)
        }
    }
    val ink = colorScheme.onTertiaryContainer
    MotionHeroShape(modifier.motionLean(), shapes = BellShapes, size = size, colors = listOf(colorScheme.tertiaryContainer)) {
        MotionIcon(
            MotionSymbol("notifications", fill = 1f), null,
            Modifier.size(size * 0.44f)
                .drawBehind {
                    val out = sound.value
                    if (out >= 1f) return@drawBehind
                    val reach = lerp(this.size.width * 0.42f, this.size.width * 0.78f, out)
                    val box = Size(reach * 2f, reach * 2f)
                    val at = center - Offset(reach, reach)
                    val stroke = Stroke(lerp(6.dp.toPx(), 2.dp.toPx(), out), cap = StrokeCap.Round)
                    for (start in floatArrayOf(-28f, 152f)) drawArc(ink, start, 56f, false, at, box, alpha = (1f - out) * 0.8f, style = stroke)
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.1f)
                    rotationZ = swing.value * swing.value * 24f * sin(swing.value * 6f * 2f * PI.toFloat())
                },
            tint = ink, axes = MotionSymbolAxes(fill = 1f, opsz = 48f),
        )
    }
}

/**
 * What a full-screen alarm does, small: on a sleeping phone the alert at the top opens up until it
 * is the whole screen, rings there, and folds back.
 */
@Composable
fun WakingPhone(modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val level = rememberMotionLevel()
    val open = remember { Animatable(if (level < MotionLevel.MEDIUM) 1f else 0f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(level) {
        if (!mayLoop(level)) { open.snapTo(1f); return@LaunchedEffect }
        delay(1000)
        while (isActive) {
            open.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 170f))
            shake.snapTo(1f)
            shake.animateTo(0f, tween(1300, easing = LinearEasing))
            delay(1100)
            open.animateTo(0f, spring(dampingRatio = 1f, stiffness = 200f))
            delay(1000)
        }
    }
    val alertColor = colorScheme.primary
    val ink = colorScheme.onPrimary
    MotionHeroShape(modifier.motionLean(), shapes = PhoneShapes, size = size, colors = listOf(colorScheme.secondaryContainer)) {
        val phone = size * 0.62f
        val corner = phone * 0.16f
        val bezel = phone * 0.045f
        Box(
            Modifier.size(phone * 0.56f, phone)
                .graphicsLayer { rotationZ = shake.value * 5f * sin(shake.value * 9f * 2f * PI.toFloat()) }
                .clip(RoundedCornerShape(corner)).background(colorScheme.onSecondaryContainer).padding(bezel)
                .clip(RoundedCornerShape(corner - bezel)).background(colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.TopCenter,
        ) {
            // The alert, from a bar at the top to the whole screen. The icon is placed from the same
            // rectangle, so it can never hang out of it.
            fun alert(screen: Size, gap: Float): Rect {
                val o = open.value
                val inset = lerp(gap, 0f, o.coerceIn(0f, 1f))
                val h = lerp(screen.height * 0.18f, screen.height - inset, o).coerceIn(screen.height * 0.16f, screen.height)
                return Rect(inset, inset, screen.width - inset, inset + h)
            }
            Canvas(Modifier.fillMaxSize()) {
                val at = alert(this.size, 5.dp.toPx())
                val o = open.value.coerceIn(0f, 1f)
                drawRoundRect(alertColor, at.topLeft, at.size, CornerRadius(lerp(this.size.height * 0.09f, (corner - bezel).toPx(), o)))
                // Two buttons come up with the full screen.
                val shown = ((o - 0.6f) / 0.4f).coerceIn(0f, 1f)
                if (shown > 0f) {
                    val w = this.size.width * 0.36f
                    val bh = this.size.height * 0.11f
                    val y = this.size.height * 0.82f + (1f - shown) * bh
                    for (x in floatArrayOf(this.size.width * 0.1f, this.size.width * 0.54f))
                        drawRoundRect(ink, Offset(x, y), Size(w, bh), CornerRadius(bh / 2f), alpha = shown * 0.9f)
                }
            }
            MotionIcon(
                MotionSymbol("alarm", fill = 1f), null,
                Modifier.size(phone * 0.3f).graphicsLayer {
                    val screen = Size((phone * 0.56f - bezel * 2).toPx(), (phone - bezel * 2).toPx())
                    val at = alert(screen, 5.dp.toPx())
                    val o = open.value.coerceIn(0f, 1f)
                    val side = minOf(lerp(at.height * 0.72f, this.size.height, o), at.height * 0.72f)
                    val middle = (at.top + lerp(at.height / 2f, screen.height * 0.42f, o)).coerceIn(at.top + side * 0.6f, at.bottom - side * 0.6f)
                    translationY = middle - this.size.height / 2f
                    scaleX = side / this.size.height
                    scaleY = scaleX
                    rotationZ = shake.value * 16f * sin(shake.value * 9f * 2f * PI.toFloat())
                },
                tint = ink,
            )
        }
    }
}
