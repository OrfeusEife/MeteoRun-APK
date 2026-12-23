package com.example.widget

import android.appwidget.AppWidgetManager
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
import androidx.glance.layout.ColumnScope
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
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.MeteoLocalRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.domain.RunnerMath
import com.example.domain.TrainingLoad
import com.example.model.MobileTabId
import com.example.ui.components.loadWeatherIconBitmap
import com.example.ui.components.peekWeatherIconBitmap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.util.Locale
import kotlin.math.roundToInt

/** Wspólne dane dla dodatkowych widgetów (wczytywane na bieżąco z preferencji i pamięci podręcznej). */
internal data class ExtraWidgetData(
    val city: String,
    val temp: Int,
    val feels: Int,
    val condText: String,
    val windKph: Int,
    val humidity: Int,
    val iconRes: Int,
    val iconBitmap: Bitmap?,
    val bgRes: Int,
    val aqiIndex: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val aqLabel: String,
    val runner: WidgetRunnerInsight,
    val weeklyKm: String,
    val weeklyRuns: Int,
    val avgKm: String,
    val rsoLevel: Int,
    val rsoDot: Color,
    val rsoBadge: String,
    val rsoTitle: String,
    val vo2Text: String = "–",
    val vo2DeltaText: String = "",
    val vo2DeltaPositive: Boolean? = null,
    val marathonShapePct: Int = 0,
    val ctl: Int = 0,
    val ctlDelta7Text: String = "",
    val weeklyTargetKm: Int = 40,
    val weeklyProgressPct: Int = 0,
    val uv: Int = 0,
    val airAdvice: String = "",
    val gearSummary: String = "",
    val weeklyDailyKm: List<Double> = emptyList(),
    val todayWeekdayIndex: Int = 0
)

private fun fmt1(v: Double?): String =
    v?.let { String.format(Locale.US, "%.1f", it).replace('.', ',') } ?: "–"

