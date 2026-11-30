@file:OptIn(ExperimentalTvMaterial3Api::class)

package io.github.pedrograu.foyer.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle as UiTextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.pedrograu.foyer.weather.Sky
import io.github.pedrograu.foyer.weather.WeatherDay
import io.github.pedrograu.foyer.weather.WeatherHour
import io.github.pedrograu.foyer.weather.WeatherNow
import io.github.pedrograu.foyer.weather.degrees
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The weather, full screen, opened by clicking the weather by the clock. Left and Right move
 * through the days; the day in focus fills the screen above. Back closes it.
 */
@Composable
internal fun WeatherScreenPopup(now: WeatherNow, place: String?, onDismiss: () -> Unit) {
    Popup(onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        // The TV's clock, as the place's local time: the place is normally where the TV is.
        val localTime = remember { java.time.LocalDateTime.now().toString() }
        WeatherScreen(now, place, localTime)
    }
}

/** [localTime]: the place's time now, e.g. 2026-11-27T15:40, passed in so screenshots are stable. */
@Composable
internal fun WeatherScreen(now: WeatherNow, place: String?, localTime: String) {
    val forecast = remember(now, localTime) { now.fromToday(localTime) }
    val days = forecast.days.take(7)
    var selected by remember { mutableIntStateOf(0) }
    val day = days.getOrNull(selected)
    val today = selected == 0
    // Today's sky is the sky now (night included); other days show their daytime sky.
    val sky = if (today || day == null) now.sky else day.sky
    val isDay = if (today) now.isDay else true

    val firstDay = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstDay.requestFocus() }
    }

    Box(Modifier.fillMaxSize()) {
        SkyBackground(sky, isDay)
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
            // The day's headline: slides in from the side it was reached from.
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(320)) { it / 6 * dir } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it / 6 * dir } + fadeOut(tween(220)))
                },
                label = "day",
            ) { index ->
                DayHeadline(forecast, place, days.getOrNull(index), index == 0)
            }
            Spacer(Modifier.weight(1f))
            day?.let {
                val hours = forecast.hoursOn(it.date)
                if (hours.isNotEmpty()) {
                    DayChart(hours, forecast.rainUnit, nowHour = if (today) localTime.take(13) else null)
                }
            }
            Spacer(Modifier.height(16.dp))
            if (days.isNotEmpty()) {
                val weekLow = days.minOf { it.low }
                val weekHigh = days.maxOf { it.high }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    days.forEachIndexed { i, d ->
                        DayCard(
                            d, i == 0, selected = i == selected, weekLow, weekHigh,
                            modifier = Modifier.weight(1f)
                                .then(if (i == 0) Modifier.focusRequester(firstDay) else Modifier)
                                .onFocusChanged { if (it.isFocused) selected = i },
                        )
                    }
                }
            }
        }
    }
}

/** The big icon, the temperature, the sky in words and the day's details. */
@Composable
private fun DayHeadline(now: WeatherNow, place: String?, day: WeatherDay?, today: Boolean) {
    val context = LocalContext.current
    val is24h = remember { DateFormat.is24HourFormat(context) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedWeatherIcon(if (today || day == null) now.sky else day.sky, if (today) now.isDay else true, 112.dp)
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            Text(place ?: "Weather", fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                day?.let { if (today) "Today · ${longDate(it.date)}" else longDate(it.date) } ?: "Now",
                fontSize = 18.sp, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (today || day == null) now.degrees else degrees(day.high), fontSize = 72.sp, color = Color.White,
                    fontWeight = FontWeight.Light)
                if (day != null) {
                    // Today: the high and low beside the temperature now. Another day: its low after its high.
                    Text(
                        if (today) "   High ${degrees(day.high)} · Low ${degrees(day.low)}" else " / ${degrees(day.low)}",
                        fontSize = if (today) 16.sp else 30.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1,
                        fontWeight = if (today) FontWeight.Normal else FontWeight.Light,
                        modifier = Modifier.padding(bottom = if (today) 18.dp else 14.dp),
                    )
                }
            }
            Text(
                buildString {
                    append(if (today || day == null) now.description else day.description)
                    if (today) now.feelsLike?.let { append(" · Feels like ${degrees(it)}") }
                },
                fontSize = 18.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (day != null) {
            val details = buildList {
                add("Rain" to dayRain(day.rain, day.rainChance, now.rainUnit))
                val wind = if (today) now.wind ?: day.windMax else day.windMax
                wind?.let { add((if (today && now.wind != null) "Wind" else "Wind up to") to "${it.roundToInt()} ${now.windUnit}") }
                if (today) now.humidity?.let { add("Humidity" to "$it%") }
                day.uvMax?.let { add("UV index" to uvLabel(it)) }
                day.sunrise?.let { add("Sunrise" to clockLabel(it, is24h)) }
                day.sunset?.let { add("Sunset" to clockLabel(it, is24h)) }
            }.take(6)
            DetailGrid(details)
        }
    }
}

