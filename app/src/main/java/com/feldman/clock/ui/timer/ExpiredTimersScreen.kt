package com.feldman.clock.ui.timer

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.feldman.clock.R
import com.feldman.clock.core.data.DataModel
import com.feldman.clock.core.data.Timer
import com.feldman.clock.core.data.TimerListener
import com.feldman.clock.ui.alarm.RingingButton
import com.feldman.clock.ui.alarm.RingingPage
import com.feldman.clock.ui.alarm.ringingNumber
import com.feldman.clock.ui.components.RingingState
import com.feldman.clock.ui.components.rememberLast
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionLevel
import com.feldman.motion.rememberMotionLevel
import kotlinx.coroutines.delay

/** How long the shape takes to fall asleep or open up before the page goes. The sound is already off. */
private const val GoodbyeMillis = 700L

/** Timers that are done and ringing, in the look of a ringing alarm: the first one on the shape, how long ago it ended counting up. */
@Composable
fun ExpiredTimersScreen(onBack: () -> Unit) {
    val model = DataModel.dataModel
    val level = rememberMotionLevel()
    // The model keeps one list and changes it in place.
    var expired by remember { mutableStateOf(model.expiredTimers.toList()) }
    var now by remember { mutableLongStateOf(0L) }
    var longer by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val listener = object : TimerListener {
            override fun timerAdded(timer: Timer) { expired = model.expiredTimers.toList() }
            override fun timerUpdated(before: Timer, after: Timer) { expired = model.expiredTimers.toList() }
            override fun timerRemoved(timer: Timer) { expired = model.expiredTimers.toList() }
        }
        model.addTimerListener(listener)
        onDispose { model.removeTimerListener(listener) }
    }
    val done = expired.isEmpty()
    LaunchedEffect(done) {
        if (!done) {
            longer = false
            while (true) { now = System.currentTimeMillis(); delay(200) }
        }
        delay(if (level == MotionLevel.NONE) 0L else GoodbyeMillis)
        onBack()
    }
    val timer = rememberLast(expired.firstOrNull()) ?: return
    // It holds still where it was stopped.
    val time = remember(timer, now, done) { formatTime(timer.remainingTime.coerceAtMost(0L)) }
    val held = rememberLast(if (done) null else time) ?: time
    RingingPage(
        state = if (!done) RingingState.Ringing else if (longer) RingingState.Asleep else RingingState.Over,
        face = { width ->
            val ink = if (done && longer) colorScheme.onSecondaryContainer else colorScheme.onPrimary
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.timer_times_up), style = typography.headlineSmall, fontFamily = MotionFonts.feldman(weight = 600, round = 200f), color = ink)
                Text(held, style = ringingNumber(width, held.length + 1).copy(fontFeatureSettings = "tnum"), color = ink, softWrap = false)
            }
        },
        label = {
            Text(timer.label?.ifEmpty { null } ?: "${formatDuration(timer.length)} Timer", style = typography.headlineLarge,
                fontFamily = MotionFonts.feldman(weight = 700, round = 200f), color = colorScheme.onBackground, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val others = expired.size - 1
            if (others > 0) Text(pluralStringResource(R.plurals.timers_also_done, others, others), style = typography.titleMedium,
                color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        },
        actions = {
            RingingButton(stringResource(R.string.timer_stop), "stop", { model.resetOrDeleteExpiredTimers(R.string.label_deskclock) }, main = true)
            RingingButton("+1:00", "more_time", { longer = true; model.addCustomTimeToTimer(timer) }, main = false)
        },
    )
}
