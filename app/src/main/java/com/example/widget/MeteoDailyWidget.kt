package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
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
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.domain.RunnerMath
import com.example.model.MobileTabId
import com.example.model.WeatherApiResponse
import com.example.ui.components.loadWeatherIconBitmap
import com.example.ui.components.peekWeatherIconBitmap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private data class DailyForecastSlot(
    val dayLabel: String,
    val maxC: Int,
    val minC: Int,
    val iconRes: Int,
    val precipHint: String,
    val code: Int,
    val condText: String,
    val cdnUrl: String,
    val iconBitmap: Bitmap? = null
)

private data class DailyWidgetData(
    val city: String,
    val temp: Int,
    val feels: Int,
    val condText: String,
    val iconRes: Int,
    val iconBitmap: Bitmap?,
    val bgRes: Int,
    val days: List<DailyForecastSlot>,
    val rsoLevel: Int,
    val rsoDot: Color,
    val rsoBadge: String,
    val todayMeta: String = ""
)

private val PL_WEEKDAYS = arrayOf("", "Ndz", "Pon", "Wt", "Śr", "Czw", "Pt", "Sob")

private fun extractUpcomingDays(weather: WeatherApiResponse?, maxDays: Int = 5): List<DailyForecastSlot> {
    if (weather == null || weather.forecastDays.isEmpty()) return emptyList()
    val tzId = weather.location.tzId.trim()
    val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
    val parseFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
    val todayStr = weather.location.localtime?.take(10)?.takeIf { it.length == 10 }
        ?: parseFmt.format(java.util.Date())

    val futureDays = weather.forecastDays.filter { it.date > todayStr }
    val selected = if (futureDays.isNotEmpty()) futureDays.take(maxDays) else weather.forecastDays.drop(1).ifEmpty { weather.forecastDays }.take(maxDays)

    return selected.map { day ->
        val dayLabel = runCatching {
            val d = parseFmt.parse(day.date)
            if (d != null) {
                val cal = Calendar.getInstance(tz).apply { time = d }
                PL_WEEKDAYS[cal.get(Calendar.DAY_OF_WEEK)]
            } else day.date.takeLast(5)
        }.getOrElse { day.date.takeLast(5) }
        val cond = day.day.condition
        val rainChance = day.day.dailyChanceOfRain ?: 0
        val precipHint = when {
            day.day.totalprecipMm >= 0.5 -> String.format(Locale.US, "%.0fmm", day.day.totalprecipMm)
            rainChance >= 25 -> "$rainChance%"
            else -> ""
        }
        DailyForecastSlot(
            dayLabel = dayLabel,
            maxC = day.day.maxtempC.roundToInt(),
            minC = day.day.mintempC.roundToInt(),
            iconRes = WidgetIconMapper.mapConditionToGlanceIcon(cond.code, isDay = true, condText = cond.text),
            precipHint = precipHint,
            code = cond.code,
            condText = RunnerMath.translateWeatherCondition(cond.code, true, cond.text),
            cdnUrl = cond.icon
        )
    }
}

