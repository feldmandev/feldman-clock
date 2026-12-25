package com.feldman.clock.app.navigation

import com.feldman.clock.R

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.app.MainActivity
import com.feldman.clock.alarm.AlarmConstants
import com.feldman.clock.ui.standby.pages.StandbySettingsPage
import com.feldman.clock.ui.clock.ClockScreen
import com.feldman.clock.ui.settings.pages.AboutSettingsPage
import com.feldman.clock.ui.settings.pages.AlarmSettingsPage
import com.feldman.clock.ui.settings.pages.BackupSettingsPage
import com.feldman.clock.ui.settings.pages.ClockSettingsPage
import com.feldman.clock.ui.settings.pages.NotificationSettingsPage
import com.feldman.clock.ui.settings.pages.StopwatchSettingsPage
import com.feldman.clock.ui.settings.pages.SettingsOverviewPage
import com.feldman.motion.MotionDest
import com.feldman.motion.MotionNavigator
import com.feldman.motion.MotionPaneType
import com.feldman.clock.ui.settings.pages.AppearanceSettingsPage
import com.feldman.clock.ui.settings.pages.WidgetsSettingsPage
import com.feldman.clock.ui.settings.pages.TimerSettingsPage
import com.feldman.clock.ui.settings.pages.WorldClockSettingsPage
import com.feldman.clock.ui.stopwatch.StopwatchScreen
import com.feldman.clock.ui.timer.ExpiredTimersScreen
import com.feldman.clock.ui.timer.TimerScreen
import com.feldman.clock.ui.onboarding.SetupExactAlarmPage
import com.feldman.clock.ui.onboarding.SetupDonePage
import com.feldman.clock.ui.onboarding.SetupFullScreenAlarmPage
import com.feldman.clock.ui.onboarding.SetupNotificationPage
import com.feldman.clock.ui.onboarding.SetupOverlayPage
import com.feldman.clock.ui.onboarding.SetupWelcomePage
import kotlinx.serialization.Serializable

import com.feldman.clock.ui.LocalSetFabClick
import com.feldman.clock.ui.LocalShowSnackbar
import com.feldman.clock.ui.LocalActivityIntent
import com.feldman.clock.ui.alarm.AlarmScreen
import kotlinx.parcelize.Parcelize

private fun saveSetupStep(context: Context, step: Int) {
    ClockApplication.getDefaultSharedPreferences(context).edit {
        putInt("setup_step", step)
    }
}

private fun finishSetup(context: Context) {
    ClockApplication.getDefaultSharedPreferences(context).edit {
        putBoolean(MainActivity.KEY_IS_FIRST_LAUNCH, false)
        putInt("setup_step", 0)
    }
}

@Suppress("PROPERTY_WONT_BE_SERIALIZED")
@Serializable
sealed interface Dest : MotionDest {
    override val label: String
    override val filledIcon: Int
    override val outlineIcon: Int
    override val showNavigation: Boolean get() = false
    val showFab: Boolean? get() = false
    val fabIcon: Int? get() = null
    val fabContentDescription: String? get() = null
    val animatedIcon: Int? get() = null

