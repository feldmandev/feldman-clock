package com.feldman.clock.ui.onboarding

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.feldman.clock.R
import com.feldman.clock.core.util.NotificationPermissionHelper
import com.feldman.motion.MotionArrivalDefaults
import com.feldman.motion.MotionArrivingText
import com.feldman.motion.MotionBackButton
import com.feldman.motion.MotionFloatingAction
import com.feldman.motion.MotionFloatingActionEmphasis
import com.feldman.motion.motionArrive
import com.feldman.motion.rememberMotionLevel
import com.feldman.motion.rememberMotionPageFinisher
import kotlinx.coroutines.delay

/** What setup still has to ask for. Exact alarms are granted with the app and need no step. */
object SetupNeeds {
    fun notifications(context: Context) = !NotificationPermissionHelper.hasNotificationPermission(context)

    fun fullScreen(context: Context) =
        !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
}

/** How long a refusal takes at least when a person gave it; a faster one came from the system itself. */
private const val ANSWERED_MILLIS = 400L

/** Between one part of a page arriving and the next: these pages are seen once, so slower than a list. */
private const val STEP = 110L

@Composable
fun SetupWelcomePage(last: Boolean, onNext: () -> Unit) {
    SetupStep(
        art = { WindingClock(size = it) },
        title = stringResource(R.string.setup_welcome_title),
        line = stringResource(R.string.setup_welcome_desc),
        button = stringResource(R.string.setup_start), icon = "arrow_forward",
        last = last, onButton = { it(onNext) }, onNext = onNext,
    )
}

@Composable
fun SetupNotificationPage(step: Int, steps: Int, onNext: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    // The system no longer asks, so only its settings can turn it on.
    var blocked by rememberSaveable { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(0L) }
    var leave by remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && SystemClock.uptimeMillis() - askedAt < ANSWERED_MILLIS) blocked = true
        else leave?.invoke(onNext)
    }
    LifecycleResumeEffect(blocked) {
        if (blocked && !SetupNeeds.notifications(context)) leave?.invoke(onNext)
        onPauseOrDispose { }
    }
    SetupStep(
        art = { RingingBell(size = it) },
        title = stringResource(R.string.setup_notifications_title),
        line = stringResource(R.string.setup_notifications_desc),
        button = stringResource(if (blocked) R.string.setup_open_settings else R.string.setup_allow),
        icon = if (blocked) "settings" else "check",
        step = step, steps = steps, last = step == steps, onBack = onBack, onNext = onNext,
        onLeaveReady = { leave = it },
        onButton = { go ->
            when {
                !SetupNeeds.notifications(context) -> go(onNext)
                blocked -> NotificationPermissionHelper.openNotificationSettings(context)
                else -> {
                    askedAt = SystemClock.uptimeMillis()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        },
    )
}

@Composable
fun SetupFullScreenAlarmPage(step: Int, steps: Int, onNext: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var opened by rememberSaveable { mutableStateOf(false) }
    var leave by remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    LifecycleResumeEffect(opened) {
        if (opened && !SetupNeeds.fullScreen(context)) leave?.invoke(onNext)
        onPauseOrDispose { }
    }
    SetupStep(
        art = { WakingPhone(size = it) },
        title = stringResource(R.string.setup_fullscreen_title),
        line = stringResource(R.string.setup_fullscreen_desc),
        button = stringResource(R.string.setup_allow), icon = "check",
        step = step, steps = steps, last = true, onBack = onBack, onNext = onNext,
        onLeaveReady = { leave = it },
        onButton = { go ->
            if (!SetupNeeds.fullScreen(context)) go(onNext) else {
                opened = true
                context.startActivity(Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    "package:${context.packageName}".toUri()
                ))
            }
        },
    )
}

/**
 * One step: its picture, what it gives, and at most two ways on. The [last] one opens the app out
 * of its own button.
 *
 * @param onButton gets the way to leave this page, for when its own work is done.
 * @param onLeaveReady the same, for an answer that comes later.
 */