private suspend fun loadDailyWidgetData(
    context: Context,
    prefs: UserPreferencesState,
    loadBitmaps: Boolean
): DailyWidgetData {
    val cached = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather
    val isDay = if (cached != null) {
        !RunnerMath.resolveIsNightByAstro(cached, System.currentTimeMillis())
    } else prefs.lastWeatherIsDay
    val code = prefs.lastWeatherCondCode
    val condText = RunnerMath.translateWeatherCondition(code, isDay, prefs.lastWeatherCondText.ifBlank { "Słonecznie" })
    val iconCdn = cached?.current?.condition?.icon.orEmpty()
    val rawDays = extractUpcomingDays(cached, maxDays = 5)
    val iconMode = prefs.iconMode

    val (mainBitmap, daysWithIcons) = if (!loadBitmaps) {
        val mainPeek = peekWeatherIconBitmap(iconMode, code, isDay, condText, iconCdn, 130)
        val dayPeeks = rawDays.map { slot ->
            slot.copy(iconBitmap = peekWeatherIconBitmap(iconMode, slot.code, true, slot.condText, slot.cdnUrl, 72))
        }
        mainPeek to dayPeeks
    } else {
        coroutineScope {
            val mainDef = async { loadWeatherIconBitmap(context, iconMode, code, isDay, condText, iconCdn, 130) }
            val dayDefs = rawDays.map { slot ->
                async { loadWeatherIconBitmap(context, iconMode, slot.code, true, slot.condText, slot.cdnUrl, 72) }
            }
            val dayBitmaps = dayDefs.awaitAll()
            mainDef.await() to rawDays.mapIndexed { idx, slot -> slot.copy(iconBitmap = dayBitmaps[idx] ?: slot.iconBitmap) }
        }
    }

    val todayMeta = run {
        val nowMs = System.currentTimeMillis()
        val tzId = cached?.location?.tzId?.trim().orEmpty()
        val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val todayStr = dateFmt.format(java.util.Date(nowMs))
        val todayDay = cached?.forecastDays?.firstOrNull { it.date == todayStr } ?: cached?.forecastDays?.firstOrNull()
        val parts = mutableListOf<String>()
        if (todayDay != null) {
            parts.add("${todayDay.day.mintempC.roundToInt()}°/${todayDay.day.maxtempC.roundToInt()}°")
            var ss = todayDay.astro.sunset
            val lat = cached?.location?.lat
            val lon = cached?.location?.lon
            if (ss.isNullOrBlank() && lat != null && lon != null) {
                ss = RunnerMath.computeSunTimes(lat, lon, todayStr, tz.id).second
            }
            val solar = RunnerMath.computeSolarHorizonInfo(todayDay.astro.sunrise, ss, tz.id, nowMs)
            if (solar.hasValidTimes) {
                parts.add("↓ ${solar.sunsetLabel}")
            }
        }
        parts.joinToString(" · ")
    }

    val rsoLevel = prefs.lastWeatherRsoLevel
    return DailyWidgetData(
        city = prefs.lastCity.ifBlank { "Warszawa" },
        temp = prefs.lastWeatherTempC.roundToInt(),
        feels = prefs.lastWeatherFeelsLikeC.roundToInt(),
        condText = condText,
        iconRes = WidgetIconMapper.mapConditionToGlanceIcon(code, isDay, condText),
        iconBitmap = mainBitmap,
        bgRes = WidgetBackgroundMapper.drawableForOpacity(prefs.widgetOpacityPercent.coerceIn(0, 100)),
        days = daysWithIcons,
        rsoLevel = rsoLevel,
        rsoDot = WidgetAlertHelper.dotColorForLevel(rsoLevel),
        rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, prefs.lastWeatherRsoUpcoming),
        todayMeta = todayMeta
    )
}

/** Widget: aktualna pogoda u góry + prognoza na kolejne dni u dołu. */
internal class MeteoDailyWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PreferencesRepository(context)
        val initial = loadDailyWidgetData(context, repo.preferencesFlow.first(), loadBitmaps = false)
        var isFirst = true
        val flow = repo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val fast = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadDailyWidgetData(context, prefs, loadBitmaps = false)
                    }
                    emit(fast)
                    val missing = fast.iconBitmap == null || fast.days.any { it.iconBitmap == null }
                    if (missing) {
                        emit(loadDailyWidgetData(context, prefs, loadBitmaps = true))
                    }
                }
            }
        provideContent {
            val data by flow.collectAsState(initial)
            DailyWidgetContent(context, data, LocalSize.current)
        }
    }
}

