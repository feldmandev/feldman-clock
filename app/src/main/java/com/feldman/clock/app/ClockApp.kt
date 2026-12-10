package com.feldman.clock.app

import androidx.compose.runtime.saveable.rememberSaveable
import com.feldman.clock.R

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.feldman.clock.ui.LocalActivityIntent
import com.feldman.clock.ui.LocalFabExpandSource
import com.feldman.motion.rememberMotionExpandState
import com.feldman.motion.motionExpandSource
import com.feldman.clock.ui.LocalSetFabClick
import com.feldman.clock.ui.LocalShowSnackbar
import com.feldman.clock.ui.ShowSnackbar
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import com.feldman.clock.alarm.AlarmConstants
import com.feldman.clock.timer.TimerConstants
import com.feldman.clock.timer.TimerService
import com.feldman.clock.stopwatch.StopwatchService
import android.provider.AlarmClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.feldman.clock.core.util.NotificationPermissionHelper
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import com.feldman.motion.MotionDest

// Navigation imports
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.app.navigation.destinations
import com.feldman.clock.ui.settings.navigation.SettingsDestination
import com.feldman.clock.ui.settings.navigation.settingsDestinations
import com.feldman.motion.rememberMotionDestBackStack
import com.feldman.motion.MotionNavFlow
import com.feldman.motion.MotionFloatingToolbarDefaults
import com.feldman.motion.rememberMotionExpressiveDesign
import com.feldman.motion.MotionSnackbarHost
import com.feldman.motion.MotionNavFlowDefaultNavigation
import kotlinx.coroutines.flow.first
import com.feldman.motion.MotionIcons
import com.feldman.motion.MotionSymbolAxes
import com.feldman.motion.rememberMotionIconPainter

private fun notificationStartDestination(intent: Intent?): Dest? = when (intent?.action) {
    MainActivity.ACTION_SHOW_CLOCK -> Dest.Clock
    TimerService.ACTION_SHOW_TIMER,
    AlarmClock.ACTION_SHOW_TIMERS,
    AlarmClock.ACTION_SET_TIMER -> Dest.Timer
    StopwatchService.ACTION_SHOW_STOPWATCH -> Dest.Stopwatch
    else -> null
}

// Keep Screen for compatibility if needed, but unused in new logic
sealed class Screen(val route: String, val title: String, val icon: Int? = null, val animatedIcon: Int? = null) {
    object Alarm : Screen("alarm", "Alarm", R.drawable.ic_tab_alarm_static, R.drawable.ic_tab_alarm_avd)
    object Clock : Screen("clock", "Clock", R.drawable.ic_tab_clock_static, R.drawable.ic_tab_clock_avd)
    object Timer : Screen("timer", "Timer", R.drawable.ic_tab_timer_static, R.drawable.ic_tab_timer_avd)
    object Stopwatch : Screen("stopwatch", "Stopwatch", R.drawable.ic_tab_stopwatch_static, R.drawable.ic_tab_stopwatch_avd)
    object Settings : Screen("settings", "Settings")
    object ExpiredTimers : Screen("expired_timers", "Expired Timers")
}

data class FabConfig(
    val visible: Boolean = false,
    val icon: ImageVector = Icons.Default.Add,
    val contentDescription: String = "",
    val onClick: (() -> Unit)? = null
)

val LocalFabConfig: ProvidableCompositionLocal<MutableState<FabConfig>> =
    staticCompositionLocalOf { error("LocalFabConfig not provided") }

enum class HourglassPhase {
    Idle,
    Rotating,
    Falling
}
private const val SAND_START_ANGLE = 175f

/**
 * How long snackbars stay on screen. Material's built-in Short (4s) and Long (10s) both linger
 * longer than this app wants, and neither is configurable, so [ShowSnackbar] shows snackbars
 * with [SnackbarDuration.Indefinite] and dismisses them on these timers instead.
 */
private const val SNACKBAR_DURATION_MS = 2_000L

/** Slightly longer when there is an action, so it stays tappable. */
private const val SNACKBAR_ACTION_DURATION_MS = 3_500L

