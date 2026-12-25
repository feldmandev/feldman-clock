package com.feldman.clock.ui.alarm

import com.feldman.clock.ui.components.dayLetter
import com.feldman.motion.MotionTextFieldDefaults
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feldman.clock.R
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.core.alarm.AlarmChallenge
import com.feldman.clock.core.alarm.AlarmChallengePrefs
import com.feldman.clock.core.alarm.AlarmSnoozePolicy
import com.feldman.clock.settings.SettingsDAO
import com.feldman.clock.core.data.Weekdays
import com.feldman.clock.core.storage.provider.AlarmInstance
import com.feldman.clock.core.storage.provider.ClockContract
import com.feldman.clock.ui.alarm.AlarmDurationOptions.labelFor
import com.feldman.clock.ui.alarm.model.AlarmUi
import com.feldman.clock.ui.components.AlarmTimeDialog
import com.feldman.clock.ui.components.BigNumber
import com.feldman.clock.ui.components.ChoiceDialog
import com.feldman.clock.ui.components.ClockDialog
import com.feldman.clock.ui.components.ColoredButton
import com.feldman.clock.ui.components.SettingCard
import com.feldman.clock.ui.components.WideButton
import com.feldman.clock.ui.components.clockDigits
import com.feldman.clock.ui.components.positionIn
import com.feldman.clock.ui.components.rememberMinute
import com.feldman.clock.ui.components.untilText
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionDropdownFolder
import com.feldman.motion.MotionFontAxes
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionRollingText
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSwitch
import com.feldman.motion.MotionSymbol
import com.feldman.motion.MotionTextField
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AlarmEditorDestination(alarmId: Long, viewModel: AlarmViewModel, onBack: () -> Unit) {
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val original = alarms.firstOrNull { it.id == alarmId } ?: return
    val draft = viewModel.editingDraft?.takeIf { it.id == alarmId } ?: original
    AlarmEditorSheet(
        original = original, draft = draft, onDraftChange = { viewModel.editingDraft = it },
        onSave = { viewModel.updateAlarm(draft); onBack() }, onDelete = { viewModel.deleteAlarm(original); onBack() }, viewModel = viewModel,
    )
}

/** The day this alarm was dismissed for ahead of time, while that day has not come yet. */
private suspend fun skippedDay(context: Context, alarmId: Long): Calendar? = withContext(Dispatchers.IO) {
    val now = Calendar.getInstance()
    AlarmInstance.getInstancesByAlarmId(context.contentResolver, alarmId)
        .firstOrNull { it.mAlarmState == ClockContract.InstancesColumns.PREDISMISSED_STATE && it.alarmTime.after(now) }?.alarmTime
}

