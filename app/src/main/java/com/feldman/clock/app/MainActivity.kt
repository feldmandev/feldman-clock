package com.feldman.clock.app

import com.feldman.clock.R

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.edit
import com.feldman.clock.app.ClockApp
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.ui.onboarding.SetupNeeds
import com.feldman.motion.MotionTheme

class MainActivity : ComponentActivity() {
    companion object {
        const val KEY_IS_FIRST_LAUNCH = "key_is_first_launch"
        const val ACTION_SHOW_CLOCK = "com.feldman.clock.action.SHOW_CLOCK"
    }
    private val currentIntent = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        currentIntent.value = intent

        setContent {
            MotionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {

                    val prefs = remember {
                        ClockApplication.getDefaultSharedPreferences(applicationContext)
                    }

                    val startDestination = if (prefs.getBoolean(KEY_IS_FIRST_LAUNCH, true)) {
                        when (prefs.getInt("setup_step", 0)) {
                            1 -> Dest.SetupNotifications
                            // 2, 3 and 5 were steps that are gone; whoever stopped there has one left at most.
                            2, 3, 4, 5 -> if (SetupNeeds.fullScreen(this)) Dest.SetupFullScreenAlarms else Dest.SetupWelcome
                            else -> Dest.SetupWelcome
                        }
                    } else {
                        Dest.Alarm
                    }
                    val intent by currentIntent
                    ClockApp(intent = intent, startDestination = startDestination)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        currentIntent.value = intent
        setIntent(intent)
    }
}