@Composable
fun HourglassIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    // Start the sand a bit before we reach 180°
    val sandStartAngle = 175f

    var wasSelected by remember { mutableStateOf(false) }
    var sandStarted by remember { mutableStateOf(false) }

    val rotation = remember { Animatable(0f) }        // 0 -> 180 (spring)
    val sandProgress = remember { Animatable(0f) }    // 0 -> 1 (linear fill/drain)

    LaunchedEffect(selected) {
        // ✅ Entering Timer: animate
        if (selected && !wasSelected) {
            sandStarted = false
            sandProgress.snapTo(0f)

            // rotate (keep going even after sand starts)
            launch {
                rotation.snapTo(0f)
                rotation.animateTo(
                    targetValue = 180f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }

            // start sand when close enough to 180°
            launch {
                snapshotFlow { rotation.value }
                    .first { it >= sandStartAngle }

                sandStarted = true

                sandProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 100,
                        easing = LinearEasing
                    )
                )
            }
        }

        // ⛔ Leaving Timer: snap (no animation)
        if (!selected && wasSelected) {
            sandStarted = false
            sandProgress.snapTo(0f)
            rotation.snapTo(0f)
        }

        wasSelected = selected
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // 🟦 Not selected: frame + bottom sand (NO animation)
        if (!selected) {
            Icon(
                painter = painterResource(R.drawable.ic_frame),
                contentDescription = null
            )
            Icon(
                painter = painterResource(R.drawable.ic_sand_bottom),
                contentDescription = null
            )
            return@Box
        }

        // 🟧 Selected: rotate everything
        Box(
            modifier = Modifier.graphicsLayer {
                rotationZ = rotation.value
                transformOrigin = TransformOrigin.Center
            },
            contentAlignment = Alignment.Center
        ) {
            // During early rotation: use the connected drawable and hide other sand
            if (!sandStarted) {
                Icon(
                    painter = painterResource(R.drawable.ic_frame_sand_bottom),
                    contentDescription = null
                )
            } else {
                // After sand starts: show frame + sand transfer
                Icon(
                    painter = painterResource(R.drawable.ic_frame),
                    contentDescription = null
                )

                // This was originally the bottom sand, but after a 180° flip it becomes the "top" sand.
                Icon(
                    painter = painterResource(R.drawable.ic_sand_bottom),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer {
                        scaleY = 1f - sandProgress.value   // drain
                        transformOrigin = TransformOrigin.Center
                    }
                )

                // This was originally the top sand, but after the flip it becomes the "bottom" sand.
                Icon(
                    painter = painterResource(R.drawable.ic_sand_top),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer {
                        scaleY = sandProgress.value        // fill
                        transformOrigin = TransformOrigin.Center
                    }
                )
            }
        }
    }
}




