package com.feldman.clock.ui.theme

import androidx.compose.runtime.Composable
import com.feldman.motion.isMotionDarkTheme

/** Whether the app is dark right now, which its own theme setting decides before the system does. */
@Composable
fun isDarkTheme(): Boolean = isMotionDarkTheme()
