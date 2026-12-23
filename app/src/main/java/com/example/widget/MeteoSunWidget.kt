package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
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
import androidx.glance.layout.ContentScale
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
import com.example.domain.SolarHorizonInfo
import com.example.model.MobileTabId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.min
import kotlin.math.roundToInt

private data class SunWidgetData(
    val city: String,
    val bgRes: Int,
    val horizon: SolarHorizonInfo,
    val horizonBitmap: Bitmap,
    val uvValue: Int,
    val uvLabel: String,
    val uvColor: Color,
    val pressureHpa: Int,
    val pressureTrendArrow: String,
    val dewPointC: Int?,
    val dewLabel: String,
    val localClock: String
)

private fun uvAssessment(uv: Int): Pair<String, Color> = when {
    uv <= 2 -> "Niski" to Color(0xFF4ADE80)
    uv <= 5 -> "Umiark." to Color(0xFFFACC15)
    uv <= 7 -> "Wysoki" to Color(0xFFFB923C)
    uv <= 10 -> "B. wysoki" to Color(0xFFEF4444)
    else -> "Ekstrem." to Color(0xFFB91C1C)
}

/**
 * Renderuje widnokrąg ze słońcem w wysokiej rozdzielczości (spójny z widokiem w aplikacji):
 * strefa nieba i nocy, kopuła dnia z gradientem, linia południa słonecznego,
 * krzywa słońca (dzień / noc), znaczniki wschodu i zachodu oraz świecąca tarcza słońca/księżyca.
 */