@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClockApp(
    intent: Intent? = null,
    startDestination: MotionDest = Dest.Alarm,
    onRootBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val initialDestination = remember { notificationStartDestination(intent) ?: startDestination }
    val root = generateSequence(initialDestination) { it.parent }.last()
    val backStack = rememberMotionDestBackStack(
        if (root == Dest.SetupWelcome) root else initialDestination
    )
    var setupResumed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(backStack) {
        if (!setupResumed) {
            if (root == Dest.SetupWelcome) backStack.navigateTo(initialDestination)
            setupResumed = true
        }
    }
    val navigationDestinations = remember {
        listOf(Dest.Alarm, Dest.Clock, Dest.Timer, Dest.Stopwatch)
    }
    val visibleDestination = backStack.backStack.lastOrNull() ?: initialDestination
    val destination = visibleDestination as? Dest
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var onFabClick: (() -> Unit)? by remember { mutableStateOf(null) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(intent) {
        if (intent != null) {
            when (intent.action) {
                MainActivity.ACTION_SHOW_CLOCK -> {
                    backStack.resetTo(Dest.Clock)
                }
                TimerConstants.ACTION_SHOW_EXPIRED_TIMERS -> {
                    backStack.navigate(Dest.ExpiredTimers)
                }
                TimerService.ACTION_SHOW_TIMER -> {
                    backStack.navigateTop(Dest.Timer)
                }
                AlarmClock.ACTION_SHOW_ALARMS, AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_SNOOZE_ALARM -> {
                    backStack.navigateTop(Dest.Alarm)
                }
                AlarmClock.ACTION_SHOW_TIMERS, AlarmClock.ACTION_SET_TIMER -> {
                    backStack.navigateTop(Dest.Timer)
                }
                StopwatchService.ACTION_SHOW_STOPWATCH,
                StopwatchService.ACTION_START_STOPWATCH,
                StopwatchService.ACTION_PAUSE_STOPWATCH -> {
                    backStack.navigateTop(Dest.Stopwatch)
                }
                else -> {
                    if (intent.hasExtra(AlarmConstants.ALARM_CREATE_NEW_INTENT_EXTRA) ||
                        intent.hasExtra(AlarmConstants.SCROLL_TO_ALARM_INTENT_EXTRA) ||
                        intent.action == AlarmClock.ACTION_SET_ALARM) { // Handle SET_ALARM specifically
                        backStack.navigateTop(Dest.Alarm)
                    }
                }
            }
        }
    }

    var hasPermission by remember { mutableStateOf(NotificationPermissionHelper.hasNotificationPermission(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = NotificationPermissionHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    LaunchedEffect(visibleDestination, hasPermission) {
        showPermissionDialog = false
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { /* Non-dismissable */ },
            title = { Text("Notification Permission Required") },
            text = { 
                Text(
                    "Alarms and timers require notification permission to function properly.\n\n" +
                    "Without this permission:\n" +
                    "• Alarms won't ring when they're due\n" +
                    "• Timers won't notify when they expire\n\n" +
                    "Please grant notification permission in settings."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        NotificationPermissionHelper.openNotificationSettings(context)
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        backStack.navigateTop(Dest.Clock)
                    }
                ) {
                    Text("Go to Clock")
                }
            }
        )
    }


    val fabExpandSource = rememberMotionExpandState().apply { cornerRadius = 16.dp }
    val expressive = rememberMotionExpressiveDesign()
    val fabEnabled = visibleDestination !in listOf(Dest.Alarm, Dest.Timer) || hasPermission
    val fabIcon = destination?.fabIcon
    val fabIconPainter = if (fabIcon == null || fabIcon == R.drawable.ic_add) {
        rememberMotionIconPainter(MotionIcons.Outlined.Add, MotionSymbolAxes(weight = 250, fill = 0f))
    } else {
        painterResource(fabIcon)
    }
    val fabContainerColor = when {
        !fabEnabled -> MaterialTheme.colorScheme.surfaceVariant
        expressive -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    SideEffect { fabExpandSource.containerColor = fabContainerColor }
    val fab: (@Composable () -> Unit)? = if (
        destination?.showFab == true || visibleDestination == SettingsDestination.Standby
    ) {
        onFabClick?.let { click ->
            {
                MotionFloatingToolbarDefaults.StandardFloatingActionButton(
                    onClick = if (fabEnabled) click else ({}),
                    modifier = Modifier.size(56.dp).motionExpandSource(fabExpandSource)
                        .alpha(if (fabEnabled) 1f else 0.5f),
                    containerColor = fabContainerColor,
                    contentColor = when {
                        !fabEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                        expressive -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                ) {
                    Icon(
                        painter = if (visibleDestination == SettingsDestination.Standby)
                            painterResource(R.drawable.ic_play_arrow) else fabIconPainter,
                        contentDescription = destination?.fabContentDescription
                            ?: if (visibleDestination == SettingsDestination.Standby) "Preview" else "Add",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    } else null

    CompositionLocalProvider(
        LocalFabExpandSource provides fabExpandSource,
        LocalSetFabClick provides { newClick -> onFabClick = newClick },
        LocalShowSnackbar provides remember(snackbarHostState, scope) {
            ShowSnackbar { message, actionLabel, onAction ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    // Material's Short/Long durations (4s/10s) are both longer than we
                    // want, and they are not configurable. Show the snackbar
                    // indefinitely and time it out ourselves instead.
                    val timeout = launch {
                        delay(
                            if (actionLabel != null) SNACKBAR_ACTION_DURATION_MS
                            else SNACKBAR_DURATION_MS
                        )
                        snackbarHostState.currentSnackbarData?.dismiss()
                    }
                    val result = snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = actionLabel,
                        withDismissAction = false,
                        duration = SnackbarDuration.Indefinite
                    )
                    timeout.cancel()
                    if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
                }
            }
        },
        LocalActivityIntent provides intent,
    ) {
        MotionNavFlow(
            startDestination = initialDestination,
            destinations = destinations + settingsDestinations,
            backStack = backStack,
            navigationDestinations = navigationDestinations,
            modifier = Modifier.fillMaxSize(),
            theme = null,
            onRootBack = {
                if (onRootBack != null) onRootBack()
                else (context as? android.app.Activity)?.finish()
            },
            onFabAction = { registeredAction ->
                onFabClick = { registeredAction {} }
            },
            navigation = { content ->
                val currentContent by rememberUpdatedState(content)
                // Keep the host and entry stores when Motion hides or adapts its shell.
                val retainedContent = remember { movableContentOf { currentContent() } }
                MotionNavFlowDefaultNavigation(
                    content = {
                        Box(Modifier.fillMaxSize()) {
                            retainedContent()
                            if (!currentDestination.showNavigation) {
                                Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                                    fab?.invoke()
                                }
                            }
                        }
                    },
                    floatingActionButton = if (currentDestination.showNavigation) fab else null,
                    fullyDarkened = true,
                    snackbarHost = { MotionSnackbarHost(snackbarHostState) }
                )
            }
        )
    }
}
