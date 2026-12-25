package com.feldman.clock.ui.alarm

import com.feldman.clock.ui.components.dayLetter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Color
import com.feldman.clock.ui.ShowSnackbar
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feldman.clock.R
import com.feldman.clock.alarm.AlarmConstants
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.settings.SettingsDAO
import com.feldman.clock.core.storage.provider.Alarm
import com.feldman.clock.core.util.NotificationPermissionHelper
import com.feldman.clock.ui.LocalFabExpandSource
import com.feldman.clock.ui.alarm.model.AlarmUi
import com.feldman.clock.ui.components.AlarmTimeDialog
import com.feldman.clock.ui.components.ClockEmptyPage
import com.feldman.clock.ui.components.ClockPage
import com.feldman.clock.ui.components.ColoredButton
import com.feldman.clock.ui.components.NotificationsOffCard
import com.feldman.clock.ui.components.SwipeToDelete
import com.feldman.clock.ui.components.clockDigits
import com.feldman.clock.ui.components.rememberMinute
import com.feldman.clock.ui.onboarding.WindingClock
import com.feldman.motion.LocalMotionNavigationPreview
import com.feldman.motion.MotionBottomBarSpacer
import com.feldman.motion.MotionCard
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSwitch
import com.feldman.motion.motionLanding
import com.feldman.motion.rememberMotionLevel
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive

/** How long before it rings an alarm can be dismissed from the list. */
private const val DismissWindow = 2 * DateUtils.HOUR_IN_MILLIS

