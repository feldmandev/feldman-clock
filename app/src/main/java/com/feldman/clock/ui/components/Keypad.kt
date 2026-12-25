package com.feldman.clock.ui.components

import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.feldman.clock.R
import com.feldman.motion.MotionExpandState
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionRollingText
import com.feldman.motion.MotionSymbol
import com.feldman.motion.rememberMotionLevel
import java.text.DateFormatSymbols

/** Space between buttons next to each other. */
val TileGap = 8.dp

/** A dialog's corners, the space inside them, and so what is left for a corner that nests in one. */
val DialogCorner = 52.dp
val DialogPadding = 12.dp
val NestedCorner = DialogCorner - DialogPadding

/** Whether what is drawn lies on a [ClockDialog], which has a colour of its own. */
internal val LocalOnDialog = staticCompositionLocalOf { false }

/** A dialog's colour: clearly the theme's, and nothing like the page it covers. */
@Composable
fun dialogColor(): Color = colorScheme.run { if (surface.luminance() > 0.5f) lerp(primaryContainer, primary, 0.06f) else lerp(primaryContainer, surface, 0.3f) }

/** A key, or a button beside the main one. On a dialog these are cut out of its colour down to the page's. */
@Composable
fun keyColor(): Color = colorScheme.run {
    val light = surface.luminance() > 0.5f
    if (LocalOnDialog.current) (if (light) surfaceContainerLowest else surfaceContainerLow) else lerp(secondaryContainer, secondary, if (light) 0.22f else 0.14f)
}

/** Round to the full, or up to [cap], less [squeeze] of it. */
private class PillShape(private val squeeze: Float, private val cap: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = minOf(size.minDimension / 2f, with(density) { if (cap == Dp.Infinity) Float.MAX_VALUE else cap.toPx() })
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(radius * (1f - squeeze))))
    }
}

/**
 * A button of a keypad, a list of choices or a bar, or a display among them: fully round. Held down
 * it squares up a little under the finger, and what is on it grows.
 */
