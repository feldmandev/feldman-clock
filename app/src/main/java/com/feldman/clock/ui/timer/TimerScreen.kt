package com.feldman.clock.ui.timer

import com.feldman.clock.ui.components.dialogFieldColors
import com.feldman.clock.ui.components.NestedCorner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.DisposableEffect
import com.feldman.clock.R
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.core.util.NotificationPermissionHelper
import com.feldman.clock.core.util.isScreenWide
import com.feldman.clock.ui.LocalFabExpandSource
import com.feldman.clock.ui.components.BigNumber
import com.feldman.clock.ui.components.ClockDialog
import com.feldman.clock.ui.components.ClockEmptyPage
import com.feldman.clock.ui.components.DurationDialog
import com.feldman.clock.ui.components.ClockPage
import com.feldman.clock.ui.components.ClockShapes
import com.feldman.clock.ui.components.NotificationsOffCard
import com.feldman.clock.ui.components.RingingShape
import com.feldman.clock.ui.components.RingingState
import com.feldman.clock.ui.components.clockDigits
import com.feldman.clock.ui.timer.model.Timer
import com.feldman.clock.ui.timer.model.TimerState
import com.feldman.motion.MotionBottomBarSpacer
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionCard
import com.feldman.motion.MotionFontAxes
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSymbol
import com.feldman.motion.MotionSymbolAxes
import com.feldman.motion.MotionTextField
import com.feldman.motion.rememberMotionLevel

@Composable
fun TimerScreen(
    viewModel: TimerViewModel = viewModel(),
    onFabClick: ((() -> Unit)?) -> Unit,
    onNavigate: (Dest) -> Unit,
    onBack: () -> Unit,
    isTab: Boolean
) {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(NotificationPermissionHelper.hasNotificationPermission(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canNotify = NotificationPermissionHelper.hasNotificationPermission(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val timers by viewModel.timers.collectAsState()
    var creating by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { onFabClick { creating = true } }

    val list = rememberLazyGridState()
    // The one to bring into view once the list has been sorted again.
    var follow by remember { mutableStateOf<Long?>(null) }
    // Those that were there already do not pour themselves full again.
    val known = remember { timers.mapTo(HashSet()) { it.id } }
    val order = timers.map { it.id }
    LaunchedEffect(order) {
        order.filter { it !in known }.lastOrNull()?.let { follow = it }
        known += order
    }
    LaunchedEffect(follow, order) {
        val index = order.indexOf(follow ?: return@LaunchedEffect)
        if (index >= 0) list.animateScrollToItem(index + if (canNotify) 0 else 1)
        follow = null
    }
    val columns = if (isScreenWide()) 2 else 1

    ClockPage("Timers", onBack = if (isTab) null else onBack, onSettings = { onNavigate(Dest.Settings) }) {
        if (timers.isEmpty()) Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 12.dp)) {
            if (!canNotify) NotificationsOffCard(stringResource(R.string.timers_cannot_ring))
            ClockEmptyPage(
                art = { size ->
                    TimerDial(0.62f, running = false, ClockShapes.Cookie, size, fresh = true, glass = colorScheme.surfaceContainerHighest) { ink ->
                        MotionIcon(MotionSymbol("hourglass_bottom", 1f), null, Modifier.size(size * 0.4f), tint = ink, axes = MotionSymbolAxes(fill = 1f, opsz = 48f))
                    }
                },
                title = stringResource(R.string.timers_empty_title), line = stringResource(R.string.timers_empty_line), modifier = Modifier.weight(1f),
            )
        } else LazyVerticalGrid(
            columns = GridCells.Fixed(columns), state = list,
            modifier = Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp)
                .clip(RoundedCornerShape(topStart = MotionSectionDefaults.outerCornerRadius(), topEnd = MotionSectionDefaults.outerCornerRadius())),
            horizontalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
            verticalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
        ) {
            if (!canNotify) item(key = "off", span = { GridItemSpan(maxLineSpan) }) {
                NotificationsOffCard(stringResource(R.string.timers_cannot_ring), Modifier.padding(bottom = 6.dp))
            }
            itemsIndexed(timers, key = { _, timer -> timer.id }) { index, timer ->
                TimerItem(
                    timer = timer, fresh = remember { timer.id !in known },
                    position = when {
                        columns > 1 || timers.size == 1 -> MotionItemPosition.Alone
                        index == 0 -> MotionItemPosition.Start
                        index == timers.lastIndex -> MotionItemPosition.End
                        else -> MotionItemPosition.Middle
                    },
                    onToggle = {
                        if (timer.state != TimerState.RUNNING) follow = timer.id
                        viewModel.toggleTimer(timer.id)
                    },
                    viewModel = viewModel,
                    modifier = if (rememberMotionLevel() == MotionLevel.NONE) Modifier
                    else Modifier.animateItem(tween(180), spring(0.78f, 380f), tween(140)),
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) { MotionBottomBarSpacer() }
        }
    }

    if (creating) DurationDialog(
        stringResource(R.string.shortcut_new_timer_short), stringResource(R.string.timer_create), onDismiss = { creating = false },
        onConfirm = { viewModel.addTimer(it) }, expandFrom = LocalFabExpandSource.current,
    )
}

@Composable
fun TimerLabelDialog(initialLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var label by rememberSaveable { mutableStateOf(initialLabel) }
    ClockDialog(onDismiss, stringResource(R.string.timer_label_box_title), stringResource(R.string.timer_label_save), onConfirm = { onConfirm(label.trim()) }) {
        MotionTextField(
            value = label, onValueChange = { label = it }, modifier = Modifier.fillMaxWidth(), label = stringResource(R.string.label_description),
            icon = MotionSymbol("label"), clearable = true, corner = NestedCorner, colors = dialogFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConfirm(label.trim()) }),
        )
    }
}

