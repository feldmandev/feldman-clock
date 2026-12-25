package com.feldman.clock.appcontrol

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.appfunctions.AppFunctionContext
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.service.AppFunction
import com.feldman.clock.appcontrol.settings.SettingCodec
import com.feldman.clock.appcontrol.settings.SettingDefinition
import com.feldman.clock.ui.widgets.AnalogClockWidgetProvider
import com.feldman.clock.ui.widgets.ClockWidgetRenderer
import com.feldman.clock.ui.widgets.DigitalClockWidgetProvider
import com.feldman.clock.ui.widgets.WidgetPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Home-screen clock widgets and their per-widget options, the ones the widget's configuration
 * screen edits. Writes go through [WidgetPrefs] and are pushed with [ClockWidgetRenderer.refresh],
 * as that screen does on every change.
 */
class WidgetFunctions(context: Context) {

    private val context = context.applicationContext

    /**
     * Lists the clock widgets on the home screen with each one's options and current values.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return Every placed analog and digital clock widget.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun listWidgets(appFunctionContext: AppFunctionContext): List<WidgetInfo> = withContext(Dispatchers.IO) {
        placed().map { (id, analog) -> info(id, analog) }
    }

    /**
     * Changes one option of a clock widget and redraws it.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param widgetId Widget id from listWidgets.
     * @param key An option key from that widget's settings in listWidgets, for example showDate.
     * @param value The new value, encoded as the option's type says.
     * @return The widget with its options after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun configureWidget(
        appFunctionContext: AppFunctionContext,
        widgetId: Int,
        key: String,
        value: String,
    ): WidgetInfo = withContext(Dispatchers.IO) {
        val widgets = placed()
        val analog = widgets[widgetId]
            ?: throw AppFunctionElementNotFoundException(
                "No clock widget with id $widgetId. Placed widget ids: " +
                    widgets.keys.joinToString(", ").ifEmpty { "none" } + "."
            )
        val options = options(widgetId, analog)
        translateErrors {
            val definition = options.firstOrNull { it.key == key.trim() }
                ?: throw com.feldman.clock.appcontrol.settings.UnknownSettingException(
                    "Widget $widgetId has no option \"$key\". Options: ${options.joinToString(", ") { it.key }}."
                )
            definition.write(SettingCodec.normalize(definition, value))
        }
        ClockWidgetRenderer.refresh(context, widgetId)
        info(widgetId, analog)
    }

    /** Placed widget ids, mapped to true for analog and false for digital. */
    private fun placed(): Map<Int, Boolean> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptyMap()
        val analog = manager.getAppWidgetIds(ComponentName(context, AnalogClockWidgetProvider::class.java))
        val digital = manager.getAppWidgetIds(ComponentName(context, DigitalClockWidgetProvider::class.java))
        return analog.associateWith { true } + digital.associateWith { false }
    }

    private suspend fun info(id: Int, analog: Boolean) = WidgetInfo(
        id = id,
        kind = if (analog) "analog" else "digital",
        settings = options(id, analog).map { it.toInfo() },
    )

    private fun options(id: Int, analog: Boolean): List<SettingDefinition> {
        val defaultDateFormat = if (analog) "EEE d" else "EEE, MMM d"
        val common = listOf(
            bool("showDate", "Show date", { WidgetPrefs.showDate(context, id) }) {
                WidgetPrefs.setShowDate(context, id, it)
            },
            SettingDefinition(
                key = "dateFormat",
                title = "Date format",
                description = "Date pattern, shown when Show date is on",
                type = SettingCodec.ENUM,
                options = WidgetPrefs.DateFormats.map { it.second },
                read = { WidgetPrefs.dateFormat(context, id, defaultDateFormat) },
                write = { WidgetPrefs.setDateFormat(context, id, it) },
            ),
        )
        return if (analog) {
            listOf(
                enum("dialShape", "Dial shape", WidgetPrefs.DialShape.entries, { WidgetPrefs.dialShape(context, id) }) {
                    WidgetPrefs.setDialShape(context, id, it)
                },
                bool("showSecondHand", "Show second hand", { WidgetPrefs.showSecondHand(context, id) }) {
                    WidgetPrefs.setShowSecondHand(context, id, it)
                },
            ) + common
        } else {
            listOf(
                enum("backgroundShape", "Background shape", WidgetPrefs.BackgroundShape.entries, { WidgetPrefs.backgroundShape(context, id) }) {
                    WidgetPrefs.setBackgroundShape(context, id, it)
                },
                enum("clockLayout", "Clock design", WidgetPrefs.ClockLayout.entries, { WidgetPrefs.clockLayout(context, id) }) {
                    WidgetPrefs.setClockLayout(context, id, it)
                },
                bool(
                    "automaticWidth",
                    "Automatic width",
                    { WidgetPrefs.automaticWidth(context, id) },
                    "Fit the font width when the widget is resized; split12 and split24 designs only",
                ) { WidgetPrefs.setAutomaticWidth(context, id, it) },
                bool(
                    "wideText",
                    "Wide text",
                    { WidgetPrefs.wideText(context, id) },
                    "Used unless a split design has Automatic width on",
                ) { WidgetPrefs.setWideText(context, id, it) },
            ) + common + bool("showNextAlarm", "Show next alarm", { WidgetPrefs.showNextAlarm(context, id) }) {
                WidgetPrefs.setShowNextAlarm(context, id, it)
            }
        }
    }

    private fun bool(
        key: String,
        title: String,
        load: () -> Boolean,
        description: String = "",
        store: (Boolean) -> Unit,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.BOOLEAN,
        read = { load().toString() },
        write = { store(it.toBoolean()) },
    )

    private fun <E : Enum<E>> enum(
        key: String,
        title: String,
        entries: List<E>,
        load: () -> E,
        store: (E) -> Unit,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = "",
        type = SettingCodec.ENUM,
        options = entries.map { optionName(it.name) },
        read = { optionName(load().name) },
        write = { option -> store(entries.first { optionName(it.name) == option }) },
    )

    companion object {
        /** `ONE_LINE` → `oneLine`, `SPLIT_12` → `split12`, `FLOWER` → `flower`. */
        fun optionName(enumName: String): String {
            val parts = enumName.lowercase().split('_')
            return parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercase) }
        }
    }
}
