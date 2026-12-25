package com.feldman.clock.ui.standby.screensavers

import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF as AndroidRectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.feldman.motion.MotionLevel
import com.feldman.motion.rememberMotionLevel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feldman.motion.MotionFonts
import com.feldman.clock.R
import com.feldman.clock.ui.clock.automaticSplitClockFontWidth
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun SplitDigitalClock(
    time: LocalTime,
    hourColor: Color,
    minuteColor: Color,
    dateText: String,
    dateColor: Color,
    showDate: Boolean,
    nextAlarmText: String?,
    nextAlarmColor: Color,
    dateScale: Float,
    dateSpacing: Float,
    clockWeight: Float,
    clockWidth: Float,
    automaticWidth: Boolean,
    clockRoundness: Float,
    timeSpacing: Float,
    is24Hour: Boolean,
    userScale: Float,
    modifier: Modifier = Modifier
) {
    val hourPattern = if (is24Hour) "HH" else "hh"
    val hours = time.format(DateTimeFormatter.ofPattern(hourPattern))
    val minutes = time.format(DateTimeFormatter.ofPattern("mm"))
    val period = time.format(DateTimeFormatter.ofPattern("a"))
    val weightScale = clockWeight.coerceIn(0.7f, 1.3f)
    val roundScale = clockRoundness.coerceIn(0f, 2f)
    fun scaledWeight(base: Int) = (base * weightScale).roundToInt().coerceIn(100, 900)
    val scaledRoundness = (100f * roundScale).coerceIn(0f, 200f)
    val hourWeight = scaledWeight(if (is24Hour) 800 else 600)
    val minuteWeight = scaledWeight(800)
    val density = LocalDensity.current
    val context = LocalContext.current
    val baseTypeface = remember(context) {
        context.resources.getFont(com.feldman.motion.R.font.feldman_font)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        val hasSupportingInfo = showDate || !nextAlarmText.isNullOrEmpty()
        val layoutScale = userScale.coerceIn(0.5f, 1.5f)
        val safeMaxWidth = (maxWidth - 12.dp).coerceAtLeast(1.dp)
        val clockHeight = maxHeight * (
            (if (hasSupportingInfo) 0.86f else 0.97f) * layoutScale
        ).coerceAtMost(0.97f)
        val renderedClockWidth = safeMaxWidth * layoutScale.coerceAtMost(1f)
        val dateHeight = maxHeight * 0.10f
        val rowWidthPx = with(density) { renderedClockWidth.toPx() }
        val rowHeightPx = with(density) { clockHeight.toPx() }
        val dateHeightPx = with(density) { dateHeight.toPx() }
        // Sideways, the digits are limited by the height, so the date and the next alarm need
        // room of their own or they end up drawn over the time.
        val isLandscape = maxWidth > maxHeight
        val alarmHeight = dateHeight * if (isLandscape) 0.75f else 0.52f
        val alarmHeightPx = with(density) { alarmHeight.toPx() }
        val requestedDateSpacingPx = with(density) {
            dateSpacing.coerceIn(0f, 24f).dp.toPx()
        }
        val reservedInfoPx = if (isLandscape && hasSupportingInfo) {
            requestedDateSpacingPx +
                (if (showDate) dateHeightPx else 0f) +
                (if (nextAlarmText.isNullOrEmpty()) 0f else alarmHeightPx)
        } else {
            0f
        }
        val timeHeightPx = if (isLandscape) {
            minOf(rowHeightPx, with(density) { (maxHeight - 16.dp).toPx() } - reservedInfoPx)
                .coerceAtLeast(1f)
        } else {
            rowHeightPx
        }
        val timeSpacingPx = with(density) {
            (timeSpacing.coerceIn(0f, 24f) + 4f).dp.toPx()
        }
        val selectedFontWidth = remember(
            automaticWidth,
            clockWidth,
            baseTypeface,
            hourWeight,
            minuteWeight,
            scaledRoundness,
            rowWidthPx,
            timeHeightPx,
            timeSpacingPx,
            is24Hour
        ) {
            if (automaticWidth) {
                automaticSplitClockFontWidth(
                    baseTypeface = baseTypeface,
                    hourWeight = hourWeight,
                    minuteWeight = minuteWeight,
                    roundness = scaledRoundness,
                    availableWidthPx = rowWidthPx,
                    availableHeightPx = timeHeightPx,
                    spacingPx = timeSpacingPx,
                    is24Hour = is24Hour
                )
            } else {
                (clockWidth * 100f).coerceIn(25f, 151f)
            }
        }
        val availableWidthPx = (rowWidthPx - timeSpacingPx).coerceAtLeast(0f)
        val hourBoxWidthPx = availableWidthPx * if (is24Hour) 0.50f else 0.60f
        val minuteStartPx = hourBoxWidthPx + timeSpacingPx
        val rightBoxWidthPx = (rowWidthPx - minuteStartPx).coerceAtLeast(1f)
        val hourCapacity = remember(
            hours,
            baseTypeface,
            hourWeight,
            selectedFontWidth,
            scaledRoundness,
            hourBoxWidthPx,
            timeHeightPx
        ) {
            fitClockGlyph(
                text = hours,
                baseTypeface = baseTypeface,
                weight = hourWeight,
                width = selectedFontWidth,
                roundness = scaledRoundness,
                maxWidthPx = hourBoxWidthPx,
                maxHeightPx = timeHeightPx
            )
        }
        val minuteCapacity = remember(
            minutes,
            baseTypeface,
            minuteWeight,
            selectedFontWidth,
            scaledRoundness,
            rightBoxWidthPx,
            timeHeightPx
        ) {
            fitClockGlyph(
                text = minutes,
                baseTypeface = baseTypeface,
                weight = minuteWeight,
                width = selectedFontWidth,
                roundness = scaledRoundness,
                maxWidthPx = rightBoxWidthPx,
                maxHeightPx = timeHeightPx
            )
        }
        val minuteHeightFraction = 0.60f
        val targetHourHeightPx = if (is24Hour) {
            hourCapacity.inkBounds.height()
        } else {
            minOf(
                hourCapacity.inkBounds.height(),
                minuteCapacity.inkBounds.height() / minuteHeightFraction
            )
        }
        val hourGlyph = if (is24Hour) hourCapacity else remember(
            hours,
            baseTypeface,
            hourWeight,
            selectedFontWidth,
            scaledRoundness,
            hourBoxWidthPx,
            targetHourHeightPx
        ) {
            fitClockGlyph(
                text = hours,
                baseTypeface = baseTypeface,
                weight = hourWeight,
                width = selectedFontWidth,
                roundness = scaledRoundness,
                maxWidthPx = hourBoxWidthPx,
                maxHeightPx = targetHourHeightPx
            )
        }
        val minuteSlotHeightPx = if (is24Hour) timeHeightPx else (
            hourGlyph.inkBounds.height() * minuteHeightFraction
        )
        val minuteGlyph = if (is24Hour) minuteCapacity else remember(
            minutes,
            baseTypeface,
            minuteWeight,
            selectedFontWidth,
            scaledRoundness,
            rightBoxWidthPx,
            minuteSlotHeightPx
        ) {
            fitClockGlyph(
                text = minutes,
                baseTypeface = baseTypeface,
                weight = minuteWeight,
                width = selectedFontWidth,
                roundness = scaledRoundness,
                maxWidthPx = rightBoxWidthPx,
                maxHeightPx = minuteSlotHeightPx
            )
        }
        val periodHorizontalPaddingPx = with(density) { 2.dp.toPx() }
        val stackGapPx = if (is24Hour) 0f else hourGlyph.inkBounds.height() * 0.06f
        val periodPillHeightPx = if (is24Hour) 0f else (
            hourGlyph.inkBounds.height() * 0.34f
        ).coerceAtLeast(1f)
        val periodVerticalPaddingPx = periodPillHeightPx * 0.16f
        val periodGlyph = if (is24Hour) null else remember(
            period,
            baseTypeface,
            selectedFontWidth,
            scaledRoundness,
            minuteGlyph.inkBounds.width(),
            periodPillHeightPx,
            periodHorizontalPaddingPx,
            periodVerticalPaddingPx
        ) {
            fitClockGlyph(
                text = period,
                baseTypeface = baseTypeface,
                weight = scaledWeight(850),
                width = selectedFontWidth,
                roundness = scaledRoundness,
                maxWidthPx = (
                    minuteGlyph.inkBounds.width() - periodHorizontalPaddingPx * 2f
                ).coerceAtLeast(1f),
                maxHeightPx = (periodPillHeightPx - periodVerticalPaddingPx * 2f)
                    .coerceAtLeast(1f)
            )
        }
        val periodPillWidthPx = if (periodGlyph == null) 0f else minuteGlyph.inkBounds.width()
        val timeLeftPx = hourBoxWidthPx - hourGlyph.inkBounds.width()
        val timeRightPx = minuteStartPx + maxOf(minuteGlyph.inkBounds.width(), periodPillWidthPx)
        val timeOffsetX = rowWidthPx / 2f - (timeLeftPx + timeRightPx) / 2f
        val visibleTimeBottomFraction = if (is24Hour) 0.23f else 0.32f
        val timeLiftPx = reservedInfoPx / 2f
        val timeInkHeightPx = if (is24Hour) {
            maxOf(hourGlyph.inkBounds.height(), minuteGlyph.inkBounds.height())
        } else {
            hourGlyph.inkBounds.height()
        }
        val infoTopPx = timeInkHeightPx / 2f - timeLiftPx + requestedDateSpacingPx
        val dateDockOffsetY = if (isLandscape) {
            (infoTopPx + dateHeightPx / 2f).roundToInt()
        } else {
            (
                rowHeightPx * visibleTimeBottomFraction +
                    requestedDateSpacingPx + dateHeightPx * 0.30f
            ).roundToInt()
        }
        val alarmDockOffsetY = if (isLandscape) {
            (infoTopPx + (if (showDate) dateHeightPx else 0f) + alarmHeightPx / 2f).roundToInt()
        } else {
            dateDockOffsetY + if (showDate) (dateHeightPx * 0.55f).roundToInt() else 0
        }

        val hourTurn = rememberTurn(hours, hourGlyph)
        val minuteTurn = rememberTurn(minutes, minuteGlyph)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.width(renderedClockWidth).height(clockHeight)) {
                val centerY = size.height / 2f - timeLiftPx
                val hourBounds = hourGlyph.inkBounds
                drawTurn(hourTurn, hourColor) { ink ->
                    Offset(timeOffsetX + hourBoxWidthPx - ink.right, centerY - (ink.top + ink.bottom) / 2f)
                }
                if (is24Hour) {
                    drawTurn(minuteTurn, minuteColor) { ink ->
                        Offset(timeOffsetX + minuteStartPx - ink.left, centerY - (ink.top + ink.bottom) / 2f)
                    }
                } else {
                    val stackTop = centerY - hourBounds.height() / 2f
                    drawTurn(minuteTurn, minuteColor) { ink ->
                        Offset(timeOffsetX + minuteStartPx - ink.left, stackTop + minuteSlotHeightPx - ink.height() - ink.top)
                    }

                    val pillTop = stackTop + minuteSlotHeightPx + stackGapPx
                    val pillRadius = minOf(with(density) { 16.dp.toPx() }, periodPillHeightPx / 2f)
                    drawRoundRect(
                        color = minuteColor.copy(alpha = 0.22f),
                        topLeft = Offset(timeOffsetX + minuteStartPx, pillTop),
                        size = Size(periodPillWidthPx, periodPillHeightPx),
                        cornerRadius = CornerRadius(pillRadius, pillRadius)
                    )
                    periodGlyph?.let { fittedPeriod ->
                        val periodBounds = fittedPeriod.inkBounds
                        drawIntoCanvas { canvas ->
                            fittedPeriod.paint.color = minuteColor.toArgb()
                            canvas.nativeCanvas.drawText(
                                period,
                                timeOffsetX + minuteStartPx +
                                    (periodPillWidthPx - periodBounds.width()) / 2f -
                                    periodBounds.left,
                                pillTop + (periodPillHeightPx - periodBounds.height()) / 2f -
                                    periodBounds.top,
                                fittedPeriod.paint
                            )
                        }
                    }
                }
            }

            if (showDate) {
                Box(
                    modifier = Modifier
                        .width(renderedClockWidth)
                        .height(dateHeight)
                        .offset { IntOffset(0, dateDockOffsetY) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dateText,
                        modifier = Modifier.fillMaxWidth(),
                        color = dateColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = MotionFonts.feldman(
                                weight = scaledWeight(600),
                                width = selectedFontWidth,
                                slant = 0f,
                                round = scaledRoundness
                            ),
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 8.sp,
                            maxFontSize = (72 * userScale * dateScale.coerceIn(0.6f, 1.4f)).sp,
                            stepSize = 1.sp
                        )
                    )
                }
            }

            if (!nextAlarmText.isNullOrEmpty()) {
                Row(
                    modifier = Modifier
                        .width(renderedClockWidth)
                        .height(alarmHeight)
                        .offset { IntOffset(0, alarmDockOffsetY) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_tab_alarm_static),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(nextAlarmColor),
                        modifier = Modifier.height(alarmHeight * 0.32f)
                    )
                    Text(
                        text = nextAlarmText,
                        modifier = Modifier.padding(start = 4.dp),
                        color = nextAlarmColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        style = TextStyle(
                            fontFamily = MotionFonts.feldman(
                                weight = scaledWeight(600),
                                width = selectedFontWidth,
                                slant = 0f,
                                round = scaledRoundness
                            ),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            fontSize = (24 * userScale * dateScale.coerceIn(0.6f, 1.4f)).sp
                        )
                    )
                }
            }
        }
    }
}

