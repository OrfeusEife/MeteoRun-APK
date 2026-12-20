package com.example.data.network

import com.example.model.PolandMapData
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertCategory
import com.example.model.RegionalAlertSeverity
import com.example.model.RegionalWarningsState
import com.example.model.VoivodeshipId
import com.example.model.WeatherConstants
import com.example.model.WeatherLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class ProvinceAlertSummary(
    val count: Int,
    val maxSeverity: RegionalAlertSeverity?,
    val alerts: List<RegionalAlert>
)

object RsoService {
    private const val RSO_FEED_URL = "https://komunikaty.tvp.pl/komunikatyxml/wszystkie/wszystkie/0?_format=json"
    private const val IMGW_METEO_URL = "https://danepubliczne.imgw.pl/api/data/warningsmeteo"
    private const val IMGW_HYDRO_URL = "https://danepubliczne.imgw.pl/api/data/warningshydro"
    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    private val imgwHttpClient: OkHttpClient by lazy {
        WeatherNetworkService.httpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedRsoTimestamp: Long = 0L

    @Volatile
    private var cachedRsoRaw: List<RawRsoNewsItem>? = null

    @Volatile
    private var cachedImgwMeteoTimestamp: Long = 0L

    @Volatile
    private var cachedImgwMeteo: List<RegionalAlert>? = null

    @Volatile
    private var cachedImgwHydroTimestamp: Long = 0L

    @Volatile
    private var cachedImgwHydro: List<RegionalAlert>? = null

    private data class RawRsoProvince(
        val id: String? = null,
        val name: String? = null,
        val slugName: String? = null
    )

    private data class RawRsoNewsItem(
        val id: String,
        val title: String,
        val shortcut: String,
        val content: String,
        val rsoAlarm: String,
        val validFrom: String,
        val validTo: String,
        val riverName: String,
        val locationName: String,
        val provinces: List<RawRsoProvince>
    )

    private val TERYT_TO_ID: Map<String, VoivodeshipId> =
        PolandMapData.VOIVODESHIPS.associate { it.terytPrefix to it.id }

    private val RSO_ID_TO_ID: Map<String, VoivodeshipId> =
        PolandMapData.VOIVODESHIPS.associate { it.rsoId to it.id }

    private val SLUG_SET: Set<String> =
        PolandMapData.VOIVODESHIPS.map { it.id.wire }.toSet()

    private val CITY_VOIVODESHIP_FALLBACK: Map<String, VoivodeshipId> = mapOf(
        "warszawa" to VoivodeshipId.MAZOWIECKIE,
        "warsaw" to VoivodeshipId.MAZOWIECKIE,
        "radom" to VoivodeshipId.MAZOWIECKIE,
        "plock" to VoivodeshipId.MAZOWIECKIE,
        "krakow" to VoivodeshipId.MALOPOLSKIE,
        "cracow" to VoivodeshipId.MALOPOLSKIE,
        "tarnow" to VoivodeshipId.MALOPOLSKIE,
        "zakopane" to VoivodeshipId.MALOPOLSKIE,
        "lodz" to VoivodeshipId.LODZKIE,
        "wroclaw" to VoivodeshipId.DOLNOSLASKIE,
        "walbrzych" to VoivodeshipId.DOLNOSLASKIE,
        "legnica" to VoivodeshipId.DOLNOSLASKIE,
        "poznan" to VoivodeshipId.WIELKOPOLSKIE,
        "kalisz" to VoivodeshipId.WIELKOPOLSKIE,
        "konin" to VoivodeshipId.WIELKOPOLSKIE,
        "gdansk" to VoivodeshipId.POMORSKIE,
        "gdynia" to VoivodeshipId.POMORSKIE,
        "sopot" to VoivodeshipId.POMORSKIE,
        "slupsk" to VoivodeshipId.POMORSKIE,
        "szczecin" to VoivodeshipId.ZACHODNIOPOMORSKIE,
        "koszalin" to VoivodeshipId.ZACHODNIOPOMORSKIE,
        "bydgoszcz" to VoivodeshipId.KUJAWSKO_POMORSKIE,
        "torun" to VoivodeshipId.KUJAWSKO_POMORSKIE,
        "lublin" to VoivodeshipId.LUBELSKIE,
        "bialystok" to VoivodeshipId.PODLASKIE,
        "katowice" to VoivodeshipId.SLASKIE,
        "gliwice" to VoivodeshipId.SLASKIE,
        "czestochowa" to VoivodeshipId.SLASKIE,
        "bielsko" to VoivodeshipId.SLASKIE,
        "rzeszow" to VoivodeshipId.PODKARPACKIE,
        "jaslo" to VoivodeshipId.PODKARPACKIE,
        "kielce" to VoivodeshipId.SWIETOKRZYSKIE,
        "olsztyn" to VoivodeshipId.WARMINSKO_MAZURSKIE,
        "elblag" to VoivodeshipId.WARMINSKO_MAZURSKIE,
        "opole" to VoivodeshipId.OPOLSKIE,
        "zielona gora" to VoivodeshipId.LUBUSKIE,
        "gorzow wielkopolski" to VoivodeshipId.LUBUSKIE
    )

    fun normalizePl(s: String): String {
        val lower = s.lowercase(Locale.ROOT).trim().replace('ł', 'l')
        val norm = Normalizer.normalize(lower, Normalizer.Form.NFD)
        return norm.replace(Regex("[\\u0300-\\u036f]"), "").replace(Regex("\\s+"), " ")
    }

    fun toVoivodeshipId(raw: String?): VoivodeshipId? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        RSO_ID_TO_ID[trimmed]?.let { return it }

        val norm = normalizePl(trimmed).replace(Regex("\\s*-\\s*"), "-")
        if (SLUG_SET.contains(norm)) return VoivodeshipId.fromWire(norm)

        for (v in PolandMapData.VOIVODESHIPS) {
            if (normalizePl(v.name) == norm || v.id.wire == norm) return v.id
        }

        for ((plKey, aliases) in WeatherConstants.REGION_ALIASES) {
            val plSlug = normalizePl(plKey).replace(Regex("\\s*-\\s*"), "-")
            if (norm == plSlug || aliases.any { normalizePl(it) == norm || norm.contains(normalizePl(it)) }) {
                if (SLUG_SET.contains(plSlug)) return VoivodeshipId.fromWire(plSlug)
            }
        }
        return null
    }