    @Parcelize
    @Serializable
    data object SetupWelcome : Dest {
        override val label = "Welcome"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupWelcomePage {
                saveSetupStep(context, 1)
                onNavigate(SetupNotifications)
            }
        }
    }

    @Parcelize
    @Serializable
    data object SetupNotifications : Dest {
        override val parent: MotionDest = SetupWelcome
        override val label = "Notifications"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupNotificationPage(
                onNext = {
                    saveSetupStep(context, 2)
                    onNavigate(SetupExactAlarms)
                },
                onBack = {
                    saveSetupStep(context, 0)
                    onBack()
                }
            )
        }
    }

    @Parcelize
    @Serializable
    data object SetupExactAlarms : Dest {
        override val parent: MotionDest = SetupNotifications
        override val label = "Exact alarms"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupExactAlarmPage(
                onNext = {
                    saveSetupStep(context, 3)
                    onNavigate(SetupOverlay)
                },
                onBack = {
                    saveSetupStep(context, 1)
                    onBack()
                }
            )
        }
    }

    @Parcelize
    @Serializable
    data object SetupOverlay : Dest {
        override val parent: MotionDest = SetupExactAlarms
        override val label = "Standby mode"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupOverlayPage(
                onNext = {
                    saveSetupStep(context, 4)
                    onNavigate(SetupFullScreenAlarms)
                },
                onBack = {
                    saveSetupStep(context, 2)
                    onBack()
                }
            )
        }
    }

    @Parcelize
    @Serializable
    data object SetupFullScreenAlarms : Dest {
        override val parent: MotionDest = SetupOverlay
        override val label = "Full-screen alarms"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupFullScreenAlarmPage(
                onNext = {
                    saveSetupStep(context, 5)
                    onNavigate(SetupDone)
                },
                onBack = {
                    saveSetupStep(context, 3)
                    onBack()
                }
            )
        }
    }

    @Parcelize
    @Serializable
    data object SetupDone : Dest {
        override val parent: MotionDest = SetupFullScreenAlarms
        override val label = "Done"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val context = LocalContext.current
            SetupDonePage(
                onDone = {
                    finishSetup(context)
                    onNavigate(Alarm, resetStack = true)
                },
                onBack = {
                    saveSetupStep(context, 4)
                    onBack()
                }
            )
        }
    }

    @Parcelize
    @Serializable
    data object Alarm : Dest {
        override val showNavigation = true
        override val label = "Alarms"
        override val filledIcon = R.drawable.ic_tab_alarm_static
        override val outlineIcon = R.drawable.ic_tab_alarm_static
        override val animatedIcon = R.drawable.ic_tab_alarm_avd
        override val showFab = true
        override val fabIcon = R.drawable.ic_add

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val setFabClick = LocalSetFabClick.current
            val showSnackbar = LocalShowSnackbar.current
            val intent = LocalActivityIntent.current
            
            AlarmScreen(
                viewModel = viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity),
                onFabClick = { setFabClick(it) },
                showSnackbar = showSnackbar,
                intent = intent,
                onNavigate = { onNavigate(it) },
                onBack = onBack,
                isTab = true
            )
        }
    }

    @Parcelize
    @Serializable
    data class AlarmEditor(val alarmId: Long) : Dest {
        override val parent: MotionDest = Alarm
        override val pane = MotionPaneType.BOTTOM_SHEET
        override val label = "Edit alarm"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(onNavigate: MotionNavigator, onBack: () -> Unit, searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit) {
            com.feldman.clock.ui.alarm.AlarmEditorDestination(
                alarmId, viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity), onBack
            )
        }
    }

    @Parcelize
    @Serializable
    data object Clock : Dest {
        override val showNavigation = true
        override val label = "Clock"
        override val filledIcon = R.drawable.ic_tab_clock_static
        override val outlineIcon = R.drawable.ic_tab_clock_static
        override val animatedIcon = R.drawable.ic_tab_clock_avd
        override val showFab = true
        override val fabIcon = R.drawable.ic_add

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
             val setFabClick = LocalSetFabClick.current
             ClockScreen(
                viewModel = viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity),
                 onFabClick = { setFabClick(it) },
                 onNavigate = { onNavigate(it) },
                 onBack = onBack,
                 isTab = true
             )
        }
    }

    @Parcelize
    @Serializable
    data object Timer : Dest {
        override val showNavigation = true
        override val label = "Timers"
        override val filledIcon = R.drawable.ic_tab_timer_static
        override val outlineIcon = R.drawable.ic_tab_timer_static
        override val animatedIcon = R.drawable.avd_hourglass
        override val showFab = true
        override val fabIcon = R.drawable.ic_add

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val setFabClick = LocalSetFabClick.current
            TimerScreen(
                viewModel = viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity),
                onFabClick = { setFabClick(it) },
                onNavigate = { onNavigate(it) },
                onBack = onBack,
                isTab = true
            )
        }
    }

    @Parcelize
    @Serializable
    data object Stopwatch : Dest {
        override val showNavigation = true
        override val label = "Stopwatch"
        override val filledIcon = R.drawable.ic_tab_stopwatch_static
        override val outlineIcon = R.drawable.ic_tab_stopwatch_static
        override val animatedIcon = R.drawable.ic_tab_stopwatch_avd
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            StopwatchScreen(
                viewModel = viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity),
                onNavigate = { onNavigate(it) },
                onBack = onBack,
                isTab = true
            )
        }
    }


    @Parcelize
    @Serializable
    data object Settings : Dest {
        override val pane = MotionPaneType.LIST
        override val label = "Settings"
        override val filledIcon = R.drawable.ic_settings
        override val outlineIcon = R.drawable.ic_settings
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            SettingsOverviewPage(onNavigate = onNavigate, onBack = onBack)
        }
    }


    @Parcelize
    @Serializable
    data object SettingsAlarms : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Alarms Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            AlarmSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsTimers : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Timers Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            TimerSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsNotifications : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Notifications Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            NotificationSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsBackup : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Backup & Restore"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val showSnackbar = LocalShowSnackbar.current
            BackupSettingsPage(
                onBack = onBack,
                isTab = false,
                showSnackbar = { showSnackbar(it) }
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsStopwatch : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Stopwatch Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            StopwatchSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsWorldClock : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "World Clock Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            WorldClockSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsAbout : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "About"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            AboutSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object SettingsWidgets : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Widgets"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            WidgetsSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }
    

    @Parcelize
    @Serializable
    data object SettingsClock : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Clock Settings"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            ClockSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }
    @Parcelize
    @Serializable
    data object SettingsAppearance : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Appearance"
        override val filledIcon = 0
        override val outlineIcon = 0
        override val showFab = false

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            AppearanceSettingsPage(
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object ExpiredTimers : Dest {
        override val label = "Expired Timers"
        override val filledIcon = 0
        override val outlineIcon = 0

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            ExpiredTimersScreen(
                onNavigate = { onNavigate(it) },
                onBack = onBack,
                isTab = false
            )
        }
    }

    @Parcelize
    @Serializable
    data object StandbySettings : Dest {
        override val parent: MotionDest = Settings
        override val pane = MotionPaneType.DETAIL
        override val label = "Standby"
        override val filledIcon = R.drawable.ic_mobile_standby
        override val outlineIcon = R.drawable.ic_mobile_standby_outlined
        override val showFab = true
        override val fabIcon = R.drawable.ic_play_arrow
        override val fabContentDescription = "Preview"

        @Composable
        override fun Content(
            onNavigate: MotionNavigator,
            onBack: () -> Unit,
            searchQuery: String,
            onFabAction: ((() -> Unit) -> Unit) -> Unit
        ) {
            val setFabClick = LocalSetFabClick.current

            StandbySettingsPage(
                showTitle = true, 
                onFabClick = { setFabClick(it) },
                onNavigate = { onNavigate(it) },
                onBack = onBack,
                isTab = false
            )
        }
    }

}

val destinations: List<MotionDest> = listOf(
    Dest.SetupWelcome,
    Dest.SetupNotifications,
    Dest.SetupExactAlarms,
    Dest.SetupOverlay,
    Dest.SetupFullScreenAlarms,
    Dest.SetupDone,
    Dest.Alarm,
    Dest.AlarmEditor(0),
    Dest.Clock,
    Dest.Timer,
    Dest.Settings,
    Dest.SettingsAlarms,
    Dest.SettingsTimers,
    Dest.SettingsNotifications,
    Dest.SettingsBackup,
    Dest.SettingsStopwatch,
    Dest.SettingsWorldClock,
    Dest.SettingsAbout,
    Dest.SettingsWidgets,
    Dest.SettingsClock,
    Dest.SettingsAppearance,
    Dest.Stopwatch,
    Dest.ExpiredTimers,
    Dest.StandbySettings,
)
