package com.feldman.clock.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSymbol
import com.feldman.motion.rememberMotionLevel
import kotlin.math.roundToInt

/** A button of a top bar. [turns] gives its icon a quarter turn when it is pressed, for a cog. */
class BarAction(val icon: String, val label: String, val visible: Boolean = true, val turns: Boolean = false, val onClick: () -> Unit)

private val BarButton = 56.dp
private val BarRow = 72.dp
private val TitleSize = 44.dp

/** The title's font from narrow to wide, in a few steps, so that stretching it does not build a font every frame. */
private val TitleFonts: List<FontFamily> by lazy { List(12) { clockDigits(850, 62f + 5f * it) } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberBarScroll(): TopAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

/**
 * The top of every page: its name, as large as a heading of a poster, straight on the page's own
 * colour, with the buttons beside it. On a page that is gone back from, the name stands under the
 * button; scrolling the page slides it up next to that and makes it smaller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTopBar(
    title: String, onBack: (() -> Unit)?, scroll: TopAppBarScrollBehavior?, actions: List<BarAction> = emptyList(),
    backColor: Color = colorScheme.secondaryContainer, backInk: Color = colorScheme.onSecondaryContainer,
) {
    val density = LocalDensity.current
    val level = rememberMotionLevel()
    // On a phone on its side the page needs the height more.
    val low = LocalConfiguration.current.screenHeightDp < 480
    val expanded = when {
        low -> BarRow
        onBack != null -> 148.dp
        else -> 108.dp
    }
    val limit = with(density) { (BarRow - expanded).toPx() }
    SideEffect { scroll?.state?.let { if (it.heightOffsetLimit != limit) it.heightOffsetLimit = limit } }

    // Every page's name arrives narrow and takes its width.
    var seen by rememberSaveable { mutableIntStateOf(0) }
    val wide = remember { Animatable(if (seen > 0 || level < MotionLevel.MEDIUM) 1f else 0f) }
    LaunchedEffect(Unit) {
        seen = 1
        wide.animateTo(1f, spring(0.5f, 260f))
    }
    val page = colorScheme.background
    val size = with(density) { TitleSize.toSp() }
    val style = TextStyle(fontFamily = TitleFonts.last(), fontSize = size, lineHeight = size, platformStyle = PlatformTextStyle(includeFontPadding = false))
    val measurer = rememberTextMeasurer(2)
    val natural = remember(title, size) { measurer.measure(title, style, softWrap = false, maxLines = 1).size.width }

    Layout(
        modifier = Modifier.fillMaxWidth().drawBehind {
            // What scrolls under the bar fades into the page's colour.
            val shown = if (low) 1f else scroll?.state?.collapsedFraction ?: 0f
            if (shown > 0f) {
                val fade = 20.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)), this.size.height, this.size.height + fade), Offset(0f, this.size.height), Size(this.size.width, fade), shown)
            }
        }.windowInsetsPadding(TopAppBarDefaults.windowInsets).padding(horizontal = 12.dp),
        content = {
            Box { if (onBack != null) BarButton(BarAction("arrow_back", "Back", onClick = onBack), backColor, backInk) }
            Text(title, Modifier.semantics { heading() }, color = colorScheme.primary, softWrap = false, maxLines = 1,
                style = style.copy(fontFamily = TitleFonts[(wide.value * TitleFonts.lastIndex).roundToInt().coerceIn(0, TitleFonts.lastIndex)]))
            Row {
                actions.forEach { action ->
                    AnimatedVisibility(action.visible, enter = fadeIn() + expandHorizontally(clip = false), exit = fadeOut() + shrinkHorizontally(clip = false)) {
                        BarButton(action, colorScheme.secondaryContainer, colorScheme.onSecondaryContainer,
                            Modifier.padding(end = if (action == actions.last()) 0.dp else TileGap))
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val loose = Constraints()
        val back = measurables[0].measure(loose)
        val name = measurables[1].measure(loose)
        val buttons = measurables[2].measure(loose)
        val row = BarRow.roundToPx()
        val full = expanded.roundToPx()
        val closed = if (low) 1f else (scroll?.state?.collapsedFraction ?: 0f)
        val height = lerp(full, row, closed)
        val inset = 12.dp.roundToPx()
        val end = constraints.maxWidth - if (buttons.width > 0) buttons.width + inset else inset
        // Where the name starts and how much of it there is room for, open and closed.
        val openX = inset
        val closedX = if (onBack != null) back.width + inset + 4.dp.roundToPx() else inset
        val openRoom = (if (onBack != null) constraints.maxWidth - inset else end) - openX
        val scale = lerp((openRoom / natural.toFloat()).coerceAtMost(1f), ((end - closedX) / natural.toFloat()).coerceAtMost(if (onBack != null) 0.6f else 0.72f), closed)
        val x = lerp(openX, closedX, closed)
        val buttonsY = if (onBack != null) row / 2 else lerp(full - 44.dp.roundToPx(), row / 2, closed)
        val nameY = if (onBack != null) lerp(full - 38.dp.roundToPx(), row / 2, closed) else buttonsY
        layout(constraints.maxWidth, height) {
            back.placeRelative(0, row / 2 - back.height / 2)
            buttons.placeRelative(constraints.maxWidth - buttons.width, buttonsY - buttons.height / 2)
            name.placeRelativeWithLayer(x, nameY - name.height / 2) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (layoutDirection == LayoutDirection.Rtl) 1f else 0f, 0.5f)
            }
        }
    }
}

@Composable
private fun BarButton(action: BarAction, color: Color, ink: Color, modifier: Modifier = Modifier) {
    var presses by remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(0f) }
    val level = rememberMotionLevel()
    LaunchedEffect(presses) {
        if (presses == 0 || level < MotionLevel.LOW) return@LaunchedEffect
        turn.snapTo(0f)
        turn.animateTo(90f, spring(0.55f, 300f))
    }
    Tile(color, modifier.size(BarButton).semantics { contentDescription = action.label }, onClick = {
        if (action.turns) presses++
        action.onClick()
    }) {
        MotionIcon(MotionSymbol(action.icon, 1f), null, Modifier.size(26.dp).graphicsLayer { rotationZ = turn.value }, tint = ink)
    }
}