    private val CITY_POWIAT_TERYT_FALLBACK: Map<String, String> = mapOf(
        "warszawa" to "1465",
        "warsaw" to "1465",
        "krakow" to "1261",
        "cracow" to "1261",
        "lodz" to "1061",
        "wroclaw" to "0264",
        "poznan" to "3064",
        "gdansk" to "2261",
        "gdynia" to "2262",
        "sopot" to "2264",
        "szczecin" to "3262",
        "bydgoszcz" to "0461",
        "torun" to "0463",
        "lublin" to "0663",
        "bialystok" to "2061",
        "katowice" to "2469",
        "gliwice" to "2466",
        "czestochowa" to "2464",
        "bielsko biala" to "2461",
        "bielsko-biala" to "2461",
        "rzeszow" to "1863",
        "kielce" to "2661",
        "olsztyn" to "2862",
        "elblag" to "2861",
        "opole" to "1661",
        "zielona gora" to "0862",
        "gorzow wielkopolski" to "0861",
        "radom" to "1463",
        "plock" to "1462",
        "tarnow" to "1263",
        "zakopane" to "1217",
        "tatrzanski" to "1217",
        "piaseczno" to "1418",
        "piaseczynski" to "1418",
        "walbrzych" to "0265",
        "legnica" to "0262",
        "kalisz" to "3061",
        "konin" to "3062",
        "slupsk" to "2263",
        "koszalin" to "3261",
        "jaslo" to "1805"
    )

    fun resolveLocationVoivodeship(location: WeatherLocation?): VoivodeshipId? {
        if (location == null) return null
        val countryNorm = normalizePl(location.country)
        if (countryNorm.isNotBlank() && !countryNorm.contains("poland") && !countryNorm.contains("polska")) {
            return null
        }
        val explicitTeryt = location.terytPowiat.trim().filter { it.isDigit() }
        if (explicitTeryt.length >= 2) {
            TERYT_TO_ID[explicitTeryt.substring(0, 2)]?.let { return it }
        }
        if (location.lat != null && location.lon != null) {
            val byCoords = PolandMapData.findVoivodeshipByLatLon(location.lat, location.lon)
            if (byCoords != null) return byCoords
        }
        toVoivodeshipId(location.region)?.let { return it }

        val cityNorm = normalizePl(location.name)
        for ((city, vId) in CITY_VOIVODESHIP_FALLBACK) {
            if (cityNorm == city || cityNorm.contains(city)) return vId
        }
        return null
    }

    fun resolveLocationPowiatTeryt(location: WeatherLocation?): String? {
        if (location == null) return null
        val explicit = location.terytPowiat.trim().filter { it.isDigit() }
        if (explicit.length >= 4) return explicit.substring(0, 4)
        val countyNorm = cleanPowiatLabel(location.county)
        if (countyNorm.isNotBlank()) {
            CITY_POWIAT_TERYT_FALLBACK[countyNorm]?.let { return it }
        }
        val cityNorm = cleanPowiatLabel(location.name)
        if (cityNorm.isNotBlank()) {
            CITY_POWIAT_TERYT_FALLBACK[cityNorm]?.let { return it }
        }
        return null
    }

