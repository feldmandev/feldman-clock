package com.feldman.clock.ui.components

import com.feldman.motion.MotionTextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.feldman.clock.R
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionCard
import com.feldman.motion.MotionDialog
import com.feldman.motion.MotionDialogActionStyle
import com.feldman.motion.MotionDialogDefaults
import com.feldman.motion.MotionExpandState
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionRollingText
import com.feldman.motion.MotionSwipeAction
import com.feldman.motion.MotionSwipeRow
import com.feldman.motion.MotionSymbol
import com.feldman.motion.rememberMotionLevel
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where [index] of [count] sits in a list of connected cards. */
fun positionIn(index: Int, count: Int) = when {
    count <= 1 -> MotionItemPosition.Alone
    index == 0 -> MotionItemPosition.Start
    index == count - 1 -> MotionItemPosition.End
    else -> MotionItemPosition.Middle
}

/**
 * The clock's dialog: wide, over the blurred page. Everything in it nests: its actions are as round
 * as its corners less the space around them, and so are the blocks above them.
 */
@Composable
fun ClockDialog(
    onDismiss: () -> Unit, title: String?, confirm: String?, modifier: Modifier = Modifier, onConfirm: () -> Unit = {},
    enabled: Boolean = true, dismiss: String? = stringResource(android.R.string.cancel), text: String? = null, icon: String = "check",
    expandFrom: MotionExpandState? = null, maxWidth: Dp = 440.dp, dismissOnConfirm: Boolean = true,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false), content: @Composable () -> Unit = {},
) {
    // The way out is a real button too, not a shade of the dialog.
    val own = colorScheme
    CompositionLocalProvider(LocalOnDialog provides true) {
    MaterialTheme(own.copy(surfaceContainerHighest = keyColor(), onSurfaceVariant = own.onSurface)) {
        MotionDialog(
            onDismissRequest = onDismiss, modifier = modifier,
            confirmText = confirm, confirmIcon = icon, onConfirm = onConfirm, confirmEnabled = enabled, dismissOnConfirm = dismissOnConfirm,
            dismissText = dismiss, dismissIcon = "close", onDismiss = onDismiss, expandFrom = expandFrom, actionStyle = MotionDialogActionStyle.IconAndText,
            colors = MotionDialogDefaults.colors(container = dialogColor()),
            shapes = MotionDialogDefaults.shapes(surface = RoundedCornerShape(DialogCorner)),
            sizes = MotionDialogDefaults.sizes(contentPadding = DialogPadding, maxWidth = maxWidth, actionHeight = NestedCorner * 2), properties = properties,
        ) {
            MaterialTheme(own) { Column {
                if (title != null) Text(title, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = if (text == null) 12.dp else 4.dp), style = typography.headlineSmall, color = colorScheme.onSurface)
                if (text != null) Text(text, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), style = typography.bodyLarge, color = colorScheme.onSurface.copy(alpha = 0.85f))
                content()
            } }
        }
    }
    }
}

/** The colours of a text field on a dialog, as clear of it as its buttons. */
@Composable
fun dialogFieldColors() = MotionTextFieldDefaults.colors().copy(
    container = keyColor(), focusedContainer = keyColor(), focusedContent = colorScheme.onSurface, hint = colorScheme.onSurfaceVariant,
)

/** One of several. The choice rounds up and fills before the dialog goes, so that it is seen being made. */
@Composable
fun <T> ChoiceDialog(
    title: String, options: List<T>, labelOf: (T) -> String, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit, text: String? = null,
) {
    var chosen by remember { mutableStateOf(selected) }
    val scope = rememberCoroutineScope()
    val still = rememberMotionLevel() == MotionLevel.NONE
    ClockDialog(onDismiss, title, confirm = null, text = text) {
        Column(
            Modifier.heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.56f).clip(RoundedCornerShape(NestedCorner)).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            options.forEach { option ->
                val on = option == chosen
                val ink = if (on) colorScheme.onPrimary else colorScheme.onSurface
                val check by animateFloatAsState(if (on) 1f else 0f, spring(0.55f, 500f), label = "choiceCheck")
                Tile(if (on) colorScheme.primary else keyColor(),
                    Modifier.fillMaxWidth().height(64.dp), role = Role.RadioButton, onClick = {
                        chosen = option
                        onSelect(option)
                        scope.launch { delay(if (still) 0 else 180); onDismiss() }
                    }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(labelOf(option), Modifier.weight(1f), style = typography.titleMedium, color = ink)
                        MotionIcon(MotionSymbol("check"), null, Modifier.size(24.dp).graphicsLayer {
                            alpha = check.coerceIn(0f, 1f)
                            scaleX = 0.4f + 0.6f * check
                            scaleY = scaleX
                        }, tint = ink)
                    }
                }
            }
        }
    }
}