@Composable
fun TimerItem(
    timer: Timer,
    onToggle: () -> Unit,
    viewModel: TimerViewModel,
    modifier: Modifier = Modifier,
    fresh: Boolean = false,
    position: MotionItemPosition = MotionItemPosition.Alone,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) TimerLabelDialog(timer.label, onDismiss = { naming = false }, onConfirm = {
        viewModel.setTimerLabel(timer.id, it)
        naming = false
    })
    val running = timer.state == TimerState.RUNNING
    val over = timer.state == TimerState.EXPIRED
    val left = timer.remainingTimeInMillis
    MotionCard(modifier = modifier, position = position, containerColor = colorScheme.surfaceContainerHigh, contentPadding = 0.dp) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    timer.label.ifEmpty { "${formatDuration(timer.totalLengthInMillis)} Timer" },
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = stringResource(R.string.timer_label_box_title)) { naming = true }
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    style = typography.titleLarge, fontFamily = MotionFonts.feldman(weight = 500, width = 100f, round = 200f), color = colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                MotionButton(
                    onClick = { viewModel.deleteTimer(timer.id) }, icon = MotionSymbol("close"), modifier = Modifier.semantics { contentDescription = "Remove timer" },
                    sizes = MotionButtonDefaults.sizes(height = 48.dp, width = 48.dp, iconSize = 22.dp),
                    states = MotionButtonDefaults.states(default = MotionButtonState(
                        backgroundColor = colorScheme.surfaceContainerHighest, contentColor = colorScheme.onSurfaceVariant, cornerPercent = 50f)),
                )
            }
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val dial = minOf(maxWidth * 0.58f, 220.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (over) Box(Modifier.zIndex(-1f)) {
                        RingingShape(RingingState.Ringing, dial) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.timer_times_up), style = typography.titleMedium, color = colorScheme.onPrimary)
                                DialTime(formatTime(left), dial, colorScheme.onPrimary)
                            }
                        }
                    } else TimerDial(
                        fraction = if (timer.totalLengthInMillis > 0) (left.toFloat() / timer.totalLengthInMillis).coerceIn(0f, 1f) else 0f,
                        running = running, shape = ClockShapes.Faces[(timer.id % ClockShapes.Faces.size).toInt()], size = dial, fresh = fresh,
                        // The last seconds are felt one by one.
                        pulse = if (running && left < 10_000) (left / 1000).toInt() + 1 else 0,
                    ) { ink -> DialTime(formatTime(left), dial, ink) }
                    TimerButtons(timer, onToggle, viewModel, Modifier.weight(1f).height(dial))
                }
            }
        }
    }
}

@Composable
private fun DialTime(text: String, dial: Dp, ink: Color) =
    BigNumber(AnnotatedString(text), Modifier.width(dial * 0.74f), max = dial * 0.3f, family = DialDigits, color = ink)

private val DialDigits by lazy { clockDigits(520, 82f) }

