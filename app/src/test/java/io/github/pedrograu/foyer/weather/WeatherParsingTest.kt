package io.github.pedrograu.foyer.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherParsingTest {

    @Test
    fun readsTheCurrentWeather() {
        val json = """{"latitude":40.39,"current_units":{"temperature_2m":"°C"},
            "current":{"time":"2026-11-27T00:00","interval":900,"temperature_2m":4.9,"weather_code":0,"is_day":0}}"""
        val now = WeatherParsing.now(json, fahrenheit = false, fetchedAt = 123)
        assertEquals(WeatherNow(4.9, 0, isDay = false, fahrenheit = false, fetchedAt = 123), now)
        assertEquals(Sky.CLEAR, now.sky)
        assertEquals("Clear", now.description)
        assertEquals("5°", now.degrees)
        assertEquals("-3°", now.copy(temperature = -2.6).degrees)
    }

    @Test
    fun readsTheForecast() {
        val json = """{"current":{"temperature_2m":12.0,"weather_code":61,"is_day":1},
            "daily":{"time":["2026-11-27","2026-11-28","2026-11-29"],"weather_code":[61,2,null],
              "temperature_2m_max":[12.0,14.4,null],"temperature_2m_min":[1.6,2.5,null],
              "precipitation_sum":[3.2,0.0,null],"precipitation_probability_max":[80,null,null]},
            "hourly":{"time":["2026-11-27T15:00","2026-11-27T16:00"],
              "precipitation_probability":[70,null],"precipitation":[1.2,0.0]}}"""
        val now = WeatherParsing.now(json, fahrenheit = false, fetchedAt = 0)
        assertEquals("Light rain", now.description)
        assertEquals(
            listOf(
                WeatherDay("2026-11-27", 61, 12.0, 1.6, 3.2, 80),
                // No chance of rain given: unknown, not 0.
                WeatherDay("2026-11-28", 2, 14.4, 2.5, 0.0, null),
                // The third day has no temperatures, so it's left out.
            ),
            now.days,
        )
        assertEquals(listOf(WeatherHour("2026-11-27T15:00", 70, 1.2), WeatherHour("2026-11-27T16:00", null, 0.0)), now.hours)
    }

    @Test
    fun theForecastStartsToday() {
        val now = WeatherNow(
            10.0, 0, isDay = true, fahrenheit = false, fetchedAt = 0,
            days = listOf(WeatherDay("2026-11-27", 0, 12.0, 3.0, 0.0, 0), WeatherDay("2026-11-28", 0, 13.0, 4.0, 0.0, 0)),
            hours = listOf("2026-11-27T22:00", "2026-11-27T23:00", "2026-11-28T00:00").map { WeatherHour(it, 0, 0.0) },
        )
        // Looked at later the same day: every hour of today stays, the screen fades the ones gone.
        val later = now.fromToday("2026-11-27T23:40:12.345")
        assertEquals(listOf("2026-11-27T22:00", "2026-11-27T23:00", "2026-11-28T00:00"), later.hours.map { it.time })
        assertEquals(listOf("2026-11-27", "2026-11-28"), later.days.map { it.date })
        // After midnight, yesterday and its hours are gone.
        val tomorrow = now.fromToday("2026-11-28T00:05")
        assertEquals(listOf("2026-11-28"), tomorrow.days.map { it.date })
        assertEquals(listOf("2026-11-28T00:00"), tomorrow.hours.map { it.time })
        assertEquals(listOf("2026-11-27T22:00", "2026-11-27T23:00"), now.hoursOn("2026-11-27").map { it.time })
    }

    @Test
    fun readsTheDetails() {
        val json = """{"current":{"temperature_2m":12.0,"apparent_temperature":9.6,"relative_humidity_2m":81,
              "wind_speed_10m":18.4,"weather_code":3,"is_day":0},
            "daily":{"time":["2026-11-27"],"weather_code":[3],"temperature_2m_max":[13.0],"temperature_2m_min":[6.0],
              "precipitation_sum":[0.0],"precipitation_probability_max":[5],"sunrise":["2026-11-27T07:48"],
              "sunset":["2026-11-27T17:14"],"wind_speed_10m_max":[24.1],"uv_index_max":[null]},
            "hourly":{"time":["2026-11-27T00:00","2026-11-27T01:00"],"temperature_2m":[8.1,null],
              "weather_code":[3,61],"is_day":[0,0],"precipitation_probability":[0,40],"precipitation":[0.0,0.2]}}"""
        val now = WeatherParsing.now(json, fahrenheit = false, fetchedAt = 0)
        assertEquals(9.6, now.feelsLike)
        assertEquals(81, now.humidity)
        assertEquals(18.4, now.wind)
        assertEquals("km/h", now.windUnit)
        assertEquals(
            WeatherDay("2026-11-27", 3, 13.0, 6.0, 0.0, 5, sunrise = "2026-11-27T07:48", sunset = "2026-11-27T17:14", windMax = 24.1, uvMax = null),
            now.days.single(),
        )
        assertEquals(
            listOf(
                WeatherHour("2026-11-27T00:00", 0, 0.0, temperature = 8.1, code = 3, isDay = false),
                WeatherHour("2026-11-27T01:00", 40, 0.2, temperature = null, code = 61, isDay = false),
            ),
            now.hours,
        )
        assertEquals(Sky.RAIN, now.hours[1].sky)
    }

    @Test
    fun weatherCodesBecomeSkies() {
        assertEquals(Sky.CLEAR, WeatherParsing.sky(1))
        assertEquals(Sky.PARTLY_CLOUDY, WeatherParsing.sky(2))
        assertEquals(Sky.CLOUDY, WeatherParsing.sky(3))
        assertEquals(Sky.FOG, WeatherParsing.sky(45))
        assertEquals(Sky.RAIN, WeatherParsing.sky(61))
        assertEquals(Sky.RAIN, WeatherParsing.sky(81))
        assertEquals(Sky.SNOW, WeatherParsing.sky(73))
        assertEquals(Sky.STORM, WeatherParsing.sky(95))
    }

    @Test
    fun readsPlaceSearchResults() {
        val json = """{"results":[
            {"name":"Madrid","latitude":40.4165,"longitude":-3.70256,"country_code":"ES","country":"Spain","admin1":"Madrid"},
            {"name":"Madrid","latitude":41.88,"longitude":-93.82,"country_code":"US","country":"United States","admin1":"Iowa"}]}"""
        val places = WeatherParsing.places(json)
        assertEquals(WeatherPlace("Madrid", 40.4165, -3.70256, "ES", fromInternet = false, detail = "Spain"), places[0])
        assertEquals("Iowa, United States", places[1].detail)
        assertEquals(emptyList<WeatherPlace>(), WeatherParsing.places("""{"generationtime_ms":0.1}"""))
    }

    @Test
    fun readsTheGuessFromTheInternetAddress() {
        val json = """{"ip":"8.8.8.8","city":"Mountain View","country_code":"US","latitude":37.42301,"longitude":-122.083352}"""
        assertEquals(WeatherPlace("Mountain View", 37.42301, -122.083352, "US", fromInternet = true), WeatherParsing.guessedPlace(json))
        assertNull(WeatherParsing.guessedPlace("""{"error":true,"reason":"RateLimited"}"""))
        assertNull(WeatherParsing.guessedPlace("""{"ip":"10.0.0.1","reserved":true}"""))
    }

    @Test
    fun fahrenheitWhereItIsUsed() {
        assertTrue(WeatherParsing.usesFahrenheit("US"))
        assertTrue(WeatherParsing.usesFahrenheit("us"))
        assertFalse(WeatherParsing.usesFahrenheit("ES"))
        assertFalse(WeatherParsing.usesFahrenheit(null))
    }

    @Test
    fun placesAndReadingsSurviveSaving() {
        val place = WeatherPlace("Madrid", 40.4165, -3.70256, "ES", fromInternet = false)
        assertEquals(place, WeatherParsing.decodePlace(WeatherParsing.encodePlace(place)))
        val now = WeatherNow(
            12.5, 63, isDay = true, fahrenheit = false, fetchedAt = 99,
            days = listOf(WeatherDay("2026-11-27", 63, 13.0, 4.0, 2.5, 60), WeatherDay("2026-11-28", 0, 15.0, 3.0, 0.0, null)),
            hours = listOf(WeatherHour("2026-11-27T15:00", 60, 0.4), WeatherHour("2026-11-27T16:00", null, 0.0)),
        )
        assertEquals(now, WeatherParsing.decodeNow(WeatherParsing.encodeNow(now)))
        val detailed = now.copy(
            feelsLike = 10.1, humidity = 77, wind = 12.0,
            days = listOf(WeatherDay("2026-11-27", 63, 13.0, 4.0, 2.5, 60, "2026-11-27T07:48", "2026-11-27T17:14", 30.2, 1.4)),
            hours = listOf(WeatherHour("2026-11-27T15:00", 60, 0.4, 12.2, 63, isDay = true), WeatherHour("2026-11-27T22:00", null, 0.0, isDay = false)),
        )
        assertEquals(detailed, WeatherParsing.decodeNow(WeatherParsing.encodeNow(detailed)))
        // A reading saved before the forecast existed isn't trusted: read again instead.
        assertNull(WeatherParsing.decodeNow("""{"t":12.5,"sky":"RAIN","day":true,"f":false,"at":99}"""))
        assertNull(WeatherParsing.decodeNow("not json"))
    }
}
