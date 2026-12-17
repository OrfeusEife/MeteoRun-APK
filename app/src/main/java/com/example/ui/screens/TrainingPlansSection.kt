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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.PlanGenerator
import com.example.domain.PlanGeneratorInput
import com.example.domain.RunalyzeMetrics
import com.example.domain.RunnerMath
import com.example.model.LocalTrainingPlan
import com.example.model.PlanGoalType
import com.example.model.PlanSurface
import com.example.ui.components.MeteoCard
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private sealed interface PlanDateTarget {
    data object BuilderStart : PlanDateTarget
    data class ShiftPlan(val planId: String) : PlanDateTarget
    data class MoveWorkout(val planId: String, val weekNum: Int, val workoutId: String) : PlanDateTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingPlansSection(
    plans: List<LocalTrainingPlan>,
    runalyze: RunalyzeMetrics,
    onCreatePlan: (PlanGeneratorInput) -> String,
    onToggleWorkout: (planId: String, weekNumber: Int, workoutId: String) -> Unit,
    onMoveWorkout: (planId: String, sourceWeekNumber: Int, workoutId: String, targetDate: String) -> Unit,
    onShiftPlanStart: (planId: String, newStartDate: String) -> Unit,
    onDeletePlan: (planId: String) -> Unit,
    onSendWeekToSticky: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    var showBuilder by remember(plans.isEmpty()) { mutableStateOf(plans.isEmpty()) }
    var selectedPlanId by remember { mutableStateOf(plans.firstOrNull()?.id) }
    var selectedWeekNumber by remember { mutableIntStateOf(1) }
    var movingWorkoutId by remember { mutableStateOf<String?>(null) }
    var datePickerTarget by remember { mutableStateOf<PlanDateTarget?>(null) }

    LaunchedEffect(plans) {
        if (plans.isNotEmpty() && plans.none { it.id == selectedPlanId }) {
            selectedPlanId = plans.first().id
            selectedWeekNumber = 1
        }
    }

    // Builder state
    var goalType by remember { mutableStateOf(PlanGoalType.RACE) }
    var surface by remember { mutableStateOf(PlanSurface.ROAD) }
    var distPreset by remember { mutableStateOf("10k") } // 5k | 10k | 21k | 42k | custom
    var customDistKm by remember { mutableStateOf("15") }
    var targetTimeStr by remember { mutableStateOf("") }
    var targetElevStr by remember { mutableStateOf("") }
    var weeksCount by remember { mutableIntStateOf(8) }
    var daysPerWeek by remember { mutableIntStateOf(4) }
    var startDateIso by remember { mutableStateOf(RunnerMath.localDateStr()) }

    fun applyGoalDefaults(g: PlanGoalType) {
        goalType = g
        when (g) {
            PlanGoalType.RACE -> { weeksCount = 8; daysPerWeek = 4 }
            PlanGoalType.BASE -> { weeksCount = 8; daysPerWeek = 4 }
            PlanGoalType.RECOVERY -> { weeksCount = 2; daysPerWeek = 3 }
            PlanGoalType.DETRAINING -> { weeksCount = 2; daysPerWeek = 3 }
            PlanGoalType.ILLNESS_RETURN -> { weeksCount = 2; daysPerWeek = 3 }
            PlanGoalType.INJURY_RETURN -> { weeksCount = 4; daysPerWeek = 3 }
        }
    }

    val activePlan = remember(plans, selectedPlanId) {
        plans.firstOrNull { it.id == selectedPlanId } ?: plans.firstOrNull()
    }

    MeteoCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Plany treningowe",
            icon = Icons.Default.CalendarMonth,
            subtitle = if (activePlan != null) "${plans.size} ${if (plans.size == 1) "aktywny plan" else "plany"}" else "Generator indywidualny",
            trailing = {
                TextButton(
                    onClick = { showBuilder = !showBuilder },
                    modifier = Modifier.testTag("toggle_plan_builder_button")
                ) {
                    Icon(if (showBuilder) Icons.Default.Close else Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showBuilder) "Ukryj" else "Nowy plan")
                }
            }
        )

        if (showBuilder) {
            Spacer(Modifier.height(12.dp))
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Text("Kreator planu treningowego", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(10.dp))

                // TSB fatigue nudge
                if (runalyze.hasEnoughHistory && runalyze.tsb <= -12 && goalType != PlanGoalType.RECOVERY) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        color = palette.statusWarn.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.statusWarn.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Wykryto zmęczenie (TSB ${runalyze.tsb}). Rozważ tydzień regeneracji.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { applyGoalDefaults(PlanGoalType.RECOVERY) }) {
                                Text("Regeneracja")
                            }
                        }
                    }
                }

                // Surface picker
                Text("Nawierzchnia", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = palette.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlanSurface.entries.forEach { s ->
                        val active = surface == s
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { surface = s },
                            color = if (active) palette.accent else palette.surfaceSolid,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                        ) {
                            Text(
                                text = s.labelPl,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) palette.accentContrast else palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Goal picker (6 goals in 2 rows of 3 or flow)
                Text("Cel planu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = palette.textMuted)
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlanGoalType.entries.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { g ->
                                val active = goalType == g
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { applyGoalDefaults(g) },
                                    color = if (active) palette.accentSoft else palette.surfaceSolid,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                                ) {
                                    Text(
                                        text = g.labelPl,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                val goalHint = when (goalType) {
                    PlanGoalType.RACE -> "Strukturalna periodyzacja (baza, siła, tempa progowe, tapering) pod konkretny dystans."
                    PlanGoalType.BASE -> "85–90% spokojnej pracy tlenowej w Z1–Z2 z progresywnym wydłużaniem objętości."
                    PlanGoalType.RECOVERY -> "1–3 tygodnie odciążenia po zawodach lub mocnym bloku (52–74% typowej objętości)."
                    PlanGoalType.DETRAINING -> "Reset po sezonie: spacery, mobilność i krótkie luźne rozruchy bez kontroli tempa."
                    PlanGoalType.ILLNESS_RETURN -> "Bezpieczny powrót po infekcji z kontrolą tętna i oddechu."
                    PlanGoalType.INJURY_RETURN -> "Marszobiegi co min. 48 h + ćwiczenia stabilizacji bez ostrych zbiegów."
                }
                Spacer(Modifier.height(6.dp))
                Text(goalHint, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)

                if (goalType == PlanGoalType.RACE) {
                    Spacer(Modifier.height(10.dp))
                    Text("Dystans docelowy", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = palette.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("5k" to "5 km", "10k" to "10 km", "21k" to "Półmaraton", "42k" to "Maraton", "custom" to "Własny").forEach { (id, lbl) ->
                            val active = distPreset == id
                            Surface(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    distPreset = id
                                    weeksCount = when (id) {
                                        "5k" -> 6
                                        "10k" -> 8
                                        "21k" -> 12
                                        "42k" -> 16
                                        else -> weeksCount
                                    }
                                },
                                color = if (active) palette.accent else palette.surfaceSolid,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                            ) {
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) palette.accentContrast else palette.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (distPreset == "custom") {
                            OutlinedTextField(
                                value = customDistKm,
                                onValueChange = { customDistKm = it },
                                label = { Text("Dystans (km)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = targetTimeStr,
                            onValueChange = { targetTimeStr = it },
                            label = { Text("Czas docelowy (opcj.)") },
                            placeholder = { Text("np. 45:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = targetElevStr,
                            onValueChange = { targetElevStr = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Przewyższenie docelowe +m (opcj.)") },
                            placeholder = { Text("np. 1200") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                // Weeks & Days counters
                val (minW, maxW) = when (goalType) {
                    PlanGoalType.RACE -> 4 to 24
                    PlanGoalType.BASE -> 4 to 16
                    PlanGoalType.RECOVERY, PlanGoalType.ILLNESS_RETURN -> 1 to 3
                    PlanGoalType.DETRAINING -> 1 to 4
                    PlanGoalType.INJURY_RETURN -> 2 to 6
                }
                val (minD, maxD) = when (goalType) {
                    PlanGoalType.RACE, PlanGoalType.BASE -> 3 to 6
                    PlanGoalType.RECOVERY -> 2 to 5
                    else -> 2 to 4
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StepCounterCard("Tygodnie", weeksCount.coerceIn(minW, maxW), minW, maxW, Modifier.weight(1f)) { weeksCount = it }
                    StepCounterCard("Dni / tydz.", daysPerWeek.coerceIn(minD, maxD), minD, maxD, Modifier.weight(1f)) { daysPerWeek = it }
                }

                Spacer(Modifier.height(10.dp))
                Text("Data startu: ${PlanGenerator.formatShortPlDate(startDateIso)} ($startDateIso)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val todayIso = RunnerMath.localDateStr()
                    val nextMon = PlanGenerator.getUpcomingIsoForWeekday(1)
                    val nextSat = PlanGenerator.getUpcomingIsoForWeekday(6)
                    listOf(todayIso to "Dziś", nextMon to "Poniedziałek", nextSat to "Sobota").forEach { (iso, lbl) ->
                        SmallDateChip(lbl, startDateIso == iso, Modifier.weight(1f)) { startDateIso = iso }
                    }
                    SmallDateChip("Wybierz…", false, Modifier.weight(1f)) {
                        datePickerTarget = PlanDateTarget.BuilderStart
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val (dKm, dLbl) = when (distPreset) {
                            "5k" -> 5.0 to "5 km"
                            "10k" -> 10.0 to "10 km"
                            "21k" -> 21.097 to "Półmaraton"
                            "42k" -> 42.195 to "Maraton"
                            else -> {
                                val parsed = customDistKm.replace(',', '.').toDoubleOrNull()?.coerceIn(3.0, 300.0) ?: 15.0
                                parsed to "${String.format(Locale.US, "%.1f", parsed).replace('.', ',')} km"
                            }
                        }
                        val createdId = onCreatePlan(
                            PlanGeneratorInput(
                                goalType = goalType,
                                surface = surface,
                                startDate = startDateIso,
                                distanceKm = dKm,
                                distanceLabel = dLbl,
                                weeksCount = weeksCount.coerceIn(minW, maxW),
                                daysPerWeek = daysPerWeek.coerceIn(minD, maxD),
                                targetTimeStr = targetTimeStr.trim().takeIf { it.isNotEmpty() },
                                targetElevationM = targetElevStr.toIntOrNull()
                            )
                        )
                        selectedPlanId = createdId
                        selectedWeekNumber = 1
                        showBuilder = false
                    },
                    modifier = Modifier.fillMaxWidth().testTag("generate_plan_button")
                ) {
                    Icon(Icons.Default.DirectionsRun, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Wygeneruj plan treningowy")
                }
            }
        }

        if (activePlan != null) {
            if (plans.size > 1) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    plans.forEach { p ->
                        val active = p.id == activePlan.id
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                selectedPlanId = p.id
                                selectedWeekNumber = 1
                            },
                            color = if (active) palette.accent else palette.surfaceMuted,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${p.distanceLabel} · ${p.weeksCount}t",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) palette.accentContrast else palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val totalWo = activePlan.weeks.sumOf { it.workouts.size }
            val completedWo = activePlan.weeks.sumOf { w -> w.workouts.count { it.completed } }
            val progressFrac = if (totalWo > 0) completedWo.toFloat() / totalWo.toFloat() else 0f

            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activePlan.distanceLabel} · ${PlanSurface.fromWire(activePlan.surface).labelPl}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${activePlan.targetTimeStr} · ${activePlan.targetPaceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    ToneBadge(text = "$completedWo / $totalWo", tone = if (completedWo == totalWo && totalWo > 0) "good" else "accent")
                }

                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progressFrac },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                    color = palette.accent,
                    trackColor = palette.surfaceSolid
                )

                if (activePlan.assessmentSummary.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(activePlan.assessmentSummary, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                if (activePlan.gearAdvice.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Sprzęt: ${activePlan.gearAdvice}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }

                Spacer(Modifier.height(10.dp))
                // Shift start date controls & actions
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val curStart = activePlan.startDate ?: RunnerMath.localDateStr()
                    SmallDateChip("-1 tydz.", false) { onShiftPlanStart(activePlan.id, PlanGenerator.addDaysToIso(curStart, -7)) }
                    SmallDateChip("+1 tydz.", false) { onShiftPlanStart(activePlan.id, PlanGenerator.addDaysToIso(curStart, 7)) }
                    SmallDateChip("Start: ${PlanGenerator.formatShortPlDate(curStart)}", true) {
                        datePickerTarget = PlanDateTarget.ShiftPlan(activePlan.id)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Week selector pills
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activePlan.weeks.forEach { w ->
                    val active = w.weekNumber == selectedWeekNumber
                    val allDone = w.workouts.isNotEmpty() && w.workouts.all { it.completed }
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { selectedWeekNumber = w.weekNumber },
                        color = when {
                            active -> palette.accent
                            allDone -> palette.statusGood.copy(alpha = 0.16f)
                            else -> palette.surfaceMuted
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "T${w.weekNumber}" + if (w.isRecoveryWeek) " · Reg." else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) palette.accentContrast else palette.textPrimary
                            )
                            if (allDone && !active) {
                                Icon(Icons.Default.CheckCircle, null, tint = palette.statusGood, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            val week = activePlan.weeks.firstOrNull { it.weekNumber == selectedWeekNumber } ?: activePlan.weeks.firstOrNull()
            if (week != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tydzień ${week.weekNumber}: ${week.phaseName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        val dateRange = listOfNotNull(
                            PlanGenerator.formatShortPlDate(week.startDate).takeIf { it.isNotBlank() },
                            PlanGenerator.formatShortPlDate(week.endDate).takeIf { it.isNotBlank() }
                        ).joinToString(" – ")
                        Text(
                            text = "${if (dateRange.isNotBlank()) "$dateRange · " else ""}Razem: ${String.format(Locale.US, "%.1f", week.totalKm).replace('.', ',')} km" +
                                (week.totalElevM?.let { " · +$it m" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                    Row {
                        IconButton(onClick = {
                            val lines = buildString {
                                append("Plan: ${activePlan.distanceLabel} (T${week.weekNumber})\n")
                                week.workouts.forEach { wo ->
                                    append("• ${wo.dayLabel} (${PlanGenerator.formatShortPlDate(wo.date)}): ${wo.title}")
                                    if (wo.targetKm != null) append(" (${wo.targetKm} km)")
                                    append("\n")
                                }
                            }.trim()
                            onSendWeekToSticky(lines)
                        }) {
                            Icon(Icons.Default.EditNote, "Wyślij tydzień do notatnika", tint = palette.accent)
                        }
                        IconButton(onClick = { onDeletePlan(activePlan.id) }) {
                            Icon(Icons.Default.Delete, "Usuń plan", tint = palette.statusDanger)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    week.workouts.forEach { wo ->
                        val isMoving = movingWorkoutId == wo.id
                        MeteoSubcard(
                            modifier = Modifier.fillMaxWidth(),
                            bgColorOverride = if (wo.completed) palette.statusGood.copy(alpha = 0.08f) else null
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = wo.completed,
                                    onCheckedChange = { onToggleWorkout(activePlan.id, week.weekNumber, wo.id) }
                                )
                                Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${wo.dayLabel} · ${PlanGenerator.formatShortPlDate(wo.date)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.accent
                                        )
                                        ToneBadge(text = wo.zoneTag, tone = if (wo.completed) "good" else "neutral")
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = wo.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        textDecoration = if (wo.completed) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = wo.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val meta = listOfNotNull(
                                            wo.targetKm?.let { "${String.format(Locale.US, "%.1f", it).replace('.', ',')} km" },
                                            wo.targetElevM?.let { "+$it m" }
                                        ).joinToString(" · ")
                                        Text(meta, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = palette.textMuted)
                                        TextButton(
                                            onClick = { movingWorkoutId = if (isMoving) null else wo.id },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isMoving) "Anuluj" else "Przenieś")
                                        }
                                    }

                                    if (isMoving && wo.date != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SmallDateChip("-1 dzień", false, Modifier.weight(1f)) {
                                                onMoveWorkout(activePlan.id, week.weekNumber, wo.id, PlanGenerator.addDaysToIso(wo.date, -1))
                                                movingWorkoutId = null
                                            }
                                            SmallDateChip("+1 dzień", false, Modifier.weight(1f)) {
                                                onMoveWorkout(activePlan.id, week.weekNumber, wo.id, PlanGenerator.addDaysToIso(wo.date, 1))
                                                movingWorkoutId = null
                                            }
                                            SmallDateChip("Kalendarz…", true, Modifier.weight(1f)) {
                                                datePickerTarget = PlanDateTarget.MoveWorkout(activePlan.id, week.weekNumber, wo.id)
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
    }

    datePickerTarget?.let { target ->
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val ms = pickerState.selectedDateMillis
                    if (ms != null) {
                        val cal = Calendar.getInstance().apply { timeInMillis = ms }
                        val iso = PlanGenerator.formatIsoDateLocal(Date(cal.timeInMillis))
                        when (target) {
                            PlanDateTarget.BuilderStart -> startDateIso = iso
                            is PlanDateTarget.ShiftPlan -> onShiftPlanStart(target.planId, iso)
                            is PlanDateTarget.MoveWorkout -> {
                                onMoveWorkout(target.planId, target.weekNum, target.workoutId, iso)
                                movingWorkoutId = null
                            }
                        }
                    }
                    datePickerTarget = null
                }) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) { Text("Anuluj") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun StepCounterCard(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    val palette = LocalMeteoTheme.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceSolid)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text("$value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = value > min) { onChange(value - 1) },
                color = palette.surfaceMuted,
                shape = RoundedCornerShape(8.dp)
            ) { Box(contentAlignment = Alignment.Center) { Text("-", fontWeight = FontWeight.Bold, color = palette.textPrimary) } }
            Surface(
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = value < max) { onChange(value + 1) },
                color = palette.surfaceMuted,
                shape = RoundedCornerShape(8.dp)
            ) { Box(contentAlignment = Alignment.Center) { Text("+", fontWeight = FontWeight.Bold, color = palette.textPrimary) } }
        }
    }
}

@Composable
fun SmallDateChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        color = if (active) palette.accentSoft else palette.surfaceSolid,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (active) palette.accent else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}