@Composable
fun AlarmScreen(
    viewModel: AlarmViewModel = viewModel(),
    showSnackbar: ShowSnackbar = ShowSnackbar { _, _, _ -> },
    intent: Intent? = null,
    onFabClick: ((() -> Unit)?) -> Unit,
    onNavigate: (Dest) -> Unit,
    onBack: () -> Unit,
    isTab: Boolean,
) {
    val context = LocalContext.current
    val level = rememberMotionLevel()
    var canNotify by remember { mutableStateOf(NotificationPermissionHelper.hasNotificationPermission(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canNotify = NotificationPermissionHelper.hasNotificationPermission(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A page shown only under a back gesture neither takes the button nor answers intents.
    val previewing = LocalMotionNavigationPreview.current
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(previewing) {
        if (previewing) return@LaunchedEffect
        onFabClick { adding = true }
        viewModel.snackbarFlow.collectLatest { showSnackbar(it) }
    }
    LaunchedEffect(intent, previewing) {
        if (!previewing && intent?.getBooleanExtra(AlarmConstants.ALARM_CREATE_NEW_INTENT_EXTRA, false) == true) adding = true
    }

    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val is24Hour = viewModel.is24HourFormat()

    // Its time alone, without the rest of the editor.
    var timing by remember { mutableStateOf<AlarmUi?>(null) }
    val asked = intent?.getLongExtra(AlarmConstants.SCROLL_TO_ALARM_INTENT_EXTRA, Alarm.INVALID_ID) ?: Alarm.INVALID_ID
    var answered by remember(intent) { mutableStateOf(false) }
    LaunchedEffect(asked, alarms) {
        if (asked == Alarm.INVALID_ID || answered) return@LaunchedEffect
        timing = alarms.firstOrNull { it.id == asked } ?: return@LaunchedEffect
        answered = true
    }

    val grid = rememberLazyGridState()
    // Alarms that were there when the page was opened are simply there; one made after that lands.
    val known = remember { HashSet<Long>() }
    var settled by remember { mutableStateOf(false) }
    val ids = alarms.map { it.id }
    if (loaded && !settled) { known += ids; settled = true }
    LaunchedEffect(ids, settled) {
        if (!settled) return@LaunchedEffect
        val new = ids.indexOfFirst { it !in known }
        known += ids
        if (new >= 0) grid.animateScrollToItem((new + if (canNotify) 0 else 1).coerceAtMost(grid.layoutInfo.totalItemsCount))
    }
    val now = rememberMinute()
    val deleted = stringResource(R.string.alarm_deleted)
    val undo = stringResource(R.string.undo)

    ClockPage(stringResource(R.string.alarms_title), onBack = if (isTab) null else onBack, onSettings = { onNavigate(Dest.Settings) }) {
        if (loaded && alarms.isEmpty()) Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 12.dp)) {
            if (!canNotify) NotificationsOffCard(stringResource(R.string.alarms_cannot_ring))
            ClockEmptyPage(
                art = { WindingClock(size = it) }, title = stringResource(R.string.alarms_empty_title), line = stringResource(R.string.alarms_empty_line),
                modifier = Modifier.weight(1f),
            )
        } else BoxWithConstraints(Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp)) {
            val gap = MotionSectionDefaults.ItemSpacing
            val columns = ((maxWidth + gap) / ((if (maxWidth > 560.dp) 190.dp else 148.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f) + gap)).toInt().coerceAtLeast(1)
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns), state = grid,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = MotionSectionDefaults.outerCornerRadius(), topEnd = MotionSectionDefaults.outerCornerRadius())),
                verticalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
                horizontalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
            ) {
                val moves = if (level == MotionLevel.NONE) null else spring<androidx.compose.ui.unit.IntOffset>(0.78f, 380f)
                if (!canNotify) item(key = "notifications", span = { GridItemSpan(maxLineSpan) }) {
                    NotificationsOffCard(stringResource(R.string.alarms_cannot_ring), Modifier.animateItem(placementSpec = moves).padding(bottom = 6.dp))
                }
                itemsIndexed(alarms, key = { _, alarm -> alarm.id }) { index, alarm ->
                    // Cards beside each other are as tall as one another.
                    val row = index / columns * columns
                    val lined = (row until minOf(row + columns, alarms.size)).any { alarms[it].line(context).isNotEmpty() }
                    SwipeToDelete(alarm.id, {
                        viewModel.deleteAlarm(alarm)
                        showSnackbar(deleted, undo) { viewModel.restoreAlarm(alarm) }
                    }, MotionItemPosition.Alone, Modifier.animateItem(null, moves, null).motionLanding(remember { settled && alarm.id !in known })) {
                        AlarmCard(
                            alarm, is24Hour, now, lined,
                            onOpen = { viewModel.editingDraft = alarm; onNavigate(Dest.AlarmEditor(alarm.id)) },
                            onTime = { timing = alarm },
                            onToggle = { viewModel.toggleAlarm(alarm, it) },
                            onDismiss = {
                                when {
                                    alarm.ringing -> viewModel.dismissRinging(alarm)
                                    alarm.snoozingUntil != null -> viewModel.dismissSnooze(alarm)
                                    else -> viewModel.dismissUpcoming(alarm)
                                }
                            },
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { MotionBottomBarSpacer() }
            }
        }
    }

    timing?.let { alarm ->
        AlarmTimeDialog(
            stringResource(R.string.alarm_edit_time), alarm.hour, alarm.minutes, is24Hour, onDismissRequest = { timing = null },
            onConfirm = { hour, minute -> viewModel.updateAlarm(alarm.copy(hour = hour, minutes = minute, enabled = true)); timing = null },
            until = { hour, minute -> alarm.nextRing(hour, minute) - System.currentTimeMillis() },
        )
    }
    if (adding) {
        AlarmTimeDialog(
            stringResource(R.string.alarm_new), 7, 0, is24Hour,
            onDismissRequest = { adding = false }, onConfirm = viewModel::addAlarm, expandFrom = LocalFabExpandSource.current,
        )
    }
}

/** When this alarm would next ring if it were set to [hour]:[minute]. */
fun AlarmUi.nextRing(hour: Int, minute: Int): Long {
    val now = Calendar.getInstance()
    val then = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    if (year != 0 && day != 0) {
        then.set(year, month, day)
        if (then.after(now)) return then.timeInMillis
        then.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
    }
    repeat(8) {
        if (then.after(now) && (!daysOfWeek.isRepeating() || daysOfWeek.isBitOn(then.get(Calendar.DAY_OF_WEEK)))) return then.timeInMillis
        then.add(Calendar.DAY_OF_MONTH, 1)
    }
    return then.timeInMillis
}

