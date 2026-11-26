package io.github.pedrograu.foyer.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Text
import io.github.pedrograu.foyer.weather.WeatherDay
import io.github.pedrograu.foyer.weather.WeatherHour
import io.github.pedrograu.foyer.weather.WeatherNow
import io.github.pedrograu.foyer.weather.degrees
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The forecast, over the home screen, opened by clicking the weather by the clock. Back closes it. */
@Composable
internal fun WeatherForecastPopup(now: WeatherNow, place: String?, onDismiss: () -> Unit) {
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        // Nothing in the panel is clickable; it takes focus so the remote's Back reaches it.
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { focus.requestFocus() }
        }
        // The TV's clock, as the place's local time: the place is normally where the TV is.
        val localTime = remember { java.time.LocalDateTime.now().toString() }
        WeatherForecastPanel(now.upcoming(localTime), place, Modifier.focusRequester(focus).focusable())
    }
}

@Composable
internal fun WeatherForecastPanel(now: WeatherNow, place: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.width(880.dp).background(Palette.surface, RoundedCornerShape(20.dp)).padding(horizontal = 32.dp, vertical = 28.dp),
    ) {
        // Now: the moving icon, the temperature, the sky in words, today's high and low.
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedWeatherIcon(now.sky, now.isDay, 96.dp)
            Spacer(Modifier.width(24.dp))
            Column {
                Text(place ?: "Weather", fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(now.degrees, fontSize = 52.sp, color = Color.White, fontWeight = FontWeight.Light)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.padding(bottom = 10.dp)) {
                        Text(now.description, fontSize = 20.sp, color = Color.White)
                        now.days.firstOrNull()?.let { today ->
                            Text("High ${degrees(today.high)} · Low ${degrees(today.low)}", fontSize = 14.sp, color = Palette.soft)
                        }
                    }
                }
            }
        }
        if (now.hours.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            RainChart(now.hours, now.rainUnit)
        }
        if (now.days.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth()) {
                now.days.take(7).forEachIndexed { i, day -> DayColumn(day, i == 0, now.rainUnit, Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Rain over the next hours: one bar per hour, as tall as the chance of rain. Hours when rain
 * is expected (some mm forecast) are bright; the rest are faint.
 */
@Composable
private fun RainChart(hours: List<WeatherHour>, unit: String) {
    val context = LocalContext.current
    val is24h = remember { DateFormat.is24HourFormat(context) }
    val total = hours.sumOf { it.rain }
    val likeliest = hours.filter { (it.rainChance ?: 0) > 0 }.maxByOrNull { it.rainChance ?: 0 }
    val title = when {
        total <= 0.0 && (likeliest?.rainChance ?: 0) < 20 -> "No rain expected in the next ${hours.size} hours"
        else -> buildString {
            append("Rain in the next ${hours.size} hours")
            if (total > 0) append(" · ${amount(total, unit)}")
            likeliest?.let { append(" · most likely around ${hourLabel(it.time, is24h)}") }
        }
    }
    Text(title, fontSize = 15.sp, color = Color.White)
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(72.dp)) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val gap = 3.dp.toPx()
            val barWidth = (size.width - gap * (hours.size - 1)) / hours.size
            // A faint baseline, so a dry forecast still reads as a chart.
            drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            hours.forEachIndexed { i, hour ->
                val chance = (hour.rainChance ?: 0).coerceIn(0, 100)
                val h = (size.height * chance / 100f).coerceAtLeast(if (chance > 0) 2.dp.toPx() else 0f)
                if (h > 0f) {
                    drawRoundRect(
                        color = RAIN.copy(alpha = if (hour.rain > 0) 0.95f else 0.35f),
                        topLeft = Offset(i * (barWidth + gap), size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    // An hour label every 3 hours, under its bar, with the width of those 3 bars to fit in.
    Row(Modifier.fillMaxWidth()) {
        hours.chunked(3).forEach { group ->
            Box(Modifier.weight(group.size.toFloat())) {
                Text(hourLabel(group.first().time, is24h), fontSize = 12.sp, color = Palette.muted, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun DayColumn(day: WeatherDay, today: Boolean, unit: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (today) "Today" else dayName(day.date), fontSize = 14.sp, color = if (today) Color.White else Palette.soft)
        WeatherIcon(day.sky, isDay = true, size = 36.dp)
        Text("${degrees(day.high)} / ${degrees(day.low)}", fontSize = 15.sp, color = Color.White, textAlign = TextAlign.Center)
        Text(
            dayRain(day.rain, day.rainChance, unit),
            fontSize = 12.sp,
            color = if (day.rain > 0 || (day.rainChance ?: 0) >= 30) RAIN else Palette.muted,
            maxLines = 1,
        )
    }
}

/**
 * A day's rain: chance and amount, e.g. "80% · 4.2 mm". The chance and the amount come from
 * different models and can disagree; a 0% chance next to some rain reads as a mistake, so
 * then only the amount shows.
 */
internal fun dayRain(rain: Double, chance: Int?, unit: String): String = when {
    rain > 0 && chance != null && chance > 0 -> "$chance% · ${amount(rain, unit)}"
    rain > 0 -> amount(rain, unit)
    chance != null && chance > 0 -> "$chance%"
    else -> "Dry"
}

/** A day's short name, e.g. "Fri": in English, like the rest of Foyer's words. */
internal fun dayName(date: String): String =
    runCatching { LocalDate.parse(date).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }.getOrDefault(date)

/** The hour of a forecast time like 2026-11-27T15:00: "15" or "3 PM", as the TV shows time. */
private fun hourLabel(time: String, is24h: Boolean): String {
    val hour = time.substringAfter('T').substringBefore(':').toIntOrNull() ?: return ""
    return if (is24h) "%02d".format(hour) else "${(hour + 11) % 12 + 1} ${if (hour < 12) "AM" else "PM"}"
}

/** Rain with a decimal point, e.g. "0.9 mm", matching Foyer's English. */
private fun amount(rain: Double, unit: String): String =
    if (unit == "in") "%.2f in".format(Locale.ENGLISH, rain) else "%.1f mm".format(Locale.ENGLISH, rain)