private suspend fun loadExtraData(
    context: Context,
    prefs: UserPreferencesState,
    withIcon: Boolean,
    loadBitmaps: Boolean,
    includeTrainingMetrics: Boolean = false
): ExtraWidgetData {
    val cached = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather
    val isDay = if (cached != null) {
        !RunnerMath.resolveIsNightByAstro(cached, System.currentTimeMillis())
    } else prefs.lastWeatherIsDay
    val code = prefs.lastWeatherCondCode
    val condText = RunnerMath.translateWeatherCondition(code, isDay, prefs.lastWeatherCondText.ifBlank { "Słonecznie" })
    val iconCdn = cached?.current?.condition?.icon.orEmpty()
    val bitmap = when {
        !withIcon -> null
        !loadBitmaps -> peekWeatherIconBitmap(prefs.iconMode, code, isDay, condText, iconCdn, 130)
        else -> loadWeatherIconBitmap(context, prefs.iconMode, code, isDay, condText, iconCdn, 130)
    }
    val aq = cached?.current?.airQuality
    val aqi = aq?.usEpaIndex
    val aqLabel = if (aqi != null) RunnerMath.getAirQualityAssessment(aqi, aq.pm25, aq.pm10).label else "Brak danych"
    val runner = resolveWidgetRunnerInsight(prefs, cached)
    val runs = prefs.lastWeeklyRunsCount
    val rsoLevel = prefs.lastWeatherRsoLevel

    var vo2Text = "–"
    var vo2DeltaText = ""
    var vo2DeltaPositive: Boolean? = null
    var marathonShapePct = 0
    var ctl = 0
    var ctlDelta7Text = ""
    var weeklyTargetKm = 40
    var weeklyProgressPct = ((prefs.lastWeeklyKm / 40.0) * 100.0).roundToInt().coerceIn(0, 999)
    var weeklyDailyKm: List<Double> = List(7) { 0.0 }
    val todayCal = java.util.Calendar.getInstance()
    val todayDow = when (todayCal.get(java.util.Calendar.DAY_OF_WEEK)) {
        java.util.Calendar.MONDAY -> 0
        java.util.Calendar.TUESDAY -> 1
        java.util.Calendar.WEDNESDAY -> 2
        java.util.Calendar.THURSDAY -> 3
        java.util.Calendar.FRIDAY -> 4
        java.util.Calendar.SATURDAY -> 5
        else -> 6
    }

    if (includeTrainingMetrics) {
        val allRuns = runCatching {
            MeteoLocalRepository(AppDatabase.getInstance(context)).runs.first()
        }.getOrDefault(emptyList())
        val analysis = runCatching {
            TrainingLoad.calculateRunalyzeAnalysis(allRuns, prefs.profile, trendDays = 90)
        }.getOrNull()
        val weekStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.DAY_OF_MONTH, -todayDow)
        }
        val buckets = DoubleArray(7)
        val weekStartMs = weekStart.timeInMillis
        val weekEndMs = weekStartMs + 7L * 86_400_000L
        allRuns.forEach { r ->
            val d = RunnerMath.parseRunDate(r.date) ?: return@forEach
            val ms = d.time
            if (ms in weekStartMs until weekEndMs) {
                val idx = ((ms - weekStartMs) / 86_400_000L).toInt().coerceIn(0, 6)
                buckets[idx] += r.km
            }
        }
        weeklyDailyKm = buckets.toList()
        val metrics = analysis?.first
        val trend = analysis?.second.orEmpty()
        val effVo2 = metrics?.effectiveVo2max
        if (effVo2 != null) {
            vo2Text = String.format(Locale.US, "%.1f", effVo2).replace('.', ',')
        }
        val latestPt = trend.lastOrNull { it.vo2max != null }?.vo2max
        val earlierPt = trend.dropLast(25).lastOrNull { it.vo2max != null }?.vo2max
            ?: trend.firstOrNull { it.vo2max != null }?.vo2max
        if (latestPt != null && earlierPt != null) {
            val delta = latestPt - earlierPt
            if (kotlin.math.abs(delta) >= 0.05) {
                val sign = if (delta > 0) "+" else ""
                vo2DeltaText = "$sign${String.format(Locale.US, "%.1f", delta).replace('.', ',')}"
                vo2DeltaPositive = delta >= 0.0
            }
        }
        if (metrics != null) {
            marathonShapePct = metrics.marathonShapePct
            ctl = metrics.ctl
            ctlDelta7Text = when {
                metrics.ctlDelta7 > 0 -> "+${metrics.ctlDelta7}"
                metrics.ctlDelta7 < 0 -> "${metrics.ctlDelta7}"
                else -> ""
            }
        }
        val targetDouble = ((effVo2 ?: 45.0) * 1.4).coerceIn(40.0, 110.0)
        weeklyTargetKm = targetDouble.roundToInt()
        weeklyProgressPct = if (targetDouble > 0.0) {
            ((prefs.lastWeeklyKm / targetDouble) * 100.0).roundToInt().coerceIn(0, 999)
        } else 0
    }

    val uv = (cached?.current?.uv ?: 0.0).roundToInt().coerceAtLeast(0)
    val airAdvice = when (aqi) {
        1, 2 -> "Świetne warunki na bieg i tempo"
        3 -> "OK na lekki bieg — ogranicz interwały"
        4 -> "Lepiej skrócić bieg lub wybrać bieżnię"
        5, 6 -> "Smog — przenieś trening do domu"
        else -> ""
    }
    val gear = RunnerMath.getRunningGear(
        feelsLike = prefs.lastWeatherFeelsLikeC,
        precipMm = prefs.lastWeatherPrecipMm,
        windKph = prefs.lastWeatherWindKph,
        isDay = isDay
    )
    val accShort = gear.acc.takeUnless { it == "Brak dodatkowych" }?.let { " · $it" }.orEmpty()
    val gearSummary = "${gear.top}$accShort"

    return ExtraWidgetData(
        city = prefs.lastCity.ifBlank { "Warszawa" },
        temp = prefs.lastWeatherTempC.roundToInt(),
        feels = prefs.lastWeatherFeelsLikeC.roundToInt(),
        condText = condText,
        windKph = prefs.lastWeatherWindKph.roundToInt(),
        humidity = prefs.lastWeatherHumidity,
        iconRes = WidgetIconMapper.mapConditionToGlanceIcon(code, isDay, condText),
        iconBitmap = bitmap,
        bgRes = WidgetBackgroundMapper.drawableForOpacity(prefs.widgetOpacityPercent.coerceIn(0, 100)),
        aqiIndex = aqi,
        pm25 = aq?.pm25,
        pm10 = aq?.pm10,
        aqLabel = aqLabel,
        runner = runner,
        weeklyKm = fmt1(prefs.lastWeeklyKm),
        weeklyRuns = runs,
        avgKm = if (runs > 0) fmt1(prefs.lastWeeklyKm / runs) else "–",
        rsoLevel = rsoLevel,
        rsoDot = WidgetAlertHelper.dotColorForLevel(rsoLevel),
        rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, prefs.lastWeatherRsoUpcoming),
        rsoTitle = if (rsoLevel == WidgetAlertHelper.LEVEL_RCB) {
            com.example.data.network.RsoService.stripRedundantRcbPrefix(prefs.lastWeatherRsoTitle).ifBlank { "Alert RCB" }
        } else {
            prefs.lastWeatherRsoTitle.ifBlank { "Alert" }
        },
        vo2Text = vo2Text,
        vo2DeltaText = vo2DeltaText,
        vo2DeltaPositive = vo2DeltaPositive,
        marathonShapePct = marathonShapePct,
        ctl = ctl,
        ctlDelta7Text = ctlDelta7Text,
        weeklyTargetKm = weeklyTargetKm,
        weeklyProgressPct = weeklyProgressPct,
        uv = uv,
        airAdvice = airAdvice,
        gearSummary = gearSummary,
        weeklyDailyKm = weeklyDailyKm,
        todayWeekdayIndex = todayDow
    )
}