/** What a card says under its time: its name, and anything out of the ordinary about when it rings. */
private fun AlarmUi.line(context: Context): String = listOfNotNull(
    label?.ifBlank { null },
    when {
        ringing -> context.getString(R.string.alarm_ringing_now)
        snoozingUntil != null -> context.getString(R.string.alarm_alert_snooze_until, snoozingUntil)
        year != 0 && day != 0 -> dayText(context, Calendar.getInstance().also { it.set(year, month, day) })
        else -> null
    },
).joinToString(" · ")

/** "Today", "Tomorrow" or the date. */
fun dayText(context: Context, time: Calendar): String {
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
    fun Calendar.sameDay(other: Calendar) = get(Calendar.YEAR) == other.get(Calendar.YEAR) && get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        time.sameDay(Calendar.getInstance()) -> context.getString(R.string.alarm_today)
        time.sameDay(tomorrow) -> context.getString(R.string.alarm_tomorrow)
        else -> DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd"), time).toString()
    }
}

fun alarmTimeText(hour: Int, minute: Int, is24Hour: Boolean): Pair<String, String?> {
    val time = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }
    return DateFormat.format(if (is24Hour) "HH:mm" else "h:mm", time).toString() to if (is24Hour) null else DateFormat.format("aa", time).toString()
}

/**
 * An alarm: its time in digits as tall and narrow as they come, the days it repeats on and its
 * switch. Turned on, its colour floods out of the switch over the card and the digits wake up;
 * turned off they fall thin and pale. While there is something to stop, that takes the place of the days.
 */
@Composable
private fun AlarmCard(
    alarm: AlarmUi, is24Hour: Boolean, now: Long, lined: Boolean, onOpen: () -> Unit, onTime: () -> Unit, onToggle: (Boolean) -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val level = rememberMotionLevel()
    val on = alarm.enabled
    fun <T> spec(stiffness: Float, damping: Float = 1f) = if (level == MotionLevel.NONE) snap<T>() else spring<T>(damping, stiffness)
    val awake by animateFloatAsState(if (on) 1f else 0f, spec(300f, if (level >= MotionLevel.MEDIUM) 0.6f else 1f), label = "alarmAwake")
    val flood by animateFloatAsState(if (on) 1f else 0f, if (level == MotionLevel.NONE) snap() else tween(380, easing = FastOutSlowInEasing), label = "alarmFlood")
    val lit = if (alarm.ringing) colorScheme.tertiaryContainer else colorScheme.secondaryContainer
    val ink by animateColorAsState(when {
        alarm.ringing -> colorScheme.onTertiaryContainer
        on -> colorScheme.onSecondaryContainer
        else -> colorScheme.onSurfaceVariant
    }, spec(500f), label = "alarmInk")
    val weight = (200 + 200 * awake).roundToInt()
    val round = (100 * awake).coerceIn(0f, 100f).roundToInt()
    val family = remember(weight, round) { clockDigits(weight, 25f, round.toFloat()) }

    val left = alarm.upcomingInstanceTime?.let { it.timeInMillis - maxOf(now, System.currentTimeMillis()) }
    val actionable = alarm.ringing || alarm.snoozingUntil != null || on && left != null && left in 0..DismissWindow
    val line = alarm.line(context)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(alarm.ringing, level) {
        if (!alarm.ringing || level < MotionLevel.MEDIUM || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) { shake.snapTo(0f); return@LaunchedEffect }
        while (isActive) { shake.snapTo(1f); shake.animateTo(0f, tween(1500, easing = LinearEasing)) }
    }

    MotionCard(MotionItemPosition.Alone, containerColor = colorScheme.surfaceContainerHigh, contentPadding = 0.dp) {
        Column(Modifier.fillMaxWidth().drawBehind {
            if (flood <= 0f) return@drawBehind
            // Out of the switch, to the corner farthest from it.
            val x = 38.dp.toPx().let { if (layoutDirection == LayoutDirection.Ltr) size.width - it else it }
            val y = size.height - 36.dp.toPx()
            drawCircle(lit, hypot(size.width, y) * flood, Offset(x, y), alpha = (flood * 3f).coerceAtMost(1f))
        }.clickable(onClick = onOpen).padding(12.dp)) {
            AlarmDigits(alarm, is24Hour, family, ink, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = stringResource(R.string.alarm_edit_time), onClick = onTime).graphicsLayer {
                    val t = 1f - shake.value
                    val fade = (1f - t / 0.5f).coerceIn(0f, 1f)
                    rotationZ = if (shake.value == 0f) 0f else fade * fade * 3.5f * sin(t * 12f * 2f * PI.toFloat())
                })
            if (lined) Text(line, Modifier.padding(horizontal = 4.dp).padding(bottom = 4.dp), style = typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedContent(actionable, Modifier.weight(1f), transitionSpec = {
                    (fadeIn(spec(500f)) + scaleIn(spec(500f, 0.6f), 0.7f)) togetherWith fadeOut(tween(100)) using SizeTransform(clip = false)
                }, contentAlignment = Alignment.Center, label = "alarmAction") { action ->
                    if (action) ColoredButton(
                        stringResource(if (alarm.ringing) R.string.timer_stop else R.string.alarm_alert_dismiss_text), null,
                        if (alarm.ringing) colorScheme.tertiary else colorScheme.primary, if (alarm.ringing) colorScheme.onTertiary else colorScheme.onPrimary,
                        Modifier.fillMaxWidth(), height = 48.dp, onClick = onDismiss,
                    ) else DayLetters(alarm, ink)
                }
                val name = stringResource(R.string.alarm_enabled)
                MotionSwitch(on, onToggle, Modifier.semantics { contentDescription = name })
            }
        }
    }
}