/** What to do with a timer, one above the other. Starting over comes out of the row only once there is something to start over. */
@Composable
private fun TimerButtons(timer: Timer, onToggle: () -> Unit, viewModel: TimerViewModel, modifier: Modifier) {
    val level = rememberMotionLevel()
    val running = timer.state == TimerState.RUNNING
    val over = timer.state == TimerState.EXPIRED
    val used = !over && timer.state != TimerState.RESET
    val out by animateFloatAsState(
        if (used) 1f else 0f,
        if (level == MotionLevel.NONE) snap() else if (level < MotionLevel.MEDIUM) tween(180) else spring(0.62f, 380f), label = "startOver",
    )
    Column(modifier) {
        val action = stringResource(when {
            over -> R.string.timer_stop
            running -> R.string.timer_pause
            else -> R.string.timer_start
        })
        MotionButton(
            onClick = onToggle, modifier = Modifier.fillMaxWidth().weight(1.35f).semantics { contentDescription = action },
            icon = MotionSymbol(if (over) "stop" else if (running) "pause" else "play_arrow", 1f),
            selected = running, sizes = MotionButtonDefaults.sizes(iconSize = 36.dp),
            states = MotionButtonDefaults.states(
                default = MotionButtonState(backgroundColor = colorScheme.primary, contentColor = colorScheme.onPrimary, cornerPercent = 50f),
                selected = MotionButtonState(backgroundColor = colorScheme.primary, contentColor = colorScheme.onPrimary, cornerPercent = 30f),
            ),
        )
        Spacer(Modifier.height(8.dp))
        MotionButton(
            onClick = { viewModel.addOneMinute(timer.id) }, modifier = Modifier.fillMaxWidth().weight(1f), text = "+1:00",
            sizes = MotionButtonDefaults.sizes(fontSize = 22.sp),
            states = MotionButtonDefaults.states(default = MotionButtonState(
                backgroundColor = colorScheme.secondaryContainer, contentColor = colorScheme.onSecondaryContainer, cornerPercent = 50f,
                fontAxes = MotionFontAxes(weight = 600, width = 100f, round = 200f),
            )),
        )
        if (out > 0.02f) {
            Spacer(Modifier.height(8.dp * out.coerceAtMost(1f)))
            Box(Modifier.fillMaxWidth().weight(out).zIndex(-1f).graphicsLayer {
                alpha = (out * 1.6f - 0.6f).coerceIn(0f, 1f)
                scaleX = 0.7f + 0.3f * out
            }) {
                MotionButton(
                    onClick = { viewModel.resetTimer(timer.id) }, enabled = used, modifier = Modifier.fillMaxSize().semantics { contentDescription = "Reset Timer" },
                    icon = MotionSymbol("restart_alt"),
                    sizes = MotionButtonDefaults.sizes(iconSize = 26.dp),
                    states = MotionButtonDefaults.states(default = MotionButtonState(
                        backgroundColor = colorScheme.surfaceContainerHighest, contentColor = colorScheme.onSurface, cornerPercent = 50f)),
                )
            }
        }
    }
}

@Composable
fun lighterSurfaceVariant(
    liftAlpha: Float = 0.06f
): Color {
    val scheme = colorScheme

    return Color.White.copy(alpha = liftAlpha)
        .compositeOver(scheme.surfaceVariant)
}
@Composable
fun ColorScheme.lighterSurfaceVariant(
    liftAlpha: Float = 0.06f
): Color {
    val scheme = colorScheme

    return Color.White.copy(alpha = liftAlpha)
        .compositeOver(scheme.surfaceVariant)
}

@Composable
fun blendedSurfacePrimary(
    primaryAlpha: Float = 0.04f,
    liftAlpha: Float = 0.04f
): Color {
    val scheme = colorScheme

    val liftedSurface = Color.White.copy(alpha = liftAlpha)
        .compositeOver(scheme.surface)

    return scheme.primary.copy(alpha = primaryAlpha)
        .compositeOver(liftedSurface)
}

fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000

    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return buildString {
        if (hours > 0) append("${hours}h ")
        if (minutes > 0 || hours > 0) append("${minutes}m ")
        if (seconds > 0) append("${seconds}s")
    }.trim()
}



/** Time left as it is shown on a timer; below zero it is how long ago it ended. */
fun formatTime(millis: Long): String {
    if (millis < 0) return "-" + formatTime(-millis)
    val totalSeconds = millis / 1000

    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return buildString {
        if (hours > 0) {
            append("$hours:")
        }

        if (minutes > 0 || hours > 0) {
            if (hours > 0) {
                append(String.format("%02d:", minutes))
            } else {
                append("$minutes:")
            }
        }

        if (minutes > 0 || hours > 0) {
            append(String.format("%02d", seconds))
        } else {
            append(seconds)
        }
    }
}

