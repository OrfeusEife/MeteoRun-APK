package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.example.data.local.UserPreferencesState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.data.background.MeteoBackgroundScheduler
import com.example.data.local.MeteoSystemNotifier
import com.example.data.local.PreferencesRepository
import com.example.data.local.WeatherCacheStore
import com.example.data.network.RsoService
import com.example.domain.RunnerMath
import com.example.ui.components.loadWeatherIconBitmap
import com.example.ui.components.peekWeatherIconBitmap
import com.example.model.MobileTabId
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertSeverity
import com.example.model.WeatherApiResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class WidgetAlertStatus(
    val level: Int,          // 0 = brak (zielony), 1 = 1° (żółty), 2 = 2° (pomarańczowy), 3 = 3° (czerwony), 4 = Info RSO (niebieski)
    val isUpcoming: Boolean,
    val title: String,
    val badgeText: String
)

object WidgetAlertHelper {
    const val LEVEL_RCB = 5

    fun dotColorForLevel(level: Int): Color = when (level) {
        LEVEL_RCB -> Color(0xFFEF4444) // ALERT RCB (czerwony, najwyższy priorytet)
        3 -> Color(0xFFEF4444) // 3° Alarm (czerwony)
        2 -> Color(0xFFF97316) // 2° Ostrzeżenie (pomarańczowy)
        1 -> Color(0xFFFACC15) // 1° Ostrzeżenie (żółty)
        4 -> Color(0xFF38BDF8) // Info / Komunikat RSO (niebieski)
        -1 -> Color(0xFF94A3B8) // Brak danych (szary)
        else -> Color(0xFF22C55E) // Spokojnie (zielony)
    }

    fun formatBadge(level: Int, isUpcoming: Boolean): String = when (level) {
        LEVEL_RCB -> if (isUpcoming) "Wkrótce RCB" else "ALERT RCB"
        3 -> if (isUpcoming) "Wkrótce 3°" else "3° Alarm"
        2 -> if (isUpcoming) "Wkrótce 2°" else "2° Ostrz."
        1 -> if (isUpcoming) "Wkrótce 1°" else "1° Ostrz."
        4 -> if (isUpcoming) "Wkrótce Alert" else "Alert"
        -1 -> "Brak danych"
        else -> "Brak alertów"
    }

    fun resolve(
        weather: WeatherApiResponse,
        rsoAlerts: List<RegionalAlert>,
        nowMs: Long = System.currentTimeMillis(),
        sourcesComplete: Boolean = true,
        rsoNotices: List<RegionalAlert> = emptyList()
    ): WidgetAlertStatus {
        val loc = weather.location
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")

        if (isPoland && RsoService.resolveLocationVoivodeship(loc) != null) {
            val combined = RsoService.mergeAlertsAndRcbNotices(rsoAlerts, rsoNotices, nowMs)
            val matching = runCatching {
                RsoService.resolveAlertsForLocation(combined, loc, nowMs)
            }.getOrElse { emptyList() }

            if (matching.isNotEmpty()) {
                val sorted = matching.sortedWith(
                    compareByDescending<RegionalAlert> { RsoService.isActiveRcbAlarm(it, nowMs) }
                        .thenByDescending {
                            it.degree ?: when (it.severity) {
                                RegionalAlertSeverity.HIGH -> 3
                                RegionalAlertSeverity.MEDIUM -> 2
                                RegionalAlertSeverity.LOW -> 1
                                RegionalAlertSeverity.INFO -> 0
                            }
                        }
                        .thenByDescending { RsoService.isAlertOngoing(it, nowMs) }
                )
                val top = sorted.first()
                val isRcb = RsoService.isActiveRcbAlarm(top, nowMs)
                val isOngoing = RsoService.isAlertOngoing(top, nowMs)
                val isUpcoming = !isOngoing
                val level = when {
                    isRcb -> LEVEL_RCB
                    top.degree == 3 || top.severity == RegionalAlertSeverity.HIGH -> 3
                    top.degree == 2 || top.severity == RegionalAlertSeverity.MEDIUM -> 2
                    top.degree == 1 || top.severity == RegionalAlertSeverity.LOW -> 1
                    else -> 4
                }
                val title = if (isRcb) {
                    RsoService.stripRedundantRcbPrefix(top.title).ifBlank { "Alert RCB" }
                } else {
                    top.title.ifBlank { "Alert meteo" }
                }
                return WidgetAlertStatus(
                    level = level,
                    isUpcoming = isUpcoming,
                    title = title,
                    badgeText = formatBadge(level, isUpcoming)
                )
            }
        }

        // Dla Polski źródłem są wyłącznie IMGW i RSO (jak w zakładce Alerty); alerty dostawcy tylko poza Polską.
        val foreign = if (isPoland) emptyList<com.example.model.WeatherAlert>() else weather.alerts.filter { a ->
            val locOk = RunnerMath.alertMatchesLocation(a, loc.name, loc.region) != false
            val expMs = RsoService.parsePlDateTime(a.expires)
            val notExpired = expMs == null || expMs >= nowMs
            locOk && notExpired
        }
        if (foreign.isNotEmpty()) {
            val topForeign = foreign.sortedWith(
                compareByDescending<com.example.model.WeatherAlert> { alert ->
                    val s = alert.severity.orEmpty().lowercase(Locale.ROOT)
                    when {
                        s.contains("extreme") || s.contains("severe") || s.contains("red") || s.contains("3") -> 3
                        s.contains("moderate") || s.contains("orange") || s.contains("2") -> 2
                        s.contains("minor") || s.contains("yellow") || s.contains("1") -> 1
                        else -> 0
                    }
                }.thenByDescending { alert ->
                    val effMs = RsoService.parsePlDateTime(alert.effective)
                    effMs == null || effMs <= nowMs
                }
            ).first()

            val effMs = RsoService.parsePlDateTime(topForeign.effective)
            val isUpcoming = effMs != null && effMs > nowMs
            val s = topForeign.severity.orEmpty().lowercase(Locale.ROOT)
            val level = when {
                s.contains("extreme") || s.contains("severe") || s.contains("red") || s.contains("3") -> 3
                s.contains("moderate") || s.contains("orange") || s.contains("2") -> 2
                s.contains("minor") || s.contains("yellow") || s.contains("1") -> 1
                else -> 4
            }
            val title = (topForeign.event ?: topForeign.headline ?: "Ostrzeżenie meteo").trim()
            return WidgetAlertStatus(
                level = level,
                isUpcoming = isUpcoming,
                title = title,
                badgeText = formatBadge(level, isUpcoming)
            )
        }

        if (isPoland && !sourcesComplete) {
            return WidgetAlertStatus(
                level = -1,
                isUpcoming = false,
                title = "Nie udało się sprawdzić ostrzeżeń",
                badgeText = formatBadge(-1, false)
            )
        }

        return WidgetAlertStatus(
            level = 0,
            isUpcoming = false,
            title = "Brak ostrzeżeń",
            badgeText = "Brak alertów"
        )
    }
}

