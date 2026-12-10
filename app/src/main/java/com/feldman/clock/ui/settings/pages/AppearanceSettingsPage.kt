package com.feldman.clock.ui.settings.pages

import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.feldman.clock.R
import com.feldman.clock.ui.settings.SettingsCategoryColor
import com.feldman.clock.ui.settings.SettingsTopBar
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionScaffold
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionDynamicColorSwatch
import com.feldman.motion.MotionSymbols
import com.feldman.motion.MotionThemeRepository
import com.feldman.motion.isMotionDarkTheme
import com.feldman.motion.rememberSymbolPainter
import com.feldman.motion.MotionThemeDefaults
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSettingsPage(
    onBack: () -> Unit,
    isTab: Boolean
) {
    val context = LocalContext.current
    val themeRepository = remember(context) { MotionThemeRepository(context) }
    val scope = rememberCoroutineScope()
    val themeMode by themeRepository.themeMode.collectAsState(initial = 0)
    val themeColor by themeRepository.themeColor.collectAsState(initial = 0)
    val dynamicColor by themeRepository.dynamicColor.collectAsState(initial = true)
    val motionLevel by themeRepository.motionLevel.collectAsState(initial = MotionLevel.MEDIUM)
    val expressiveDesign by themeRepository.expressiveDesign.collectAsState(initial = true)
    val useDark = isMotionDarkTheme()
    val dynamicColorSeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
    } else {
        colorScheme.primary
    }

    MotionScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            SettingsTopBar(
                title = "Appearance",
                chromeColor = SettingsCategoryColor.THEME.container(useDark),
                onBack = if (isTab) null else onBack
            )
        }
    ) {
        Title("Theme mode")
        Section {
            val options = listOf(
                Triple(0, "System", R.drawable.ic_brightness_auto),
                Triple(1, "Light", R.drawable.ic_light_mode),
                Triple(2, "Dark", R.drawable.ic_dark_mode)
            )

            options.forEach { (id, label, icon) ->
                ChoiceItem(
                    key = id,
                    title = label,
                    icon = painterResource(icon),
                    selected = themeMode == id,
                    containerColor = if (themeMode == id) colorScheme.primary else colorScheme.surfaceVariant,
                    onClick = { scope.launch { themeRepository.setThemeMode(id) } }
                )
            }
        }

        Title("Theme color")
        Section {
            ColorPickerItem(
                colors = MotionThemeDefaults.SeedColors.map { pair -> if (useDark) pair.dark else pair.light },
                selectedIndex = if (dynamicColor) -1 else themeColor,
                onSelected = { index ->
                    scope.launch {
                        themeRepository.setThemeColor(index)
                        themeRepository.setDynamicColor(false)
                    }
                },
                dynamicColor = MotionDynamicColorSwatch(
                    color = dynamicColorSeed,
                    selected = dynamicColor,
                    onSelected = {
                        scope.launch { themeRepository.setDynamicColor(true) }
                    },
                    icon = rememberSymbolPainter(MotionSymbols.ic_hdr_auto),
                ),
            )
        }

        Title("Design")
        Section {
            SwitchItem(
                title = "Expressive design",
                description = "Use expressive, bold UI",
                icon = painterResource(R.drawable.ic_animation),
                iconStyle = MotionSectionDefaults.iconStyle(
                    shape = if (expressiveDesign) MaterialShapes.Cookie12Sided else MaterialShapes.Circle,
                    morphShape = if (expressiveDesign) MaterialShapes.Circle else MaterialShapes.Cookie12Sided,
                ),
                checked = expressiveDesign,
                onCheckedChange = { checked ->
                    scope.launch { themeRepository.setExpressiveDesign(checked) }
                }
            )
        }

        Title("Motion")
        Section {
            val options = listOf(
                Triple(MotionLevel.NONE, "None", R.drawable.ic_stop_circle),
                Triple(MotionLevel.LOW, "Low", R.drawable.ic_trail_length_short),
                Triple(MotionLevel.MEDIUM, "Medium", R.drawable.ic_trail_length_medium),
                Triple(MotionLevel.HIGH, "High", R.drawable.ic_trail_length)
            )

            options.forEach { (level, label, icon) ->
                ChoiceItem(
                    key = level.id,
                    title = label,
                    selected = motionLevel == level,
                    icon = painterResource(icon),
                    containerColor = if (motionLevel == level) colorScheme.primary else colorScheme.surfaceVariant,
                    onClick = { scope.launch { themeRepository.setMotionLevel(level) } }
                )
            }
        }

        Item { Spacer(Modifier.height(120.dp)) }
    }
}