/** Digits making way for the next ones: [progress] runs from the old ones to the [current] ones. */
private class GlyphTurn(text: String, glyph: FittedClockGlyph) {
    var previous: Pair<String, FittedClockGlyph>? = null
    var current by mutableStateOf(text to glyph)
    val progress = Animatable(0f)
}

/** The first digits stand up when the clock appears; after that the new ones push the old ones off the top. */
@Composable
private fun rememberTurn(text: String, glyph: FittedClockGlyph): GlyphTurn {
    val still = rememberMotionLevel() < MotionLevel.MEDIUM
    val turn = remember { GlyphTurn(text, glyph) }
    LaunchedEffect(text, glyph) {
        val changed = turn.current.first != text
        if (changed) turn.previous = turn.current
        if (still) turn.progress.snapTo(1f) else if (changed) turn.progress.snapTo(0f)
        turn.current = text to glyph
        if (!still) turn.progress.animateTo(1f, spring(0.72f, 90f))
        turn.previous = null
    }
    return turn
}

/** Draws the [turn], each of its digits with its own [place]: where their baseline starts, given their ink. */
private fun DrawScope.drawTurn(turn: GlyphTurn, color: Color, place: (AndroidRectF) -> Offset) {
    val at = turn.progress.value
    fun draw(digits: Pair<String, FittedClockGlyph>, height: Float, pivot: Float) {
        if (height <= 0.01f) return
        val (text, glyph) = digits
        val start = place(glyph.inkBounds)
        val edge = start.y + if (pivot == 0f) glyph.inkBounds.top else glyph.inkBounds.bottom
        drawIntoCanvas {
            glyph.paint.color = color.copy(alpha = color.alpha * (height * 1.6f).coerceIn(0f, 1f)).toArgb()
            it.nativeCanvas.save()
            it.nativeCanvas.scale(1f, height, 0f, edge)
            it.nativeCanvas.drawText(text, start.x, start.y, glyph.paint)
            it.nativeCanvas.restore()
        }
    }
    turn.previous?.let { draw(it, 1f - at, 0f) }
    draw(turn.current, at, 1f)
}

