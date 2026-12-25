package com.feldman.clock.ui.components

import android.Manifest
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feldman.clock.R
import com.feldman.clock.core.util.NotificationPermissionHelper
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionIcon
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSymbol
import com.feldman.motion.motionArrive

/** A refusal this fast was the system's own: it no longer asks, and only its settings can help. */
private const val REFUSED_UNASKED_MILLIS = 400L

/** Asks for notifications, in the system's dialog while it still shows one and in its settings after that. */
@Composable
fun rememberNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    var askedAt by remember { mutableLongStateOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && SystemClock.uptimeMillis() - askedAt < REFUSED_UNASKED_MILLIS) NotificationPermissionHelper.openNotificationSettings(context)
    }
    return remember(launcher) {
        {
            askedAt = SystemClock.uptimeMillis()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** One line over a list whose items cannot ring, and the one thing to do about it. The page stays usable under it. */
@Composable
fun NotificationsOffCard(text: String, modifier: Modifier = Modifier) {
    val request = rememberNotificationRequest()
    Row(
        modifier.fillMaxWidth().motionArrive()
            .background(colorScheme.tertiaryContainer, RoundedCornerShape(MotionSectionDefaults.outerCornerRadius()))
            .heightIn(min = 72.dp).padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        MotionIcon(MotionSymbol("notifications_off", 1f), null, tint = colorScheme.onTertiaryContainer)
        Text(text, Modifier.weight(1f), style = typography.titleMedium, color = colorScheme.onTertiaryContainer)
        MotionButton(
            onClick = request, text = stringResource(R.string.setup_allow), modifier = Modifier.widthIn(min = 88.dp),
            sizes = MotionButtonDefaults.sizes(height = 48.dp, fontSize = 16.sp),
            states = MotionButtonDefaults.states(default = MotionButtonState(backgroundColor = colorScheme.tertiary, contentColor = colorScheme.onTertiary)),
        )
    }
}
