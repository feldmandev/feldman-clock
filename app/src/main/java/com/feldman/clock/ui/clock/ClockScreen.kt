package com.feldman.clock.ui.clock

import com.feldman.clock.ui.components.dialogFieldColors
import androidx.compose.foundation.lazy.items
import com.feldman.clock.ui.components.NestedCorner
import com.feldman.clock.ui.components.keyColor
import com.feldman.clock.ui.components.TileGap
import com.feldman.clock.ui.components.Tile
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feldman.clock.app.navigation.Dest
import com.feldman.clock.core.util.isScreenWide
import com.feldman.clock.ui.LocalFabExpandSource
import com.feldman.clock.ui.clock.model.City
import com.feldman.clock.ui.components.ClockDialog
import com.feldman.clock.ui.components.ClockPage
import com.feldman.clock.ui.components.SwipeToDelete
import com.feldman.clock.ui.components.clockDigits
import com.feldman.clock.ui.components.positionIn
import com.feldman.motion.LocalMotionNavigationPreview
import com.feldman.motion.MotionBottomBarSpacer
import com.feldman.motion.MotionCard
import com.feldman.motion.MotionFonts
import com.feldman.motion.MotionItemPosition
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionRollingText
import com.feldman.motion.MotionSectionDefaults
import com.feldman.motion.MotionSymbol
import com.feldman.motion.MotionTextField
import com.feldman.motion.motionArrive
import com.feldman.motion.motionLanding
import com.feldman.motion.rememberMotionLevel
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The clock's face: tall, narrow and as round as the font goes. */
private val FaceDigits by lazy { clockDigits(420, 60f) }

@Composable
fun ClockScreen(
    viewModel: ClockViewModel = viewModel(),
    onFabClick: ((() -> Unit)?) -> Unit,
    onNavigate: (Dest) -> Unit,
    onBack: () -> Unit,
    isTab: Boolean
) {
    val cities by viewModel.cities.collectAsState()
    val now by viewModel.currentTime.collectAsState()
    val localWeather by viewModel.localWeather.collectAsState()
    val cityWeather by viewModel.cityWeather.collectAsState()
    val level = rememberMotionLevel()
    var adding by rememberSaveable { mutableStateOf(false) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { viewModel.refreshWeather() }
    val request = { askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION)) }

    val previewing = LocalMotionNavigationPreview.current
    LaunchedEffect(previewing) {
        if (previewing) return@LaunchedEffect
        onFabClick { adding = true }
        if (viewModel.hasLocationPermission()) viewModel.refreshWeather() else request()
    }

    val grid = rememberLazyGridState()
    val known = remember { cities.mapTo(HashSet()) { it.id } }
    val ids = cities.map { it.id }
    LaunchedEffect(ids) {
        val new = ids.indexOfFirst { it !in known }
        known += ids
        if (new >= 0) grid.animateScrollToItem(new)
    }

    @Composable
    fun Now(modifier: Modifier, max: Dp) = LocalTime(now, viewModel.is24HourFormat(), viewModel.getDateFormatPattern(), localWeather, viewModel.hasLocationPermission(), request, max, modifier)

    @Composable
    fun Cities(modifier: Modifier, columns: Int) = LazyVerticalGrid(
        columns = GridCells.Fixed(columns), state = grid,
        modifier = modifier.clip(RoundedCornerShape(topStart = MotionSectionDefaults.outerCornerRadius(), topEnd = MotionSectionDefaults.outerCornerRadius())),
        horizontalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing), verticalArrangement = Arrangement.spacedBy(MotionSectionDefaults.ItemSpacing),
    ) {
        itemsIndexed(cities, key = { _, city -> city.id }) { index, city ->
            val position = if (columns > 1) MotionItemPosition.Alone else positionIn(index, cities.size)
            SwipeToDelete(
                city.id, { viewModel.deleteCity(city) }, position,
                Modifier.animateItem(null, if (level == MotionLevel.NONE) null else spring<IntOffset>(0.78f, 380f), null)
                    .motionLanding(remember { city.id !in known }),
            ) { CityCard(city, now, viewModel.is24HourFormat(), cityWeather[city.id], position) }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { MotionBottomBarSpacer() }
    }

    ClockPage("Clock", onBack = if (isTab) null else onBack, onSettings = { onNavigate(Dest.Settings) }) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            val columns = if (isScreenWide()) 2 else 1
            if (maxHeight < 420.dp && maxWidth > 560.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { Now(Modifier.fillMaxWidth(), 120.dp) }
                Cities(Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp), 1)
            } else Column(Modifier.fillMaxSize()) {
                Now(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 28.dp), if (columns > 1) 176.dp else 148.dp)
                if (cities.isNotEmpty()) Cities(Modifier.fillMaxWidth().weight(1f), columns)
            }
        }
    }

    if (adding) CityPicker(cities.mapTo(HashSet()) { it.id }, viewModel, now, onDismiss = { adding = false }) {
        viewModel.addCity(it)
        adding = false
    }
}