private val AQI_COLORS = listOf(
    Color(0xFF4ADE80), // 1: jasno zielona
    Color(0xFF16A34A), // 2: ciemno zielona
    Color(0xFFFACC15), // 3: żółta
    Color(0xFFFB923C), // 4: pomarańczowa
    Color(0xFFEF4444), // 5: czerwona
    Color(0xFFB91C1C)  // 6: ciemnoczerwona
)

private fun aqiColor(index: Int?): Color = index?.let { AQI_COLORS[(it - 1).coerceIn(0, 5)] } ?: Color(0xFF94A3B8)

private fun cp(c: Color) = ColorProvider(c, c)

@Composable
private fun W(
    text: String,
    size: Int,
    color: GlanceColorProvider = COLOR_TEXT_PRIMARY,
    bold: Boolean = false,
    maxLines: Int = 1,
    modifier: GlanceModifier = GlanceModifier
) {
    Text(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        ),
        maxLines = maxLines,
        modifier = modifier
    )
}

@Composable
private fun WIcon(d: ExtraWidgetData, dp: Int) {
    Image(
        provider = if (d.iconBitmap != null) ImageProvider(d.iconBitmap) else ImageProvider(d.iconRes),
        contentDescription = d.condText,
        modifier = GlanceModifier.size(dp.dp)
    )
}

@Composable
private fun AqiBar(index: Int?) {
    // Jetpack Glance ogranicza Row do 10 dzieci — 6 Boxów bez osobnych Spacerów gwarantuje wyświetlenie wszystkich 6 stopni.
    Row(modifier = GlanceModifier.fillMaxWidth().height(6.dp)) {
        for (i in 1..6) {
            val base = AQI_COLORS[i - 1]
            val c = when {
                index == null -> Color(0x33FFFFFF)
                i == index -> base
                else -> base.copy(alpha = 0.34f)
            }
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(6.dp)
                    .padding(end = if (i < 6) 2.dp else 0.dp)
            ) {
                Box(modifier = GlanceModifier.fillMaxSize().background(cp(c)).cornerRadius(3.dp)) {}
            }
        }
    }
}

@Composable
private fun RefreshButton() {
    Box(modifier = GlanceModifier.padding(3.dp).clickable(actionRunCallback<RefreshWidgetAction>())) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = "Odśwież",
            modifier = GlanceModifier.size(14.dp)
        )
    }
}

@Composable
private fun ScorePill(insight: WidgetRunnerInsight) {
    if (insight.score == null) return
    val c = insight.scoreColor
    Box(
        modifier = GlanceModifier
            .cornerRadius(10.dp)
            .background(cp(c.copy(alpha = 0.22f)))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_score),
                contentDescription = "Ocena",
                modifier = GlanceModifier.size(10.dp)
            )
            Spacer(GlanceModifier.width(3.dp))
            W(insight.scoreText, 11, cp(c), bold = true)
        }
    }
}

@Composable
private fun AlertInline(d: ExtraWidgetData, fontSize: Int = 10, fullTitle: Boolean = false) {
    val isRcb = d.rsoLevel == WidgetAlertHelper.LEVEL_RCB
    val label = if (fullTitle && d.rsoLevel > 0) "${d.rsoBadge} · ${d.rsoTitle}" else d.rsoBadge
    val mod = if (isRcb) {
        GlanceModifier
            .cornerRadius(8.dp)
            .background(cp(Color(0x52EF4444)))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    } else {
        GlanceModifier
            .cornerRadius(0.dp)
            .background(cp(Color.Transparent))
            .padding(horizontal = 0.dp, vertical = 0.dp)
    }
    Row(modifier = mod, verticalAlignment = Alignment.Vertical.CenterVertically) {
        Box(modifier = GlanceModifier.size(7.dp).background(cp(d.rsoDot)).cornerRadius(4.dp)) {}
        Spacer(GlanceModifier.width(5.dp))
        W(
            text = label,
            size = fontSize,
            color = if (d.rsoLevel > 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
            bold = d.rsoLevel > 0,
            maxLines = 1
        )
    }
}

@Composable
private fun MetricPill(
    iconRes: Int,
    contentDesc: String,
    label: String,
    value: String,
    modifier: GlanceModifier = GlanceModifier
) {
    Box(
        modifier = modifier
            .cornerRadius(12.dp)
            .background(COLOR_PILL_BG)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = contentDesc,
                modifier = GlanceModifier.size(15.dp)
            )
            Spacer(GlanceModifier.width(5.dp))
            Column {
                W(label, 9, COLOR_TEXT_MUTED)
                W(value, 12, COLOR_TEXT_PRIMARY, bold = true)
            }
        }
    }
}