/** The time across the whole card; on a twelve hour clock the half of the day stands under the minutes. */
@Composable
private fun AlarmDigits(alarm: AlarmUi, is24Hour: Boolean, family: FontFamily, ink: Color, modifier: Modifier) {
    val calendar = remember(alarm.hour, alarm.minutes) { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, alarm.hour); set(Calendar.MINUTE, alarm.minutes) } }
    val timeMeasurer = rememberTextMeasurer()
    BoxWithConstraints(
        modifier.clearAndSetSemantics { contentDescription = DateFormat.format(if (is24Hour) "HH:mm" else "hh:mm aa", calendar).toString() },
        contentAlignment = Alignment.Center,
    ) {
        // Digits are 0.7 of their font size tall. The card grows with its width up to a point; past it the digits stop growing.
        val height = (maxWidth * 0.7f).coerceIn(128.dp, 176.dp)
        val timeStyle = TextStyle(
            fontFamily = family, fontSize = with(LocalDensity.current) { minOf(maxWidth * 0.96f, height / 0.72f).toSp() }, fontFeatureSettings = "tnum",
            textDirection = TextDirection.Ltr, textAlign = TextAlign.Center, platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            if (is24Hour) Text(DateFormat.format("HHmm", calendar).toString(), Modifier.fillMaxWidth().wrapContentHeight(unbounded = true),
                style = timeStyle, color = ink, maxLines = 1, softWrap = false)
            else TwelveHourDigits(calendar, timeStyle, ink, timeMeasurer)
        }
    }
}

