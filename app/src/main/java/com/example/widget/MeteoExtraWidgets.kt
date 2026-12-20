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
import androidx.glance.unit.ColorProvider as GlanceColorProvider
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
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.domain.RunnerMath
import com.example.model.MobileTabId
import com.example.ui.components.loadWeatherIconBitmap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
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
    val bestWindowTime: String,
    val bestWindowNote: String,
    val weeklyKm: String,
    val weeklyRuns: Int,
    val avgKm: String,
    val rsoDot: Color,
    val rsoBadge: String
)

private fun fmt1(v: Double?): String =
    v?.let { String.format(Locale.US, "%.1f", it).replace('.', ',') } ?: "–"

private suspend fun loadExtraData(context: Context, prefs: UserPreferencesState, withIcon: Boolean): ExtraWidgetData {
    val cached = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather
    val isDay = if (cached != null) {
        !RunnerMath.resolveIsNightByAstro(cached, System.currentTimeMillis())
    } else prefs.lastWeatherIsDay
    val code = prefs.lastWeatherCondCode
    val condText = RunnerMath.translateWeatherCondition(code, isDay, prefs.lastWeatherCondText.ifBlank { "Słonecznie" })
    val bitmap = if (withIcon) {
        loadWeatherIconBitmap(context, prefs.iconMode, code, isDay, condText, cached?.current?.condition?.icon.orEmpty(), 140)
    } else null
    val aq = cached?.current?.airQuality
    val aqi = aq?.usEpaIndex
    val aqLabel = if (aqi != null) RunnerMath.getAirQualityAssessment(aqi, aq?.pm25, aq?.pm10).label else "Brak danych"
    val window = prefs.lastBestRunWindow.ifBlank { "17:00 – 19:00 (optymalne warunki)" }
    val windowTime = window.substringBefore(" (").trim()
    val windowNote = if (window.contains("(")) window.substringAfter("(").removeSuffix(")").trim() else ""
    val runs = prefs.lastWeeklyRunsCount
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
        bestWindowTime = windowTime,
        bestWindowNote = windowNote,
        weeklyKm = fmt1(prefs.lastWeeklyKm),
        weeklyRuns = runs,
        avgKm = if (runs > 0) fmt1(prefs.lastWeeklyKm / runs) else "–",
        rsoDot = WidgetAlertHelper.dotColorForLevel(prefs.lastWeatherRsoLevel),
        rsoBadge = WidgetAlertHelper.formatBadge(prefs.lastWeatherRsoLevel, prefs.lastWeatherRsoUpcoming)
    )
}