    private fun cleanPowiatLabel(raw: String): String {
        return normalizePl(raw)
            .replace(Regex("\\b(powiat|pow\\.|miasto na prawach powiatu|miasto|m\\.|gmina|gm\\.)\\b"), " ")
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripPolishEnding(word: String): String {
        if (word.length <= 4) return word
        val suffixes = listOf("skiego", "skiej", "skim", "iego", "emu", "ami", "ach", "ska", "ski", "ego", "ym", "im", "om", "ie", "u", "a", "e", "y", "i")
        for (sfx in suffixes) {
            if (word.endsWith(sfx) && word.length - sfx.length >= 4) {
                return word.dropLast(sfx.length)
            }
        }
        return word
    }

    private fun powiatTokenMatches(token: String, candidate: String): Boolean {
        val a = cleanPowiatLabel(token)
        val b = cleanPowiatLabel(candidate)
        if (a.length < 3 || b.length < 3) return false
        if (a == b) return true
        if ((a.length >= 4 && b.contains(a)) || (b.length >= 4 && a.contains(b))) return true
        val wordsA = a.split(' ', '-').filter { it.length >= 3 }.map { stripPolishEnding(it) }
        val wordsB = b.split(' ', '-').filter { it.length >= 3 }.map { stripPolishEnding(it) }
        if (wordsA.isEmpty() || wordsB.isEmpty()) return false
        return wordsA == wordsB || (wordsA.size == 1 && wordsB.size == 1 && wordsA[0] == wordsB[0])
    }

    private val PROVINCE_NAMES_NORM: Set<String> by lazy {
        PolandMapData.VOIVODESHIPS.flatMap { listOf(normalizePl(it.name), normalizePl(it.displayName), it.id.wire) }.toSet()
    }

    private fun extractPowiatNamesFromRso(
        locationName: String,
        title: String,
        shortcut: String,
        content: String
    ): List<String> {
        val out = linkedSetOf<String>()
        val locNorm = normalizePl(locationName)
        if (locNorm.isNotBlank() &&
            !locNorm.contains("cale wojewodztwo") &&
            !locNorm.contains("caly kraj") &&
            !locNorm.contains("wszystkie powiaty")
        ) {
            locNorm.split(Regex("[,;/|]+")).forEach { part ->
                val cleaned = cleanPowiatLabel(part)
                if (cleaned.length >= 3 && cleaned !in PROVINCE_NAMES_NORM && cleaned != "polska") {
                    out.add(cleaned)
                }
            }
        }

        val combinedText = normalizePl("$title $shortcut $content")
        val regexes = listOf(
            Regex("\\bw\\s+powiecie\\s+([a-z0-9-]+(?:\\s+[a-z0-9-]+)?)"),
            Regex("\\bdla\\s+powiatu\\s+([a-z0-9-]+(?:\\s+[a-z0-9-]+)?)"),
            Regex("\\bpowiat(?:y|ow|ach)?\\s*[:\\-]\\s*([a-z0-9,\\s-]+?)(?:\\.|$)")
        )
        for (rx in regexes) {
            rx.findAll(combinedText).forEach { m ->
                val rawGroup = m.groupValues.getOrNull(1).orEmpty()
                rawGroup.split(Regex("[,;]|\\bi\\b|\\boraz\\b")).forEach { seg ->
                    val cleaned = cleanPowiatLabel(seg)
                    if (cleaned.length >= 3 &&
                        cleaned !in PROVINCE_NAMES_NORM &&
                        !cleaned.contains("wszystk") &&
                        !cleaned.contains("cal")
                    ) {
                        out.add(cleaned)
                    }
                }
            }
        }
        return out.toList()
    }

    fun alertMatchesLocation(alert: RegionalAlert, location: WeatherLocation?): Boolean {
        val province = resolveLocationVoivodeship(location) ?: return false
        if (province !in alert.provinces) return false

        val hasTerytFilter = alert.terytPowiats.isNotEmpty()
        val hasNameFilter = alert.powiatNames.isNotEmpty()
        if (!hasTerytFilter && !hasNameFilter) return true

        val locTeryt = resolveLocationPowiatTeryt(location)
        if (hasTerytFilter) {
            if (!locTeryt.isNullOrBlank()) {
                return locTeryt in alert.terytPowiats
            }
        }

        if (hasNameFilter) {
            val candidates = listOfNotNull(
                location?.county?.takeIf { it.isNotBlank() },
                location?.name?.takeIf { it.isNotBlank() }
            )
            if (candidates.isNotEmpty()) {
                return alert.powiatNames.any { pName ->
                    candidates.any { cand -> powiatTokenMatches(pName, cand) }
                }
            }
        }

        return true
    }

    fun filterAlertsForLocation(
        alerts: List<RegionalAlert>,
        location: WeatherLocation?
    ): List<RegionalAlert> {
        if (location == null) return emptyList()
        return alerts.filter { alertMatchesLocation(it, location) }
    }

    fun resolveAlertsForLocation(
        alerts: List<RegionalAlert>,
        location: WeatherLocation?,
        nowMs: Long = System.currentTimeMillis()
    ): List<RegionalAlert> {
        val locProvince = resolveLocationVoivodeship(location) ?: return emptyList()
        val matched = filterAlertsForLocation(alerts, location)
        if (matched.isEmpty()) return emptyList()
        return resolveRegionalAlerts(matched, nowMs, collapseProvinceScopeForLocation = locProvince)
    }

    private val DATE_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd"
    )

    fun parsePlDateTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim()
        if (clean.startsWith("9999-")) return null
        for (pattern in DATE_PATTERNS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = if (pattern.endsWith("'Z'")) TimeZone.getTimeZone("UTC") else TimeZone.getTimeZone("Europe/Warsaw")
                }
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun isNotExpired(validTo: String?): Boolean {
        if (validTo.isNullOrBlank() || validTo.startsWith("9999-")) return true
        val ts = parsePlDateTime(validTo) ?: return true
        return ts >= System.currentTimeMillis()
    }

    fun isSecurityAllClear(alert: RegionalAlert): Boolean {
        return Regex("zakonczen|zakonczyl|odwolan|koniec alarmu")
            .containsMatchIn(normalizePl("${alert.title} ${alert.shortcut}"))
    }

    fun isRcbAlert(alert: RegionalAlert): Boolean =
        alert.isRsoAlarm || alert.category == RegionalAlertCategory.SECURITY

    fun isActiveRcbAlarm(alert: RegionalAlert, nowMs: Long = System.currentTimeMillis()): Boolean =
        isRcbAlert(alert) && !isSecurityAllClear(alert) && isNoticeCurrent(alert, nowMs)

