package io.github.pedrograu.foyer.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrograu.foyer.weather.Sky
import io.github.pedrograu.foyer.weather.WeatherNow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The weather by the clock: a small still icon and the temperature, e.g. ☀ 14°. */
@Composable
internal fun WeatherBadge(now: WeatherNow, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(now.sky, now.isDay)
        Spacer(Modifier.width(6.dp))
        Text(now.degrees, fontSize = 16.sp, color = Color.White)
    }
}

internal val SUN = Color(0xFFFFC94A)
private val CLOUD = Color(0xFFE6E9EF)
internal val RAIN = Color(0xFF8CC8FF)

/**
 * The same icon, moving: rain falls, snow drifts, the sun's rays turn, clouds drift, lightning
 * flashes. Only for the weather screen: on the home screen it would distract from the artwork
 * and redraw the screen all the time on weak TVs.
 */
@Composable
internal fun AnimatedWeatherIcon(sky: Sky, isDay: Boolean, size: Dp) {
    val raw = rememberInfiniteTransition(label = "weather").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    // At most 30 fps, like the sky behind it (see SkyBackground).
    val phase by remember { derivedStateOf { stepped(raw.value, 2400) } }
    WeatherIcon(sky, isDay, size, phase, moving = true)
}

/**
 * Drawn in code like Foyer's other icons: no icon font or image files to load. When [moving],
 * [phase] runs from 0 to 1 and loops; every drawing matches at 0 and 1, so the loop has no jump.
 * Still, rain, snow and lightning are drawn in their clearest pose.
 */
@Composable
internal fun WeatherIcon(sky: Sky, isDay: Boolean, size: Dp = 22.dp, phase: Float = 0f, moving: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val drift = sin(phase * 2 * PI).toFloat() * w * 0.03f
        when (sky) {
            Sky.CLEAR -> if (isDay) sun(Offset(w / 2, w / 2), w * 0.22f, phase) else moon(Offset(w / 2, w / 2), w * 0.34f)
            Sky.PARTLY_CLOUDY -> {
                if (isDay) sun(Offset(w * 0.36f, w * 0.34f), w * 0.15f, phase) else moon(Offset(w * 0.38f, w * 0.34f), w * 0.22f)
                cloud(Rect(w * 0.22f + drift, w * 0.38f, w * 0.98f + drift, w * 0.86f))
            }
            Sky.CLOUDY -> {
                // A second, paler cloud behind, drifting the other way.
                cloud(Rect(w * 0.3f - drift, w * 0.06f, w * 0.98f - drift, w * 0.5f), alpha = 0.55f)
                cloud(Rect(w * 0.02f + drift, w * 0.26f, w * 0.9f + drift, w * 0.82f))
            }
            Sky.FOG -> {
                val stroke = w * 0.09f
                listOf(0.3f, 0.5f, 0.7f).forEachIndexed { i, y ->
                    val inset = if (i == 1) 0.08f else 0.16f
                    val shift = if (i == 1) -drift else drift
                    drawLine(CLOUD, Offset(w * inset + shift, w * y), Offset(w * (1 - inset) + shift, w * y), stroke, StrokeCap.Round)
                }
            }
            Sky.RAIN -> {
                // Each drop falls from under the cloud to the bottom, fading as it lands.
                listOf(0.3f, 0.5f, 0.7f).forEachIndexed { i, x ->
                    val t = (phase * 2 + i / 3f) % 1f
                    val y = w * (0.6f + 0.3f * t)
                    val alpha = if (!moving) 1f else (1f - t).coerceIn(0f, 1f) * 0.8f + 0.2f
                    drawLine(RAIN.copy(alpha = alpha), Offset(w * x - w * 0.07f * t, y), Offset(w * x - w * 0.07f * (t + 0.35f), y + w * 0.12f),
                        w * 0.07f, StrokeCap.Round)
                }
                cloud(Rect(w * 0.04f + drift, w * 0.08f, w * 0.96f + drift, w * 0.6f))
            }
            Sky.SNOW -> {
                listOf(0.3f, 0.5f, 0.7f).forEachIndexed { i, x ->
                    val t = (phase + i / 3f) % 1f
                    val sway = sin((t + i) * 2 * PI).toFloat() * w * 0.04f
                    val y = if (!moving) w * (if (i == 1) 0.88f else 0.76f) else w * (0.62f + 0.32f * t)
                    drawCircle(Color.White, w * 0.06f, Offset(w * x + sway, y))
                }
                cloud(Rect(w * 0.04f + drift, w * 0.08f, w * 0.96f + drift, w * 0.6f))
            }
            Sky.STORM -> {
                // Two quick flashes per loop, dim in between (bright when still).
                val flash = when {
                    !moving -> 1f
                    phase < 0.06f || phase in 0.12f..0.17f -> 1f
                    else -> 0.25f
                }
                val bolt = Path().apply {
                    moveTo(w * 0.56f, w * 0.5f)
                    lineTo(w * 0.38f, w * 0.76f)
                    lineTo(w * 0.52f, w * 0.76f)
                    lineTo(w * 0.42f, w)
                    lineTo(w * 0.68f, w * 0.68f)
                    lineTo(w * 0.54f, w * 0.68f)
                    lineTo(w * 0.64f, w * 0.5f)
                    close()
                }
                drawPath(bolt, SUN.copy(alpha = flash))
                cloud(Rect(w * 0.04f + drift, w * 0.06f, w * 0.96f + drift, w * 0.58f))
            }
        }
    }
}

/** The sun: its rays turn by one ray's angle per loop, so the loop is seamless. */
private fun DrawScope.sun(center: Offset, radius: Float, phase: Float) {
    drawCircle(SUN, radius, center)
    val stroke = radius * 0.32f
    repeat(8) { i ->
        val a = (i + phase) * PI / 4
        val from = radius * 1.45f
        val to = radius * 2.05f
        drawLine(
            SUN,
            Offset(center.x + (cos(a) * from).toFloat(), center.y + (sin(a) * from).toFloat()),
            Offset(center.x + (cos(a) * to).toFloat(), center.y + (sin(a) * to).toFloat()),
            stroke, StrokeCap.Round,
        )
    }
}

/** A crescent: a disc with an offset disc taken out, so it works over any background. */
private fun DrawScope.moon(center: Offset, radius: Float) {
    val disc = Path().apply { addOval(Rect(center, radius)) }
    val bite = Path().apply { addOval(Rect(Offset(center.x + radius * 0.55f, center.y - radius * 0.35f), radius * 0.85f)) }
    drawPath(Path.combine(PathOperation.Difference, disc, bite), SUN)
}

/** A cloud filling [r]: two puffs on a rounded base. */
private fun DrawScope.cloud(r: Rect, alpha: Float = 1f) {
    val h = r.height
    val base = Path().apply {
        addRoundRect(RoundRect(Rect(r.left, r.top + h * 0.45f, r.right, r.bottom), h * 0.28f, h * 0.28f))
    }
    val left = Path().apply { addOval(Rect(Offset(r.left + r.width * 0.34f, r.top + h * 0.52f), h * 0.36f)) }
    val right = Path().apply { addOval(Rect(Offset(r.left + r.width * 0.62f, r.top + h * 0.44f), h * 0.44f)) }
    val shape = Path.combine(PathOperation.Union, Path.combine(PathOperation.Union, base, left), right)
    drawPath(shape, CLOUD.copy(alpha = alpha))
    drawPath(shape, Color.Black.copy(alpha = 0.12f * alpha), style = Stroke(h * 0.04f))
}
