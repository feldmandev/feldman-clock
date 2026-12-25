package com.feldman.clock.ui.settings

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.feldman.clock.ui.components.ChoiceDialog
import com.feldman.motion.MotionSectionScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.feldman.clock.ui.components.BarAction
import com.feldman.clock.ui.components.ClockTopBar
import com.feldman.clock.ui.components.rememberBarScroll
import com.feldman.clock.ui.theme.isDarkTheme
import com.feldman.motion.MotionScaffold
import com.feldman.motion.MotionScaffoldScope

/** A page of settings under its name, which gets out of the way as the page is scrolled. The way back wears the colour of the page's [category]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScaffold(
    title: String, onBack: (() -> Unit)?, category: SettingsCategoryColor? = null, actions: List<BarAction> = emptyList(),
    content: @Composable MotionScaffoldScope.() -> Unit,
) {
    val scroll = rememberBarScroll()
    val dark = isDarkTheme()
    MotionScaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            ClockTopBar(
                title, onBack, scroll, actions,
                backColor = category?.container(dark) ?: colorScheme.secondaryContainer, backInk = category?.content(dark) ?: colorScheme.onSecondaryContainer,
            )
        },
        content = content,
    )
}

/** A setting with one of several values. The row says which; all of them are in a dialog. */
@Composable
internal fun MotionSectionScope.ChoiceItem(label: String, options: List<String>, selected: String, onSelected: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PageItem(title = label, description = selected, onClick = { open = true })
    if (open) ChoiceDialog(label, options, { it }, selected, onSelected, onDismiss = { open = false })
}