/** What decides when it rings; everything else can change without setting it again. */
private fun AlarmUi.schedule() = listOf(hour, minutes, daysOfWeek, year, month, day)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditorSheet(
    original: AlarmUi, draft: AlarmUi, onDraftChange: (AlarmUi) -> Unit, onSave: () -> Unit, onDelete: () -> Unit, viewModel: AlarmViewModel,
) {
    val context = LocalContext.current
    val is24Hour = viewModel.is24HourFormat()
    var timing by rememberSaveable { mutableStateOf(false) }
    var dating by rememberSaveable { mutableStateOf(false) }
    var pausing by rememberSaveable { mutableStateOf(false) }

    val ringtones = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            onDraftChange(draft.copy(ringtoneUri = uri?.toString()))
        }
    }
    val pickSound = {
        ringtones.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, viewModel.getDefaultRingtoneUri())
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, draft.ringtoneUri?.toUri())
        })
    }

    val now = rememberMinute()
    val same = draft.schedule() == original.schedule()
    // Setting it again brings back a day it was dismissed for.
    var skipped by remember { mutableStateOf<Calendar?>(null) }
    LaunchedEffect(original, same) { skipped = if (same) skippedDay(context, original.id) else null }
    val next = remember(draft.schedule(), original.upcomingInstanceTime, same, now) {
        original.upcomingInstanceTime?.takeIf { same } ?: Calendar.getInstance().apply { timeInMillis = draft.nextRing(draft.hour, draft.minutes) }
    }

    val scroll = rememberScrollState()
    MotionDropdownFolder(inFolder = timing, onBack = { timing = false }, modifier = Modifier.fillMaxWidth()) { time ->
        if (time) AlarmTimeDialog(
            stringResource(R.string.alarm_edit_time), draft.hour, draft.minutes, is24Hour, onDismissRequest = { timing = false }, frame = false,
            onConfirm = { hour, minute -> onDraftChange(draft.copy(hour = hour, minutes = minute, enabled = true)) },
            until = { hour, minute -> draft.nextRing(hour, minute) - System.currentTimeMillis() },
        ) else Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ColoredButton(stringResource(R.string.delete), "delete", colorScheme.errorContainer, colorScheme.onErrorContainer, Modifier.weight(1f), height = 64.dp, onClick = onDelete)
                ColoredButton(stringResource(R.string.timer_label_save), "check", colorScheme.primary, colorScheme.onPrimary, Modifier.weight(1f), height = 64.dp, onClick = onSave)
            }
            val (clock, half) = alarmTimeText(draft.hour, draft.minutes, is24Hour)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(32.dp))
                    .clickable(onClickLabel = stringResource(R.string.alarm_edit_time)) { timing = true }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BigNumber(AnnotatedString(clock), Modifier.weight(1f, fill = false), max = 112.dp, family = EditorDigits, label = listOfNotNull(clock, half).joinToString(" "))
                    if (half != null) Text(half, Modifier.padding(start = 8.dp, bottom = 18.dp).clearAndSetSemantics {}, style = typography.headlineSmall, color = colorScheme.onSurface)
                }
                MotionRollingText("${dayText(context, next)} · ${untilText(next.timeInMillis - System.currentTimeMillis())}", style = typography.titleMedium, color = colorScheme.primary)
            }
            AnimatedVisibility(skipped != null) {
                val day = skipped?.let { dayText(context, it) }.orEmpty()
                SettingCard("alarm_off", stringResource(R.string.alarm_not_until, day), MotionItemPosition.Alone, Modifier.padding(bottom = 12.dp)) {
                    ColoredButton(stringResource(R.string.undo), null, colorScheme.primary, colorScheme.onPrimary, height = 48.dp) {
                        skipped = null
                        viewModel.undismissAlarm(original)
                    }
                }
            }
            RepeatDays(draft.daysOfWeek) { days ->
                onDraftChange(if (days.isRepeating()) draft.copy(daysOfWeek = days, year = 0, month = 0, day = 0) else draft.copy(daysOfWeek = days))
            }
            val dated = draft.year != 0 && draft.day != 0
            val paused = draft.pauseStartTime > 0L && draft.pauseEndTime > 0L
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Set, each says what it is set to and clears with the next touch.
                WhenButton(
                    if (dated) dayText(context, Calendar.getInstance().apply { set(draft.year, draft.month, draft.day) }) else stringResource(R.string.alarm_pick_date),
                    "event", dated, Modifier.weight(1f), onClear = { onDraftChange(draft.copy(year = 0, month = 0, day = 0)) }) { dating = true }
                val short = remember { DateFormat.getBestDateTimePattern(Locale.getDefault(), "d MMM") }
                WhenButton(
                    if (paused) "${DateFormat.format(short, Date(draft.pauseStartTime))} – ${DateFormat.format(short, Date(draft.pauseEndTime))}" else stringResource(R.string.alarm_pause),
                    "pause_circle", paused, Modifier.weight(1f), onClear = { onDraftChange(draft.copy(pauseStartTime = 0, pauseEndTime = 0)) }) { pausing = true }
            }
            AlarmSettings(draft, onDraftChange, pickSound)
        }
    }

    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    if (dating) {
        val utc = TimeZone.getTimeZone("UTC")
        val picker = key(original.id) {
            rememberDatePickerState(
                initialSelectedDateMillis = if (draft.year == 0) null else Calendar.getInstance(utc).apply { clear(); set(draft.year, draft.month, draft.day) }.timeInMillis,
                yearRange = thisYear..2100,
            )
        }
        ClockDialog({ dating = false }, null, stringResource(android.R.string.ok), enabled = picker.selectedDateMillis != null, maxWidth = 440.dp, onConfirm = {
            picker.selectedDateMillis?.let { millis ->
                val day = Calendar.getInstance(utc).apply { timeInMillis = millis }
                onDraftChange(draft.copy(year = day.get(Calendar.YEAR), month = day.get(Calendar.MONTH), day = day.get(Calendar.DAY_OF_MONTH), daysOfWeek = Weekdays.NONE))
            }
        }) {
            DatePicker(picker, Modifier.pickerHeight(), title = null, colors = DatePickerDefaults.colors(containerColor = Color.Transparent))
        }
    }
    if (pausing) {
        val picker = key(original.id) {
            rememberDateRangePickerState(
                initialSelectedStartDateMillis = draft.pauseStartTime.takeIf { it > 0L }, initialSelectedEndDateMillis = draft.pauseEndTime.takeIf { it > 0L },
                initialDisplayedMonthMillis = draft.pauseStartTime.takeIf { it > 0L } ?: System.currentTimeMillis(), yearRange = thisYear..2100,
            )
        }
        ClockDialog({ pausing = false }, null, stringResource(android.R.string.ok), enabled = picker.selectedEndDateMillis != null, maxWidth = 440.dp, onConfirm = {
            val start = picker.selectedStartDateMillis
            val end = picker.selectedEndDateMillis
            // The picker speaks in UTC midnights; the pause runs from here's first to the end of its last day.
            if (start != null && end != null) onDraftChange(draft.copy(pauseStartTime = localDay(start, false), pauseEndTime = localDay(end, true)))
        }) {
            DateRangePicker(picker, Modifier.pickerHeight(), title = null, colors = DatePickerDefaults.colors(containerColor = Color.Transparent))
        }
    }
}