object WidgetIconMapper {
    fun mapConditionToGlanceIcon(code: Int, isDay: Boolean, condText: String = ""): Int {
        if (code != 1000) {
            when (code) {
                1003 -> return if (isDay) R.drawable.ic_weather_cloudy_day else R.drawable.ic_weather_cloudy_night
                1006 -> return R.drawable.ic_weather_cloudy
                1009 -> return R.drawable.ic_weather_overcast
                1030, 1135 -> return R.drawable.ic_weather_fog
                1147 -> return R.drawable.ic_weather_freezing_fog
                1150, 1153 -> return R.drawable.ic_weather_drizzle
                1063, 1180, 1186, 1240 -> return if (isDay) R.drawable.ic_weather_rain_day else R.drawable.ic_weather_rain_night
                1183, 1189 -> return R.drawable.ic_weather_rain
                1192, 1195, 1243, 1246 -> return R.drawable.ic_weather_heavy_rain
                1072, 1168, 1171, 1198, 1201 -> return R.drawable.ic_weather_freezing_rain
                1069, 1204, 1207, 1249, 1252 -> return R.drawable.ic_weather_sleet
                1066, 1210, 1216, 1255 -> return if (isDay) R.drawable.ic_weather_snow_day else R.drawable.ic_weather_snow_night
                1213, 1219 -> return R.drawable.ic_weather_snow
                1114, 1117, 1222, 1225, 1258 -> return R.drawable.ic_weather_blizzard
                1237, 1261, 1264 -> return R.drawable.ic_weather_hail
                1087, 1273, 1276 -> return R.drawable.ic_weather_thunder
                1279, 1282 -> return R.drawable.ic_weather_thunder_snow
            }
        }

        val lower = condText.lowercase(Locale.ROOT).trim()
        if (lower.isNotEmpty()) {
            val hasSnow = lower.contains("śnieg") || lower.contains("snieg") || lower.contains("snow") || lower.contains("flurries")
            val hasRain = lower.contains("deszcz") || lower.contains("rain") || lower.contains("opad")
            val hasFreezing = lower.contains("marzn") || lower.contains("freezing") || lower.contains("gołoled")
            val hasFog = lower.contains("mgł") || lower.contains("mgl") || lower.contains("szadź") || lower.contains("szadz") ||
                lower.contains("zamgl") || lower.contains("fog") || lower.contains("mist") || lower.contains("haze") || lower.contains("smog")
            return when {
                hasFreezing && hasFog -> R.drawable.ic_weather_freezing_fog
                hasFreezing -> R.drawable.ic_weather_freezing_rain
                lower.contains("burz") || lower.contains("thunder") || lower.contains("tstorm") ->
                    if (hasSnow) R.drawable.ic_weather_thunder_snow else R.drawable.ic_weather_thunder
                lower.contains("grad") || lower.contains("hail") || lower.contains("krup") || lower.contains("ice pellet") ->
                    R.drawable.ic_weather_hail
                (hasRain && hasSnow) || lower.contains("sleet") || lower.contains("wintry") ->
                    R.drawable.ic_weather_sleet
                lower.contains("zawie") || lower.contains("zamie") || lower.contains("blizzard") || lower.contains("śnieżyc") ||
                    (hasSnow && (lower.contains("ciężk") || lower.contains("siln") || lower.contains("obfit") || lower.contains("heavy"))) ->
                    R.drawable.ic_weather_blizzard
                hasSnow -> R.drawable.ic_weather_snow
                lower.contains("mżawk") || lower.contains("mzawk") || lower.contains("drizzle") ->
                    R.drawable.ic_weather_drizzle
                lower.contains("ulew") || lower.contains("heavy rain") || lower.contains("silny deszcz") || lower.contains("oberwanie") ->
                    R.drawable.ic_weather_heavy_rain
                hasRain || lower.contains("przelotn") || lower.contains("shower") ->
                    R.drawable.ic_weather_rain
                hasFog -> R.drawable.ic_weather_fog
                lower.contains("bezchmurn") || lower.contains("słonecz") || lower.contains("slonecz") || lower.contains("clear") || lower.contains("sunny") ->
                    if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
                lower.contains("całkowit") || lower.contains("overcast") -> R.drawable.ic_weather_overcast
                lower.contains("częściow") || lower.contains("przejaśn") || lower.contains("umiarkow") || lower.contains("partly") ->
                    if (isDay) R.drawable.ic_weather_cloudy_day else R.drawable.ic_weather_cloudy_night
                lower.contains("pochmurn") || lower.contains("zachmurz") || lower.contains("chmur") || lower.contains("cloud") ->
                    R.drawable.ic_weather_cloudy
                lower.contains("wiatr") || lower.contains("wind") -> R.drawable.ic_weather_wind
                else -> if (code == 1000) {
                    if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
                } else {
                    R.drawable.ic_weather_cloudy
                }
            }
        }

        return if (code == 1000) {
            if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
        } else {
            R.drawable.ic_weather_cloudy
        }
    }
}

data class WidgetHourlySlot(
    val hourLabel: String,
    val tempC: Int,
    val iconRes: Int,
    val precipHint: String = "",
    val code: Int = 1000,
    val isDay: Boolean = true,
    val condText: String = "",
    val cdnUrl: String = "",
    val iconBitmap: Bitmap? = null,
    val windKph: Int = 0
)

private fun widgetIcon(bitmap: Bitmap?, iconRes: Int): ImageProvider =
    if (bitmap != null) ImageProvider(bitmap) else ImageProvider(iconRes)

