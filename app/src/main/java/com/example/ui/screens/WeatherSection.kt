package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.LayoutOrder
import com.example.data.network.RsoService
import com.example.domain.RunnerMath
import com.example.model.DashboardOrderConfig
import com.example.model.IconSetMode
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertSeverity
import com.example.model.WeatherApiResponse
import com.example.model.WeatherForecastDay
import com.example.model.WeatherHour
import com.example.model.WeatherMainWidgetId
import com.example.model.WeatherTelemetryWidgetId
import com.example.ui.components.MeteoCard
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ReorderableWidgetWrapper
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.components.WeatherIcon
import com.example.ui.theme.LocalMeteoTheme
import com.example.widget.WidgetAlertHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun fmtNum1(v: Double): String = String.format(Locale.US, "%.1f", v).replace('.', ',')

@Composable
fun WeatherSection(
    weather: WeatherApiResponse?,
    loading: Boolean,
    error: String?,
    iconMode: IconSetMode,
    editLayoutMode: Boolean,
    orderConfig: DashboardOrderConfig,
    onMoveMainWidget: (Int, Int) -> Unit,
    onMoveTelemetryWidget: (Int, Int) -> Unit,
    onRetryWeather: () -> Unit,
    modifier: Modifier = Modifier,
    rsoAlerts: List<RegionalAlert> = emptyList(),
    rsoNotices: List<RegionalAlert> = emptyList(),
    rsoComplete: Boolean = false,
    onOpenAlert: ((String, String) -> Unit)? = null
) {
    val palette = LocalMeteoTheme.current

    val mainOrder = remember(orderConfig.weatherMainWidgets) {
        val parsed = orderConfig.weatherMainWidgets.mapNotNull { WeatherMainWidgetId.fromWire(it) }.distinct()
        (parsed + LayoutOrder.DEFAULT_WEATHER_MAIN_ORDER.filter { it !in parsed })
    }
    val telemetryOrder = remember(orderConfig.weatherTelemetryWidgets) {
        val parsed = orderConfig.weatherTelemetryWidgets.mapNotNull { WeatherTelemetryWidgetId.fromWire(it) }.distinct()
        (parsed + LayoutOrder.DEFAULT_WEATHER_TELEMETRY_ORDER.filter { it !in parsed })
    }

    if (weather == null) {
        MeteoCard(modifier = modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Bez błędu i bez danych to po prostu start aplikacji: pokaż ładowanie, nie komunikat o błędzie.
                if (loading || error == null) {
                    CircularProgressIndicator(color = palette.accent)
                    Text(
                        text = "Pobieranie prognozy pogody…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = palette.statusWarn,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = error ?: "Nie udało się załadować prognozy pogody.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    Button(
                        onClick = onRetryWeather,
                        modifier = Modifier.testTag("retry_weather_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Spróbuj ponownie")
                    }
                }
            }
        }
        return
    }

    val upcomingHours = remember(weather) {
        val all = weather.forecastDays.flatMap { it.hour }
        // „Teraz” liczone w strefie czasowej wybranego miejsca, nie telefonu.
        val tzId = weather.location.tzId.trim()
        val tz = if (tzId.isNotBlank()) java.util.TimeZone.getTimeZone(tzId) else java.util.TimeZone.getDefault()
        val nowHourPrefix = SimpleDateFormat("yyyy-MM-dd HH", Locale.US).apply { timeZone = tz }.format(java.util.Date())
        val idx = all.indexOfFirst { it.time.replace('T', ' ').take(13) >= nowHourPrefix }
        if (idx >= 0) all.drop(idx).take(24) else all.take(24)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        mainOrder.forEachIndexed { idx, widgetId ->
            ReorderableWidgetWrapper(
                title = widgetId.titlePl,
                editMode = editLayoutMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < mainOrder.lastIndex,
                onMoveUp = { onMoveMainWidget(idx, -1) },
                onMoveDown = { onMoveMainWidget(idx, 1) }
            ) {
                when (widgetId) {
                    WeatherMainWidgetId.HERO -> WeatherHeroCard(weather, iconMode, rsoAlerts, rsoNotices, rsoComplete, onOpenAlert)
                    WeatherMainWidgetId.HOURLY -> WeatherHourlyCard(upcomingHours.take(14), iconMode)
                    WeatherMainWidgetId.DAILY -> WeatherDailyCard(
                        days = weather.forecastDays,
                        locationLocalTime = weather.location.localtime.orEmpty(),
                        iconMode = iconMode
                    )
                    WeatherMainWidgetId.TELEMETRY_GRID -> WeatherTelemetryGrid(
                        weather = weather,
                        hours24 = upcomingHours,
                        telemetryOrder = telemetryOrder,
                        editLayoutMode = editLayoutMode,
                        onMoveTelemetryWidget = onMoveTelemetryWidget
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherHeroCard(
    weather: WeatherApiResponse,
    iconMode: IconSetMode,
    rsoAlerts: List<RegionalAlert> = emptyList(),
    rsoNotices: List<RegionalAlert> = emptyList(),
    rsoComplete: Boolean = false,
    onOpenAlert: ((String, String) -> Unit)? = null
) {
    val palette = LocalMeteoTheme.current
    val cur = weather.current
    val header = remember(weather.location) { RunnerMath.formatLocationHeader(weather.location) }
    val condText = remember(cur) {
        RunnerMath.translateWeatherCondition(cur.condition.code, cur.isDay == 1, cur.condition.text)
    }
    val dew = cur.dewpointC ?: (cur.tempC - ((100 - cur.humidity) / 5.0))
    val dewAnalysis = remember(dew) { RunnerMath.getDewPointAnalysis(dew) }
    val todayDay = weather.forecastDays.firstOrNull()
    val dailySummary = remember(todayDay) { RunnerMath.generateWeatherSummaryText(todayDay) }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = header.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textMuted
                )
                Text(
                    text = header.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${cur.tempC.roundToInt()}°",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                        Text(
                            text = condText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent
                        )
                        Text(
                            text = "Odczuwalna ${cur.feelslikeC.roundToInt()}°C",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            WeatherIcon(
                code = cur.condition.code,
                isDay = cur.isDay == 1,
                text = condText,
                cdnUrl = cur.condition.icon,
                mode = iconMode,
                size = 80.dp
            )
        }

        Spacer(Modifier.height(14.dp))

        // Warning Status Bar (spójny z mapą RSO i widżetem na pulpicie — uwzględnia aktywne i nadchodzące alerty, w tym RCB)
        val alertStatus = remember(weather, rsoAlerts, rsoNotices, rsoComplete) {
            WidgetAlertHelper.resolve(weather, rsoAlerts, System.currentTimeMillis(), rsoComplete, rsoNotices)
        }
        val dotColor = WidgetAlertHelper.dotColorForLevel(alertStatus.level)
        val isRcbAlert = alertStatus.level == WidgetAlertHelper.LEVEL_RCB
        val badgeTone = when (alertStatus.level) {
            WidgetAlertHelper.LEVEL_RCB, 3 -> "bad"
            2, 1 -> "warn"
            4 -> "info"
            else -> "neutral"
        }

        MeteoSubcard(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (alertStatus.level != 0 && onOpenAlert != null) {
                        Modifier.clickable { onOpenAlert("", alertStatus.title) }
                    } else Modifier
                ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            borderColorOverride = if (isRcbAlert || alertStatus.level == 3) palette.statusDanger else null
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = if (alertStatus.level != 0) alertStatus.title else "Brak ostrzeżeń",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (alertStatus.level != 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (alertStatus.level != 0) palette.textPrimary else palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ToneBadge(
                    text = if (alertStatus.level != 0) alertStatus.badgeText else "Spokojnie",
                    tone = badgeTone
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // 2x2 Key Metrics Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Temperatura", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${fmtNum1(cur.tempC)}°C",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = if (todayDay != null) {
                        "Min ${todayDay.day.mintempC.roundToInt()}° / Max ${todayDay.day.maxtempC.roundToInt()}°"
                    } else "Odczuw. ${cur.feelslikeC.roundToInt()}°C",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Punkt rosy", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    ToneBadge(text = dewAnalysis.status, tone = dewAnalysis.tone)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${fmtNum1(dew)}°C",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = dewAnalysis.desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Wiatr i porywy", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${cur.windKph.roundToInt()} km/h",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Porywy do ${max(cur.windKph, cur.gustKph ?: cur.windKph).roundToInt()} km/h",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Ciśnienie i wilg.", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${cur.pressureMb.roundToInt()} hPa",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Wilgotność ${cur.humidity}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }

        if (dailySummary.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            MeteoSubcard(
                modifier = Modifier.fillMaxWidth(),
                bgColorOverride = palette.accentSoft
            ) {
                Text(
                    text = "Skrót pogody na dziś",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dailySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
            }
        }

        if (weather.sourceLabel.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Źródło danych: ${weather.sourceLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }
    }
}

@Composable
private fun WeatherHourlyCard(hours: List<WeatherHour>, iconMode: IconSetMode) {
    val palette = LocalMeteoTheme.current
    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Prognoza godzinowa",
            icon = Icons.Default.Schedule,
            subtitle = "Najbliższe godziny"
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hours) { h ->
                val hh = h.time.split(' ', 'T').getOrNull(1)?.take(5) ?: h.time
                val cond = RunnerMath.translateWeatherCondition(h.condition.code, h.isDay == 1, h.condition.text)
                MeteoSubcard(
                    modifier = Modifier.width(84.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = hh,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        WeatherIcon(
                            code = h.condition.code,
                            isDay = h.isDay == 1,
                            text = cond,
                            cdnUrl = h.condition.icon,
                            mode = iconMode,
                            size = 38.dp
                        )
                        Text(
                            text = "${h.tempC.roundToInt()}°",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if ((h.chanceOfRain ?: 0) > 10 || h.precipMm > 0.0) {
                                "💧 ${h.chanceOfRain ?: 0}%"
                            } else {
                                "💨 ${h.windKph.roundToInt()}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if ((h.chanceOfRain ?: 0) >= 50) Color(0xFF0EA5E9) else palette.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherDailyCard(
    days: List<WeatherForecastDay>,
    locationLocalTime: String,
    iconMode: IconSetMode
) {
    val palette = LocalMeteoTheme.current
    val dayNames = listOf("Niedz.", "Pon.", "Wt.", "Śr.", "Czw.", "Pt.", "Sob.")
    val todayDate = remember(locationLocalTime) {
        locationLocalTime.take(10).takeIf { it.length == 10 && it[4] == '-' } ?: RunnerMath.localDateStr()
    }
    val futureDays = remember(days, todayDate) {
        val afterToday = days.filter { it.date > todayDate }
        if (afterToday.isNotEmpty()) afterToday else days.drop(1)
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Prognoza długoterminowa (${futureDays.size} dni)",
            icon = Icons.Default.WbSunny,
            subtitle = "Od jutra · temperatury, opady i wiatr"
        )
        Spacer(Modifier.height(12.dp))

        if (futureDays.isEmpty()) {
            Text(
                text = "Brak danych prognozy długoterminowej na kolejne dni.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            return@MeteoCard
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            futureDays.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEachIndexed { colIdx, fd ->
                        val absIdx = rowIdx * 2 + colIdx
                        val dateObj = RunnerMath.parseRunDate(fd.date)
                        val title = when (absIdx) {
                            0 -> "Jutro"
                            1 -> "Pojutrze"
                            else -> if (dateObj != null) {
                                val cal = Calendar.getInstance().apply { time = dateObj }
                                dayNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
                            } else fd.date
                        }
                        val shortDate = if (fd.date.length >= 10) "${fd.date.substring(8, 10)}.${fd.date.substring(5, 7)}" else fd.date
                        val cond = RunnerMath.translateWeatherCondition(fd.day.condition.code, true, fd.day.condition.text)

                        MeteoSubcard(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (absIdx == 0) palette.accent else palette.textPrimary
                                    )
                                    Text(
                                        text = shortDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted
                                    )
                                }
                                WeatherIcon(
                                    code = fd.day.condition.code,
                                    isDay = true,
                                    text = cond,
                                    cdnUrl = fd.day.condition.icon,
                                    mode = iconMode,
                                    size = 36.dp
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = cond,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${fd.day.maxtempC.roundToInt()}° / ${fd.day.mintempC.roundToInt()}°",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = if (fd.day.totalprecipMm >= 0.2) "💧${fmtNum1(fd.day.totalprecipMm)}" else "💨${fd.day.maxwindKph.roundToInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherTelemetryGrid(
    weather: WeatherApiResponse,
    hours24: List<WeatherHour>,
    telemetryOrder: List<WeatherTelemetryWidgetId>,
    editLayoutMode: Boolean,
    onMoveTelemetryWidget: (Int, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        telemetryOrder.forEachIndexed { idx, wId ->
            ReorderableWidgetWrapper(
                title = wId.titlePl,
                editMode = editLayoutMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < telemetryOrder.lastIndex,
                onMoveUp = { onMoveTelemetryWidget(idx, -1) },
                onMoveDown = { onMoveTelemetryWidget(idx, 1) }
            ) {
                when (wId) {
                    WeatherTelemetryWidgetId.WIND_ROSE -> WindRoseCard(weather)
                    WeatherTelemetryWidgetId.PRESSURE -> PressureCard(weather)
                    WeatherTelemetryWidgetId.DAY_LENGTH -> DayLengthCard(weather)
                    WeatherTelemetryWidgetId.AIR_QUALITY -> AirQualityTelemetryCard(weather)
                    WeatherTelemetryWidgetId.MOON -> MoonPhaseCard(weather)
                    WeatherTelemetryWidgetId.UV -> UvIndexCard(weather)
                    WeatherTelemetryWidgetId.VISIBILITY -> VisibilityCard(weather)
                    WeatherTelemetryWidgetId.TEMP_CHART -> MeteoCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader(title = "Krzywa temperatury (24h)", icon = Icons.Default.Thermostat)
                        Spacer(Modifier.height(10.dp))
                        Temperature24hChart(hours24)
                    }
                    WeatherTelemetryWidgetId.PRECIP_CHART -> MeteoCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader(title = "Opady (24h)", icon = Icons.Default.WaterDrop)
                        Spacer(Modifier.height(10.dp))
                        Precipitation24hChart(hours24)
                    }
                }
            }
        }
    }
}

@Composable
private fun WindRoseCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val cur = weather.current
    val windInfo = remember(cur) { RunnerMath.getWindAnalysis(cur.windDegree, cur.windKph, cur.gustKph) }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Róża wiatrów",
            icon = Icons.Default.Air,
            trailing = {
                ToneBadge(
                    text = "${windInfo.cardinal} · ${windInfo.degree}°",
                    tone = if (cur.windKph >= 35) "warn" else "accent"
                )
            }
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(88.dp)) {
                    val r = size.minDimension / 2f - 4.dp.toPx()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(palette.surfaceMuted, radius = r, center = center)
                    drawCircle(palette.borderStrong, radius = r, center = center, style = Stroke(1.5.dp.toPx()))
                    drawCircle(palette.borderSubtle, radius = r * 0.5f, center = center, style = Stroke(1.dp.toPx()))

                    // Cardinal ticks
                    listOf(0f, 90f, 180f, 270f).forEach { deg ->
                        rotate(deg, pivot = center) {
                            drawLine(
                                color = if (deg == 0f) palette.statusDanger else palette.textMuted,
                                start = Offset(center.x, center.y - r),
                                end = Offset(center.x, center.y - r + 6.dp.toPx()),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }

                    // Wind direction arrow
                    rotate(windInfo.degree.toFloat(), pivot = center) {
                        val arrow = Path().apply {
                            moveTo(center.x, center.y - r * 0.72f)
                            lineTo(center.x - 6.dp.toPx(), center.y + r * 0.28f)
                            lineTo(center.x, center.y + r * 0.14f)
                            lineTo(center.x + 6.dp.toPx(), center.y + r * 0.28f)
                            close()
                        }
                        drawPath(arrow, color = palette.accent)
                    }
                    drawCircle(palette.surfaceSolid, radius = 4.dp.toPx(), center = center)
                }
                Text(
                    "N",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.statusDanger,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${windInfo.statusLabel} (${windInfo.directionNamePl})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Prędkość: ${cur.windKph.roundToInt()} km/h · Porywy: ${max(cur.windKph, cur.gustKph ?: cur.windKph).roundToInt()} km/h",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Text(
                    text = windInfo.advice,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun PressureCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val p = weather.current.pressureMb
    val bio = remember(p) { RunnerMath.getPressureBiometAnalysis(p) }
    val frac = ((p - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Ciśnienie atmosferyczne",
            icon = Icons.Default.Compress,
            trailing = { ToneBadge(text = bio.status, tone = bio.tone) }
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${p.roundToInt()} hPa",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = palette.textPrimary
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
        ) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFF0EA5E9))
                ),
                size = Size(size.width, 6.dp.toPx()),
                topLeft = Offset(0f, 3.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            val cx = frac * size.width
            drawCircle(palette.surfaceSolid, radius = 6.dp.toPx(), center = Offset(cx, 6.dp.toPx()))
            drawCircle(palette.accent, radius = 4.5.dp.toPx(), center = Offset(cx, 6.dp.toPx()))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("980 hPa (Niż)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text("1013 hPa", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text("1040 hPa (Wyż)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        }
    }
}

@Composable
private fun DayLengthCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val today = weather.forecastDays.firstOrNull()
    val resolvedSunTimes = remember(
        today?.astro?.sunrise,
        today?.astro?.sunset,
        weather.location.lat,
        weather.location.lon,
        today?.date,
        weather.location.tzId
    ) {
        val srParsed = RunnerMath.parseClockMinutes(today?.astro?.sunrise)
        val ssParsed = RunnerMath.parseClockMinutes(today?.astro?.sunset)
        if (srParsed != null && ssParsed != null) {
            RunnerMath.parseSunTime(today?.astro?.sunrise) to RunnerMath.parseSunTime(today?.astro?.sunset)
        } else if (weather.location.lat != null && weather.location.lon != null) {
            RunnerMath.computeSunTimes(
                lat = weather.location.lat,
                lon = weather.location.lon,
                dateStr = today?.date ?: RunnerMath.localDateStr(),
                tzId = weather.location.tzId.ifBlank { "Europe/Warsaw" }
            )
        } else {
            RunnerMath.parseSunTime(today?.astro?.sunrise) to RunnerMath.parseSunTime(today?.astro?.sunset)
        }
    }
    val sunrise = resolvedSunTimes.first
    val sunset = resolvedSunTimes.second
    val golden = remember(sunrise, sunset) { RunnerMath.getGoldenHourWindow(sunrise, sunset) }
    val horizon = remember(sunrise, sunset, weather.location.tzId) {
        RunnerMath.computeSolarHorizonInfo(sunrise, sunset, weather.location.tzId)
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Długość dnia · Widnokrąg",
            icon = Icons.Default.WbSunny,
            trailing = { ToneBadge(text = horizon.dayLengthLabel, tone = "accent") }
        )
        Spacer(Modifier.height(10.dp))

        val horizonShape = RoundedCornerShape(palette.subcardRadius)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                .clip(horizonShape)
                .border(1.dp, palette.borderSubtle, horizonShape)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val padX = 14.dp.toPx()
                val topPad = 14.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val horizonY = topPad + plotH * 0.58f
                val maxUp = (horizonY - topPad) * 0.90f
                val maxDown = (size.height - bottomPad - horizonY) * 0.84f

                fun xAt(frac: Float): Float = padX + frac.coerceIn(0f, 1f) * plotW
                fun yAt(frac: Float): Float {
                    val elev = horizon.solarElevationAt(frac)
                    return if (elev >= 0f) horizonY - elev * maxUp else horizonY - elev * maxDown
                }

                // Sky & night-earth atmospheric zones divided by the horizon
                val skyTop = if (palette.isDark) Color(0xFF0F243B).copy(alpha = 0.65f) else Color(0xFFE0F2FE).copy(alpha = 0.72f)
                val skyHorizon = if (palette.isDark) Color(0xFF78350F).copy(alpha = 0.16f) else Color(0xFFFEF3C7).copy(alpha = 0.48f)
                drawRect(
                    brush = Brush.verticalGradient(listOf(skyTop, skyHorizon), startY = 0f, endY = horizonY),
                    topLeft = Offset.Zero,
                    size = Size(size.width, horizonY)
                )

                val nightTop = if (palette.isDark) Color(0xFF090F1D).copy(alpha = 0.78f) else Color(0xFFE2E8F0).copy(alpha = 0.48f)
                val nightBottom = if (palette.isDark) Color(0xFF050811).copy(alpha = 0.90f) else Color(0xFFCBD5E1).copy(alpha = 0.56f)
                drawRect(
                    brush = Brush.verticalGradient(listOf(nightTop, nightBottom), startY = horizonY, endY = size.height),
                    topLeft = Offset(0f, horizonY),
                    size = Size(size.width, size.height - horizonY)
                )

                val sunriseX = xAt(horizon.sunriseFrac)
                val sunsetX = xAt(horizon.sunsetFrac)
                val noonX = xAt(horizon.noonFrac)
                val nowX = xAt(horizon.nowFrac)
                val nowY = yAt(horizon.nowFrac)

                // Daylight dome area fill under the sun arch
                if (horizon.hasValidTimes && sunsetX > sunriseX) {
                    val steps = 96
                    val domePath = Path().apply {
                        moveTo(sunriseX, horizonY)
                        for (i in 0..steps) {
                            val f = horizon.sunriseFrac + (horizon.sunsetFrac - horizon.sunriseFrac) * (i / steps.toFloat())
                            lineTo(xAt(f), yAt(f))
                        }
                        lineTo(sunsetX, horizonY)
                        close()
                    }
                    drawPath(
                        path = domePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFBBF24).copy(alpha = if (palette.isDark) 0.34f else 0.42f),
                                Color(0xFFF59E0B).copy(alpha = 0.08f)
                            ),
                            startY = yAt(horizon.noonFrac),
                            endY = horizonY
                        )
                    )

                    // Highlight elapsed daylight under the arch
                    if (horizon.isDaytime && horizon.nowFrac > horizon.sunriseFrac) {
                        val endFrac = min(horizon.nowFrac, horizon.sunsetFrac)
                        val elapsedSteps = 48
                        val elapsedPath = Path().apply {
                            moveTo(sunriseX, horizonY)
                            for (i in 0..elapsedSteps) {
                                val f = horizon.sunriseFrac + (endFrac - horizon.sunriseFrac) * (i / elapsedSteps.toFloat())
                                lineTo(xAt(f), yAt(f))
                            }
                            lineTo(xAt(endFrac), horizonY)
                            close()
                        }
                        drawPath(
                            path = elapsedPath,
                            color = Color(0xFFF59E0B).copy(alpha = if (palette.isDark) 0.18f else 0.22f)
                        )
                    }

                    // Solar noon plumb guide line
                    drawLine(
                        color = Color(0xFFF59E0B).copy(alpha = 0.35f),
                        start = Offset(noonX, yAt(horizon.noonFrac)),
                        end = Offset(noonX, horizonY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
                    )
                }

                // Widnokrąg (horizon line) + 6h ticks
                drawLine(
                    color = palette.borderStrong,
                    start = Offset(padX, horizonY),
                    end = Offset(size.width - padX, horizonY),
                    strokeWidth = 1.5.dp.toPx()
                )
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { tickFrac ->
                    val tx = xAt(tickFrac)
                    drawLine(
                        color = palette.textMuted.copy(alpha = 0.45f),
                        start = Offset(tx, horizonY - 3.dp.toPx()),
                        end = Offset(tx, horizonY + 3.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Glowing daylight span bar directly on the horizon line
                if (horizon.hasValidTimes && sunsetX > sunriseX) {
                    drawLine(
                        color = Color(0xFFF59E0B),
                        start = Offset(sunriseX, horizonY),
                        end = Offset(sunsetX, horizonY),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Below-horizon night curve segments (left & right of daylight arch)
                val nightStrokeColor = if (palette.isDark) Color(0xFF818CF8).copy(alpha = 0.55f) else Color(0xFF64748B).copy(alpha = 0.55f)
                val nightDash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                fun drawCurveSegment(fromFrac: Float, toFrac: Float, color: Color, widthPx: Float, effect: PathEffect? = null) {
                    if (toFrac <= fromFrac) return
                    val segSteps = 48
                    val p = Path()
                    for (i in 0..segSteps) {
                        val f = fromFrac + (toFrac - fromFrac) * (i / segSteps.toFloat())
                        val ptX = xAt(f)
                        val ptY = yAt(f)
                        if (i == 0) p.moveTo(ptX, ptY) else p.lineTo(ptX, ptY)
                    }
                    drawPath(
                        path = p,
                        color = color,
                        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect)
                    )
                }

                drawCurveSegment(0f, horizon.sunriseFrac, nightStrokeColor, 1.8.dp.toPx(), nightDash)
                drawCurveSegment(horizon.sunsetFrac, 1f, nightStrokeColor, 1.8.dp.toPx(), nightDash)
                drawCurveSegment(horizon.sunriseFrac, horizon.sunsetFrac, Color(0xFFF59E0B), 3.dp.toPx(), null)

                // Ikony na osi słońca: wschód i zachód na linii widnokręgu, południe słoneczne w szczycie łuku
                if (horizon.hasValidTimes) {
                    val discR = 10.dp.toPx()
                    val glyphR = 7.dp.toPx()
                    val glyphColor = Color(0xFFF59E0B)
                    fun sunMarker(kind: SunGlyphKind, cx: Float, cy: Float) {
                        drawCircle(color = palette.surfaceSolid.copy(alpha = 0.92f), radius = discR, center = Offset(cx, cy))
                        drawCircle(
                            color = glyphColor.copy(alpha = 0.55f),
                            radius = discR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawSunGlyph(kind, Offset(cx, cy), glyphR, glyphColor)
                    }
                    sunMarker(SunGlyphKind.SUNRISE, sunriseX, horizonY)
                    sunMarker(SunGlyphKind.SUNSET, sunsetX, horizonY)
                    sunMarker(SunGlyphKind.NOON, noonX, yAt(horizon.noonFrac))
                }

                // Current Sun / Night orb position along the 24h trajectory
                if (horizon.isDaytime) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFDE047).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(nowX, nowY),
                            radius = 16.dp.toPx()
                        ),
                        radius = 16.dp.toPx(),
                        center = Offset(nowX, nowY)
                    )
                    drawCircle(color = Color(0xFFF59E0B), radius = 6.2.dp.toPx(), center = Offset(nowX, nowY))
                    drawCircle(color = Color(0xFFFEF9C3), radius = 3.0.dp.toPx(), center = Offset(nowX, nowY))
                } else {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF818CF8).copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(nowX, nowY),
                            radius = 12.dp.toPx()
                        ),
                        radius = 12.dp.toPx(),
                        center = Offset(nowX, nowY)
                    )
                    drawCircle(
                        color = if (palette.isDark) Color(0xFFA5B4FC) else Color(0xFF475569),
                        radius = 4.5.dp.toPx(),
                        center = Offset(nowX, nowY)
                    )
                    drawCircle(color = palette.surfaceSolid, radius = 1.8.dp.toPx(), center = Offset(nowX, nowY))
                }
            }

            // Status countdown chip in upper sky corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceSolid.copy(alpha = 0.86f))
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = horizon.remainingOrUntilLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
            }

            // Day vs Night duration callout anchored directly below the horizon span
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceSolid.copy(alpha = 0.90f))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Dzień ${horizon.dayLengthLabel} · Noc ${horizon.nightLengthLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
            }

            // 24h widnokrąg timeline ticks at bottom
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = palette.textMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                SunLabel("Wschód", SunGlyphKind.SUNRISE, palette.textMuted)
                Text(sunrise, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SunLabel("Południe słoneczne", SunGlyphKind.NOON, palette.textMuted)
                Text(horizon.solarNoonLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            }
            Column(horizontalAlignment = Alignment.End) {
                SunLabel("Zachód", SunGlyphKind.SUNSET, palette.textMuted)
                Text(sunset, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Świt: ${golden.dawnWindow} · Zmierzch: ${golden.duskWindow}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
    }
}

private enum class SunGlyphKind { SUNRISE, SUNSET, NOON }

/** Rysuje małą ikonę słońca: wschód (strzałka w górę), zachód (strzałka w dół) lub górowanie (pełne słońce z promieniami). */
private fun DrawScope.drawSunGlyph(kind: SunGlyphKind, center: Offset, radius: Float, color: Color) {
    val strokeW = (radius * 0.2f).coerceAtLeast(1f)
    fun ray(cx: Float, cy: Float, angleDeg: Float, from: Float, to: Float) {
        val a = angleDeg * PI.toFloat() / 180f
        drawLine(
            color = color,
            start = Offset(cx + cos(a) * from, cy + sin(a) * from),
            end = Offset(cx + cos(a) * to, cy + sin(a) * to),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
    when (kind) {
        SunGlyphKind.NOON -> {
            drawCircle(color = color, radius = radius * 0.42f, center = center)
            for (i in 0 until 8) ray(center.x, center.y, i * 45f, radius * 0.66f, radius * 0.98f)
        }
        SunGlyphKind.SUNRISE, SunGlyphKind.SUNSET -> {
            val sunR = radius * 0.42f
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - sunR, center.y - sunR),
                size = Size(sunR * 2f, sunR * 2f)
            )
            listOf(-150f, -90f, -30f).forEach { ray(center.x, center.y, it, radius * 0.64f, radius * 0.95f) }
            drawLine(
                color = color,
                start = Offset(center.x - radius, center.y),
                end = Offset(center.x + radius, center.y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            val shaftTop = center.y + radius * 0.34f
            val shaftBottom = center.y + radius * 0.95f
            drawLine(color, Offset(center.x, shaftTop), Offset(center.x, shaftBottom), strokeW, StrokeCap.Round)
            val wing = radius * 0.28f
            if (kind == SunGlyphKind.SUNRISE) {
                drawLine(color, Offset(center.x, shaftTop), Offset(center.x - wing, shaftTop + wing), strokeW, StrokeCap.Round)
                drawLine(color, Offset(center.x, shaftTop), Offset(center.x + wing, shaftTop + wing), strokeW, StrokeCap.Round)
            } else {
                drawLine(color, Offset(center.x, shaftBottom), Offset(center.x - wing, shaftBottom - wing), strokeW, StrokeCap.Round)
                drawLine(color, Offset(center.x, shaftBottom), Offset(center.x + wing, shaftBottom - wing), strokeW, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SunLabel(text: String, kind: SunGlyphKind, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(15.dp)) {
            drawSunGlyph(kind, Offset(size.width / 2f, size.height / 2f), size.minDimension / 2f * 0.92f, Color(0xFFF59E0B))
        }
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = textColor)
    }
}

@Composable
private fun AirQualityTelemetryCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val aq = weather.current.airQuality
    val aqi = aq?.usEpaIndex ?: 1
    val assessment = remember(aq) { RunnerMath.getAirQualityAssessment(aqi, aq?.pm25, aq?.pm10) }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Jakość powietrza (model)",
            icon = Icons.Default.Cloud,
            trailing = { ToneBadge(text = "${assessment.label} (EPA $aqi)", tone = assessment.tone) }
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("PM2.5", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(
                    text = aq?.pm25?.let { "${fmtNum1(it)} µg/m³" } ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(assessment.pm25Note, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("PM10", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(
                    text = aq?.pm10?.let { "${fmtNum1(it)} µg/m³" } ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(assessment.pm10Note, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = assessment.guidance,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
    }
}

@Composable
private fun MoonPhaseCanvasIcon(
    phaseFraction: Double,
    illuminationPct: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val isDark = palette.isDark

    Canvas(modifier = modifier.size(54.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.42f
        val p = ((phaseFraction % 1.0) + 1.0) % 1.0

        // Subtle atmospheric glow behind illuminated moon
        if (illuminationPct >= 8) {
            val glowAlpha = (0.14f + (illuminationPct / 100f) * 0.22f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFDE68A).copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = r * 1.48f
                ),
                radius = r * 1.48f,
                center = Offset(cx, cy)
            )
        }

        val discRect = Rect(cx - r, cy - r, cx + r, cy + r)
        val discPath = Path().apply { addOval(discRect) }

        // Dark / earthshine unlit side
        val shadowFill = if (isDark) Color(0xFF1E293B) else Color(0xFF334155)
        val rimStroke = if (isDark) Color(0xFF475569) else Color(0xFF64748B)
        drawPath(path = discPath, color = shadowFill)

        // Illuminated lunar shape clipped cleanly to disc
        val litBrush = Brush.linearGradient(
            colors = listOf(Color(0xFFFEF9C3), Color(0xFFFDE68A), Color(0xFFF59E0B)),
            start = Offset(cx - r, cy - r),
            end = Offset(cx + r, cy + r)
        )

        clipPath(discPath) {
            when {
                illuminationPct >= 98 || (p > 0.47 && p < 0.53) -> {
                    drawCircle(brush = litBrush, radius = r, center = Offset(cx, cy))
                }
                illuminationPct > 2 -> {
                    val rx = (r * abs(cos(2.0 * PI * p)).toFloat()).coerceAtLeast(0.5f)
                    val termRect = Rect(cx - rx, cy - r, cx + rx, cy + r)
                    val litPath = Path()
                    if (p < 0.5) {
                        // Waxing: right side illuminated
                        litPath.arcTo(discRect, startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = true)
                        if (rx <= 1.2f || abs(p - 0.25) < 0.015) {
                            litPath.lineTo(cx, cy - r)
                        } else {
                            val sweep = if (p < 0.25) -180f else 180f
                            litPath.arcTo(termRect, startAngleDegrees = 90f, sweepAngleDegrees = sweep, forceMoveTo = false)
                        }
                    } else {
                        // Waning: left side illuminated
                        litPath.arcTo(discRect, startAngleDegrees = 90f, sweepAngleDegrees = 180f, forceMoveTo = true)
                        if (rx <= 1.2f || abs(p - 0.75) < 0.015) {
                            litPath.lineTo(cx, cy + r)
                        } else {
                            val sweep = if (p < 0.75) 180f else -180f
                            litPath.arcTo(termRect, startAngleDegrees = -90f, sweepAngleDegrees = sweep, forceMoveTo = false)
                        }
                    }
                    litPath.close()
                    drawPath(path = litPath, brush = litBrush)
                }
            }

            // Subtle lunar craters across disc
            val craterColor = Color(0xFF94A3B8).copy(alpha = 0.22f)
            drawCircle(color = craterColor, radius = r * 0.16f, center = Offset(cx - r * 0.24f, cy - r * 0.28f))
            drawCircle(color = craterColor, radius = r * 0.11f, center = Offset(cx + r * 0.28f, cy + r * 0.18f))
            drawCircle(color = craterColor, radius = r * 0.09f, center = Offset(cx + r * 0.14f, cy - r * 0.34f))
            drawCircle(color = craterColor, radius = r * 0.13f, center = Offset(cx - r * 0.32f, cy + r * 0.22f))
        }

        drawCircle(
            color = if (illuminationPct >= 15) Color(0xFFFDE68A).copy(alpha = 0.45f) else rimStroke,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}

@Composable
private fun MoonPhaseCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val today = weather.forecastDays.firstOrNull()
    val moonInfo = remember(today?.date, weather.location.tzId, today?.astro?.moonPhase) {
        RunnerMath.getMoonVisualInfo(
            dateStr = today?.date,
            tzId = weather.location.tzId,
            phaseNameRaw = today?.astro?.moonPhase
        )
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(title = "Faza księżyca", icon = Icons.Default.NightsStay)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MoonPhaseCanvasIcon(
                phaseFraction = moonInfo.phaseFraction,
                illuminationPct = moonInfo.illuminationPct
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = moonInfo.labelPl,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Oświetlenie ${moonInfo.illuminationPct}% · ${moonInfo.cycleDay}. dzień cyklu",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun UvIndexCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val uv = weather.current.uv
    val (label, tone, advice) = when {
        uv < 3 -> Triple("Niski", "good", "Ochrona UV nie jest wymagana podczas biegu.")
        uv < 6 -> Triple("Umiarkowany", "warn", "Okulary z filtrem UV i czapka z daszkiem w pełnym słońcu.")
        uv < 8 -> Triple("Wysoki", "orange", "Zastosuj krem SPF 30+, okulary i biegaj w cieniu w południe.")
        else -> Triple("Bardzo wysoki", "bad", "Unikaj pełnego słońca między 11:00 a 15:00 — obowiązkowy krem SPF 50+.")
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Indeks UV",
            icon = Icons.Default.WbSunny,
            trailing = { ToneBadge(text = "$label · ${uv.roundToInt()}", tone = tone) }
        )
        Spacer(Modifier.height(8.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFF97316), Color(0xFFEF4444))
                ),
                size = Size(size.width, 6.dp.toPx()),
                topLeft = Offset(0f, 2.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            val cx = ((uv / 11.0).toFloat().coerceIn(0f, 1f)) * size.width
            drawCircle(palette.surfaceSolid, radius = 5.dp.toPx(), center = Offset(cx, 5.dp.toPx()))
            drawCircle(palette.textPrimary, radius = 3.5.dp.toPx(), center = Offset(cx, 5.dp.toPx()))
        }
        Spacer(Modifier.height(8.dp))
        Text(text = advice, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

@Composable
private fun VisibilityCard(weather: WeatherApiResponse) {
    val palette = LocalMeteoTheme.current
    val cur = weather.current
    val vis = remember(cur) { RunnerMath.getVisibilityAnalysis(cur.visKm, cur.cloud, cur.isDay == 1, cur.precipMm) }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Widoczność i zachmurzenie",
            icon = Icons.Default.Visibility,
            trailing = { ToneBadge(text = vis.headlampLabel, tone = vis.tone) }
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Widoczność", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(vis.visLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Zachmurzenie", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(vis.cloudLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(text = vis.desc, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}