@Composable
fun Tile(
    color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, enabled: Boolean = true, role: Role = Role.Button,
    cap: Dp = Dp.Infinity, content: @Composable BoxScope.() -> Unit,
) {
    val level = rememberMotionLevel()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val press by animateFloatAsState(
        if (pressed) 1f else 0f, if (level == MotionLevel.NONE) snap() else spring(if (level >= MotionLevel.MEDIUM) 0.5f else 1f, if (pressed) 900f else 380f), label = "tilePress",
    )
    val fill by animateColorAsState(color, label = "tile")
    Box(
        modifier.clip(PillShape((press * 0.42f).coerceIn(0f, 0.6f), cap)).background(fill)
            .then(if (onClick == null) Modifier else Modifier.clickable(source, ripple(), enabled, role = role) {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().graphicsLayer {
            val s = if (level >= MotionLevel.LOW) 1f + 0.14f * press else 1f
            scaleX = s
            scaleY = s
            alpha = if (enabled) 1f else 0.5f
        }, contentAlignment = Alignment.Center, content = content)
    }
}

/** Heights of the display and of a row of keys that leave the whole dialog on the screen. */
private class KeypadSizes(val low: Boolean, val display: Dp, val key: Dp)

@Composable
private fun keypadSizes(): KeypadSizes {
    val tall = LocalConfiguration.current.screenHeightDp.dp
    if (tall < 480.dp) return KeypadSizes(true, 0.dp, ((tall - 188.dp) / 4f).coerceIn(44.dp, 72.dp))
    val display = if (tall < 700.dp) 88.dp else 112.dp
    return KeypadSizes(false, display, ((tall - 260.dp - display) / 4f).coerceIn(48.dp, 80.dp))
}

/** A display over the keys that fill it, one block. On a phone on its side they stand next to each other. */
@Composable
internal fun KeypadBlock(
    canType: Boolean, canDelete: Boolean, onType: (String) -> Unit, onDelete: () -> Unit,
    display: @Composable (Modifier) -> Unit,
) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    // Numbers, and the keys that type them, run from left to right in every language.
    val sizes = keypadSizes()
    val keys = @Composable { modifier: Modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(TileGap)) {
            listOf("123", "456", "789", "").forEachIndexed { row, digits ->
                Row(Modifier.height(sizes.key), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    if (digits.isNotEmpty()) digits.forEachIndexed { i, digit ->
                        DigitKey(digit.toString(), canType, Modifier.weight(1f), onType)
                    } else {
                        DigitKey("00", canType, Modifier.weight(1f), onType)
                        DigitKey("0", canType, Modifier.weight(1f), onType)
                        val name = stringResource(R.string.key_delete)
                        Tile(if (canDelete) colorScheme.tertiaryContainer else keyColor(), Modifier.weight(1f).height(sizes.key).semantics { contentDescription = name },
                            onClick = onDelete, enabled = canDelete) {
                            MotionIcon(MotionSymbol("backspace", 1f), null, Modifier.size(28.dp), tint = if (canDelete) colorScheme.onTertiaryContainer else colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
    if (sizes.low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        display(Modifier.weight(1f).height(sizes.key * 4 + TileGap * 3))
        keys(Modifier.weight(1f))
    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TileGap)) {
        display(Modifier.fillMaxWidth().height(sizes.display))
        keys(Modifier.fillMaxWidth())
    }
}

@Composable
private fun DigitKey(text: String, enabled: Boolean, modifier: Modifier, onType: (String) -> Unit) =
    Tile(keyColor(), modifier.height(keypadSizes().key), onClick = { onType(text) }, enabled = enabled) {
        Text(text, style = numberStyle(34.dp), color = colorScheme.onSurface)
    }

/** The clock's digits at a height that ignores the font size setting, for a place with a size of its own. */
@Composable
private fun numberStyle(size: Dp, weight: Int = 620): TextStyle {
    val font = with(LocalDensity.current) { size.toSp() }
    val family = remember(weight) { clockDigits(weight, 90f) }
    return TextStyle(fontFamily = family, fontSize = font, lineHeight = font, fontFeatureSettings = "tnum", platformStyle = PlatformTextStyle(includeFontPadding = false))
}

private const val DurationDigits = 6

/**
 * The length of a new timer, typed the way a microwave takes it: every digit comes in at the
 * seconds and pushes the others along from tile to tile, and a unit lights up once it has one.
 */
@Composable
fun DurationDialog(title: String, confirm: String, onDismiss: () -> Unit, onConfirm: (millis: Long) -> Unit, expandFrom: MotionExpandState? = null) {
    var typed by rememberSaveable { mutableStateOf("") }
    val all = typed.padStart(DurationDigits, '0')
    val millis = (all.take(2).toLong() * 3600 + all.substring(2, 4).toLong() * 60 + all.takeLast(2).toLong()) * 1000
    ClockDialog(onDismiss, if (keypadSizes().low) null else title, confirm, enabled = millis > 0, onConfirm = { onConfirm(millis) }, expandFrom = expandFrom,
        maxWidth = if (keypadSizes().low) 640.dp else 440.dp) {
        KeypadBlock(
            // Zeros in front of everything mean nothing.
            canType = typed.length < DurationDigits, onType = { typed = (typed + it).trimStart('0').take(DurationDigits) },
            canDelete = typed.isNotEmpty(), onDelete = { typed = typed.dropLast(1) },
        ) { TypedDuration(typed, it) }
    }
}

@Composable
private fun TypedDuration(typed: String, modifier: Modifier) = BoxWithConstraints(
    modifier.clearAndSetSemantics { contentDescription = typed.padStart(DurationDigits, '0').chunked(2).joinToString(":") }, contentAlignment = Alignment.CenterStart,
) {
    val level = rememberMotionLevel()
    val lively = level >= MotionLevel.MEDIUM
    val tile = (maxWidth - TileGap * 2) / 3
    val size = minOf(tile * 0.48f, maxHeight * 0.62f)
    val digit = size * 0.6f
    val style = numberStyle(size)
    // Two digits and their unit, together in the middle of the tile.
    val unit = size * 0.42f
    fun place(slot: Int) = (tile + TileGap) * (slot / 2) + (tile - digit * 2 - unit) / 2 + digit * (slot % 2)
    Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        for (u in 0..2) {
            val lit = typed.length > (2 - u) * 2
            Tile(if (lit) colorScheme.primary else keyColor(), Modifier.weight(1f).height(this@BoxWithConstraints.maxHeight), cap = NestedCorner) {
                val ink by animateColorAsState(if (lit) colorScheme.onPrimary else colorScheme.onSurface.copy(alpha = 0.7f), label = "unit")
                Row(Modifier.width(digit * 2 + unit)) {
                    Text("00", Modifier.width(digit * 2).alignByBaseline().graphicsLayer { alpha = 0f }, style = style, softWrap = false)
                    Text("hms"[u].toString(), Modifier.alignByBaseline().padding(start = 4.dp), color = ink, softWrap = false, overflow = TextOverflow.Visible,
                        style = typography.titleLarge.copy(fontFamily = MotionFonts.feldman(weight = 700, round = 200f)))
                }
            }
        }
    }
    for (slot in 0 until DurationDigits) {
        // The zeros only wait for what is typed over them.
        val waiting by animateFloatAsState(if (slot < DurationDigits - typed.length) 1f else 0f, if (level == MotionLevel.NONE) snap() else tween(120), label = "zero")
        Text("0", Modifier.offset(x = place(slot)).width(digit).graphicsLayer { alpha = waiting }, style = style,
            color = (if (slot / 2 >= 3 - (typed.length + 1) / 2) colorScheme.onPrimary else colorScheme.onSurface).copy(alpha = 0.6f), textAlign = TextAlign.Center, softWrap = false)
    }
    typed.forEachIndexed { i, c ->
        key(i) {
            val x by animateDpAsState(place(DurationDigits - typed.length + i), if (lively) spring(0.7f, 650f) else if (level == MotionLevel.NONE) snap() else tween(120), label = "digit")
            val here = remember { Animatable(if (lively) 0f else 1f) }
            LaunchedEffect(Unit) { here.animateTo(1f, spring(0.5f, 600f)) }
            Text(c.toString(), Modifier.offset(x = x).width(digit).graphicsLayer {
                val t = here.value
                alpha = (t * 3f).coerceIn(0f, 1f)
                scaleX = 0.5f + 0.5f * t
                scaleY = scaleX
                translationY = (1f - t) * size.toPx() * 0.7f
            }, style = style, color = colorScheme.onPrimary, textAlign = TextAlign.Center, softWrap = false)
        }
    }
}

/** What the digits typed so far mean as a time: "7" is seven o'clock and "730" half past it. Null where they mean none. */
internal fun readTime(typed: String): Pair<Int, Int>? {
    fun split(at: Int): Pair<Int, Int>? {
        val hour = typed.take(at).toIntOrNull() ?: return null
        val rest = typed.drop(at)
        // A lone digit of minutes is the tens.
        val minute = if (rest.isEmpty()) 0 else if (rest.length == 1) rest.toInt() * 10 else rest.toInt()
        return if (hour <= 23 && minute <= 59 && rest.length <= 2) hour to minute else null
    }
    if (typed.isEmpty()) return null
    return if (typed.length == 3 && typed[0] != '0') split(1) ?: split(2) else split(2.coerceAtMost(typed.length)) ?: split(1)
}

/**
 * Sets the time of an alarm by typing it, and says how long that is from now. Until something is
 * typed it shows the time it was given. With [frame] it is a dialog; without, only what goes in one,
 * for a place that is a surface already.
 */
@Composable
fun AlarmTimeDialog(
    title: String, initialHour: Int, initialMinute: Int, is24Hour: Boolean, onDismissRequest: () -> Unit, onConfirm: (hour: Int, minute: Int) -> Unit,
    expandFrom: MotionExpandState? = null, frame: Boolean = true, until: (hour: Int, minute: Int) -> Long = ::millisUntil,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    var afternoon by rememberSaveable { mutableStateOf(initialHour >= 12) }
    val read = if (typed.isEmpty()) (if (is24Hour) initialHour else initialHour % 12) to initialMinute else readTime(typed)
    // On a twelve hour clock an hour past twelve can only be one of the afternoon.
    val hour = read?.let { (h, _) -> if (is24Hour || h > 12) h else h % 12 + if (afternoon) 12 else 0 }
    val minute = read?.second
    rememberMinute()
    val low = keypadSizes().low

    @Composable
    fun Content() = Column {
        if (!low) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = typography.headlineSmall, color = colorScheme.onSurface, maxLines = 1)
            if (hour != null && minute != null) MotionRollingText(stringResource(R.string.alarm_in, untilText(until(hour, minute))), style = typography.titleMedium, color = colorScheme.onSurface)
        }
        KeypadBlock(
            canType = true, canDelete = typed.isNotEmpty(), onDelete = { typed = typed.dropLast(1) },
            onType = { new ->
                // A fifth digit starts over.
                typed = (if (typed.length >= 4) "" else typed).plus(new).take(4)
                readTime(typed)?.let { if (!is24Hour && it.first > 11) afternoon = true }
            },
        ) { modifier ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                val bad = read == null
                val fill = if (bad) colorScheme.errorContainer else colorScheme.primary
                val ink = if (bad) colorScheme.onErrorContainer else colorScheme.onPrimary
                val shownHour = read?.first?.let { if (is24Hour) "%02d".format(it) else "${if (it % 12 == 0) 12 else it % 12}" } ?: typed.take(2)
                val shownMinute = minute?.let { "%02d".format(it) } ?: typed.drop(2)
                TimeTile(shownHour, fill, ink, Modifier.weight(1f))
                TimeTile(shownMinute, fill, ink, Modifier.weight(1f))
                if (!is24Hour) Column(Modifier.weight(0.7f), verticalArrangement = Arrangement.spacedBy(TileGap)) {
                    val halves = remember { DateFormatSymbols.getInstance().amPmStrings }
                    for (i in 0..1) {
                        val on = afternoon == (i == 1)
                        Tile(if (on) colorScheme.tertiaryContainer else keyColor(), Modifier.weight(1f).fillMaxWidth(),
                            onClick = { afternoon = i == 1 }, role = Role.RadioButton) {
                            Text(halves[i], style = typography.titleLarge.copy(fontFamily = MotionFonts.feldman(weight = 700, round = 200f)),
                                color = if (on) colorScheme.onTertiaryContainer else colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
    val save = { if (hour != null && minute != null) onConfirm(hour, minute) }
    if (frame) ClockDialog(onDismissRequest, null, stringResource(R.string.timer_label_save), onConfirm = save, enabled = read != null, expandFrom = expandFrom,
        maxWidth = if (low) 640.dp else 440.dp) { Content() }
    else Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Content()
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WideButton(stringResource(android.R.string.cancel), "close", main = false, Modifier.weight(1f), onClick = onDismissRequest)
            WideButton(stringResource(R.string.timer_label_save), "check", main = true, Modifier.weight(1f), enabled = read != null) { save(); onDismissRequest() }
        }
    }
}

@Composable
private fun TimeTile(text: String, fill: Color, ink: Color, modifier: Modifier) = BoxWithConstraints(modifier) {
    val size = minOf(maxWidth * 0.5f, maxHeight * 0.66f)
    Tile(fill, Modifier.fillMaxWidth().height(maxHeight), cap = NestedCorner) { MotionRollingText(text, style = numberStyle(size), color = ink) }
}