/** Here and now, as large as fits. Every pair of digits rolls on when its time comes. */
@Composable
private fun LocalTime(
    now: Long, is24Hour: Boolean, dateFormat: String, weather: Weather?, located: Boolean, onLocate: () -> Unit, max: Dp, modifier: Modifier,
) {
    val calendar = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    val hours = DateFormat.format(if (is24Hour) "HH" else "h", calendar).toString()
    val minutes = DateFormat.format("mm", calendar).toString()
    val half = if (is24Hour) null else DateFormat.format("aa", calendar).toString()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = listOfNotNull("$hours:$minutes", half).joinToString(" ") },
            contentAlignment = Alignment.Center) {
            val base = with(LocalDensity.current) { max.toSp() }
            val style = TextStyle(fontFamily = FaceDigits, fontSize = base, fontFeatureSettings = "tnum", platformStyle = PlatformTextStyle(includeFontPadding = false))
            val measurer = rememberTextMeasurer(2)
            // Sized for two digits of hours, so that it never changes size.
            val natural = remember(base) { measurer.measure("00:00:00", style, softWrap = false).size.width }
            val size = base * (constraints.maxWidth * 0.97f / natural).coerceAtMost(1f)
            val fitted = style.copy(fontSize = size, lineHeight = size)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MotionRollingText(hours, style = fitted, color = colorScheme.onSurface)
                    Text(":", style = fitted, color = colorScheme.onSurface)
                    MotionRollingText(minutes, style = fitted, color = colorScheme.onSurface)
                    Text(":", style = fitted, color = colorScheme.primary)
                    MotionRollingText(DateFormat.format("ss", calendar).toString(), style = fitted, color = colorScheme.primary)
                }
            }
        }
        Text(listOfNotNull(half, DateFormat.format(dateFormat, calendar).toString()).joinToString(" · "), Modifier.padding(top = 8.dp),
            style = typography.titleLarge.copy(fontFamily = MotionFonts.feldman(weight = 500, round = 200f)), color = colorScheme.onSurface)
        val missing = weather == null && !located
        Text(
            weather?.let { "${it.temperature.roundToInt()}° · ${it.description}" } ?: if (located) " " else "Allow location for weather",
            Modifier.padding(top = 2.dp).clip(RoundedCornerShape(16.dp)).then(if (missing) Modifier.clickable(onClick = onLocate).padding(horizontal = 12.dp, vertical = 12.dp) else Modifier),
            style = typography.bodyLarge, color = if (missing) colorScheme.primary else colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CityCard(city: City, now: Long, is24Hour: Boolean, weather: Weather?, position: MotionItemPosition) {
    val there = remember(city.timeZone, now / 60_000) { Calendar.getInstance(TimeZone.getTimeZone(city.timeZone)).apply { timeInMillis = now } }
    val hour = there.get(Calendar.HOUR_OF_DAY)
    val minute = there.get(Calendar.MINUTE)
    val time = "${if (is24Hour) "%02d".format(hour) else "${if (hour % 12 == 0) 12 else hour % 12}"}:${"%02d".format(minute)}"
    MotionCard(position, containerColor = colorScheme.surfaceContainerHigh, contentPadding = 0.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(start = 16.dp, end = 20.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CitySky(hour + minute / 60f)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(city.name, style = typography.titleLarge, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(city.aheadOfHere(now), style = typography.bodyMedium, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (weather != null) Text("${weather.temperature.roundToInt()}° · ${weather.description}", Modifier.motionArrive(), style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val size = with(LocalDensity.current) { 58.dp.toSp() }
            Column(horizontalAlignment = Alignment.End) {
                MotionRollingText(time, style = TextStyle(fontFamily = FaceDigits, fontSize = size, lineHeight = size, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    color = colorScheme.onSurface)
                if (!is24Hour) Text(DateFormat.format("aa", there).toString(), style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Finds a city by name; until something is typed, those of the user's own part of the world. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CityPicker(taken: Set<String>, viewModel: ClockViewModel, now: Long, onDismiss: () -> Unit, onPick: (City) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val near = remember { viewModel.getLocalCitySuggestions().filterNot { it.id in taken } }
    var found by remember { mutableStateOf<List<City>?>(near) }
    LaunchedEffect(query) {
        if (query.length < 2) { found = near; return@LaunchedEffect }
        // Not for every letter. What is there stays meanwhile, unless finding takes a while.
        delay(200)
        val waiting = launch { delay(400); found = null }
        val cities = viewModel.searchWorldwideCities(query.trim()).filterNot { it.id in taken }.distinctBy { it.id }
        waiting.cancel()
        found = cities
    }
    val tall = LocalConfiguration.current.screenHeightDp.dp
    ClockDialog(onDismiss, if (tall < 480.dp) null else "Add city", confirm = null, expandFrom = LocalFabExpandSource.current) {
        Column {
            MotionTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = "Search cities", icon = MotionSymbol("search"), clearable = true,
                corner = NestedCorner, colors = dialogFieldColors())
            Spacer(Modifier.height(12.dp))
            // One height, so that the dialog does not jump about while typing.
            Box(Modifier.fillMaxWidth().height((tall * 0.44f).coerceIn(96.dp, 420.dp)), contentAlignment = Alignment.TopCenter) {
                val cities = found
                when {
                    cities == null -> CircularWavyProgressIndicator(Modifier.padding(32.dp).size(48.dp))
                    cities.isEmpty() -> Text(if (query.length < 2) "Type the name of a city" else "No cities found", Modifier.padding(32.dp), style = typography.titleMedium, color = colorScheme.onSurface, textAlign = TextAlign.Center)
                    else -> LazyColumn(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(NestedCorner)),
                        verticalArrangement = Arrangement.spacedBy(TileGap),
                    ) {
                        items(cities, key = { it.id }) { city ->
                            val there = remember(city, now / 60_000) { Calendar.getInstance(TimeZone.getTimeZone(city.timeZone)).apply { timeInMillis = now } }
                            Tile(keyColor(), Modifier.fillMaxWidth().height(76.dp).animateItem(tween(160), spring(0.85f, 500f), tween(100)), onClick = { onPick(city) }) {
                                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CitySky(there.get(Calendar.HOUR_OF_DAY) + there.get(Calendar.MINUTE) / 60f, size = 48.dp)
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(city.name, style = typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        // The state or province comes first: it tells one Springfield from another.
                                        val place = listOf(city.state, city.country).filter { it.isNotBlank() && it != city.name }.joinToString(", ")
                                        Text(place, style = typography.bodyMedium, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(city.aheadOfHere(now), style = typography.titleMedium, color = colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
