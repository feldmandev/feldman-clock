package com.feldman.clock.ui.clock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.toPath
import com.feldman.clock.ui.components.ClockShapes
import com.feldman.motion.MotionLevel
import com.feldman.motion.rememberMotionLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Day = Color(0xFF8CC4FF)
private val Dusk = Color(0xFFFFA978)
private val Night = Color(0xFF1E2B5C)
private val Sun = Color(0xFFFFD257)
private val Moon = Color(0xFFF3EFDC)
private val DayGround = Color(0xFF4E8F6A)
private val NightGround = Color(0xFF101A3C)

/**
 * The sky over a city at [hour] (0 to 24): the sun going over by day and the moon by night, so that
 * whether it is a good time to call can be seen without reading. When it is first shown, it comes up
 * to where it is now.
 */
@Composable
fun CitySky(hour: Float, modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val level = rememberMotionLevel()
    // How far the sun or moon still is from its place, in hours.
    val behind = remember { Animatable(if (level >= MotionLevel.MEDIUM) 3.5f else 0f) }
    LaunchedEffect(Unit) { behind.animateTo(0f, spring(0.7f, 40f)) }
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    Canvas(modifier.size(size)) {
        val now = (hour - behind.value + 24f) % 24f
        val byDay = now in 6f..18f
        // 0 at the horizon it rises over, 1 at the other.
        val way = (if (byDay) now - 6f else (now + 6f) % 24f) / 12f
        val light = ((cos((now - 12f) / 12f * PI.toFloat()) + 0.25f) / 0.6f).coerceIn(0f, 1f)
        val glow = (1f - minOf(abs(now - 6f), abs(now - 18f)) / 1.6f).coerceIn(0f, 1f)
        val sky = lerp(lerp(Night, Day, light), Dusk, glow * 0.75f)
        path.rewind()
        ClockShapes.Cookie.toPath(path.asAndroidPath())
        matrix.reset()
        matrix.scale(this.size.width, this.size.height)
        path.transform(matrix)
        val w = this.size.width
        val h = this.size.height
        clipPath(path) {
            drawRect(sky)
            if (light < 0.5f) for ((x, y) in Stars) drawCircle(Moon, w * 0.016f, Offset(w * x, h * y), alpha = 1f - light * 2f)
            val a = PI.toFloat() * (1f - way)
            val at = Offset(w * (0.5f + 0.34f * cos(a)), h * (0.74f - 0.46f * sin(a)))
            if (byDay) {
                drawCircle(Sun, w * 0.19f, at, alpha = 0.35f)
                drawCircle(Sun, w * 0.125f, at)
            } else {
                drawCircle(Moon, w * 0.125f, at)
                // The dark side, in the sky's own colour.
                drawCircle(sky, w * 0.105f, at + Offset(w * 0.065f, -h * 0.03f))
            }
            drawOval(lerp(NightGround, DayGround, light), Offset(-w * 0.2f, h * 0.72f), Size(w * 1.4f, h * 0.7f))
        }
    }
}

private val Stars = listOf(0.24f to 0.3f, 0.74f to 0.24f, 0.52f to 0.16f, 0.82f to 0.46f, 0.17f to 0.52f)