private fun renderSolarHorizonBitmap(
    horizon: SolarHorizonInfo,
    widthPx: Int = 640,
    heightPx: Int = 220
): Bitmap {
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val w = widthPx.toFloat()
    val h = heightPx.toFloat()
    val corner = 28f

    val clipPath = Path().apply {
        addRoundRect(RectF(0f, 0f, w, h), corner, corner, Path.Direction.CW)
    }
    canvas.save()
    canvas.clipPath(clipPath)

    val padX = 28f
    val topPad = 24f
    val bottomPad = 38f
    val plotW = (w - padX * 2f).coerceAtLeast(1f)
    val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
    val horizonY = topPad + plotH * 0.60f
    val maxUp = (horizonY - topPad) * 0.88f
    val maxDown = (h - bottomPad - horizonY) * 0.82f

    fun xAt(frac: Float): Float = padX + frac.coerceIn(0f, 1f) * plotW
    fun yAt(frac: Float): Float {
        val elev = horizon.solarElevationAt(frac)
        return if (elev >= 0f) horizonY - elev * maxUp else horizonY - elev * maxDown
    }

    // Strefa nieba (nad widnokręgiem)
    val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, horizonY,
            0xB80F243B.toInt(),
            0x3678350F,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w, horizonY, skyPaint)

    // Strefa nocy (pod widnokręgiem)
    val nightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, horizonY, 0f, h,
            0xCC090F1D.toInt(),
            0xE8050811.toInt(),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, horizonY, w, h, nightPaint)

    val sunriseX = xAt(horizon.sunriseFrac)
    val sunsetX = xAt(horizon.sunsetFrac)
    val noonX = xAt(horizon.noonFrac)
    val nowX = xAt(horizon.nowFrac)
    val nowY = yAt(horizon.nowFrac)

    if (horizon.hasValidTimes && sunsetX > sunriseX) {
        // Kopuła światła dziennego
        val domePath = Path().apply {
            moveTo(sunriseX, horizonY)
            val steps = 84
            for (i in 0..steps) {
                val f = horizon.sunriseFrac + (horizon.sunsetFrac - horizon.sunriseFrac) * (i / steps.toFloat())
                lineTo(xAt(f), yAt(f))
            }
            lineTo(sunsetX, horizonY)
            close()
        }
        val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, yAt(horizon.noonFrac), 0f, horizonY,
                0x60FBBF24,
                0x14F59E0B,
                Shader.TileMode.CLAMP
            )
            style = Paint.Style.FILL
        }
        canvas.drawPath(domePath, domePaint)

        // Przebyta część dnia pod łukiem
        if (horizon.isDaytime && horizon.nowFrac > horizon.sunriseFrac) {
            val endFrac = min(horizon.nowFrac, horizon.sunsetFrac)
            val elapsedPath = Path().apply {
                moveTo(sunriseX, horizonY)
                val steps = 48
                for (i in 0..steps) {
                    val f = horizon.sunriseFrac + (endFrac - horizon.sunriseFrac) * (i / steps.toFloat())
                    lineTo(xAt(f), yAt(f))
                }
                lineTo(xAt(endFrac), horizonY)
                close()
            }
            val elapsedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x33F59E0B
                style = Paint.Style.FILL
            }
            canvas.drawPath(elapsedPath, elapsedPaint)
        }

        // Przerywana linia południa słonecznego
        val noonGuide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x66F59E0B
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(7f, 7f), 0f)
        }
        canvas.drawLine(noonX, yAt(horizon.noonFrac), noonX, horizonY, noonGuide)
    }

    // Przerywana krzywa nocna (0..24h)
    val nightCurve = Path().apply {
        val steps = 96
        for (i in 0..steps) {
            val f = i / steps.toFloat()
            val px = xAt(f)
            val py = yAt(f)
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
    }
    val nightCurvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x6664748B
        strokeWidth = 2.6f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(7f, 6f), 0f)
    }
    canvas.drawPath(nightCurve, nightCurvePaint)

    // Linia widnokręgu + podziałki 6h
    val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x7A94A3B8
        strokeWidth = 2.4f
    }
    canvas.drawLine(padX, horizonY, w - padX, horizonY, horizonPaint)
    val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x6694A3B8
        strokeWidth = 2f
    }
    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { tf ->
        val tx = xAt(tf)
        canvas.drawLine(tx, horizonY - 5f, tx, horizonY + 5f, tickPaint)
    }

    if (horizon.hasValidTimes && sunsetX > sunriseX) {
        // Złoty pasek długości dnia na samym widnokręgu
        val spanBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFBBF24.toInt()
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(sunriseX, horizonY, sunsetX, horizonY, spanBarPaint)

        // Złoty łuk dzienny nad widnokręgiem
        val dayArc = Path().apply {
            val steps = 72
            for (i in 0..steps) {
                val f = horizon.sunriseFrac + (horizon.sunsetFrac - horizon.sunriseFrac) * (i / steps.toFloat())
                val px = xAt(f)
                val py = yAt(f)
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
        }
        val dayArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBBF24.toInt()
            strokeWidth = 4.6f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(dayArc, dayArcPaint)

        // Kropki wschodu i zachodu
        val markerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF59E0B.toInt()
            style = Paint.Style.FILL
        }
        val markerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
        }
        canvas.drawCircle(sunriseX, horizonY, 7f, markerFill)
        canvas.drawCircle(sunriseX, horizonY, 7f, markerRing)
        canvas.drawCircle(sunsetX, horizonY, 7f, markerFill)
        canvas.drawCircle(sunsetX, horizonY, 7f, markerRing)
    }

    // Aktualna pozycja słońca (dzień) lub księżyca (noc) z poświatą
    val glowColor = if (horizon.isDaytime) 0x55FBBF24 else 0x4493C5FD
    val coreColor = if (horizon.isDaytime) 0xFFFDE047.toInt() else 0xFFE2E8F0.toInt()
    val strokeColor = if (horizon.isDaytime) 0xFFF59E0B.toInt() else 0xFF60A5FA.toInt()
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = glowColor }
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coreColor }
    val orbStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = strokeColor
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }
    canvas.drawCircle(nowX, nowY, 20f, glowPaint)
    canvas.drawCircle(nowX, nowY, 10f, corePaint)
    canvas.drawCircle(nowX, nowY, 10f, orbStroke)

    // Etykiety godzin wschodu i zachodu na dole
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE2E8F0.toInt()
        textSize = 21f
        isFakeBoldText = true
    }
    if (horizon.hasValidTimes) {
        labelPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("↑ ${horizon.sunriseLabel}", padX, h - 11f, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("↓ ${horizon.sunsetLabel}", w - padX, h - 11f, labelPaint)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA94A3B8.toInt()
        textSize = 18f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("Południe ${horizon.solarNoonLabel}", w * 0.5f, h - 11f, subPaint)

    // Delikatne obramowanie
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33FFFFFF
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), corner, corner, borderPaint)

    canvas.restore()
    return bmp
}

