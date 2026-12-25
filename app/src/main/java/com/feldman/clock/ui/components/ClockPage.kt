package com.feldman.clock.ui.components

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feldman.motion.MotionButton
import com.feldman.motion.MotionButtonDefaults
import com.feldman.motion.MotionButtonState
import com.feldman.motion.MotionSymbol
import com.feldman.motion.motionArrive

/** A page of the clock: [content] under its name, all on one colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockPage(title: String, onBack: (() -> Unit)?, onSettings: (() -> Unit)?, actions: List<BarAction> = emptyList(), content: @Composable () -> Unit) {
    val scroll = rememberBarScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            ClockTopBar(title, onBack, scroll, actions + listOfNotNull(onSettings?.let { BarAction("settings", "Settings", turns = true, onClick = it) }))
        },
    ) { padding -> Box(Modifier.fillMaxSize().padding(padding)) { content() } }
}

/**
 * A page with nothing on it yet, or something in its way: a picture, what it is in a few words and
 * at most one thing to do about it.
 */
@Composable
fun ClockEmptyPage(
    art: @Composable (Dp) -> Unit, title: String, line: String, modifier: Modifier = Modifier,
    button: String? = null, icon: String = "check", onButton: () -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val tall = maxHeight
    Column(
        // The bar floats over the bottom of the page; the group sits in the middle of the rest.
        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 112.dp).widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(16.dp)) { art(minOf(tall * 0.3f, 192.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(title, Modifier.motionArrive(3), style = typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(line, Modifier.motionArrive(4), style = typography.bodyLarge, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(24.dp))
            MotionButton(
                onClick = onButton, modifier = Modifier.fillMaxWidth().motionArrive(5), text = button, icon = MotionSymbol(icon),
                sizes = MotionButtonDefaults.sizes(height = 64.dp, fontSize = 20.sp),
                states = MotionButtonDefaults.states(default = MotionButtonState(backgroundColor = colorScheme.primary, contentColor = colorScheme.onPrimary)),
            )
        }
    }
}

/** The clock's own digits: Feldman's font, narrow enough to stand tall and as round as it goes. */
@OptIn(ExperimentalTextApi::class)
fun clockDigits(weight: Int = 500, width: Float = 60f, round: Float = 100f) = FontFamily(
    Font(
        resId = com.feldman.motion.R.font.feldman_font,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight.coerceIn(1, 1000)),
            FontVariation.width(width),
            FontVariation.Setting("opsz", 144f),
            FontVariation.Setting("ROND", round.coerceIn(0f, 100f)),
        )
    )
)

/**
 * A running number as large as fits, up to [max]. It is sized for its widest digits, so it holds
 * still while it counts, and only shrinks when it gains one.
 */
@Composable
fun BigNumber(
    text: AnnotatedString, modifier: Modifier = Modifier, max: Dp = 128.dp, family: FontFamily = BigDigits,
    color: Color = colorScheme.onSurface, label: String = text.text,
) = BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(4)
    val base = with(density) { max.toSp() }
    val style = TextStyle(
        fontFamily = family, fontSize = base, fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val probe = text.text.map { if (it.isDigit()) '0' else it }.joinToString("")
    val natural = remember(probe, family, base) { measurer.measure(probe, style, softWrap = false, maxLines = 1).size.width }
    val fit = (constraints.maxWidth * 0.98f / natural).coerceAtMost(1f)
    Text(text, style = style.copy(fontSize = base * fit, lineHeight = base * fit), color = color, softWrap = false, maxLines = 1)
}

val BigDigits: FontFamily by lazy { clockDigits(560, 72f) }

/** Remembers the last value [content] was given that was not null, for something on its way out. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null && value != last) last = value
    return value ?: last
}
