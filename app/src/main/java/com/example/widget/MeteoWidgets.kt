package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.example.MainActivity
import com.example.R
import com.example.data.background.MeteoBackgroundScheduler
import com.example.data.local.MeteoSystemNotifier
import com.example.data.local.PreferencesRepository
import com.example.data.local.WeatherCacheStore
import com.example.data.network.RsoService
import com.example.data.network.WeatherNetworkService
import com.example.domain.RunnerMath
import com.example.model.MobileTabId
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertSeverity
import com.example.model.RegionalWarningsState
import com.example.model.WeatherApiResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    fun dotColorForLevel(level: Int): Color = when (level) {
        3 -> Color(0xFFEF4444) // 3° Alarm (czerwony)
        2 -> Color(0xFFF97316) // 2° Ostrzeżenie (pomarańczowy)
        1 -> Color(0xFFFACC15) // 1° Ostrzeżenie (żółty)
        4 -> Color(0xFF38BDF8) // Info / Komunikat RSO (niebieski)
        -1 -> Color(0xFF94A3B8) // Brak danych (szary)
        else -> Color(0xFF22C55E) // Spokojnie (zielony)
    }

    fun formatBadge(level: Int, isUpcoming: Boolean): String = when (level) {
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
        sourcesComplete: Boolean = true
    ): WidgetAlertStatus {
        val loc = weather.location
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")

        if (isPoland && RsoService.resolveLocationVoivodeship(loc) != null) {
            val matching = runCatching {
                RsoService.resolveAlertsForLocation(rsoAlerts, loc, nowMs)
            }.getOrElse { emptyList() }

            if (matching.isNotEmpty()) {
                val sorted = matching.sortedWith(
                    compareByDescending<RegionalAlert> {
                        it.degree ?: when (it.severity) {
                            RegionalAlertSeverity.HIGH -> 3
                            RegionalAlertSeverity.MEDIUM -> 2
                            RegionalAlertSeverity.LOW -> 1
                            RegionalAlertSeverity.INFO -> 0
                        }
                    }.thenByDescending { RsoService.isAlertOngoing(it, nowMs) }
                )
                val top = sorted.first()
                val isOngoing = RsoService.isAlertOngoing(top, nowMs)
                val isUpcoming = !isOngoing
                val level = when {
                    top.degree == 3 || top.severity == RegionalAlertSeverity.HIGH -> 3
                    top.degree == 2 || top.severity == RegionalAlertSeverity.MEDIUM -> 2
                    top.degree == 1 || top.severity == RegionalAlertSeverity.LOW -> 1
                    else -> 4
                }
                val title = top.title.ifBlank { "Alert meteo" }
                return WidgetAlertStatus(
                    level = level,
                    isUpcoming = isUpcoming,
                    title = title,
                    badgeText = formatBadge(level, isUpcoming)
                )
            }
        }

        val foreign = weather.alerts.filter { a ->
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
            title = "Brak aktywnych i nadchodzących ostrzeżeń",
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
    val precipHint: String = ""
)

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
                precipHint = precipHint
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

private fun buildWidgetLaunchIntent(context: Context, tab: MobileTabId): Intent {
    return Intent(context, MainActivity::class.java).apply {
        action = "com.example.meteorun.ACTION_OPEN_FROM_WIDGET_${tab.wire}"
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MeteoSystemNotifier.EXTRA_OPEN_TAB, tab.wire)
        putExtra(MeteoSystemNotifier.EXTRA_SCROLL_TOP, true)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withContext(Dispatchers.IO) {
            val prefsRepo = PreferencesRepository(context)
            val prefs = prefsRepo.preferencesFlow.first()
            val query = prefs.lastCoords.ifBlank { prefs.lastCity.ifBlank { "auto:ip" } }
            val weather = runCatching {
                WeatherNetworkService.fetchForecastSmart(
                    rawQuery = query,
                    preferredDisplayName = prefs.lastCity.takeIf { it.isNotBlank() },
                    apiKey = prefs.weatherApiKey,
                    provider = prefs.weatherProvider
                )
            }.getOrNull()

            if (weather != null) {
                val nowMs = System.currentTimeMillis()
                val wLat = weather.location.lat
                val wLon = weather.location.lon
                val coords = if (wLat != null && wLon != null) {
                    String.format(Locale.US, "%.4f,%.4f", wLat, wLon)
                } else {
                    prefs.lastCoords
                }
                val cacheQueryKey = coords.ifBlank { weather.location.name.ifBlank { query } }
                val cachedRso = WeatherCacheStore.readRso(context)
                val fetchedRso = runCatching { RsoService.fetchRegionalWarnings() }.getOrNull()
                val resolvedRso = if (fetchedRso != null) {
                    val prevRso = RegionalWarningsState(
                        alerts = cachedRso?.alerts.orEmpty(),
                        notices = cachedRso?.notices.orEmpty(),
                        rsoLoaded = cachedRso?.rsoLoaded == true,
                        imgwLoaded = cachedRso?.imgwLoaded == true
                    )
                    val merged = RsoService.mergeWithFallbackState(prevRso, fetchedRso, nowMs)
                    if (merged.rsoLoaded || merged.imgwLoaded) {
                        WeatherCacheStore.saveRso(
                            context = context,
                            alerts = merged.alerts,
                            notices = merged.notices,
                            fetchedAtMs = nowMs,
                            rsoLoaded = merged.rsoLoaded,
                            imgwLoaded = merged.imgwLoaded
                        )
                    }
                    merged
                } else null

                val effectiveAlerts = resolvedRso?.alerts ?: cachedRso?.alerts.orEmpty()
                val sourcesComplete = resolvedRso?.let { it.rsoLoaded && it.imgwLoaded }
                    ?: cachedRso?.let { it.rsoLoaded && it.imgwLoaded }
                    ?: false

                val existingStorm = WeatherCacheStore.readWeather(context)
                    ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, weather.location.name, cacheQueryKey) }
                    ?.stormTelemetry
                WeatherCacheStore.saveWeather(
                    context = context,
                    weather = weather,
                    stormTelemetry = existingStorm,
                    fetchedAtMs = nowMs,
                    provider = prefs.weatherProvider,
                    queryKey = cacheQueryKey
                )

                val cur = weather.current
                val today = weather.forecastDays.firstOrNull()
                val allHours = weather.forecastDays.flatMap { it.hour }
                val bestWin = if (allHours.size >= 2) {
                    RunnerMath.findBestRunningWindow(
                        hours = allHours,
                        days = weather.forecastDays,
                        aqi = cur.airQuality?.pm25?.toInt() ?: 1,
                        fallbackChance = today?.day?.dailyChanceOfRain ?: 0,
                        fallbackTotalMm = today?.day?.totalprecipMm ?: 0.0
                    ).text
                } else "17:00 – 19:00"
                val alertStatus = WidgetAlertHelper.resolve(
                    weather = weather,
                    rsoAlerts = effectiveAlerts,
                    nowMs = nowMs,
                    sourcesComplete = sourcesComplete
                )

                prefsRepo.saveWeatherWidgetSnapshot(
                    city = weather.location.name.takeIf { it.isNotBlank() },
                    coords = coords.takeIf { it.isNotBlank() },
                    tempC = cur.tempC,
                    feelsLikeC = cur.feelslikeC,
                    condCode = cur.condition.code,
                    condText = cur.condition.text,
                    isDay = cur.isDay == 1,
                    windKph = cur.windKph,
                    precipMm = cur.precipMm,
                    precipChance = today?.day?.dailyChanceOfRain ?: 0,
                    humidity = cur.humidity,
                    pressureMb = cur.pressureMb,
                    rsoLevel = alertStatus.level,
                    rsoUpcoming = alertStatus.isUpcoming,
                    rsoTitle = alertStatus.title,
                    bestRunWindow = bestWin,
                    weeklyKm = prefs.lastWeeklyKm,
                    weeklyRunsCount = prefs.lastWeeklyRunsCount
                )
            } else {
                runCatching { MeteoBackgroundScheduler.triggerImmediateCheck(context) }
            }
        }
        MeteoWidgetUpdater.updateAllWidgets(context)
    }
}