    fun stripRedundantRcbPrefix(title: String): String =
        title.replace(Regex("^\\s*(?:alert\\s+rcb|komunikat\\s+rcb)\\s*[:\\-–·]?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()

    /** Łączy listę alertów meteo/powietrznych z aktywnymi alertami RCB/bezpieczeństwa z listy komunikatów. */
    fun mergeAlertsAndRcbNotices(
        rsoAlerts: List<RegionalAlert>,
        rsoNotices: List<RegionalAlert>,
        nowMs: Long = System.currentTimeMillis()
    ): List<RegionalAlert> {
        if (rsoNotices.isEmpty()) return rsoAlerts
        val rcbFromNotices = rsoNotices.filter { isActiveRcbAlarm(it, nowMs) }
        if (rcbFromNotices.isEmpty()) return rsoAlerts
        return (rcbFromNotices + rsoAlerts).distinctBy { it.id }
    }

    fun isNoticeCurrent(alert: RegionalAlert, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (alert.validTo.isBlank() || alert.validTo.startsWith("9999-")) return true
        val ts = parsePlDateTime(alert.validTo)
        return ts == null || ts >= nowMs
    }

    fun isAlertOngoing(alert: RegionalAlert, nowMs: Long = System.currentTimeMillis()): Boolean {
        val fromTs = parsePlDateTime(alert.validFrom)
        val toTs = parsePlDateTime(alert.validTo)
        val started = fromTs == null || fromTs <= nowMs
        val notEnded = toTs == null || toTs >= nowMs
        return started && notEnded
    }

    private fun normalizePhenomenonKey(title: String): String {
        return normalizePl(title)
            .replace(Regex("/\\s*[123]\\b"), "")
            .replace(Regex("\\bstopnia\\b"), "")
            .replace(Regex("\\b[123]\\."), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private data class ClassifiedRso(
        val category: RegionalAlertCategory,
        val severity: RegionalAlertSeverity,
        val degree: Int?
    )

    private fun classifyRsoItem(item: RawRsoNewsItem): ClassifiedRso {
        val hay = normalizePl("${item.title} ${item.shortcut} ${item.content}")
        val degree: Int? = when {
            hay.contains("trzeciego stopnia") ||
                Regex("\\b(3\\s*(stopni|°)|iii\\s*stopni|/3\\b|czerwon[ey])", RegexOption.IGNORE_CASE).containsMatchIn(hay) ||
                hay.contains("3°") -> 3
            hay.contains("drugiego stopnia") ||
                Regex("\\b(2\\s*(stopni|°)|ii\\s*stopni|/2\\b|pomaranczow[ey])", RegexOption.IGNORE_CASE).containsMatchIn(hay) ||
                hay.contains("2°") -> 2
            hay.contains("pierwszego stopnia") ||
                Regex("\\b(1\\s*(stopni|°)|i\\s*stopni|/1\\b|zolt[ey])", RegexOption.IGNORE_CASE).containsMatchIn(hay) ||
                hay.contains("1°") -> 1
            else -> null
        }

        val isSecurity = Regex(
            "\\b(atak\\w*\\s+(powietrzn|rakiet|dron|lotnicz|zbrojn)|alarm\\w*\\s+powietrzn|przestrzen\\w*\\s+powietrzn|naruszeni\\w+\\s+(polskiej\\s+)?(przestrzeni|granic)|poderwan\\w+|mysliw\\w+|lotnictw\\w+|rakiet\\w+|dron(y|ow|ami|em|a)?\\b|schron\\w*|zagrozeni\\w+\\s+atak\\w*|ostrzezeni\\w+\\s+(przed\\s+)?atak\\w*)"
        ).containsMatchIn(hay)

        val mentionsWater = Regex("\\b(wod[aeyu]|wodoci|kranow|studn)").containsMatchIn(hay)
        val mentionsAir = hay.contains("pm10") || hay.contains("pm2") || hay.contains("smog") || hay.contains("powietrz")

        val category = when {
            isSecurity -> RegionalAlertCategory.SECURITY
            mentionsAir || (hay.contains("zanieczyszczeni") && !mentionsWater) -> RegionalAlertCategory.AIR
            mentionsWater && (hay.contains("spozyci") || hay.contains("zdatn") || hay.contains("przydatnosc") || hay.contains("wodociag")) -> RegionalAlertCategory.WATER
            item.riverName.isNotBlank() || hay.contains("stany wod") || hay.contains("hydrolog") || hay.contains("rzek") || hay.contains("wezbran") -> RegionalAlertCategory.HYDRO
            hay.contains("imgw") || hay.contains("opady") || hay.contains("mroz") || hay.contains("wiatr") ||
                hay.contains("burz") || hay.contains("mgly") || hay.contains("oblodz") || hay.contains("upal") ||
                hay.contains("snieg") || hay.contains("przymrozk") -> RegionalAlertCategory.METEO
            hay.contains("drog") || hay.contains("granic") || hay.contains("utrudnien") || hay.contains("kolejk") -> RegionalAlertCategory.ROAD
            else -> RegionalAlertCategory.GENERAL
        }

        val isAllClear = Regex("zakonczen|zakonczyl|odwolan|koniec alarmu")
            .containsMatchIn(normalizePl("${item.title} ${item.shortcut}"))
        val isRcb = item.rsoAlarm == "1" || category == RegionalAlertCategory.SECURITY

        val severity = when {
            isRcb && isAllClear -> RegionalAlertSeverity.INFO
            // Każdy aktywny alert RCB / bezpieczeństwa ma najwyższy priorytet ostrzeżenia.
            isRcb -> RegionalAlertSeverity.HIGH
            degree == 3 -> RegionalAlertSeverity.HIGH
            degree == 2 -> RegionalAlertSeverity.MEDIUM
            degree == 1 || category == RegionalAlertCategory.METEO || category == RegionalAlertCategory.AIR -> RegionalAlertSeverity.LOW
            else -> RegionalAlertSeverity.INFO
        }

        return ClassifiedRso(category, severity, degree)
    }

    private fun parseRsoPayload(newses: List<RawRsoNewsItem>): List<RegionalAlert> {
        val out = mutableListOf<RegionalAlert>()
        for (item in newses) {
            if (!isNotExpired(item.validTo)) continue
            val provSet = linkedSetOf<VoivodeshipId>()
            for (p in item.provinces) {
                val id = toVoivodeshipId(p.slugName) ?: toVoivodeshipId(p.name) ?: toVoivodeshipId(p.id)
                if (id != null) provSet.add(id)
            }
            if (provSet.isEmpty()) continue
            val (category, severity, degree) = classifyRsoItem(item)
            val powiatNames = extractPowiatNamesFromRso(
                locationName = item.locationName,
                title = item.title,
                shortcut = item.shortcut,
                content = item.content
            )
            out.add(
                RegionalAlert(
                    id = "rso-${item.id}",
                    source = "RSO",
                    category = category,
                    title = item.title.ifBlank { "Komunikat RSO" }.trim(),
                    shortcut = item.shortcut.trim(),
                    content = item.content.replace("\r\n", "\n").trim(),
                    severity = severity,
                    degree = degree,
                    isRsoAlarm = item.rsoAlarm == "1",
                    provinces = provSet.toList(),
                    validFrom = item.validFrom,
                    validTo = item.validTo,
                    riverName = item.riverName.takeIf { it.isNotBlank() },
                    locationName = item.locationName.takeIf { it.isNotBlank() },
                    powiatNames = powiatNames
                )
            )
        }
        return out
    }

    private fun fetchRsoFeedSync(): List<RawRsoNewsItem>? {
        val now = System.currentTimeMillis()
        cachedRsoRaw?.let { cached ->
            if (now - cachedRsoTimestamp < CACHE_TTL_MS) return cached
        }
        return try {
            val req = Request.Builder()
                .url(RSO_FEED_URL)
                .header("User-Agent", "MeteoRun-Android/2.0")
                .build()
            val body = WeatherNetworkService.httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()
            } ?: return null

            val root = JSONObject(body)
            val newsesArr = root.optJSONArray("newses") ?: return null
            val list = buildList {
                for (i in 0 until newsesArr.length()) {
                    val obj = newsesArr.optJSONObject(i) ?: continue
                    val provList = mutableListOf<RawRsoProvince>()
                    val rawProvArr = obj.optJSONArray("provinces")
                    if (rawProvArr != null) {
                        for (j in 0 until rawProvArr.length()) {
                            rawProvArr.optJSONObject(j)?.let { p ->
                                provList.add(
                                    RawRsoProvince(
                                        id = p.optString("id"),
                                        name = p.optString("name"),
                                        slugName = p.optString("slug_name")
                                    )
                                )
                            }
                        }
                    } else {
                        obj.optJSONObject("provinces")?.let { provMap ->
                            val keys = provMap.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                provMap.optJSONObject(k)?.let { p ->
                                    provList.add(
                                        RawRsoProvince(
                                            id = p.optString("id"),
                                            name = p.optString("name"),
                                            slugName = p.optString("slug_name")
                                        )
                                    )
                                }
                            }
                        }
                    }
                    add(
                        RawRsoNewsItem(
                            id = obj.opt("id")?.toString().orEmpty(),
                            title = obj.optString("title"),
                            shortcut = obj.optString("shortcut"),
                            content = obj.optString("content"),
                            rsoAlarm = obj.opt("rso_alarm")?.toString() ?: "0",
                            validFrom = obj.optString("valid_from"),
                            validTo = obj.optString("valid_to"),
                            riverName = obj.optString("river_name"),
                            locationName = obj.optString("location_name"),
                            provinces = provList
                        )
                    )
                }
            }
            cachedRsoRaw = list
            cachedRsoTimestamp = now
            list
        } catch (_: Exception) {
            null
        }
    }

    private fun optCleanString(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        val raw = obj.optString(key, "").trim()
        return if (raw.equals("null", ignoreCase = true)) "" else raw
    }

    internal fun parseImgwMeteoJson(
        rawBody: String?,
        httpCode: Int = 200,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<List<RegionalAlert>, Boolean> {
        val trimmed = rawBody?.trim().orEmpty()
        if (httpCode == 404) {
            // IMGW returns 404 / "Brak danych" when no active meteorological warnings exist
            if (trimmed.isEmpty() || trimmed.contains("brak", ignoreCase = true) || trimmed.startsWith("{")) {
                return emptyList<RegionalAlert>() to true
            }
            return emptyList<RegionalAlert>() to false
        }
        if (httpCode !in 200..299 || trimmed.isEmpty()) {
            return emptyList<RegionalAlert>() to false
        }
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: return emptyList<RegionalAlert>() to false
            val statusFalse = obj.has("status") && !obj.optBoolean("status", true)
            val msg = optCleanString(obj, "message").lowercase(Locale.ROOT)
            if (statusFalse || msg.contains("brak")) {
                return emptyList<RegionalAlert>() to true
            }
            val nestedArr = obj.optJSONArray("data") ?: obj.optJSONArray("warnings")
                ?: return emptyList<RegionalAlert>() to true
            return parseImgwMeteoArray(nestedArr, nowMs) to true
        }
        val arr = runCatching { JSONArray(trimmed) }.getOrNull()
            ?: return emptyList<RegionalAlert>() to false
        return parseImgwMeteoArray(arr, nowMs) to true
    }

    private fun parseImgwMeteoArray(arr: JSONArray, nowMs: Long): List<RegionalAlert> {
        val meteo = mutableListOf<RegionalAlert>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val validTo = optCleanString(item, "obowiazuje_do")
            if (validTo.isNotBlank() && !validTo.startsWith("9999-")) {
                val toTs = parsePlDateTime(validTo)
                if (toTs != null && toTs < nowMs) continue
            }
            val terytArr = item.optJSONArray("teryt") ?: continue
            val provSet = linkedSetOf<VoivodeshipId>()
            val powiatSet = linkedSetOf<String>()
            for (tIdx in 0 until terytArr.length()) {
                val tStr = terytArr.optString(tIdx).trim().filter { it.isDigit() }
                if (tStr.length >= 2) {
                    TERYT_TO_ID[tStr.substring(0, 2)]?.let { provSet.add(it) }
                }
                if (tStr.length >= 4) {
                    powiatSet.add(tStr.substring(0, 4))
                }
            }
            if (provSet.isEmpty()) continue
            val degRaw = optCleanString(item, "stopien").toIntOrNull()
                ?: item.optInt("stopien", 1)
            val deg = degRaw.coerceIn(1, 3)
            val severity = when {
                deg >= 3 -> RegionalAlertSeverity.HIGH
                deg == 2 -> RegionalAlertSeverity.MEDIUM
                else -> RegionalAlertSeverity.LOW
            }
            val prob = optCleanString(item, "prawdopodobienstwo").takeIf { it.isNotBlank() }
            val tresc = optCleanString(item, "tresc").takeIf { it.isNotBlank() }
            val kom = optCleanString(item, "komentarz").takeIf { it.isNotBlank() && !it.equals("Brak.", ignoreCase = true) && !it.equals("Brak", ignoreCase = true) }
            val title = optCleanString(item, "nazwa_zdarzenia").ifBlank { "Ostrzeżenie IMGW" }
            val validFrom = optCleanString(item, "obowiazuje_od")
            val office = optCleanString(item, "biuro").takeIf { it.isNotBlank() }
            val rawId = optCleanString(item, "id").ifBlank { "${i}_${title.hashCode()}" }

            meteo.add(
                RegionalAlert(
                    id = "imgw-m-$rawId",
                    source = "IMGW-Meteo",
                    category = RegionalAlertCategory.METEO,
                    title = title,
                    shortcut = "IMGW-PIB · Ostrzeżenie $deg. stopnia${if (prob != null) " ($prob%)" else ""}",
                    content = listOfNotNull(tresc, kom).joinToString("\n"),
                    severity = severity,
                    degree = deg,
                    provinces = provSet.toList(),
                    validFrom = validFrom,
                    validTo = validTo,
                    probability = prob,
                    office = office,
                    terytPowiats = powiatSet.toList()
                )
            )
        }
        return meteo
    }

    internal fun parseImgwHydroJson(
        rawBody: String?,
        httpCode: Int = 200,
        nowMs: Long = System.currentTimeMillis()
    ): List<RegionalAlert> {
        val trimmed = rawBody?.trim().orEmpty()
        if (httpCode == 404 || httpCode !in 200..299 || trimmed.isEmpty() || trimmed.startsWith("{")) {
            return emptyList()
        }
        val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        val hydro = mutableListOf<RegionalAlert>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val validTo = optCleanString(item, "data_do")
            if (validTo.isNotBlank() && !validTo.startsWith("9999-")) {
                val toTs = parsePlDateTime(validTo)
                if (toTs != null && toTs < nowMs) continue
            }
            val obszaryArr = item.optJSONArray("obszary") ?: continue
            val provSet = linkedSetOf<VoivodeshipId>()
            val areaDescs = mutableListOf<String>()
            for (oIdx in 0 until obszaryArr.length()) {
                val obs = obszaryArr.optJSONObject(oIdx) ?: continue
                toVoivodeshipId(optCleanString(obs, "wojewodztwo"))?.let { provSet.add(it) }
                val opis = optCleanString(obs, "opis")
                if (opis.isNotBlank()) areaDescs.add(opis)
            }
            if (provSet.isEmpty()) continue

            val degInt = optCleanString(item, "stopień").ifBlank { optCleanString(item, "stopien") }.toIntOrNull()
            val deg = degInt?.takeIf { it in 1..3 }
            val severity = when (deg) {
                3 -> RegionalAlertSeverity.HIGH
                2 -> RegionalAlertSeverity.MEDIUM
                1 -> RegionalAlertSeverity.LOW
                else -> RegionalAlertSeverity.INFO
            }
            val title = optCleanString(item, "zdarzenie").ifBlank { "Ostrzeżenie hydrologiczne IMGW" }
            val prob = optCleanString(item, "prawdopodobienstwo").takeIf { it.isNotBlank() }
            val przebieg = optCleanString(item, "przebieg").takeIf { it.isNotBlank() }
            val kom = optCleanString(item, "komentarz").takeIf { it.isNotBlank() && !it.equals("Brak.", ignoreCase = true) }
            val numer = optCleanString(item, "numer").ifBlank { "$i" }
            val validFrom = optCleanString(item, "data_od")
            val office = optCleanString(item, "biuro").takeIf { it.isNotBlank() }
            val areaSummary = areaDescs.distinct().take(2).joinToString(" · ")

            hydro.add(
                RegionalAlert(
                    id = "imgw-h-$numer-${title.hashCode()}",
                    source = "IMGW-Hydro",
                    category = RegionalAlertCategory.HYDRO,
                    title = title,
                    shortcut = areaSummary.ifBlank {
                        "IMGW-PIB Hydro${if (deg != null) " · $deg. stopień" else ""}"
                    },
                    content = listOfNotNull(
                        przebieg,
                        kom,
                        if (areaDescs.isNotEmpty()) "Obszar: ${areaDescs.distinct().joinToString("; ")}" else null
                    ).joinToString("\n"),
                    severity = severity,
                    degree = deg,
                    provinces = provSet.toList(),
                    validFrom = validFrom,
                    validTo = validTo,
                    probability = prob,
                    office = office,
                    locationName = areaSummary.takeIf { it.isNotBlank() }
                )
            )
        }
        return hydro
    }