private val AQI_COLORS = listOf(
    Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFFBBF24),
    Color(0xFFFB923C), Color(0xFFF87171), Color(0xFFEF4444)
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
    Row(modifier = GlanceModifier.fillMaxWidth().height(6.dp)) {
        for (i in 1..6) {
            val base = AQI_COLORS[i - 1]
            val c = when {
                index == null -> Color(0x33FFFFFF)
                i == index -> base
                else -> base.copy(alpha = 0.28f)
            }
            Box(modifier = GlanceModifier.defaultWeight().height(6.dp).background(c).cornerRadius(3.dp)) {}
            if (i < 6) Spacer(GlanceModifier.width(2.dp))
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
private fun WidgetShell(
    context: Context,
    bgRes: Int,
    tab: MobileTabId,
    padding: Int = 12,
    content: @Composable ColumnScope.() -> Unit
) {
    GlanceTheme {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(24.dp)
                .background(ImageProvider(bgRes))
                .padding(padding.dp)
                .clickable(actionStartActivity(buildWidgetLaunchIntent(context, tab))),
            verticalAlignment = Alignment.Vertical.Top
        ) {
            content()
        }
    }
}

/** Baza: dane czytane na bieżąco, układ zależy od rozmiaru (SizeMode.Responsive). */
internal abstract class ExtraMeteoWidget(
    sizes: Set<DpSize>,
    private val withIcon: Boolean
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(sizes)

    @Composable
    protected abstract fun Content(context: Context, d: ExtraWidgetData, size: DpSize)

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PreferencesRepository(context)
        val initial = loadExtraData(context, repo.preferencesFlow.first(), withIcon)
        val flow = repo.preferencesFlow.mapLatest { loadExtraData(context, it, withIcon) }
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
        val tall = size.height >= 180.dp
        val aqColor = cp(aqiColor(d.aqiIndex))
        WidgetShell(context, d.bgRes, MobileTabId.WEATHER) {
            if (small) {
                W(d.city, 11, COLOR_TEXT_MUTED)
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    WIcon(d, 34)
                    Spacer(GlanceModifier.width(6.dp))
                    W("${d.temp}°", 28, bold = true)
                }
                Spacer(GlanceModifier.defaultWeight())
                W("Powietrze", 10, COLOR_TEXT_MUTED)
                W(d.aqLabel, 14, aqColor, bold = true)
                Spacer(GlanceModifier.height(4.dp))
                AqiBar(d.aqiIndex)
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    W("MeteoRun · ${d.city}", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    RefreshButton()
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                            WIcon(d, 44)
                            Spacer(GlanceModifier.width(6.dp))
                            W("${d.temp}°", 32, bold = true)
                        }
                        W(d.condText, 12, COLOR_TEXT_SECONDARY)
                    }
                    Spacer(GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Jakość powietrza", 10, COLOR_TEXT_MUTED)
                        W(d.aqLabel, 18, aqColor, bold = true)
                        if (d.aqiIndex != null) W("US EPA ${d.aqiIndex}", 11, COLOR_TEXT_SECONDARY)
                        Spacer(GlanceModifier.height(4.dp))
                        AqiBar(d.aqiIndex)
                    }
                }
                if (tall) {
                    Spacer(GlanceModifier.height(10.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W("PM2.5", 10, COLOR_TEXT_MUTED)
                            W("${fmt1(d.pm25)} µg/m³", 14, bold = true)
                        }
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W("PM10", 10, COLOR_TEXT_MUTED)
                            W("${fmt1(d.pm10)} µg/m³", 14, bold = true)
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    W("Odczuwalna ${d.feels}° · wiatr ${d.windKph} km/h · wilg. ${d.humidity}%", 11, COLOR_TEXT_TELEMETRY)
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Pogoda mini
internal class MeteoMiniWidget : ExtraMeteoWidget(
    setOf(DpSize(60.dp, 60.dp), DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp)),
    withIcon = true
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val tiny = size.width < 90.dp
        val wide = size.width >= 200.dp
        WidgetShell(context, d.bgRes, MobileTabId.WEATHER, padding = if (tiny) 6 else 12) {
            when {
                tiny -> {
                    WIcon(d, 28)
                    W("${d.temp}°", 18, bold = true)
                }
                wide -> {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                        WIcon(d, 52)
                        Spacer(GlanceModifier.width(8.dp))
                        W("${d.temp}°", 38, bold = true)
                        Spacer(GlanceModifier.width(12.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W(d.city, 14, bold = true)
                            W(d.condText, 12, COLOR_TEXT_SECONDARY)
                            W("Odczuwalna ${d.feels}° · wiatr ${d.windKph} km/h", 11, COLOR_TEXT_TELEMETRY)
                        }
                        RefreshButton()
                    }
                }
                else -> {
                    W(d.city, 11, COLOR_TEXT_MUTED)
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        WIcon(d, 38)
                        Spacer(GlanceModifier.width(6.dp))
                        W("${d.temp}°", 32, bold = true)
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    W(d.condText, 12, COLOR_TEXT_SECONDARY, maxLines = 2)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Biegacz: okno biegowe
internal class MeteoRunWindowWidget : ExtraMeteoWidget(
    setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp)),
    withIcon = false
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val small = size.width < 200.dp
        val tall = size.height >= 170.dp
        WidgetShell(context, d.bgRes, MobileTabId.SPORT) {
            if (small) {
                W("Okno biegowe", 11, COLOR_BRAND_ACCENT, bold = true)
                Spacer(GlanceModifier.height(4.dp))
                W(d.bestWindowTime, 17, bold = true, maxLines = 2)
                Spacer(GlanceModifier.defaultWeight())
                W("${d.temp}°C · ${d.windKph} km/h", 11, COLOR_TEXT_SECONDARY)
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    W("MeteoRun · Najlepsze okno na bieg", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    RefreshButton()
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W(d.bestWindowTime, 24, bold = true, maxLines = 2)
                        if (d.bestWindowNote.isNotEmpty()) W(d.bestWindowNote, 12, COLOR_TEXT_SECONDARY, maxLines = 2)
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Horizontal.End) {
                        W("${d.temp}°C", 22, bold = true)
                        W("${d.windKph} km/h", 12, COLOR_TEXT_SECONDARY)
                    }
                }
                if (tall) {
                    Spacer(GlanceModifier.height(10.dp))
                    W("Teraz: ${d.condText}", 12, COLOR_TEXT_SECONDARY)
                    W("Odczuwalna ${d.feels}° · wilgotność ${d.humidity}%", 11, COLOR_TEXT_TELEMETRY)
                    Spacer(GlanceModifier.defaultWeight())
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Box(modifier = GlanceModifier.size(8.dp).background(d.rsoDot).cornerRadius(4.dp)) {}
                        Spacer(GlanceModifier.width(6.dp))
                        W("Ostrzeżenia: ${d.rsoBadge}", 11, COLOR_TEXT_MUTED)
                    }
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Biegacz: tydzień
internal class MeteoRunWeekWidget : ExtraMeteoWidget(
    setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp)),
    withIcon = false
) {
    @Composable
    override fun Content(context: Context, d: ExtraWidgetData, size: DpSize) {
        val small = size.width < 200.dp
        val tall = size.height >= 170.dp
        WidgetShell(context, d.bgRes, MobileTabId.SPORT) {
            if (small) {
                W("Ten tydzień", 11, COLOR_BRAND_ACCENT, bold = true)
                Spacer(GlanceModifier.defaultWeight())
                W("${d.weeklyKm} km", 26, bold = true)
                W("${d.weeklyRuns} biegów", 12, COLOR_TEXT_SECONDARY)
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    W("MeteoRun · Ten tydzień", 12, COLOR_BRAND_ACCENT, bold = true, modifier = GlanceModifier.defaultWeight())
                    RefreshButton()
                }
                Spacer(GlanceModifier.height(6.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Dystans", 10, COLOR_TEXT_MUTED)
                        W("${d.weeklyKm} km", 26, bold = true)
                    }
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        W("Biegi", 10, COLOR_TEXT_MUTED)
                        W("${d.weeklyRuns}", 26, bold = true)
                    }
                    if (tall || size.width >= 270.dp) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            W("Średnio", 10, COLOR_TEXT_MUTED)
                            W("${d.avgKm} km", 26, bold = true)
                        }
                    }
                }
                if (tall) {
                    Spacer(GlanceModifier.defaultWeight())
                    W("Najlepsze okno dziś: ${d.bestWindowTime}", 12, COLOR_TEXT_SECONDARY, maxLines = 2)
                    W("${d.temp}°C · ${d.condText} · wiatr ${d.windKph} km/h", 11, COLOR_TEXT_TELEMETRY)
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Odbiorniki
abstract class MeteoWidgetReceiverBase : androidx.glance.appwidget.GlanceAppWidgetReceiver() {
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