object WidgetHourlyHelper {
    fun extractUpcomingHours(
        weather: WeatherApiResponse?,
        nowMs: Long = System.currentTimeMillis(),
        maxHours: Int = 5
    ): List<WidgetHourlySlot> {
        if (weather == null || maxHours <= 0) return emptyList()
        val allHours = weather.forecastDays.flatMap { it.hour }
        if (allHours.isEmpty()) return emptyList()

        val tzId = weather.location.tzId.trim()
        val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
        val nowHourPrefix = SimpleDateFormat("yyyy-MM-dd HH", Locale.US).apply {
            timeZone = tz
        }.format(Date(nowMs))

        val strictlyUpcoming = allHours.filter {
            it.time.replace('T', ' ').take(13) > nowHourPrefix
        }
        val selected = when {
            strictlyUpcoming.isNotEmpty() -> strictlyUpcoming.take(maxHours)
            else -> allHours.filter {
                it.time.replace('T', ' ').take(13) >= nowHourPrefix
            }.ifEmpty { allHours }.take(maxHours)
        }

        return selected.map { h ->
            val normalized = h.time.replace('T', ' ').trim()
            val hhmm = normalized.split(' ').getOrNull(1)?.take(5)
                ?.takeIf { it.length >= 4 }
                ?: normalized.takeLast(5)
            val precipHint = when {
                h.precipMm >= 0.1 -> String.format(Locale.US, "%.1f", h.precipMm).replace('.', ',') + "mm"
                (h.chanceOfRain ?: 0) >= 25 -> "${h.chanceOfRain}%"
                else -> ""
            }
            WidgetHourlySlot(
                hourLabel = hhmm,
                tempC = h.tempC.roundToInt(),
                iconRes = WidgetIconMapper.mapConditionToGlanceIcon(
                    code = h.condition.code,
                    isDay = h.isDay == 1,
                    condText = h.condition.text
                ),
                precipHint = precipHint,
                code = h.condition.code,
                isDay = h.isDay == 1,
                condText = RunnerMath.translateWeatherCondition(h.condition.code, h.isDay == 1, h.condition.text),
                cdnUrl = h.condition.icon,
                windKph = h.windKph.roundToInt()
            )
        }
    }
}

object WidgetBackgroundMapper {
    fun drawableForOpacity(opacityPercent: Int): Int {
        val snapped = ((opacityPercent.coerceIn(0, 100) / 5.0).roundToInt() * 5).coerceIn(0, 100)
        return when (snapped) {
            0 -> R.drawable.widget_bg_round_0
            5 -> R.drawable.widget_bg_round_5
            10 -> R.drawable.widget_bg_round_10
            15 -> R.drawable.widget_bg_round_15
            20 -> R.drawable.widget_bg_round_20
            25 -> R.drawable.widget_bg_round_25
            30 -> R.drawable.widget_bg_round_30
            35 -> R.drawable.widget_bg_round_35
            40 -> R.drawable.widget_bg_round_40
            45 -> R.drawable.widget_bg_round_45
            50 -> R.drawable.widget_bg_round_50
            55 -> R.drawable.widget_bg_round_55
            60 -> R.drawable.widget_bg_round_60
            65 -> R.drawable.widget_bg_round_65
            70 -> R.drawable.widget_bg_round_70
            75 -> R.drawable.widget_bg_round_75
            80 -> R.drawable.widget_bg_round_80
            85 -> R.drawable.widget_bg_round_85
            90 -> R.drawable.widget_bg_round_90
            95 -> R.drawable.widget_bg_round_95
            else -> R.drawable.widget_bg_round_100
        }
    }
}

internal fun buildWidgetLaunchIntent(context: Context, tab: MobileTabId): Intent {
    return Intent(context, MainActivity::class.java).apply {
        action = "com.example.meteorun.ACTION_OPEN_FROM_WIDGET_${tab.wire}"
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MeteoSystemNotifier.EXTRA_OPEN_TAB, tab.wire)
        putExtra(MeteoSystemNotifier.EXTRA_SCROLL_TOP, true)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching { MeteoBackgroundScheduler.triggerImmediateCheck(context) }
        MeteoWidgetUpdater.updateAllWidgets(context)
    }
}

private val WIDGET_SIZE_COMPACT = DpSize(200.dp, 100.dp)
private val WIDGET_SIZE_WIDE = DpSize(285.dp, 105.dp)
private val WIDGET_SIZE_TALL = DpSize(230.dp, 165.dp)
private val WIDGET_SIZE_XL = DpSize(240.dp, 225.dp)

internal val COLOR_TEXT_PRIMARY = ColorProvider(Color(0xFFF8FAFC), Color(0xFFF8FAFC))
internal val COLOR_TEXT_SECONDARY = ColorProvider(Color(0xFFE2E8F0), Color(0xFFE2E8F0))
internal val COLOR_TEXT_MUTED = ColorProvider(Color(0xFF94A3B8), Color(0xFF94A3B8))
internal val COLOR_TEXT_TELEMETRY = ColorProvider(Color(0xFFCBD5E1), Color(0xFFCBD5E1))
internal val COLOR_BRAND_ACCENT = ColorProvider(Color(0xFF38BDF8), Color(0xFF38BDF8))
internal val COLOR_PILL_BG = ColorProvider(Color(0x401E293B), Color(0x401E293B))

private data class WeatherWidgetData(
    val city: String,
    val temp: Int,
    val feels: Int,
    val condText: String,
    val windKph: Int,
    val precipStr: String,
    val humidity: Int,
    val pressure: Int,
    val rsoLevel: Int,
    val rsoUpcoming: Boolean,
    val rsoTitle: String,
    val bgDrawableRes: Int,
    val weatherIconRes: Int,
    val weatherIconBitmap: Bitmap?,
    val rsoDotColor: Color,
    val rsoBadge: String,
    val rsoSummaryLine: String,
    val upcomingHoursWithIcons: List<WidgetHourlySlot>
)

internal data class WidgetRunnerInsight(
    val score: Double?,
    val scoreText: String,
    val scoreColor: Color,
    val statusBadge: String,
    val windowTime: String,
    val windowNote: String,
    val fullText: String
)

internal fun scoreColorForRunning(score: Double?): Color = when {
    score == null -> Color(0xFF94A3B8)
    score >= 8.0 -> Color(0xFF34D399)
    score >= 6.0 -> Color(0xFF38BDF8)
    score >= 4.0 -> Color(0xFFFBBF24)
    else -> Color(0xFFF87171)
}