private val WIDGET_SIZE_COMPACT = DpSize(200.dp, 100.dp)
private val WIDGET_SIZE_WIDE = DpSize(285.dp, 105.dp)
private val WIDGET_SIZE_TALL = DpSize(230.dp, 165.dp)
private val WIDGET_SIZE_XL = DpSize(240.dp, 225.dp)

private val COLOR_TEXT_PRIMARY = ColorProvider(Color(0xFFF8FAFC), Color(0xFFF8FAFC))
private val COLOR_TEXT_SECONDARY = ColorProvider(Color(0xFFE2E8F0), Color(0xFFE2E8F0))
private val COLOR_TEXT_MUTED = ColorProvider(Color(0xFF94A3B8), Color(0xFF94A3B8))
private val COLOR_TEXT_TELEMETRY = ColorProvider(Color(0xFFCBD5E1), Color(0xFFCBD5E1))
private val COLOR_BRAND_ACCENT = ColorProvider(Color(0xFF38BDF8), Color(0xFF38BDF8))
private val COLOR_PILL_BG = ColorProvider(Color(0x401E293B), Color(0x401E293B))

class MeteoWeatherWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(WIDGET_SIZE_COMPACT, WIDGET_SIZE_WIDE, WIDGET_SIZE_TALL, WIDGET_SIZE_XL)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = PreferencesRepository(context)
        val initialPrefs = prefsRepo.preferencesFlow.first()

        provideContent {
            val prefs by prefsRepo.preferencesFlow.collectAsState(initial = initialPrefs)
            val nowMs = System.currentTimeMillis()
            val cachedWeather = remember(
                prefs.widgetSyncNonce,
                prefs.lastCity,
                prefs.lastCoords,
                prefs.weatherProvider
            ) {
                WeatherCacheStore.readWeather(context)
                    ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
                    ?.weather
            }

            val city = prefs.lastCity.ifBlank { cachedWeather?.location?.name?.ifBlank { null } ?: "Warszawa" }
            val temp = prefs.lastWeatherTempC.roundToInt()
            val feels = prefs.lastWeatherFeelsLikeC.roundToInt()
            val condCode = prefs.lastWeatherCondCode
            val isDay = if (cachedWeather != null) {
                !RunnerMath.resolveIsNightByAstro(cachedWeather, nowMs)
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
            val bestWindow = prefs.lastBestRunWindow.ifBlank { "17:00 – 19:00" }
            val rsoLevel = prefs.lastWeatherRsoLevel
            val rsoUpcoming = prefs.lastWeatherRsoUpcoming
            val rsoTitle = prefs.lastWeatherRsoTitle.ifBlank { "Alert" }

            val opacityPercent = prefs.widgetOpacityPercent.coerceIn(0, 100)
            val bgDrawableRes = WidgetBackgroundMapper.drawableForOpacity(opacityPercent)

            val weatherIconRes = WidgetIconMapper.mapConditionToGlanceIcon(condCode, isDay, condText)
            val rsoDotColor = WidgetAlertHelper.dotColorForLevel(rsoLevel)
            val rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, rsoUpcoming)
            val rsoSummaryLine = if (rsoLevel == 0) {
                "Brak aktywnych alertów"
            } else {
                "$rsoBadge · $rsoTitle"
            }
            val upcomingHours = remember(cachedWeather, prefs.widgetSyncNonce) {
                WidgetHourlyHelper.extractUpcomingHours(
                    weather = cachedWeather,
                    nowMs = System.currentTimeMillis(),
                    maxHours = 5
                )
            }

            val size = LocalSize.current
            val isXl = size.height >= 225.dp
            val isTall = size.height >= 165.dp
            val isWide = size.width >= 285.dp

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
                        verticalAlignment = Alignment.Vertical.Top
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
                        Column(
                            horizontalAlignment = Alignment.Horizontal.End
                        ) {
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
                                        .padding(2.dp)
                                        .clickable(actionRunCallback<RefreshWidgetAction>())
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                                        contentDescription = "Odśwież",
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(GlanceModifier.height(1.dp))
                            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                Box(
                                    modifier = GlanceModifier
                                        .size(6.dp)
                                        .cornerRadius(3.dp)
                                        .background(ColorProvider(rsoDotColor, rsoDotColor))
                                ) {}
                                Spacer(GlanceModifier.width(4.dp))
                                Text(
                                    text = rsoSummaryLine,
                                    style = TextStyle(
                                        color = if (rsoLevel != 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                        fontSize = 10.sp,
                                        fontWeight = if (rsoLevel != 0) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(GlanceModifier.height(if (isTall) 6.dp else 3.dp))

                    when {
                        isTall -> {
                            // Duży widżet (3x3 / 4x3 / 4x4): Hero zaraz pod nagłówkiem + duże czytelne kafelki i prognoza godzinowa
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = ImageProvider(weatherIconRes),
                                    contentDescription = condText,
                                    modifier = GlanceModifier.size(if (isXl) 60.dp else 54.dp)
                                )
                                Spacer(GlanceModifier.width(12.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Row(verticalAlignment = Alignment.Vertical.Bottom) {
                                        Text(
                                            text = "$temp°",
                                            style = TextStyle(
                                                color = COLOR_TEXT_PRIMARY,
                                                fontSize = if (isXl) 36.sp else 32.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1
                                        )
                                        Spacer(GlanceModifier.width(8.dp))
                                        Text(
                                            text = "Odczuw. $feels°C",
                                            style = TextStyle(
                                                color = COLOR_TEXT_MUTED,
                                                fontSize = 12.5.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = condText,
                                        style = TextStyle(
                                            color = COLOR_TEXT_SECONDARY,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(GlanceModifier.height(if (isXl) 10.dp else 7.dp))

                            // Siatka 2x2 parametrów z wyraźnymi ikonami
                            Row(modifier = GlanceModifier.fillMaxWidth()) {
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 10.dp, vertical = if (isXl) 7.dp else 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_wind),
                                            contentDescription = "Wiatr",
                                            modifier = GlanceModifier.size(16.dp)
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "Wiatr $windKph km/h",
                                            style = TextStyle(
                                                color = COLOR_TEXT_TELEMETRY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Spacer(GlanceModifier.width(6.dp))
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 10.dp, vertical = if (isXl) 7.dp else 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_rain),
                                            contentDescription = "Opady",
                                            modifier = GlanceModifier.size(16.dp)
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "Opady $precipStr",
                                            style = TextStyle(
                                                color = COLOR_TEXT_TELEMETRY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Spacer(GlanceModifier.height(6.dp))

                            Row(modifier = GlanceModifier.fillMaxWidth()) {
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 10.dp, vertical = if (isXl) 7.dp else 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_humidity),
                                            contentDescription = "Wilgotność",
                                            modifier = GlanceModifier.size(16.dp)
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "Wilg. $humidity%",
                                            style = TextStyle(
                                                color = COLOR_TEXT_TELEMETRY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Spacer(GlanceModifier.width(6.dp))
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 10.dp, vertical = if (isXl) 7.dp else 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_weather_pressure),
                                            contentDescription = "Ciśnienie",
                                            modifier = GlanceModifier.size(16.dp)
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "$pressure hPa",
                                            style = TextStyle(
                                                color = COLOR_TEXT_TELEMETRY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (upcomingHours.isNotEmpty()) {
                                Spacer(GlanceModifier.height(if (isXl) 8.dp else 6.dp))
                                val visibleSlots = upcomingHours.take(if (size.width >= 275.dp) 5 else 4)
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 8.dp, vertical = if (isXl) 7.dp else 6.dp)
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
                                                Spacer(GlanceModifier.height(3.dp))
                                                Image(
                                                    provider = ImageProvider(slot.iconRes),
                                                    contentDescription = slot.hourLabel,
                                                    modifier = GlanceModifier.size(if (isXl) 24.dp else 21.dp)
                                                )
                                                Spacer(GlanceModifier.height(2.dp))
                                                Text(
                                                    text = "${slot.tempC}°",
                                                    style = TextStyle(
                                                        color = COLOR_TEXT_PRIMARY,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    maxLines = 1
                                                )
                                                if (isXl && slot.precipHint.isNotEmpty()) {
                                                    Text(
                                                        text = slot.precipHint,
                                                        style = TextStyle(
                                                            color = COLOR_BRAND_ACCENT,
                                                            fontSize = 10.sp
                                                        ),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (isXl || upcomingHours.isEmpty()) {
                                Spacer(GlanceModifier.height(7.dp))
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_widget_runner),
                                            contentDescription = "Okno biegowe",
                                            modifier = GlanceModifier.size(15.dp)
                                        )
                                        Spacer(GlanceModifier.width(6.dp))
                                        Text(
                                            text = "Okno: $bestWindow",
                                            style = TextStyle(
                                                color = COLOR_TEXT_PRIMARY,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        isWide -> {
                            // Szeroki widżet (4x2 / 5x2): Hero po lewej, prognoza 3h po prawej, poniżej wyraźny pasek 4 parametrów z ikonami
                            val wideHours = upcomingHours.take(3)
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Row(
                                    modifier = GlanceModifier.defaultWeight(),
                                    verticalAlignment = Alignment.Vertical.CenterVertically
                                ) {
                                    Image(
                                        provider = ImageProvider(weatherIconRes),
                                        contentDescription = condText,
                                        modifier = GlanceModifier.size(46.dp)
                                    )
                                    Spacer(GlanceModifier.width(8.dp))
                                    Column(modifier = GlanceModifier.defaultWeight()) {
                                        Row(verticalAlignment = Alignment.Vertical.Bottom) {
                                            Text(
                                                text = "$temp°",
                                                style = TextStyle(
                                                    color = COLOR_TEXT_PRIMARY,
                                                    fontSize = 27.sp,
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

                                Spacer(GlanceModifier.width(8.dp))

                                Box(
                                    modifier = GlanceModifier
                                        .cornerRadius(12.dp)
                                        .background(COLOR_PILL_BG)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    if (wideHours.isNotEmpty()) {
                                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                            wideHours.forEachIndexed { idx, slot ->
                                                if (idx > 0) Spacer(GlanceModifier.width(8.dp))
                                                Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                                                    Text(
                                                        text = slot.hourLabel,
                                                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 10.5.sp),
                                                        maxLines = 1
                                                    )
                                                    Image(
                                                        provider = ImageProvider(slot.iconRes),
                                                        contentDescription = slot.hourLabel,
                                                        modifier = GlanceModifier.size(19.dp)
                                                    )
                                                    Text(
                                                        text = "${slot.tempC}°",
                                                        style = TextStyle(
                                                            color = COLOR_TEXT_PRIMARY,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Column {
                                            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                                Image(
                                                    provider = ImageProvider(R.drawable.ic_weather_wind),
                                                    contentDescription = "Wiatr",
                                                    modifier = GlanceModifier.size(14.dp)
                                                )
                                                Spacer(GlanceModifier.width(4.dp))
                                                Text(
                                                    text = "$windKph km/h",
                                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                                    maxLines = 1
                                                )
                                                Spacer(GlanceModifier.width(8.dp))
                                                Image(
                                                    provider = ImageProvider(R.drawable.ic_weather_rain),
                                                    contentDescription = "Opady",
                                                    modifier = GlanceModifier.size(14.dp)
                                                )
                                                Spacer(GlanceModifier.width(4.dp))
                                                Text(
                                                    text = precipStr,
                                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                                    maxLines = 1
                                                )
                                            }
                                            Spacer(GlanceModifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                                Image(
                                                    provider = ImageProvider(R.drawable.ic_weather_humidity),
                                                    contentDescription = "Wilgotność",
                                                    modifier = GlanceModifier.size(14.dp)
                                                )
                                                Spacer(GlanceModifier.width(4.dp))
                                                Text(
                                                    text = "$humidity%",
                                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                                    maxLines = 1
                                                )
                                                Spacer(GlanceModifier.width(8.dp))
                                                Image(
                                                    provider = ImageProvider(R.drawable.ic_weather_pressure),
                                                    contentDescription = "Ciśnienie",
                                                    modifier = GlanceModifier.size(14.dp)
                                                )
                                                Spacer(GlanceModifier.width(4.dp))
                                                Text(
                                                    text = "$pressure hPa",
                                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (wideHours.isNotEmpty()) {
                                Spacer(GlanceModifier.height(5.dp))
                                Row(
                                    modifier = GlanceModifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Vertical.CenterVertically
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_weather_wind),
                                        contentDescription = "Wiatr",
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(4.dp))
                                    Text(
                                        text = "$windKph km/h",
                                        style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                        maxLines = 1
                                    )
                                    Spacer(GlanceModifier.defaultWeight())
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_weather_rain),
                                        contentDescription = "Opady",
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(4.dp))
                                    Text(
                                        text = precipStr,
                                        style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                        maxLines = 1
                                    )
                                    Spacer(GlanceModifier.defaultWeight())
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_weather_humidity),
                                        contentDescription = "Wilgotność",
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(4.dp))
                                    Text(
                                        text = "$humidity%",
                                        style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                        maxLines = 1
                                    )
                                    Spacer(GlanceModifier.defaultWeight())
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_weather_pressure),
                                        contentDescription = "Ciśnienie",
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(4.dp))
                                    Text(
                                        text = "$pressure hPa",
                                        style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.5.sp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        else -> {
                            // Kompaktowy widżet (3x2): Wyraźne ikony i większe czcionki
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = ImageProvider(weatherIconRes),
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

                            Spacer(GlanceModifier.height(5.dp))

                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_weather_wind),
                                    contentDescription = "Wiatr",
                                    modifier = GlanceModifier.size(13.dp)
                                )
                                Spacer(GlanceModifier.width(3.dp))
                                Text(
                                    text = "$windKph km/h",
                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.defaultWeight())
                                Image(
                                    provider = ImageProvider(R.drawable.ic_weather_rain),
                                    contentDescription = "Opady",
                                    modifier = GlanceModifier.size(13.dp)
                                )
                                Spacer(GlanceModifier.width(3.dp))
                                Text(
                                    text = precipStr,
                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.defaultWeight())
                                Image(
                                    provider = ImageProvider(R.drawable.ic_weather_humidity),
                                    contentDescription = "Wilgotność",
                                    modifier = GlanceModifier.size(13.dp)
                                )
                                Spacer(GlanceModifier.width(3.dp))
                                Text(
                                    text = "$humidity%",
                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.defaultWeight())
                                Image(
                                    provider = ImageProvider(R.drawable.ic_weather_pressure),
                                    contentDescription = "Ciśnienie",
                                    modifier = GlanceModifier.size(13.dp)
                                )
                                Spacer(GlanceModifier.width(3.dp))
                                Text(
                                    text = "$pressure",
                                    style = TextStyle(color = COLOR_TEXT_TELEMETRY, fontSize = 11.sp),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

private fun syncWidgetBackgroundScheduleAsync(receiver: GlanceAppWidgetReceiver, context: Context, triggerNow: Boolean) {
    val pending = receiver.goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            runCatching { MeteoBackgroundScheduler.syncFromPreferences(context.applicationContext, triggerNow = triggerNow) }
        } finally {
            pending.finish()
        }
    }
}

class MeteoWeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeteoWeatherWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = true)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = false)
    }
}

class MeteoRunnerWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(WIDGET_SIZE_COMPACT, WIDGET_SIZE_WIDE, WIDGET_SIZE_TALL)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = PreferencesRepository(context)
        val initialPrefs = prefsRepo.preferencesFlow.first()

        provideContent {
            val prefs by prefsRepo.preferencesFlow.collectAsState(initial = initialPrefs)
            val bestWindow = prefs.lastBestRunWindow.ifBlank { "17:00 – 19:00 (optymalne warunki)" }
            val temp = prefs.lastWeatherTempC.roundToInt()
            val wind = prefs.lastWeatherWindKph.roundToInt()
            val condText = RunnerMath.translateWeatherCondition(
                prefs.lastWeatherCondCode,
                prefs.lastWeatherIsDay,
                prefs.lastWeatherCondText.ifBlank { "Słonecznie" }
            )
            val weeklyKm = String.format(Locale.US, "%.1f", prefs.lastWeeklyKm).replace('.', ',')
            val weeklyRuns = prefs.lastWeeklyRunsCount
            val rsoLevel = prefs.lastWeatherRsoLevel
            val rsoUpcoming = prefs.lastWeatherRsoUpcoming
            val rsoDotColor = WidgetAlertHelper.dotColorForLevel(rsoLevel)
            val rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, rsoUpcoming)

            val opacityPercent = prefs.widgetOpacityPercent.coerceIn(0, 100)
            val bgDrawableRes = WidgetBackgroundMapper.drawableForOpacity(opacityPercent)

            val size = LocalSize.current
            val isTall = size.height >= 165.dp

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .appWidgetBackground()
                        .cornerRadius(28.dp)
                        .background(ImageProvider(bgDrawableRes))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.SPORT))),
                    verticalAlignment = Alignment.Vertical.Top
                ) {
                    // Header + Odśwież
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_runner),
                            contentDescription = "Biegacz",
                            modifier = GlanceModifier.size(17.dp)
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Text(
                            text = "MeteoRun · Biegacz",
                            style = TextStyle(
                                color = COLOR_BRAND_ACCENT,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Text(
                            text = "$temp°C · $wind km/h",
                            style = TextStyle(
                                color = COLOR_TEXT_MUTED,
                                fontSize = 11.sp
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
                                modifier = GlanceModifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    if (isTall) {
                        Text(
                            text = "Pogoda: $condText ($temp°C, wiatr $wind km/h)",
                            style = TextStyle(
                                color = COLOR_TEXT_TELEMETRY,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(6.dp))
                    }

                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(12.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "Najlepsze okno:",
                                style = TextStyle(
                                    color = COLOR_TEXT_MUTED,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = bestWindow,
                                style = TextStyle(
                                    color = COLOR_TEXT_PRIMARY,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = if (isTall) 2 else 1
                            )
                        }
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    // Stopka: Tygodniowy licznik + status alertów
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Text(
                            text = "Ten tydzień: $weeklyKm km ($weeklyRuns)",
                            style = TextStyle(
                                color = COLOR_TEXT_TELEMETRY,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(8.dp))
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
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
                                    fontSize = 10.sp,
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

class MeteoRunnerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeteoRunnerWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = true)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        syncWidgetBackgroundScheduleAsync(this, context, triggerNow = false)
    }
}