/** A setting in a list of connected cards: its icon, its name, and its value or control at the end. */
@Composable
fun SettingCard(
    icon: String, title: String, position: MotionItemPosition, modifier: Modifier = Modifier, value: String? = null, onClick: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null,
) = MotionCard(position, modifier, containerColor = colorScheme.secondaryContainer, contentPadding = 0.dp) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                MotionIcon(MotionSymbol(icon), null, Modifier.size(24.dp), tint = colorScheme.onPrimary)
            }
            Spacer(Modifier.width(16.dp))
            Text(title, Modifier.weight(1f), style = typography.titleMedium, color = colorScheme.onSurface)
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(0.8f), contentAlignment = Alignment.CenterEnd) { MotionRollingText(value, style = typography.bodyLarge, color = colorScheme.onSurface.copy(alpha = 0.8f)) }
            }
            if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
        }
        below?.invoke()
    }
}

/** Swiped away to either side. It is gone from the list only once it has shrunk out of sight. */
@Composable
fun SwipeToDelete(key: Any, onDelete: () -> Unit, position: MotionItemPosition, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val level = rememberMotionLevel()
    var leaving by remember(key) { mutableStateOf(false) }
    val here = remember(key) { Animatable(1f) }
    val delete by rememberUpdatedState(onDelete)
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        if (level != MotionLevel.NONE) here.animateTo(0f, tween(180))
        delete()
    }
    val action = MotionSwipeAction(onSwipe = { leaving = true }, icon = painterResource(com.feldman.motion.R.drawable.ic_delete),
        containerColor = colorScheme.errorContainer, contentColor = colorScheme.onErrorContainer)
    MotionCard(position, containerColor = Color.Transparent, contentPadding = 0.dp, longPressMorphEnabled = false, modifier = modifier.graphicsLayer {
        alpha = here.value
        scaleX = 0.94f + 0.06f * here.value
        scaleY = scaleX
    }) { MotionSwipeRow(startAction = action, endAction = action, key = key, gap = 2.dp, radius = 0f, content = content) }
}

/** Time from now until the clock next shows [hour]:[minute]. */
fun millisUntil(hour: Int, minute: Int): Long {
    val now = Calendar.getInstance()
    val then = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (!after(now)) add(Calendar.DAY_OF_MONTH, 1)
    }
    return then.timeInMillis - now.timeInMillis
}

/** "7 h 25 min", counted in minutes begun, the way one waits for an alarm. */
fun untilText(millis: Long): String {
    val minutes = ((millis + 59_999) / 60_000).coerceAtLeast(1)
    val days = minutes / 1440
    val hours = minutes / 60 % 24
    return when {
        days > 0 -> if (hours > 0) "$days d $hours h" else "$days d"
        hours > 0 -> if (minutes % 60 > 0) "$hours h ${minutes % 60} min" else "$hours h"
        else -> "$minutes min"
    }
}

/** Now, to the minute; it moves on when the minute does. */
@Composable
fun rememberMinute(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** A labelled action of a page or sheet, tall and full round; [main] is the one it is there for. */
@Composable
fun WideButton(
    text: String, icon: String?, main: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit,
) = ColoredButton(text, icon, if (main) colorScheme.primary else keyColor(), if (main) colorScheme.onPrimary else colorScheme.onSurface, modifier, 64.dp, enabled, onClick)

@Composable
fun ColoredButton(text: String, icon: String?, color: Color, ink: Color, modifier: Modifier = Modifier, height: Dp = 64.dp, enabled: Boolean = true, onClick: () -> Unit) = MotionButton(
    onClick = onClick, enabled = enabled, text = text, icon = icon?.let { MotionSymbol(it, 1f) }, modifier = modifier,
    sizes = MotionButtonDefaults.sizes(height = height, fontSize = 18.sp, iconSize = 24.dp),
    states = MotionButtonDefaults.states(default = MotionButtonState(backgroundColor = color, contentColor = ink, cornerPercent = 50f),
        defaultPressed = MotionButtonState(backgroundColor = color, contentColor = ink, cornerPercent = 32f)),
)

/** The one letter a weekday goes by; [day] counts as in [java.util.Calendar]. The short names will not do: in Hebrew they all begin alike. */
fun dayLetter(day: Int, locale: java.util.Locale): String =
    java.time.DayOfWeek.of((day + 5) % 7 + 1).getDisplayName(java.time.format.TextStyle.NARROW_STANDALONE, locale).take(1)