@Composable
private fun WidgetShell(
    context: Context,
    bgRes: Int,
    tab: MobileTabId,
    paddingH: Int = 12,
    paddingV: Int = 10,
    content: @Composable ColumnScope.() -> Unit
) {
    GlanceTheme {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(24.dp)
                .background(ImageProvider(bgRes))
                .padding(horizontal = paddingH.dp, vertical = paddingV.dp)
                .clickable(actionStartActivity(buildWidgetLaunchIntent(context, tab))),
            verticalAlignment = Alignment.Vertical.Top
        ) {
            content()
        }
    }
}

/** Baza: natychmiastowy render z pamięci podręcznej/wektorów, potem dogranie pełnej bitmapy ikony. */
internal abstract class ExtraMeteoWidget(
    sizes: Set<DpSize>,
    private val withIcon: Boolean,
    private val includeTrainingMetrics: Boolean = false
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    @Composable
    protected abstract fun Content(context: Context, d: ExtraWidgetData, size: DpSize)

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PreferencesRepository(context)
        val initial = loadExtraData(
            context,
            repo.preferencesFlow.first(),
            withIcon,
            loadBitmaps = false,
            includeTrainingMetrics = includeTrainingMetrics
        )
        var isFirst = true
        val flow = repo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val fast = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadExtraData(
                            context,
                            prefs,
                            withIcon,
                            loadBitmaps = false,
                            includeTrainingMetrics = includeTrainingMetrics
                        )
                    }
                    emit(fast)
                    if (withIcon && fast.iconBitmap == null) {
                        emit(
                            loadExtraData(
                                context,
                                prefs,
                                withIcon = true,
                                loadBitmaps = true,
                                includeTrainingMetrics = includeTrainingMetrics
                            )
                        )
                    }
                }
            }
        provideContent {
            val data by flow.collectAsState(initial)
            Content(context, data, LocalSize.current)
        }
    }
}