    private fun fetchImgwMeteoFeedSync(): Pair<List<RegionalAlert>, Boolean> {
        val now = System.currentTimeMillis()
        cachedImgwMeteo?.let { cached ->
            if (now - cachedImgwMeteoTimestamp < CACHE_TTL_MS) return cached to true
        }
        repeat(2) { attempt ->
            try {
                val req = Request.Builder()
                    .url(IMGW_METEO_URL)
                    .header("User-Agent", "MeteoRun-Android/2.0")
                    .header("Accept", "application/json")
                    .build()
                val (code, body) = imgwHttpClient.newCall(req).execute().use { res ->
                    res.code to res.body?.string()
                }
                val parsed = parseImgwMeteoJson(body, code, now)
                if (parsed.second) {
                    cachedImgwMeteo = parsed.first
                    cachedImgwMeteoTimestamp = now
                    return parsed
                }
            } catch (_: Exception) {
            }
            if (attempt == 0) {
                runCatching { Thread.sleep(350L) }
            }
        }
        cachedImgwMeteo?.let { stale ->
            return stale to false
        }
        return emptyList<RegionalAlert>() to false
    }

    private fun fetchImgwHydroFeedSync(): List<RegionalAlert> {
        val now = System.currentTimeMillis()
        cachedImgwHydro?.let { cached ->
            if (now - cachedImgwHydroTimestamp < CACHE_TTL_MS) return cached
        }
        return try {
            val req = Request.Builder()
                .url(IMGW_HYDRO_URL)
                .header("User-Agent", "MeteoRun-Android/2.0")
                .header("Accept", "application/json")
                .build()
            val (code, body) = imgwHttpClient.newCall(req).execute().use { res ->
                res.code to res.body?.string()
            }
            val parsed = parseImgwHydroJson(body, code, now)
            if (code in 200..299 || code == 404) {
                cachedImgwHydro = parsed
                cachedImgwHydroTimestamp = now
            }
            parsed
        } catch (_: Exception) {
            cachedImgwHydro.orEmpty()
        }
    }

