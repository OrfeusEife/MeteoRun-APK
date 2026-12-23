package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.LayoutOrder
import com.example.domain.PlanGeneratorInput
import com.example.domain.RunnerMath
import com.example.domain.TrainingLoad
import com.example.model.RunType
import com.example.model.RunnerProfile
import com.example.model.RunnerRace
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.SportWidgetId
import com.example.model.StickyColor
import com.example.model.WeatherConstants
import com.example.ui.MeteoUiState
import com.example.ui.SettingsTabId
import com.example.ui.components.MeteoCard
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ReorderableWidgetWrapper
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private fun fmtKm(v: Double): String = String.format(Locale.US, "%.1f", v).replace('.', ',')

@Composable
fun RunnerHub(
    state: MeteoUiState,
    onMoveSportWidget: (Int, Int) -> Unit,
    onOpenAddRun: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBaseKm: () -> Unit,
    onOpenAddShoe: () -> Unit,
    onOpenEditShoe: (RunnerShoe) -> Unit,
    onToggleShoeRetire: (String) -> Unit,
    onDeleteShoe: (String) -> Unit,
    onOpenAddRace: () -> Unit,
    onOpenEditRace: (RunnerRace) -> Unit,
    onToggleRacePaid: (String) -> Unit,
    onDeleteRace: (String) -> Unit,
    onUpdateStickyText: (String) -> Unit,
    onChangeStickyColor: (StickyColor) -> Unit,
    onAppendStickyTag: (String) -> Unit,
    onClearSticky: () -> Unit,
    onSaveProfile: (RunnerProfile) -> Unit,
    onSelectRunTelemetry: (RunnerRun?) -> Unit,
    onCreatePlan: (PlanGeneratorInput) -> String,
    onTogglePlanWorkout: (String, Int, String) -> Unit,
    onMovePlanWorkout: (String, Int, String, String) -> Unit,
    onShiftPlanStart: (String, String) -> Unit,
    onDeletePlan: (String) -> Unit,
    onOpenSettingsTab: (SettingsTabId) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val weather = state.weatherState.weather
    val prefs = state.prefs
    val profile = prefs.profile
    val runs = state.runs

    val sportOrder = remember(prefs.orderConfig.sportWidgets) {
        val parsed = prefs.orderConfig.sportWidgets.mapNotNull { SportWidgetId.fromWire(it) }.distinct()
        parsed + LayoutOrder.DEFAULT_SPORT_WIDGET_ORDER.filter { it !in parsed }
    }

    val bestEffort = remember(runs, prefs.records, profile, state.runalyzeMetrics.vo2maxLow) {
        RunnerMath.getBestEquivalentEffort(runs, prefs.records, profile, state.runalyzeMetrics.vo2maxLow)
    }
    val zones = remember(profile, bestEffort) {
        RunnerMath.calculateTrainingZones(profile, bestEffort)
    }

    val cur = weather?.current
    val todayDay = weather?.forecastDays?.firstOrNull()
    val aqi = cur?.airQuality?.usEpaIndex ?: 1
    val condText = cur?.let { RunnerMath.translateWeatherCondition(it.condition.code, it.isDay == 1, it.condition.text) } ?: ""
    val dew = cur?.let { it.dewpointC ?: (it.tempC - ((100 - it.humidity) / 5.0)) } ?: 10.0

    val runningScore = remember(cur, todayDay) {
        if (cur == null) null
        else RunnerMath.calculateRunningScore(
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
    }

    val bestWindow = remember(weather) {
        if (weather == null) null
        else RunnerMath.findBestRunningWindow(
            hours = weather.forecastDays.flatMap { it.hour },
            days = weather.forecastDays,
            aqi = aqi,
            fallbackChance = todayDay?.day?.dailyChanceOfRain ?: 0,
            fallbackTotalMm = todayDay?.day?.totalprecipMm ?: 0.0
        )
    }

    val goldenWindow = remember(todayDay) {
        val sr = RunnerMath.parseSunTime(todayDay?.astro?.sunrise)
        val ss = RunnerMath.parseSunTime(todayDay?.astro?.sunset)
        RunnerMath.getGoldenHourWindow(sr, ss)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Runner Hub Hero Summary Banner
        MeteoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (profile.name.isNotBlank()) "Centrum Biegacza · ${profile.name}" else "Centrum Biegacza",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = bestWindow?.text ?: "Sprawdzaj wpływ pogody, formę CTL/ATL i dziennik treningów.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
                if (runningScore != null) {
                    val tone = when {
                        runningScore >= 8.0 -> "good"
                        runningScore >= 6.0 -> "ok"
                        runningScore >= 4.0 -> "warn"
                        else -> "bad"
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        ToneBadge(text = "${fmtKm(runningScore)}/10", tone = tone)
                        if (bestWindow != null && bestWindow.badge.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(bestWindow.badge, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = palette.accent)
                        }
                    }
                }
            }
            if (todayDay != null) {
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToneBadge(text = "Świt ${goldenWindow.dawnWindow}", tone = "neutral")
                    ToneBadge(text = "Zmierzch ${goldenWindow.duskWindow}", tone = "neutral")
                }
            }
        }

        // 11 Reorderable Sport Widgets
        sportOrder.forEachIndexed { idx, widgetId ->
            ReorderableWidgetWrapper(
                title = widgetId.titlePl,
                editMode = state.overlay.editLayoutMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < sportOrder.lastIndex,
                onMoveUp = { onMoveSportWidget(idx, -1) },
                onMoveDown = { onMoveSportWidget(idx, 1) }
            ) {
                when (widgetId) {
                    SportWidgetId.PACE -> PaceCorrectionCard(weather, profile, dew, condText)
                    SportWidgetId.HYDRATION -> HydrationCard(weather, profile, dew)
                    SportWidgetId.GEAR -> GearRecommendationCard(weather)
                    SportWidgetId.MILEAGE -> MileageSummaryCard(
                        runs = runs,
                        baseYearlyKm = prefs.baseYearlyKm,
                        onOpenAddRun = onOpenAddRun,
                        onOpenImport = onOpenImport,
                        onOpenHistory = onOpenHistory,
                        onOpenBaseKm = onOpenBaseKm
                    )
                    SportWidgetId.TRAINING_PLANS -> TrainingPlansSection(
                        plans = state.trainingPlans,
                        runalyze = state.runalyzeMetrics,
                        onCreatePlan = onCreatePlan,
                        onToggleWorkout = onTogglePlanWorkout,
                        onMoveWorkout = onMovePlanWorkout,
                        onShiftPlanStart = onShiftPlanStart,
                        onDeletePlan = onDeletePlan,
                        onSendWeekToSticky = onAppendStickyTag
                    )
                    SportWidgetId.ANALYSIS -> TrainingAnalysisCard(
                        state = state,
                        zones = zones,
                        onSaveProfile = onSaveProfile,
                        onSelectRunTelemetry = onSelectRunTelemetry,
                        onOpenImport = onOpenImport
                    )
                    SportWidgetId.BESTS -> SeasonBestsCard(runs)
                    SportWidgetId.RACES_NOTES -> RacesAndStickyCard(
                        races = state.races,
                        stickyText = prefs.stickyText,
                        stickyColor = prefs.stickyColor,
                        stickyStatus = state.overlay.stickyStatus,
                        onOpenAddRace = onOpenAddRace,
                        onOpenEditRace = onOpenEditRace,
                        onToggleRacePaid = onToggleRacePaid,
                        onDeleteRace = onDeleteRace,
                        onUpdateStickyText = onUpdateStickyText,
                        onChangeStickyColor = onChangeStickyColor,
                        onAppendStickyTag = onAppendStickyTag,
                        onClearSticky = onClearSticky
                    )
                    SportWidgetId.SHOES -> ShoesRotationCard(
                        shoes = state.shoes,
                        runs = runs,
                        onOpenAddShoe = onOpenAddShoe,
                        onOpenEditShoe = onOpenEditShoe,
                        onToggleRetire = onToggleShoeRetire,
                        onDeleteShoe = onDeleteShoe
                    )
                    SportWidgetId.PREDICTOR -> RacePredictorCard(
                        bestEffort = bestEffort,
                        records = prefs.records
                    )
                    SportWidgetId.HR_ZONES -> HrZonesCard(
                        zones = zones,
                        profile = profile,
                        onEditInSettings = { onOpenSettingsTab(SettingsTabId.PROFILE) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaceCorrectionCard(
    weather: com.example.model.WeatherApiResponse?,
    profile: RunnerProfile,
    dew: Double,
    condText: String
) {
    val palette = LocalMeteoTheme.current
    val cur = weather?.current
    val todayDay = weather?.forecastDays?.firstOrNull()
    val baseEasySec = RunnerMath.timeStringToSeconds(profile.easyPace.ifBlank { "05:30" }).takeIf { it > 0 } ?: 330

    val paceAdj = if (cur != null) {
        RunnerMath.calculatePaceAdjustment(
            t = cur.tempC, w = cur.windKph, dp = dew, mm = cur.precipMm,
            code = cur.condition.code, text = condText,
            dC = todayDay?.day?.dailyChanceOfRain ?: 0, dM = todayDay?.day?.totalprecipMm ?: 0.0
        )
    } else 0

    val adjustedSec = baseEasySec + paceAdj
    val tip = if (cur != null) {
        RunnerMath.generateDetailedRunnerTip(condText, cur.tempC, cur.windKph, cur.precipMm, dew, cur.condition.code, isDay = cur.isDay == 1)
    } else null

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Korekta tempa i wskazówka",
            icon = Icons.Default.Speed,
            trailing = {
                ToneBadge(
                    text = if (paceAdj > 0) "+${paceAdj} s/km" else "Bez korekty",
                    tone = when {
                        paceAdj >= 20 -> "bad"
                        paceAdj >= 8 -> "warn"
                        else -> "good"
                    }
                )
            }
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Bazowe Easy", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${RunnerMath.secondsToTimeString(baseEasySec)}/km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f), bgColorOverride = palette.accentSoft) {
                Text("Skorygowane dziś", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                Text("${RunnerMath.secondsToTimeString(adjustedSec)}/km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
            }
        }
        if (tip != null) {
            Spacer(Modifier.height(10.dp))
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Text(tip.headline, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(tip.body, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text("Po biegu: ${tip.recovery}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
        }
    }
}

@Composable
private fun HydrationCard(
    weather: com.example.model.WeatherApiResponse?,
    profile: RunnerProfile,
    dew: Double
) {
    val palette = LocalMeteoTheme.current
    var durationMin by remember { mutableIntStateOf(60) }
    var intensity by remember { mutableStateOf("easy") }

    val cur = weather?.current
    val plan = remember(cur, dew, profile.weight, durationMin, intensity) {
        RunnerMath.calculateHydrationPlan(
            tempC = cur?.tempC ?: 14.0,
            dewPointC = dew,
            windKph = cur?.windKph ?: 10.0,
            weightKg = profile.weight,
            durationMin = durationMin,
            intensity = intensity,
            humidityPct = cur?.humidity,
            uv = cur?.uv ?: 2.0,
            isDay = (cur?.isDay ?: 1) == 1
        )
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Kalkulator nawodnienia",
            icon = Icons.Default.LocalDrink,
            trailing = { ToneBadge(text = "${plan.totalMl} ml", tone = "ok") }
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(30, 45, 60, 90, 120).forEach { m ->
                val active = durationMin == m
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { durationMin = m },
                    color = if (active) palette.accent else palette.surfaceMuted,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        "${m}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) palette.accentContrast else palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            listOf("easy" to "Easy", "tempo" to "Tempo").forEach { (id, lbl) ->
                val active = intensity == id
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { intensity = id },
                    color = if (active) palette.accentSoft else palette.surfaceMuted,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                ) {
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) palette.accent else palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Tempo picia", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${plan.hourlyMl} ml/h", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Łącznie płyny", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${plan.totalMl} ml", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.accent)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Sód (elektrolity)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${plan.sodiumMg} mg", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(plan.carryAdvice, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
        Text(plan.weatherImpactNote, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
private fun GearRecommendationCard(weather: com.example.model.WeatherApiResponse?) {
    val palette = LocalMeteoTheme.current
    val cur = weather?.current
    val gear = remember(cur) {
        if (cur == null) null
        else RunnerMath.getRunningGear(cur.feelslikeC, cur.precipMm, cur.windKph, cur.isDay == 1)
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Ubiór na trening",
            icon = Icons.Default.Checkroom,
            subtitle = cur?.let { "Pod odczuwalną ${it.feelslikeC.roundToInt()}°C" } ?: "Oczekiwanie na pogodę"
        )
        Spacer(Modifier.height(10.dp))
        if (gear == null) {
            Text("Pobierz prognozę pogody, aby dobrać warstwę odzieży.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GearLine("Góra", gear.top)
                GearLine("Dół", gear.bot)
                GearLine("Dodatki", gear.acc)
            }
        }
    }
}

@Composable
private fun GearLine(label: String, value: String) {
    val palette = LocalMeteoTheme.current
    MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.width(64.dp))
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MileageSummaryCard(
    runs: List<RunnerRun>,
    baseYearlyKm: Map<Int, Double>,
    onOpenAddRun: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBaseKm: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    val stats = remember(runs, baseYearlyKm) {
        val nowCal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
        }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val curWeek = nowCal.get(Calendar.WEEK_OF_YEAR)

        var weekKm = 0.0
        var monthKm = 0.0
        var yearRunsKm = 0.0

        runs.forEach { r ->
            val d = RunnerMath.parseRunDate(r.date) ?: return@forEach
            val c = Calendar.getInstance().apply {
                time = d
                firstDayOfWeek = Calendar.MONDAY
            }
            if (c.get(Calendar.YEAR) == curYear) {
                yearRunsKm += r.km
                if (c.get(Calendar.MONTH) == curMonth) monthKm += r.km
                if (c.get(Calendar.WEEK_OF_YEAR) == curWeek) weekKm += r.km
            }
        }
        val baseKm = baseYearlyKm[curYear] ?: 0.0
        Triple(weekKm, monthKm, yearRunsKm + baseKm)
    }
    val curYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val lastRun = remember(runs) { runs.sortedByDescending { it.date }.firstOrNull() }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Kilometraż i dziennik",
            icon = Icons.Default.DirectionsRun,
            subtitle = "${runs.size} zapisanych treningów"
        )
        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Tydzień", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${fmtKm(stats.first)} km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Miesiąc", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${fmtKm(stats.second)} km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Rok $curYear", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${fmtKm(stats.third)} km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.accent)
            }
        }

        Spacer(Modifier.height(12.dp))
        MileageSparklineChart(runs)
        Spacer(Modifier.height(12.dp))
        RunTypeDonutChart(runs)

        if (lastRun != null) {
            Spacer(Modifier.height(10.dp))
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ostatni bieg: ${lastRun.title?.takeIf { it.isNotBlank() } ?: WeatherConstants.RUN_TYPE_META[lastRun.runType]?.label}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text("${lastRun.date} · ${fmtKm(lastRun.km)} km · ${lastRun.timeStr} (${RunnerMath.formatPace(lastRun.paceSec, 1.0)})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    lastRun.avgHr?.let { ToneBadge(text = "$it bpm", tone = "neutral") }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onOpenAddRun,
                modifier = Modifier.weight(1f).testTag("add_run_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dodaj bieg", maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenImport,
                modifier = Modifier.weight(1f).testTag("import_activity_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Importuj", maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f).testTag("history_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.History, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Historia (${runs.size})")
            }
            OutlinedButton(
                onClick = onOpenBaseKm,
                modifier = Modifier.weight(1f).testTag("base_km_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text("Baza km ($curYear)")
            }
        }
    }
}

@Composable
private fun TrainingAnalysisCard(
    state: MeteoUiState,
    zones: List<com.example.domain.TrainingZoneItem>,
    onSaveProfile: (RunnerProfile) -> Unit,
    onSelectRunTelemetry: (RunnerRun?) -> Unit,
    onOpenImport: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    val m = state.runalyzeMetrics
    val weekly = state.weeklyTrainingModel
    val summary = remember(m, weekly) { TrainingLoad.buildTrainingLoadSummary(m, weekly) }
    var showGlossary by remember { mutableStateOf(false) }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Analiza obciążenia i telemetria",
            icon = Icons.Default.Analytics,
            trailing = {
                TextButton(onClick = { showGlossary = !showGlossary }) {
                    Text(if (showGlossary) "Ukryj opis" else "Jak czytać?")
                }
            }
        )
        Spacer(Modifier.height(10.dp))

        // Summary Card
        MeteoSubcard(
            modifier = Modifier.fillMaxWidth(),
            bgColorOverride = palette.accentSoft
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(summary.headline, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary, modifier = Modifier.weight(1f))
                ToneBadge(text = if (m.hasEnoughHistory) "TSB ${if (m.tsb > 0) "+${m.tsb}" else m.tsb}" else "Rozruch", tone = summary.tone)
            }
            Spacer(Modifier.height(4.dp))
            Text(summary.metricsOverview, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Spacer(Modifier.height(4.dp))
            Text("Wskazówka: ${summary.advice}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
        }

        Spacer(Modifier.height(10.dp))

        // KPI Grid: VO2max, Marathon Shape, CTL, ATL, A:C, Monotony/Strain
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Efekt. VO2max", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(
                    text = m.effectiveVo2max?.let { fmtKm(it) } ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.accent
                )
                Text(if (m.vo2maxFromHr) "Z pomiaru HR" else "Szac. z tempa", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Forma marat.", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${m.marathonShapePct}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
                Text("Kilometraż + longi", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Wskaźnik A:C", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(
                    text = if (m.ctl > 0) String.format(Locale.US, "%.2f", m.acRatio).replace('.', ',') else "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = when (m.acStatus) {
                        "high" -> palette.statusDanger
                        "optimal" -> palette.statusGood
                        "under" -> palette.statusInfo
                        else -> palette.textMuted
                    }
                )
                Text(
                    text = when (m.acStatus) {
                        "high" -> "Przeciążenie"
                        "optimal" -> "Optymalny"
                        "under" -> "Regeneracja"
                        else -> "Budowa bazy"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Forma CTL (42d)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${m.ctl} (${m.ctlPct}%)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF3B82F6))
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Zmęczenie ATL (7d)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${m.atl} (${m.atlPct}%)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFF97316))
            }
            MeteoSubcard(modifier = Modifier.weight(1f)) {
                Text("Monotonia / Strain", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${m.monotonyPct}% · ${m.trainingStrain}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
        }

        if (showGlossary) {
            Spacer(Modifier.height(8.dp))
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "• CTL (Chronic Training Load): długoterminowa kondycja budowana przez 42 dni.\n" +
                        "• ATL (Acute Training Load): krótkoterminowe zmęczenie z ostatnich 7 dni.\n" +
                        "• TSB = CTL − ATL: bilans świeżości (+5 i więcej = gotowość startowa).\n" +
                        "• A:C (ATL/CTL): bezpieczna strefa budowania formy to 0,80–1,30.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        TrainingLoadChart(state.runalyzeTrend)

        // Weekly 7-day 80/20 Polarized / Pyramidal Training Model
        Spacer(Modifier.height(12.dp))
        MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Model tygodnia (7 dni)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                ToneBadge(text = weekly.label, tone = "accent")
            }
            Spacer(Modifier.height(6.dp))
            if (weekly.totalMin > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp))
                ) {
                    if (weekly.lowPct > 0) Box(Modifier.weight(weekly.lowPct.toFloat()).height(10.dp).background(Color(0xFF10B981)))
                    if (weekly.modPct > 0) Box(Modifier.weight(weekly.modPct.toFloat()).height(10.dp).background(Color(0xFFF59E0B)))
                    if (weekly.highPct > 0) Box(Modifier.weight(weekly.highPct.toFloat()).height(10.dp).background(Color(0xFFEF4444)))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Z1–Z2: ${weekly.lowPct}% (${weekly.lowMin}m) · Z3–Z4: ${weekly.modPct}% (${weekly.modMin}m) · Z5: ${weekly.highPct}% (${weekly.highMin}m)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(weekly.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }

        Spacer(Modifier.height(14.dp))
        WorkoutTelemetryInspector(
            runs = state.runs,
            profile = state.prefs.profile,
            zones = zones,
            selectedRun = state.overlay.selectedRunForTelemetry,
            onSelectRun = onSelectRunTelemetry,
            onSaveProfile = onSaveProfile,
            onOpenImport = onOpenImport
        )
    }
}

