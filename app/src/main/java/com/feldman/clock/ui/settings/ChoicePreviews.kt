package com.feldman.clock.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.feldman.clock.core.data.DataModel.ClockStyle
import com.feldman.clock.core.data.DataModel.StandbyPageLayout
import com.feldman.clock.ui.components.clockDigits
import com.feldman.motion.MotionLevel
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a choice looks like, small, on its button. They all move a little as they are picked. */

private val PreviewDigits by lazy { clockDigits(800, 62f) }
private val TallDigits by lazy { clockDigits(700, 40f) }

@Composable
private fun Digits(text: String, size: TextUnit, ink: Color, modifier: Modifier = Modifier, family: FontFamily = PreviewDigits) = Text(
    text, modifier, color = ink, maxLines = 1, softWrap = false,
    style = TextStyle(fontFamily = family, fontSize = size, lineHeight = size * 0.84f, textDirection = TextDirection.Ltr, fontFeatureSettings = "tnum", platformStyle = PlatformTextStyle(includeFontPadding = false)),
)

@Composable
internal fun ClockStylePreview(style: ClockStyle, ink: Color, chosen: () -> Float) {
    val now = remember { LocalTime.now() }
    val minute = "%02d".format(now.minute)
    when (style) {
        // A big hour with the minutes over AM or PM; the parts spring together as the clock is picked.
        ClockStyle.DIGITAL_SPLIT_12 -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            Digits("%02d".format((now.hour + 11) % 12 + 1), 50.sp, ink, Modifier.graphicsLayer { translationX = -3.dp.toPx() * (1f - chosen()) }, TallDigits)
            Column(Modifier.graphicsLayer { translationX = 3.dp.toPx() * (1f - chosen()) }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                Digits(minute, 25.sp, ink)
                Box(Modifier.clip(CircleShape).background(ink.copy(alpha = 0.24f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                    Digits(if (now.hour < 12) "AM" else "PM", 11.sp, ink)
                }
            }
        }
        ClockStyle.DIGITAL_SPLIT_24 -> Row(verticalAlignment = Alignment.CenterVertically) {
            Digits("%02d".format(now.hour), 36.sp, ink, Modifier.graphicsLayer { translationX = -2.dp.toPx() * (1f - chosen()) })
            Digits(minute, 36.sp, ink, Modifier.graphicsLayer { translationX = 2.dp.toPx() * (1f - chosen()); alpha = 0.72f })
        }
        // The hands go once round to the time.
        else -> Canvas(Modifier.size(80.dp)) {
            val r = size.minDimension / 2f
            fun at(turn: Float, length: Float) = center + Offset(sin(turn * 2 * PI).toFloat(), -cos(turn * 2 * PI).toFloat()) * (r * length)
            repeat(12) { drawCircle(ink, if (it % 3 == 0) 3.dp.toPx() else 1.6.dp.toPx(), at(it / 12f, 0.9f), alpha = if (it % 3 == 0) 1f else 0.6f) }
            val spin = chosen()
            val minutes = now.minute / 60f
            drawLine(ink, center, at((now.hour % 12 + minutes) / 12f + spin, 0.42f), 6.dp.toPx(), StrokeCap.Round)
            drawLine(ink, center, at(minutes + spin, 0.66f), 4.dp.toPx(), StrokeCap.Round, alpha = 0.8f)
        }
    }
}

/** Pages that slide past one after another, or two halves next to each other. */
@Composable
internal fun LayoutPreview(layout: StandbyPageLayout, ink: Color, chosen: () -> Float) = Canvas(Modifier.size(64.dp, 34.dp)) {
    val corner = CornerRadius(9.dp.toPx())
    val gap = 4.dp.toPx()
    val on = chosen()
    if (layout == StandbyPageLayout.PAGER) {
        // The next page peeks in further once pages are what was picked.
        val side = lerp(6.dp.toPx(), 11.dp.toPx(), on)
        val small = size.height * 0.68f
        drawRoundRect(ink, Offset(0f, (size.height - small) / 2f), Size(side, small), CornerRadius(side / 2f), alpha = 0.55f)
        drawRoundRect(ink, Offset(side + gap, 0f), Size(size.width - 2 * (side + gap), size.height), corner)
        drawRoundRect(ink, Offset(size.width - side, (size.height - small) / 2f), Size(side, small), CornerRadius(side / 2f), alpha = 0.55f)
    } else {
        val half = (size.width - lerp(0f, gap, on.coerceIn(0f, 1f)) - gap / 2f) / 2f
        drawRoundRect(ink, Offset.Zero, Size(half, size.height), corner)
        drawRoundRect(ink, Offset(size.width - half, 0f), Size(half, size.height), corner, alpha = 0.6f)
    }
}

private val WidthDigits by lazy { listOf(100f, 45f, 90f, 151f).map { clockDigits(700, it) } }

/** Digits as narrow or wide as the choice makes them; the first choice fits them to the space. */
@Composable
internal fun WidthPreview(index: Int, ink: Color, chosen: () -> Float) {
    if (index == 0) com.feldman.motion.MotionIcon(com.feldman.motion.MotionSymbol("fit_width", 1f), null, Modifier.size(30.dp).graphicsLayer { scaleX = 1f + 0.2f * chosen() }, tint = ink)
    else Digits("12", 30.sp, ink, Modifier.graphicsLayer { val s = 1f + 0.12f * chosen(); scaleX = s; scaleY = s }, WidthDigits[index])
}

/** A ball and the trail it leaves: none, short, long, and one that bounces. */
@Composable
internal fun MotionLevelPreview(level: MotionLevel, ink: Color, chosen: () -> Float) = Canvas(Modifier.size(46.dp, 30.dp)) {
    val on = chosen()
    val ball = 7.dp.toPx()
    val steps = MotionLevel.entries.filter { it <= level }.size - 1
    val end = Offset(if (steps == 0) center.x else size.width - ball, center.y)
    val length = (size.width - 2 * ball) * steps / 3f
    repeat(steps * 2) {
        val back = (it + 1f) / (steps * 2)
        val lift = if (steps == 3) -kotlin.math.abs(sin(back * PI).toFloat()) * 9.dp.toPx() * on else 0f
        drawCircle(ink, ball * (1f - 0.62f * back), end + Offset(-length * back, lift), alpha = 0.55f * (1f - 0.7f * back))
    }
    drawCircle(ink, ball * (1f + 0.12f * on), end)
}

/** The colour a part has now. */
@Composable
internal fun ColorDot(color: Color, ring: Color, chosen: () -> Float) {
    val fill by animateColorAsState(color, label = "partColor")
    Canvas(Modifier.size(40.dp)) {
        val r = lerp(13.dp.toPx(), 16.dp.toPx(), chosen())
        drawCircle(ring, r + 3.dp.toPx())
        drawCircle(fill, r)
    }
}
