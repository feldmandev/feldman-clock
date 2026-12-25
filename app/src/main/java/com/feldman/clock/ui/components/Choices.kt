package com.feldman.clock.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSymbol
import com.feldman.motion.rememberMotionLevel

/**
 * One choice out of a few, standing on the page: a round button for every option, all of them in
 * sight and none cut off, with its name under it. The chosen one is wider and saturated, and
 * [drawing] is told how far into being chosen it is, so what it shows can move as it is picked.
 *
 * Not for inside a card: a row of buttons in a box is a box in a box.
 */
@Composable
fun Choices(
    options: List<String>, selected: Int, onSelected: (Int) -> Unit, modifier: Modifier = Modifier, height: Dp = 72.dp,
    drawing: @Composable (index: Int, ink: Color, chosen: () -> Float) -> Unit,
) {
    val level = rememberMotionLevel()
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        options.forEachIndexed { index, name ->
            val on = index == selected
            val chosen = animateFloatAsState(
                if (on) 1f else 0f, if (level == MotionLevel.NONE) snap() else spring(if (level >= MotionLevel.MEDIUM) 0.55f else 1f, 320f), label = "chosen",
            )
            val ink by animateColorAsState(if (on) colorScheme.onPrimary else colorScheme.onSecondaryContainer, label = "choiceInk")
            Column(Modifier.weight(1f + 0.24f * chosen.value.coerceAtLeast(0f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(
                    if (on) colorScheme.primary else keyColor(),
                    Modifier.fillMaxWidth().height(height).semantics { contentDescription = name; this.selected = on },
                    onClick = { onSelected(index) }, role = Role.RadioButton,
                ) { drawing(index, ink) { chosen.value } }
                Text(
                    name, Modifier.clickable(null, null) { onSelected(index) }.clearAndSetSemantics {},
                    style = typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                    color = if (on) colorScheme.primary else colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** [Choices] that are told apart by an icon. It fills in and pops as its option is picked. */
@Composable
fun IconChoices(options: List<Pair<String, String>>, selected: Int, onSelected: (Int) -> Unit, modifier: Modifier = Modifier) =
    Choices(options.map { it.first }, selected, onSelected, modifier) { index, ink, chosen ->
        MotionIcon(MotionSymbol(options[index].second, if (index == selected) 1f else 0f), null, Modifier.size(30.dp).graphicsLayer {
            val s = 1f + 0.14f * chosen()
            scaleX = s
            scaleY = s
        }, tint = ink)
    }

/** The colours of the wallpaper, a choice like any other colour and too important for a dot among them. */
@Composable
fun WallpaperChoice(on: Boolean, onClick: () -> Unit) {
    val ink by animateColorAsState(if (on) colorScheme.onPrimary else colorScheme.onSecondaryContainer, label = "wallpaperInk")
    Tile(if (on) colorScheme.primary else keyColor(), Modifier.fillMaxWidth().padding(vertical = 4.dp).height(64.dp).semantics { selected = on }, onClick, role = Role.RadioButton) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MotionIcon(MotionSymbol(if (on) "check" else "wallpaper", 1f), null, Modifier.size(26.dp), tint = ink)
            Text("From wallpaper", style = typography.titleMedium, color = ink)
        }
    }
}

/** Every colour at once, in even columns as wide as the page. The chosen one turns from a circle into a cookie. */
@Composable
fun ColorChoices(colors: List<Color>, selected: Int, onSelected: (Int) -> Unit, modifier: Modifier = Modifier, names: List<String>? = null) =
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // As few rows as the width allows, and all of them about as long.
        val fitting = (maxWidth / 52.dp).toInt().coerceAtLeast(1)
        val rows = (colors.size + fitting - 1) / fitting
        val columns = (colors.size + rows - 1) / rows
        Column(Modifier.widthIn(max = 72.dp * columns).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            colors.indices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { index ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Swatch(colors[index], index == selected, names?.getOrNull(index) ?: "${index + 1}") { onSelected(index) }
                        }
                    }
                    if (row.size < columns) Box(Modifier.weight((columns - row.size).toFloat()))
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val SwatchMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

@Composable
private fun Swatch(color: Color, on: Boolean, name: String, onClick: () -> Unit) {
    val level = rememberMotionLevel()
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val spec = if (level == MotionLevel.NONE) snap<Float>() else spring(if (level >= MotionLevel.MEDIUM) 0.5f else 1f, Spring.StiffnessMediumLow)
    val chosen = animateFloatAsState(if (on) 1f else 0f, spec, label = "swatch")
    val press = animateFloatAsState(if (pressed) 1f else 0f, spec, label = "swatchPress")
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    Box(Modifier.size(50.dp).selectable(on, source, null, role = Role.RadioButton) {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        onClick()
    }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().graphicsLayer {
            val s = lerp(0.88f, 1.06f, chosen.value) - 0.1f * press.value
            scaleX = s
            scaleY = s
            rotationZ = 80f * chosen.value
        }) {
            path.rewind()
            SwatchMorph.toPath(chosen.value.coerceIn(0f, 1f), path.asAndroidPath())
            matrix.reset()
            matrix.scale(size.width, size.height)
            path.transform(matrix)
            drawPath(path, color)
        }
        MotionIcon(MotionSymbol("check", 1f), null, Modifier.size(26.dp).graphicsLayer {
            alpha = chosen.value.coerceIn(0f, 1f)
            scaleX = chosen.value
            scaleY = chosen.value
        }, tint = if (color.luminance() > 0.3f) Color.Black else Color.White)
    }
}
