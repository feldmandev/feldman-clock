package com.feldman.clock.bedtime

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.feldman.clock.ui.settings.navigation.SettingsDestination
import com.feldman.clock.ui.settings.navigation.SettingsNavigation
import com.feldman.motion.MotionTheme

/** Public configuration activity registered on Clock's native Bedtime rule. */
class BedtimeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MotionTheme {
                SettingsNavigation(onBack = { finish() }, startDestination = SettingsDestination.Bedtime)
            }
        }
    }
}
