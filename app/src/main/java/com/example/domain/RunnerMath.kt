package com.example.domain

import androidx.compose.ui.graphics.Color
import com.example.model.CustomHrZone
import com.example.model.DayNightPair
import com.example.model.HrZoneId
import com.example.model.RunType
import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import com.example.model.WeatherAlert
import com.example.model.WeatherApiResponse
import com.example.model.WeatherCondition
import com.example.model.WeatherConstants
import com.example.model.WeatherForecastDay
import com.example.model.WeatherHour
import com.example.model.WeatherLocation
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class PrecipLevel {
    NONE, DRIZZLE, RAIN_LIGHT, RAIN_MOD, RAIN_HEAVY, SNOW, SNOW_HEAVY, FREEZING, STORM, FOG, SMOG
}

data class DewPointAnalysis(
    val status: String,
    val tone: String, // good, ok, warn, bad
    val desc: String
)

data class GearRecommendation(
    val top: String,
    val bot: String,
    val acc: String
)

data class RunnerTip(
    val headline: String,
    val body: String,
    val recovery: String
)

data class BestRunningWindow(
    val badge: String,
    val text: String
)

enum class EffortSource { RACE, PB, VO2, LOG, PROFILE }

data class BestEffort(
    val distKm: Double,
    val sec: Int,
    val source: EffortSource,
    val label: String? = null
)

data class TrainingZoneItem(
    val id: HrZoneId,
    val name: String,
    val pctLabel: String,
    val hrMin: Int,
    val hrMax: Int,
    val paceLabel: String,
    val barColor: Color,
    val purpose: String,
    val isCustom: Boolean
)

data class WindAnalysis(
    val degree: Int,
    val cardinal: String,
    val directionNamePl: String,
    val oppositeCardinal: String,
    val gustDiff: Int,
    val statusLabel: String,
    val advice: String
)

data class AirQualityAssessment(
    val label: String,
    val tone: String,
    val guidance: String,
    val pm25Note: String,
    val pm10Note: String
)

data class SmogWarningInfo(
    val level: Int, // 0..4
    val isElevated: Boolean,
    val qualityLabel: String,
    val titleStatus: String,
    val tone: String,
    val message: String,
    val pm10RefLabel: String,
    val surfaceStatus: String
)

data class HydrationPlan(
    val hourlyMl: Int,
    val totalMl: Int,
    val sodiumMg: Int,
    val carryAdvice: String,
    val intensityNote: String,
    val weatherImpactNote: String,
    val weatherFactors: List<String>
)

data class VisibilityAnalysis(
    val visLabel: String,
    val cloudLabel: String,
    val headlampLabel: String,
    val tone: String,
    val desc: String
)

data class MoonVisualInfo(
    val labelPl: String,
    val phaseFraction: Double, // 0.0 = New, 0.25 = First Quarter, 0.5 = Full, 0.75 = Last Quarter
    val illuminationPct: Int,
    val cycleDay: Int
)

data class PressureBiometAnalysis(
    val status: String,
    val tone: String
)

data class GoldenHourWindow(
    val dawnWindow: String,
    val duskWindow: String,
    val dayLengthLabel: String
)

data class SolarHorizonInfo(
    val sunriseLabel: String,
    val sunsetLabel: String,
    val solarNoonLabel: String,
    val dayLengthLabel: String,
    val nightLengthLabel: String,
    val remainingOrUntilLabel: String,
    val isDaytime: Boolean,
    val sunriseFrac: Float,
    val sunsetFrac: Float,
    val noonFrac: Float,
    val nowFrac: Float,
    val dayFraction: Float,
    val dayProgress: Float,
    val hasValidTimes: Boolean
) {
    /**
     * Normalized solar elevation at horizontal 24h fraction [xFrac] in 0..1.
     * Positive = above horizon [0..1] scaled by day length; negative = below horizon [-1..0].
     */
    fun solarElevationAt(xFrac: Float): Float {
        if (!hasValidTimes) return 0f
        val x = xFrac.coerceIn(0f, 1f)
        val halfSpan = ((sunsetFrac - sunriseFrac) / 2f).coerceIn(0.02f, 0.49f)
        val w0 = PI * halfSpan * 2.0
        val cosW0 = cos(w0)
        val w = 2.0 * PI * (x - noonFrac)
        val raw = cos(w) - cosW0
        return if (raw >= 0.0) {
            val denom = (1.0 - cosW0).coerceAtLeast(1e-4)
            val norm = (raw / denom).toFloat().coerceIn(0f, 1f)
            val peakScale = (0.42f + 0.58f * dayFraction).coerceIn(0.42f, 0.98f)
            norm * peakScale
        } else {
            val denom = (1.0 + cosW0).coerceAtLeast(1e-4)
            val norm = (raw / denom).toFloat().coerceIn(-1f, 0f)
            val troughScale = (0.50f + 0.48f * (1f - dayFraction)).coerceIn(0.45f, 0.95f)
            norm * troughScale
        }
    }
}

data class LocationHeaderText(
    val subtitle: String,
    val title: String
)

object RunnerMath {

    fun localDateStr(date: Date = Date()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(date)
    }

    fun parseRunDate(s: String?): Date? {
        if (s.isNullOrBlank()) return null
        val trimmed = s.trim()
        if (trimmed.contains("-")) {
            val parts = trimmed.take(10).split("-")
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val d = parts[2].toIntOrNull()
                if (y != null && m != null && d != null) {
                    return Calendar.getInstance().apply {
                        set(y, m - 1, d, 12, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.time
                }
            }
        }
        return runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(trimmed) }.getOrNull()
    }

    fun timeStringToSeconds(t: String?): Int {
        if (t.isNullOrBlank()) return 0
        val c = t.trim().replace(',', '.')
        return if (c.contains(':')) {
            val p = c.split(':').mapNotNull { it.toDoubleOrNull() }
            if (p.isEmpty()) 0
            else when (p.size) {
                3 -> (p[0] * 3600 + p[1] * 60 + p[2]).roundToInt()
                2 -> (p[0] * 60 + p[1]).roundToInt()
                1 -> (p[0] * 60).roundToInt()
                else -> 0
            }
        } else {
            val n = c.toDoubleOrNull()
            if (n != null && n > 0) (n * 60).roundToInt() else 0
        }
    }

