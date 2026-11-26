package io.github.pedrograu.foyer.weather

import io.github.pedrograu.foyer.net.Http
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.math.roundToInt

/** What the sky looks like, for the icon by the clock. */
enum class Sky { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, STORM }

/**
 * Where to show the weather for. [fromInternet]: guessed from the TV's internet address,
 * rather than picked in Foyer settings.
 */
data class WeatherPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String?,
    val fromInternet: Boolean,
    /** Region and country, to tell apart places with the same name in a list. */
    val detail: String? = null,
)

/**
 * The weather now, and the forecast read with it. [code] is the WMO weather code;
 * [fetchedAt] is wall-clock milliseconds. With [fahrenheit], rain is in inches, else in mm.
 */
data class WeatherNow(
    val temperature: Double,
    val code: Int,
    val isDay: Boolean,
    val fahrenheit: Boolean,
    val fetchedAt: Long,
    val days: List<WeatherDay> = emptyList(),
    val hours: List<WeatherHour> = emptyList(),
) {
    val sky: Sky get() = WeatherParsing.sky(code)
    val description: String get() = WeatherParsing.description(code)
    val degrees: String get() = degrees(temperature)
    val rainUnit: String get() = if (fahrenheit) "in" else "mm"

    /**
     * The forecast from [localTime] on (e.g. 2026-11-27T15:40, the place's time now): a reading
     * saved a while ago would otherwise start with hours and days already gone. The time is
     * passed in, not read here, so this stays pure and its tests never depend on the date.
     */
    fun upcoming(localTime: String): WeatherNow {
        val hour = localTime.take(13) // 2026-11-27T15
        val date = localTime.take(10) // 2026-11-27
        return copy(hours = hours.filter { it.time.take(13) >= hour }, days = days.filter { it.date >= date })
    }
}

/** One day of the forecast. [date] is the place's local date, e.g. 2026-11-27. */
data class WeatherDay(val date: String, val code: Int, val high: Double, val low: Double, val rain: Double, val rainChance: Int?) {
    val sky: Sky get() = WeatherParsing.sky(code)
}

/** One hour of rain in the forecast. [time] is the place's local time, e.g. 2026-11-27T15:00. */
data class WeatherHour(val time: String, val rainChance: Int?, val rain: Double)

fun degrees(temperature: Double): String = "${temperature.roundToInt()}°"

/** Reading the weather services' JSON, and saving places and readings on the device. Pure. */
object WeatherParsing {

    /** Countries that use Fahrenheit. */
    private val FAHRENHEIT = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW", "FM", "MH")

    fun usesFahrenheit(countryCode: String?): Boolean = countryCode?.uppercase() in FAHRENHEIT

    /** WMO weather codes, as Open-Meteo reports them. */
    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY_CLOUDY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        in 51..67, in 80..82 -> Sky.RAIN
        in 71..77, 85, 86 -> Sky.SNOW
        in 95..99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    /** A few words for a WMO weather code, e.g. "Light rain". */
    fun description(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Heavy showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "Cloudy"
    }

    /** Open-Meteo's `current` weather, with the `daily` and `hourly` forecast when present. */
    fun now(json: String, fahrenheit: Boolean, fetchedAt: Long): WeatherNow {
        val root = JSONObject(json)
        val current = root.getJSONObject("current")
        return WeatherNow(
            temperature = current.getDouble("temperature_2m"),
            code = current.optInt("weather_code", 3),
            isDay = current.optInt("is_day", 1) == 1,
            fahrenheit = fahrenheit,
            fetchedAt = fetchedAt,
            days = root.optJSONObject("daily")?.let(::days).orEmpty(),
            hours = root.optJSONObject("hourly")?.let(::hours).orEmpty(),
        )
    }

    private fun days(daily: JSONObject): List<WeatherDay> {
        val time = daily.optJSONArray("time") ?: return emptyList()
        val code = daily.optJSONArray("weather_code")
        val high = daily.optJSONArray("temperature_2m_max")
        val low = daily.optJSONArray("temperature_2m_min")
        val rain = daily.optJSONArray("precipitation_sum")
        val chance = daily.optJSONArray("precipitation_probability_max")
        return (0 until time.length()).mapNotNull { i ->
            // A day without temperatures (the far end of some forecasts) is left out.
            if (high == null || low == null || high.isNull(i) || low.isNull(i)) return@mapNotNull null
            WeatherDay(
                date = time.getString(i),
                code = code?.takeUnless { it.isNull(i) }?.getInt(i) ?: 3,
                high = high.getDouble(i),
                low = low.getDouble(i),
                rain = rain?.takeUnless { it.isNull(i) }?.getDouble(i) ?: 0.0,
                rainChance = chance?.takeUnless { it.isNull(i) }?.getInt(i),
            )
        }
    }

    private fun hours(hourly: JSONObject): List<WeatherHour> {
        val time = hourly.optJSONArray("time") ?: return emptyList()
        val chance = hourly.optJSONArray("precipitation_probability")
        val rain = hourly.optJSONArray("precipitation")
        return (0 until time.length()).map { i ->
            WeatherHour(
                time = time.getString(i),
                rainChance = chance?.takeUnless { it.isNull(i) }?.getInt(i),
                rain = rain?.takeUnless { it.isNull(i) }?.getDouble(i) ?: 0.0,
            )
        }
    }