@Composable
private fun SeasonBestsCard(runs: List<RunnerRun>) {
    val palette = LocalMeteoTheme.current
    val curYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val yearRuns = remember(runs, curYear) {
        runs.filter { r ->
            val d = RunnerMath.parseRunDate(r.date) ?: return@filter false
            val c = Calendar.getInstance().apply { time = d }
            c.get(Calendar.YEAR) == curYear && r.km > 0 && r.sec > 0
        }
    }

    val best5k = remember(yearRuns) { yearRuns.filter { it.km >= 4.9 }.minByOrNull { it.paceSec } }
    val best10k = remember(yearRuns) { yearRuns.filter { it.km >= 9.9 }.minByOrNull { it.paceSec } }
    val best21k = remember(yearRuns) { yearRuns.filter { it.km >= 21.0 }.minByOrNull { it.paceSec } }
    val longest = remember(yearRuns) { yearRuns.maxByOrNull { it.km } }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Rekordy sezonu $curYear",
            icon = Icons.Default.EmojiEvents,
            subtitle = "Najlepsze tempa i dystanse z dziennika"
        )
        Spacer(Modifier.height(10.dp))
        if (yearRuns.isEmpty()) {
            Text("Dodaj pierwszy bieg w roku $curYear, aby odblokować statystyki sezonu.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BestMetricTile("≥ 5 km", best5k?.let { RunnerMath.formatPace(it.paceSec, 1.0) } ?: "—", best5k?.date, Modifier.weight(1f))
                BestMetricTile("≥ 10 km", best10k?.let { RunnerMath.formatPace(it.paceSec, 1.0) } ?: "—", best10k?.date, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BestMetricTile("≥ 21,1 km", best21k?.let { RunnerMath.formatPace(it.paceSec, 1.0) } ?: "—", best21k?.date, Modifier.weight(1f))
                BestMetricTile("Najdłuższy", longest?.let { "${fmtKm(it.km)} km" } ?: "—", longest?.date, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BestMetricTile(title: String, value: String, sub: String?, modifier: Modifier = Modifier) {
    val palette = LocalMeteoTheme.current
    MeteoSubcard(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
        Text(sub ?: "brak startu", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
private fun RacesAndStickyCard(
    races: List<RunnerRace>,
    stickyText: String,
    stickyColor: StickyColor,
    stickyStatus: String,
    onOpenAddRace: () -> Unit,
    onOpenEditRace: (RunnerRace) -> Unit,
    onToggleRacePaid: (String) -> Unit,
    onDeleteRace: (String) -> Unit,
    onUpdateStickyText: (String) -> Unit,
    onChangeStickyColor: (StickyColor) -> Unit,
    onAppendStickyTag: (String) -> Unit,
    onClearSticky: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    val sortedRaces = remember(races) { races.sortedBy { it.date } }

    val noteBg = when (stickyColor) {
        StickyColor.YELLOW -> if (palette.isDark) Color(0xFF332D14) else Color(0xFFFEF9C3)
        StickyColor.MINT -> if (palette.isDark) Color(0xFF102E24) else Color(0xFFD1FAE5)
        StickyColor.BLUE -> if (palette.isDark) Color(0xFF10283D) else Color(0xFFE0F2FE)
        StickyColor.PINK -> if (palette.isDark) Color(0xFF381629) else Color(0xFFFCE7F3)
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Kalendarz startów",
            icon = Icons.Default.Event,
            trailing = {
                TextButton(onClick = onOpenAddRace, modifier = Modifier.testTag("add_race_button")) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dodaj start")
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        if (sortedRaces.isEmpty()) {
            Text("Brak zaplanowanych zawodów. Dodaj kolejny start, aby odliczać dni.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sortedRaces.forEach { race ->
                    val raceDate = RunnerMath.parseRunDate(race.date)
                    val daysLeft = if (raceDate != null) {
                        ((raceDate.time - System.currentTimeMillis()) / 86400000.0).roundToInt()
                    } else null
                    val badgeTxt = when {
                        daysLeft == null -> race.date
                        daysLeft == 0 -> "Dziś!"
                        daysLeft > 0 -> "Za $daysLeft dni"
                        else -> "Ukończono"
                    }
                    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(race.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(
                                    text = "${race.date} · ${fmtKm(race.distKm)} km · ${race.type}" + if (race.target.isNotBlank()) " · Cel: ${race.target}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )
                            }
                            ToneBadge(text = badgeTxt, tone = if ((daysLeft ?: 99) in 0..7) "warn" else "accent")
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onToggleRacePaid(race.id) },
                                color = if (race.paid) palette.statusGood.copy(alpha = 0.16f) else palette.surfaceSolid,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (race.paid) "Opłacone ✓" else "Nieopłacone",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (race.paid) palette.statusGood else palette.textMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Row {
                                IconButton(onClick = { onOpenEditRace(race) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Edit, "Edytuj zawody", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteRace(race.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Delete, "Usuń zawody", tint = palette.statusDanger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // Sticky Note
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(noteBg)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Notatnik biegacza", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (stickyStatus == "saving") "Zapisywanie…" else "Zapisano",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                    listOf(
                        StickyColor.YELLOW to Color(0xFFFACC15),
                        StickyColor.MINT to Color(0xFF34D399),
                        StickyColor.BLUE to Color(0xFF38BDF8),
                        StickyColor.PINK to Color(0xFFF472B6)
                    ).forEach { (sc, dotCol) ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(dotCol)
                                .border(if (stickyColor == sc) 2.dp else 0.dp, palette.textPrimary, CircleShape)
                                .clickable { onChangeStickyColor(sc) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            var stickyField by remember {
                mutableStateOf(TextFieldValue(stickyText, TextRange(stickyText.length)))
            }
            val pendingStickyEchoes = remember { java.util.ArrayDeque<String>() }
            LaunchedEffect(stickyText) {
                val echoIdx = pendingStickyEchoes.indexOf(stickyText)
                if (echoIdx >= 0) {
                    repeat(echoIdx + 1) { pendingStickyEchoes.pollFirst() }
                } else if (stickyField.text != stickyText) {
                    pendingStickyEchoes.clear()
                    stickyField = TextFieldValue(stickyText, TextRange(stickyText.length))
                }
            }
            OutlinedTextField(
                value = stickyField,
                onValueChange = { next ->
                    stickyField = next
                    if (next.text != stickyText) {
                        if (pendingStickyEchoes.size > 40) pendingStickyEchoes.pollFirst()
                        pendingStickyEchoes.addLast(next.text)
                        onUpdateStickyText(next.text)
                    }
                },
                placeholder = { Text("Zapisz plan na tydzień, odczucia lub cele…") },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth().testTag("sticky_note_input")
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Rozciąganie 15m", "Elektrolity", "Rolowanie", "Sprawdzić buty").forEach { tag ->
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAppendStickyTag(tag) },
                        color = palette.surfaceSolid.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("+ $tag", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onClearSticky,
                    enabled = stickyField.text.isNotEmpty(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = palette.statusDanger,
                        disabledContentColor = palette.textMuted.copy(alpha = 0.55f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (stickyField.text.isNotEmpty()) palette.statusDanger.copy(alpha = 0.65f)
                        else palette.borderSubtle
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("clear_sticky_note_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Usuń zawartość notatnika",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Usuń zawartość", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ShoesRotationCard(
    shoes: List<RunnerShoe>,
    runs: List<RunnerRun>,
    onOpenAddShoe: () -> Unit,
    onOpenEditShoe: (RunnerShoe) -> Unit,
    onToggleRetire: (String) -> Unit,
    onDeleteShoe: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var showRetired by remember { mutableStateOf(false) }
    val filtered = remember(shoes, showRetired) { shoes.filter { it.retired == showRetired } }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Rotacja obuwia",
            icon = Icons.Default.DirectionsRun,
            trailing = {
                TextButton(onClick = onOpenAddShoe, modifier = Modifier.testTag("add_shoe_button")) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dodaj buty")
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallDateChip("W rotacji (${shoes.count { !it.retired }})", !showRetired) { showRetired = false }
            SmallDateChip("Wycofane (${shoes.count { it.retired }})", showRetired) { showRetired = true }
        }
        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Text(
                text = if (showRetired) "Brak wycofanych butów." else "Brak aktywnych par butów. Dodaj parę, aby śledzić jej zużycie.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { shoe ->
                    val loggedKm = runs.filter { it.shoeId == shoe.id }.sumOf { it.km }
                    val totalKm = shoe.initialKm + loggedKm
                    val frac = if (shoe.maxKm > 0) (totalKm / shoe.maxKm).toFloat().coerceIn(0f, 1f) else 0f
                    val pct = (frac * 100f).roundToInt()
                    val barCol = when {
                        pct >= 90 -> palette.statusDanger
                        pct >= 75 -> palette.statusWarn
                        else -> palette.accent
                    }

                    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(shoe.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text("${shoe.surface} · ${fmtKm(totalKm)} / ${shoe.maxKm} km ($pct%)", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            Row {
                                IconButton(onClick = { onOpenEditShoe(shoe) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Edit, "Edytuj buty", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteShoe(shoe.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Delete, "Usuń buty", tint = palette.statusDanger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = barCol,
                            trackColor = palette.surfaceSolid
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = { onToggleRetire(shoe.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(if (shoe.retired) "Przywróć do rotacji" else "Wycofaj parę")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RacePredictorCard(
    bestEffort: com.example.domain.BestEffort,
    records: com.example.model.RunnerRecords
) {
    val palette = LocalMeteoTheme.current
    val distances = listOf(
        Triple("1 km", 1.0, records.d1k),
        Triple("3 km", 3.0, records.d3k),
        Triple("5 km", 5.0, records.d5k),
        Triple("10 km", 10.0, records.d10k),
        Triple("Półmaraton", 21.097, records.d21k),
        Triple("Maraton", 42.195, records.d42k)
    )

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Prognoza czasów (Riegel)",
            icon = Icons.Default.QueryStats,
            subtitle = bestEffort.label?.let { "Baza: $it" } ?: "Na podstawie historii i profilu"
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            distances.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (name, km, pbStr) ->
                        val predSec = (bestEffort.sec * (km / max(1.0, bestEffort.distKm)).pow(RunnerMath.riegelK(km))).roundToInt()
                        val predStr = RunnerMath.secondsToTimeString(predSec, withHours = km >= 15.0)
                        val paceStr = RunnerMath.formatPace(predSec, km)
                        MeteoSubcard(modifier = Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            Text(predStr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
                            Text(
                                text = if (pbStr.isNotBlank()) "PB: $pbStr · $paceStr" else paceStr,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HrZonesCard(
    zones: List<com.example.domain.TrainingZoneItem>,
    profile: RunnerProfile,
    onEditInSettings: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    val hasCustom = zones.any { it.isCustom }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Strefy tętna (HR)",
            icon = Icons.Default.Favorite,
            subtitle = if (hasCustom) "Własne progi HR" else "Karvonen (HRR ${profile.hrRest}–${profile.hrMax} bpm)",
            trailing = {
                IconButton(onClick = onEditInSettings) {
                    Icon(Icons.Default.Settings, "Edytuj strefy HR w ustawieniach", tint = palette.accent)
                }
            }
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            zones.forEach { z ->
                MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(z.barColor)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("${z.id.wire} · ${z.name}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text("${z.purpose} · ${z.paceLabel}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${z.hrMin}–${z.hrMax} bpm", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = z.barColor)
                            Text(z.pctLabel, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
