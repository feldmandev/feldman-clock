package com.feldman.clock.ui.standby.pages

import com.feldman.clock.ui.settings.ChoiceItem
import com.feldman.clock.ui.components.BarAction
import com.feldman.clock.ui.settings.SettingsScaffold

import android.content.Intent
import com.feldman.clock.ui.settings.ClockStylePreview
import com.feldman.clock.ui.settings.LayoutPreview
import com.feldman.clock.ui.settings.WidthPreview
import com.feldman.clock.ui.settings.ColorDot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import com.feldman.clock.ui.components.Choices
import com.feldman.clock.ui.components.ColorChoices
import com.feldman.clock.ui.components.IconChoices
import com.feldman.clock.ui.components.WallpaperChoice
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.core.data.DataModel.*
import com.feldman.clock.settings.SettingsDAO
import com.feldman.clock.ui.standby.activities.PreviewActivity
import com.feldman.clock.ui.standby.util.color.toComposeColor
import com.feldman.clock.settings.PreferencesKeys
import androidx.core.content.edit
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.ui.settings.SettingsCategoryColor
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandbySettingsPage(
    showTitle: Boolean = true,
    onFabClick: ((() -> Unit)?) -> Unit,
    onNavigate: (Dest) -> Unit,
    onBack: () -> Unit,
    isTab: Boolean
) {

    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onFabClick {
            context.startActivity(
                Intent(
                    context,
                    PreviewActivity::class.java
                )
            )
        }
    }

    val prefs = remember {
        ClockApplication.getDefaultSharedPreferences(context)
    }
    val rotationOptions = listOf(
        RotationMode.Auto,
        RotationMode.Portrait,
        RotationMode.Landscape
    )

    class StandbySettingsState(prefs: SharedPreferences) {
        var currentStyle by mutableStateOf(SettingsDAO.getStandbyClockStyle(prefs))
        var currentRotation by mutableStateOf(RotationMode.from(SettingsDAO.getStandbyRotationMode(prefs)))
        var showSeconds by mutableStateOf(SettingsDAO.areStandbyClockSecondsDisplayed(prefs))
        var dynamicColor by mutableStateOf(SettingsDAO.getStandbyDynamicColor(prefs))
        var vibrantPalette by mutableStateOf(SettingsDAO.getStandbyVibrantPalette(prefs))
        var singleColorMode by mutableStateOf(SettingsDAO.getStandbySingleColorMode(prefs))
        var selectedColor by mutableStateOf(SettingsDAO.getStandbyClockColorPicker(prefs).toComposeColor())
        var selectedHourColor by mutableStateOf(SettingsDAO.getStandbyHourColorPicker(prefs).toComposeColor())
        var selectedMinuteColor by mutableStateOf(SettingsDAO.getStandbyMinuteColorPicker(prefs).toComposeColor())
        var selectedDateColor by mutableStateOf(SettingsDAO.getStandbyDateColorPicker(prefs).toComposeColor())
        var selectedNextAlarmColor by mutableStateOf(SettingsDAO.getStandbyNextAlarmColorPicker(prefs).toComposeColor())
        var showDate by mutableStateOf(SettingsDAO.getStandbyShowDate(prefs))
        var showNextAlarm by mutableStateOf(SettingsDAO.getStandbyShowNextAlarm(prefs))
        var dateFormat by mutableStateOf(SettingsDAO.getStandbyDateFormat(prefs))
        var dateSize by mutableFloatStateOf(SettingsDAO.getStandbyDateSizePercent(prefs).toFloat())
        var dateSpacing by mutableFloatStateOf(SettingsDAO.getStandbyDateSpacingDp(prefs).toFloat())

        var scale by mutableFloatStateOf(SettingsDAO.getStandbyScalePercent(prefs).toFloat())
        var clockWeight by mutableFloatStateOf(SettingsDAO.getStandbyClockWeightPercent(prefs).toFloat())
        var clockWidth by mutableFloatStateOf(SettingsDAO.getStandbyClockWidthPercent(prefs).toFloat())
        var automaticClockWidth by mutableStateOf(SettingsDAO.getStandbyAutomaticClockWidth(prefs))
        var clockRoundness by mutableFloatStateOf(SettingsDAO.getStandbyClockRoundnessPercent(prefs).toFloat())
        var timeSpacing by mutableFloatStateOf(SettingsDAO.getStandbyTimeSpacingDp(prefs).toFloat())
        var currentLayout by mutableStateOf(SettingsDAO.getStandbyPageLayout(prefs))
    }

    val state = remember { StandbySettingsState(prefs) }

    val options = listOf(
        ClockStyle.DIGITAL_SPLIT_12,
        ClockStyle.DIGITAL_SPLIT_24,
        ClockStyle.ANALOG
    )
    val isSplitClock = state.currentStyle == ClockStyle.DIGITAL_SPLIT_12 ||
        state.currentStyle == ClockStyle.DIGITAL_SPLIT_24

    SettingsScaffold(
        "Standby", if (isTab) null else onBack, SettingsCategoryColor.STANDBY,
        if (isTab) listOf(BarAction("settings", "Settings", turns = true) { onNavigate(Dest.Settings) }) else emptyList(),
    ) {

        Title("Clock style")
        Item {
            Choices(listOf("12-hour", "24-hour", "Analog"), options.indexOf(state.currentStyle).coerceAtLeast(0), { index ->
                state.currentStyle = options[index]
                prefs.edit { putInt(PreferencesKeys.KEY_STANDBY_CLOCK_STYLE, options[index].ordinal) }
            }, height = 112.dp) { index, ink, chosen -> ClockStylePreview(options[index], ink, chosen) }
        }

        Title("Layout")
        val layouts = listOf(StandbyPageLayout.PAGER, StandbyPageLayout.SPLIT)
        Item {
            Choices(listOf("Pager", "Split"), layouts.indexOf(state.currentLayout).coerceAtLeast(0), { index ->
                state.currentLayout = layouts[index]
                SettingsDAO.setStandbyPageLayout(prefs, layouts[index])
            }) { index, ink, chosen -> LayoutPreview(layouts[index], ink, chosen) }
        }

        Title("Rotation")
        Item {
            IconChoices(
                listOf("Auto" to "screen_rotation", "Portrait" to "stay_current_portrait", "Landscape" to "stay_current_landscape"),
                rotationOptions.indexOf(state.currentRotation).coerceAtLeast(0), { index ->
                    state.currentRotation = rotationOptions[index]
                    prefs.edit { putInt(PreferencesKeys.KEY_STANDBY_ROTATION_MODE, rotationOptions[index].ordinal) }
                },
            )
        }

        // ───────────────────── Display ─────────────────────
        Title("Display")

        Section {
            SwitchItem(
                title = "Show seconds",
                description = "Display seconds on the clock",
                visible = !isSplitClock,
                checked = state.showSeconds,
                onCheckedChange = { enabled ->
                    state.showSeconds = enabled
                    prefs.edit {
                        putBoolean(
                            PreferencesKeys.KEY_DISPLAY_STANDBY_CLOCK_SECONDS,
                            enabled
                        )
                    }
                }
            )
            SwitchItem(
                title = "Show day and date",
                description = "Dock the day and date below the time",
                visible = isSplitClock,
                checked = state.showDate,
                onCheckedChange = { enabled ->
                    state.showDate = enabled
                    prefs.edit { putBoolean(PreferencesKeys.KEY_STANDBY_SHOW_DATE, enabled) }
                }
            )
            SwitchItem(
                title = "Show next alarm",
                description = "Show the next scheduled alarm below the time",
                visible = isSplitClock,
                checked = state.showNextAlarm,
                onCheckedChange = { enabled ->
                    state.showNextAlarm = enabled
                    prefs.edit { putBoolean(PreferencesKeys.KEY_STANDBY_SHOW_NEXT_ALARM, enabled) }
                }
            )
        }

        // ───────────────────── Colour ─────────────────────
        val swatches = TEXT_SWATCHES.map { it.second }
        val swatchNames = TEXT_SWATCHES.map { it.first }
        Title("Color")
        if (!isSplitClock) {
            Item {
                WallpaperChoice(state.dynamicColor) {
                    state.dynamicColor = true
                    prefs.edit { putBoolean(PreferencesKeys.KEY_STANDBY_DYNAMIC_COLOR, true) }
                }
            }
            Item {
                ColorChoices(swatches, if (state.dynamicColor) -1 else swatches.indexOf(state.selectedColor), { index ->
                    state.selectedColor = swatches[index]
                    state.dynamicColor = false
                    prefs.edit {
                        putInt(PreferencesKeys.KEY_STANDBY_CLOCK_COLOR_PICKER, swatches[index].toArgb())
                        putBoolean(PreferencesKeys.KEY_STANDBY_DYNAMIC_COLOR, false)
                    }
                }, names = swatchNames)
            }
            if (state.currentStyle == ClockStyle.DIGITAL || !state.dynamicColor) Section {
                SwitchItem(
                    title = "Single color mode",
                    description = "Use one color for all digits instead of multiple colors",
                    visible = state.currentStyle == ClockStyle.DIGITAL,
                    checked = state.singleColorMode,
                    onCheckedChange = { enabled ->
                        state.singleColorMode = enabled
                        prefs.edit { putBoolean(PreferencesKeys.KEY_STANDBY_SINGLE_COLOR_MODE, enabled) }
                    }
                )
                SwitchItem(
                    title = "Vibrant colors",
                    description = "Use more saturated, expressive colors",
                    visible = !state.dynamicColor,
                    checked = state.vibrantPalette,
                    onCheckedChange = { enabled ->
                        state.vibrantPalette = enabled
                        prefs.edit { putBoolean(PreferencesKeys.KEY_STANDBY_VIBRANT_PALETTE, enabled) }
                    }
                )
            }
        } else {
            // One grid of colours for the whole clock; the row above says which part of it they are for.
            val parts = listOfNotNull(
                StandbyPart("Hour", state.selectedHourColor, PreferencesKeys.KEY_STANDBY_HOUR_COLOR_PICKER) { state.selectedHourColor = it },
                StandbyPart("Minute", state.selectedMinuteColor, PreferencesKeys.KEY_STANDBY_MINUTE_COLOR_PICKER) { state.selectedMinuteColor = it },
                if (state.showDate) StandbyPart("Date", state.selectedDateColor, PreferencesKeys.KEY_STANDBY_DATE_COLOR_PICKER) { state.selectedDateColor = it } else null,
                if (state.showNextAlarm) StandbyPart("Alarm", state.selectedNextAlarmColor, PreferencesKeys.KEY_STANDBY_NEXT_ALARM_COLOR_PICKER) { state.selectedNextAlarmColor = it } else null,
            )
            var partName by rememberSaveable { mutableStateOf("Hour") }
            val part = parts.firstOrNull { it.name == partName } ?: parts.first()
            Item {
                Choices(parts.map { it.name }, parts.indexOf(part), { partName = parts[it].name }) { index, ink, chosen ->
                    ColorDot(parts[index].color, ink, chosen)
                }
            }
            Item {
                ColorChoices(swatches, swatches.indexOf(part.color), { index ->
                    part.set(swatches[index])
                    prefs.edit { putInt(part.key, swatches[index].toArgb()) }
                }, names = swatchNames)
            }

            if (state.showDate) {
                Title("Day and date")
                Section {
                    ChoiceItem(
                        label = "Format",
                        options = STANDBY_DATE_FORMATS.map { it.first },
                        selected = STANDBY_DATE_FORMATS
                            .firstOrNull { it.second == state.dateFormat }
                            ?.first
                            ?: STANDBY_DATE_FORMATS.first().first,
                        onSelected = { label ->
                            state.dateFormat = STANDBY_DATE_FORMATS
                                .firstOrNull { it.first == label }
                                ?.second
                                ?: STANDBY_DATE_FORMATS.first().second
                            prefs.edit {
                                putString(PreferencesKeys.KEY_STANDBY_DATE_FORMAT, state.dateFormat)
                            }
                        }
                    )
                    Item {
                        ClockAppearanceSlider(
                            title = "Date size",
                            value = state.dateSize,
                            valueRange = 60f..140f,
                            onValueChange = { state.dateSize = it },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putInt(PreferencesKeys.KEY_STANDBY_DATE_SIZE_PERCENT, state.dateSize.toInt())
                                }
                            }
                        )
                    }
                    Item {
                        ClockAppearanceSlider(
                            title = "Space below time",
                            value = state.dateSpacing,
                            valueRange = 0f..24f,
                            suffix = " dp",
                            onValueChange = { state.dateSpacing = it },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putInt(PreferencesKeys.KEY_STANDBY_DATE_SPACING_DP, state.dateSpacing.toInt())
                                }
                            }
                        )
                    }
                }
            }
        }

        // ───────────────────── Split clock appearance ─────────────────────
        if (isSplitClock) {

            Title("Clock appearance")

            Section {
                Item {
                    ClockAppearanceSlider(
                        title = "Overall size",
                        value = state.scale,
                        valueRange = 50f..150f,
                        onValueChange = { state.scale = it },
                        onValueChangeFinished = {
                            prefs.edit { putInt(PreferencesKeys.KEY_STANDBY_SCALE_PERCENT, state.scale.toInt()) }
                        }
                    )
                }
                Item {
                    ClockAppearanceSlider(
                        title = "Time spacing",
                        value = state.timeSpacing,
                        valueRange = 0f..24f,
                        suffix = " dp",
                        onValueChange = { state.timeSpacing = it },
                        onValueChangeFinished = {
                            prefs.edit {
                                putInt(PreferencesKeys.KEY_STANDBY_TIME_SPACING_DP, state.timeSpacing.toInt())
                            }
                        }
                    )
                }
                Item {
                    ClockAppearanceSlider(
                        title = "Stroke weight",
                        value = state.clockWeight,
                        valueRange = 70f..130f,
                        onValueChange = { state.clockWeight = it },
                        onValueChangeFinished = {
                            prefs.edit {
                                putInt(PreferencesKeys.KEY_STANDBY_CLOCK_WEIGHT_PERCENT, state.clockWeight.toInt())
                            }
                        }
                    )
                }
                Item {
                    ClockAppearanceSlider(
                        title = "Roundness",
                        value = state.clockRoundness,
                        valueRange = 0f..200f,
                        onValueChange = { state.clockRoundness = it },
                        onValueChangeFinished = {
                            prefs.edit {
                                putInt(PreferencesKeys.KEY_STANDBY_CLOCK_ROUNDNESS_PERCENT, state.clockRoundness.toInt())
                            }
                        }
                    )
                }
            }

            Title("Digit width")
            Item {
                Choices(listOf("Auto", "Thin", "Normal", "Wide"), when {
                    state.automaticClockWidth -> 0
                    state.clockWidth < 85f -> 1
                    state.clockWidth < 145f -> 2
                    else -> 3
                }, { index ->
                    state.automaticClockWidth = index == 0
                    if (index > 0) state.clockWidth = listOf(50f, 100f, 151f)[index - 1]
                    prefs.edit {
                        putBoolean(PreferencesKeys.KEY_STANDBY_CLOCK_WIDTH_AUTO, index == 0)
                        if (index > 0) putInt(PreferencesKeys.KEY_STANDBY_CLOCK_WIDTH_PERCENT, state.clockWidth.toInt())
                    }
                }) { index, ink, chosen -> WidthPreview(index, ink, chosen) }
            }
            Section(visible = !state.automaticClockWidth) {
                Item {
                    ClockAppearanceSlider(
                        title = "Exact width",
                        value = state.clockWidth,
                        valueRange = 25f..151f,
                        suffix = "",
                        onValueChange = { state.clockWidth = it },
                        onValueChangeFinished = {
                            prefs.edit { putInt(PreferencesKeys.KEY_STANDBY_CLOCK_WIDTH_PERCENT, state.clockWidth.toInt()) }
                        }
                    )
                }
            }
        }
        Item {
            Spacer(Modifier.height(100.dp))
        }
    }
}