    private fun mergeAlerts(rsoAlerts: List<RegionalAlert>, imgwAlerts: List<RegionalAlert>): List<RegionalAlert> {
        val merged = mutableListOf<RegionalAlert>()
        val coveredRsoKeys = mutableSetOf<String>()

        for (imgw in imgwAlerts) {
            val titleNorm = normalizePl(imgw.title)
            var matchedRso = false
            var matchedRsoAlarm = false
            for (rso in rsoAlerts) {
                val rsoTitleNorm = normalizePl(rso.title)
                val sharesTitle = rsoTitleNorm.contains(titleNorm) || titleNorm.contains(rsoTitleNorm)
                val isImgwCopy = normalizePl(rso.shortcut).contains("imgw") || rso.category == RegionalAlertCategory.METEO
                val sharesProvince = rso.provinces.any { it in imgw.provinces }
                if (sharesTitle && isImgwCopy && sharesProvince) {
                    matchedRso = true
                    for (p in rso.provinces) {
                        if (p in imgw.provinces) coveredRsoKeys.add("${rso.id}::${p.wire}")
                    }
                    if (rso.isRsoAlarm) matchedRsoAlarm = true
                }
            }
            val isMergedRcb = matchedRsoAlarm || imgw.isRsoAlarm
            merged.add(
                imgw.copy(
                    source = if (matchedRso) "RSO + IMGW" else imgw.source,
                    isRsoAlarm = isMergedRcb,
                    severity = if (isMergedRcb && !isSecurityAllClear(imgw)) RegionalAlertSeverity.HIGH else imgw.severity
                )
            )
        }

        for (rso in rsoAlerts) {
            val remaining = rso.provinces.filter { !coveredRsoKeys.contains("${rso.id}::${it.wire}") }
            if (remaining.isNotEmpty()) {
                merged.add(rso.copy(provinces = remaining))
            }
        }
        return merged
    }

