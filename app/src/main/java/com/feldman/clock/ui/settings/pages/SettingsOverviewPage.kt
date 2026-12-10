package com.feldman.clock.ui.settings.pages

import com.feldman.clock.R

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.feldman.clock.ui.settings.SettingsCategoryColor
import com.feldman.clock.ui.settings.SettingsTopBar
import com.feldman.clock.ui.settings.navigation.SettingsDestination
import com.feldman.motion.MotionIcons
import com.feldman.motion.rememberMotionIconPainter
import com.feldman.motion.MotionNavigator
import com.feldman.motion.MotionScaffold
import com.feldman.motion.MotionSectionDefaults
import com.feldman.clock.ui.theme.isDarkTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsOverviewPage(
    onNavigate: MotionNavigator,
    onBack: () -> Unit
) {
    val isDark = isDarkTheme()

    MotionScaffold(
        topBar = {
            SettingsTopBar(
                title = "Settings",
                chromeColor = colorScheme.surfaceContainer,
                onBack = onBack
            )
        }
    ) {
        Title("Personalization")
        Section {
            PageItem(
                title = "Appearance",
                description = "Customize the app look",
                icon = painterResource(R.drawable.ic_brightness_auto),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.THEME.container(isDark),
                    contentColor = SettingsCategoryColor.THEME.content(isDark),
                    morphShape = MaterialShapes.Cookie9Sided,
                ),
                paneDestination = SettingsDestination.Appearance,
                onClick = { onNavigate(SettingsDestination.Appearance) }
            )
        }

        Title("Clock Features")
        Section {
            PageItem(
                title = "Bedtime",
                description = "Schedule and system Bedtime controls",
                icon = rememberMotionIconPainter(MotionIcons.Outlined.Bedtime),
                paneDestination = SettingsDestination.Bedtime,
                onClick = { onNavigate(SettingsDestination.Bedtime) }
            )
            PageItem(
                title = "Alarms",
                description = "Alarm preferences",
                icon = painterResource(R.drawable.ic_tab_alarm_static),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.ALARM.container(isDark),
                    contentColor = SettingsCategoryColor.ALARM.content(isDark),
                ),
                paneDestination = SettingsDestination.Alarms,
                onClick = { onNavigate(SettingsDestination.Alarms) }
            )
            PageItem(
                title = "Timers",
                description = "Timer preferences",
                icon = painterResource(R.drawable.ic_tab_timer_static),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.TIMER.container(isDark),
                    contentColor = SettingsCategoryColor.TIMER.content(isDark),
                    morphShape = MaterialShapes.Diamond,
                ),
                paneDestination = SettingsDestination.Timers,
                onClick = { onNavigate(SettingsDestination.Timers) }
            )
            PageItem(
                title = "Stopwatch",
                description = "Stopwatch preferences",
                icon = painterResource(R.drawable.ic_tab_stopwatch_static),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.STOPWATCH.container(isDark),
                    contentColor = SettingsCategoryColor.STOPWATCH.content(isDark),
                ),
                paneDestination = SettingsDestination.Stopwatch,
                onClick = { onNavigate(SettingsDestination.Stopwatch) }
            )
            PageItem(
                title = "World Clock",
                description = "City list and home time zone",
                icon = painterResource(R.drawable.ic_clock),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.WORD_CLOCK.container(isDark),
                    contentColor = SettingsCategoryColor.WORD_CLOCK.content(isDark),
                ),
                paneDestination = SettingsDestination.WorldClock,
                onClick = { onNavigate(SettingsDestination.WorldClock) }
            )
            PageItem(
                title = "Clock",
                description = "Time and date format settings",
                icon = painterResource(R.drawable.ic_tab_clock_static),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.CLOCK.container(isDark),
                    contentColor = SettingsCategoryColor.CLOCK.content(isDark),
                ),
                paneDestination = SettingsDestination.Clock,
                onClick = { onNavigate(SettingsDestination.Clock) }
            )
        }

        Title("Home Screen")
        Section {
            PageItem(
                title = "Widgets",
                description = "Customize your clock widgets",
                icon = painterResource(R.drawable.ic_widget),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.CLOCK.container(isDark),
                    contentColor = SettingsCategoryColor.CLOCK.content(isDark),
                ),
                paneDestination = SettingsDestination.Widgets,
                onClick = { onNavigate(SettingsDestination.Widgets) }
            )
        }

        Title("General")
        Section {
            PageItem(
                title = "Notifications",
                description = "Manage notifications",
                icon = painterResource(R.drawable.ic_notifications),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.NOTIFICATIONS.container(isDark),
                    contentColor = SettingsCategoryColor.NOTIFICATIONS.content(isDark),
                    morphShape = MaterialShapes.Ghostish,
                ),
                paneDestination = SettingsDestination.Notifications,
                onClick = { onNavigate(SettingsDestination.Notifications) }
            )
            PageItem(
                title = "Backup & Restore",
                description = "Export your alarms and settings to a file",
                icon = painterResource(R.drawable.ic_save),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.ABOUT.container(isDark),
                    contentColor = SettingsCategoryColor.ABOUT.content(isDark),
                ),
                paneDestination = SettingsDestination.Backup,
                onClick = { onNavigate(SettingsDestination.Backup) }
            )
        }

        Title("Standby")
        Section {
            PageItem(
                title = "Standby",
                description = "Configure standby clock display",
                icon = painterResource(R.drawable.ic_mobile_standby),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.STANDBY.container(isDark),
                    contentColor = SettingsCategoryColor.STANDBY.content(isDark),
                ),
                paneDestination = SettingsDestination.Standby,
                onClick = { onNavigate(SettingsDestination.Standby) }
            )
        }

        Title("System")
        Section {
            PageItem(
                title = "About",
                description = "App info, version, and more",
                icon = painterResource(R.drawable.ic_info),
                iconStyle = MotionSectionDefaults.iconStyle(
                    containerColor = SettingsCategoryColor.ABOUT.container(isDark),
                    contentColor = SettingsCategoryColor.ABOUT.content(isDark),
                ),
                paneDestination = SettingsDestination.About,
                onClick = { onNavigate(SettingsDestination.About) }
            )
        }
        Item {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}