// ---------------------------------------------------------------- Pogoda + powietrze
internal class MeteoAirWidget : ExtraMeteoWidget(
    setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 220.dp)),
    withIcon = true
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val small = size.width < 200.dp
        val showPm = size.height >= 115.dp
        val roomy = size.height >= 175.dp
        val aqColor = cp(aqiColor(d.aqiIndex))
        WidgetShell(
            context = context,
            bgRes = d.bgRes,
            tab = MobileTabId.WEATHER,
            paddingH = if (small) 10 else 13,
            paddingV = if (roomy) 11 else 9
        ) {
            if (small) {
                W(d.city, 11, COLOR_TEXT_MUTED)
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    WIcon(d, 32)
                    Spacer(GlanceModifier.width(5.dp))
                    W("${d.temp}°", 26, bold = true)
                }
                if (showPm) {
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(10.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Column {
                            W("PM2.5: ${if (d.pm25 != null) "${fmt1(d.pm25)} µg/m³" else "Brak"}", 9, COLOR_TEXT_SECONDARY)
                            W("PM10: ${if (d.pm10 != null) "${fmt1(d.pm10)} µg/m³" else "Brak"}", 9, COLOR_TEXT_SECONDARY)
                        }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                W("Powietrze", 10, COLOR_TEXT_MUTED)
                W(d.aqLabel, 13, aqColor, bold = true)
                Spacer(GlanceModifier.height(4.dp))
                AqiBar(d.aqiIndex)
                Spacer(GlanceModifier.height(5.dp))
                AlertInline(d, fontSize = 9, fullTitle = false)
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    W("MeteoRun · ${d.city}", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    AlertInline(d, fontSize = 10, fullTitle = false)
                    Spacer(GlanceModifier.width(6.dp))
                    RefreshButton()
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                            WIcon(d, if (roomy) 50 else 42)
                            Spacer(GlanceModifier.width(7.dp))
                            W("${d.temp}°", if (roomy) 36 else 30, bold = true)
                        }
                        W(d.condText, if (roomy) 12 else 11, COLOR_TEXT_SECONDARY)
                    }
                    Spacer(GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Jakość powietrza", 10, COLOR_TEXT_MUTED)
                        W(d.aqLabel, if (roomy) 17 else 15, aqColor, bold = true)
                        W(
                            text = if (d.aqiIndex != null) "US EPA ${d.aqiIndex}" else "Brak odczytu",
                            size = 11,
                            color = COLOR_TEXT_SECONDARY
                        )
                        Spacer(GlanceModifier.height(5.dp))
                        AqiBar(d.aqiIndex)
                    }
                }
                if (showPm) {
                    Spacer(GlanceModifier.defaultWeight())
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .cornerRadius(12.dp)
                                .background(COLOR_PILL_BG)
                                .padding(horizontal = 10.dp, vertical = if (roomy) 10.dp else 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_air),
                                    contentDescription = "PM2.5",
                                    modifier = GlanceModifier.size(if (roomy) 20.dp else 17.dp)
                                )
                                Spacer(GlanceModifier.width(7.dp))
                                Column {
                                    W("PM2.5", 10, COLOR_TEXT_MUTED)
                                    W(
                                        text = if (d.pm25 != null) "${fmt1(d.pm25)} µg/m³" else "Brak danych",
                                        size = if (d.pm25 != null) (if (roomy) 14 else 13) else 11,
                                        color = if (d.pm25 != null) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                        bold = d.pm25 != null
                                    )
                                    if (d.pm25 != null) {
                                        W(if (d.pm25 <= 15.0) "Niskie (≤15)" else "Podwyższone", 9, COLOR_TEXT_TELEMETRY)
                                    }
                                }
                            }
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .cornerRadius(12.dp)
                                .background(COLOR_PILL_BG)
                                .padding(horizontal = 10.dp, vertical = if (roomy) 10.dp else 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_air),
                                    contentDescription = "PM10",
                                    modifier = GlanceModifier.size(if (roomy) 20.dp else 17.dp)
                                )
                                Spacer(GlanceModifier.width(7.dp))
                                Column {
                                    W("PM10", 10, COLOR_TEXT_MUTED)
                                    W(
                                        text = if (d.pm10 != null) "${fmt1(d.pm10)} µg/m³" else "Brak danych",
                                        size = if (d.pm10 != null) (if (roomy) 14 else 13) else 11,
                                        color = if (d.pm10 != null) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                        bold = d.pm10 != null
                                    )
                                    if (d.pm10 != null) {
                                        W(if (d.pm10 <= 50.0) "W normie (≤50)" else "Przekroczenie", 9, COLOR_TEXT_TELEMETRY)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Pogoda mini (mały, bez wiatru, z ostrzeżeniem!)
internal class MeteoMiniWidget : ExtraMeteoWidget(
    setOf(
        DpSize(60.dp, 50.dp),
        DpSize(120.dp, 50.dp),
        DpSize(110.dp, 105.dp),
        DpSize(220.dp, 60.dp),
        DpSize(220.dp, 105.dp)
    ),
    withIcon = true
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val tiny = size.width < 95.dp
        val strip = !tiny && size.height < 90.dp
        val wideTall = size.width >= 200.dp && size.height >= 90.dp
        val padH = when {
            tiny -> 6
            strip -> 10
            else -> 12
        }
        val padV = when {
            tiny -> 6
            strip -> 6
            else -> 10
        }
        WidgetShell(context, d.bgRes, MobileTabId.WEATHER, paddingH = padH, paddingV = padV) {
            when {
                tiny -> {
                    Column(
                        modifier = GlanceModifier.fillMaxSize(),
                        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        WIcon(d, 26)
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                            W("${d.temp}°", 16, bold = true)
                            Spacer(GlanceModifier.width(4.dp))
                            Box(modifier = GlanceModifier.size(7.dp).background(cp(d.rsoDot)).cornerRadius(4.dp)) {}
                        }
                    }
                }
                strip -> {
                    // Kompaktowy pasek 2x1 / 3x1 / 4x1: ikona + temp + miasto/stan + ostrzeżenie (bez wiatru!)
                    Row(
                        modifier = GlanceModifier.fillMaxSize(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        WIcon(d, 34)
                        Spacer(GlanceModifier.width(6.dp))
                        W("${d.temp}°", 24, bold = true)
                        Spacer(GlanceModifier.width(8.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W(d.city, 12, bold = true)
                            AlertInline(d, fontSize = 10, fullTitle = size.width >= 200.dp)
                        }
                        if (size.width >= 180.dp) {
                            RefreshButton()
                        }
                    }
                }
                wideTall -> {
                    // Szerszy mini (np. 3x2 / 4x2): bez wiatru, z ostrzeżeniem!
                    Row(
                        modifier = GlanceModifier.fillMaxSize(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        WIcon(d, 46)
                        Spacer(GlanceModifier.width(8.dp))
                        W("${d.temp}°", 32, bold = true)
                        Spacer(GlanceModifier.width(10.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W(d.city, 13, bold = true)
                            W("${d.condText} · odcz. ${d.feels}°", 11, COLOR_TEXT_SECONDARY)
                            Spacer(GlanceModifier.height(3.dp))
                            AlertInline(d, fontSize = 11, fullTitle = true)
                        }
                        RefreshButton()
                    }
                }
                else -> {
                    // Kwadratowy mini (2x2): miasto, ikona + temp, stan i pasek ostrzeżenia (bez wiatru!)
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                        W(d.city, 11, COLOR_TEXT_MUTED, modifier = GlanceModifier.defaultWeight())
                        Box(modifier = GlanceModifier.size(7.dp).background(cp(d.rsoDot)).cornerRadius(4.dp)) {}
                    }
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        WIcon(d, 34)
                        Spacer(GlanceModifier.width(6.dp))
                        W("${d.temp}°", 28, bold = true)
                    }
                    W(d.condText, 11, COLOR_TEXT_SECONDARY, maxLines = 1)
                    Spacer(GlanceModifier.defaultWeight())
                    AlertInline(d, fontSize = 10, fullTitle = false)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Biegacz: okno biegowe (spójne z Centrum Biegacza!)
internal class MeteoRunWindowWidget : ExtraMeteoWidget(
    setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp)),
    withIcon = true
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val small = size.width < 200.dp
        val tall = size.height >= 128.dp
        val scColor = cp(d.runner.scoreColor)
        WidgetShell(context, d.bgRes, MobileTabId.SPORT) {
            if (small) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_runner),
                        contentDescription = "Okno biegowe",
                        modifier = GlanceModifier.size(14.dp)
                    )
                    Spacer(GlanceModifier.width(4.dp))
                    W("Okno bieg.", 10, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    if (d.runner.score != null) {
                        W(d.runner.scoreText, 10, scColor, bold = true)
                    }
                }
                Spacer(GlanceModifier.height(6.dp))
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_clock),
                        contentDescription = "Godzina",
                        modifier = GlanceModifier.size(16.dp)
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    W(d.runner.windowTime, 15, bold = true, maxLines = 1)
                }
                W(d.runner.statusBadge, 10, scColor, bold = true)
                Spacer(GlanceModifier.height(6.dp))
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .cornerRadius(10.dp)
                        .background(COLOR_PILL_BG)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        WIcon(d, 22)
                        Spacer(GlanceModifier.width(5.dp))
                        W("${d.temp}° · ${d.windKph} km/h", 10, COLOR_TEXT_SECONDARY)
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                AlertInline(d, fontSize = 9, fullTitle = false)
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_runner),
                        contentDescription = "Biegacz",
                        modifier = GlanceModifier.size(15.dp)
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    W("MeteoRun · Okno biegowe", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    ScorePill(d.runner)
                    Spacer(GlanceModifier.width(3.dp))
                    RefreshButton()
                }
                Spacer(GlanceModifier.height(6.dp))
                val roomy = size.height >= 185.dp
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .cornerRadius(12.dp)
                        .background(COLOR_PILL_BG)
                        .padding(horizontal = 10.dp, vertical = if (roomy) 8.dp else 5.dp)
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_clock),
                            contentDescription = "Najlepsze okno",
                            modifier = GlanceModifier.size(if (roomy) 22.dp else 18.dp)
                        )
                        Spacer(GlanceModifier.width(7.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W(d.runner.statusBadge, if (roomy) 11 else 10, scColor, bold = true)
                            W(d.runner.windowTime, if (roomy) 16 else 14, COLOR_TEXT_PRIMARY, bold = true)
                            if (roomy) {
                                W(d.runner.windowNote, 10, COLOR_TEXT_TELEMETRY, maxLines = 1)
                            }
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.Horizontal.End) {
                            WIcon(d, if (roomy) 26 else 22)
                            W("${d.temp}°C", if (roomy) 13 else 12, COLOR_TEXT_PRIMARY, bold = true)
                        }
                    }
                }
                if (roomy) {
                    Spacer(GlanceModifier.height(8.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        MetricPill(
                            iconRes = R.drawable.ic_widget_thermo,
                            contentDesc = "Odczuwalna",
                            label = "Odczuw.",
                            value = "${d.feels}°C",
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        MetricPill(
                            iconRes = R.drawable.ic_weather_wind,
                            contentDesc = "Wiatr",
                            label = "Wiatr",
                            value = "${d.windKph} km/h",
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        MetricPill(
                            iconRes = R.drawable.ic_weather_humidity,
                            contentDesc = "Wilgotność",
                            label = "Wilg.",
                            value = "${d.humidity}%",
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    if (d.gearSummary.isNotBlank()) {
                        W("Ubiór: ${d.gearSummary}", 10, COLOR_TEXT_SECONDARY, maxLines = 1)
                        Spacer(GlanceModifier.height(3.dp))
                    }
                    AlertInline(d, fontSize = 11, fullTitle = true)
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_thermo),
                            contentDescription = "Odczuwalna",
                            modifier = GlanceModifier.size(12.dp)
                        )
                        Spacer(GlanceModifier.width(2.dp))
                        W("${d.feels}°", 10, COLOR_TEXT_TELEMETRY)
                        Spacer(GlanceModifier.width(7.dp))
                        Image(
                            provider = ImageProvider(R.drawable.ic_weather_wind),
                            contentDescription = "Wiatr",
                            modifier = GlanceModifier.size(12.dp)
                        )
                        Spacer(GlanceModifier.width(2.dp))
                        W("${d.windKph} km/h", 10, COLOR_TEXT_TELEMETRY)
                        Spacer(GlanceModifier.width(7.dp))
                        Image(
                            provider = ImageProvider(R.drawable.ic_weather_humidity),
                            contentDescription = "Wilgotność",
                            modifier = GlanceModifier.size(12.dp)
                        )
                        Spacer(GlanceModifier.width(2.dp))
                        W("${d.humidity}%", 10, COLOR_TEXT_TELEMETRY)
                        Spacer(GlanceModifier.defaultWeight())
                        AlertInline(d, fontSize = 10, fullTitle = false)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Biegacz: tydzień
@Composable
private fun WeeklyProgressBar(progressPct: Int) {
    val widthPx = 480
    val heightPx = 14
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val trackPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33FFFFFF
    }
    val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = if (progressPct >= 100) 0xFF4ADE80.toInt() else 0xFF38BDF8.toInt()
    }
    val r = heightPx / 2f
    canvas.drawRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), r, r, trackPaint)
    val frac = (progressPct.coerceIn(0, 100) / 100f)
    if (frac > 0.01f) {
        val fillW = (widthPx * frac).coerceAtLeast(heightPx.toFloat())
        canvas.drawRoundRect(0f, 0f, fillW, heightPx.toFloat(), r, r, fillPaint)
    }
    Image(
        provider = ImageProvider(bmp),
        contentDescription = "Postęp $progressPct%",
        contentScale = androidx.glance.layout.ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxWidth().height(6.dp)
    )
}

