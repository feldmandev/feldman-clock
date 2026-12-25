package com.feldman.clock.ui.settings.pages

import com.feldman.clock.ui.settings.SettingsScaffold
import com.feldman.clock.ui.settings.MotionLevelPreview
import com.feldman.clock.ui.components.Choices
import com.feldman.clock.ui.components.ColorChoices
import com.feldman.clock.ui.components.IconChoices
import com.feldman.clock.ui.components.WallpaperChoice
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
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
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionThemeRepository
import com.feldman.motion.isMotionDarkTheme
import com.feldman.motion.MotionThemeDefaults
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSettingsPage(
    onBack: () -> Unit,
    isTab: Boolean
) {
    val context = LocalContext.current
    val themeRepository = remember(context) { MotionThemeRepository(context) }
    val scope = rememberCoroutineScope()
    // Seed every control from the values the app theme has already loaded, as Motion Gallery's
    // Appearance page does. Cold defaults (System, the first seed, Medium) made the page compose
    // one selection and switch to the real one a frame later, leaving rows mid-transition with
    // unreadable labels.
    val initial = remember(themeRepository) {
        runBlocking {
            AppearanceSnapshot(
                themeMode = themeRepository.themeMode.first(),
                themeColor = themeRepository.themeColor.first(),
                dynamicColor = themeRepository.dynamicColor.first(),
                motionLevel = themeRepository.motionLevel.first(),
                expressiveDesign = themeRepository.expressiveDesign.first(),
            )
        }
    }
    val themeMode by themeRepository.themeMode.collectAsState(initial = initial.themeMode)
    val themeColor by themeRepository.themeColor.collectAsState(initial = initial.themeColor)
    val dynamicColor by themeRepository.dynamicColor.collectAsState(initial = initial.dynamicColor)
    val motionLevel by themeRepository.motionLevel.collectAsState(initial = initial.motionLevel)
    val expressiveDesign by themeRepository.expressiveDesign.collectAsState(initial = initial.expressiveDesign)
    val useDark = isMotionDarkTheme()

    SettingsScaffold("Appearance", if (isTab) null else onBack, SettingsCategoryColor.THEME) {
        Title("Theme mode")
        Item {
            IconChoices(listOf("System" to "brightness_auto", "Light" to "light_mode", "Dark" to "dark_mode"), themeMode.coerceIn(0, 2), { mode ->
                scope.launch { themeRepository.setThemeMode(mode) }
            })
        }

        Title("Theme color")
        Item {
            WallpaperChoice(dynamicColor) { scope.launch { themeRepository.setDynamicColor(true) } }
        }
        Item {
            ColorChoices(MotionThemeDefaults.SeedColors.map { if (useDark) it.dark else it.light }, if (dynamicColor) -1 else themeColor, { index ->
                scope.launch {
                    themeRepository.setThemeColor(index)
                    themeRepository.setDynamicColor(false)
                }
            })
        }

        Title("Design")
        Section {
            SwitchItem(
                title = "Expressive design",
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
        val levels = listOf(MotionLevel.NONE, MotionLevel.LOW, MotionLevel.MEDIUM, MotionLevel.HIGH)
        Item {
            Choices(listOf("None", "Low", "Medium", "High"), levels.indexOf(motionLevel), { scope.launch { themeRepository.setMotionLevel(levels[it]) } }) { index, ink, chosen ->
                MotionLevelPreview(levels[index], ink, chosen)
            }
        }

        Item { Spacer(Modifier.height(120.dp)) }
    }
}

private data class AppearanceSnapshot(
    val themeMode: Int,
    val themeColor: Int,
    val dynamicColor: Boolean,
    val motionLevel: MotionLevel,
    val expressiveDesign: Boolean,
)
