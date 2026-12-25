package com.feldman.clock.appcontrol

import android.content.Context
import androidx.appfunctions.AppFunctionContext
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.service.AppFunction
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.appcontrol.settings.SharedPreferencesStore
import com.feldman.clock.appcontrol.timers.TimerLength
import com.feldman.clock.core.data.DataModel
import com.feldman.clock.core.data.Stopwatch
import com.feldman.clock.core.data.Timer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Timer and stopwatch actions on [DataModel], the model the Timers and Stopwatch screens, their
 * notifications, tiles and widgets listen to. DataModel is main-thread only.
 */
class TimerFunctions(context: Context) {

    private val context = context.applicationContext
    private val model get() = DataModel.dataModel

    /**
     * Lists every timer with its state and time left.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return All timers.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun listTimers(appFunctionContext: AppFunctionContext): List<TimerInfo> = onMain {
        model.timers.map { it.toInfo() }
    }

    /**
     * Starts a countdown timer, reusing a stopped timer with the same length and label if there is one.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param duration Length as an ISO-8601 duration, for example PT5M or PT1H30M; from 1 second to 24 hours.
     * @param label Label shown on the timer. Omit for none.
     * @return The running timer.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun startTimer(appFunctionContext: AppFunctionContext, duration: String, label: String? = null): TimerInfo {
        val length = try {
            TimerLength.parse(duration)
        } catch (e: IllegalArgumentException) {
            invalid(e.message ?: "Invalid duration")
        }
        val text = label?.trim().orEmpty()
        return onMain {
            // Same path as the AlarmClock SET_TIMER intent in HandleApiCalls.
            val timer = model.timers.firstOrNull { it.isReset && it.length == length && it.label.orEmpty() == text }
                ?: model.addTimer(
                    length,
                    text,
                    // The Timers settings page stores this as a numeric string, which
                    // SettingsDAO.getDefaultTimeToAddToTimer's getInt would throw on.
                    SharedPreferencesStore(ClockApplication.getDefaultSharedPreferences(context))
                        .getInt("key_timer_add_time_button_value", 60)
                        .toString(),
                    false,
                )
            model.startTimer(timer)
            timerOrThrow(timer.id).toInfo()
        }
    }

    /**
     * Pauses a running timer.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param timerId Id from listTimers.
     * @return The timer after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun pauseTimer(appFunctionContext: AppFunctionContext, timerId: Int): TimerInfo = onMain {
        val timer = timerOrThrow(timerId)
        if (!timer.isRunning) invalid("Timer $timerId is ${timer.stateName()}, not running.")
        model.pauseTimer(timer)
        timerOrThrow(timerId).toInfo()
    }

    /**
     * Resumes a paused timer, or starts a stopped (reset) one.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param timerId Id from listTimers.
     * @return The timer after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun resumeTimer(appFunctionContext: AppFunctionContext, timerId: Int): TimerInfo = onMain {
        val timer = timerOrThrow(timerId)
        if (!timer.isPaused && !timer.isReset) invalid("Timer $timerId is ${timer.stateName()}; only a paused or reset timer can resume.")
        model.startTimer(timer)
        timerOrThrow(timerId).toInfo()
    }

    /**
     * Stops a timer, silencing it if it is ringing, and removes it from the Timers screen.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param timerId Id from listTimers.
     * @return Which timer was cancelled.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun cancelTimer(appFunctionContext: AppFunctionContext, timerId: Int): ActionResult = onMain {
        val timer = timerOrThrow(timerId)
        val info = timer.toInfo()
        if (timer.isExpired || timer.isMissed) {
            // Silences the ringer and expired notification first, as the Stop button does.
            model.resetOrDeleteTimer(timer, 0)
        }
        model.getTimer(timerId)?.let { model.removeTimer(it) }
        ActionResult(timerId.toString(), "Cancelled ${info.label.ifEmpty { "timer" }} (${info.duration}).")
    }

    /**
     * Reads the stopwatch: state, elapsed time and laps.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The stopwatch.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun getStopwatch(appFunctionContext: AppFunctionContext): StopwatchInfo = onMain { stopwatchInfo() }

    /**
     * Starts or resumes the stopwatch.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The stopwatch after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun startStopwatch(appFunctionContext: AppFunctionContext): StopwatchInfo = onMain {
        val stopwatch = model.stopwatch
        if (!stopwatch.isRunning) {
            // As the Start button: a fresh start also opens the first lap.
            val wasIdle = stopwatch.totalTime == 0L
            model.startStopwatch()
            if (wasIdle && model.laps.isEmpty()) model.addLap()
        }
        stopwatchInfo()
    }

    /**
     * Pauses the stopwatch.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The stopwatch after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun pauseStopwatch(appFunctionContext: AppFunctionContext): StopwatchInfo = onMain {
        if (model.stopwatch.isRunning) model.pauseStopwatch()
        stopwatchInfo()
    }

    /**
     * Records a lap on the running stopwatch.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The stopwatch with the new lap.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun lapStopwatch(appFunctionContext: AppFunctionContext): StopwatchInfo = onMain {
        if (!model.stopwatch.isRunning) invalid("The stopwatch is not running.")
        if (!model.canAddMoreLaps()) invalid("The stopwatch has reached its lap limit.")
        model.addLap()
        stopwatchInfo()
    }

    /**
     * Destructive: resets the stopwatch to zero and clears every recorded lap.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The stopwatch after the reset.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun resetStopwatch(appFunctionContext: AppFunctionContext): StopwatchInfo = onMain {
        model.resetStopwatch()
        stopwatchInfo()
    }

    private fun stopwatchInfo(): StopwatchInfo {
        val stopwatch = model.stopwatch
        val elapsed = stopwatch.totalTime
        return StopwatchInfo(
            state = when (stopwatch.state) {
                Stopwatch.State.RUNNING -> "running"
                Stopwatch.State.PAUSED -> "paused"
                else -> "reset"
            },
            elapsed = Duration.ofMillis(elapsed).toString(),
            elapsedMillis = elapsed,
            laps = model.laps.sortedBy { it.lapNumber }.map { Duration.ofMillis(it.lapTime).toString() },
        )
    }

    private fun timerOrThrow(id: Int): Timer = model.getTimer(id)
        ?: throw AppFunctionElementNotFoundException(
            "No timer with id $id. Existing ids: " +
                model.timers.joinToString(", ") { it.id.toString() }.ifEmpty { "none" } + "."
        )

    private fun Timer.stateName(): String = when (state) {
        Timer.State.RUNNING -> "running"
        Timer.State.PAUSED -> "paused"
        Timer.State.EXPIRED -> "expired"
        Timer.State.MISSED -> "missed"
        else -> "reset"
    }

    private fun Timer.toInfo(): TimerInfo {
        val remaining = remainingTime
        return TimerInfo(
            id = id,
            label = label.orEmpty(),
            state = stateName(),
            duration = Duration.ofMillis(length).toString(),
            remaining = Duration.ofMillis(remaining).toString(),
            remainingMillis = remaining,
            endsAt = if (isRunning) {
                DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                    Instant.ofEpochMilli(System.currentTimeMillis() + remaining)
                        .atZone(ZoneId.systemDefault()).toOffsetDateTime()
                )
            } else {
                ""
            },
        )
    }

    private suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    private fun invalid(message: String): Nothing = throw AppFunctionInvalidArgumentException(message)
}