internal class MeteoRunWeekWidget : ExtraMeteoWidget(
    setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp)),
    withIcon = false,
    includeTrainingMetrics = true
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val small = size.width < 200.dp
        val tall = size.height >= 125.dp
        val extraTall = size.height >= 180.dp
        val progressColor = cp(if (d.weeklyProgressPct >= 100) Color(0xFF4ADE80) else Color(0xFF38BDF8))
        WidgetShell(context, d.bgRes, MobileTabId.SPORT) {
            if (small) {
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_calendar),
                        contentDescription = "Ten tydzień",
                        modifier = GlanceModifier.size(13.dp)
                    )
                    Spacer(GlanceModifier.width(4.dp))
                    W("Ten tydzień", 11, COLOR_BRAND_ACCENT, bold = true)
                }
                Spacer(GlanceModifier.defaultWeight())
                W("${d.weeklyKm} km", 22, bold = true)
                W("${d.weeklyRuns} biegów · ${d.weeklyProgressPct}% celu", 10, COLOR_TEXT_SECONDARY)
                Spacer(GlanceModifier.height(5.dp))
                WeeklyProgressBar(d.weeklyProgressPct)
                Spacer(GlanceModifier.height(5.dp))
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    W("VO₂max ", 10, COLOR_TEXT_MUTED)
                    W(d.vo2Text, 11, COLOR_TEXT_PRIMARY, bold = true)
                    if (d.vo2DeltaText.isNotBlank()) {
                        val dc = if (d.vo2DeltaPositive == true) Color(0xFF4ADE80) else Color(0xFFF87171)
                        Spacer(GlanceModifier.width(4.dp))
                        W(d.vo2DeltaText, 10, cp(dc), bold = true)
                    }
                }
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_calendar),
                        contentDescription = "Ten tydzień",
                        modifier = GlanceModifier.size(15.dp)
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    W("MeteoRun · Ten tydzień", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    ScorePill(d.runner)
                    Spacer(GlanceModifier.width(3.dp))
                    RefreshButton()
                }
                Spacer(GlanceModifier.height(6.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Dystans", 10, COLOR_TEXT_MUTED)
                        W("${d.weeklyKm} km", 21, bold = true)
                    }
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Biegi", 10, COLOR_TEXT_MUTED)
                        W("${d.weeklyRuns}", 21, bold = true)
                    }
                    if (tall || size.width >= 270.dp) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W("Średnio", 10, COLOR_TEXT_MUTED)
                            W("${d.avgKm} km", 21, bold = true)
                        }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .cornerRadius(14.dp)
                        .background(COLOR_PILL_BG)
                        .padding(horizontal = 10.dp, vertical = if (tall) 8.dp else 6.dp)
                ) {
                    Column(modifier = GlanceModifier.fillMaxWidth()) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Vertical.CenterVertically
                        ) {
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                W("VO₂max", 9, COLOR_TEXT_MUTED)
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    W(d.vo2Text, if (tall) 17 else 15, COLOR_TEXT_PRIMARY, bold = true)
                                    if (d.vo2DeltaText.isNotBlank()) {
                                        val dc = if (d.vo2DeltaPositive == true) Color(0xFF4ADE80) else Color(0xFFF87171)
                                        Spacer(GlanceModifier.width(5.dp))
                                        Box(
                                            modifier = GlanceModifier
                                                .cornerRadius(6.dp)
                                                .background(cp(dc.copy(alpha = 0.22f)))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            W(d.vo2DeltaText, 9, cp(dc), bold = true)
                                        }
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.Horizontal.End) {
                                W("Postęp celu · ${d.weeklyKm}/${d.weeklyTargetKm} km", 9, COLOR_TEXT_MUTED)
                                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                                    W("${d.weeklyProgressPct}%", if (tall) 15 else 13, progressColor, bold = true)
                                    if (d.marathonShapePct > 0 || d.ctl > 0) {
                                        val shapeLabel = if (d.ctl > 0) {
                                            val deltaPart = if (d.ctlDelta7Text.isNotBlank()) " (${d.ctlDelta7Text})" else ""
                                            " · CTL ${d.ctl}$deltaPart"
                                        } else {
                                            " · Forma ${d.marathonShapePct}%"
                                        }
                                        W(shapeLabel, 10, COLOR_TEXT_SECONDARY)
                                    }
                                }
                            }
                        }
                        Spacer(GlanceModifier.height(if (tall) 6.dp else 4.dp))
                        WeeklyProgressBar(d.weeklyProgressPct)
                    }
                }
                if (extraTall && d.weeklyDailyKm.size == 7) {
                    Spacer(GlanceModifier.height(6.dp))
                    val dayNames = listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd")
                    val maxKm = (d.weeklyDailyKm.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(12.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Vertical.Bottom
                        ) {
                            d.weeklyDailyKm.forEachIndexed { idx, km ->
                                val isToday = idx == d.todayWeekdayIndex
                                val frac = (km / maxKm).toFloat().coerceIn(0f, 1f)
                                val barDp = if (km <= 0.05) 3 else (4 + (frac * 20f).roundToInt()).coerceIn(4, 24)
                                val barColor = when {
                                    km <= 0.05 -> Color(0x28FFFFFF)
                                    isToday -> Color(0xFF4ADE80)
                                    else -> Color(0xFF38BDF8)
                                }
                                Column(
                                    modifier = GlanceModifier.defaultWeight(),
                                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                                    verticalAlignment = Alignment.Vertical.Bottom
                                ) {
                                    if (km >= 0.5) {
                                        W("${km.roundToInt()}", 8, if (isToday) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED, bold = isToday)
                                    }
                                    Box(
                                        modifier = GlanceModifier
                                            .width(12.dp)
                                            .height(barDp.dp)
                                            .background(cp(barColor))
                                            .cornerRadius(3.dp)
                                    ) {}
                                    Spacer(GlanceModifier.height(2.dp))
                                    W(
                                        dayNames[idx],
                                        8,
                                        if (isToday) COLOR_BRAND_ACCENT else COLOR_TEXT_MUTED,
                                        bold = isToday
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

// ---------------------------------------------------------------- Odbiorniki
abstract class MeteoWidgetReceiverBase : androidx.glance.appwidget.GlanceAppWidgetReceiver() {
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

class MeteoAirWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoAirWidget()
}

class MeteoMiniWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoMiniWidget()
}

class MeteoRunWindowWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoRunWindowWidget()
}

class MeteoRunWeekWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoRunWeekWidget()
}
