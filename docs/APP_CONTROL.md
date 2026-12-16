# App Control

Feldman Clock exposes its alarms, timers, stopwatch, world clocks, settings and clock widgets as
Android AppFunctions. They follow the Seamless App Control spec, so an agent with a shell on the
device can drive the app without its UI:

```
adb shell cmd app_function list-app-functions
adb shell cmd app_function execute-app-function --package com.feldman.clock \
    --function 'com.feldman.clock.appcontrol.AlarmFunctions#listAlarms' --parameters '{}'
```

Debug builds use the package `com.feldman.clock.debug`.

## How it is wired

- The library is `androidx.appfunctions` 1.0.0-alpha09: `appfunctions`, `appfunctions-service`,
  and the compiler via KSP with `appfunctions:aggregateAppFunctions=true`.
- `ClockApplication` implements `AppFunctionConfiguration.Provider`.
  `appcontrol/AppControlConfiguration.kt` registers a factory for each function class.
- Changes go through the same stores as the UI, so open screens update immediately:
  - alarms: ClockProvider plus `AlarmStateManager`, which schedules with AlarmManager;
  - timers and the stopwatch: `DataModel`;
  - world clocks: `world_clock_prefs`;
  - settings: the default SharedPreferences, Motion's theme DataStore, and `BedtimeController`
    for Bedtime;
  - widgets: `WidgetPrefs` plus `ClockWidgetRenderer.refresh`.

## Functions

| Function | What it does |
|---|---|
| `AlarmFunctions#listAlarms` | Lists every alarm: id, time, days, date, label, enabled, sound, vibrate, next trigger, snoozed and skipped. |
| `AlarmFunctions#createAlarm` | Creates and schedules an alarm. `time` is required; `days`, `label`, `enabled`, `sound`, `vibrate` and `date` are optional. |
| `AlarmFunctions#updateAlarm` | Partial update. Only the parameters given change, then the alarm is rescheduled. |
| `AlarmFunctions#setAlarmEnabled` | Turns an alarm on or off. |
| `AlarmFunctions#deleteAlarm` | **Destructive.** Deletes an alarm with its instances and challenge. |
| `AlarmFunctions#skipNextAlarm` | Pre-dismisses the next occurrence. A one-time alarm turns off. |
| `TimerFunctions#listTimers` | Lists timers with their state, length, time left and end time. |
| `TimerFunctions#startTimer` | Starts a timer. `duration` is ISO-8601, `label` is optional. |
| `TimerFunctions#pauseTimer` | Pauses a running timer. |
| `TimerFunctions#resumeTimer` | Resumes a paused timer, or starts a reset one. |
| `TimerFunctions#cancelTimer` | Stops a timer, silencing it if needed, and removes it. |
| `TimerFunctions#getStopwatch` | Returns the stopwatch state, elapsed time and laps. |
| `TimerFunctions#startStopwatch` | Starts or resumes the stopwatch. |
| `TimerFunctions#pauseStopwatch` | Pauses the stopwatch. |
| `TimerFunctions#lapStopwatch` | Records a lap. |
| `TimerFunctions#resetStopwatch` | **Destructive.** Clears the time and laps. |
| `WorldClockFunctions#listWorldClocks` | Lists the cities with their local time. |
| `WorldClockFunctions#addWorldClock` | Adds a city by IANA time zone, with an optional `name` and `country`. |
| `WorldClockFunctions#removeWorldClock` | Removes a city by its id. |
| `SettingsFunctions#describeSettings` | Lists every setting with its type, options, bounds and value. |
| `SettingsFunctions#getSettings` | Reads settings by key. An empty list reads all of them. |
| `SettingsFunctions#setSetting` | Changes one setting. |
| `WidgetFunctions#listWidgets` | Lists placed analog and digital clock widgets with their options. |
| `WidgetFunctions#configureWidget` | Changes one widget option and redraws the widget. |

## Setting keys

`describeSettings` is the source of truth for types, options and bounds.

| Group | Keys |
|---|---|
| Appearance | `appearance.themeMode`, `appearance.themeColor`, `appearance.expressiveDesign`, `appearance.motion` |
| Clock | `clock.timeFormat`, `clock.dateFormat`, `clock.showSeconds` |
| World clock | `worldClock.sortCities`, `worldClock.automaticHomeClock` |
| Alarms | `alarm.flashlight`, `alarm.autoOpenFiringScreen`, `alarm.defaultSnooze`, `alarm.defaultSilenceAfter`, `alarm.defaultVolumeRamp`, `alarm.perAlarm.snoozeAndSilence`, `alarm.perAlarm.volumeRamp`, `alarm.perAlarm.volume`, `alarm.flipAction`, `alarm.shakeAction`, `alarm.defaultSound` |
| Notifications | `notifications.upcomingAlarm`, `notifications.reminderMinutes`, `notifications.missedAlarm` |
| Timers | `timer.sound`, `timer.vibrate`, `timer.silenceAfter`, `timer.volumeRamp`, `timer.flipToStop`, `timer.shakeToStop`, `timer.addTimeButton` |
| Stopwatch | `stopwatch.volumeButtons` |
| Bedtime | `bedtime.enabled`, `bedtime.start`, `bedtime.wakeUp`, `bedtime.days`, `bedtime.doNotDisturb`, `bedtime.grayscale`, `bedtime.dimWallpaper`, `bedtime.darkTheme`, `bedtime.turnOffAlwaysOnDisplay` |
| Standby | `standby.clockStyle`, `standby.layout`, `standby.showSeconds`, `standby.showDate`, `standby.showNextAlarm`, `standby.rotation`, `standby.dynamicColor`, `standby.clockColor`, `standby.vibrantColors`, `standby.hourColor`, `standby.minuteColor`, `standby.dateFormat`, `standby.dateColor`, `standby.dateSize`, `standby.dateSpacing`, `standby.nextAlarmColor`, `standby.scale`, `standby.timeSpacing`, `standby.strokeWeight`, `standby.automaticWidth`, `standby.width`, `standby.roundness` |

Durations are enums of ISO-8601 values such as `PT5M`. They also include special values:

- `off` for no snooze or no ramp;
- `endOfRingtone`;
- `never`.

Bedtime settings apply through `BedtimeController`, as the Bedtime page does. They fail with a
not-supported error naming the missing precondition when one is absent:

- Do Not Disturb access;
- exact alarms;
- Feldman System Integration;
- Android 15 or later.

Clock widget option keys:

- analog widgets: `dialShape`, `showSecondHand`, `showDate`, `dateFormat`;
- digital widgets: `backgroundShape`, `clockLayout`, `automaticWidth`, `wideText`, `showDate`, `dateFormat`, `showNextAlarm`.
