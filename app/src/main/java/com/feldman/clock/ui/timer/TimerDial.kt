package com.feldman.clock.ui.timer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.feldman.motion.MotionLevel
import com.feldman.motion.rememberMotionLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A change of level this big was not the time passing: something was poured in or out. */
private const val Poured = 0.02f

/**
 * The time left, as something liquid in a rounded glass. It drains as the time goes and moves a
 * little while the timer runs, slops when the timer starts or stops, and more time is poured in
 * from the top. Paused, it goes pale and lies still.
 *
 * @param fraction what is left, 0 to 1.
 * @param fresh it was just made: the glass fills when it is first shown.
 * @param pulse changes once for every beat to be felt, such as each of the last seconds.
 * @param content what is on the glass, given the ink to use. It is drawn twice, dry and under the surface.
 */
@Composable
fun TimerDial(
    fraction: Float, running: Boolean, shape: RoundedPolygon, size: Dp, modifier: Modifier = Modifier,
    fresh: Boolean = false, pulse: Int = 0, glass: Color = colorScheme.surface, content: @Composable BoxScope.(Color) -> Unit,
) {
    val level = rememberMotionLevel()
    val lively = level >= MotionLevel.MEDIUM
    // Added to the true level and dying away, so that the level itself is never late.
    val poured = remember { Animatable(if (fresh && lively) -fraction else 0f) }
    val seen = remember { floatArrayOf(fraction, 0f) }
    // 1 as the stream starts, 0 when it is over.
    val stream = remember { Animatable(0f) }
    val slosh = remember { Animatable(0f) }
    val beat = remember { Animatable(0f) }
    var phase by remember { mutableFloatStateOf(0f) }

    val change = fraction - seen[0]
    seen[0] = fraction
    var pours by remember { mutableIntStateOf(0) }
    if (abs(change) > Poured && level != MotionLevel.NONE) {
        seen[1] += change
        pours++
    }
    LaunchedEffect(pours) {
        if (pours == 0) {
            if (fresh && lively) { launch { stream.snapTo(1f); stream.animateTo(0f, tween(900)) }; poured.animateTo(0f, spring(0.62f, 45f)) }
            return@LaunchedEffect
        }
        val by = seen[1]
        seen[1] = 0f
        poured.snapTo(poured.value - by)
        if (by > 0f && lively) launch { stream.snapTo(1f); stream.animateTo(0f, tween(620)) }
        poured.animateTo(0f, if (lively) spring(0.5f, 170f) else tween(200))
    }
    var ran by remember { mutableStateOf(running) }
    LaunchedEffect(running) {
        if (!lively || ran == running) return@LaunchedEffect
        ran = running
        slosh.animateTo(0f, spring(0.16f, 90f), initialVelocity = if (running) 9f else -9f)
    }
    LaunchedEffect(pulse) {
        if (pulse == 0 || !lively) return@LaunchedEffect
        beat.snapTo(1f)
        beat.animateTo(0f, spring(0.4f, 300f))
    }
    val moving = running && lively
    LaunchedEffect(moving) {
        if (!moving || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        var before = withFrameNanos { it }
        while (isActive) withFrameNanos { phase += (it - before) / 1e9f; before = it }
    }
    val swell by animateFloatAsState(if (moving) 1f else 0f, tween(500), label = "swell")
    val liquid by animateColorAsState(if (running) colorScheme.primary else colorScheme.primaryContainer, tween(160), label = "liquid")
    val under by animateColorAsState(if (running) colorScheme.onPrimary else colorScheme.onPrimaryContainer, tween(60, 50), label = "underInk")

    val outline = remember(shape) { Path() }
    val surface = remember { Path() }
    val matrix = remember { Matrix() }

    fun DrawScope.glassPath(): Path {
        outline.rewind()
        shape.toPath(outline.asAndroidPath())
        matrix.reset()
        matrix.scale(this.size.width, this.size.height)
        outline.transform(matrix)
        return outline
    }

    /** Everything under the surface, [shift] of a wave along. */
    fun DrawScope.liquidPath(shift: Float): Path {
        val w = this.size.width
        val h = this.size.height
        val now = (fraction + poured.value).coerceIn(0f, 1.06f)
        val top = h * (1f - now)
        val wave = h * 0.016f * swell
        val lean = slosh.value * h * 0.11f
        surface.rewind()
        surface.moveTo(0f, h)
        for (i in 0..24) {
            val x = i / 24f
            surface.lineTo(w * x, top + lean * (x - 0.5f) * 2f + wave * sin((x * 1.6f + phase * 0.55f + shift) * 2f * PI.toFloat()))
        }
        surface.lineTo(w, h)
        surface.close()
        return surface
    }
    Box(
        modifier.size(size).graphicsLayer {
            val s = 1f + beat.value * 0.05f
            scaleX = s
            scaleY = s
        }.drawBehind {
            val glassPath = glassPath()
            drawPath(glassPath, glass)
            clipPath(glassPath) {
                drawPath(liquidPath(0.42f), liquid, alpha = 0.3f * maxOf(swell, abs(slosh.value).coerceAtMost(1f)))
                if (stream.value > 0f) {
                    // Falls in, then thins out and follows itself down.
                    val t = 1f - stream.value
                    val width = this.size.width * 0.11f * (1f - t * t)
                    val head = (t / 0.3f).coerceAtMost(1f) * this.size.height
                    val tail = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f) * this.size.height
                    drawRoundRect(liquid, Offset(center.x - width / 2f, tail), Size(width, (head - tail).coerceAtLeast(0f)), CornerRadius(width / 2f))
                }
                drawPath(liquidPath(0f), liquid)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { content(colorScheme.onSurface) }
        Box(
            Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent { clipPath(liquidPath(0f)) { this@drawWithContent.drawContent() } },
            contentAlignment = Alignment.Center,
        ) {
            // Dry ink is still there around the edge of every letter; the glass hides it.
            Box(Modifier.matchParentSize().drawBehind { drawPath(glassPath(), liquid) })
            content(under)
        }
    }
}