internal fun resolveWidgetRunnerInsight(
    prefs: UserPreferencesState,
    cachedWeather: WeatherApiResponse?
): WidgetRunnerInsight {
    val cur = cachedWeather?.current
    if (cur != null && cachedWeather != null) {
        val todayDay = cachedWeather.forecastDays.firstOrNull()
        val aqi = cur.airQuality?.usEpaIndex ?: 1
        val isDay = !RunnerMath.resolveIsNightByAstro(cachedWeather, System.currentTimeMillis())
        val condText = RunnerMath.translateWeatherCondition(cur.condition.code, isDay, cur.condition.text)
        val dew = cur.dewpointC ?: (cur.tempC - ((100 - cur.humidity) / 5.0))
        val score = RunnerMath.calculateRunningScore(
            t = cur.tempC,
            w = cur.windKph,
            mm = cur.precipMm,
            dp = dew,
            aqi = aqi,
            code = cur.condition.code,
            text = condText,
            dC = todayDay?.day?.dailyChanceOfRain ?: 0,
            dM = todayDay?.day?.totalprecipMm ?: 0.0
        )
        val bestWin = RunnerMath.findBestRunningWindow(
            hours = cachedWeather.forecastDays.flatMap { it.hour },
            days = cachedWeather.forecastDays,
            aqi = aqi,
            fallbackChance = todayDay?.day?.dailyChanceOfRain ?: 0,
            fallbackTotalMm = todayDay?.day?.totalprecipMm ?: 0.0
        )
        val scoreText = "${String.format(Locale.US, "%.1f", score).replace('.', ',')}/10"
        val scoreColor = scoreColorForRunning(score)

        val timeMatch = Regex("""ok\.?\s*(\d{1,2}:\d{2})""").find(bestWin.text)
        val rangeMatch = Regex("""(\d{1,2}:\d{2}\s*[–-]\s*\d{1,2}:\d{2})""").find(bestWin.text)
        val bestTimeScoreMatch = Regex("""ok\.?\s*\d{1,2}:\d{2}\s*\((\d+(?:\.\d+)?/10)\)""").find(bestWin.text)

        val isNowOptimal = bestWin.badge.contains("teraz", ignoreCase = true)
        val statusBadge = when {
            bestWin.badge.isNotBlank() -> bestWin.badge
            score >= 8.0 -> "Świetne warunki"
            score >= 6.0 -> "Dobre warunki"
            score >= 4.0 -> "Umiarkowanie"
            else -> "Trudne warunki"
        }
        val windowTime = when {
            isNowOptimal -> "Teraz"
            timeMatch != null -> "ok. ${timeMatch.groupValues[1]}"
            rangeMatch != null -> rangeMatch.groupValues[1]
            score >= 6.5 -> "Teraz"
            else -> "Sprawdź prognozę"
        }
        val windowNote = when {
            isNowOptimal -> "Optymalna pora na trening"
            bestTimeScoreMatch != null -> "Prognoza okna: ${bestTimeScoreMatch.groupValues[1].replace('.', ',')}"
            bestWin.text.contains("opady", ignoreCase = true) -> "Możliwe opady — zabierz wiatrówkę"
            score >= 6.5 -> "Dobre warunki do biegu teraz"
            else -> bestWin.text.replace('.', ',').take(64)
        }
        return WidgetRunnerInsight(
            score = score,
            scoreText = scoreText,
            scoreColor = scoreColor,
            statusBadge = statusBadge,
            windowTime = windowTime,
            windowNote = windowNote,
            fullText = bestWin.text
        )
    }

    val raw = prefs.lastBestRunWindow.ifBlank { "17:00 – 19:00" }
    val timeMatch = Regex("""ok\.?\s*(\d{1,2}:\d{2})""").find(raw)
    val rangeMatch = Regex("""(\d{1,2}:\d{2}\s*[–-]\s*\d{1,2}:\d{2})""").find(raw)
    val windowTime = when {
        timeMatch != null -> "ok. ${timeMatch.groupValues[1]}"
        rangeMatch != null -> rangeMatch.groupValues[1]
        else -> raw.substringBefore(" (").trim().take(18)
    }
    val note = if (raw.contains("(")) raw.substringAfter("(").removeSuffix(")").trim() else ""
    return WidgetRunnerInsight(
        score = null,
        scoreText = "–",
        scoreColor = scoreColorForRunning(null),
        statusBadge = "Okno biegowe",
        windowTime = windowTime,
        windowNote = note.ifBlank { "Otwórz aplikację po pełną ocenę" },
        fullText = raw
    )
}

internal fun sameWidgetRelevantPrefs(a: UserPreferencesState, b: UserPreferencesState): Boolean {
    return a.lastCity == b.lastCity &&
        a.lastCoords == b.lastCoords &&
        a.weatherProvider == b.weatherProvider &&
        a.iconMode == b.iconMode &&
        a.widgetOpacityPercent == b.widgetOpacityPercent &&
        a.lastWeatherTempC == b.lastWeatherTempC &&
        a.lastWeatherFeelsLikeC == b.lastWeatherFeelsLikeC &&
        a.lastWeatherCondCode == b.lastWeatherCondCode &&
        a.lastWeatherCondText == b.lastWeatherCondText &&
        a.lastWeatherIsDay == b.lastWeatherIsDay &&
        a.lastWeatherWindKph == b.lastWeatherWindKph &&
        a.lastWeatherPrecipMm == b.lastWeatherPrecipMm &&
        a.lastWeatherPrecipChance == b.lastWeatherPrecipChance &&
        a.lastWeatherHumidity == b.lastWeatherHumidity &&
        a.lastWeatherPressureMb == b.lastWeatherPressureMb &&
        a.lastWeatherRsoLevel == b.lastWeatherRsoLevel &&
        a.lastWeatherRsoUpcoming == b.lastWeatherRsoUpcoming &&
        a.lastWeatherRsoTitle == b.lastWeatherRsoTitle &&
        a.lastBestRunWindow == b.lastBestRunWindow &&
        a.lastWeeklyKm == b.lastWeeklyKm &&
        a.lastWeeklyRunsCount == b.lastWeeklyRunsCount
}