    /** Open-Meteo's place search. */
    fun places(json: String): List<WeatherPlace> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { i ->
            val o = results.getJSONObject(i)
            val name = o.getString("name")
            WeatherPlace(
                name = name,
                latitude = o.getDouble("latitude"),
                longitude = o.getDouble("longitude"),
                countryCode = o.optString("country_code").ifEmpty { null },
                fromInternet = false,
                detail = listOf(o.optString("admin1"), o.optString("country"))
                    .filter { it.isNotEmpty() && it != name }.distinct().joinToString(", ").ifEmpty { null },
            )
        }
    }

    /** ipapi.co's guess of where an internet address is; null when it has none. */
    fun guessedPlace(json: String): WeatherPlace? {
        val o = JSONObject(json)
        if (o.optBoolean("error", false) || !o.has("latitude") || o.isNull("latitude")) return null
        return WeatherPlace(
            name = o.optString("city").ifEmpty { o.optString("region") }.ifEmpty { "Your area" },
            latitude = o.getDouble("latitude"),
            longitude = o.getDouble("longitude"),
            countryCode = o.optString("country_code").ifEmpty { null },
            fromInternet = true,
        )
    }

    fun encodePlace(place: WeatherPlace): String = JSONObject()
        .put("name", place.name).put("lat", place.latitude).put("lon", place.longitude)
        .put("country", place.countryCode ?: "").put("internet", place.fromInternet)
        .toString()

    fun decodePlace(json: String): WeatherPlace? = runCatching {
        val o = JSONObject(json)
        WeatherPlace(o.getString("name"), o.getDouble("lat"), o.getDouble("lon"),
            o.optString("country").ifEmpty { null }, o.optBoolean("internet"))
    }.getOrNull()

    fun encodeNow(now: WeatherNow): String = JSONObject()
        .put("t", now.temperature).put("code", now.code).put("day", now.isDay)
        .put("f", now.fahrenheit).put("at", now.fetchedAt)
        .put("days", org.json.JSONArray(now.days.map { d ->
            JSONObject().put("date", d.date).put("code", d.code).put("hi", d.high).put("lo", d.low)
                .put("rain", d.rain).put("chance", d.rainChance ?: JSONObject.NULL)
        }))
        .put("hours", org.json.JSONArray(now.hours.map { h ->
            JSONObject().put("time", h.time).put("chance", h.rainChance ?: JSONObject.NULL).put("rain", h.rain)
        }))
        .toString()

    /** A saved reading; null when unreadable, e.g. saved by an older Foyer. */
    fun decodeNow(json: String): WeatherNow? = runCatching {
        val o = JSONObject(json)
        val days = o.optJSONArray("days")
        val hours = o.optJSONArray("hours")
        WeatherNow(
            temperature = o.getDouble("t"),
            code = o.getInt("code"),
            isDay = o.getBoolean("day"),
            fahrenheit = o.getBoolean("f"),
            fetchedAt = o.getLong("at"),
            days = days?.let { a ->
                (0 until a.length()).map { i ->
                    val d = a.getJSONObject(i)
                    WeatherDay(d.getString("date"), d.getInt("code"), d.getDouble("hi"), d.getDouble("lo"),
                        d.getDouble("rain"), d.takeUnless { it.isNull("chance") }?.getInt("chance"))
                }
            }.orEmpty(),
            hours = hours?.let { a ->
                (0 until a.length()).map { i ->
                    val h = a.getJSONObject(i)
                    WeatherHour(h.getString("time"), h.takeUnless { it.isNull("chance") }?.getInt("chance"), h.getDouble("rain"))
                }
            }.orEmpty(),
        )
    }.getOrNull()
}

/**
 * The weather services. None needs an account or a key, and none gets anything about the
 * user beyond the request itself: Open-Meteo gets the place's coordinates (or the typed city
 * name), and ipapi.co sees the TV's internet address, which is what it locates.
 */
class WeatherApi(private val http: OkHttpClient) {

    suspend fun now(place: WeatherPlace, now: Long): WeatherNow {
        val fahrenheit = WeatherParsing.usesFahrenheit(place.countryCode)
        val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", "%.3f".format(java.util.Locale.ROOT, place.latitude))
            .addQueryParameter("longitude", "%.3f".format(java.util.Locale.ROOT, place.longitude))
            .addQueryParameter("current", "temperature_2m,weather_code,is_day")
            .addQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max")
            .addQueryParameter("hourly", "precipitation_probability,precipitation")
            .addQueryParameter("forecast_days", "7")
            .addQueryParameter("forecast_hours", "24")
            .addQueryParameter("temperature_unit", if (fahrenheit) "fahrenheit" else "celsius")
            .addQueryParameter("precipitation_unit", if (fahrenheit) "inch" else "mm")
            .addQueryParameter("timezone", "auto")
            .build()
        return WeatherParsing.now(get(url.toString()), fahrenheit, now)
    }

    suspend fun search(name: String, language: String): List<WeatherPlace> {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", name)
            .addQueryParameter("count", "6")
            .addQueryParameter("language", language)
            .addQueryParameter("format", "json")
            .build()
        return WeatherParsing.places(get(url.toString()))
    }

    suspend fun guessPlace(): WeatherPlace? = WeatherParsing.guessedPlace(get("https://ipapi.co/json/"))

    // ipapi.co answers 403 to OkHttp's default User-Agent, so the weather requests name the
    // app instead: a generic name, nothing about the user or the TV.
    private suspend fun get(url: String): String =
        Http.fetch(
            http,
            Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", USER_AGENT).get().build(),
        )

    private companion object {
        const val USER_AGENT = "Foyer (Android TV home screen)"
    }
}