    private fun dedupScopeKey(
        alert: RegionalAlert,
        province: VoivodeshipId,
        collapseProvinceScope: Boolean
    ): String {
        if (collapseProvinceScope) return province.wire
        val terytPrefix = PolandMapData.VOIVODESHIP_BY_ID[province]?.terytPrefix
        val provTeryts = if (terytPrefix != null) {
            alert.terytPowiats.filter { it.startsWith(terytPrefix) }.sorted()
        } else {
            alert.terytPowiats.sorted()
        }
        val names = alert.powiatNames.sorted()
        if (provTeryts.isEmpty() && names.isEmpty()) return "${province.wire}:all"
        return "${province.wire}:p=${provTeryts.joinToString(",")}:n=${names.joinToString(",")}"
    }

    fun resolveRegionalAlerts(
        alerts: List<RegionalAlert>,
        nowMs: Long = System.currentTimeMillis(),
        collapseProvinceScopeForLocation: VoivodeshipId? = null
    ): List<RegionalAlert> {
        val activeOrUpcoming = alerts.filter { alert ->
            if (alert.validTo.isBlank() || alert.validTo.startsWith("9999-")) return@filter true
            val ts = parsePlDateTime(alert.validTo)
            ts == null || ts >= nowMs
        }

        val winnerByKey = mutableMapOf<String, RegionalAlert>()
        fun pickBetter(curr: RegionalAlert, cand: RegionalAlert): RegionalAlert {
            val currRcb = isActiveRcbAlarm(curr, nowMs)
            val candRcb = isActiveRcbAlarm(cand, nowMs)
            if (currRcb != candRcb) return if (candRcb) cand else curr
            val currOn = isAlertOngoing(curr, nowMs)
            val candOn = isAlertOngoing(cand, nowMs)
            if (currOn != candOn) return if (candOn) cand else curr
            if (currOn && candOn) {
                val sevDiff = cand.severity.rank - curr.severity.rank
                if (sevDiff != 0) return if (sevDiff > 0) cand else curr
                val currEnd = parsePlDateTime(curr.validTo) ?: Long.MAX_VALUE
                val candEnd = parsePlDateTime(cand.validTo) ?: Long.MAX_VALUE
                if (candEnd != currEnd) return if (candEnd < currEnd) cand else curr
                return if (cand.source.contains("IMGW") && !curr.source.contains("IMGW")) cand else curr
            }
            val currStart = parsePlDateTime(curr.validFrom) ?: Long.MAX_VALUE
            val candStart = parsePlDateTime(cand.validFrom) ?: Long.MAX_VALUE
            if (candStart != currStart) return if (candStart < currStart) cand else curr
            val rankDiff = cand.severity.rank - curr.severity.rank
            if (rankDiff != 0) return if (rankDiff > 0) cand else curr
            return curr
        }

        for (alert in activeOrUpcoming) {
            val phenom = normalizePhenomenonKey(alert.title)
            for (p in alert.provinces) {
                val scope = dedupScopeKey(alert, p, collapseProvinceScopeForLocation == p)
                val key = "$scope::$phenom"
                val existing = winnerByKey[key]
                winnerByKey[key] = if (existing == null) alert else pickBetter(existing, alert)
            }
        }

        val deduped = mutableListOf<RegionalAlert>()
        for (alert in activeOrUpcoming) {
            val phenom = normalizePhenomenonKey(alert.title)
            val winningProvs = alert.provinces.filter { p ->
                val scope = dedupScopeKey(alert, p, collapseProvinceScopeForLocation == p)
                winnerByKey["$scope::$phenom"]?.id == alert.id
            }
            if (winningProvs.isNotEmpty()) {
                deduped.add(alert.copy(provinces = winningProvs))
            }
        }

        return deduped.sortedWith { a, b ->
            val aRcb = if (isActiveRcbAlarm(a, nowMs)) 1 else 0
            val bRcb = if (isActiveRcbAlarm(b, nowMs)) 1 else 0
            if (aRcb != bRcb) return@sortedWith bRcb - aRcb
            val aOn = if (isAlertOngoing(a, nowMs)) 1 else 0
            val bOn = if (isAlertOngoing(b, nowMs)) 1 else 0
            if (aOn != bOn) return@sortedWith bOn - aOn
            val sevDiff = b.severity.rank - a.severity.rank
            if (sevDiff != 0) return@sortedWith sevDiff
            val tA = parsePlDateTime(a.validFrom) ?: Long.MAX_VALUE
            val tB = parsePlDateTime(b.validFrom) ?: Long.MAX_VALUE
            tA.compareTo(tB)
        }
    }

