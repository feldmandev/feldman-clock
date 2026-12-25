package com.feldman.clock.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.feldman.motion.MotionLevel
import com.feldman.motion.rememberMotionLevel
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/** What the ringing shape is doing. */
enum class RingingState {
    /** Shaking like a bell, its sound spreading over the page. */
    Ringing,
    /** Asleep again: smaller, round and still. */
    Asleep,
    /** Over: it opens until it fills the page. */
    Over,
}

/** One ring: a shake, and the quiet after it. */
private const val BeatMillis = 1800

/** How long the sound of a ring travels, in beats. */
private const val WaveBeats = 3

private val RingShapes get() = ClockShapes.Faces

/**
 * The shape of something ringing: an alarm or a finished timer. It shakes twice a beat, turns into
 * the next shape as it does, and every shake sends its own outline out over the page as a wave of
 * sound. [content] rides on it and is there, readable, from the first frame.
 *
 * Give it a lower z-index than its siblings: the waves are drawn past its bounds.
 */
@Composable
fun RingingShape(
    state: RingingState, size: Dp, modifier: Modifier = Modifier,
    color: Color = colorScheme.primary, asleep: Color = colorScheme.secondaryContainer,
    content: @Composable BoxScope.() -> Unit,
) {
    val level = rememberMotionLevel()
    val lively = level >= MotionLevel.MEDIUM
    // Whole part: which beat; fraction: how far into it.
    val beat = remember { Animatable(0f) }
    val pop = remember { Animatable(if (lively) 0.72f else 1f) }
    // 0 ringing, 1 asleep or over.
    val rest = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    LaunchedEffect(lively) { pop.animateTo(1f, spring(0.45f, 320f)) }
    LaunchedEffect(lively, state) {
        if (state != RingingState.Ringing || !lively || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (isActive) beat.animateTo(floor(beat.value) + 1f, tween(((1f - beat.value % 1f) * BeatMillis).toInt().coerceAtLeast(1), easing = LinearEasing))
    }
    LaunchedEffect(state) {
        when (state) {
            RingingState.Ringing -> { rest.snapTo(0f); open.snapTo(0f) }
            RingingState.Asleep -> if (level == MotionLevel.NONE) rest.snapTo(1f) else rest.animateTo(1f, spring(if (lively) 0.55f else 1f, 260f))
            RingingState.Over -> if (level == MotionLevel.NONE) open.snapTo(1f) else open.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
    }
    val morphs = remember { RingShapes.indices.map { Morph(RingShapes[it], RingShapes[(it + 1) % RingShapes.size]) } }
    val face by animateColorAsState(if (state == RingingState.Asleep) asleep else color, tween(260), label = "ringFace")
    val path = remember { Path() }
    val matrix = remember { Matrix() }

    /** The outline [at] a beat, [scale] times its size, turned by [turn]. */
    fun DrawScope.outline(at: Float, scale: Float, turn: Float): Path {
        val index = floor(at).toInt().coerceAtLeast(0)
        // The change of shape is over with the shake.
        val t = ((at - index) / 0.34f).coerceAtMost(1f) - 1f
        path.rewind()
        morphs[index % morphs.size].toPath(t * t * (2.4f * t + 1.4f) + 1f, path.asAndroidPath())
        matrix.reset()
        matrix.translate(center.x, center.y)
        matrix.rotateZ(turn)
        matrix.scale(this.size.width * scale, this.size.height * scale)
        matrix.translate(-0.5f, -0.5f)
        path.transform(matrix)
        return path
    }

    /** Degrees off centre: quick at first, dying away by the middle of the beat. */
    fun shake(): Float {
        val t = beat.value % 1f
        val left = (1f - t / 0.52f).coerceIn(0f, 1f)
        return left * left * 9f * sin(t * 13f * 2f * PI.toFloat()) * (1f - rest.value).coerceIn(0f, 1f)
    }
    Box(
        modifier.size(size).drawBehind {
            val now = beat.value
            val quiet = (1f - rest.value).coerceIn(0f, 1f) * (1f - open.value)
            if (lively && quiet > 0f) for (k in 0 until WaveBeats) {
                val from = floor(now) - k
                if (from < 0f) continue
                val age = (now - from) / WaveBeats
                // Out quickly, then slower, thinning as it goes.
                val reach = 1f - (1f - age) * (1f - age)
                drawPath(outline(from + 1f, lerp(1f, 2.7f, reach), from * 40f + age * 30f), color, alpha = 0.24f * (1f - age) * (1f - age) * quiet)
            }
            val left = (1f - (now % 1f) / 0.52f).coerceIn(0f, 1f)
            val beating = 1f + 0.05f * left * quiet
            val turn = now * 40f + shake()
            val s = pop.value * beating * lerp(1f, 0.86f, rest.value) * lerp(1f, 4.6f, open.value)
            drawPath(outline(now, s, turn), face)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).graphicsLayer {
            rotationZ = shake() * 0.5f
            val s = lerp(1f, 0.86f, rest.value)
            scaleX = s
            scaleY = s
        }, contentAlignment = Alignment.Center, content = content)
    }
}