/** Up to six label-and-value pairs, in three columns. */
@Composable
private fun DetailGrid(details: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        details.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, value) ->
                    Column(
                        Modifier.width(148.dp).background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
                        Text(value, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * The day hour by hour: a smooth temperature curve with its warmth shaded below, the
 * temperature and sky every 3 hours, and the chance of rain as bars along the bottom. On
 * today, hours already gone are faded and a line marks now. Choosing another day morphs the
 * curve and the bars into the new day's shape.
 */
@Composable
private fun DayChart(hours: List<WeatherHour>, rainUnit: String, nowHour: String?) {
    val context = LocalContext.current
    val is24h = remember { DateFormat.is24HourFormat(context) }
    val measurer = rememberTextMeasurer()
    val temps = hours.map { it.temperature }
    val known = temps.filterNotNull()
    val hasCurve = known.size == hours.size && known.size >= 2
    val lo = known.minOrNull() ?: 0.0
    val hi = known.maxOrNull() ?: 0.0
    val span = (hi - lo).coerceAtLeast(4.0)
    // Each hour's height in the chart, 0 (bottom) to 1 (top), and its rain, 0 to 1.
    val target = remember(hours) {
        Shape(
            heights = temps.map { t -> t?.let { ((it - ((hi + lo) / 2 - span / 2)) / span).toFloat() } ?: 0f },
            rain = hours.map { ((it.rainChance ?: 0).coerceIn(0, 100)) / 100f },
        )
    }
    // From the shape on screen when the day changed, to the new day's.
    val progress = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        from = if (from.heights.size == target.heights.size) from.lerp(to, progress.value) else target
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
    }
    val nowIndex = nowHour?.let { h -> hours.indexOfFirst { it.time.take(13) == h } }?.takeIf { it >= 0 }

    Text(rainSummary(hours, rainUnit, is24h), fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
    Spacer(Modifier.height(6.dp))
    val labelStyle = UiTextStyle(color = Color.White, fontSize = 13.sp)
    Canvas(Modifier.fillMaxWidth().height(112.dp)) {
        val p = progress.value
        val shape = if (from.heights.size == to.heights.size && to.heights.size == hours.size) from.lerp(to, p) else target
        val n = hours.size
        val step = size.width / n
        fun x(i: Int) = step * (i + 0.5f)
        val rainBand = 24.dp.toPx()
        val top = 20.dp.toPx() // room for the labels above the curve
        val bottom = size.height - rainBand - 6.dp.toPx()
        fun y(i: Int) = bottom - shape.heights[i] * (bottom - top)
        val past = nowIndex?.let { x(it) } ?: 0f

        // Rain: one bar per hour, as tall as its chance; bright when rain is actually forecast.
        hours.forEachIndexed { i, hour ->
            val chance = shape.rain[i]
            if (chance > 0.005f) {
                val h = (rainBand * chance).coerceAtLeast(2.dp.toPx())
                val faded = nowIndex != null && i < nowIndex
                drawRoundRect(
                    RAIN.copy(alpha = (if (hour.rain > 0) 0.95f else 0.4f) * (if (faded) 0.4f else 1f)),
                    topLeft = Offset(x(i) - step * 0.35f, size.height - h),
                    size = Size(step * 0.7f, h),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
        drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())

        if (hasCurve) {
            val points = hours.indices.map { Offset(x(it), y(it)) }
            val curve = smoothPath(points)
            val fill = Path().apply {
                addPath(curve)
                lineTo(points.last().x, bottom)
                lineTo(points.first().x, bottom)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(WARM.copy(alpha = 0.4f), WARM.copy(alpha = 0f)), top, bottom))
            // Hours gone are drawn faint, the rest bright.
            clipRect(right = past) { drawPath(curve, Color.White.copy(alpha = 0.35f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
            clipRect(left = past) { drawPath(curve, Brush.horizontalGradient(listOf(SUN, WARM)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
            // Every 3 hours, the temperature above the curve; the new day's numbers fade in as it settles.
            temps.forEachIndexed { i, t ->
                if (t != null && i % 3 == 1) {
                    val point = points[i]
                    val faded = nowIndex != null && i < nowIndex
                    drawCircle(Color.White.copy(alpha = if (faded) 0.5f else 1f), 3.dp.toPx(), point)
                    val label = measurer.measure(degrees(t), labelStyle)
                    drawText(label, topLeft = Offset(point.x - label.size.width / 2f, point.y - label.size.height - 3.dp.toPx()),
                        alpha = (if (faded) 0.5f else 1f) * (0.2f + 0.8f * p))
                }
            }
        }

        nowIndex?.let { i ->
            drawLine(Color.White.copy(alpha = 0.7f), Offset(x(i), 0f), Offset(x(i), size.height), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
            val label = measurer.measure("Now", UiTextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            // Left of the line: the next temperature label sits just right of it.
            drawText(label, topLeft = Offset((x(i) - label.size.width - 6.dp.toPx()).coerceAtLeast(0f), 0f))
        }
    }
    Spacer(Modifier.height(6.dp))
    // Every 3 hours: the sky icon and the hour, under the middle of those 3 hours.
    Row(Modifier.fillMaxWidth()) {
        hours.chunked(3).forEachIndexed { g, group ->
            val mid = group.getOrNull(1) ?: group.first()
            val faded = nowIndex != null && (g * 3 + 2) < nowIndex
            Column(Modifier.weight(group.size.toFloat()), horizontalAlignment = Alignment.CenterHorizontally) {
                mid.sky?.let { WeatherIcon(it, mid.isDay, 22.dp) }
                Text(hourLabel(mid.time, is24h), fontSize = 12.sp, color = Color.White.copy(alpha = if (faded) 0.45f else 0.75f), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A day's chart as fractions of its height, so one day's shape can morph into another's. */
private data class Shape(val heights: List<Float>, val rain: List<Float>) {
    fun lerp(other: Shape, t: Float) = Shape(
        heights.zip(other.heights) { a, b -> a + (b - a) * t },
        rain.zip(other.rain) { a, b -> a + (b - a) * t },
    )
}

/** A curve through [points], smoothed with midpoints so it never overshoots between hours. */
private fun smoothPath(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val mx = (a.x + b.x) / 2
        cubicTo(mx, a.y, mx, b.y, b.x, b.y)
    }
}

/**
 * One day in the strip: its name, icon, high and low, a bar showing where the day's range
 * sits in the week's, and the chance of rain when it's worth knowing.
 */
@Composable
private fun DayCard(day: WeatherDay, today: Boolean, selected: Boolean, weekLow: Double, weekHigh: Double, modifier: Modifier) {
    Surface(
        onClick = {},
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = if (selected) 0.16f else 0.07f),
            contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.26f),
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(if (today) "Today" else dayName(day.date), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
            WeatherIcon(day.sky, isDay = true, size = 30.dp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(degrees(day.high), fontSize = 17.sp, color = Color.White)
                Text("  ${degrees(day.low)}", fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f))
            }
            RangeBar(day.low, day.high, weekLow, weekHigh, Modifier.fillMaxWidth().height(4.dp))
            val chance = day.rainChance ?: 0
            Text(
                if (chance >= 20) "$chance%" else " ",
                fontSize = 11.sp, color = RAIN, maxLines = 1,
            )
        }
    }
}

/** Where [low]..[high] sits within the week's [weekLow]..[weekHigh], coloured cool to warm. */
@Composable
private fun RangeBar(low: Double, high: Double, weekLow: Double, weekHigh: Double, modifier: Modifier) {
    Canvas(modifier) {
        val span = (weekHigh - weekLow).coerceAtLeast(1.0)
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.15f), cornerRadius = r)
        val from = ((low - weekLow) / span * size.width).toFloat()
        val to = ((high - weekLow) / span * size.width).toFloat().coerceAtLeast(from + size.height)
        drawRoundRect(
            Brush.horizontalGradient(listOf(COOL, WARM), 0f, size.width),
            topLeft = Offset(from, 0f), size = Size(to - from, size.height), cornerRadius = r,
        )
    }
}

/**
 * The whole screen's sky: a gradient for the weather, fading to the next when the day
 * changes, and a slow ambient layer over it (rain streaks, snowflakes, drifting fog, a glow
 * of sun, stars at night, flashes in a storm). Only drawn while this screen is open.
 */
@Composable
private fun SkyBackground(sky: Sky, isDay: Boolean) {
    val (topTarget, bottomTarget) = skyColors(sky, isDay)
    val topColor by animateColorAsState(topTarget, tween(700), label = "skyTop")
    val bottomColor by animateColorAsState(bottomTarget, tween(700), label = "skyBottom")
    val raw = rememberInfiniteTransition(label = "sky").animateFloat(
        0f, 1f, infiniteRepeatable(tween(SKY_LOOP_MS, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    // Redrawn at most 30 times a second: the whole screen is repainted with the sky, and a
    // low-end TV can't do that at 60 (measured ~25 ms a frame). Slow particles look the same.
    val phase by remember { derivedStateOf { stepped(raw.value, SKY_LOOP_MS) } }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(topColor, bottomColor)))
        val w = size.width
        val h = size.height
        when {
            sky == Sky.CLEAR && !isDay -> repeat(70) { i ->
                val twinkle = 0.35f + 0.65f * ((sin((phase + rand(i, 3)) * 2 * PI) + 1) / 2).toFloat()
                drawCircle(Color.White.copy(alpha = 0.6f * twinkle), (0.8f + rand(i, 4) * 1.4f).dp.toPx(),
                    Offset(rand(i, 1) * w, rand(i, 2) * h * 0.6f))
            }
            (sky == Sky.CLEAR || sky == Sky.PARTLY_CLOUDY) && isDay -> {
                val pulse = 1f + 0.06f * sin(phase * 2 * PI).toFloat()
                val c = Offset(w * 0.86f, h * 0.08f)
                drawCircle(Brush.radialGradient(listOf(SUN.copy(alpha = 0.35f), Color.Transparent), c, w * 0.45f * pulse), w * 0.45f * pulse, c)
            }
            sky == Sky.FOG || sky == Sky.CLOUDY -> repeat(3) { i ->
                val y = h * (0.2f + i * 0.22f)
                val shift = sin((phase + i / 3f) * 2 * PI).toFloat() * w * 0.06f
                drawOval(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = if (sky == Sky.FOG) 0.10f else 0.06f), Color.Transparent),
                        Offset(w * (0.3f + 0.25f * i) + shift, y), w * 0.4f),
                    topLeft = Offset(w * (0.3f + 0.25f * i) + shift - w * 0.4f, y - h * 0.15f), size = Size(w * 0.8f, h * 0.3f),
                )
            }
        }
        if (sky == Sky.RAIN || sky == Sky.STORM) {
            val len = 18.dp.toPx()
            repeat(60) { i ->
                val t = (phase * (2.5f + rand(i, 2)) + rand(i, 1)) % 1f
                val x = rand(i, 0) * (w + len) - t * len * 2
                val y = t * (h + len) - len
                drawLine(RAIN.copy(alpha = 0.12f + 0.12f * rand(i, 3)), Offset(x, y), Offset(x - len * 0.25f, y + len), 1.5.dp.toPx(), StrokeCap.Round)
            }
        }
        if (sky == Sky.SNOW) repeat(55) { i ->
            val t = (phase * (0.6f + rand(i, 2) * 0.5f) + rand(i, 1)) % 1f
            val sway = sin((t * 3 + rand(i, 3)) * 2 * PI).toFloat() * 14.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.25f + 0.3f * rand(i, 4)), (1.5f + rand(i, 4) * 2.5f).dp.toPx(),
                Offset(rand(i, 0) * w + sway, t * h))
        }
        if (sky == Sky.STORM && (phase in 0.40f..0.42f || phase in 0.45f..0.46f)) {
            drawRect(Color.White.copy(alpha = 0.10f))
        }
    }
}

private const val SKY_LOOP_MS = 6000

/** [phase] (0..1 over [loopMs]) rounded down to 30 steps a second, so it changes at most at 30 fps. */
internal fun stepped(phase: Float, loopMs: Int): Float {
    val steps = loopMs * 30 / 1000
    return (phase * steps).toInt().coerceAtMost(steps - 1) / steps.toFloat()
}

/** A stable pseudo-random 0..1 for particle [i]'s property [k]: the same layout every frame. */
private fun rand(i: Int, k: Int): Float {
    var x = i * 374761393 + k * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

/** Top and bottom of the sky gradient. Dark enough everywhere for white text. */
internal fun skyColors(sky: Sky, isDay: Boolean): Pair<Color, Color> {
    val (top, bottom) = when (sky) {
        Sky.CLEAR -> if (isDay) Color(0xFF2C6CB5) to Color(0xFF10294A) else Color(0xFF0D1636) to Color(0xFF05070F)
        Sky.PARTLY_CLOUDY -> Color(0xFF3A6894) to Color(0xFF15263B)
        Sky.CLOUDY -> Color(0xFF4A5666) to Color(0xFF1A2029)
        Sky.FOG -> Color(0xFF5B636D) to Color(0xFF262A30)
        Sky.RAIN -> Color(0xFF2E4860) to Color(0xFF111A24)
        Sky.SNOW -> Color(0xFF5F7390) to Color(0xFF232D3C)
        Sky.STORM -> Color(0xFF2C2842) to Color(0xFF0C0B14)
    }
    if (isDay || sky == Sky.CLEAR) return top to bottom
    // Night: the same sky, darker.
    return lerp(top, Color.Black, 0.45f) to lerp(bottom, Color.Black, 0.45f)
}

private val WARM = Color(0xFFFF9F5A)
private val COOL = Color(0xFF7FC4FF)

/** What the chart's title says about rain on a day, e.g. "Rain most likely around 3 PM · 4.2 mm". */
private fun rainSummary(hours: List<WeatherHour>, unit: String, is24h: Boolean): String {
    val total = hours.sumOf { it.rain }
    val likeliest = hours.filter { (it.rainChance ?: 0) > 0 }.maxByOrNull { it.rainChance ?: 0 }
    return if (total <= 0.0 && (likeliest?.rainChance ?: 0) < 20) {
        "No rain expected"
    } else buildString {
        append("Rain")
        likeliest?.let { append(" most likely around ${hourLabel(it.time, is24h)}") }
        if (total > 0) append(" · ${amount(total, unit)}")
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

/** A day in full, e.g. "Friday 27 November", in English. */
internal fun longDate(date: String): String = runCatching {
    val d = LocalDate.parse(date)
    "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"
}.getOrDefault(date)

/** The hour of a forecast time like 2026-11-27T15:00: "15" or "3 PM", as the TV shows time. */
internal fun hourLabel(time: String, is24h: Boolean): String {
    val hour = time.substringAfter('T').substringBefore(':').toIntOrNull() ?: return ""
    return if (is24h) "%02d".format(Locale.ROOT, hour) else "${(hour + 11) % 12 + 1} ${if (hour < 12) "AM" else "PM"}"
}

/** A time like 2026-11-27T07:48 as the TV shows time: "07:48" or "7:48 AM". */
internal fun clockLabel(time: String, is24h: Boolean): String {
    val clock = time.substringAfter('T')
    val hour = clock.substringBefore(':').toIntOrNull() ?: return clock
    val minute = clock.substringAfter(':', "").take(2).ifEmpty { "00" }
    return if (is24h) "%02d:%s".format(Locale.ROOT, hour, minute) else "${(hour + 11) % 12 + 1}:$minute ${if (hour < 12) "AM" else "PM"}"
}

/** The UV index with the WHO's word for it, e.g. "6 · High". */
internal fun uvLabel(uv: Double): String {
    val n = uv.roundToInt()
    val word = when {
        n <= 2 -> "Low"
        n <= 5 -> "Moderate"
        n <= 7 -> "High"
        n <= 10 -> "Very high"
        else -> "Extreme"
    }
    return "$n · $word"
}

/** Rain with a decimal point, e.g. "0.9 mm", matching Foyer's English. */
private fun amount(rain: Double, unit: String): String =
    if (unit == "in") "%.2f in".format(Locale.ENGLISH, rain) else "%.1f mm".format(Locale.ENGLISH, rain)