    fun mergeWithFallbackState(
        prev: RegionalWarningsState,
        fetched: RegionalWarningsState,
        nowMs: Long = System.currentTimeMillis()
    ): RegionalWarningsState {
        if (fetched.rsoLoaded && fetched.imgwLoaded) return fetched

        val mergedAlerts = buildList {
            addAll(fetched.alerts.filter { isNoticeCurrent(it, nowMs) })
            if (!fetched.imgwLoaded) {
                val cachedImgw = prev.alerts.filter {
                    it.source.contains("IMGW", ignoreCase = true) && isNoticeCurrent(it, nowMs)
                }
                for (item in cachedImgw) {
                    if (none { it.id == item.id }) add(item)
                }
            }
            if (!fetched.rsoLoaded) {
                val cachedRso = prev.alerts.filter {
                    !it.source.contains("IMGW", ignoreCase = true) && isNoticeCurrent(it, nowMs)
                }
                for (item in cachedRso) {
                    if (none { it.id == item.id }) add(item)
                }
            }
        }

        val mergedNotices = buildList {
            addAll(fetched.notices.filter { isNoticeCurrent(it, nowMs) })
            if (!fetched.imgwLoaded) {
                val cachedHydro = prev.notices.filter {
                    it.source.contains("IMGW", ignoreCase = true) && isNoticeCurrent(it, nowMs)
                }
                for (item in cachedHydro) {
                    if (none { it.id == item.id }) add(item)
                }
            }
            if (!fetched.rsoLoaded) {
                val cachedRsoNotices = prev.notices.filter {
                    !it.source.contains("IMGW", ignoreCase = true) && isNoticeCurrent(it, nowMs)
                }
                for (item in cachedRsoNotices) {
                    if (none { it.id == item.id }) add(item)
                }
            }
        }

        val keepError = if (fetched.error != null && mergedAlerts.isEmpty() && mergedNotices.isEmpty()) fetched.error else null
        return fetched.copy(
            alerts = mergedAlerts,
            notices = mergedNotices,
            error = keepError,
            fetchedAt = fetched.fetchedAt ?: prev.fetchedAt
        )
    }

    suspend fun fetchRegionalWarnings(): RegionalWarningsState = withContext(Dispatchers.IO) {
        coroutineScope {
            val rsoDeferred = async { fetchRsoFeedSync() }
            val imgwDeferred = async { fetchImgwMeteoFeedSync() }
            val imgwHydroDeferred = async { fetchImgwHydroFeedSync() }
            val rsoRaw = rsoDeferred.await()
            val (imgwMeteo, imgwLoaded) = imgwDeferred.await()
            val imgwHydro = imgwHydroDeferred.await()

            val rsoParsed = if (rsoRaw != null) parseRsoPayload(rsoRaw) else emptyList()
            val isWarning: (RegionalAlert) -> Boolean = {
                it.category == RegionalAlertCategory.METEO || it.category == RegionalAlertCategory.AIR
            }
            val rsoAlerts = rsoParsed.filter(isWarning)
            val rsoNotices = rsoParsed.filter { !isWarning(it) }
            val combinedAlerts = mergeAlerts(rsoAlerts, imgwMeteo)
            val combinedNotices = (imgwHydro + rsoNotices)
            val rsoLoaded = rsoRaw != null
            val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())

            RegionalWarningsState(
                alerts = combinedAlerts,
                notices = combinedNotices,
                loading = false,
                fetchedAt = isoNow,
                rsoLoaded = rsoLoaded,
                imgwLoaded = imgwLoaded,
                error = if (!rsoLoaded && !imgwLoaded) "Nie udało się połączyć z RSO ani IMGW-PIB." else null
            )
        }
    }

    fun summarizeAlertsByProvince(alerts: List<RegionalAlert>): Map<VoivodeshipId, ProvinceAlertSummary> {
        val grouped = PolandMapData.VOIVODESHIPS.associate { it.id to mutableListOf<RegionalAlert>() }
        for (alert in alerts) {
            if (!isNotExpired(alert.validTo)) continue
            for (p in alert.provinces) {
                grouped[p]?.add(alert)
            }
        }
        return grouped.mapValues { (_, list) ->
            val hasActiveRcb = list.any { isActiveRcbAlarm(it) }
            val maxSev = if (hasActiveRcb) RegionalAlertSeverity.HIGH else list.maxByOrNull { it.severity.rank }?.severity
            ProvinceAlertSummary(count = list.size, maxSeverity = maxSev, alerts = list)
        }
    }

    fun formatAlertDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        if (raw.startsWith("9999-")) return "do odwołania"
        val ts = parsePlDateTime(raw) ?: return raw
        val fmt = SimpleDateFormat("dd.MM, HH:mm", Locale("pl", "PL")).apply {
            timeZone = TimeZone.getTimeZone("Europe/Warsaw")
        }
        return fmt.format(Date(ts))
    }
}