@Composable
private fun ClockAppearanceSlider(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    suffix: String = "%",
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text("${value.toInt()}$suffix", style = MaterialTheme.typography.titleMedium, color = colorScheme.primary)
        }
        Slider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished
        )
    }
}

/** A part of the standby clock that has a colour of its own. */
private class StandbyPart(val name: String, val color: Color, val key: String, val set: (Color) -> Unit)

private val STANDBY_DATE_FORMATS = listOf(
    "Fri, Aug 21" to "EEE, MMM d",
    "Friday, August 21" to "EEEE, MMMM d",
    "Fri 21 August" to "EEE d MMMM",
    "Fri • 21/08" to "EEE • dd/MM",
    "Fri • 08/21" to "EEE • MM/dd",
    "2026-08-21" to "yyyy-MM-dd"
)

val TEXT_SWATCHES = listOf(
    "White" to Color.White,
    "Periwinkle" to Color(0xFFB8C4FF),
    "Red" to Color(0xFFFF5252),
    "Orange" to Color(0xFFFF6D00),
    "Yellow" to Color(0xFFFFD600),
    "Green" to Color(0xFF00E676),
    "Mint" to Color(0xFF69F0AE),
    "Teal" to Color(0xFF64FFDA),
    "Cyan" to Color(0xFF00E5FF),
    "Light Blue" to Color(0xFF40C4FF),
    "Blue" to Color(0xFF2962FF),
    "Indigo" to Color(0xFF8C9EFF),
    "Purple" to Color(0xFF7C4DFF),
    "Lavender" to Color(0xFFB388FF),
    "Magenta" to Color(0xFFE040FB),
    "Pink" to Color(0xFFFF80AB),
    "Coral" to Color(0xFFFF8A80),
    "Amber" to Color(0xFFFFAB40)
)

fun weightLabel(w: Int): String = when (w) {
    100 -> "100 — Thin"
    200 -> "200 — ExtraLight"
    300 -> "300 — Light"
    400 -> "400 — Normal"
    500 -> "500 — Medium"
    600 -> "600 — SemiBold"
    700 -> "700 — Bold"
    800 -> "800 — ExtraBold"
    900 -> "900 — Black"
    else -> "$w"
}