@Composable
private fun TwelveHourDigits(calendar: Calendar, timeStyle: TextStyle, timeColor: Color, timeMeasurer: TextMeasurer) {
    val hours = DateFormat.format("hh", calendar).toString()
    val minutes = DateFormat.format("mm", calendar).toString()
    val period = DateFormat.format("aa", calendar).toString()
    val minuteStyle = timeStyle.copy(fontSize = timeStyle.fontSize * 0.72f)
    val hourWidth = timeMeasurer.measure(hours, timeStyle).size.width
    val minuteWidth = timeMeasurer.measure(minutes, minuteStyle).size.width
    val periodStyle = typography.titleMedium.copy(
        fontFamily = MotionFonts.feldman(weight = 350, width = 125f, round = 0f),
        fontSize = 22.sp,
        textAlign = TextAlign.Center
    )
    val periodWidth = timeMeasurer.measure(period, periodStyle).size.width
    val fittedPeriodStyle = periodStyle.copy(
        fontSize = periodStyle.fontSize * (minuteWidth.toFloat() / periodWidth)
    )
    val fontResolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    fun inkBounds(text: String, style: TextStyle): android.graphics.Rect {
        val paint = android.graphics.Paint().apply {
            typeface = fontResolver.resolve(
                style.fontFamily,
                style.fontWeight ?: FontWeight.Normal,
                style.fontStyle ?: androidx.compose.ui.text.font.FontStyle.Normal,
                style.fontSynthesis ?: androidx.compose.ui.text.font.FontSynthesis.All
            ).value as android.graphics.Typeface
            textSize = with(density) { style.fontSize.toPx() }
        }
        return android.graphics.Rect().also { paint.getTextBounds(text, 0, text.length, it) }
    }
    val hourInk = inkBounds(hours, timeStyle)
    val minuteInk = inkBounds(minutes, minuteStyle)
    val periodInk = inkBounds(period, fittedPeriodStyle)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Layout(content = {
            Text(
                hours, style = timeStyle, color = timeColor, maxLines = 1, softWrap = false,
                modifier = Modifier.width(with(density) { hourWidth.toDp() })
            )
            Text(
                minutes, style = minuteStyle, color = timeColor, maxLines = 1, softWrap = false,
                modifier = Modifier.width(with(density) { minuteWidth.toDp() })
            )
            Text(
                period, style = fittedPeriodStyle, color = timeColor, maxLines = 1, softWrap = false,
                modifier = Modifier.width(with(density) { minuteWidth.toDp() })
            )
        }) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
            val (hourText, minuteText, periodText) = measurables.map { it.measure(loose) }
            val gap = MotionSectionDefaults.ItemSpacing.roundToPx()
            val height = constraints.maxHeight
            val top = (height - hourInk.height()) / 2
            layout(hourText.width + gap + minuteText.width, height) {
                // Align the actual glyph edges; font ascent/descent include unused space.
                hourText.place(0, top - hourText[FirstBaseline] - hourInk.top)
                minuteText.place(hourText.width + gap, top - minuteText[FirstBaseline] - minuteInk.top)
                periodText.place(hourText.width + gap, top + hourInk.height() - periodText[FirstBaseline] - periodInk.bottom)
            }
        }
    }
}

/** The days it repeats on, bold among the ones it does not. */
@Composable
private fun DayLetters(alarm: AlarmUi, ink: Color) {
    val context = LocalContext.current
    val order = remember { SettingsDAO.getWeekdayOrder(ClockApplication.getDefaultSharedPreferences(context)) }
    val locale = LocalConfiguration.current.locales[0]
    BoxWithConstraints(Modifier.clearAndSetSemantics { contentDescription = alarm.daysOfWeek.toString(context, order) }, contentAlignment = Alignment.Center) {
        // Seven bold letters are 5.2 font sizes wide with their gaps: on a narrow card they shrink to stay whole.
        val size = with(LocalDensity.current) { minOf(19.sp.toDp(), maxWidth / 5.2f).toSp() }
        Row(horizontalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing, Alignment.CenterHorizontally)) {
            order.getCalendarDays().forEach { day ->
                val on = alarm.daysOfWeek.isBitOn(day)
                Text(dayLetter(day, locale), color = ink.copy(alpha = if (on) 1f else 0.6f), fontSize = size, softWrap = false,
                    fontFamily = MotionFonts.feldman(weight = if (on) 650 else 350, width = 50f, round = if (on) 100f else 0f))
            }
        }
    }
}