@Composable
private fun DailyWidgetContent(context: Context, d: DailyWidgetData, size: DpSize) {
    val maxDays = when {
        size.width < 200.dp -> 3
        size.width < 265.dp -> 4
        else -> 5
    }
    val visibleDays = d.days.take(maxDays)
    val roomy = size.height >= 165.dp
    val dotColor = ColorProvider(d.rsoDot, d.rsoDot)

    GlanceTheme {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(24.dp)
                .background(ImageProvider(d.bgRes))
                .padding(horizontal = 12.dp, vertical = if (roomy) 11.dp else 8.dp)
                .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.WEATHER))),
            verticalAlignment = Alignment.Vertical.Top
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = if (size.width >= 240.dp) "MeteoRun · ${d.city}" else d.city,
                    style = TextStyle(color = COLOR_BRAND_ACCENT, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                val isRcb = d.rsoLevel == WidgetAlertHelper.LEVEL_RCB
                val pillMod = if (isRcb) {
                    GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(Color(0x52EF4444), Color(0x52EF4444)))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                } else {
                    GlanceModifier
                        .cornerRadius(0.dp)
                        .background(ColorProvider(Color.Transparent, Color.Transparent))
                        .padding(horizontal = 0.dp, vertical = 0.dp)
                }
                Row(modifier = pillMod, verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Box(modifier = GlanceModifier.size(7.dp).background(dotColor).cornerRadius(4.dp)) {}
                    if (size.width >= 220.dp) {
                        Spacer(GlanceModifier.width(4.dp))
                        Text(
                            text = d.rsoBadge,
                            style = TextStyle(
                                color = if (d.rsoLevel > 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                fontSize = 9.sp,
                                fontWeight = if (d.rsoLevel > 0) FontWeight.Bold else FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(GlanceModifier.width(5.dp))
                Box(modifier = GlanceModifier.padding(2.dp).clickable(actionRunCallback<RefreshWidgetAction>())) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Odśwież",
                        modifier = GlanceModifier.size(13.dp)
                    )
                }
            }

            Spacer(GlanceModifier.height(if (roomy) 6.dp else 3.dp))

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Image(
                    provider = if (d.iconBitmap != null) ImageProvider(d.iconBitmap) else ImageProvider(d.iconRes),
                    contentDescription = d.condText,
                    modifier = GlanceModifier.size(if (roomy) 44.dp else 34.dp)
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = "${d.temp}°",
                    style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = if (roomy) 34.sp else 28.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = d.condText,
                        style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = if (roomy) 13.sp else 11.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = buildString {
                            append("Odczuw. ${d.feels}°C")
                            if (d.todayMeta.isNotBlank()) append(" · ${d.todayMeta}")
                        },
                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 10.sp),
                        maxLines = 1
                    )
                }
            }

            Spacer(GlanceModifier.height(if (roomy) 8.dp else 5.dp))

            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .cornerRadius(14.dp)
                    .background(COLOR_PILL_BG)
                    .padding(horizontal = 6.dp, vertical = if (roomy) 8.dp else 5.dp),
                contentAlignment = Alignment.Center
            ) {
                if (visibleDays.isEmpty()) {
                    Text(
                        text = "Brak prognozy na kolejne dni",
                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 10.sp),
                        maxLines = 1
                    )
                } else {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        visibleDays.forEach { slot ->
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Text(
                                    text = slot.dayLabel,
                                    style = TextStyle(color = COLOR_TEXT_SECONDARY, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.height(if (roomy) 4.dp else 2.dp))
                                Image(
                                    provider = if (slot.iconBitmap != null) ImageProvider(slot.iconBitmap) else ImageProvider(slot.iconRes),
                                    contentDescription = slot.condText,
                                    modifier = GlanceModifier.size(if (roomy) 26.dp else 22.dp)
                                )
                                Spacer(GlanceModifier.height(if (roomy) 3.dp else 1.dp))
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    Text(
                                        text = "${slot.maxC}°",
                                        style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = if (roomy) 12.sp else 11.sp, fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                    Spacer(GlanceModifier.width(3.dp))
                                    Text(
                                        text = "${slot.minC}°",
                                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = if (roomy) 10.sp else 9.sp),
                                        maxLines = 1
                                    )
                                }
                                if (roomy && slot.precipHint.isNotBlank()) {
                                    Text(
                                        text = slot.precipHint,
                                        style = TextStyle(color = COLOR_BRAND_ACCENT, fontSize = 9.sp),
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
}

class MeteoDailyWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoDailyWidget()
}