@Composable
private fun Modifier.pickerHeight() = heightIn(max = (LocalConfiguration.current.screenHeightDp.dp - 160.dp).coerceIn(180.dp, 560.dp))

private val EditorDigits by lazy { clockDigits(560, 92f) }

private fun localDay(utcMidnight: Long, end: Boolean): Long {
    val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMidnight }
    return Calendar.getInstance().apply {
        if (end) set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), 23, 59, 59)
        else set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(Calendar.MILLISECOND, if (end) 999 else 0)
    }.timeInMillis
}

@Composable
private fun WhenButton(text: String, icon: String, on: Boolean, modifier: Modifier, onClear: () -> Unit, onPick: () -> Unit) = MotionButton(
    onClick = if (on) onClear else onPick, text = text, icon = MotionSymbol(if (on) "close" else icon), selected = on, modifier = modifier,
    sizes = MotionButtonDefaults.sizes(height = 60.dp, fontSize = 16.sp, iconSize = 22.dp),
    states = MotionButtonDefaults.states(
        default = MotionButtonState(backgroundColor = colorScheme.secondaryContainer, contentColor = colorScheme.onSurface, cornerPercent = 50f),
        selected = MotionButtonState(backgroundColor = colorScheme.tertiaryContainer, contentColor = colorScheme.onTertiaryContainer, cornerPercent = 50f),
    ),
)

/** The week in the user's own order. A day fills and rounds when it is turned on, and its neighbours give way under the finger. */
@Composable
private fun RepeatDays(days: Weekdays, onChange: (Weekdays) -> Unit) {
    val context = LocalContext.current
    val order = remember { SettingsDAO.getWeekdayOrder(ClockApplication.getDefaultSharedPreferences(context)) }
    val locale = LocalConfiguration.current.locales[0]
    val long = remember(Locale.getDefault()) { java.text.DateFormatSymbols.getInstance().weekdays }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        order.getCalendarDays().forEach { day ->
            val on = days.isBitOn(day)
            MotionButton(
                onClick = { onChange(days.setBit(day, !on)) }, text = dayLetter(day, locale), selected = on,
                modifier = Modifier.weight(1f).semantics { contentDescription = long[day] },
                sizes = MotionButtonDefaults.sizes(height = 56.dp, fontSize = 20.sp),
                states = MotionButtonDefaults.states(
                    default = MotionButtonState(backgroundColor = colorScheme.secondaryContainer, contentColor = colorScheme.onSurface, cornerPercent = 50f,
                        fontAxes = MotionFontAxes(weight = 500, width = 100f, round = 200f)),
                    selected = MotionButtonState(backgroundColor = colorScheme.primary, contentColor = colorScheme.onPrimary, cornerPercent = 50f,
                        fontAxes = MotionFontAxes(weight = 800, width = 100f, round = 200f)),
                ),
            )
        }
    }
}

/** What an open dialog of [AlarmSettings] sets. */
private enum class Choosing { Challenge, SnoozePolicy, Crescendo, Snooze, Silence }