    fun secondsToTimeString(s: Int, withHours: Boolean = false): String {
        if (s <= 0) return "--:--"
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0 || withHours) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        } else {
            String.format(Locale.US, "%02d:%02d", m, sec)
        }
    }

    fun formatPace(sec: Int, distKm: Double): String {
        if (sec <= 0 || distKm <= 0) return "--:--/km"
        val p = (sec / distKm).roundToInt()
        val m = p / 60
        val s = p % 60
        return String.format(Locale.US, "%d:%02d/km", m, s)
    }

    fun riegelK(d: Double): Double = when {
        d <= 1.0 -> 1.08
        d <= 5.0 -> 1.07
        d <= 10.0 -> 1.06
        d <= 21.097 -> 1.055
        else -> 1.05
    }

    fun getRunTypeMultiplier(typeWire: String?): Double {
        val rt = RunType.fromWire(typeWire)
        return WeatherConstants.RUN_TYPE_META[rt]?.mult ?: 1.15
    }

    fun parseSunTime(t: String?): String {
        if (t.isNullOrBlank()) return "--:--"
        val m = Regex("(\\d{1,2}):(\\d{2})\\s*(AM|PM)?", RegexOption.IGNORE_CASE).find(t.trim()) ?: return t
        var h = m.groupValues[1].toIntOrNull() ?: return t
        val min = m.groupValues[2]
        val p = m.groupValues[3]
        if (p.isNotBlank()) {
            val up = p.uppercase(Locale.US)
            if (up == "PM" && h < 12) h += 12
            if (up == "AM" && h == 12) h = 0
        }
        return String.format(Locale.US, "%02d:%s", h, min)
    }

    fun translateWeatherCondition(code: Int, isDay: Boolean, fallback: String = ""): String {
        val t = WeatherConstants.WEATHER_CODE_TRANSLATIONS[code]
        if (t != null) return if (isDay) t.day else t.night
        return fallback.ifBlank { if (isDay) "Słonecznie" else "Bezchmurnie" }
    }

    fun translateMoon(phase: String?): DayNightPair {
        if (phase.isNullOrBlank()) return DayNightPair("Brak danych", "🌙")
        return WeatherConstants.MOON_PHASES[phase.lowercase(Locale.ROOT).trim()] ?: DayNightPair(phase, "🌙")
    }

    fun getMoonVisualInfo(
        dateStr: String?,
        tzId: String = "Europe/Warsaw",
        phaseNameRaw: String? = null
    ): MoonVisualInfo {
        val synodicDays = 29.53058867
        val refNewMoonMs = 947182440000L // 2000-01-06 18:14 UTC

        val phaseByName = when (phaseNameRaw?.lowercase(Locale.ROOT)?.trim()) {
            "new moon" -> 0.0
            "waxing crescent" -> 0.125
            "first quarter" -> 0.25
            "waxing gibbous" -> 0.375
            "full moon" -> 0.50
            "waning gibbous" -> 0.625
            "last quarter", "third quarter" -> 0.75
            "waning crescent" -> 0.875
            else -> null
        }

        val computedPhase = if (!dateStr.isNullOrBlank()) {
            val tz = TimeZone.getTimeZone(tzId.ifBlank { "Europe/Warsaw" })
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.parse(dateStr.take(10))
            }.getOrNull()
            if (parsed != null) {
                val cal = Calendar.getInstance(tz).apply {
                    time = parsed
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val diffDays = (cal.timeInMillis - refNewMoonMs) / 86_400_000.0
                ((diffDays / synodicDays) % 1.0 + 1.0) % 1.0
            } else null
        } else null

        val phase = computedPhase ?: phaseByName ?: 0.125
        val illuminationPct = (((1.0 - cos(2.0 * Math.PI * phase)) / 2.0) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
        val cycleDay = (phase * synodicDays).roundToInt().coerceIn(1, 30)

        val canonicalEngName = when (((phase * 8.0) + 0.5).toInt() % 8) {
            0 -> "New Moon"
            1 -> "Waxing Crescent"
            2 -> "First Quarter"
            3 -> "Waxing Gibbous"
            4 -> "Full Moon"
            5 -> "Waning Gibbous"
            6 -> "Last Quarter"
            else -> "Waning Crescent"
        }
        val effectiveEngName = phaseNameRaw?.takeIf { it.isNotBlank() } ?: canonicalEngName
        val labelPl = translateMoon(effectiveEngName).day

        return MoonVisualInfo(
            labelPl = labelPl,
            phaseFraction = phase,
            illuminationPct = illuminationPct,
            cycleDay = cycleDay
        )
    }

    fun getEffectivePrecipLevel(
        code: Int,
        text: String,
        mm: Double,
        dayChance: Int = 0,
        dayTotalMm: Double = 0.0
    ): PrecipLevel {
        val c = text.lowercase(Locale.ROOT)
        if (Regex("burz|thunder|lightning").containsMatchIn(c) || code in listOf(1087, 1273, 1276, 1279, 1282)) {
            return PrecipLevel.STORM
        }
        if (Regex("marznąc|freezing|szadź").containsMatchIn(c) || code in listOf(1072, 1168, 1171, 1198, 1201)) {
            return PrecipLevel.FREEZING
        }
        if (Regex("obfity.*śnieg|heavy.*snow|zawieja|zamieć").containsMatchIn(c) || code in listOf(1114, 1117, 1222, 1225, 1258, 1264)) {
            return PrecipLevel.SNOW_HEAVY
        }
        if (Regex("śnieg|snow|grad|sleet|deszcz ze śniegiem").containsMatchIn(c) ||
            code in listOf(1066, 1069, 1204, 1207, 1210, 1213, 1216, 1219, 1237, 1249, 1252, 1255, 1261, 1279)
        ) {
            return PrecipLevel.SNOW
        }
        if (Regex("mgł|fog").containsMatchIn(c) || code in listOf(1030, 1135, 1147)) return PrecipLevel.FOG
        if (Regex("zadymien|smoke|haze|smog").containsMatchIn(c)) return PrecipLevel.SMOG

        var l: PrecipLevel = when {
            mm >= 2.5 -> PrecipLevel.RAIN_HEAVY
            mm >= 0.5 -> PrecipLevel.RAIN_MOD
            Regex("ulewny|gwałtowna|obfity|torrential").containsMatchIn(c) || code in listOf(1192, 1195, 1246, 1276) -> PrecipLevel.RAIN_HEAVY
            Regex("umiarkowan|moderate").containsMatchIn(c) || code in listOf(1186, 1189, 1243) -> PrecipLevel.RAIN_MOD
            Regex("mżawk|drizzle").containsMatchIn(c) || code in listOf(1150, 1153) -> PrecipLevel.DRIZZLE
            Regex("deszcz|rain").containsMatchIn(c) || code in listOf(1063, 1180, 1183, 1240, 1273) -> PrecipLevel.RAIN_LIGHT
            mm > 0.1 -> PrecipLevel.RAIN_LIGHT
            else -> PrecipLevel.NONE
        }

        val lv = listOf(PrecipLevel.DRIZZLE, PrecipLevel.RAIN_LIGHT, PrecipLevel.RAIN_MOD, PrecipLevel.RAIN_HEAVY)
        val bi = lv.indexOf(l)
        if (bi >= 0) {
            val u = when {
                dayTotalMm >= 20 && dayChance >= 80 -> 3
                dayTotalMm >= 12 && dayChance >= 75 -> 2
                dayTotalMm >= 6 && dayChance >= 70 -> 1
                dayChance >= 85 && dayTotalMm >= 4 -> 1
                else -> 0
            }
            if (u > 0) l = lv[min(bi + u, lv.size - 1)]
        }
        return l
    }

    fun calculateRunningScore(
        t: Double,
        w: Double,
        mm: Double,
        dp: Double,
        aqi: Int,
        code: Int = 0,
        text: String = "",
        dC: Int = 0,
        dM: Double = 0.0
    ): Double {
        var s = 10.0
        s -= when {
            t in 10.0..16.0 -> 0.0
            (t >= 7 && t < 10) || (t > 16 && t <= 20) -> 1.0
            (t >= 2 && t < 7) || (t > 20 && t <= 24) -> 2.5
            (t >= -4 && t < 2) || (t > 24 && t <= 28) -> 4.5
            else -> 6.5
        }
        s -= when {
            w > 38 -> 3.5
            w > 24 -> 2.0
            w > 16 -> 0.8
            else -> 0.0
        }
        s -= when (getEffectivePrecipLevel(code, text, mm, dC, dM)) {
            PrecipLevel.STORM -> 9.0
            PrecipLevel.FREEZING -> 8.5
            PrecipLevel.SNOW_HEAVY -> 6.0
            PrecipLevel.SNOW -> 3.5
            PrecipLevel.RAIN_HEAVY -> 7.0
            PrecipLevel.RAIN_MOD -> 5.0
            PrecipLevel.RAIN_LIGHT -> 2.5
            PrecipLevel.DRIZZLE -> 1.0
            PrecipLevel.FOG -> 1.5
            PrecipLevel.SMOG -> 3.0
            PrecipLevel.NONE -> 0.0
        }
        if (dp > 20) s -= 3.0 else if (dp > 16) s -= 1.5
        s -= when {
            aqi >= 5 -> 5.0
            aqi == 4 -> 3.5
            aqi == 3 -> 2.0
            else -> 0.0
        }
        return max(1.0, min(10.0, (s * 10.0).roundToInt() / 10.0))
    }

    fun calculatePaceAdjustment(
        t: Double,
        w: Double,
        dp: Double,
        mm: Double,
        code: Int = 0,
        text: String = "",
        dC: Int = 0,
        dM: Double = 0.0
    ): Int {
        var a = 0
        if (t > 15) a += ((t - 15) * 1.6).roundToInt()
        else if (t < -5) a += (abs(t + 5) * 1.2).roundToInt()
        if (w > 20) a += ((w - 20) * 0.4).roundToInt()
        if (dp > 16) a += ((dp - 16) * 1.5).roundToInt()
        a += when (getEffectivePrecipLevel(code, text, mm, dC, dM)) {
            PrecipLevel.STORM -> 60
            PrecipLevel.FREEZING -> 50
            PrecipLevel.SNOW_HEAVY -> 30
            PrecipLevel.SNOW -> 15
            PrecipLevel.RAIN_HEAVY -> 25
            PrecipLevel.RAIN_MOD -> 12
            PrecipLevel.RAIN_LIGHT -> 5
            PrecipLevel.DRIZZLE -> 2
            PrecipLevel.FOG -> 4
            PrecipLevel.SMOG -> 8
            PrecipLevel.NONE -> 0
        }
        return a
    }

    fun getDewPointAnalysis(dp: Double): DewPointAnalysis = when {
        dp < 10 -> DewPointAnalysis("Suche i rześkie", "good", "Niska wilgotność — pot odparowuje swobodnie.")
        dp <= 15 -> DewPointAnalysis("Optymalne", "ok", "Komfortowe warunki termiczne.")
        dp <= 18 -> DewPointAnalysis("Lekko duszno", "warn", "Odczuwalna wilgoć — pot odparowuje wolniej.")
        else -> DewPointAnalysis("Duszno", "bad", "Duchota — chłodzenie jest utrudnione, pij więcej wody i elektrolitów.")
    }

    fun getRunningGear(
        feelsLike: Double,
        precipMm: Double,
        windKph: Double,
        isDay: Boolean
    ): GearRecommendation {
        val top: String
        val bot: String
        val acc = mutableListOf<String>()
        when {
            feelsLike >= 20 -> {
                top = "Ultralekki singlet / koszulka"
                bot = "Krótkie szorty"
            }
            feelsLike >= 14 -> {
                top = "Koszulka techniczna"
                bot = "Krótkie spodenki"
            }
            feelsLike >= 8 -> {
                top = "Longsleeve lub t-shirt + rękawki"
                bot = "Legginsy 3/4 lub spodenki"
            }
            feelsLike >= 2 -> {
                top = "Bielizna termo + longsleeve"
                bot = "Długie legginsy"
                acc.add("Opaska / buff")
            }
            else -> {
                top = "Bielizna termo + bluza / wiatrówka"
                bot = "Ciepłe legginsy"
                acc.add("Czapka")
                acc.add("Rękawiczki")
            }
        }
        if (precipMm > 0.4 || windKph > 25) acc.add("Lekka wiatrówka")
        if (precipMm > 0.4) acc.add("Czapka z daszkiem")
        if (isDay && feelsLike >= 18) acc.add("Okulary przeciwsłoneczne")
        return GearRecommendation(top, bot, if (acc.isNotEmpty()) acc.joinToString(", ") else "Brak dodatkowych")
    }

    fun generateDetailedRunnerTip(
        cond: String,
        t: Double,
        w: Double,
        mm: Double,
        dp: Double,
        code: Int,
        isDay: Boolean = true
    ): RunnerTip {
        return when (getEffectivePrecipLevel(code, cond, mm)) {
            PrecipLevel.STORM -> RunnerTip(
                "Groźba wyładowań",
                "Odpuść bieg w otwartym terenie lub lesie — poczekaj na przejście frontu.",
                "5–10 min rolowania i mobilności w domu zamiast wyjścia na zewnątrz."
            )
            PrecipLevel.FREEZING -> RunnerTip(
                "Marznący deszcz i gołoledź",
                "Ekstremalne ryzyko poślizgnięcia. Rozważ bieżnię mechaniczną lub bardzo ostrożny trucht.",
                "Ciepły napój izotoniczny oraz rozciąganie łydek i pasma biodrowego."
            )
            PrecipLevel.SNOW_HEAVY -> RunnerTip(
                "Obfity śnieg / zamieć",
                "Skróć dystans i odłóż długie wybieganie — opór podłoża znacząco podnosi tętno.",
                "Pamiętaj o posiłku białkowo-węglowodanowym do 45 minut po treningu."
            )
            PrecipLevel.SNOW -> RunnerTip(
                "Warunki zimowe",
                "Załóż buty z agresywnym bieżnikiem trailowym i uważaj na śliskich zakrętach.",
                "5–10 min rolowania i rozciągania po wejściu do ciepłego pomieszczenia."
            )
            PrecipLevel.RAIN_HEAVY -> RunnerTip(
                "Ulewny deszcz",
                "Zadbaj o odzież przeciwdeszczową i czapkę z daszkiem; celuj w spokojniejsze tempo.",
                "Szybka zmiana mokrych ubrań, nawodnienie i rolowanie stóp."
            )
            PrecipLevel.RAIN_MOD -> RunnerTip(
                "Umiarkowany deszcz",
                "Lekka wiatrówka wodoodporna i skarpety bezszwowe zabezpieczą stopy przed otarciami.",
                "5–10 min rolowania i rozciągania."
            )
            else -> when {
                t > 24 || dp > 19 -> RunnerTip(
                    when {
                        t > 24 && dp > 19 -> "Upał i duchota"
                        t > 24 -> "Wysoka temperatura"
                        else -> "Duszne powietrze"
                    },
                    if (isDay && t > 24) {
                        "Pij dużo wody i elektrolitów; zwolnij tempo o 20–30 s/km i wybieraj zacienione trasy."
                    } else {
                        "Pij dużo wody i elektrolitów; zwolnij tempo o 20–30 s/km i wybieraj przewiewne odcinki."
                    },
                    "Uzupełnij sód i elektrolity oraz schłodź organizm przed rozciąganiem."
                )
                t < -2 -> RunnerTip(
                    "Mróz",
                    "Rozgrzewkę zrób jeszcze w domu, osłoń szyję i dłonie oraz oddychaj częściowo przez buff.",
                    "Pamiętaj o ciepłym posiłku regeneracyjnym i spokojnym rozciąganiu."
                )
                w > 30 -> RunnerTip(
                    "Silny wiatr",
                    "Zacznij bieg pod wiatr (gdy masz świeże nogi), a powrót zaplanuj z wiatrem w plecy.",
                    "5–10 min rolowania pośladków i mięśni czworogłowych."
                )
                else -> RunnerTip(
                    "Sprzyjające warunki treningowe",
                    "Dobra aura zarówno na spokojne rozbieganie, jak i mocniejszą jednostkę tempową.",
                    "5–10 min rolowania i rozciągania oraz posiłek białkowo-węglowodanowy."
                )
            }
        }
    }

    private fun parseHourMs(timeStr: String): Long? {
        val clean = timeStr.trim().replace(' ', 'T')
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).parse(clean.take(16))?.time
        }.getOrNull()
    }

    fun findBestRunningWindow(
        hours: List<WeatherHour>,
        days: List<WeatherForecastDay>,
        aqi: Int,
        fallbackChance: Int,
        fallbackTotalMm: Double
    ): BestRunningWindow {
        if (hours.size < 2) {
            return BestRunningWindow("Brak danych", "Zbyt mało danych godzinowych do analizy okna.")
        }
        val nowMs = System.currentTimeMillis()
        val nowCal = Calendar.getInstance()
        val hm = String.format(Locale.US, "%02d:%02d", nowCal.get(Calendar.HOUR_OF_DAY), nowCal.get(Calendar.MINUTE))

        fun getCtx(h: WeatherHour): Pair<Int, Double> {
            val dPrefix = h.time.take(10)
            val f = days.firstOrNull { it.date == dPrefix }
            return (f?.day?.dailyChanceOfRain ?: fallbackChance) to (f?.day?.totalprecipMm ?: fallbackTotalMm)
        }

        fun scoreHour(h: WeatherHour): Double {
            val (c, tm) = getCtx(h)
            return calculateRunningScore(
                h.tempC, h.windKph, h.precipMm, h.dewpointC ?: 10.0,
                if (aqi > 0) aqi else 1, h.condition.code, h.condition.text, c, tm
            )
        }

        fun precipHour(h: WeatherHour): PrecipLevel {
            val (c, tm) = getCtx(h)
            return getEffectivePrecipLevel(h.condition.code, h.condition.text, h.precipMm, c, tm)
        }

        val cur = hours.firstOrNull { h ->
            val ms = parseHourMs(h.time) ?: return@firstOrNull false
            abs(ms - nowMs) < 3600_000L
        } ?: hours.firstOrNull()

        val cs = cur?.let { scoreHour(it) }
        val rn = cur?.let {
            precipHour(it) in setOf(
                PrecipLevel.DRIZZLE, PrecipLevel.RAIN_LIGHT, PrecipLevel.RAIN_MOD,
                PrecipLevel.RAIN_HEAVY, PrecipLevel.STORM, PrecipLevel.FREEZING,
                PrecipLevel.SNOW, PrecipLevel.SNOW_HEAVY
            )
        } ?: false

        val upcoming = hours.filter { (parseHourMs(it.time) ?: 0L) >= nowMs - 1800_000L }.take(18)
        var bestHour: WeatherHour? = null
        var bestScore = -1.0
        for (h in upcoming) {
            val s = scoreHour(h)
            if (s > bestScore) {
                bestScore = s
                bestHour = h
            }
        }
        val bestTimeLabel = bestHour?.time?.split(' ', 'T')?.getOrNull(1)?.take(5) ?: ""

        if (cs != null && cs >= 8.0 && !rn) {
            return BestRunningWindow(
                "Złote okno teraz",
                "Ocena ${String.format(Locale.US, "%.1f", cs)}/10 o godz. $hm. Optymalna pora na wyjście na trening."
            )
        }
        if (cs != null && cs >= 6.5) {
            val extra = if (bestHour != null && bestScore > cs + 0.5 && bestTimeLabel.isNotBlank()) {
                " Najlepsze okno dziś: ok. $bestTimeLabel (${String.format(Locale.US, "%.1f", bestScore)}/10)."
            } else ""
            return BestRunningWindow(
                "Dobre warunki",
                "Ocena ${String.format(Locale.US, "%.1f", cs)}/10 o godz. $hm.${if (rn) " Występują opady — zabierz wiatrówkę." else ""}$extra"
            )
        }
        val bestSuffix = if (bestHour != null && bestTimeLabel.isNotBlank()) {
            " Najlepsze okno: ok. $bestTimeLabel (${String.format(Locale.US, "%.1f", bestScore)}/10)."
        } else ""
        return BestRunningWindow(
            "",
            "Aktualna ocena: ${if (cs != null) String.format(Locale.US, "%.1f", cs) else "--"}/10.$bestSuffix"
        )
    }

    fun generateWeatherSummaryText(fd: WeatherForecastDay?): String {
        if (fd == null) return ""
        val d = fd.day
        val mxT = d.maxtempC.roundToInt()
        val mnT = d.mintempC.roundToInt()
        val w = d.maxwindKph.roundToInt()
        val rc = d.dailyChanceOfRain ?: 0
        return "W ciągu doby temperatura od ${mnT}°C do ${mxT}°C. Prawdopodobieństwo deszczu wynosi ${rc}% (prognozowana suma opadów ok. ${String.format(Locale.US, "%.1f", d.totalprecipMm)} mm). Wiatr do $w km/h."
    }

    private fun danielsCost(v: Double): Double = -4.6 + 0.182258 * v + 0.000104 * v * v
    private fun danielsPctVo2max(tMin: Double): Double =
        0.8 + 0.1894393 * exp(-0.012778 * tMin) + 0.2989558 * exp(-0.1932605 * tMin)

    fun vdotFromRace(distKm: Double, sec: Int): Double? {
        if (distKm < 3.0 || sec <= 0) return null
        val tMin = sec / 60.0
        val v = (distKm * 1000.0) / tMin
        val vdot = danielsCost(v) / danielsPctVo2max(tMin)
        return if (vdot.isFinite() && vdot > 15.0 && vdot < 90.0) vdot else null
    }

    private fun vdotFromRaceUnchecked(distKm: Double, sec: Double): Double {
        val tMin = sec / 60.0
        return danielsCost((distKm * 1000.0) / tMin) / danielsPctVo2max(tMin)
    }

    fun raceSecondsFromVdot(vdot: Double, distKm: Double): Int {
        var lo = max(60.0, distKm * 100.0)
        var hi = distKm * 3600.0
        repeat(80) {
            val mid = (lo + hi) / 2.0
            val v = vdotFromRaceUnchecked(distKm, mid)
            if (v > vdot) lo = mid else hi = mid
        }
        return ((lo + hi) / 2.0).roundToInt()
    }

    fun getBestEquivalentEffort(
        runs: List<RunnerRun>,
        records: RunnerRecords,
        profile: RunnerProfile,
        vo2Estimate: Double? = null
    ): BestEffort {
        fun eq10k(km: Double, sec: Double): Double = sec * (10.0 / km).pow(riegelK(km))

        data class RankedEffort(val effort: BestEffort, val eq10k: Double)
        val races = mutableListOf<RankedEffort>()
        val nowMs = System.currentTimeMillis()

        for (r in runs) {
            if (r.type != "race") continue
            val km = r.km
            val sec = if (r.sec > 0) r.sec else timeStringToSeconds(r.timeStr)
            if (km < 1.0 || sec <= 0) continue
            val dO = parseRunDate(r.date)
            val ageDays = if (dO != null) (nowMs - dO.time) / 86400000.0 else 60.0
            if (ageDays > 180.0) continue
            val label = "${(km * 10.0).roundToInt() / 10.0} km ${secondsToTimeString(sec)}"
            races.add(RankedEffort(BestEffort(km, sec, EffortSource.RACE, label), eq10k(km, sec.toDouble())))
        }

        val pbDefs = listOf(
            Triple(records.d5k, 5.0, "5 km"),
            Triple(records.d10k, 10.0, "10 km"),
            Triple(records.d21k, 21.097, "półmaraton"),
            Triple(records.d42k, 42.195, "maraton")
        )
        for ((str, dist, name) in pbDefs) {
            val s = timeStringToSeconds(str)
            if (s > 0) {
                races.add(RankedEffort(BestEffort(dist, s, EffortSource.PB, "$name $str"), eq10k(dist, s.toDouble())))
            }
        }
        if (races.isNotEmpty()) {
            return races.minByOrNull { it.eq10k }!!.effort
        }

        if (vo2Estimate != null && vo2Estimate in 20.0..80.0) {
            return BestEffort(
                distKm = 10.0,
                sec = raceSecondsFromVdot(vo2Estimate, 10.0),
                source = EffortSource.VO2,
                label = "VO2max ≈ ${String.format(Locale.US, "%.1f", vo2Estimate).replace('.', ',')}"
            )
        }

        val logged = runs.mapNotNull { r ->
            val km = r.km
            val rawSec = if (r.sec > 0) r.sec else timeStringToSeconds(r.timeStr)
            if (km < 1.0 || rawSec <= 0) return@mapNotNull null
            val dO = parseRunDate(r.date)
            val ageDays = if (dO != null) (nowMs - dO.time) / 86400000.0 else 60.0
            if (ageDays > 90.0) return@mapNotNull null
            val adjSec = rawSec / getRunTypeMultiplier(r.type)
            RankedEffort(BestEffort(km, adjSec.roundToInt(), EffortSource.LOG), eq10k(km, adjSec))
        }.sortedBy { it.eq10k }
        if (logged.isNotEmpty()) return logged.first().effort

        val es = timeStringToSeconds(profile.easyPace.ifBlank { "05:30" }).takeIf { it > 0 } ?: 330
        val b = max(180, es - 45)
        return BestEffort(10.0, b * 10, EffortSource.PROFILE)
    }

    private fun normalizeRegion(s: String): String {
        val norm = Normalizer.normalize(s.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
        return norm.replace(Regex("[\\u0300-\\u036f]"), "")
    }

    private fun getRegionAliases(region: String): Set<String> {
        val aliases = mutableSetOf<String>()
        if (region.isBlank()) return aliases
        val rLow = region.lowercase(Locale.ROOT).trim()
        val rNorm = normalizeRegion(region)
        aliases.add(rNorm)
        WeatherConstants.REGION_ALIASES[rLow]?.forEach { aliases.add(normalizeRegion(it)) }
        for ((pl, enList) in WeatherConstants.REGION_ALIASES) {
            val enNorm = enList.map(::normalizeRegion)
            if (rNorm in enNorm) {
                aliases.add(normalizeRegion(pl))
                aliases.addAll(enNorm)
                break
            }
        }
        return aliases
    }

    fun alertMatchesLocation(alert: WeatherAlert, locationName: String, locationRegion: String): Boolean? {
        val areasRaw = alert.areas ?: alert.area ?: ""
        if (areasRaw.isBlank()) return null
        val areasNorm = normalizeRegion(areasRaw)
        if (areasNorm.contains("polska") || areasNorm.contains("poland")) return true
        val regionAliases = getRegionAliases(locationRegion)
        val cityNorm = normalizeRegion(locationName)
        if (regionAliases.any { it.isNotBlank() && areasNorm.contains(it) }) return true
        if (cityNorm.isNotBlank() && areasNorm.contains(cityNorm)) return true
        return false
    }

    fun calculateDefaultHrZones(hrRestInput: Int, hrMaxInput: Int): List<CustomHrZone> {
        val hrRest = hrRestInput.coerceIn(35, 100)
        val hrMax = hrMaxInput.coerceIn(hrRest + 40, 225)
        val hrr = hrMax - hrRest
        fun bpm(pct: Double) = (hrRest + hrr * pct).roundToInt()
        return listOf(
            CustomHrZone("Z1", bpm(0.5), bpm(0.6)),
            CustomHrZone("Z2", bpm(0.6), bpm(0.7)),
            CustomHrZone("Z3", bpm(0.7), bpm(0.8)),
            CustomHrZone("Z4", bpm(0.8), bpm(0.9)),
            CustomHrZone("Z5", bpm(0.9), hrMax)
        )
    }

    fun calculateTrainingZones(profile: RunnerProfile, bestEffort: BestEffort): List<TrainingZoneItem> {
        val hrRest = profile.hrRest.coerceIn(35, 100)
        val hrMax = profile.hrMax.coerceIn(hrRest + 40, 225)
        val defaults = calculateDefaultHrZones(hrRest, hrMax)
        val customList = profile.customHrZones?.takeIf { it.size == 5 }

        val eq10kSec = bestEffort.sec * (10.0 / max(1.0, bestEffort.distKm)).pow(riegelK(10.0))
        val pace10k = (eq10kSec / 10.0).coerceIn(170.0, 480.0)
        fun fmt(secPerKm: Double): String {
            val rounded = secPerKm.roundToInt()
            return String.format(Locale.US, "%d:%02d/km", rounded / 60, rounded % 60)
        }

        data class Meta(
            val id: HrZoneId,
            val name: String,
            val defaultPct: String,
            val paceLabel: String,
            val barColor: Color,
            val purpose: String
        )

        val baseMeta = listOf(
            Meta(HrZoneId.Z1, "Regeneracja", "50–60%", "${fmt(pace10k * 1.32)}+", Color(0xFF0EA5E9), "Rozbieganie regeneracyjne"),
            Meta(HrZoneId.Z2, "Baza tlenowa (Easy)", "60–70%", "${fmt(pace10k * 1.18)}–${fmt(pace10k * 1.28)}", Color(0xFF10B981), "Budowanie wytrzymałości"),
            Meta(HrZoneId.Z3, "Tempo / Maraton", "70–80%", "${fmt(pace10k * 1.07)}–${fmt(pace10k * 1.14)}", Color(0xFFF59E0B), "Biegi ciągłe i II zakres"),
            Meta(HrZoneId.Z4, "Próg mleczanowy (LT)", "80–90%", "${fmt(pace10k * 0.99)}–${fmt(pace10k * 1.04)}", Color(0xFFF97316), "Interwały tempowe"),
            Meta(HrZoneId.Z5, "VO2max / Interwał", "90–100%", "${fmt(pace10k * 0.89)}–${fmt(pace10k * 0.96)}", Color(0xFFEF4444), "Odcinki na maks. pułapie tlen.")
        )

        return baseMeta.mapIndexed { idx, meta ->
            val defZone = defaults[idx]
            val customZone = customList?.firstOrNull { it.id == meta.id.wire } ?: customList?.getOrNull(idx)
            val isCustom = customZone != null
            val zMin = if (customZone != null) customZone.hrMin.coerceIn(40, 230) else defZone.hrMin
            val zMax = if (customZone != null) customZone.hrMax.coerceIn(zMin, 235) else defZone.hrMax
            val pctLabel = if (isCustom) {
                "${((zMin.toDouble() / hrMax) * 100).roundToInt()}–${((zMax.toDouble() / hrMax) * 100).roundToInt()}% max"
            } else meta.defaultPct

            TrainingZoneItem(meta.id, meta.name, pctLabel, zMin, zMax, meta.paceLabel, meta.barColor, meta.purpose, isCustom)
        }
    }

    fun getWindAnalysis(degRaw: Int?, windKph: Double, gustKph: Double?): WindAnalysis {
        val deg = (((degRaw ?: 0) % 360) + 360) % 360
        data class Dir(val short: String, val full: String, val opp: String, val plDir: String, val plOpp: String)
        val dirs = listOf(
            Dir("N", "Północny", "S", "północ", "południe"),
            Dir("NE", "Północno-wschodni", "SW", "północny wschód", "południowy zachód"),
            Dir("E", "Wschodni", "W", "wschód", "zachód"),
            Dir("SE", "Południowo-wschodni", "NW", "południowy wschód", "północny zachód"),
            Dir("S", "Południowy", "N", "południe", "północ"),
            Dir("SW", "Południowo-zachodni", "NE", "południowy zachód", "północny wschód"),
            Dir("W", "Zachodni", "E", "zachód", "wschód"),
            Dir("NW", "Północno-zachodni", "SE", "północny zachód", "południowy wschód")
        )
        val info = dirs[((deg / 45.0).roundToInt()) % 8]
        val effectiveGust = max(windKph, gustKph ?: windKph)
        val gustDiff = max(0, (effectiveGust - windKph).roundToInt())

        var statusLabel = "Słaby wiatr"
        var advice = "Minimalny opór powietrza — kierunek trasy nie ma dużego znaczenia."
        if (windKph >= 35 || effectiveGust >= 50) {
            statusLabel = "Silny wiatr / porywy"
            advice = "Rozpocznij pętlę na ${info.plDir} (pod wiatr), żeby wracać na ${info.plOpp} z wiatrem w plecy."
        } else if (windKph >= 20 || gustDiff >= 15) {
            statusLabel = "Odczuwalny wiatr"
            advice = "Planuj pierwszą połowę trasy na ${info.plDir} (pod wiatr), a powrót na ${info.plOpp} z wiatrem."
        } else if (windKph >= 10) {
            statusLabel = "Umiarkowany powiew"
            advice = "Przyjemna wentylacja. Lekki opór przy biegu pod wiatr."
        }
        return WindAnalysis(deg, info.short, info.full, info.opp, gustDiff, statusLabel, advice)
    }

    fun getAirQualityAssessment(aqi: Int, pm25: Double?, pm10: Double?): AirQualityAssessment {
        val safeAqi = aqi.coerceIn(1, 6)
        val (label, tone, guidance) = when (safeAqi) {
            1 -> Triple("Świetne", "lime", "Model wskazuje czyste powietrze — odpowiednie warunki na każdy typ treningu.")
            2 -> Triple("Dobre", "green", "Korzystne warunki z modelu. Osoby szczególnie wrażliwe mogą skrócić najmocniejsze akcenty.")
            3 -> Triple("Przeciętne", "amber", "Przeciętny indeks US EPA (obejmuje pyły PM oraz ozon O₃ — przy silnym słońcu częściej przez ozon). Wybieraj tereny zielone.")
            4 -> Triple("Słabe", "orange", "Model wskazuje słabsze powietrze (pyły lub ozon) — rozważ spokojniejsze tempo (Z1/Z2) z dala od ulic.")
            5 -> Triple("Złe", "red", "Model wskazuje złą jakość powietrza — ogranicz ciężki wysiłek na zewnątrz lub przenieś trening pod dach.")
            else -> Triple("Fatalne", "darkred", "Model wskazuje fatalną jakość powietrza — zdecydowanie rozważ trening pod dachem (odczyt modelowy, nie komunikat RSO).")
        }
        val pm25Note = when {
            pm25 == null -> "Brak odczytu"
            pm25 <= 15 -> "Niskie (≤15)"
            pm25 <= 35 -> "Podwyższone (>15)"
            else -> "Wysokie (>35)"
        }
        val pm10Note = when {
            pm10 == null -> "Brak odczytu"
            pm10 <= 50 -> "Poniżej progu 50"
            pm10 <= 100 -> "Chwilowe >50 (próg dop.)"
            pm10 <= 150 -> "Chwilowe >100 (próg inf.)"
            else -> "Chwilowe >150 (próg alarm.)"
        }
        return AirQualityAssessment(label, tone, guidance, pm25Note, pm10Note)
    }

    fun getSmogWarning(aqi: Int, pm25: Double?, pm10: Double?): SmogWarningInfo {
        val safeAqi = aqi.coerceIn(1, 6)
        val p25 = pm25?.takeIf { it.isFinite() }
        val p10 = pm10?.takeIf { it.isFinite() }
        val pm10RefLabel = when {
            p10 == null -> "Brak odczytu PM10 z modelu"
            p10 > 150 -> "Chwilowe PM10 >150 µg/m³ (próg alarmowy 24h wg rozporządzenia, tu tylko odczyt chwilowy)"
            p10 > 100 -> "Chwilowe PM10 >100 µg/m³ (próg informowania 24h wg rozporządzenia, tu tylko odczyt chwilowy)"
            p10 > 50 -> "Chwilowe PM10 >50 µg/m³ (próg dopuszczalny 24h wg rozporządzenia, tu tylko odczyt chwilowy)"
            else -> "PM10 ≤50 µg/m³ (poniżej dobowego progu dopuszczalnego)"
        }
        val level = when {
            (p10 != null && p10 > 150) || safeAqi >= 6 -> 4
            (p10 != null && p10 > 100) || (p25 != null && p25 > 50) || safeAqi == 5 -> 3
            (p10 != null && p10 > 50) || (p25 != null && p25 > 25) || safeAqi == 4 -> 2
            safeAqi == 3 || (p25 != null && p25 > 15) -> 1
            else -> 0
        }
        val isDustLow = (p10 == null || p10 <= 50) && (p25 == null || p25 <= 25)

        return when (level) {
            4 -> SmogWarningInfo(
                4, true, "Fatalne", "Fatalne", "darkred",
                if (p10 != null && p10 > 150) "Chwilowe PM10 przekracza 150 µg/m³ (odniesienie do progu alarmowego 24h, ale w modelu jest to wartość chwilowa). Rozważ przeniesienie treningu pod dach."
                else "Model wskazuje fatalną jakość powietrza (indeks US EPA uwzględnia pyły i ozon O₃). Rozważ trening w pomieszczeniu.",
                pm10RefLabel, "Fatalne (model)"
            )
            3 -> SmogWarningInfo(
                3, true, "Złe", "Złe", "red",
                if (p10 != null && p10 > 100) "Chwilowe PM10 przekracza 100 µg/m³ (odniesienie do poziomu informowania 24h — wartość chwilowa, nie dobowa). Ogranicz mocny wysiłek na zewnątrz."
                else "Model wskazuje złą jakość powietrza (pyły PM lub ozon O₃). Ogranicz intensywność do spokojnego biegu lub wybierz bieżnię.",
                pm10RefLabel, "Złe (model)"
            )
            2 -> SmogWarningInfo(
                2, true, "Słabe", "Słabe", "orange",
                if (p10 != null && p10 > 50) "Chwilowe PM10 przekracza 50 µg/m³ (odniesienie do poziomu dopuszczalnego 24h). Wybieraj parki lub las z dala od ruchu ulicznego."
                else "Model wskazuje słabsze powietrze (PM2.5/PM10 lub ozon O₃). Wrażliwe osoby powinny złagodzić tempo.",
                pm10RefLabel, "Słabe (model)"
            )
            1 -> SmogWarningInfo(
                1, true, "Przeciętne", "Przeciętne", "amber",
                if (isDustLow) "Indeks US EPA jest przeciętny przy niskich pyłach — może go podnosić ozon (O₃) lub inne gazy (np. przy silnym słońcu). Wybieraj spokojny bieg z dala od ruchliwych ulic."
                else "Przeciętna jakość powietrza w ocenie modelu. Wrażliwi biegacze powinni unikać ruchliwych arterii.",
                pm10RefLabel, "Przeciętne (model)"
            )
            else -> if (safeAqi <= 1 && (p10 == null || p10 <= 25) && (p25 == null || p25 <= 10)) {
                SmogWarningInfo(
                    0, false, "Świetne", "Świetne", "lime",
                    "Model wskazuje świetną jakość powietrza — bardzo niskie stężenia pyłów PM2.5/PM10.",
                    pm10RefLabel, "Świetne (model)"
                )
            } else {
                SmogWarningInfo(
                    0, false, "Dobre", "Dobre", "green",
                    "Model wskazuje dobrą jakość powietrza — niskie stężenia pyłów PM2.5/PM10 i brak podwyższonego indeksu US EPA.",
                    pm10RefLabel, "Dobre (model)"
                )
            }
        }
    }

    fun calculateHydrationPlan(
        tempC: Double,
        dewPointC: Double,
        windKph: Double,
        weightKg: Double,
        durationMin: Int,
        intensity: String,
        humidityPct: Int? = null,
        uv: Double = 0.0,
        isDay: Boolean = true
    ): HydrationPlan {
        val safeWeight = weightKg.coerceIn(40.0, 130.0)
        val basePerHour = 360.0 + (safeWeight - 65.0) * 4.5
        var heatFactor = when {
            tempC > 12 -> (tempC - 12.0) * 26.0
            tempC >= 4 -> max(-65.0, (tempC - 12.0) * 8.0)
            else -> -70.0 + if (humidityPct != null && humidityPct < 60) 25.0 else 0.0
        }
        val dewPenalty = if (dewPointC > 14) (dewPointC - 14.0) * 22.0 else 0.0
        val humidityPenalty = when {
            humidityPct != null && humidityPct >= 75 && tempC >= 14 -> (humidityPct - 75) * 2.2
            humidityPct != null && humidityPct <= 40 -> 25.0
            else -> 0.0
        }
        val windCooling = if (tempC >= 8) min(60.0, windKph * 1.4) else 0.0
        val solarFactor = if (isDay && uv >= 5) min(75.0, (uv - 4.0) * 18.0) else 0.0
        val effortMult = if (intensity == "tempo") 1.24 else 1.0

        val rawAdjusted = (basePerHour + heatFactor + dewPenalty + humidityPenalty + solarFactor - windCooling) * effortMult
        val hourlyMl = (((rawAdjusted / 25.0).roundToInt()) * 25).coerceIn(250, 1400)
        val totalMl = (((hourlyMl * (durationMin / 60.0)) / 25.0).roundToInt()) * 25

        val sodiumPerLiter = when {
            tempC >= 22 || dewPointC >= 16 || (humidityPct != null && humidityPct >= 82 && tempC >= 18) -> 720
            tempC >= 12 -> 500
            else -> 380
        }
        val sodiumMg = ((totalMl / 1000.0) * sodiumPerLiter).roundToInt()

        val carryAdvice = when {
            totalMl >= 900 -> "Kamizelka biegowa lub 2× softflask 500 ml + tabletka z elektrolitami."
            totalMl >= 450 -> "Zabierz softflask 500 ml (woda + elektrolity)."
            durationMin >= 60 || totalMl >= 275 -> "Mały softflask 250 ml lub pas biegowy zwiększy komfort."
            else -> "Bez bidonu — nawodnij się przed i po biegu."
        }

        val weatherFactors = buildList {
            add("Temp. ${tempC.roundToInt()}°C")
            add("Punkt rosy ${dewPointC.roundToInt()}°C")
            if (humidityPct != null) add("Wilg. $humidityPct%")
            add("Wiatr ${windKph.roundToInt()} km/h")
            if (isDay && uv >= 3) add("UV ${uv.roundToInt()}")
        }

        val weatherImpactNote = when {
            tempC >= 24 && dewPointC >= 17 -> "Wysoka temperatura i duszne powietrze mocno podnoszą potliwość oraz zapotrzebowanie na sód."
            tempC >= 24 -> "Wysoka temperatura przyspiesza pocenie i zapotrzebowanie na płyny oraz sód."
            dewPointC >= 17 -> "Duszne powietrze utrudnia odparowanie potu — pamiętaj o wodzie i elektrolitach."
            tempC >= 18 && isDay && uv >= 6 -> "Silne nasłonecznienie (UV) przyspiesza nagrzewanie organizmu i stratę płynów mimo umiarkowanej temperatury."
            tempC <= 3 -> if (humidityPct != null && humidityPct <= 55) "Zimne i suche powietrze zmniejsza potliwość, ale zwiększa utratę wody przez oddychanie." else "Chłód ogranicza pocenie — po treningu warto uzupełnić ciepłe płyny z elektrolitami."
            humidityPct != null && humidityPct >= 80 -> "Wysoka wilgotność utrudnia odparowanie potu — chłodzenie organizmu jest mniej wydajne."
            windKph >= 20 && tempC >= 8 -> "Chłodzący wiatr ułatwia termoregulację, lekko obniżając tempo pocenia."
            else -> "Umiarkowane warunki termiczne — standardowe zapotrzebowanie na płyny."
        }

        return HydrationPlan(
            hourlyMl = hourlyMl,
            totalMl = totalMl,
            sodiumMg = sodiumMg,
            carryAdvice = carryAdvice,
            intensityNote = if (intensity == "tempo") "Wyższe tempo zwiększa produkcję ciepła i stratę elektrolitów o ~24%." else "Spokojny wysiłek tlenowy o umiarkowanej potliwości.",
            weatherImpactNote = weatherImpactNote,
            weatherFactors = weatherFactors
        )
    }

    fun getVisibilityAnalysis(
        visKm: Double?,
        cloudPct: Int?,
        isDay: Boolean,
        precipMm: Double
    ): VisibilityAnalysis {
        val vis = (visKm ?: 10.0).coerceAtLeast(0.0)
        val cloud = (cloudPct ?: 0).coerceIn(0, 100)
        val (headlamp, tone, desc) = when {
            !isDay -> Triple("Zalecana czołówka i odblaski", "amber", "Po zmroku lub przed świtem włącz lampkę czołową i załóż elementy odblaskowe.")
            vis < 3 || precipMm >= 2 -> Triple("Ograniczona widoczność", "orange", "Widoczność ${String.format(Locale.US, "%.1f", vis)} km — wybierz jasną odzież lub kamizelkę odblaskową.")
            cloud >= 85 -> Triple("Mocne zachmurzenie", "sky", "Pełne zachmurzenie przyciemnia leśne ścieżki — o zmierzchu przyda się lampka.")
            else -> Triple("Dobra widoczność", "emerald", "Warunki optyczne sprzyjają szybkiemu bieganiu bez dodatkowego oświetlenia.")
        }
        return VisibilityAnalysis("${String.format(Locale.US, "%.1f", vis)} km", "$cloud%", headlamp, tone, desc)
    }

    fun getPressureBiometAnalysis(pressureMb: Double): PressureBiometAnalysis {
        val p = pressureMb.roundToInt()
        return when {
            p < 1002 -> PressureBiometAnalysis("Niskie ciśnienie (Niż)", "amber")
            p <= 1022 -> PressureBiometAnalysis("Ciśnienie w normie", "emerald")
            else -> PressureBiometAnalysis("Wysokie ciśnienie (Wyż)", "sky")
        }
    }

    fun getGoldenHourWindow(sunriseStr: String, sunsetStr: String): GoldenHourWindow {
        fun parseMin(t: String): Int? {
            if (!t.contains(':')) return null
            val parts = t.split(':')
            val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
            return h * 60 + m
        }
        fun fmt(totalMin: Int): String {
            val safe = ((totalMin % 1440) + 1440) % 1440
            return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
        }
        val sMin = parseMin(sunriseStr)
        val eMin = parseMin(sunsetStr)
        if (sMin == null || eMin == null) return GoldenHourWindow("--:--", "--:--", "--h --m")
        val len = max(0, eMin - sMin)
        return GoldenHourWindow(
            dawnWindow = "${fmt(sMin - 25)}–${fmt(sMin + 35)}",
            duskWindow = "${fmt(eMin - 40)}–${fmt(eMin + 25)}",
            dayLengthLabel = "${len / 60}h ${len % 60}m"
        )
    }

    fun computeSolarHorizonInfo(
        sunriseStr: String?,
        sunsetStr: String?,
        tzId: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): SolarHorizonInfo {
        fun fmtClock(totalMin: Int): String {
            val safe = ((totalMin % 1440) + 1440) % 1440
            return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
        }
        fun fmtDuration(mins: Int): String {
            val safe = mins.coerceAtLeast(0)
            return "${safe / 60}h ${safe % 60}m"
        }

        val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val nowFrac = (nowMin / 1440f).coerceIn(0f, 1f)

        val srMinRaw = parseClockMinutes(sunriseStr)
        val ssMinRaw = parseClockMinutes(sunsetStr)
        if (srMinRaw == null || ssMinRaw == null) {
            return SolarHorizonInfo(
                sunriseLabel = "--:--",
                sunsetLabel = "--:--",
                solarNoonLabel = "--:--",
                dayLengthLabel = "--h --m",
                nightLengthLabel = "--h --m",
                remainingOrUntilLabel = "Brak danych astronomicznych",
                isDaytime = nowMin in 360 until 1080,
                sunriseFrac = 0.25f,
                sunsetFrac = 0.75f,
                noonFrac = 0.50f,
                nowFrac = nowFrac,
                dayFraction = 0.50f,
                dayProgress = 0.5f,
                hasValidTimes = false
            )
        }

        val isPolarDay = srMinRaw == 0 && ssMinRaw >= 1439
        val srMin = srMinRaw.coerceIn(0, 1438)
        val ssMin = if (ssMinRaw > srMin) ssMinRaw.coerceAtMost(1439) else (srMin + 1).coerceAtMost(1439)
        val dayMinutes = if (isPolarDay) 1440 else (ssMin - srMin).coerceAtLeast(0)
        val nightMinutes = (1440 - dayMinutes).coerceAtLeast(0)
        val noonMin = (srMin + ssMin) / 2
        val isDaytime = isDayAtMinutes(nowMin, srMin, ssMin)
        val dayProgress = if (ssMin <= srMin) 0.5f else ((nowMin - srMin).toFloat() / (ssMin - srMin).toFloat()).coerceIn(0f, 1f)

        val remainingOrUntilLabel = if (isPolarDay) {
            "Dzień polarny (24h)"
        } else if (isDaytime) {
            "Do zachodu: ${fmtDuration((ssMin - nowMin).coerceAtLeast(0))}"
        } else {
            val untilSr = if (nowMin < srMin) srMin - nowMin else (1440 - nowMin) + srMin
            "Do wschodu: ${fmtDuration(untilSr)}"
        }

        return SolarHorizonInfo(
            sunriseLabel = fmtClock(srMin),
            sunsetLabel = fmtClock(ssMin),
            solarNoonLabel = fmtClock(noonMin),
            dayLengthLabel = fmtDuration(dayMinutes),
            nightLengthLabel = fmtDuration(nightMinutes),
            remainingOrUntilLabel = remainingOrUntilLabel,
            isDaytime = isDaytime,
            sunriseFrac = (srMin / 1440f).coerceIn(0.01f, 0.97f),
            sunsetFrac = (ssMin / 1440f).coerceIn(0.03f, 0.99f),
            noonFrac = (noonMin / 1440f).coerceIn(0.02f, 0.98f),
            nowFrac = nowFrac,
            dayFraction = (dayMinutes / 1440f).coerceIn(0.04f, 0.98f),
            dayProgress = dayProgress,
            hasValidTimes = true
        )
    }

    private val COUNTRY_PL_MAP = mapOf(
        "poland" to "Polska", "germany" to "Niemcy", "czech republic" to "Czechy",
        "czechia" to "Czechy", "slovakia" to "Słowacja", "ukraine" to "Ukraina",
        "lithuania" to "Litwa", "belarus" to "Białoruś", "united kingdom" to "Wielka Brytania",
        "uk" to "Wielka Brytania", "united states of america" to "USA", "usa" to "USA",
        "italy" to "Włochy", "spain" to "Hiszpania", "france" to "Francja",
        "austria" to "Austria", "switzerland" to "Szwajcaria", "norway" to "Norwegia",
        "sweden" to "Szwecja", "netherlands" to "Holandia", "belgium" to "Belgia",
        "croatia" to "Chorwacja", "greece" to "Grecja", "portugal" to "Portugalia",
        "hungary" to "Węgry", "romania" to "Rumunia", "bulgaria" to "Bułgaria",
        "turkey" to "Turcja", "egypt" to "Egipt", "ireland" to "Irlandia",
        "denmark" to "Dania", "finland" to "Finlandia"
    )

    fun formatLocationHeader(location: WeatherLocation): LocationHeaderText {
        val rawCountry = location.country.trim()
        val countryPl = COUNTRY_PL_MAP[rawCountry.lowercase(Locale.ROOT)] ?: rawCountry

        val cleanTz = location.tzId.trim()
        var localTimeStr = if (cleanTz.isNotBlank()) {
            runCatching {
                val tz = TimeZone.getTimeZone(cleanTz)
                val isValid = tz.id != "GMT" ||
                    cleanTz.equals("GMT", ignoreCase = true) ||
                    cleanTz.equals("UTC", ignoreCase = true) ||
                    cleanTz.startsWith("GMT+", ignoreCase = true) ||
                    cleanTz.startsWith("GMT-", ignoreCase = true)
                if (isValid) {
                    SimpleDateFormat("HH:mm", Locale("pl", "PL")).apply {
                        timeZone = tz
                    }.format(Date())
                } else ""
            }.getOrDefault("")
        } else ""

        if (localTimeStr.isBlank() && !location.localtime.isNullOrBlank()) {
            localTimeStr = location.localtime.split(' ', 'T').getOrNull(1)?.take(5).orEmpty()
        }

        val subtitleParts = listOfNotNull(
            countryPl.takeIf { it.isNotBlank() },
            localTimeStr.takeIf { it.isNotBlank() }?.let { "czas lokalny $it" }
        )

        var regionPl = location.region.trim()
        if (regionPl.isNotBlank()) {
            val regNorm = normalizeRegion(regionPl)
            for ((plKey, aliases) in WeatherConstants.REGION_ALIASES) {
                if (normalizeRegion(plKey) == regNorm || aliases.any { normalizeRegion(it) == regNorm }) {
                    regionPl = plKey.replaceFirstChar { it.titlecase(Locale("pl", "PL")) }
                    break
                }
            }
        }
        val cityName = location.name.trim()
        val showRegion = regionPl.isNotBlank() && normalizeRegion(regionPl) != normalizeRegion(cityName)
        return LocationHeaderText(
            subtitle = subtitleParts.joinToString(" · "),
            title = if (showRegion) "$cityName, $regionPl" else cityName
        )
    }

    fun formatLocationDetailsLabel(location: WeatherLocation): String {
        val parts = mutableListOf<String>()
        val gminaOrCity = location.name.trim()
        if (gminaOrCity.isNotBlank()) {
            parts += gminaOrCity
        }
        val rawCountry = location.country.trim()
        val countryPl = COUNTRY_PL_MAP[rawCountry.lowercase(Locale.ROOT)] ?: rawCountry
        val isPoland = countryPl.equals("Polska", ignoreCase = true) || rawCountry.isBlank()

        val rawCounty = location.county.trim()
        if (rawCounty.isNotBlank() && !rawCounty.equals(gminaOrCity, ignoreCase = true)) {
            val powiatLabel = if (isPoland && !rawCounty.contains("powiat", ignoreCase = true)) {
                "powiat $rawCounty"
            } else {
                rawCounty
            }
            parts += powiatLabel
        } else {
            val region = location.region.trim()
            if (region.isNotBlank() && !region.equals(gminaOrCity, ignoreCase = true)) {
                parts += region
            }
        }

        if (countryPl.isNotBlank()) {
            parts += countryPl
        }
        return parts.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(", ")
    }

    fun parseClockMinutes(raw: String?): Int? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return null
        val match = Regex("(\\d{1,2}):(\\d{2})(?:\\s*(AM|PM))?", RegexOption.IGNORE_CASE).find(clean) ?: return null
        var h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        val amPm = match.groupValues[3]
        if (amPm.isNotBlank()) {
            val up = amPm.uppercase(Locale.US)
            if (up == "PM" && h < 12) h += 12
            if (up == "AM" && h == 12) h = 0
        }
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    /**
     * NOAA solar equation calculating local sunrise & sunset ("HH:mm") for given coordinates,
     * calendar date ("yyyy-MM-dd") and IANA timezone. Provides exact astronomical fallback when
     * a weather provider omits or hardcodes sun times.
     */
    fun computeSunTimes(
        lat: Double,
        lon: Double,
        dateStr: String,
        tzId: String = "Europe/Warsaw"
    ): Pair<String, String> {
        val tz = TimeZone.getTimeZone(tzId.ifBlank { "Europe/Warsaw" })
        val cal = Calendar.getInstance(tz).apply {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.parse(dateStr.take(10))
            }.getOrNull()
            if (parsed != null) time = parsed
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR).toDouble()
        val tzOffsetHours = tz.getOffset(cal.timeInMillis) / 3_600_000.0
        val degToRad = Math.PI / 180.0
        val radToDeg = 180.0 / Math.PI
        val zenithDeg = 90.833 // Official sunrise/sunset

        fun calcEvent(isSunrise: Boolean): String {
            val lngHour = lon / 15.0
            val t = dayOfYear + ((if (isSunrise) 6.0 else 18.0) - lngHour) / 24.0
            val meanAnomaly = (0.9856 * t) - 3.289
            var trueLong = meanAnomaly +
                (1.916 * sin(meanAnomaly * degToRad)) +
                (0.020 * sin(2.0 * meanAnomaly * degToRad)) +
                282.634
            trueLong = ((trueLong % 360.0) + 360.0) % 360.0

            var rightAsc = radToDeg * atan(0.91764 * tan(trueLong * degToRad))
            rightAsc = ((rightAsc % 360.0) + 360.0) % 360.0
            val lQuadrant = floor(trueLong / 90.0) * 90.0
            val raQuadrant = floor(rightAsc / 90.0) * 90.0
            rightAsc = (rightAsc + (lQuadrant - raQuadrant)) / 15.0

            val sinDec = 0.39782 * sin(trueLong * degToRad)
            val cosDec = cos(asin(sinDec))
            val cosH = (cos(zenithDeg * degToRad) - (sinDec * sin(lat * degToRad))) /
                (cosDec * cos(lat * degToRad))

            if (cosH > 1.0) {
                // Polar night: sun never rises -> 00:00..00:00
                return "00:00"
            }
            if (cosH < -1.0) {
                // Polar day: sun never sets -> 00:00..23:59
                return if (isSunrise) "00:00" else "23:59"
            }

            val hDeg = if (isSunrise) {
                360.0 - radToDeg * acos(cosH)
            } else {
                radToDeg * acos(cosH)
            }
            val hHours = hDeg / 15.0
            val localMeanTime = hHours + rightAsc - (0.06571 * t) - 6.622
            val ut = ((localMeanTime - lngHour) % 24.0 + 24.0) % 24.0
            val localT = ((ut + tzOffsetHours) % 24.0 + 24.0) % 24.0
            val totalMin = (localT * 60.0).roundToInt().coerceIn(0, 1439)
            return String.format(Locale.US, "%02d:%02d", totalMin / 60, totalMin % 60)
        }

        return Pair(calcEvent(isSunrise = true), calcEvent(isSunrise = false))
    }

    fun isDayAtMinutes(clockMin: Int, sunriseMin: Int, sunsetMin: Int): Boolean {
        if (sunriseMin == 0 && sunsetMin >= 1439) return true
        if (sunriseMin == sunsetMin) return false
        return if (sunriseMin < sunsetMin) {
            clockMin in sunriseMin until sunsetMin
        } else {
            clockMin >= sunriseMin || clockMin < sunsetMin
        }
    }

    fun resolveIsNightByAstro(
        weather: WeatherApiResponse?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (weather == null) return false
        val tzId = weather.location.tzId.ifBlank { "Europe/Warsaw" }
        val tz = TimeZone.getTimeZone(tzId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(cal.time)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val todayForecast = weather.forecastDays.firstOrNull { it.date == dateStr }
            ?: weather.forecastDays.firstOrNull()

        val rawSunrise = todayForecast?.astro?.sunrise
        val rawSunset = todayForecast?.astro?.sunset
        var sunriseMin = parseClockMinutes(rawSunrise)
        var sunsetMin = parseClockMinutes(rawSunset)

        val lat = weather.location.lat
        val lon = weather.location.lon
        if ((sunriseMin == null || sunsetMin == null) && lat != null && lon != null) {
            val computed = computeSunTimes(lat, lon, dateStr, tzId)
            sunriseMin = parseClockMinutes(computed.first)
            sunsetMin = parseClockMinutes(computed.second)
        }

        if (sunriseMin != null && sunsetMin != null) {
            return !isDayAtMinutes(nowMin, sunriseMin, sunsetMin)
        }
        return weather.current.isDay == 0
    }

    fun flipConditionForDayNight(condition: WeatherCondition, isDay: Boolean): WeatherCondition {
        val targetFolder = if (isDay) "/day/" else "/night/"
        val oppositeFolder = if (isDay) "/night/" else "/day/"
        val fixedIcon = when {
            condition.icon.contains(oppositeFolder) -> condition.icon.replace(oppositeFolder, targetFolder)
            condition.icon.isBlank() -> {
                val pngCode = WeatherConstants.WEATHER_PNG_CODE_MAP[condition.code] ?: "113"
                "//cdn.weatherapi.com/weather/64x64/${if (isDay) "day" else "night"}/$pngCode.png"
            }
            else -> condition.icon
        }
        val fixedText = translateWeatherCondition(condition.code, isDay, condition.text)
        return condition.copy(text = fixedText, icon = fixedIcon)
    }

    fun withLiveDayNight(
        weather: WeatherApiResponse,
        nowMs: Long = System.currentTimeMillis()
    ): WeatherApiResponse {
        val isNight = resolveIsNightByAstro(weather, nowMs)
        val liveIsDay = if (isNight) 0 else 1
        val cur = weather.current
        val updatedCond = flipConditionForDayNight(cur.condition, liveIsDay == 1)
        if (cur.isDay == liveIsDay && cur.condition == updatedCond) {
            return weather
        }
        return weather.copy(
            current = cur.copy(
                isDay = liveIsDay,
                condition = updatedCond
            )
        )
    }
}