private data class FittedClockGlyph(
    val paint: AndroidPaint,
    val inkBounds: AndroidRectF
)

private fun fitClockGlyph(
    text: String,
    baseTypeface: Typeface,
    weight: Int,
    width: Float,
    roundness: Float,
    maxWidthPx: Float,
    maxHeightPx: Float
): FittedClockGlyph {
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = baseTypeface
        fontVariationSettings = "'wght' $weight, 'wdth' $width, 'ROND' $roundness, 'slnt' 0"
        fontFeatureSettings = "'pnum' 1, 'tnum' 0"
    }

    fun measure(fontSizePx: Float): AndroidRectF {
        paint.textSize = fontSizePx
        val path = AndroidPath()
        paint.getTextPath(text, 0, text.length, 0f, 0f, path)
        return AndroidRectF().also { bounds -> path.computeBounds(bounds, true) }
    }

    val targetWidth = maxWidthPx.coerceAtLeast(1f)
    val targetHeight = maxHeightPx.coerceAtLeast(1f)
    var low = 1f
    var high = 4096f
    repeat(18) {
        val middle = (low + high) / 2f
        val bounds = measure(middle)
        if (bounds.width() <= targetWidth && bounds.height() <= targetHeight) {
            low = middle
        } else {
            high = middle
        }
    }
    return FittedClockGlyph(paint, measure(low))
}
