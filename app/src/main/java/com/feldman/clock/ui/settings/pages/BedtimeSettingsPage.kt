package com.feldman.clock.ui.settings.pages

import com.feldman.clock.ui.components.AlarmTimeDialog
import com.feldman.clock.ui.settings.SettingsScaffold
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feldman.motion.LocalMotionNavigationPreview
import com.feldman.motion.MotionIcons
import com.feldman.motion.rememberMotionIconPainter
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.feldman.clock.core.data.DataModel
import java.time.DayOfWeek
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BedtimeSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state: BedtimeSettingsViewModel = viewModel(
        viewModelStoreOwner = LocalActivity.current as ComponentActivity
    )
    val config = state.config
    val status = state.status
    val active = state.active
    val policyAccess = state.policyAccess
    val error = state.error
    var editingStart by remember { mutableStateOf<Boolean?>(null) }
    val supported = Build.VERSION.SDK_INT >= 35
    val previewing = LocalMotionNavigationPreview.current

    DisposableEffect(lifecycle, previewing) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !previewing) state.refresh()
        }
        if (!previewing) {
            state.refresh()
            lifecycle.addObserver(observer)
        }
        onDispose { lifecycle.removeObserver(observer) }
    }

    fun timeLabel(minute: Int): String = DateFormat.format(
        if (DataModel.dataModel.is24HourFormat()) "HH:mm" else "h:mm aa",
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60) }
    ).toString()

    SettingsScaffold("Bedtime", onBack) {
        Section {
            SwitchItem(
                title = "Own Bedtime",
                icon = rememberMotionIconPainter(MotionIcons.Outlined.Bedtime),
                morphIconWhenChecked = true,
                description = "Control the schedule and system effects",
                checked = config.enabled,
                enabled = supported && (config.enabled || (status.getBoolean("ok") && policyAccess)),
                onCheckedChange = { state.change(config.copy(enabled = it)) }
            )
            PageItem(
                title = "System integration",
                icon = rememberMotionIconPainter(MotionIcons.Outlined.VerifiedUser),
                description = when {
                    !supported -> "Requires Android 15 or later"
                    status.getBoolean("ok") -> "Ready"
                    else -> status.getString("error") ?: "Check Feldman System Integration in Vector"
                },
                onClick = {
                    if (supported && config.enabled) state.change(config) else state.refresh()
                }
            )
            if (!policyAccess) PageItem(
                title = "Do Not Disturb access",
                icon = rememberMotionIconPainter(MotionIcons.Outlined.DoNotDisturb),
                description = "Allow Clock to manage its Bedtime mode",
                onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            )
            SwitchItem(
                title = "Bedtime now", checked = active,
                icon = rememberMotionIconPainter(MotionIcons.Outlined.Nightlight),
                morphIconWhenChecked = true,
                description = "Until the next scheduled change",
                enabled = supported && config.enabled && status.getBoolean("ok"),
                onCheckedChange = state::changeActive
            )
        }
        if (error != null) Item { Text(error, color = MaterialTheme.colorScheme.error) }
        Title("Schedule")
        Section {
            PageItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.Bedtime), title = "Start", description = timeLabel(config.startMinute), onClick = { editingStart = true })
            PageItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.WbSunny), title = "Wake up", description = timeLabel(config.endMinute), onClick = { editingStart = false })
        }
        Title("Start on")
        Section {
            for (day in DayOfWeek.entries) {
                val bit = 1 shl (day.value - 1)
                SwitchItem(
                    title = day.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
                    checked = config.days and bit != 0, enabled = supported,
                    onCheckedChange = { checked -> state.change(config.copy(days = if (checked) config.days or bit else config.days and bit.inv())) }
                )
            }
        }
        Title("Effects")
        Section {
            SwitchItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.DoNotDisturb), title = "Do Not Disturb", description = "Alarms remain allowed", checked = config.dnd,
                enabled = supported, onCheckedChange = { state.change(config.copy(dnd = it)) })
            SwitchItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.Contrast), title = "Grayscale", checked = config.grayscale, enabled = supported,
                onCheckedChange = { state.change(config.copy(grayscale = it)) })
            SwitchItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.Wallpaper), title = "Dim wallpaper", checked = config.dimWallpaper, enabled = supported,
                onCheckedChange = { state.change(config.copy(dimWallpaper = it)) })
            SwitchItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.DarkMode), title = "Dark theme", checked = config.darkTheme, enabled = supported,
                onCheckedChange = { state.change(config.copy(darkTheme = it)) })
            SwitchItem(icon = rememberMotionIconPainter(MotionIcons.Outlined.Aod), title = "Turn off always-on display", checked = config.suppressAod, enabled = supported,
                onCheckedChange = { state.change(config.copy(suppressAod = it)) })
        }
    }
    editingStart?.let { start ->
        key(start) {
            val minute = if (start) config.startMinute else config.endMinute
            AlarmTimeDialog(
                if (start) "Start" else "Wake up", minute / 60, minute % 60, DataModel.dataModel.is24HourFormat(), onDismissRequest = { editingStart = null },
                onConfirm = { hour, min ->
                    val selected = hour * 60 + min
                    state.change(if (start) config.copy(startMinute = selected) else config.copy(endMinute = selected))
                },
            )
        }
    }
}
