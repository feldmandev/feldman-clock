package com.feldman.clock.ui.stopwatch

import com.feldman.clock.ui.components.BarAction
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feldman.clock.R
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.core.data.Stopwatch
import com.feldman.clock.core.data.stopwatch.Lap
import com.feldman.clock.ui.components.BigNumber
import com.feldman.clock.ui.components.ClockPage
import com.feldman.clock.ui.stopwatch.model.StopwatchState
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionCard
import com.feldman.motion.MotionFontAxes
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSymbol
import com.feldman.motion.motionArrive
import com.feldman.motion.motionBottomBarClearance
import com.feldman.motion.motionDefocus
import com.feldman.motion.rememberMotionBlur
import com.feldman.motion.rememberMotionLevel

@Composable
fun StopwatchScreen(
    viewModel: StopwatchViewModel = viewModel(),
    onNavigate: (Dest) -> Unit,
    onBack: () -> Unit,
    isTab: Boolean
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    ClockPage(
        "Stopwatch", onBack = if (isTab) null else onBack, onSettings = { onNavigate(Dest.Settings) },
        // The lap being run is always there, so one alone has nothing to share yet.
        actions = listOf(BarAction("share", "Share laps", visible = state.laps.size > 1) { shareLaps(context, state.laps, state.totalTimeInMillis) }),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            val tall = maxHeight
            if (maxWidth > 600.dp || tall < 480.dp) Row(
                Modifier.fillMaxSize().padding(vertical = 12.dp).motionBottomBarClearance(), horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(Modifier.weight(1.2f).fillMaxHeight()) {
                    StopwatchTime(state, Modifier.fillMaxWidth().padding(vertical = 16.dp), 168.dp)
                    LapList(state.laps, state.totalTimeInMillis, Modifier.weight(1f).fillMaxWidth())
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    StopwatchButtons(state, viewModel, minOf((tall - 40.dp) / 3.3f, 132.dp))
                }
            } else Column(Modifier.fillMaxSize().motionBottomBarClearance()) {
                StopwatchTime(state, Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 20.dp), 136.dp)
                LapList(state.laps, state.totalTimeInMillis, Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                // Three of them and the time leave room for a few laps on any phone.
                StopwatchButtons(state, viewModel, ((tall - 260.dp) / 4.4f).coerceIn(64.dp, 120.dp))
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * The time, as large as the page allows, the hundredths in the accent. Reset spins it back to
 * zero, like the hand of a mechanical stopwatch flying back, and every lap gives it a nudge.
 */
@Composable
private fun StopwatchTime(state: StopwatchState, modifier: Modifier, max: Dp) {
    val level = rememberMotionLevel()
    val reset = state.status == Stopwatch.State.RESET
    var from by remember { mutableLongStateOf(state.totalTimeInMillis) }
    if (!reset) from = state.totalTimeInMillis
    // 1 where it stopped, 0 back at zero.
    val back = remember { Animatable(0f) }
    LaunchedEffect(reset) {
        if (!reset || from == 0L || level < MotionLevel.MEDIUM) { from = if (reset) 0L else from; return@LaunchedEffect }
        back.snapTo(1f)
        back.animateTo(0f, tween(520, easing = FastOutSlowInEasing))
        from = 0L
    }
    val nudge = remember { Animatable(0f) }
    var laps by remember { mutableIntStateOf(state.laps.size) }
    LaunchedEffect(state.laps.size) {
        val more = state.laps.size > laps && laps > 0
        laps = state.laps.size
        if (!more || level < MotionLevel.MEDIUM) return@LaunchedEffect
        nudge.snapTo(1f)
        nudge.animateTo(0f, spring(0.35f, 420f))
    }
    val shown = if (reset) (from * back.value).toLong() else state.totalTimeInMillis
    val text = formatStopwatchTime(shown)
    val accent = colorScheme.primary
    BigNumber(
        buildAnnotatedString {
            append(text.dropLast(3))
            withStyle(SpanStyle(color = accent)) { append(text.takeLast(3)) }
        },
        modifier.graphicsLayer {
            translationY = nudge.value * 10.dp.toPx()
            val s = 1f - nudge.value * 0.035f
            scaleX = s
            scaleY = s
        }, max = max,
    )
}

/** Stop, Reset and Lap, the way they are stacked under the time: the last two come out from under the first. */
@Composable
private fun StopwatchButtons(state: StopwatchState, viewModel: StopwatchViewModel, height: Dp) {
    val running = state.status == Stopwatch.State.RUNNING
    val font = if (height > 90.dp) 30.sp else 24.sp
    val icon = if (height > 90.dp) 36.dp else 28.dp
    val axes = MotionFontAxes(weight = 500, width = 100f, round = 300f)
    Column {
        MotionButton(
            text = stringResource(when (state.status) {
                Stopwatch.State.RUNNING -> R.string.timer_stop
                Stopwatch.State.PAUSED -> R.string.sw_resume_button
                else -> R.string.sw_start_button
            }),
            icon = if (running) MotionSymbol("pause", 1f) else MotionSymbol("play_arrow", 1f),
            onClick = viewModel::toggleStartPause, selected = running, modifier = Modifier.fillMaxWidth(),
            sizes = MotionButtonDefaults.sizes(height = height, iconSize = icon, fontSize = font),
            states = MotionButtonDefaults.states(
                default = MotionButtonState(backgroundColor = colorScheme.primary, contentColor = colorScheme.onPrimary, cornerPercent = 50f, fontAxes = axes),
                selected = MotionButtonState(backgroundColor = colorScheme.errorContainer, contentColor = colorScheme.onErrorContainer, cornerPercent = 34f,
                    fontAxes = axes.copy(width = 110f)),
                selectedPressed = MotionButtonState(backgroundColor = colorScheme.errorContainer, contentColor = colorScheme.onErrorContainer, cornerPercent = 24f,
                    fontAxes = axes.copy(weight = 400, width = 90f)),
            ),
        )
        PulledOut(state.status != Stopwatch.State.RESET) {
            StackedButton(stringResource(R.string.reset), "restart_alt", viewModel::reset, height * 0.84f, icon, font,
                colorScheme.surfaceContainerHighest, colorScheme.onSurface)
        }
        PulledOut(running) {
            StackedButton(stringResource(R.string.sw_lap_button), "laps", viewModel::lap, height * 0.84f, icon, font,
                colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun StackedButton(text: String, icon: String, onClick: () -> Unit, height: Dp, iconSize: Dp, font: androidx.compose.ui.unit.TextUnit, color: Color, ink: Color) =
    MotionButton(
        text = text, icon = MotionSymbol(icon), onClick = onClick, modifier = Modifier.fillMaxWidth(),
        sizes = MotionButtonDefaults.sizes(height = height, iconSize = iconSize, fontSize = font),
        states = MotionButtonDefaults.states(
            default = MotionButtonState(backgroundColor = color, contentColor = ink, cornerPercent = 50f, fontAxes = MotionFontAxes(weight = 500, width = 100f, round = 300f)),
            defaultPressed = MotionButtonState(backgroundColor = color, contentColor = ink, cornerPercent = 32f, fontAxes = MotionFontAxes(weight = 400, width = 125f, round = 300f)),
        ),
    )

/** Comes out from under what is above it, out of a blur, and goes back in. It can be used as soon as it can be seen. */
@Composable
private fun PulledOut(visible: Boolean, content: @Composable () -> Unit) {
    val level = rememberMotionLevel()
    val blur = rememberMotionBlur()
    AnimatedVisibility(
        visible, Modifier.zIndex(-1f),
        enter = when (level) {
            MotionLevel.NONE -> EnterTransition.None
            MotionLevel.LOW -> fadeIn() + expandVertically()
            else -> fadeIn(tween(160)) + expandVertically(spring(0.62f, 380f), Alignment.Bottom, clip = false)
        },
        exit = if (level == MotionLevel.NONE) ExitTransition.None else fadeOut(tween(140)) + shrinkVertically(spring(1f, 600f), Alignment.Bottom, clip = false),
    ) {
        val away = transition.animateFloat({ if (level >= MotionLevel.MEDIUM) spring(0.62f, 380f) else tween(200) }, label = "pulledOut") {
            if (it == EnterExitState.Visible) 0f else 1f
        }
        Box(Modifier.padding(top = MotionSectionDefaults.ItemSpacing).graphicsLayer {
            if (level < MotionLevel.MEDIUM) return@graphicsLayer
            scaleX = 1f - away.value * 0.3f
            scaleY = 1f - away.value * 0.3f
            motionDefocus(away.value, 12.dp, blur)
        }) { content() }
    }
}

/** Newest first. The best and the slowest finished laps are marked once there are enough to tell. */
@Composable
private fun LapList(laps: List<Lap>, total: Long, modifier: Modifier) {
    val list = rememberLazyListState()
    LaunchedEffect(laps.size) { if (laps.size > 1) list.animateScrollToItem(0) }
    // The first one is still being run.
    val done = laps.drop(1)
    val best = if (done.size > 1) done.minBy { it.lapTime }.lapNumber else -1
    val worst = if (done.size > 1) done.maxBy { it.lapTime }.lapNumber else -1
    // Laps from before this page was opened are simply there.
    val before = remember { laps.size }
    LazyColumn(
        modifier.clip(RoundedCornerShape(MotionSectionDefaults.outerCornerRadius())), list,
        verticalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
    ) {
        if (laps.size > 1) itemsIndexed(laps, key = { _, lap -> lap.lapNumber }) { index, lap ->
            LapItem(
                // The lap being run counts along; the rest are done.
                lap, index, laps.size, isLatest = index == 0, time = if (index == 0) (total - lap.accumulatedTime).coerceAtLeast(0L) else lap.lapTime,
                mark = when (lap.lapNumber) { best -> LapMark.Best; worst -> LapMark.Slowest; else -> null },
                modifier = Modifier.animateItem(fadeInSpec = null).motionArrive(play = lap.lapNumber > before),
            )
        }
    }
}

enum class LapMark { Best, Slowest }

@Composable
fun LapItem(lap: Lap, index: Int, total: Int, isLatest: Boolean, modifier: Modifier = Modifier, mark: LapMark? = null, time: Long = lap.lapTime) {
    val ink = when {
        isLatest -> colorScheme.onSecondaryContainer
        mark == LapMark.Best -> colorScheme.tertiary
        else -> colorScheme.onSurface
    }
    MotionCard(
        modifier = modifier,
        position = when {
            total == 1 -> MotionItemPosition.Alone
            index == 0 -> MotionItemPosition.Start
            index == total - 1 -> MotionItemPosition.End
            else -> MotionItemPosition.Middle
        },
        containerColor = if (isLatest) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        contentPadding = 0.dp,
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${lap.lapNumber}", style = typography.titleMedium, color = ink.copy(alpha = 0.7f))
                if (mark != null) MotionIcon(
                    MotionSymbol(if (mark == LapMark.Best) "bolt" else "hourglass_bottom", 1f),
                    if (mark == LapMark.Best) "Fastest" else "Slowest", Modifier.size(20.dp), tint = if (mark == LapMark.Best) ink else ink.copy(alpha = 0.5f),
                )
            }
            Text(formatStopwatchTime(time), Modifier.weight(1.4f), color = ink, textAlign = TextAlign.Center, maxLines = 1,
                style = typography.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
            Text(formatStopwatchTime(lap.accumulatedTime), Modifier.weight(1f), color = ink.copy(alpha = 0.7f), textAlign = TextAlign.End, maxLines = 1,
                style = typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
        }
    }
}

/**
 * Hands the recorded laps to the system share sheet as plain text.
 *
 * Laps arrive newest-first, so they are reversed to read the way they were run.
 */
private fun shareLaps(context: Context, laps: List<Lap>, totalTimeInMillis: Long) {
    if (laps.isEmpty()) return

    val body = buildString {
        appendLine("Stopwatch: ${formatStopwatchTime(totalTimeInMillis)}")
        appendLine()
        laps.reversed().forEach { lap ->
            appendLine(
                "Lap ${lap.lapNumber}\t" +
                    "${formatStopwatchTime(lap.lapTime)}\t" +
                    formatStopwatchTime(lap.accumulatedTime)
            )
        }
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Stopwatch laps")
        putExtra(Intent.EXTRA_TEXT, body.trim())
    }
    context.startActivity(Intent.createChooser(intent, "Share laps"))
}

fun formatStopwatchTime(millis: Long): String {
    val totalSeconds = millis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hundreds = (millis % 1000) / 10
    
    // If hours > 0?
    val hours = minutes / 60
    if (hours > 0) {
         val remMinutes = minutes % 60
         return String.format("%d:%02d:%02d.%02d", hours, remMinutes, seconds, hundreds)
    }
    
    return String.format("%02d:%02d.%02d", minutes, seconds, hundreds)
}
