package com.example.data.network

import com.example.domain.RunnerMath
import com.example.model.CitySuggestion
import com.example.model.WeatherAirQuality
import com.example.model.WeatherAstro
import com.example.model.WeatherCondition
import com.example.model.WeatherConstants
import com.example.model.WeatherCurrent
import com.example.model.WeatherDaySummary
import com.example.model.WeatherForecastDay
import com.example.model.WeatherHour
import com.example.model.WeatherLocation
import com.example.model.WeatherApiResponse
import com.example.model.WeatherAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object WeatherNetworkService {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val POLISH_CHAR_MAP = mapOf(
        'ą' to 'a', 'ć' to 'c', 'ę' to 'e', 'ł' to 'l', 'ń' to 'n',
        'ó' to 'o', 'ś' to 's', 'ź' to 'z', 'ż' to 'z',
        'Ą' to 'A', 'Ć' to 'C', 'Ę' to 'E', 'Ł' to 'L', 'Ń' to 'N',
        'Ó' to 'O', 'Ś' to 'S', 'Ź' to 'Z', 'Ż' to 'Z'
    )

    private val POLISH_CITY_EXONYMS = mapOf(
        "mediolan" to "Milan", "rzym" to "Rome", "wenecja" to "Venice",
        "florencja" to "Florence", "neapol" to "Naples", "turyn" to "Turin",
        "genua" to "Genoa", "bolonia" to "Bologna", "padwa" to "Padua",
        "werona" to "Verona", "piza" to "Pisa", "syrakuzy" to "Syracuse",
        "katania" to "Catania", "londyn" to "London", "edynburg" to "Edinburgh",
        "oksford" to "Oxford", "paryz" to "Paris", "marsylia" to "Marseille",
        "nicea" to "Nice", "tuluza" to "Toulouse", "strasburg" to "Strasbourg",
        "bruksela" to "Brussels", "antwerpia" to "Antwerp", "brugia" to "Bruges",
        "gandawa" to "Ghent", "haga" to "The Hague", "luksemburg" to "Luxembourg",
        "wieden" to "Vienna", "monachium" to "Munich", "kolonia" to "Cologne",
        "drezno" to "Dresden", "lipsk" to "Leipzig", "norymberga" to "Nuremberg",
        "moguncja" to "Mainz", "akwizgran" to "Aachen", "ratyzbona" to "Regensburg",
        "trewir" to "Trier", "brema" to "Bremen", "hanower" to "Hanover",
        "brunszwik" to "Braunschweig", "kilonia" to "Kiel", "lubeka" to "Lubeck",
        "frankfurt" to "Frankfurt am Main", "frankfurt nad menem" to "Frankfurt am Main",
        "zurych" to "Zurich", "genewa" to "Geneva", "bazylea" to "Basel",
        "berno" to "Bern", "lozanna" to "Lausanne", "lucerna" to "Lucerne",
        "madryt" to "Madrid", "sewilla" to "Seville", "walencja" to "Valencia",
        "kordoba" to "Cordoba", "saragossa" to "Zaragoza", "lizbona" to "Lisbon",
        "praga" to "Prague", "ostrawa" to "Ostrava", "bratyslawa" to "Bratislava",
        "koszyce" to "Kosice", "budapeszt" to "Budapest", "bukareszt" to "Bucharest",
        "kluz-napoka" to "Cluj-Napoca", "ateny" to "Athens", "saloniki" to "Thessaloniki",
        "belgrad" to "Belgrade", "zagrzeb" to "Zagreb", "lublana" to "Ljubljana",
        "sarajewo" to "Sarajevo", "kiszyniow" to "Chisinau", "kijow" to "Kyiv",
        "lwow" to "Lviv", "odessa" to "Odesa", "charkow" to "Kharkiv",
        "dniepr" to "Dnipro", "wilno" to "Vilnius", "kowno" to "Kaunas",
        "klajpeda" to "Klaipeda", "ryga" to "Riga", "tallin" to "Tallinn",
        "minsk" to "Minsk", "brzesc" to "Brest", "moskwa" to "Moscow",
        "petersburg" to "Saint Petersburg", "sankt petersburg" to "Saint Petersburg",
        "kopenhaga" to "Copenhagen", "sztokholm" to "Stockholm", "rejkiawik" to "Reykjavik",
        "stambul" to "Istanbul", "jerozolima" to "Jerusalem", "tel awiw" to "Tel Aviv",
        "dubaj" to "Dubai", "kair" to "Cairo", "aleksandria" to "Alexandria",
        "marakesz" to "Marrakesh", "algier" to "Algiers", "tokio" to "Tokyo",
        "kioto" to "Kyoto", "pekin" to "Beijing", "szanghaj" to "Shanghai",
        "seul" to "Seoul", "singapur" to "Singapore", "dzakarta" to "Jakarta",
        "mumbaj" to "Mumbai", "nowe delhi" to "New Delhi", "nowy jork" to "New York",
        "waszyngton" to "Washington", "filadelfia" to "Philadelphia",
        "meksyk" to "Mexico City", "hawana" to "Havana"
    )

    private val POLISH_COUNTRY_EXONYMS = mapOf(
        "polska" to "Poland", "wlochy" to "Italy", "niemcy" to "Germany",
        "francja" to "France", "hiszpania" to "Spain", "portugalia" to "Portugal",
        "wielka brytania" to "United Kingdom", "anglia" to "United Kingdom",
        "szkocja" to "United Kingdom", "irlandia" to "Ireland", "austria" to "Austria",
        "szwajcaria" to "Switzerland", "czechy" to "Czech Republic", "slowacja" to "Slovakia",
        "wegry" to "Hungary", "grecja" to "Greece", "holandia" to "Netherlands",
        "niderlandy" to "Netherlands", "belgia" to "Belgium", "dania" to "Denmark",
        "szwecja" to "Sweden", "norwegia" to "Norway", "finlandia" to "Finland",
        "ukraina" to "Ukraine", "litwa" to "Lithuania", "lotwa" to "Latvia",
        "estonia" to "Estonia", "rumunia" to "Romania", "bulgaria" to "Bulgaria",
        "chorwacja" to "Croatia", "serbia" to "Serbia", "slowenia" to "Slovenia",
        "turcja" to "Turkey", "japonia" to "Japan", "chiny" to "China",
        "stany zjednoczone" to "USA", "usa" to "USA", "kanada" to "Canada",
        "egipt" to "Egypt", "maroko" to "Morocco"
    )

    fun stripPolishAndAccents(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(POLISH_CHAR_MAP[ch] ?: ch)
        }
        val normalized = Normalizer.normalize(sb.toString(), Normalizer.Form.NFD)
        return normalized.replace(Regex("[\\u0300-\\u036f]"), "").trim()
    }

    private fun normalizeLookupKey(text: String): String {
        return stripPolishAndAccents(text)
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun toTitleCasePolish(text: String): String {
        return text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { w ->
            w.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale("pl", "PL")) else c.toString() }
        }
    }

    fun isLatLonQuery(query: String): Boolean {
        return Regex("^-?\\d+(?:\\.\\d+)?\\s*,\\s*-?\\d+(?:\\.\\d+)?$").matches(query.trim())
    }

    private data class HttpFetchResult(
        val code: Int,
        val body: String?,
        val errorMessage: String?
    )

    fun normalizeApiKey(raw: String): String {
        val noInvisible = raw.replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0]"), "")
            .trim()
            .replace(Regex("^(?:api[_\\s-]*key|klucz(?:\\s+api)?)\\s*[:=]\\s*", RegexOption.IGNORE_CASE), "")
        val urlKeyMatch = Regex("(?:^|[?&])(?:key|apikey|api_key)=([^&\\s]+)", RegexOption.IGNORE_CASE).find(noInvisible)
        if (urlKeyMatch != null) {
            return runCatching { java.net.URLDecoder.decode(urlKeyMatch.groupValues[1], "UTF-8") }
                .getOrElse { urlKeyMatch.groupValues[1] }
                .trim('"', '\'', '`', '<', '>', ' ')
                .replace(Regex("[\\r\\n\\s]+"), "")
        }
        return noInvisible
            .trim('"', '\'', '`', '<', '>', ' ')
            .replace(Regex("[\\r\\n\\s]+"), "")
    }

    private fun getStringDetailedSync(
        url: String,
        userAgent: String? = null,
        client: OkHttpClient = httpClient
    ): HttpFetchResult {
        val builder = Request.Builder().url(url)
        if (userAgent != null) {
            builder.header("User-Agent", userAgent)
        }
        return try {
            client.newCall(builder.build()).execute().use { res ->
                val text = res.body?.string()
                if (res.isSuccessful) {
                    HttpFetchResult(res.code, text, null)
                } else {
                    HttpFetchResult(res.code, null, text?.trim()?.take(320))
                }
            }
        } catch (e: Exception) {
            HttpFetchResult(-1, null, e.message ?: e::class.java.simpleName)
        }
    }

    private fun getStringSync(url: String, userAgent: String? = null): String? {
        return getStringDetailedSync(url, userAgent).body
    }

    private fun queryOpenMeteoGeoSync(name: String): List<CitySuggestion> {
        val clean = name.trim()
        if (clean.length < 2) return emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val body = getStringSync("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=7&language=pl&format=json")
            ?: return emptyList()
        return try {
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optLong("id", i.toLong())
                    val cityName = item.optString("name", "")
                    if (cityName.isBlank()) continue
                    add(
                        CitySuggestion(
                            id = "om_$id",
                            name = cityName,
                            admin1 = item.optString("admin1").takeIf { it.isNotBlank() },
                            country = item.optString("country").takeIf { it.isNotBlank() },
                            lat = item.optDouble("latitude"),
                            lon = item.optDouble("longitude"),
                            population = if (item.has("population") && !item.isNull("population")) item.optLong("population") else null,
                            admin2 = item.optString("admin2").takeIf { it.isNotBlank() },
                            timezone = item.optString("timezone").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun deduplicateSuggestions(
        items: List<CitySuggestion>,
        countryHintNorm: String,
        cityQueryNorm: String
    ): List<CitySuggestion> {
        val unique = mutableListOf<CitySuggestion>()
        for (item in items) {
            val dup = unique.any { abs(it.lat - item.lat) < 0.08 && abs(it.lon - item.lon) < 0.08 }
            if (!dup) unique.add(item)
        }
        return unique.sortedByDescending { s ->
            var pts = 0.0
            val sNameNorm = normalizeLookupKey(s.name)
            val sCountryNorm = normalizeLookupKey(s.country.orEmpty())
            if (sNameNorm == cityQueryNorm) pts += 500.0
            else if (sNameNorm.startsWith(cityQueryNorm)) pts += 200.0
            if (countryHintNorm.isNotBlank() && sCountryNorm.contains(countryHintNorm)) pts += 400.0
            if (countryHintNorm.isBlank() && (sCountryNorm == "polska" || sCountryNorm == "poland")) pts += 60.0
            if (s.population != null && s.population > 0) {
                pts += min(250.0, log10(max(10.0, s.population.toDouble())) * 35.0)
            }
            pts
        }
    }

    suspend fun searchCitySuggestions(rawQuery: String): List<CitySuggestion> = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2 || isLatLonQuery(trimmed) || trimmed == "auto:ip") {
            return@withContext emptyList()
        }
        val parts = trimmed.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val cityPart = parts.firstOrNull() ?: trimmed
        val countryPart = parts.drop(1).joinToString(", ")
        val cityNorm = normalizeLookupKey(cityPart)
        val countryHintNorm = if (countryPart.isNotBlank()) {
            normalizeLookupKey(POLISH_COUNTRY_EXONYMS[normalizeLookupKey(countryPart)] ?: countryPart)
        } else ""

        val exonym = POLISH_CITY_EXONYMS[cityNorm]
        val asciiCity = stripPolishAndAccents(cityPart)

        var results = queryOpenMeteoGeoSync(cityPart)
        if (results.isEmpty() && exonym != null && !exonym.equals(cityPart, ignoreCase = true)) {
            results = queryOpenMeteoGeoSync(exonym)
            if (results.isNotEmpty()) {
                val label = toTitleCasePolish(cityPart)
                results = results.mapIndexed { idx, r -> if (idx == 0) r.copy(name = label) else r }
            }
        }
        if (results.isEmpty() && asciiCity != cityPart) {
            results = queryOpenMeteoGeoSync(asciiCity)
        }
        deduplicateSuggestions(results, countryHintNorm, cityNorm).take(6)
    }

    private data class ResolvedCoords(
        val lat: Double,
        val lon: Double,
        val name: String,
        val region: String,
        val country: String,
        val county: String = "",
        val terytPowiat: String = "",
        val tzId: String = ""
    )

    private val VALID_TZ_IDS: Set<String> by lazy { TimeZone.getAvailableIDs().toHashSet() }

    private fun isValidTimeZoneId(tzId: String): Boolean {
        val clean = tzId.trim()
        if (clean.isEmpty()) return false
        if (clean in VALID_TZ_IDS) return true
        return clean.matches(Regex("^GMT[+-]\\d{1,2}(:\\d{2})?$"))
    }

    private fun approxTzIdFromLongitude(lon: Double): String {
        val offsetHours = (lon / 15.0).roundToInt().coerceIn(-12, 14)
        return when {
            offsetHours == 0 -> "UTC"
            offsetHours > 0 -> String.format(Locale.US, "GMT+%02d:00", offsetHours)
            else -> String.format(Locale.US, "GMT-%02d:00", -offsetHours)
        }
    }

    private fun resolveEffectiveTzId(coords: ResolvedCoords): String {
        val candidate = coords.tzId.trim()
        return if (isValidTimeZoneId(candidate)) candidate else approxTzIdFromLongitude(coords.lon)
    }

    private data class PowiatTerytCacheEntry(
        val county: String,
        val terytPowiat: String
    )

    private val polishPowiatCache = ConcurrentHashMap<String, PowiatTerytCacheEntry>()

    private fun extractTerytPowiatFromNominatim(json: JSONObject): String {
        val extra = json.optJSONObject("extratags") ?: return ""
        val rawTerc = extra.optString("teryt:terc", "").trim()
        val digits = rawTerc.filter { it.isDigit() }
        return if (digits.length >= 4) digits.take(4) else ""
    }

    private fun isInsidePolandBounds(lat: Double, lon: Double): Boolean {
        return lat in 48.85..55.0 && lon in 14.0..24.3
    }

    private fun resolvePolishPowiatByCoordsSync(lat: Double, lon: Double, hintCounty: String = ""): PowiatTerytCacheEntry {
        if (!isInsidePolandBounds(lat, lon)) return PowiatTerytCacheEntry(hintCounty, "")
        val cacheKey = String.format(Locale.US, "%.3f,%.3f", lat, lon)
        polishPowiatCache[cacheKey]?.let { cached ->
            if (cached.terytPowiat.isNotBlank() || cached.county.isNotBlank()) {
                return if (cached.county.isBlank() && hintCounty.isNotBlank()) cached.copy(county = hintCounty) else cached
            }
        }

        var resolvedCounty = hintCounty.trim()
        var resolvedTeryt = ""
        for (zoomLevel in listOf(8, 10, 9)) {
            val url = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=json&lat=%.5f&lon=%.5f&accept-language=pl&zoom=%d&extratags=1",
                lat,
                lon,
                zoomLevel
            )
            val body = getStringSync(url, userAgent = "MeteoRun-Android/2.0") ?: continue
            val json = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val addr = json.optJSONObject("address")
            if (resolvedCounty.isBlank() && addr != null) {
                resolvedCounty = addr.optString("county").ifBlank {
                    addr.optString("city").ifBlank { addr.optString("municipality") }
                }.trim()
            }
            if (resolvedCounty.isBlank()) {
                val objName = json.optString("name", "").trim()
                if (objName.contains("powiat", ignoreCase = true) || zoomLevel == 8) {
                    resolvedCounty = objName
                }
            }
            val teryt = extractTerytPowiatFromNominatim(json)
            if (teryt.length == 4) {
                resolvedTeryt = teryt
                break
            }
        }
        val entry = PowiatTerytCacheEntry(resolvedCounty, resolvedTeryt)
        if (entry.county.isNotBlank() || entry.terytPowiat.isNotBlank()) {
            polishPowiatCache[cacheKey] = entry
        }
        return entry
    }

    private fun reverseGeocodeNominatimSync(lat: Double, lon: Double): ResolvedCoords? {
        val url = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?format=json&lat=%.5f&lon=%.5f&accept-language=pl&zoom=12&extratags=1",
            lat,
            lon
        )
        val body = getStringSync(url, userAgent = "MeteoRun-Android/2.0") ?: return null
        return try {
            val json = JSONObject(body)
            val addr = json.optJSONObject("address") ?: return null
            val city = addr.optString("city").ifBlank {
                addr.optString("town").ifBlank {
                    addr.optString("village").ifBlank {
                        addr.optString("municipality").ifBlank {
                            addr.optString("county")
                        }
                    }
                }
            }
            val state = addr.optString("state").replace("województwo ", "", ignoreCase = true).trim()
            val country = addr.optString("country")
            var county = addr.optString("county").ifBlank { addr.optString("city") }.trim()
            var terytPowiat = extractTerytPowiatFromNominatim(json)
            if (isInsidePolandBounds(lat, lon) && terytPowiat.isBlank()) {
                val pInfo = resolvePolishPowiatByCoordsSync(lat, lon, county)
                if (county.isBlank()) county = pInfo.county
                terytPowiat = pInfo.terytPowiat
            } else if (isInsidePolandBounds(lat, lon) && (county.isNotBlank() || terytPowiat.isNotBlank())) {
                polishPowiatCache[String.format(Locale.US, "%.3f,%.3f", lat, lon)] =
                    PowiatTerytCacheEntry(county, terytPowiat)
            }
            if (city.isBlank()) return null
            ResolvedCoords(lat, lon, city, state, country, county = county, terytPowiat = terytPowiat)
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveIpLocationSync(): ResolvedCoords? {
        val body = getStringSync("https://ipapi.co/json/", userAgent = "MeteoRun-Android/2.0") ?: return null
        return try {
            val json = JSONObject(body)
            val lat = json.optDouble("latitude", Double.NaN)
            val lon = json.optDouble("longitude", Double.NaN)
            val city = json.optString("city")
            if (lat.isNaN() || lon.isNaN() || city.isBlank()) return null
            ResolvedCoords(
                lat = lat,
                lon = lon,
                name = city,
                region = json.optString("region"),
                country = json.optString("country_name"),
                tzId = json.optString("timezone", "").trim()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateMoonPhaseName(cal: Calendar): String {
        // Conway/astronomical synodic month from reference new moon 2000-01-06 18:14 UTC
        // Evaluate at local midday so daily phase reflects the middle of the calendar date.
        val noonCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val refMillis = 947182440000L
        val synodicDays = 29.53058867
        val diffDays = (noonCal.timeInMillis - refMillis) / 86400000.0
        val phase = ((diffDays / synodicDays) % 1.0 + 1.0) % 1.0
        val idx = ((phase * 8.0) + 0.5).toInt() % 8
        return when (idx) {
            0 -> "New Moon"
            1 -> "Waxing Crescent"
            2 -> "First Quarter"
            3 -> "Waxing Gibbous"
            4 -> "Full Moon"
            5 -> "Waning Gibbous"
            6 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    private fun computeUsEpaIndexFromPm(pm25: Double?, pm10: Double?): Int {
        val p25 = pm25 ?: 0.0
        val p10 = pm10 ?: 0.0
        val idx25 = when {
            p25 <= 12.0 -> 1
            p25 <= 35.4 -> 2
            p25 <= 55.4 -> 3
            p25 <= 150.4 -> 4
            p25 <= 250.4 -> 5
            else -> 6
        }
        val idx10 = when {
            p10 <= 54.0 -> 1
            p10 <= 154.0 -> 2
            p10 <= 254.0 -> 3
            p10 <= 354.0 -> 4
            p10 <= 424.0 -> 5
            else -> 6
        }
        return max(idx25, idx10)
    }

    private fun aqiValueToBucket(usAqi: Double?): Int {
        if (usAqi == null) return 1
        return when {
            usAqi <= 50.0 -> 1
            usAqi <= 100.0 -> 2
            usAqi <= 150.0 -> 3
            usAqi <= 200.0 -> 4
            usAqi <= 300.0 -> 5
            else -> 6
        }
    }

    private fun fetchAirQualitySync(lat: Double, lon: Double): WeatherAirQuality? {
        val url = String.format(
            Locale.US,
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=pm2_5,pm10,us_aqi",
            lat,
            lon
        )
        val body = getStringSync(url) ?: return null
        return try {
            val cur = JSONObject(body).optJSONObject("current") ?: return null
            val pm25 = if (cur.has("pm2_5") && !cur.isNull("pm2_5")) cur.optDouble("pm2_5") else null
            val pm10 = if (cur.has("pm10") && !cur.isNull("pm10")) cur.optDouble("pm10") else null
            val usAqi = if (cur.has("us_aqi") && !cur.isNull("us_aqi")) cur.optDouble("us_aqi") else null
            val epaBucket = if (usAqi != null) max(aqiValueToBucket(usAqi), computeUsEpaIndexFromPm(pm25, pm10))
            else computeUsEpaIndexFromPm(pm25, pm10)
            WeatherAirQuality(
                pm25 = pm25?.let { (it * 10.0).roundToInt() / 10.0 },
                pm10 = pm10?.let { (it * 10.0).roundToInt() / 10.0 },
                usEpaIndex = epaBucket
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun formatSunClock(isoTime: String?): String {
        if (isoTime.isNullOrBlank()) return "06:30"
        val tIdx = isoTime.indexOf('T')
        return if (tIdx >= 0 && isoTime.length >= tIdx + 6) {
            isoTime.substring(tIdx + 1, tIdx + 6)
        } else {
            isoTime.takeLast(5)
        }
    }

    private fun optDoubleOr(arr: JSONArray?, idx: Int, fallback: Double = 0.0): Double {
        if (arr == null || idx !in 0 until arr.length() || arr.isNull(idx)) return fallback
        val v = arr.optDouble(idx, fallback)
        return if (v.isNaN()) fallback else v
    }

    private fun optIntOr(arr: JSONArray?, idx: Int, fallback: Int = 0): Int {
        if (arr == null || idx !in 0 until arr.length() || arr.isNull(idx)) return fallback
        return arr.optInt(idx, fallback)
    }

    private fun buildCondition(wmo: Int, isDay: Boolean): WeatherCondition {
        val waCode = WeatherConstants.mapWmoToWeatherApiCode(wmo)
        val trans = WeatherConstants.WEATHER_CODE_TRANSLATIONS[waCode]
        val text = if (isDay) trans?.day ?: "Słonecznie" else trans?.night ?: "Bezchmurnie"
        val pngCode = WeatherConstants.WEATHER_PNG_CODE_MAP[waCode] ?: "113"
        val folder = if (isDay) "day" else "night"
        return WeatherCondition(
            code = waCode,
            text = text,
            icon = "//cdn.weatherapi.com/weather/64x64/$folder/$pngCode.png"
        )
    }

    private fun fetchOpenMeteoForecastSync(coords: ResolvedCoords): WeatherApiResponse {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,visibility,is_day" +
                "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation,precipitation_probability,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max" +
                "&forecast_days=11&timezone=auto",
            coords.lat,
            coords.lon
        )

        val body = getStringSync(url)
            ?: throw IllegalStateException("Brak odpowiedzi serwera prognozy pogody.")
        val root = JSONObject(body)
        if (root.optBoolean("error", false)) {
            throw IllegalStateException(root.optString("reason", "Nie udało się pobrać prognozy."))
        }

        val tzId = root.optString("timezone", "").trim().let {
            if (isValidTimeZoneId(it)) it else resolveEffectiveTzId(coords)
        }
        val cur = root.optJSONObject("current")
            ?: throw IllegalStateException("Brak aktualnych danych pogodowych.")

        val curIsDayInt = cur.optInt("is_day", 1)
        val curIsDay = curIsDayInt == 1
        val curWmo = cur.optInt("weather_code", 0)
        val curLocalTime = cur.optString("time", "").replace('T', ' ')
        val visMeters = if (cur.has("visibility") && !cur.isNull("visibility")) cur.optDouble("visibility", 10000.0) else 10000.0

        val airQuality = fetchAirQualitySync(coords.lat, coords.lon)

        val current = WeatherCurrent(
            tempC = cur.optDouble("temperature_2m", 0.0),
            feelslikeC = cur.optDouble("apparent_temperature", cur.optDouble("temperature_2m", 0.0)),
            windKph = cur.optDouble("wind_speed_10m", 0.0),
            windDegree = if (cur.has("wind_direction_10m")) cur.optInt("wind_direction_10m") else null,
            gustKph = if (cur.has("wind_gusts_10m")) cur.optDouble("wind_gusts_10m") else null,
            pressureMb = cur.optDouble("pressure_msl", 1013.0),
            precipMm = cur.optDouble("precipitation", 0.0),
            humidity = cur.optInt("relative_humidity_2m", 50),
            cloud = if (cur.has("cloud_cover")) cur.optInt("cloud_cover") else null,
            visKm = (visMeters / 1000.0).let { (it * 10.0).roundToInt() / 10.0 },
            dewpointC = if (cur.has("dew_point_2m")) cur.optDouble("dew_point_2m") else null,
            uv = cur.optDouble("uv_index", 0.0),
            isDay = curIsDayInt,
            condition = buildCondition(curWmo, curIsDay),
            airQuality = airQuality
        )

        val hourlyObj = root.optJSONObject("hourly")
        val hTimes = hourlyObj?.optJSONArray("time")
        val hTemp = hourlyObj?.optJSONArray("temperature_2m")
        val hFeels = hourlyObj?.optJSONArray("apparent_temperature")
        val hHum = hourlyObj?.optJSONArray("relative_humidity_2m")
        val hDew = hourlyObj?.optJSONArray("dew_point_2m")
        val hPrecip = hourlyObj?.optJSONArray("precipitation")
        val hProb = hourlyObj?.optJSONArray("precipitation_probability")
        val hWmo = hourlyObj?.optJSONArray("weather_code")
        val hPress = hourlyObj?.optJSONArray("pressure_msl")
        val hWind = hourlyObj?.optJSONArray("wind_speed_10m")
        val hDir = hourlyObj?.optJSONArray("wind_direction_10m")
        val hGust = hourlyObj?.optJSONArray("wind_gusts_10m")
        val hIsDay = hourlyObj?.optJSONArray("is_day")

        val hoursByDate = mutableMapOf<String, MutableList<WeatherHour>>()
        if (hTimes != null) {
            for (i in 0 until hTimes.length()) {
                val iso = hTimes.optString(i, "")
                if (iso.length < 16) continue
                val dateKey = iso.substring(0, 10)
                val formattedTime = iso.replace('T', ' ')
                val isDayH = optIntOr(hIsDay, i, 1)
                val wmoH = optIntOr(hWmo, i, 3)
                val wh = WeatherHour(
                    time = formattedTime,
                    tempC = optDoubleOr(hTemp, i, 0.0),
                    feelslikeC = optDoubleOr(hFeels, i, optDoubleOr(hTemp, i, 0.0)),
                    windKph = optDoubleOr(hWind, i, 0.0),
                    windDegree = optIntOr(hDir, i, 0),
                    gustKph = optDoubleOr(hGust, i, 0.0),
                    pressureMb = optDoubleOr(hPress, i, 1013.0),
                    precipMm = optDoubleOr(hPrecip, i, 0.0),
                    chanceOfRain = optIntOr(hProb, i, 0),
                    humidity = optIntOr(hHum, i, 50),
                    dewpointC = optDoubleOr(hDew, i, 8.0),
                    isDay = isDayH,
                    condition = buildCondition(wmoH, isDayH == 1)
                )
                hoursByDate.getOrPut(dateKey) { mutableListOf() }.add(wh)
            }
        }

        val dailyObj = root.optJSONObject("daily")
        val dTimes = dailyObj?.optJSONArray("time")
        val dWmo = dailyObj?.optJSONArray("weather_code")
        val dMaxT = dailyObj?.optJSONArray("temperature_2m_max")
        val dMinT = dailyObj?.optJSONArray("temperature_2m_min")
        val dSunrise = dailyObj?.optJSONArray("sunrise")
        val dSunset = dailyObj?.optJSONArray("sunset")
        val dPrecip = dailyObj?.optJSONArray("precipitation_sum")
        val dProb = dailyObj?.optJSONArray("precipitation_probability_max")
        val dWind = dailyObj?.optJSONArray("wind_speed_10m_max")

        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(tzId)
        }
        val forecastDays = buildList {
            if (dTimes != null) {
                for (i in 0 until dTimes.length()) {
                    val dateStr = dTimes.optString(i, "")
                    if (dateStr.isBlank()) continue
                    val cal = Calendar.getInstance(TimeZone.getTimeZone(tzId)).apply {
                        val parsed = runCatching { dateFmt.parse(dateStr) }.getOrNull()
                        if (parsed != null) time = parsed
                    }
                    val moonPhase = calculateMoonPhaseName(cal)
                    val wmoD = optIntOr(dWmo, i, 3)
                    add(
                        WeatherForecastDay(
                            date = dateStr,
                            day = WeatherDaySummary(
                                maxtempC = optDoubleOr(dMaxT, i, 0.0),
                                mintempC = optDoubleOr(dMinT, i, 0.0),
                                maxwindKph = optDoubleOr(dWind, i, 0.0),
                                totalprecipMm = optDoubleOr(dPrecip, i, 0.0),
                                dailyChanceOfRain = optIntOr(dProb, i, 0),
                                condition = buildCondition(wmoD, true)
                            ),
                            astro = WeatherAstro(
                                sunrise = formatSunClock(dSunrise?.optString(i)),
                                sunset = formatSunClock(dSunset?.optString(i)),
                                moonPhase = moonPhase
                            ),
                            hour = hoursByDate[dateStr].orEmpty()
                        )
                    )
                }
            }
        }

        val location = WeatherLocation(
            name = coords.name,
            region = coords.region,
            country = coords.country,
            lat = coords.lat,
            lon = coords.lon,
            tzId = tzId,
            localtime = curLocalTime,
            county = coords.county,
            terytPowiat = coords.terytPowiat
        )

        return WeatherApiResponse(
            location = location,
            current = current,
            forecastDays = forecastDays,
            alerts = emptyList(),
            sourceLabel = "Open-Meteo (ECMWF/ICON)"
        )
    }

    private fun parseUtcIsoToLocalStrings(iso: String, tzId: String = "Europe/Warsaw"): Pair<String, String>? {
        val clean = iso.trim()
        if (clean.length < 16) return null
        val tz = TimeZone.getTimeZone(tzId)
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm"
        )
        for (pattern in patterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                if (pattern.endsWith("'Z'") || !pattern.contains("XXX")) {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
            }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) {
                val outDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(parsed)
                val outTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.format(parsed)
                return outDate to outTime
            }
        }
        val datePart = clean.substring(0, 10)
        val timePart = clean.substring(0, 16).replace('T', ' ')
        return datePart to timePart
    }

    private fun normalize24hClock(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank() || raw.trim().equals("null", ignoreCase = true)) return fallback
        val m = Regex("(\\d{1,2}):(\\d{2})\\s*(AM|PM)?", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return fallback
        var h = m.groupValues[1].toIntOrNull() ?: return fallback
        val min = m.groupValues[2]
        val amPm = m.groupValues[3]
        if (amPm.isNotBlank()) {
            val up = amPm.uppercase(Locale.US)
            if (up == "PM" && h < 12) h += 12
            if (up == "AM" && h == 12) h = 0
        }
        return String.format(Locale.US, "%02d:%s", h, min)
    }

    private fun buildConditionFromPngCode(pngCode: String, isDay: Boolean, fallbackText: String = ""): WeatherCondition {
        val waCode = WeatherConstants.WEATHER_PNG_CODE_MAP.entries
            .firstOrNull { it.value == pngCode }?.key ?: 1003
        val trans = WeatherConstants.WEATHER_CODE_TRANSLATIONS[waCode]
        val text = if (isDay) trans?.day else trans?.night
        val resolvedText = text ?: fallbackText.ifBlank { if (isDay) "Słonecznie" else "Bezchmurnie" }
        val folder = if (isDay) "day" else "night"
        return WeatherCondition(
            code = waCode,
            text = resolvedText,
            icon = "//cdn.weatherapi.com/weather/64x64/$folder/$pngCode.png"
        )
    }

    private fun mapCommonIconToWmo(iconRaw: String): Int {
        val ic = iconRaw.lowercase(Locale.ROOT)
        return when {
            "thunder" in ic || "ts" in ic -> 95
            "hail" in ic || "sleet" in ic -> 77
            "heavy-snow" in ic || "heavysnow" in ic -> 75
            "snow" in ic -> 73
            "heavy-rain" in ic || "heavyrain" in ic -> 65
            "rain" in ic || "shower" in ic -> 63
            "drizzle" in ic -> 51
            "fog" in ic -> 45
            "partly-cloudy" in ic || "partlycloudy" in ic || "pcloudy" in ic || "fair" in ic || "wind" in ic -> 2
            "mcloudy" in ic -> 3
            "cloudy" in ic || "overcast" in ic -> 3
            "clear" in ic -> 0
            else -> 2
        }
    }

    private fun moonPhaseFloatToName(phase: Double): String {
        val p = ((phase % 1.0) + 1.0) % 1.0
        val idx = ((p * 8.0) + 0.5).toInt() % 8
        return when (idx) {
            0 -> "New Moon"
            1 -> "Waxing Crescent"
            2 -> "First Quarter"
            3 -> "Waxing Gibbous"
            4 -> "Full Moon"
            5 -> "Waning Gibbous"
            6 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    fun reconcileDayNightWithAstro(
        response: WeatherApiResponse,
        nowMs: Long = System.currentTimeMillis()
    ): WeatherApiResponse {
        val tzId = response.location.tzId.ifBlank { "Europe/Warsaw" }
        val lat = response.location.lat
        val lon = response.location.lon

        val fixedAstroDays = response.forecastDays.map { day ->
            val rawSunrise = day.astro.sunrise.trim()
            val rawSunset = day.astro.sunset.trim()
            val needsAstroCompute = (rawSunrise.isBlank() || rawSunset.isBlank() ||
                (rawSunrise == "06:00" && rawSunset == "20:00") ||
                RunnerMath.parseClockMinutes(rawSunrise) == null ||
                RunnerMath.parseClockMinutes(rawSunset) == null)
            val resolvedAstro = if (needsAstroCompute && lat != null && lon != null) {
                val (sr, ss) = RunnerMath.computeSunTimes(lat, lon, day.date, tzId)
                day.astro.copy(sunrise = sr, sunset = ss)
            } else {
                day.astro
            }
            day.copy(astro = resolvedAstro)
        }

        val astroByDate = fixedAstroDays.associate { it.date to it.astro }
        val reconciledDays = fixedAstroDays.map { day ->
            val fixedHours = day.hour.map { h ->
                val normalizedTime = h.time.replace('T', ' ')
                val hDate = normalizedTime.take(10)
                val hClock = normalizedTime.drop(11).take(5)
                val hAstro = astroByDate[hDate] ?: day.astro
                val srMin = RunnerMath.parseClockMinutes(hAstro.sunrise)
                val ssMin = RunnerMath.parseClockMinutes(hAstro.sunset)
                val hMin = RunnerMath.parseClockMinutes(hClock)
                if (srMin != null && ssMin != null && hMin != null) {
                    val expectedIsDay = if (RunnerMath.isDayAtMinutes(hMin, srMin, ssMin)) 1 else 0
                    val updatedCond = RunnerMath.flipConditionForDayNight(h.condition, expectedIsDay == 1)
                    if (h.isDay != expectedIsDay || h.condition != updatedCond) {
                        h.copy(isDay = expectedIsDay, condition = updatedCond)
                    } else h
                } else {
                    h
                }
            }
            day.copy(hour = fixedHours)
        }

        return RunnerMath.withLiveDayNight(
            response.copy(forecastDays = reconciledDays),
            nowMs = nowMs
        )
    }

    private fun complementWithOpenMeteo(
        primary: WeatherApiResponse,
        coords: ResolvedCoords,
        providerLabel: String,
        preloadedOm: WeatherApiResponse? = null
    ): WeatherApiResponse {
        val om = preloadedOm ?: runCatching { fetchOpenMeteoForecastSync(coords) }.getOrNull()
        if (om == null) {
            return reconcileDayNightWithAstro(primary.copy(sourceLabel = providerLabel))
        }
        val omTz = om.location.tzId.trim()
        val primaryTzRaw = primary.location.tzId.trim()
        val primaryTz = when {
            isValidTimeZoneId(primaryTzRaw) && !(primaryTzRaw == "Europe/Warsaw" && isValidTimeZoneId(omTz) && omTz != "Europe/Warsaw" && !isInsidePolandBounds(coords.lat, coords.lon)) -> primaryTzRaw
            isValidTimeZoneId(omTz) -> omTz
            else -> resolveEffectiveTzId(coords)
        }
        val sameTz = omTz.equals(primaryTz, ignoreCase = true)
        val omDaysByDate = om.forecastDays.associateBy { it.date }
        val mergedExistingDays = primary.forecastDays.map { day ->
            val omDay = omDaysByDate[day.date]
            val fixedAstro = if (omDay != null && (day.astro.sunrise == "06:00" && day.astro.sunset == "20:00")) {
                if (sameTz) {
                    omDay.astro
                } else {
                    val (sr, ss) = RunnerMath.computeSunTimes(coords.lat, coords.lon, day.date, primaryTz)
                    omDay.astro.copy(sunrise = sr, sunset = ss)
                }
            } else {
                day.astro
            }
            val fixedHours = if (day.hour.isEmpty() && omDay != null && sameTz) omDay.hour else day.hour
            day.copy(astro = fixedAstro, hour = fixedHours)
        }
        val existingDates = mergedExistingDays.map { it.date }.toSet()
        val extraDays = if (sameTz) om.forecastDays.filter { it.date !in existingDates } else emptyList()
        val allDays = (mergedExistingDays + extraDays).sortedBy { it.date }

        val enrichedCurrent = if (primary.current.airQuality == null) {
            primary.current.copy(airQuality = om.current.airQuality)
        } else {
            primary.current
        }
        val tzChanged = !primaryTz.equals(primaryTzRaw, ignoreCase = true)
        val enrichedLocation = primary.location.copy(
            tzId = primaryTz,
            localtime = if (tzChanged) {
                om.location.localtime?.takeIf { it.isNotBlank() }
                    ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone(primaryTz)
                    }.format(java.util.Date())
            } else {
                primary.location.localtime?.takeIf { it.isNotBlank() } ?: om.location.localtime
            }
        )
        val combinedLabel = if (extraDays.isNotEmpty() || primary.current.airQuality == null) {
            "$providerLabel + Open-Meteo"
        } else {
            providerLabel
        }
        return reconcileDayNightWithAstro(
            primary.copy(
                location = enrichedLocation,
                current = enrichedCurrent,
                forecastDays = allDays,
                sourceLabel = combinedLabel
            )
        )
    }

    suspend fun fetchForecastSmart(
        rawQuery: String,
        preferredDisplayName: String? = null,
        apiKey: String = "",
        provider: String = "open_meteo"
    ): WeatherApiResponse = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Wpisz nazwę miasta.")
        }

        val baseResolved: ResolvedCoords = when {
            trimmed == "auto:ip" -> {
                resolveIpLocationSync() ?: ResolvedCoords(
                    lat = 52.2297,
                    lon = 21.0122,
                    name = "Warszawa",
                    region = "mazowieckie",
                    country = "Polska",
                    county = "Warszawa",
                    terytPowiat = "1465"
                )
            }
            isLatLonQuery(trimmed) -> {
                val parts = trimmed.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                val lat = parts.getOrNull(0) ?: 52.2297
                val lon = parts.getOrNull(1) ?: 21.0122
                val rev = reverseGeocodeNominatimSync(lat, lon)
                if (rev != null) {
                    if (!preferredDisplayName.isNullOrBlank()) rev.copy(name = preferredDisplayName) else rev
                } else {
                    ResolvedCoords(
                        lat = lat,
                        lon = lon,
                        name = preferredDisplayName?.takeIf { it.isNotBlank() } ?: "Moja lokalizacja",
                        region = "",
                        country = "Polska"
                    )
                }
            }
            else -> {
                val suggestions = searchCitySuggestions(trimmed)
                val match = suggestions.firstOrNull()
                    ?: throw IllegalArgumentException("Nie znaleziono lokalizacji „$trimmed”. Sprawdź pisownię lub wybierz podpowiedź z listy.")
                ResolvedCoords(
                    lat = match.lat,
                    lon = match.lon,
                    name = preferredDisplayName?.takeIf { it.isNotBlank() } ?: match.name,
                    region = match.admin1.orEmpty(),
                    country = match.country.orEmpty(),
                    county = match.admin2.orEmpty(),
                    tzId = match.timezone.orEmpty()
                )
            }
        }
        val resolved = if (isInsidePolandBounds(baseResolved.lat, baseResolved.lon) && baseResolved.terytPowiat.isBlank()) {
            val pInfo = resolvePolishPowiatByCoordsSync(baseResolved.lat, baseResolved.lon, baseResolved.county)
            baseResolved.copy(
                county = baseResolved.county.ifBlank { pInfo.county },
                terytPowiat = pInfo.terytPowiat
            )
        } else {
            baseResolved
        }

        val normProvider = provider.lowercase(Locale.ROOT).trim()
        var preloadedOm: WeatherApiResponse? = null
        val tzResolved = if (normProvider in setOf("yr_no", "wttr_in", "bright_sky", "seven_timer") && !isValidTimeZoneId(resolved.tzId)) {
            preloadedOm = runCatching { fetchOpenMeteoForecastSync(resolved) }.getOrNull()
            val omTz = preloadedOm?.location?.tzId?.trim().orEmpty()
            if (isValidTimeZoneId(omTz)) resolved.copy(tzId = omTz) else resolved
        } else {
            resolved
        }

        var providerNotice: String? = null
        val fallbackNote: String? = when (normProvider) {
            "yr_no" -> {
                val yr = runCatching { fetchYrNoForecastSync(tzResolved) }.getOrNull()
                if (yr != null) return@withContext complementWithOpenMeteo(yr, tzResolved, "yr.no (MET Norway · CC BY 4.0)", preloadedOm)
                "yr.no"
            }
            "wttr_in" -> {
                val wttr = runCatching { fetchWttrInForecastSync(tzResolved) }.getOrNull()
                if (wttr != null) return@withContext complementWithOpenMeteo(wttr, tzResolved, "wttr.in", preloadedOm)
                "wttr.in"
            }
            "bright_sky" -> {
                val bs = runCatching { fetchBrightSkyForecastSync(tzResolved) }.getOrNull()
                if (bs != null) return@withContext complementWithOpenMeteo(bs, tzResolved, "Bright Sky (DWD)", preloadedOm)
                "Bright Sky"
            }
            "seven_timer" -> {
                val st = runCatching { fetchSevenTimerForecastSync(tzResolved) }.getOrNull()
                if (st != null) return@withContext complementWithOpenMeteo(st, tzResolved, "7Timer! (NOAA/GFS)", preloadedOm)
                "7Timer!"
            }
            "weather_api" -> {
                val cleanKey = normalizeApiKey(apiKey)
                if (cleanKey.isNotBlank()) {
                    val waResult = runCatching { fetchWeatherApiForecastSync(resolved, cleanKey) }
                    val waData = waResult.getOrNull()
                    if (waData != null) {
                        return@withContext complementWithOpenMeteo(waData, resolved, "WeatherAPI.com", preloadedOm)
                    }
                    providerNotice = waResult.exceptionOrNull()?.message
                        ?: "Nie udało się pobrać danych z WeatherAPI.com."
                    "WeatherAPI.com"
                } else {
                    providerNotice = "WeatherAPI.com wymaga bezpłatnego klucza API z weatherapi.com."
                    "WeatherAPI.com"
                }
            }
            else -> null
        }

        val omData = reconcileDayNightWithAstro(preloadedOm ?: fetchOpenMeteoForecastSync(resolved))
        if (fallbackNote != null) {
            omData.copy(
                sourceLabel = "Open-Meteo (awaryjnie zamiast $fallbackNote)",
                providerNotice = providerNotice
            )
        } else {
            omData
        }
    }

    private fun fetchWeatherApiForecastSync(coords: ResolvedCoords, apiKey: String): WeatherApiResponse? {
        val url = String.format(
            Locale.US,
            "https://api.weatherapi.com/v1/forecast.json?key=%s&q=%.4f,%.4f&days=14&aqi=yes&alerts=yes&lang=pl",
            URLEncoder.encode(apiKey, "UTF-8"),
            coords.lat,
            coords.lon
        )
        val res = getStringDetailedSync(url)
        val body = res.body
        if (body == null) {
            val apiErrMsg = runCatching {
                res.errorMessage?.let { JSONObject(it).optJSONObject("error")?.optString("message") }
            }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: res.errorMessage?.take(140)
            val humanMsg = when (res.code) {
                401, 403 -> "WeatherAPI.com: nieprawidłowy lub zablokowany klucz API (HTTP ${res.code}${if (!apiErrMsg.isNullOrBlank()) " — $apiErrMsg" else ""})."
                429 -> "WeatherAPI.com: przekroczono limit zapytań (HTTP 429)."
                -1 -> "WeatherAPI.com: brak połączenia (${apiErrMsg ?: "timeout"})."
                else -> "WeatherAPI.com: błąd HTTP ${res.code}${if (!apiErrMsg.isNullOrBlank()) " ($apiErrMsg)" else ""}."
            }
            throw IllegalStateException(humanMsg)
        }
        return try {
            val root = JSONObject(body)
            if (root.has("error")) {
                val msg = root.optJSONObject("error")?.optString("message").orEmpty()
                throw IllegalStateException("WeatherAPI.com: ${msg.ifBlank { "błąd odpowiedzi API" }}")
            }
            val locObj = root.optJSONObject("location")
            val curObj = root.optJSONObject("current") ?: return null
            val forecastObj = root.optJSONObject("forecast")
            val forecastDaysArr = forecastObj?.optJSONArray("forecastday")
            val alertsArr = root.optJSONObject("alerts")?.optJSONArray("alert")

            val tzId = locObj?.optString("tz_id", "")?.trim().orEmpty().let {
                if (isValidTimeZoneId(it)) it else resolveEffectiveTzId(coords)
            }
            val localtime = locObj?.optString("localtime", "") ?: ""
            val name = coords.name.takeIf { it.isNotBlank() && it != "Moja lokalizacja" }
                ?: locObj?.optString("name")?.takeIf { it.isNotBlank() }
                ?: coords.name
            val region = coords.region.takeIf { it.isNotBlank() }
                ?: locObj?.optString("region")?.takeIf { it.isNotBlank() }
                ?: ""
            val country = coords.country.takeIf { it.isNotBlank() }
                ?: locObj?.optString("country")?.takeIf { it.isNotBlank() }
                ?: ""

            val isDayInt = curObj.optInt("is_day", 1)
            val condObj = curObj.optJSONObject("condition")
            val condition = WeatherCondition(
                code = condObj?.optInt("code", 1000) ?: 1000,
                text = condObj?.optString("text", "Słonecznie") ?: "Słonecznie",
                icon = condObj?.optString("icon", "//cdn.weatherapi.com/weather/64x64/day/113.png") ?: "//cdn.weatherapi.com/weather/64x64/day/113.png"
            )

            val aqiObj = curObj.optJSONObject("air_quality")
            val pm25 = aqiObj?.optDouble("pm2_5")?.takeIf { !it.isNaN() }
            val pm10 = aqiObj?.optDouble("pm10")?.takeIf { !it.isNaN() }
            val usAqi = aqiObj?.optDouble("us-epa-index")?.takeIf { !it.isNaN() } ?: aqiObj?.optDouble("pm2_5_aqi")

            val airQuality = if (aqiObj != null) {
                WeatherAirQuality(
                    pm25 = pm25?.let { (it * 10.0).roundToInt() / 10.0 },
                    pm10 = pm10?.let { (it * 10.0).roundToInt() / 10.0 },
                    usEpaIndex = usAqi?.toInt() ?: computeUsEpaIndexFromPm(pm25, pm10)
                )
            } else null

            val current = WeatherCurrent(
                tempC = curObj.optDouble("temp_c", 0.0),
                feelslikeC = curObj.optDouble("feelslike_c", curObj.optDouble("temp_c", 0.0)),
                windKph = curObj.optDouble("wind_kph", 0.0),
                windDegree = curObj.optInt("wind_degree", 0),
                gustKph = curObj.optDouble("gust_kph", 0.0),
                pressureMb = curObj.optDouble("pressure_mb", 1013.0),
                precipMm = curObj.optDouble("precip_mm", 0.0),
                humidity = curObj.optInt("humidity", 50),
                cloud = curObj.optInt("cloud", 0),
                visKm = curObj.optDouble("vis_km", 10.0),
                dewpointC = curObj.optDouble("dewpoint_c", 8.0),
                uv = curObj.optDouble("uv", 0.0),
                isDay = isDayInt,
                condition = condition,
                airQuality = airQuality
            )

            val forecastDays = mutableListOf<WeatherForecastDay>()
            if (forecastDaysArr != null) {
                for (i in 0 until forecastDaysArr.length()) {
                    val dayItem = forecastDaysArr.optJSONObject(i) ?: continue
                    val dateStr = dayItem.optString("date", "")
                    if (dateStr.isBlank()) continue
                    val daySub = dayItem.optJSONObject("day")
                    val astroSub = dayItem.optJSONObject("astro")
                    val hourArr = daySub?.optJSONArray("hour") ?: dayItem.optJSONArray("hour")

                    val dCondObj = daySub?.optJSONObject("condition")
                    val dCond = WeatherCondition(
                        code = dCondObj?.optInt("code", 1000) ?: 1000,
                        text = dCondObj?.optString("text", "Słonecznie") ?: "Słonecznie",
                        icon = dCondObj?.optString("icon", "//cdn.weatherapi.com/weather/64x64/day/113.png") ?: "//cdn.weatherapi.com/weather/64x64/day/113.png"
                    )

                    val daySummary = WeatherDaySummary(
                        maxtempC = daySub?.optDouble("maxtemp_c", 0.0) ?: 0.0,
                        mintempC = daySub?.optDouble("mintemp_c", 0.0) ?: 0.0,
                        maxwindKph = daySub?.optDouble("maxwind_kph", 0.0) ?: 0.0,
                        totalprecipMm = daySub?.optDouble("totalprecip_mm", 0.0) ?: 0.0,
                        dailyChanceOfRain = daySub?.optInt("daily_chance_of_rain", 0) ?: 0,
                        condition = dCond
                    )

                    val astro = WeatherAstro(
                        sunrise = normalize24hClock(astroSub?.optString("sunrise"), "06:00"),
                        sunset = normalize24hClock(astroSub?.optString("sunset"), "20:00"),
                        moonPhase = astroSub?.optString("moon_phase", "Waxing Crescent") ?: "Waxing Crescent"
                    )

                    val hours = mutableListOf<WeatherHour>()
                    if (hourArr != null) {
                        for (j in 0 until hourArr.length()) {
                            val hItem = hourArr.optJSONObject(j) ?: continue
                            val hTime = hItem.optString("time", "").replace('T', ' ')
                            val hIsDay = hItem.optInt("is_day", 1)
                            val hCondObj = hItem.optJSONObject("condition")
                            val hCond = WeatherCondition(
                                code = hCondObj?.optInt("code", 1000) ?: 1000,
                                text = hCondObj?.optString("text", "Słonecznie") ?: "Słonecznie",
                                icon = hCondObj?.optString("icon", "//cdn.weatherapi.com/weather/64x64/day/113.png") ?: "//cdn.weatherapi.com/weather/64x64/day/113.png"
                            )
                            hours.add(
                                WeatherHour(
                                    time = hTime,
                                    tempC = hItem.optDouble("temp_c", 0.0),
                                    feelslikeC = hItem.optDouble("feelslike_c", 0.0),
                                    windKph = hItem.optDouble("wind_kph", 0.0),
                                    windDegree = hItem.optInt("wind_degree", 0),
                                    gustKph = hItem.optDouble("gust_kph", 0.0),
                                    pressureMb = hItem.optDouble("pressure_mb", 1013.0),
                                    precipMm = hItem.optDouble("precip_mm", 0.0),
                                    chanceOfRain = hItem.optInt("chance_of_rain", 0),
                                    humidity = hItem.optInt("humidity", 50),
                                    dewpointC = hItem.optDouble("dewpoint_c", 8.0),
                                    isDay = hIsDay,
                                    condition = hCond
                                )
                            )
                        }
                    }

                    forecastDays.add(
                        WeatherForecastDay(
                            date = dateStr,
                            day = daySummary,
                            astro = astro,
                            hour = hours
                        )
                    )
                }
            }

            val alerts = mutableListOf<WeatherAlert>()
            if (alertsArr != null) {
                for (i in 0 until alertsArr.length()) {
                    val aItem = alertsArr.optJSONObject(i) ?: continue
                    alerts.add(
                        WeatherAlert(
                            headline = aItem.optString("headline", "").ifBlank { null },
                            event = aItem.optString("event", "").ifBlank { null },
                            severity = aItem.optString("severity", "").ifBlank { null },
                            areas = aItem.optString("areas", "").ifBlank { null },
                            area = aItem.optString("area", "").ifBlank { null },
                            desc = aItem.optString("desc", "").ifBlank { null },
                            note = aItem.optString("note", "").ifBlank { null },
                            instruction = aItem.optString("instruction", "").ifBlank { null },
                            effective = aItem.optString("effective", "").ifBlank { null },
                            expires = aItem.optString("expires", "").ifBlank { null }
                        )
                    )
                }
            }

            val location = WeatherLocation(
                name = name,
                region = region,
                country = country,
                lat = coords.lat,
                lon = coords.lon,
                tzId = tzId,
                localtime = localtime,
                county = coords.county,
                terytPowiat = coords.terytPowiat
            )

            WeatherApiResponse(
                location = location,
                current = current,
                forecastDays = forecastDays,
                alerts = alerts,
                sourceLabel = "WeatherAPI.com"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchYrNoForecastSync(coords: ResolvedCoords): WeatherApiResponse {
        val url = String.format(
            Locale.US,
            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
            coords.lat,
            coords.lon
        )
        val body = getStringSync(url, userAgent = "MeteoRun-Android/2.0 (https://github.com/OrfeusEife/MeteoRun-2.0)")
            ?: throw IllegalStateException("Brak odpowiedzi z serwera yr.no (MET Norway).")
        val root = JSONObject(body)
        val props = root.optJSONObject("properties") ?: throw IllegalStateException("Brak właściwości w odpowiedzi yr.no.")
        val timeseries = props.optJSONArray("timeseries") ?: throw IllegalStateException("Brak danych szeregów czasowych yr.no.")

        val tzId = resolveEffectiveTzId(coords)
        val hoursByDate = mutableMapOf<String, MutableList<WeatherHour>>()

        var curTemp = 0.0
        var curFeels = 0.0
        var curWind = 0.0
        var curDir = 0
        var curPress = 1013.0
        var curPrecip = 0.0
        var curHumidity = 50
        var curCloud = 0
        var curDew = 8.0
        var curWmo = 0
        var curIsDay = 1
        var curCond = buildCondition(0, true)

        for (i in 0 until timeseries.length()) {
            val entry = timeseries.optJSONObject(i) ?: continue
            val rawTime = entry.optString("time", "")
            val (dateKey, formattedTime) = parseUtcIsoToLocalStrings(rawTime, tzId) ?: continue

            val dataObj = entry.optJSONObject("data") ?: continue
            val instantObj = dataObj.optJSONObject("instant")?.optJSONObject("details") ?: continue
            val temp = instantObj.optDouble("air_temperature", 0.0)
            val humidity = instantObj.optDouble("relative_humidity", 50.0).roundToInt().coerceIn(0, 100)
            val windSpeedMs = instantObj.optDouble("wind_speed", 0.0)
            val windKph = (windSpeedMs * 3.6 * 10.0).roundToInt() / 10.0
            val windDir = instantObj.optDouble("wind_from_direction", 0.0).roundToInt()
            val pressure = instantObj.optDouble("air_pressure_at_sea_level", 1013.0)
            val cloud = instantObj.optDouble("cloud_area_fraction", 0.0).roundToInt().coerceIn(0, 100)
            val dew = if (instantObj.has("dew_point_temperature")) instantObj.optDouble("dew_point_temperature") else (temp - ((100 - humidity) / 5.0))

            val next1 = dataObj.optJSONObject("next_1_hours")
            val next6 = dataObj.optJSONObject("next_6_hours")
            val nextBlock = next1 ?: next6
            val summary = nextBlock?.optJSONObject("summary")
            val details = nextBlock?.optJSONObject("details")
            val symbolCode = summary?.optString("symbol_code", "fair_day") ?: "fair_day"
            val rawPrecip = details?.optDouble("precipitation_amount", 0.0) ?: 0.0
            val precip = if (next1 == null && next6 != null) rawPrecip / 6.0 else rawPrecip

            val hourVal = formattedTime.substring(11, 13).toIntOrNull() ?: 12
            val isDay = if (symbolCode.contains("night")) 0 else if (symbolCode.contains("day")) 1 else if (hourVal in 6..19) 1 else 0
            val wmo = when {
                "thunder" in symbolCode -> 95
                "heavysnow" in symbolCode -> 75
                "snow" in symbolCode -> 73
                "sleet" in symbolCode -> 68
                "heavyrain" in symbolCode -> 65
                "lightrain" in symbolCode || "lightsshowers" in symbolCode -> 61
                "rain" in symbolCode || "showers" in symbolCode -> 63
                "fog" in symbolCode -> 45
                "partlycloudy" in symbolCode -> 2
                "cloudy" in symbolCode -> 3
                "fair" in symbolCode -> 1
                "clearsky" in symbolCode -> 0
                else -> 2
            }
            val cond = buildCondition(wmo, isDay == 1)
            val feels = if (temp <= 10.0 && windKph > 4.8) {
                (13.12 + 0.6215 * temp - 11.37 * Math.pow(windKph, 0.16) + 0.3965 * temp * Math.pow(windKph, 0.16))
            } else temp

            if (i == 0) {
                curTemp = temp
                curFeels = (feels * 10.0).roundToInt() / 10.0
                curWind = windKph
                curDir = windDir
                curPress = pressure
                curPrecip = (precip * 10.0).roundToInt() / 10.0
                curHumidity = humidity
                curCloud = cloud
                curDew = (dew * 10.0).roundToInt() / 10.0
                curWmo = wmo
                curIsDay = isDay
                curCond = cond
            }

            val wh = WeatherHour(
                time = formattedTime,
                tempC = temp,
                feelslikeC = (feels * 10.0).roundToInt() / 10.0,
                windKph = windKph,
                windDegree = windDir,
                gustKph = (windKph * 1.3 * 10.0).roundToInt() / 10.0,
                pressureMb = pressure,
                precipMm = (precip * 10.0).roundToInt() / 10.0,
                chanceOfRain = when {
                    precip >= 1.5 -> 85
                    precip >= 0.3 -> 60
                    precip > 0.0 -> 35
                    cloud >= 80 -> 15
                    else -> 5
                },
                humidity = humidity,
                dewpointC = (dew * 10.0).roundToInt() / 10.0,
                isDay = isDay,
                condition = cond
            )
            hoursByDate.getOrPut(dateKey) { mutableListOf() }.add(wh)
        }

        val tz = TimeZone.getTimeZone(tzId)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val forecastDays = hoursByDate.entries.sortedBy { it.key }.map { (date, hList) ->
            val cal = Calendar.getInstance(tz).apply {
                runCatching { dateFmt.parse(date) }.getOrNull()?.let { time = it }
            }
            val maxT = hList.maxOfOrNull { it.tempC } ?: curTemp
            val minT = hList.minOfOrNull { it.tempC } ?: curTemp
            val maxWind = hList.maxOfOrNull { it.windKph } ?: curWind
            val totalPrecip = (hList.sumOf { it.precipMm } * 10.0).roundToInt() / 10.0
            val maxChance = hList.maxOfOrNull { it.chanceOfRain ?: 0 } ?: 10
            val midCond = hList.getOrNull(hList.size / 2)?.condition ?: buildCondition(curWmo, true)

            WeatherForecastDay(
                date = date,
                day = WeatherDaySummary(
                    maxtempC = maxT,
                    mintempC = minT,
                    maxwindKph = maxWind,
                    totalprecipMm = totalPrecip,
                    dailyChanceOfRain = maxChance,
                    condition = midCond
                ),
                astro = WeatherAstro(sunrise = "06:00", sunset = "20:00", moonPhase = calculateMoonPhaseName(cal)),
                hour = hList
            )
        }

        val location = WeatherLocation(
            name = coords.name,
            region = coords.region,
            country = coords.country,
            lat = coords.lat,
            lon = coords.lon,
            tzId = tzId,
            localtime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.format(java.util.Date()),
            county = coords.county,
            terytPowiat = coords.terytPowiat
        )

        val current = WeatherCurrent(
            tempC = curTemp,
            feelslikeC = curFeels,
            windKph = curWind,
            windDegree = curDir,
            gustKph = (curWind * 1.3 * 10.0).roundToInt() / 10.0,
            pressureMb = curPress,
            precipMm = curPrecip,
            humidity = curHumidity,
            cloud = curCloud,
            visKm = 10.0,
            dewpointC = curDew,
            uv = 2.0,
            isDay = curIsDay,
            condition = curCond,
            airQuality = null
        )

        return WeatherApiResponse(
            location = location,
            current = current,
            forecastDays = forecastDays,
            alerts = emptyList(),
            sourceLabel = "yr.no (MET Norway · CC BY 4.0)"
        )
    }

    private fun fetchWttrInForecastSync(coords: ResolvedCoords): WeatherApiResponse {
        val url = String.format(
            Locale.US,
            "https://wttr.in/%.4f,%.4f?format=j1&lang=pl",
            coords.lat,
            coords.lon
        )
        val body = getStringSync(url, userAgent = "MeteoRun-Android/2.0")
            ?: throw IllegalStateException("Brak odpowiedzi z serwera wttr.in.")
        val root = JSONObject(body)
        val curCondArr = root.optJSONArray("current_condition")
        val curObj = curCondArr?.optJSONObject(0) ?: throw IllegalStateException("Brak aktualnych danych wttr.in.")
        val weatherArr = root.optJSONArray("weather") ?: throw IllegalStateException("Brak prognozy dni wttr.in.")

        val tempC = curObj.optDouble("temp_C", 0.0)
        val feelsC = curObj.optDouble("FeelsLikeC", tempC)
        val humidity = curObj.optInt("humidity", 50)
        val pressure = curObj.optDouble("pressure", 1013.0)
        val windKph = curObj.optDouble("windspeedKmph", 0.0)
        val windDir = curObj.optInt("winddirDegree", 0)
        val precipMm = curObj.optDouble("precipMM", 0.0)
        val visKm = curObj.optDouble("visibility", 10.0)
        val uv = curObj.optDouble("uvIndex", 2.0)
        val cloud = curObj.optInt("cloudcover", 20)
        val wwoCode = curObj.optString("weatherCode", "113").ifBlank { "113" }
        val descText = curObj.optJSONArray("lang_pl")?.optJSONObject(0)?.optString("value")
            ?: curObj.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value", "Słonecznie")
            ?: "Słonecznie"

        val tzId = resolveEffectiveTzId(coords)
        val tz = TimeZone.getTimeZone(tzId)
        val nowHour = Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY)
        val curIsDay = if (nowHour in 6..19) 1 else 0
        val curCond = buildConditionFromPngCode(wwoCode, curIsDay == 1, descText)

        val current = WeatherCurrent(
            tempC = tempC,
            feelslikeC = feelsC,
            windKph = windKph,
            windDegree = windDir,
            gustKph = (windKph * 1.3 * 10.0).roundToInt() / 10.0,
            pressureMb = pressure,
            precipMm = precipMm,
            humidity = humidity,
            cloud = cloud,
            visKm = visKm,
            dewpointC = (tempC - ((100 - humidity) / 5.0)).let { (it * 10.0).roundToInt() / 10.0 },
            uv = uv,
            isDay = curIsDay,
            condition = curCond,
            airQuality = null
        )

        val forecastDays = mutableListOf<WeatherForecastDay>()
        for (i in 0 until weatherArr.length()) {
            val dItem = weatherArr.optJSONObject(i) ?: continue
            val dateStr = dItem.optString("date", "")
            if (dateStr.isBlank()) continue
            val maxT = dItem.optDouble("maxtempC", tempC)
            val minT = dItem.optDouble("mintempC", tempC)
            val astroObj = dItem.optJSONArray("astronomy")?.optJSONObject(0)
            val sunrise = normalize24hClock(astroObj?.optString("sunrise"), "06:00")
            val sunset = normalize24hClock(astroObj?.optString("sunset"), "20:00")
            val moonPhase = astroObj?.optString("moon_phase", "Waxing Crescent") ?: "Waxing Crescent"

            val hourlyArr = dItem.optJSONArray("hourly")
            val hours = mutableListOf<WeatherHour>()
            if (hourlyArr != null) {
                for (j in 0 until hourlyArr.length()) {
                    val hItem = hourlyArr.optJSONObject(j) ?: continue
                    val timeVal = hItem.optString("time", "0").toIntOrNull() ?: 0
                    val hourNum = (timeVal / 100).coerceIn(0, 23)
                    val timeStr = String.format(Locale.US, "%s %02d:00", dateStr, hourNum)
                    val hTemp = hItem.optDouble("tempC", tempC)
                    val hFeels = hItem.optDouble("FeelsLikeC", hTemp)
                    val hHum = hItem.optInt("humidity", humidity)
                    val hPress = hItem.optDouble("pressure", pressure)
                    val hWind = hItem.optDouble("windspeedKmph", windKph)
                    val hGust = hItem.optDouble("WindGustKmph", hWind * 1.3)
                    val hDir = hItem.optInt("winddirDegree", windDir)
                    val hPrecip = hItem.optDouble("precipMM", 0.0)
                    val hDew = hItem.optDouble("DewPointC", hTemp - 4.0)
                    val hChance = hItem.optString("chanceofrain", "0").toIntOrNull() ?: 0
                    val hCode = hItem.optString("weatherCode", wwoCode).ifBlank { wwoCode }
                    val hDesc = hItem.optJSONArray("lang_pl")?.optJSONObject(0)?.optString("value")
                        ?: hItem.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value", descText)
                        ?: descText
                    val hIsDay = if (hourNum in 6..19) 1 else 0

                    hours.add(
                        WeatherHour(
                            time = timeStr,
                            tempC = hTemp,
                            feelslikeC = hFeels,
                            windKph = hWind,
                            windDegree = hDir,
                            gustKph = hGust,
                            pressureMb = hPress,
                            precipMm = hPrecip,
                            chanceOfRain = hChance,
                            humidity = hHum,
                            dewpointC = hDew,
                            isDay = hIsDay,
                            condition = buildConditionFromPngCode(hCode, hIsDay == 1, hDesc)
                        )
                    )
                }
            }

            val dayMaxWind = hours.maxOfOrNull { it.windKph } ?: windKph
            val dayCond = hours.getOrNull(hours.size / 2)?.condition ?: curCond
            forecastDays.add(
                WeatherForecastDay(
                    date = dateStr,
                    day = WeatherDaySummary(
                        maxtempC = maxT,
                        mintempC = minT,
                        maxwindKph = dayMaxWind,
                        totalprecipMm = (hours.sumOf { it.precipMm } * 10.0).roundToInt() / 10.0,
                        dailyChanceOfRain = hours.maxOfOrNull { it.chanceOfRain ?: 0 } ?: 0,
                        condition = dayCond
                    ),
                    astro = WeatherAstro(sunrise = sunrise, sunset = sunset, moonPhase = moonPhase),
                    hour = hours
                )
            )
        }

        val location = WeatherLocation(
            name = coords.name,
            region = coords.region,
            country = coords.country,
            lat = coords.lat,
            lon = coords.lon,
            tzId = tzId,
            localtime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.format(java.util.Date()),
            county = coords.county,
            terytPowiat = coords.terytPowiat
        )

        return WeatherApiResponse(
            location = location,
            current = current,
            forecastDays = forecastDays,
            alerts = emptyList(),
            sourceLabel = "wttr.in"
        )
    }

    private fun fetchBrightSkyForecastSync(coords: ResolvedCoords): WeatherApiResponse {
        val tzId = resolveEffectiveTzId(coords)
        val tz = TimeZone.getTimeZone(tzId)
        val cal = Calendar.getInstance(tz)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val startDate = dateFmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 8)
        val endDate = dateFmt.format(cal.time)

        val curUrl = String.format(
            Locale.US,
            "https://api.brightsky.dev/current_weather?lat=%.4f&lon=%.4f",
            coords.lat,
            coords.lon
        )
        val fcUrl = String.format(
            Locale.US,
            "https://api.brightsky.dev/weather?lat=%.4f&lon=%.4f&date=%s&last_date=%s",
            coords.lat,
            coords.lon,
            startDate,
            endDate
        )

        val fcBody = getStringSync(fcUrl, userAgent = "MeteoRun-Android/2.0")
            ?: throw IllegalStateException("Brak odpowiedzi z serwera Bright Sky (DWD).")
        val fcArr = JSONObject(fcBody).optJSONArray("weather")
            ?: throw IllegalStateException("Brak danych godzinowych Bright Sky.")
        if (fcArr.length() == 0) {
            throw IllegalStateException("Brak stacji DWD dla wybranej lokalizacji.")
        }

        val curBody = getStringSync(curUrl, userAgent = "MeteoRun-Android/2.0")
        val currentLocalHour = Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY)
        val curObj = curBody?.let { runCatching { JSONObject(it).optJSONObject("weather") }.getOrNull() }
            ?: run {
                var bestMatch: JSONObject? = null
                for (i in 0 until fcArr.length()) {
                    val hObj = fcArr.optJSONObject(i) ?: continue
                    val rawTs = hObj.optString("timestamp", "")
                    val pair = parseUtcIsoToLocalStrings(rawTs, tzId) ?: continue
                    val hNum = pair.second.substring(11, 13).toIntOrNull() ?: -1
                    if (hNum == currentLocalHour) {
                        bestMatch = hObj
                        break
                    }
                }
                bestMatch ?: fcArr.optJSONObject(0)
            }
            ?: throw IllegalStateException("Brak aktualnych danych Bright Sky.")

        val curTemp = curObj.optDouble("temperature", 0.0)
        val curHum = curObj.optInt("relative_humidity", 50).coerceIn(0, 100)
        val curWind = curObj.optDouble("wind_speed_10", curObj.optDouble("wind_speed", 0.0))
        val curGust = curObj.optDouble("wind_gust_speed_10", curObj.optDouble("wind_gust_speed", curWind * 1.3))
        val curDir = curObj.optInt("wind_direction_10", curObj.optInt("wind_direction", 0))
        val curPress = curObj.optDouble("pressure_msl", 1013.0)
        val curPrecip = curObj.optDouble("precipitation_60", curObj.optDouble("precipitation_10", curObj.optDouble("precipitation", 0.0)))
        val curCloud = curObj.optInt("cloud_cover", 0).coerceIn(0, 100)
        val curDew = curObj.optDouble("dew_point", curTemp - 4.0)
        val curVisKm = (curObj.optDouble("visibility", 10000.0) / 1000.0).let { (it * 10.0).roundToInt() / 10.0 }
        val curIconStr = curObj.optString("icon", curObj.optString("condition", "partly-cloudy-day"))
        val curIsDay = if ("night" in curIconStr.lowercase(Locale.ROOT)) 0 else if ("day" in curIconStr.lowercase(Locale.ROOT)) 1 else if (currentLocalHour in 6..19) 1 else 0
        val curCond = buildCondition(mapCommonIconToWmo(curIconStr), curIsDay == 1)

        val current = WeatherCurrent(
            tempC = curTemp,
            feelslikeC = curTemp,
            windKph = curWind,
            windDegree = curDir,
            gustKph = curGust,
            pressureMb = curPress,
            precipMm = curPrecip,
            humidity = curHum,
            cloud = curCloud,
            visKm = curVisKm,
            dewpointC = curDew,
            uv = 2.0,
            isDay = curIsDay,
            condition = curCond,
            airQuality = null
        )

        val hoursByDate = mutableMapOf<String, MutableList<WeatherHour>>()
        for (i in 0 until fcArr.length()) {
            val hObj = fcArr.optJSONObject(i) ?: continue
            val rawTs = hObj.optString("timestamp", "")
            val (dateKey, formattedTime) = parseUtcIsoToLocalStrings(rawTs, tzId) ?: continue
            val t = hObj.optDouble("temperature", curTemp)
            val hum = hObj.optInt("relative_humidity", curHum).coerceIn(0, 100)
            val wind = hObj.optDouble("wind_speed", curWind)
            val gust = hObj.optDouble("wind_gust_speed", wind * 1.3)
            val dir = hObj.optInt("wind_direction", curDir)
            val press = hObj.optDouble("pressure_msl", curPress)
            val precip = hObj.optDouble("precipitation", 0.0)
            val prob = if (hObj.has("precipitation_probability") && !hObj.isNull("precipitation_probability")) {
                hObj.optInt("precipitation_probability", 0)
            } else if (precip > 0.1) 70 else 10
            val dew = hObj.optDouble("dew_point", t - 4.0)
            val ic = hObj.optString("icon", hObj.optString("condition", "partly-cloudy-day"))
            val hourVal = formattedTime.substring(11, 13).toIntOrNull() ?: 12
            val isDayH = if ("night" in ic) 0 else if ("day" in ic) 1 else if (hourVal in 6..19) 1 else 0
            val condH = buildCondition(mapCommonIconToWmo(ic), isDayH == 1)

            val wh = WeatherHour(
                time = formattedTime,
                tempC = t,
                feelslikeC = t,
                windKph = wind,
                windDegree = dir,
                gustKph = gust,
                pressureMb = press,
                precipMm = precip,
                chanceOfRain = prob,
                humidity = hum,
                dewpointC = dew,
                isDay = isDayH,
                condition = condH
            )
            hoursByDate.getOrPut(dateKey) { mutableListOf() }.add(wh)
        }

        val forecastDays = hoursByDate.entries.sortedBy { it.key }.map { (date, hList) ->
            val dayCal = Calendar.getInstance(tz).apply {
                runCatching { dateFmt.parse(date) }.getOrNull()?.let { time = it }
            }
            WeatherForecastDay(
                date = date,
                day = WeatherDaySummary(
                    maxtempC = hList.maxOfOrNull { it.tempC } ?: curTemp,
                    mintempC = hList.minOfOrNull { it.tempC } ?: curTemp,
                    maxwindKph = hList.maxOfOrNull { it.windKph } ?: curWind,
                    totalprecipMm = (hList.sumOf { it.precipMm } * 10.0).roundToInt() / 10.0,
                    dailyChanceOfRain = hList.maxOfOrNull { it.chanceOfRain ?: 0 } ?: 0,
                    condition = hList.getOrNull(hList.size / 2)?.condition ?: curCond
                ),
                astro = WeatherAstro(sunrise = "06:00", sunset = "20:00", moonPhase = calculateMoonPhaseName(dayCal)),
                hour = hList
            )
        }

        val location = WeatherLocation(
            name = coords.name,
            region = coords.region,
            country = coords.country,
            lat = coords.lat,
            lon = coords.lon,
            tzId = tzId,
            localtime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.format(java.util.Date()),
            county = coords.county,
            terytPowiat = coords.terytPowiat
        )

        return WeatherApiResponse(
            location = location,
            current = current,
            forecastDays = forecastDays,
            alerts = emptyList(),
            sourceLabel = "Bright Sky (DWD)"
        )
    }

    private fun fetchSevenTimerForecastSync(coords: ResolvedCoords): WeatherApiResponse {
        val url = String.format(
            Locale.US,
            "https://www.7timer.info/bin/api.pl?lon=%.4f&lat=%.4f&product=civil&output=json",
            coords.lon,
            coords.lat
        )
        val body = getStringSync(url, userAgent = "MeteoRun-Android/2.0")
            ?: throw IllegalStateException("Brak odpowiedzi z serwera 7Timer!.")
        val root = JSONObject(body)
        val initStr = root.optString("init", "")
        val series = root.optJSONArray("dataseries")
            ?: throw IllegalStateException("Brak danych szeregów czasowych 7Timer!.")
        if (series.length() == 0) {
            throw IllegalStateException("Pusta prognoza 7Timer!.")
        }

        val tzId = resolveEffectiveTzId(coords)
        val tz = TimeZone.getTimeZone(tzId)
        val initFmt = SimpleDateFormat("yyyyMMddHH", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val baseMillis = runCatching { initFmt.parse(initStr)?.time }.getOrNull() ?: System.currentTimeMillis()
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }

        val dirDegMap = mapOf(
            "N" to 0, "NE" to 45, "E" to 90, "SE" to 135,
            "S" to 180, "SW" to 225, "W" to 270, "NW" to 315
        )
        fun speedIndexToKph(idx: Int): Double = when (idx) {
            1 -> 2.0
            2 -> 8.0
            3 -> 16.0
            4 -> 28.0
            5 -> 42.0
            6 -> 58.0
            7 -> 78.0
            else -> 95.0
        }
        fun precAmountToMm(idx: Int): Double = when (idx) {
            0 -> 0.0
            1 -> 0.2
            2 -> 0.7
            3 -> 2.5
            4 -> 6.0
            5 -> 12.0
            else -> 20.0
        }

        val hoursByDate = mutableMapOf<String, MutableList<WeatherHour>>()
        var firstHour: WeatherHour? = null

        for (i in 0 until series.length()) {
            val item = series.optJSONObject(i) ?: continue
            val offsetH = item.optInt("timepoint", (i + 1) * 3)
            val tsMillis = baseMillis + offsetH * 3600_000L
            val dateObj = java.util.Date(tsMillis)
            val dateKey = dateFmt.format(dateObj)
            val formattedTime = timeFmt.format(dateObj)
            val hourVal = formattedTime.substring(11, 13).toIntOrNull() ?: 12

            val temp = item.optDouble("temp2m", 0.0)
            val rhStr = item.optString("rh2m", "50%").replace("%", "").trim()
            val humidity = rhStr.toIntOrNull()?.coerceIn(0, 100) ?: 50
            val windObj = item.optJSONObject("wind10m")
            val windDeg = dirDegMap[windObj?.optString("direction", "W")?.uppercase(Locale.US)] ?: 270
            val windKph = speedIndexToKph(windObj?.optInt("speed", 2) ?: 2)
            val precType = item.optString("prec_type", "none")
            val precMm = if (precType == "none") 0.0 else precAmountToMm(item.optInt("prec_amount", 0))
            val weatherTag = item.optString("weather", "pcloudyday")
            val isDay = if ("night" in weatherTag) 0 else if ("day" in weatherTag) 1 else if (hourVal in 6..19) 1 else 0
            val wmo = mapCommonIconToWmo(weatherTag)
            val cond = buildCondition(wmo, isDay == 1)

            val wh = WeatherHour(
                time = formattedTime,
                tempC = temp,
                feelslikeC = temp,
                windKph = windKph,
                windDegree = windDeg,
                gustKph = (windKph * 1.3 * 10.0).roundToInt() / 10.0,
                pressureMb = 1013.0,
                precipMm = precMm,
                chanceOfRain = if (precMm > 0.0) 75 else 10,
                humidity = humidity,
                dewpointC = (temp - ((100 - humidity) / 5.0)).let { (it * 10.0).roundToInt() / 10.0 },
                isDay = isDay,
                condition = cond
            )
            if (firstHour == null) firstHour = wh
            hoursByDate.getOrPut(dateKey) { mutableListOf() }.add(wh)
        }

        val allHours = hoursByDate.values.flatten()
        val currentCalendar = Calendar.getInstance(tz)
        val currentHourOfDay = currentCalendar.get(Calendar.HOUR_OF_DAY)
        val currentDateStr = dateFmt.format(currentCalendar.time)

        val curH = allHours.firstOrNull { h ->
            h.time.startsWith(currentDateStr) && h.time.substring(11, 13).toIntOrNull() == currentHourOfDay
        } ?: allHours.minByOrNull { h ->
            val hTime = runCatching { timeFmt.parse(h.time)?.time }.getOrNull() ?: 0L
            Math.abs(hTime - System.currentTimeMillis())
        } ?: firstHour ?: throw IllegalStateException("Brak poprawnych próbek 7Timer!.")
        val current = WeatherCurrent(
            tempC = curH.tempC,
            feelslikeC = curH.feelslikeC,
            windKph = curH.windKph,
            windDegree = curH.windDegree,
            gustKph = curH.gustKph,
            pressureMb = curH.pressureMb ?: 1013.0,
            precipMm = curH.precipMm,
            humidity = curH.humidity,
            cloud = 30,
            visKm = 10.0,
            dewpointC = curH.dewpointC,
            uv = 2.0,
            isDay = curH.isDay,
            condition = curH.condition,
            airQuality = null
        )

        val forecastDays = hoursByDate.entries.sortedBy { it.key }.map { (date, hList) ->
            val dayCal = Calendar.getInstance(tz).apply {
                runCatching { dateFmt.parse(date) }.getOrNull()?.let { time = it }
            }
            WeatherForecastDay(
                date = date,
                day = WeatherDaySummary(
                    maxtempC = hList.maxOfOrNull { it.tempC } ?: curH.tempC,
                    mintempC = hList.minOfOrNull { it.tempC } ?: curH.tempC,
                    maxwindKph = hList.maxOfOrNull { it.windKph } ?: curH.windKph,
                    totalprecipMm = (hList.sumOf { it.precipMm } * 10.0).roundToInt() / 10.0,
                    dailyChanceOfRain = hList.maxOfOrNull { it.chanceOfRain ?: 0 } ?: 0,
                    condition = hList.getOrNull(hList.size / 2)?.condition ?: curH.condition
                ),
                astro = WeatherAstro(sunrise = "06:00", sunset = "20:00", moonPhase = calculateMoonPhaseName(dayCal)),
                hour = hList
            )
        }

        val location = WeatherLocation(
            name = coords.name,
            region = coords.region,
            country = coords.country,
            lat = coords.lat,
            lon = coords.lon,
            tzId = tzId,
            localtime = timeFmt.format(java.util.Date()),
            county = coords.county,
            terytPowiat = coords.terytPowiat
        )

        return WeatherApiResponse(
            location = location,
            current = current,
            forecastDays = forecastDays,
            alerts = emptyList(),
            sourceLabel = "7Timer! (NOAA/GFS)"
        )
    }
}