private suspend fun loadWeatherWidgetData(
    context: Context,
    prefs: UserPreferencesState,
    loadBitmaps: Boolean
): WeatherWidgetData {
        val city = prefs.lastCity.ifBlank { "Warszawa" }
        val temp = prefs.lastWeatherTempC.roundToInt()
        val feels = prefs.lastWeatherFeelsLikeC.roundToInt()
        val cachedWeather = WeatherCacheStore.readWeather(context)
            ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
            ?.weather
        val condCode = prefs.lastWeatherCondCode
        val isDay = if (cachedWeather != null) {
            !RunnerMath.resolveIsNightByAstro(cachedWeather, System.currentTimeMillis())
        } else {
            prefs.lastWeatherIsDay
        }
        val condText = RunnerMath.translateWeatherCondition(
            condCode,
            isDay,
            prefs.lastWeatherCondText.ifBlank { "Słonecznie" }
        )
        val windKph = prefs.lastWeatherWindKph.roundToInt()
        val precipMm = prefs.lastWeatherPrecipMm
        val precipChance = prefs.lastWeatherPrecipChance
        val precipStr = if (precipMm > 0.0) {
            String.format(Locale.US, "%.1f", precipMm).replace('.', ',') + " mm"
        } else {
            "$precipChance%"
        }
        val humidity = prefs.lastWeatherHumidity
        val pressure = prefs.lastWeatherPressureMb.roundToInt()
        val rsoLevel = prefs.lastWeatherRsoLevel
        val rsoUpcoming = prefs.lastWeatherRsoUpcoming
        val rsoTitle = prefs.lastWeatherRsoTitle.ifBlank { "Alert" }

        val opacityPercent = prefs.widgetOpacityPercent.coerceIn(0, 100)
        val bgDrawableRes = WidgetBackgroundMapper.drawableForOpacity(opacityPercent)

        val weatherIconRes = WidgetIconMapper.mapConditionToGlanceIcon(condCode, isDay, condText)
        val rsoDotColor = WidgetAlertHelper.dotColorForLevel(rsoLevel)
        val rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, rsoUpcoming)
        val rsoSummaryLine = when (rsoLevel) {
            0 -> "Brak aktywnych alertów"
            WidgetAlertHelper.LEVEL_RCB -> {
                val cleanTitle = RsoService.stripRedundantRcbPrefix(rsoTitle)
                if (cleanTitle.isNotBlank()) "$rsoBadge · $cleanTitle" else rsoBadge
            }
            else -> "$rsoBadge · $rsoTitle"
        }
        val upcomingHours = WidgetHourlyHelper.extractUpcomingHours(
            weather = cachedWeather,
            nowMs = System.currentTimeMillis(),
            maxHours = 5
        )

        // Szybki start: najpierw natychmiastowa pamięć podręczna / wektorowe drawables, potem pełne bitmapy.
        val iconMode = prefs.iconMode
        val iconCdnUrl = cachedWeather?.current?.condition?.icon.orEmpty()
        val (weatherIconBitmap, upcomingHoursWithIcons) = if (!loadBitmaps) {
            val mainPeek = peekWeatherIconBitmap(iconMode, condCode, isDay, condText, iconCdnUrl, 160)
            val hoursPeek = upcomingHours.map { slot ->
                slot.copy(iconBitmap = peekWeatherIconBitmap(iconMode, slot.code, slot.isDay, slot.condText, slot.cdnUrl, 72))
            }
            mainPeek to hoursPeek
        } else {
            coroutineScope {
                val mainDeferred = async {
                    loadWeatherIconBitmap(context, iconMode, condCode, isDay, condText, iconCdnUrl, 160)
                }
                val hourDeferred = upcomingHours.map { slot ->
                    async { loadWeatherIconBitmap(context, iconMode, slot.code, slot.isDay, slot.condText, slot.cdnUrl, 72) }
                }
                val hourBitmaps = hourDeferred.awaitAll()
                mainDeferred.await() to upcomingHours.mapIndexed { i, slot -> slot.copy(iconBitmap = hourBitmaps[i]) }
            }
        }

    return WeatherWidgetData(
        city = city, temp = temp, feels = feels, condText = condText, windKph = windKph,
        precipStr = precipStr, humidity = humidity, pressure = pressure,
        rsoLevel = rsoLevel, rsoUpcoming = rsoUpcoming, rsoTitle = rsoTitle,
        bgDrawableRes = bgDrawableRes, weatherIconRes = weatherIconRes,
        weatherIconBitmap = weatherIconBitmap, rsoDotColor = rsoDotColor, rsoBadge = rsoBadge,
        rsoSummaryLine = rsoSummaryLine, upcomingHoursWithIcons = upcomingHoursWithIcons
    )
}

class MeteoWeatherWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = PreferencesRepository(context)
        val initialPrefs = prefsRepo.preferencesFlow.first()
        val initial = loadWeatherWidgetData(context, initialPrefs, loadBitmaps = false)
        var isFirst = true
        val dataFlow = prefsRepo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val fast = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadWeatherWidgetData(context, prefs, loadBitmaps = false)
                    }
                    emit(fast)
                    val missingIcon = fast.weatherIconBitmap == null || fast.upcomingHoursWithIcons.any { it.iconBitmap == null }
                    if (missingIcon) {
                        val rich = loadWeatherWidgetData(context, prefs, loadBitmaps = true)
                        emit(rich)
                    }
                }
            }

        provideContent {
            val data by dataFlow.collectAsState(initial)
            with(data) {
            val size = LocalSize.current
            val isXl = size.height >= 220.dp
            val isTall = size.height >= 128.dp
            val isWide = size.width >= 260.dp

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .appWidgetBackground()
                        .cornerRadius(28.dp)
                        .background(ImageProvider(bgDrawableRes))
                        .padding(horizontal = 14.dp, vertical = if (isTall) 11.dp else 8.dp)
                        .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.WEATHER))),
                    verticalAlignment = Alignment.Vertical.Top
                ) {
                    // Header: Miasto, badge, odśwież
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Text(
                            text = city,
                            style = TextStyle(
                                color = COLOR_TEXT_PRIMARY,
                                fontSize = if (isTall) 16.sp else 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                            Text(
                                text = "MeteoRun",
                                style = TextStyle(
                                    color = COLOR_BRAND_ACCENT,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            Spacer(GlanceModifier.width(4.dp))
                            Box(
                                modifier = GlanceModifier
                                    .padding(4.dp)
                                    .clickable(actionRunCallback<RefreshWidgetAction>())
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                                    contentDescription = "Odśwież",
                                    modifier = GlanceModifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Spacer(GlanceModifier.height(if (isTall) 8.dp else 4.dp))

                    // Treść zajmuje tylko pozostałe miejsce, dzięki czemu pasek ostrzeżeń na dole nigdy nie znika.
                    Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    when {
                        isTall -> {
                            // Wszystkie większe/standardowe widżety (4x2, 3x2, 3x3, 4x3, 4x4):
                            // Tylko nagłówek, Hero, prognoza godzinowa i pasek ostrzeżeń (zero wiatru, opadów, wilgotności i ciśnienia!)
                            val heroIconDp = when {
                                isXl -> 64.dp
                                size.height >= 175.dp -> 56.dp
                                else -> 46.dp
                            }
                            val tempSp = when {
                                isXl -> 38.sp
                                size.height >= 175.dp -> 34.sp
                                else -> 28.sp
                            }
                            val hourIconDp = when {
                                isXl -> 26.dp
                                size.height >= 175.dp -> 23.dp
                                else -> 20.dp
                            }
                            val hourPadV = when {
                                isXl -> 10.dp
                                size.height >= 175.dp -> 8.dp
                                else -> 5.dp
                            }

                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = widgetIcon(weatherIconBitmap, weatherIconRes),
                                    contentDescription = condText,
                                    modifier = GlanceModifier.size(heroIconDp)
                                )
                                Spacer(GlanceModifier.width(10.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Row(verticalAlignment = Alignment.Vertical.Bottom) {
                                        Text(
                                            text = "$temp°",
                                            style = TextStyle(
                                                color = COLOR_TEXT_PRIMARY,
                                                fontSize = tempSp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1
                                        )
                                        Spacer(GlanceModifier.width(8.dp))
                                        Text(
                                            text = "Odczuw. $feels°C",
                                            style = TextStyle(
                                                color = COLOR_TEXT_MUTED,
                                                fontSize = if (size.height >= 175.dp) 13.sp else 11.5.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = condText,
                                        style = TextStyle(
                                            color = COLOR_TEXT_SECONDARY,
                                            fontSize = if (size.height >= 175.dp) 14.sp else 12.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(GlanceModifier.defaultWeight())

                            if (upcomingHoursWithIcons.isNotEmpty()) {
                                val slotCount = when {
                                    isWide -> 5
                                    size.width >= 200.dp -> 4
                                    else -> 3
                                }
                                val visibleSlots = upcomingHoursWithIcons.take(slotCount)
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(14.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 8.dp, vertical = hourPadV)
                                ) {
                                    Row(
                                        modifier = GlanceModifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Vertical.CenterVertically
                                    ) {
                                        visibleSlots.forEach { slot ->
                                            Column(
                                                modifier = GlanceModifier.defaultWeight(),
                                                horizontalAlignment = Alignment.Horizontal.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = slot.hourLabel,
                                                    style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 11.sp),
                                                    maxLines = 1
                                                )
                                                Spacer(GlanceModifier.height(2.dp))
                                                Image(
                                                    provider = widgetIcon(slot.iconBitmap, slot.iconRes),
                                                    contentDescription = slot.hourLabel,
                                                    modifier = GlanceModifier.size(hourIconDp)
                                                )
                                                Spacer(GlanceModifier.height(2.dp))
                                                Text(
                                                    text = "${slot.tempC}°",
                                                    style = TextStyle(
                                                        color = COLOR_TEXT_PRIMARY,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(GlanceModifier.defaultWeight())
                        }

                        isWide -> {
                            // Bardzo niski szeroki widżet (np. 4x1): Hero po lewej, prognoza 3h po prawej (bez wiatru/opadów/wilgotności/ciśnienia)
                            val wideHours = upcomingHoursWithIcons.take(3)
                            Row(
                                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Row(
                                    modifier = GlanceModifier.defaultWeight(),
                                    verticalAlignment = Alignment.Vertical.CenterVertically
                                ) {
                                    Image(
                                        provider = widgetIcon(weatherIconBitmap, weatherIconRes),
                                        contentDescription = condText,
                                        modifier = GlanceModifier.size(44.dp)
                                    )
                                    Spacer(GlanceModifier.width(8.dp))
                                    Column(modifier = GlanceModifier.defaultWeight()) {
                                        Row(verticalAlignment = Alignment.Vertical.Bottom) {
                                            Text(
                                                text = "$temp°",
                                                style = TextStyle(
                                                    color = COLOR_TEXT_PRIMARY,
                                                    fontSize = 26.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                maxLines = 1
                                            )
                                            Spacer(GlanceModifier.width(5.dp))
                                            Text(
                                                text = "Odcz. $feels°",
                                                style = TextStyle(
                                                    color = COLOR_TEXT_MUTED,
                                                    fontSize = 11.sp
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = condText,
                                            style = TextStyle(
                                                color = COLOR_TEXT_SECONDARY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (wideHours.isNotEmpty()) {
                                    Spacer(GlanceModifier.width(8.dp))
                                    Box(
                                        modifier = GlanceModifier
                                            .cornerRadius(12.dp)
                                            .background(COLOR_PILL_BG)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                            wideHours.forEachIndexed { idx, slot ->
                                                if (idx > 0) Spacer(GlanceModifier.width(8.dp))
                                                Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                                                    Text(
                                                        text = slot.hourLabel,
                                                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 10.sp),
                                                        maxLines = 1
                                                    )
                                                    Image(
                                                        provider = widgetIcon(slot.iconBitmap, slot.iconRes),
                                                        contentDescription = slot.hourLabel,
                                                        modifier = GlanceModifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "${slot.tempC}°",
                                                        style = TextStyle(
                                                            color = COLOR_TEXT_PRIMARY,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Bardzo niski kompaktowy widżet (bez wiatru/opadów/wilgotności/ciśnienia)
                            Row(
                                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = widgetIcon(weatherIconBitmap, weatherIconRes),
                                    contentDescription = condText,
                                    modifier = GlanceModifier.size(44.dp)
                                )
                                Spacer(GlanceModifier.width(8.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Row(verticalAlignment = Alignment.Vertical.Bottom) {
                                        Text(
                                            text = "$temp°",
                                            style = TextStyle(
                                                color = COLOR_TEXT_PRIMARY,
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "Odcz. $feels°",
                                            style = TextStyle(
                                                color = COLOR_TEXT_MUTED,
                                                fontSize = 11.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = condText,
                                        style = TextStyle(
                                            color = COLOR_TEXT_SECONDARY,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    }

                    // Dolny pasek RSO / Ostrzeżeń (zawsze w 1 linii; czerwone tło dla pilnego ALERT RCB)
                    val isRcbBar = rsoLevel == WidgetAlertHelper.LEVEL_RCB
                    val clearBg = ColorProvider(Color.Transparent, Color.Transparent)
                    val barBg = ColorProvider(Color(0x52EF4444), Color(0x52EF4444))
                    val rowMod = if (isRcbBar) {
                        GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(10.dp)
                            .background(barBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    } else {
                        GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(0.dp)
                            .background(clearBg)
                            .padding(horizontal = 0.dp, vertical = 0.dp)
                    }
                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(9.dp)
                                .cornerRadius(5.dp)
                                .background(ColorProvider(rsoDotColor, rsoDotColor))
                        ) {}
                        Spacer(GlanceModifier.width(6.dp))
                        Text(
                            text = rsoSummaryLine,
                            style = TextStyle(
                                color = if (rsoLevel != 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                fontSize = if (isTall) 12.sp else 11.5.sp,
                                fontWeight = if (rsoLevel != 0) FontWeight.Bold else FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
            }
        }
    }
}

private val widgetReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun isWidgetCacheFresh(context: Context): Boolean {
    val cached = WeatherCacheStore.readWeather(context) ?: return false
    return WeatherCacheStore.isFresh(cached.fetchedAtMs, intervalMinutes = 15)
}

/**
 * Ważne: NIE wolno wywoływać receiver.goAsync() po super.onUpdate(), ponieważ
 * GlanceAppWidgetReceiver.onUpdate() sam zużywa goAsync() i drugie wywołanie zwraca null (NPE).
 */
internal fun syncWidgetBackgroundScheduleAsync(context: Context, triggerNow: Boolean) {
    val appCtx = context.applicationContext
    widgetReceiverScope.launch {
        runCatching {
            val shouldFetch = triggerNow || !isWidgetCacheFresh(appCtx)
            MeteoBackgroundScheduler.syncFromPreferences(appCtx, triggerNow = shouldFetch)
        }
    }
}

class MeteoWeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeteoWeatherWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = true)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = false)
    }
}

private data class RunnerWidgetData(
    val insight: WidgetRunnerInsight,
    val temp: Int,
    val wind: Int,
    val humidity: Int,
    val condText: String,
    val weatherIconRes: Int,
    val weatherIconBitmap: Bitmap?,
    val weeklyKm: String,
    val weeklyRuns: Int,
    val rsoLevel: Int,
    val rsoDotColor: Color,
    val rsoBadge: String,
    val bgDrawableRes: Int
)

private suspend fun loadRunnerWidgetData(
    context: Context,
    prefs: UserPreferencesState,
    loadBitmaps: Boolean
): RunnerWidgetData {
    val cachedWeather = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather
    val insight = resolveWidgetRunnerInsight(prefs, cachedWeather)
    val temp = prefs.lastWeatherTempC.roundToInt()
    val wind = prefs.lastWeatherWindKph.roundToInt()
    val humidity = prefs.lastWeatherHumidity
    val isDay = if (cachedWeather != null) {
        !RunnerMath.resolveIsNightByAstro(cachedWeather, System.currentTimeMillis())
    } else prefs.lastWeatherIsDay
    val condCode = prefs.lastWeatherCondCode
    val condText = RunnerMath.translateWeatherCondition(
        condCode,
        isDay,
        prefs.lastWeatherCondText.ifBlank { "Słonecznie" }
    )
    val iconRes = WidgetIconMapper.mapConditionToGlanceIcon(condCode, isDay, condText)
    val iconCdn = cachedWeather?.current?.condition?.icon.orEmpty()
    val bitmap = if (!loadBitmaps) {
        peekWeatherIconBitmap(prefs.iconMode, condCode, isDay, condText, iconCdn, 120)
    } else {
        loadWeatherIconBitmap(context, prefs.iconMode, condCode, isDay, condText, iconCdn, 120)
    }
    val weeklyKm = String.format(Locale.US, "%.1f", prefs.lastWeeklyKm).replace('.', ',')
    val weeklyRuns = prefs.lastWeeklyRunsCount
    val rsoLevel = prefs.lastWeatherRsoLevel
    val rsoUpcoming = prefs.lastWeatherRsoUpcoming
    val rsoDotColor = WidgetAlertHelper.dotColorForLevel(rsoLevel)
    val rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, rsoUpcoming)
    val bgDrawableRes = WidgetBackgroundMapper.drawableForOpacity(prefs.widgetOpacityPercent.coerceIn(0, 100))

    return RunnerWidgetData(
        insight = insight,
        temp = temp,
        wind = wind,
        humidity = humidity,
        condText = condText,
        weatherIconRes = iconRes,
        weatherIconBitmap = bitmap,
        weeklyKm = weeklyKm,
        weeklyRuns = weeklyRuns,
        rsoLevel = rsoLevel,
        rsoDotColor = rsoDotColor,
        rsoBadge = rsoBadge,
        bgDrawableRes = bgDrawableRes
    )
}

class MeteoRunnerWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = PreferencesRepository(context)
        val initial = loadRunnerWidgetData(context, prefsRepo.preferencesFlow.first(), loadBitmaps = false)
        var isFirst = true
        val dataFlow = prefsRepo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val fast = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadRunnerWidgetData(context, prefs, loadBitmaps = false)
                    }
                    emit(fast)
                    if (fast.weatherIconBitmap == null) {
                        emit(loadRunnerWidgetData(context, prefs, loadBitmaps = true))
                    }
                }
            }

        provideContent {
            val data by dataFlow.collectAsState(initial)
            with(data) {
            val size = LocalSize.current
            val isTall = size.height >= 125.dp
            val scoreColorProvider = ColorProvider(insight.scoreColor, insight.scoreColor)

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .appWidgetBackground()
                        .cornerRadius(24.dp)
                        .background(ImageProvider(bgDrawableRes))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.SPORT))),
                    verticalAlignment = Alignment.Vertical.Top
                ) {
                    // Header: ikona biegacza + nazwa + pigułka oceny z Centrum Biegacza + odśwież
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_runner),
                            contentDescription = "Biegacz",
                            modifier = GlanceModifier.size(16.dp)
                        )
                        Spacer(GlanceModifier.width(5.dp))
                        Text(
                            text = "MeteoRun · Biegacz",
                            style = TextStyle(
                                color = COLOR_BRAND_ACCENT,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (insight.score != null) {
                            Spacer(GlanceModifier.width(4.dp))
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(10.dp)
                                    .background(ColorProvider(insight.scoreColor.copy(alpha = 0.22f), insight.scoreColor.copy(alpha = 0.22f)))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_score),
                                        contentDescription = "Ocena",
                                        modifier = GlanceModifier.size(11.dp)
                                    )
                                    Spacer(GlanceModifier.width(3.dp))
                                    Text(
                                        text = insight.scoreText,
                                        style = TextStyle(
                                            color = scoreColorProvider,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(GlanceModifier.width(3.dp))
                        Box(
                            modifier = GlanceModifier
                                .padding(3.dp)
                                .clickable(actionRunCallback<RefreshWidgetAction>())
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_refresh),
                                contentDescription = "Odśwież",
                                modifier = GlanceModifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(GlanceModifier.height(6.dp))

                    if (isTall) {
                        // Karta 1: Aktualne warunki dla biegacza z ikonami
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .cornerRadius(12.dp)
                                .background(COLOR_PILL_BG)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = widgetIcon(weatherIconBitmap, weatherIconRes),
                                    contentDescription = condText,
                                    modifier = GlanceModifier.size(36.dp)
                                )
                                Spacer(GlanceModifier.width(8.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(
                                        text = "$temp°C",
                                        style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = condText,
                                        style = TextStyle(color = COLOR_TEXT_SECONDARY, fontSize = 11.sp),
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.Horizontal.End) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_wind),
                                            contentDescription = "Wiatr",
                                            modifier = GlanceModifier.size(13.dp)
                                        )
                                        Spacer(GlanceModifier.width(4.dp))
                                        Text(
                                            text = "$wind km/h",
                                            style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(GlanceModifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_humidity),
                                            contentDescription = "Wilgotność",
                                            modifier = GlanceModifier.size(13.dp)
                                        )
                                        Spacer(GlanceModifier.width(4.dp))
                                        Text(
                                            text = "$humidity%",
                                            style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(GlanceModifier.height(5.dp))

                        // Karta 2: Najlepsze okno z Centrum Biegacza
                        val roomyRunner = size.height >= 180.dp
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .cornerRadius(12.dp)
                                .background(COLOR_PILL_BG)
                                .padding(horizontal = 10.dp, vertical = if (roomyRunner) 8.dp else 5.dp)
                        ) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_clock),
                                    contentDescription = "Okno biegowe",
                                    modifier = GlanceModifier.size(if (roomyRunner) 22.dp else 18.dp)
                                )
                                Spacer(GlanceModifier.width(7.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(
                                        text = "${insight.statusBadge} · ${insight.windowTime}",
                                        style = TextStyle(
                                            color = COLOR_TEXT_PRIMARY,
                                            fontSize = if (roomyRunner) 13.sp else 12.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = insight.windowNote,
                                        style = TextStyle(
                                            color = COLOR_TEXT_TELEMETRY,
                                            fontSize = 10.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        // Kompaktowy / szeroki: dwie spójne pigułki obok siebie — zero pustej przestrzeni
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                            verticalAlignment = Alignment.Vertical.CenterVertically
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .cornerRadius(12.dp)
                                    .background(COLOR_PILL_BG)
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_clock),
                                        contentDescription = "Okno biegowe",
                                        modifier = GlanceModifier.size(18.dp)
                                    )
                                    Spacer(GlanceModifier.width(6.dp))
                                    Column(modifier = GlanceModifier.defaultWeight()) {
                                        Text(
                                            text = insight.statusBadge,
                                            style = TextStyle(color = scoreColorProvider, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = insight.windowTime,
                                            style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Spacer(GlanceModifier.width(6.dp))
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(12.dp)
                                    .background(COLOR_PILL_BG)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    Image(
                                        provider = widgetIcon(weatherIconBitmap, weatherIconRes),
                                        contentDescription = condText,
                                        modifier = GlanceModifier.size(26.dp)
                                    )
                                    Spacer(GlanceModifier.width(5.dp))
                                    Column {
                                        Text(
                                            text = "$temp°C",
                                            style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "$wind km/h",
                                            style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 10.sp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    // Stopka: Tygodniowy licznik z ikoną kalendarza + status alertów
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_calendar),
                            contentDescription = "Ten tydzień",
                            modifier = GlanceModifier.size(13.dp)
                        )
                        Spacer(GlanceModifier.width(4.dp))
                        Text(
                            text = "Ten tydzień: $weeklyKm km ($weeklyRuns)",
                            style = TextStyle(
                                color = COLOR_TEXT_TELEMETRY,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        val isRcbBadge = rsoLevel == WidgetAlertHelper.LEVEL_RCB
                        val clearBadgeBg = ColorProvider(Color.Transparent, Color.Transparent)
                        val badgeRowMod = if (isRcbBadge) {
                            GlanceModifier
                                .cornerRadius(8.dp)
                                .background(ColorProvider(Color(0x52EF4444), Color(0x52EF4444)))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        } else {
                            GlanceModifier
                                .cornerRadius(0.dp)
                                .background(clearBadgeBg)
                                .padding(horizontal = 0.dp, vertical = 0.dp)
                        }
                        Row(
                            modifier = badgeRowMod,
                            verticalAlignment = Alignment.Vertical.CenterVertically
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .size(7.dp)
                                    .cornerRadius(4.dp)
                                    .background(ColorProvider(rsoDotColor, rsoDotColor))
                            ) {}
                            Spacer(GlanceModifier.width(4.dp))
                            Text(
                                text = rsoBadge,
                                style = TextStyle(
                                    color = if (rsoLevel != 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (rsoLevel != 0) FontWeight.Bold else FontWeight.Normal
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

class MeteoRunnerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeteoRunnerWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = true)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        syncWidgetBackgroundScheduleAsync(context, triggerNow = false)
    }
}