private suspend fun loadSunWidgetData(context: Context, prefs: UserPreferencesState): SunWidgetData {
    val cached = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather

    val nowMs = System.currentTimeMillis()
    val tzId = cached?.location?.tzId?.trim().orEmpty()
    val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
    val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date(nowMs))
    val localClock = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(nowMs))
    val todayForecast = cached?.forecastDays?.firstOrNull { it.date == dateStr }
        ?: cached?.forecastDays?.firstOrNull()

    var rawSr = todayForecast?.astro?.sunrise
    var rawSs = todayForecast?.astro?.sunset
    val lat = cached?.location?.lat
    val lon = cached?.location?.lon
    if ((rawSr.isNullOrBlank() || rawSs.isNullOrBlank()) && lat != null && lon != null) {
        val computed = RunnerMath.computeSunTimes(lat, lon, dateStr, tz.id)
        if (rawSr.isNullOrBlank()) rawSr = computed.first
        if (rawSs.isNullOrBlank()) rawSs = computed.second
    }
    val solar = RunnerMath.computeSolarHorizonInfo(rawSr, rawSs, tz.id, nowMs)
    val horizonBitmap = renderSolarHorizonBitmap(solar)

    val uv = (cached?.current?.uv ?: 0.0).roundToInt().coerceAtLeast(0)
    val (uvLabel, uvColor) = uvAssessment(uv)

    val pressureNow = cached?.current?.pressureMb ?: prefs.lastWeatherPressureMb
    val nowPrefix = SimpleDateFormat("yyyy-MM-dd HH", Locale.US).apply { timeZone = tz }.format(Date(nowMs))
    val futurePressure = cached?.forecastDays
        ?.flatMap { it.hour }
        ?.filter { it.time.replace('T', ' ').take(13) > nowPrefix }
        ?.getOrNull(2)
        ?.pressureMb
    val trendArrow = when {
        futurePressure == null -> "→"
        futurePressure - pressureNow >= 1.2 -> "↑"
        futurePressure - pressureNow <= -1.2 -> "↓"
        else -> "→"
    }

    val dpDouble = cached?.current?.dewpointC
    val dewLabel = dpDouble?.let { RunnerMath.getDewPointAnalysis(it).status } ?: "–"

    return SunWidgetData(
        city = prefs.lastCity.ifBlank { "Warszawa" },
        bgRes = WidgetBackgroundMapper.drawableForOpacity(prefs.widgetOpacityPercent.coerceIn(0, 100)),
        horizon = solar,
        horizonBitmap = horizonBitmap,
        uvValue = uv,
        uvLabel = uvLabel,
        uvColor = uvColor,
        pressureHpa = pressureNow.roundToInt(),
        pressureTrendArrow = trendArrow,
        dewPointC = dpDouble?.roundToInt(),
        dewLabel = dewLabel,
        localClock = localClock
    )
}

/** Widget: widnokrąg ze słońcem (jak w aplikacji), czas do zmroku, UV, ciśnienie z trendem i punkt rosy. */
internal class MeteoSunWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PreferencesRepository(context)
        val initial = loadSunWidgetData(context, repo.preferencesFlow.first())
        var isFirst = true
        val flow = repo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val data = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadSunWidgetData(context, prefs)
                    }
                    emit(data)
                }
            }
        provideContent {
            val data by flow.collectAsState(initial)
            SunWidgetContent(context, data, LocalSize.current)
        }
    }
}

@Composable
private fun SunWidgetContent(context: Context, d: SunWidgetData, size: DpSize) {
    val wide = size.width >= 210.dp
    val tall = size.height >= 135.dp
    val uvCp = ColorProvider(d.uvColor, d.uvColor)

    GlanceTheme {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(24.dp)
                .background(ImageProvider(d.bgRes))
                .padding(horizontal = 11.dp, vertical = 9.dp)
                .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.WEATHER))),
            verticalAlignment = Alignment.Vertical.Top
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Image(
                    provider = ImageProvider(if (d.horizon.isDaytime) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon),
                    contentDescription = "Słońce",
                    modifier = GlanceModifier.size(14.dp)
                )
                Spacer(GlanceModifier.width(5.dp))
                Text(
                    text = if (wide) "Outdoor · ${d.city} · ${d.localClock}" else d.city,
                    style = TextStyle(color = COLOR_BRAND_ACCENT, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                if (wide) {
                    Text(
                        text = d.horizon.remainingOrUntilLabel,
                        style = TextStyle(color = COLOR_TEXT_SECONDARY, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(5.dp))
                }
                Box(modifier = GlanceModifier.padding(2.dp).clickable(actionRunCallback<RefreshWidgetAction>())) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Odśwież",
                        modifier = GlanceModifier.size(13.dp)
                    )
                }
            }
            if (!wide) {
                Text(
                    text = d.horizon.remainingOrUntilLabel,
                    style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Spacer(GlanceModifier.height(4.dp))
            Image(
                provider = ImageProvider(d.horizonBitmap),
                contentDescription = "Widnokrąg: wschód ${d.horizon.sunriseLabel}, zachód ${d.horizon.sunsetLabel}",
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .cornerRadius(12.dp)
            )
            if (tall || wide) {
                Spacer(GlanceModifier.height(5.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(9.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Column {
                            Text("UV", style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 8.sp), maxLines = 1)
                            Text(
                                "${d.uvValue} · ${d.uvLabel}",
                                style = TextStyle(color = uvCp, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(GlanceModifier.width(5.dp))
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(9.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Column {
                            Text("Ciśnienie", style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 8.sp), maxLines = 1)
                            Text(
                                "${d.pressureHpa} ${d.pressureTrendArrow}",
                                style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                    if (wide && d.dewPointC != null) {
                        Spacer(GlanceModifier.width(5.dp))
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .cornerRadius(9.dp)
                                .background(COLOR_PILL_BG)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Column {
                                Text("Pkt rosy", style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 8.sp), maxLines = 1)
                                Text(
                                    "${d.dewPointC}° · ${d.dewLabel}",
                                    style = TextStyle(color = COLOR_TEXT_PRIMARY, fontSize = 10.sp, fontWeight = FontWeight.Bold),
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

class MeteoSunWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoSunWidget()
}