@Composable
private fun SetupStep(
    art: @Composable (Dp) -> Unit,
    title: String,
    line: String,
    button: String,
    icon: String,
    last: Boolean,
    onButton: (leave: (() -> Unit) -> Unit) -> Unit,
    onNext: () -> Unit,
    step: Int = 0,
    steps: Int = 0,
    onBack: (() -> Unit)? = null,
    onLeaveReady: ((() -> Unit) -> Unit) -> Unit = {},
) {
    val finisher = rememberMotionPageFinisher()
    val color = colorScheme.primary
    val bounds = remember { arrayOf(Rect.Zero) }
    // One way out, however many answers come in.
    var left by remember { mutableStateOf(false) }
    val leave: (() -> Unit) -> Unit = { go ->
        if (!left) {
            // The next step leaves this page underneath, and Back must find it working.
            left = last
            if (last && bounds[0] != Rect.Zero) {
                SetupColors.done()
                finisher.finish(bounds[0], color) { go() }
            } else go()
        }
    }
    val notifications = colorScheme.tertiary
    val fullScreen = colorScheme.secondary
    SideEffect {
        onLeaveReady(leave)
        SetupColors.notifications = notifications
        SetupColors.fullScreen = fullScreen
    }

    @Composable
    fun Words(modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (steps > 1) {
            Text(
                stringResource(R.string.setup_step, step, steps),
                Modifier.motionArrive(2, stepMillis = STEP).background(colorScheme.secondaryContainer, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                style = typography.labelLarge, color = colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(16.dp))
        }
        MotionArrivingText(
            title, Modifier.fillMaxWidth(),
            style = (if (steps == 0) typography.displayMedium else typography.displaySmall).copy(textAlign = TextAlign.Center),
            color = colorScheme.onSurface, fontWeight = FontWeight.Bold, order = 5,
            horizontalArrangement = Arrangement.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            line, Modifier.widthIn(max = 360.dp).motionArrive(5, stepMillis = STEP),
            style = typography.bodyLarge, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }

    @Composable
    fun Actions() = Column(
        Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (steps > 1) StepDots(step, steps, Modifier.padding(bottom = 8.dp).motionArrive(6, stepMillis = STEP))
        MotionFloatingAction(
            onClick = { onButton(leave) }, text = button, icon = icon,
            modifier = Modifier.fillMaxWidth().motionArrive(6, stepMillis = STEP)
                .onGloballyPositioned { bounds[0] = it.boundsInRoot() },
            emphasis = MotionFloatingActionEmphasis.Solid,
        )
        if (step > 0) MotionFloatingAction(
            onClick = { leave(onNext) }, text = stringResource(R.string.setup_skip),
            modifier = Modifier.fillMaxWidth().motionArrive(7, stepMillis = STEP),
            emphasis = MotionFloatingActionEmphasis.Quiet,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(colorScheme.background).safeDrawingPadding()) {
        val tall = maxHeight
        val wide = maxWidth
        val short = tall < 520.dp
        val large = wide >= 600.dp && !short
        if (short && wide > tall) Row(
            Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { art(minOf(tall * 0.62f, 220.dp)) }
            Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Words()
                Spacer(Modifier.height(20.dp))
                Actions()
            }
        } else Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = tall).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (large) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            // Halfway between the top and the buttons.
            if (!large) Spacer(Modifier.height(if (tall < 640.dp) 24.dp else 48.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(if (tall < 640.dp) 8.dp else 24.dp), contentAlignment = Alignment.Center) {
                    art(if (large) 264.dp else if (tall < 640.dp) tall * 0.24f else minOf(tall * 0.3f, 264.dp))
                }
                Spacer(Modifier.height(if (tall < 640.dp) 16.dp else 28.dp))
                Words()
            }
            Spacer(Modifier.height(if (large) 48.dp else 16.dp))
            Actions()
        }
        if (onBack != null) MotionBackButton(
            onBack, Modifier.padding(12.dp).size(48.dp), containerColor = colorScheme.surfaceContainerHigh,
            contentDescription = stringResource(R.string.setup_back),
        )
    }
}

@Composable
private fun StepDots(step: Int, steps: Int, modifier: Modifier = Modifier) {
    val level = rememberMotionLevel()
    Row(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 1..steps) {
            val here = i == step
            // Starts as the step before left it, so the pill is seen to move on.
            var now by remember { mutableStateOf(i == (step - 1).coerceAtLeast(1)) }
            LaunchedEffect(here) {
                delay(700)
                now = here
            }
            val width by animateDpAsState(if (now) 28.dp else 8.dp, MotionArrivalDefaults.pop(level), label = "dotWidth")
            val color by animateColorAsState(if (now) colorScheme.primary else colorScheme.outline, label = "dotColor")
            Box(Modifier.width(width).height(8.dp).background(color, CircleShape))
        }
    }
}

/** What the steps' transitions need: those are chosen outside composition, so the pages leave it here. */
object SetupColors {
    var notifications: Color = Color.Unspecified
        internal set
    var fullScreen: Color = Color.Unspecified
        internal set

    private var doneAt = 0L
    internal fun done() { doneAt = SystemClock.uptimeMillis() }

    /** Whether the app is opening out of setup's last button right now. */
    val justDone: Boolean get() = doneAt != 0L && SystemClock.uptimeMillis() - doneAt < 1500L
}