@Composable
private fun AlarmSettings(draft: AlarmUi, onDraftChange: (AlarmUi) -> Unit, onPickSound: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { ClockApplication.getDefaultSharedPreferences(context) }
    // The app's own "per alarm" switches say which of these an alarm may have for itself.
    val ownVolume = remember(prefs) { SettingsDAO.isPerAlarmVolumeEnabled(prefs) }
    val ownCrescendo = remember(prefs) { SettingsDAO.isPerAlarmCrescendoDurationEnabled(prefs) }
    val ownSilence = remember(prefs) { SettingsDAO.isPerAlarmAutoSilenceEnabled(prefs) }
    val flashes = remember(prefs) { SettingsDAO.shouldTurnOnBackFlashForTriggeredAlarm(prefs) }
    val loudest = remember(context) { (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getStreamMaxVolume(AudioManager.STREAM_ALARM) }
    var choosing by rememberSaveable { mutableStateOf<Choosing?>(null) }

    // Challenges are kept by alarm id, outside the alarm itself, and so outside the draft.
    var challenge by remember(draft.id) { mutableStateOf(AlarmChallengePrefs.get(context, draft.id)) }
    var policy by remember(draft.id) { mutableStateOf(AlarmChallengePrefs.getSnoozePolicy(context, draft.id)) }
    val sound = remember(draft.ringtoneUri) {
        draft.ringtoneUri?.let { runCatching { RingtoneManager.getRingtone(context, it.toUri())?.getTitle(context) }.getOrNull() } ?: "Default"
    }

    MotionTextField(
        value = draft.label.orEmpty(), onValueChange = { onDraftChange(draft.copy(label = it)) }, modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.label_description), icon = MotionSymbol("label"), clearable = true, corner = 28.dp,
        colors = MotionTextFieldDefaults.colors().copy(container = colorScheme.secondaryContainer),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    )
    Spacer(Modifier.height(12.dp))

    val rows = buildList<@Composable (MotionItemPosition) -> Unit> {
        add { SettingCard("music_note", "Sound", it, value = sound, onClick = onPickSound) }
        if (ownVolume) add {
            val volume = draft.alarmVolume.coerceIn(0, loudest)
            SettingCard("volume_up", "Volume", it, value = "$volume / $loudest", below = {
                Slider(volume.toFloat(), { v -> onDraftChange(draft.copy(alarmVolume = v.roundToInt())) }, valueRange = 0f..loudest.toFloat(), steps = (loudest - 1).coerceAtLeast(0))
            })
        }
        if (ownCrescendo) add { SettingCard("trending_up", "Gets louder", it, value = AlarmDurationOptions.Crescendo.labelFor(draft.crescendoDuration), onClick = { choosing = Choosing.Crescendo }) }
        add { SettingSwitch("vibration", "Vibrate", it, draft.vibrate) { v -> onDraftChange(draft.copy(vibrate = v)) } }
        add { SettingCard("extension", "Challenge to stop", it, value = challenge.label, onClick = { choosing = Choosing.Challenge }) }
        // Only means something once there is a challenge.
        if (challenge != AlarmChallenge.NONE) add { SettingCard("snooze", "Challenge to snooze", it, value = policy.label, onClick = { choosing = Choosing.SnoozePolicy }) }
        if (flashes) add { SettingSwitch("flashlight_on", "Flashlight", it, draft.flash) { v -> onDraftChange(draft.copy(flash = v)) } }
        if (ownSilence) {
            add { SettingCard("snooze", "Snooze for", it, value = AlarmDurationOptions.Snooze.labelFor(draft.snoozeDuration), onClick = { choosing = Choosing.Snooze }) }
            add { SettingCard("timer_off", "Silence after", it, value = AlarmDurationOptions.AutoSilence.labelFor(draft.autoSilenceDuration), onClick = { choosing = Choosing.Silence }) }
        }
        // A repeating alarm always comes back.
        if (!draft.daysOfWeek.isRepeating()) add { SettingSwitch("auto_delete", "Delete after it rings", it, draft.deleteAfterUse) { v -> onDraftChange(draft.copy(deleteAfterUse = v)) } }
    }
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing)) {
        rows.forEachIndexed { index, row -> row(positionIn(index, rows.size)) }
    }

    @Composable
    fun Duration(title: String, options: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) =
        ChoiceDialog(title, options.map { it.second }, { options.labelFor(it) }, selected, onSelect, { choosing = null })
    when (choosing) {
        Choosing.Challenge -> ChoiceDialog("Challenge to stop", AlarmChallenge.entries, { it.label }, challenge, {
            challenge = it
            AlarmChallengePrefs.set(context, draft.id, it)
        }, { choosing = null })
        Choosing.SnoozePolicy -> ChoiceDialog("Challenge to snooze", AlarmSnoozePolicy.entries, { it.label }, policy, {
            policy = it
            AlarmChallengePrefs.setSnoozePolicy(context, draft.id, it)
        }, { choosing = null }, text = "Without this, snoozing can put the challenge off forever.")
        Choosing.Crescendo -> Duration("Gets louder", AlarmDurationOptions.Crescendo, draft.crescendoDuration) { onDraftChange(draft.copy(crescendoDuration = it)) }
        Choosing.Snooze -> Duration("Snooze for", AlarmDurationOptions.Snooze, draft.snoozeDuration) { onDraftChange(draft.copy(snoozeDuration = it)) }
        Choosing.Silence -> Duration("Silence after", AlarmDurationOptions.AutoSilence, draft.autoSilenceDuration) { onDraftChange(draft.copy(autoSilenceDuration = it)) }
        null -> Unit
    }
}

@Composable
private fun SettingSwitch(icon: String, title: String, position: MotionItemPosition, on: Boolean, onChange: (Boolean) -> Unit) =
    SettingCard(icon, title, position, onClick = { onChange(!on) }) { MotionSwitch(on, onChange) }
