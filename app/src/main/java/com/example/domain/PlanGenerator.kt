package com.example.domain

import com.example.model.LocalTrainingPlan
import com.example.model.PlanGoalType
import com.example.model.PlanSurface
import com.example.model.PlannedWeek
import com.example.model.PlannedWorkout
import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class PlanGeneratorInput(
    val goalType: PlanGoalType = PlanGoalType.RACE,
    val surface: PlanSurface = PlanSurface.ROAD,
    val startDate: String? = null,
    val distanceKm: Double = 10.0,
    val distanceLabel: String = "10 km",
    val weeksCount: Int = 8,
    val daysPerWeek: Int = 4,
    val targetTimeStr: String? = null,
    val targetElevationM: Int? = null
)

object PlanGenerator {
    private val WEEKDAY_SCHEDULES = mapOf(
        2 to listOf("Środa", "Niedziela"),
        3 to listOf("Wtorek", "Czwartek", "Niedziela"),
        4 to listOf("Wtorek", "Czwartek", "Sobota", "Niedziela"),
        5 to listOf("Wtorek", "Środa", "Piątek", "Sobota", "Niedziela"),
        6 to listOf("Poniedziałek", "Wtorek", "Środa", "Piątek", "Sobota", "Niedziela")
    )

    private val PL_WEEKDAYS = listOf(
        "Niedziela", "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota"
    )

    private fun roundHalfKm(km: Double, minKm: Double = 3.0): Double =
        max(minKm, (km * 2.0).roundToInt() / 2.0)

    private fun estimateRecentWeeklyKm(runs: List<RunnerRun>): Double {
        val cutoff = System.currentTimeMillis() - 28L * 86400000L
        var sumKm = 0.0
        for (r in runs) {
            if (r.km <= 0.0) continue
            val d = RunnerMath.parseRunDate(r.date)
            if (d != null && d.time >= cutoff) sumKm += r.km
        }
        return if (sumKm > 0.0) sumKm / 4.0 else 0.0
    }

    private fun formatHrRange(zones: List<TrainingZoneItem>, idx: Int): String {
        val z = zones.getOrNull(idx) ?: return ""
        return "${z.hrMin}–${z.hrMax} bpm"
    }

    private fun formatPaceOrSec(secPerKm: Double): String =
        "${RunnerMath.secondsToTimeString(max(170, secPerKm.roundToInt()))}/km"

    private fun sumWeekElevation(workouts: List<PlannedWorkout>): Int? {
        val sum = workouts.sumOf { it.targetElevM ?: 0 }
        return if (sum > 0) sum else null
    }

    fun parseIsoDateLocal(iso: String?): Date? {
        if (iso.isNullOrBlank()) return null
        val match = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(iso.trim().take(10)) ?: return null
        val y = match.groupValues[1].toInt()
        val m = match.groupValues[2].toInt()
        val d = match.groupValues[3].toInt()
        return Calendar.getInstance().apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.time
    }

    fun formatIsoDateLocal(d: Date): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
    }

    fun addDaysToIso(iso: String, days: Int): String {
        val d = parseIsoDateLocal(iso) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = d
            add(Calendar.DAY_OF_MONTH, days)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        return formatIsoDateLocal(cal.time)
    }

    fun diffDaysIso(fromIso: String, toIso: String): Int {
        val a = parseIsoDateLocal(fromIso) ?: return 0
        val b = parseIsoDateLocal(toIso) ?: return 0
        return ((b.time - a.time) / 86400000.0).roundToInt()
    }

    fun getPolishWeekdayName(iso: String): String {
        val d = parseIsoDateLocal(iso) ?: return "Dzień"
        val cal = Calendar.getInstance().apply { time = d }
        return PL_WEEKDAYS[cal.get(Calendar.DAY_OF_WEEK) - 1]
    }

    fun formatShortPlDate(iso: String?): String {
        val d = parseIsoDateLocal(iso) ?: return ""
        val cal = Calendar.getInstance().apply { time = d }
        return String.format(Locale.US, "%02d.%02d", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
    }

    fun getUpcomingIsoForWeekday(weekdayJs0to6: Int, baseIso: String? = null): String {
        val d = parseIsoDateLocal(baseIso ?: RunnerMath.localDateStr()) ?: Date()
        val cal = Calendar.getInstance().apply { time = d }
        val currentJsDay = cal.get(Calendar.DAY_OF_WEEK) - 1
        val diff = (weekdayJs0to6 - currentJsDay + 7) % 7
        return addDaysToIso(formatIsoDateLocal(d), diff)
    }

    private fun getSlotOffsetsForCount(count: Int): List<Int> = when (count) {
        1 -> listOf(0)
        2 -> listOf(0, 4)
        3 -> listOf(0, 2, 5)
        4 -> listOf(0, 2, 4, 6)
        5 -> listOf(0, 1, 3, 4, 6)
        else -> List(count.coerceIn(1, 7)) { idx ->
            min(6, ((idx * 6.0) / max(1, count - 1)).roundToInt())
        }
    }

    private fun applyPlanStartCalendar(plan: LocalTrainingPlan, preferredStartDate: String?): LocalTrainingPlan {
        val validStart = parseIsoDateLocal(preferredStartDate)
        val resolvedStart = if (validStart != null) formatIsoDateLocal(validStart) else RunnerMath.localDateStr()
        val weeks = plan.weeks.mapIndexed { wIdx, week ->
            val weekStart = addDaysToIso(resolvedStart, wIdx * 7)
            val weekEnd = addDaysToIso(weekStart, 6)
            val offsets = getSlotOffsetsForCount(week.workouts.size)
            val workouts = week.workouts.mapIndexed { idx, wo ->
                val date = addDaysToIso(weekStart, offsets.getOrElse(idx) { min(6, idx) })
                wo.copy(date = date, dayLabel = getPolishWeekdayName(date))
            }
            week.copy(startDate = weekStart, endDate = weekEnd, workouts = workouts)
        }
        return plan.copy(startDate = resolvedStart, weeks = weeks)
    }

    fun ensurePlanCalendarDates(plan: LocalTrainingPlan): LocalTrainingPlan {
        val hasAll = !plan.startDate.isNullOrBlank() &&
            plan.weeks.all { !it.startDate.isNullOrBlank() && it.workouts.all { wo -> !wo.date.isNullOrBlank() } }
        if (hasAll) return plan

        val fallbackStart = plan.startDate?.take(10)
            ?: plan.createdAt.take(10).takeIf { parseIsoDateLocal(it) != null }
            ?: RunnerMath.localDateStr()
        val normalizedStart = formatIsoDateLocal(parseIsoDateLocal(fallbackStart) ?: Date())
        return plan.copy(
            startDate = normalizedStart,
            weeks = plan.weeks.mapIndexed { wIdx, w ->
                val weekStart = w.startDate ?: addDaysToIso(normalizedStart, wIdx * 7)
                val weekEnd = w.endDate ?: addDaysToIso(weekStart, 6)
                val offsets = getSlotOffsetsForCount(w.workouts.size)
                w.copy(
                    startDate = weekStart,
                    endDate = weekEnd,
                    workouts = w.workouts.mapIndexed { idx, wo ->
                        val date = wo.date ?: addDaysToIso(weekStart, offsets.getOrElse(idx) { min(6, idx) })
                        wo.copy(date = date, dayLabel = getPolishWeekdayName(date))
                    }
                )
            }
        )
    }

    fun shiftPlanStartDate(plan: LocalTrainingPlan, newStartDate: String): LocalTrainingPlan {
        val parsedNew = parseIsoDateLocal(newStartDate) ?: return plan
        val normalizedNew = formatIsoDateLocal(parsedNew)
        val base = ensurePlanCalendarDates(plan)
        val delta = diffDaysIso(base.startDate ?: normalizedNew, normalizedNew)
        if (delta == 0) return base

        return base.copy(
            startDate = normalizedNew,
            weeks = base.weeks.map { w ->
                w.copy(
                    startDate = w.startDate?.let { addDaysToIso(it, delta) },
                    endDate = w.endDate?.let { addDaysToIso(it, delta) },
                    workouts = w.workouts.map { wo ->
                        val nextDate = wo.date?.let { addDaysToIso(it, delta) } ?: normalizedNew
                        wo.copy(date = nextDate, dayLabel = getPolishWeekdayName(nextDate))
                    }
                )
            }
        )
    }

    fun moveWorkoutInPlan(
        plan: LocalTrainingPlan,
        sourceWeekNumber: Int,
        workoutId: String,
        targetDate: String
    ): LocalTrainingPlan {
        val parsedTarget = parseIsoDateLocal(targetDate) ?: return plan
        val normalizedTargetDate = formatIsoDateLocal(parsedTarget)
        val base = ensurePlanCalendarDates(plan)
        val planStart = base.startDate ?: RunnerMath.localDateStr()
        val rawWeekIdx = floor(diffDaysIso(planStart, normalizedTargetDate) / 7.0).toInt() + 1
        val targetWeekNumber = rawWeekIdx.coerceIn(1, max(1, base.weeks.size))

        var movedWorkout: PlannedWorkout? = null
        val strippedWeeks = base.weeks.map { w ->
            if (w.weekNumber != sourceWeekNumber) return@map w
            val remaining = mutableListOf<PlannedWorkout>()
            for (wo in w.workouts) {
                if (wo.id == workoutId && movedWorkout == null) {
                    movedWorkout = wo.copy(date = normalizedTargetDate, dayLabel = getPolishWeekdayName(normalizedTargetDate))
                } else {
                    remaining.add(wo)
                }
            }
            w.copy(workouts = remaining)
        }
        val moved = movedWorkout ?: return plan

        val updatedWeeks = strippedWeeks.map { w ->
            val list = (if (w.weekNumber == targetWeekNumber) w.workouts + moved else w.workouts)
                .sortedBy { it.date.orEmpty() }
            val totalKm = (list.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
            w.copy(totalKm = totalKm, totalElevM = sumWeekElevation(list), workouts = list)
        }
        return base.copy(weeks = updatedWeeks)
    }

    fun generateLocalTrainingPlan(
        input: PlanGeneratorInput,
        profile: RunnerProfile,
        runs: List<RunnerRun>,
        records: RunnerRecords,
        runalyze: RunalyzeMetrics
    ): LocalTrainingPlan {
        val raw = buildRawTrainingPlan(input, profile, runs, records, runalyze)
        return applyPlanStartCalendar(raw, input.startDate)
    }

    private fun buildRawTrainingPlan(
        input: PlanGeneratorInput,
        profile: RunnerProfile,
        runs: List<RunnerRun>,
        records: RunnerRecords,
        runalyze: RunalyzeMetrics
    ): LocalTrainingPlan {
        val planId = "plan_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
        val goalType = input.goalType
        val surface = input.surface

        val bestEffort = RunnerMath.getBestEquivalentEffort(runs, records, profile, runalyze.vo2maxLow)
        val zones = RunnerMath.calculateTrainingZones(profile, bestEffort)
        val easyPaceSec = RunnerMath.timeStringToSeconds(profile.easyPace.ifBlank { "05:30" }).takeIf { it > 0 } ?: 330
        val recentWeekly = estimateRecentWeeklyKm(runs)

        val z1Hr = formatHrRange(zones, 0)
        val z2Hr = formatHrRange(zones, 1)
        val z3Hr = formatHrRange(zones, 2)
        val z4Hr = formatHrRange(zones, 3)
        val z5Hr = formatHrRange(zones, 4)

        val vo2Note = if (runalyze.effectiveVo2max != null) {
            " Aktualne VO2max: ${String.format(Locale.US, "%.1f", runalyze.effectiveVo2max)}, CTL: ${runalyze.ctl}, bilans TSB: ${if (runalyze.tsb > 0) "+${runalyze.tsb}" else runalyze.tsb}."
        } else ""

        // 1. BASE
        if (goalType == PlanGoalType.BASE) {
            val safeWeeks = input.weeksCount.coerceIn(4, 16)
            val safeDays = input.daysPerWeek.coerceIn(3, 6)
            val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[4]!!
            val z2PaceSec = easyPaceSec.toDouble()
            val baseStartKm = roundHalfKm(if (recentWeekly > 10) recentWeekly.coerceIn(safeDays * 5.0, 75.0) else safeDays * 6.0)
            val basePeakKm = roundHalfKm(min(max(baseStartKm * 1.35, safeDays * 9.5), baseStartKm + 26.0))

            val weeks = (1..safeWeeks).map { w ->
                val progress = if (safeWeeks > 1) (w - 1).toDouble() / (safeWeeks - 1) else 1.0
                val isRecovery = w > 1 && w % 4 == 0 && w < safeWeeks
                val factor = if (isRecovery) max(0.65, progress * 0.78) else 0.78 + progress * 0.22
                val targetWeekKm = roundHalfKm(baseStartKm + (basePeakKm - baseStartKm) * min(1.0, factor))
                val longKm = roundHalfKm(min(24.0, targetWeekKm * if (isRecovery) 0.28 else 0.34), 5.0)
                val remainingKm = max((safeDays - 1).toDouble(), targetWeekKm - longKm)
                val otherSlots = safeDays - 1
                val isEvenWeek = w % 2 == 0

                val workouts = (0 until safeDays).map { slot ->
                    val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                    val wId = "w${w}_d${slot + 1}"
                    val isLastSlot = slot == safeDays - 1

                    if (isLastSlot) {
                        val isTrailLong = surface == PlanSurface.TRAIL || (surface == PlanSurface.MIXED && isEvenWeek)
                        val longElev = when {
                            isTrailLong -> (longKm * if (isRecovery) 16 else if (surface == PlanSurface.MIXED) 20 else 28).roundToInt()
                            surface == PlanSurface.MIXED -> (longKm * 8).roundToInt()
                            else -> null
                        }
                        PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = when (surface) {
                                PlanSurface.MIXED -> if (isTrailLong) "Długi bieg tlenowy (Trail / Las)" else "Długi bieg tlenowy (Asfalt / Szuter)"
                                PlanSurface.TRAIL -> "Długi bieg tlenowy w terenie"
                                PlanSurface.ROAD -> "Długi bieg tlenowy (Z2)"
                            },
                            detail = if (isTrailLong) "Spokojny czas na nogach w terenie w Z2 ($z2Hr). Budujesz wytrzymałość mięśniową i ekonomię kroku bez wchodzenia w wysokie tętno."
                            else "Równy bieg konwersacyjny w Z2 ($z2Hr), tempo ok. ${formatPaceOrSec(z2PaceSec)} — rozwijaj kapilaryzację i objętość bez pośpiechu.",
                            zoneTag = "Z2 Long", targetKm = longKm, targetElevM = longElev
                        )
                    } else {
                        val slotKm = roundHalfKm(remainingKm / otherSlots, 3.5)
                        when {
                            slot == 0 && !isRecovery -> {
                                val reps = min(8, 5 + w / 2)
                                if (surface == PlanSurface.TRAIL || (surface == PlanSurface.MIXED && isEvenWeek)) {
                                    PlannedWorkout(
                                        id = wId, dayLabel = dayLabel,
                                        title = "${if (surface == PlanSurface.MIXED) "Trail: " else ""}Baza terenowa + $reps×20 s podbiegów",
                                        detail = "${roundHalfKm(slotKm * 0.85)} km spokojnie w Z2 ($z2Hr), następnie $reps krótkich, sprężystych podbiegów po 20 s na pełnym wypoczynku w marszu.",
                                        zoneTag = "Z2 + Siła", targetKm = slotKm, targetElevM = (slotKm * 16 + reps * 12).roundToInt()
                                    )
                                } else {
                                    PlannedWorkout(
                                        id = wId, dayLabel = dayLabel,
                                        title = "${if (surface == PlanSurface.MIXED) "Asfalt: " else ""}Bieg tlenowy + $reps×100 m rytmy",
                                        detail = "${roundHalfKm(slotKm * 0.85)} km w Z2 (${formatPaceOrSec(z2PaceSec)}), na koniec $reps luźnych przebieżek 100 m z 60 s przerwą w marszu dla poprawy ekonomii kroku.",
                                        zoneTag = "Z2 + Rytmy", targetKm = slotKm
                                    )
                                }
                            }
                            slot == 2 && !isRecovery -> {
                                if (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) {
                                    PlannedWorkout(
                                        id = wId, dayLabel = dayLabel,
                                        title = if (surface == PlanSurface.MIXED) "Kros tlenowy (szutry / leśne ścieżki)" else "Kros tlenowy po leśnych ścieżkach",
                                        detail = "Płynny bieg po miękkim, zróżnicowanym podłożu w Z2/niskim Z3 ($z2Hr). Skup się na wysokiej kadencji i lekkim kroku.",
                                        zoneTag = "Z2 Kros", targetKm = slotKm, targetElevM = (slotKm * if (surface == PlanSurface.MIXED) 15 else 22).roundToInt()
                                    )
                                } else {
                                    PlannedWorkout(
                                        id = wId, dayLabel = dayLabel,
                                        title = "Bieg Easy (Z2) + Core / Stabilizacja",
                                        detail = "Spokojny bieg w Z2 (${formatPaceOrSec(z2PaceSec)}, $z2Hr), a po biegu 15 min ćwiczeń stabilizacyjnych na biodra, pośladki i korpus.",
                                        zoneTag = "Z2 + Core", targetKm = slotKm
                                    )
                                }
                            }
                            else -> {
                                val mixedSoftTrail = surface == PlanSurface.MIXED && slot % 2 == 1
                                PlannedWorkout(
                                    id = wId, dayLabel = dayLabel,
                                    title = when {
                                        isRecovery -> "Luźny bieg regeneracyjny (Z1/Z2)"
                                        surface == PlanSurface.MIXED -> if (mixedSoftTrail) "Spokojny bieg teren / park (Z2)" else "Bieg tlenowy po asfalcie (Z2)"
                                        else -> "Bieg tlenowy Easy (Z2)"
                                    },
                                    detail = if (surface == PlanSurface.TRAIL || mixedSoftTrail) {
                                        "Swobodny bieg po miękkim podłożu w Z2 ($z2Hr) — budowanie bazy bez presji na tempo."
                                    } else {
                                        "Komfortowy bieg tlenowy w tempie ok. ${formatPaceOrSec(z2PaceSec)} (Z2: $z2Hr)."
                                    },
                                    zoneTag = if (isRecovery) "Z1/Z2 Easy" else "Z2 Easy",
                                    targetKm = slotKm,
                                    targetElevM = if (surface == PlanSurface.TRAIL) (slotKm * 12).roundToInt() else if (mixedSoftTrail) (slotKm * 8).roundToInt() else null
                                )
                            }
                        }
                    }
                }
                val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
                val phaseName = when {
                    isRecovery -> "Tydzień adaptacji i utrwalenia"
                    progress < 0.45 -> "Budowa fundamentu tlenowego"
                    else -> "Rozbudowa objętości i ekonomii biegu"
                }
                PlannedWeek(w, phaseName, isRecoveryWeek = isRecovery, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts)
            }

            val surfaceSummary = when (surface) {
                PlanSurface.MIXED -> "łączenie jednostek asfaltowych (ekonomia i rytmy) z biegami w terenie/trailu (siła i odciążenie stawów)"
                PlanSurface.TRAIL -> "trening w terenie z lekkimi podbiegami"
                PlanSurface.ROAD -> "równy trening tlenowy po asfalcie"
            }
            return LocalTrainingPlan(
                id = planId, createdAt = createdAt, goalType = PlanGoalType.BASE.wire, surface = surface.wire,
                distanceKm = basePeakKm, distanceLabel = "Baza tlenowa", weeksCount = safeWeeks, daysPerWeek = safeDays,
                targetTimeStr = "85–90% tlen (Z1/Z2)", targetPaceLabel = "Easy ${formatPaceOrSec(z2PaceSec)}",
                targetElevationM = null,
                assessmentSummary = "Blok budowania bazy tlenowej ($baseStartKm → $basePeakKm km/tydz.) — $surfaceSummary, bez przeciążających interwałów.$vo2Note",
                gearAdvice = when (surface) {
                    PlanSurface.MIXED -> "Rotacja dwóch par: wygodne buty asfaltowe na rytmy i równe ścieżki oraz buty trailowe/hybrydowe (gravel) na leśne krosy i dłuższe wybiegania."
                    PlanSurface.TRAIL -> "Wygodne buty trailowe z dobrą amortyzacją na leśne ścieżki oraz lekka kurtka na zmienną pogodę."
                    PlanSurface.ROAD -> "Komfortowe buty treningowe z pełną amortyzacją (na co dzień) oraz podstawowy zestaw do stabilizacji/rolowania po biegu."
                },
                weeks = weeks
            )
        }

        // 2. RECOVERY
        if (goalType == PlanGoalType.RECOVERY) {
            val safeWeeks = input.weeksCount.coerceIn(1, 3)
            val safeDays = input.daysPerWeek.coerceIn(2, 5)
            val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[3]!!
            val recPaceSec = easyPaceSec + 18.0
            val referenceWeekly = if (recentWeekly > 8) recentWeekly else safeDays * 7.0

            val weeks = (1..safeWeeks).map { w ->
                val share = when (w) { 1 -> 0.52; 2 -> 0.64; else -> 0.74 }
                val targetWeekKm = roundHalfKm(max(safeDays * 3.5, referenceWeekly * share), safeDays * 3.0)
                val longKm = roundHalfKm(min(12.0, targetWeekKm * 0.34), 4.0)
                val remainingKm = max((safeDays - 1).toDouble(), targetWeekKm - longKm)
                val otherSlots = safeDays - 1

                val workouts = (0 until safeDays).map { slot ->
                    val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                    val wId = "w${w}_d${slot + 1}"
                    val slotKm = roundHalfKm(remainingKm / otherSlots, 3.0)
                    when {
                        slot == safeDays - 1 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = if (surface == PlanSurface.MIXED) "Spokojne wybieganie (park / łagodny szuter)" else "Spokojne wybieganie regeneracyjne",
                            detail = if (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) {
                                "Miękkie ścieżki parkowe lub leśne bez stromych zbiegów w Z1/Z2 (${z1Hr.ifBlank { z2Hr }}). Zakończ z zapasem sił."
                            } else {
                                "Luźny bieg w strefie Z1/Z2 ($z2Hr), tempo ok. ${formatPaceOrSec(recPaceSec)} lub wolniej — priorytetem jest świeżość."
                            },
                            zoneTag = "Z1/Z2 Recovery", targetKm = longKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (longKm * 8).roundToInt() else if (surface == PlanSurface.MIXED) (longKm * 5).roundToInt() else null
                        )
                        slot == 0 && w == safeWeeks && safeWeeks >= 2 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = "Bieg Z1/Z2 + 4 lekkie przebieżki",
                            detail = "Krótki spokojny bieg (${formatPaceOrSec(recPaceSec)}), na koniec 4 bardzo lekkie, 15-sekundowe przyspieszenia po płaskim dla oceny świeżości mięśni.",
                            zoneTag = "Z2 Rozruch", targetKm = slotKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (slotKm * 6).roundToInt() else null
                        )
                        slot == 1 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = "Trucht regeneracyjny + rolowanie 15 min",
                            detail = "Bardzo spokojny bieg w Z1 (${z1Hr.ifBlank { z2Hr }}), po powrocie delikatne rozciąganie łydek, dwugłowych i pośladków.",
                            zoneTag = "Z1 + Mobilność", targetKm = slotKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (slotKm * 5).roundToInt() else null
                        )
                        else -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = "Trucht tlenowy bez presji tempa",
                            detail = "Bieg na samopoczucie w Z1/niskim Z2 ($z2Hr). Jeśli tętno rośnie powyżej normy, przejdź na chwilę do marszu.",
                            zoneTag = "Z1/Z2 Easy", targetKm = slotKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (slotKm * 6).roundToInt() else null
                        )
                    }
                }
                val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
                PlannedWeek(
                    weekNumber = w,
                    phaseName = if (w == 1) "Głęboka regeneracja i odciążenie" else "Stopniowy powrót do świeżości",
                    isRecoveryWeek = true, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts
                )
            }
            val fatigueHint = if (runalyze.tsb <= -12) {
                "Wykryto podwyższone zmęczenie (TSB ${runalyze.tsb}) — obcięcie objętości do ~52–65% normy i trening wyłącznie w Z1/Z2 szybko przywróci świeżość."
            } else {
                "Krótki blok odciążający (52–74% typowej objętości) po zawodach lub mocnym cyklu treningowym."
            }
            return LocalTrainingPlan(
                id = planId, createdAt = createdAt, goalType = PlanGoalType.RECOVERY.wire, surface = surface.wire,
                distanceKm = (referenceWeekly * 0.6).roundToInt().toDouble(), distanceLabel = "Regeneracja",
                weeksCount = safeWeeks, daysPerWeek = safeDays, targetTimeStr = "Redukcja zmęczenia",
                targetPaceLabel = "${formatPaceOrSec(recPaceSec)}+ (Z1/Z2)",
                assessmentSummary = "$fatigueHint$vo2Note",
                gearAdvice = "Buty o maksymalnej amortyzacji (asfalt lub miękki parkowy szuter), wałek piankowy (foam roller), elektrolity po treningach oraz priorytet snu (min. 7,5–8 h).",
                weeks = weeks
            )
        }

        // 3. DETRAINING
        if (goalType == PlanGoalType.DETRAINING) {
            val safeWeeks = input.weeksCount.coerceIn(1, 4)
            val safeDays = input.daysPerWeek.coerceIn(2, 4)
            val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[3]!!
            val z1PaceSec = easyPaceSec + 25.0
            val referenceWeekly = if (recentWeekly > 8) recentWeekly else safeDays * 6.5

            val weeks = (1..safeWeeks).map { w ->
                val workouts = (0 until safeDays).map { slot ->
                    val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                    val wId = "w${w}_d${slot + 1}"
                    val isLastSlot = slot == safeDays - 1
                    if (w == 1) {
                        when {
                            slot == 0 -> PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Spacer aktywny + mobilność (bez biegania)",
                                detail = "35–45 min spokojnego marszu na świeżym powietrzu + 15 min rozciągania i rolowania. Odpoczynek dla stawów i układu nerwowego.",
                                zoneTag = "Z1 Reset"
                            )
                            isLastSlot -> PlannedWorkout(
                                id = wId, dayLabel = dayLabel,
                                title = if (safeWeeks >= 2) "Krótki luźny trucht lub marszobieg" else "Swobodny trucht regeneracyjny (Z1)",
                                detail = "Maksymalnie 20–25 min bardzo lekkiego truchtu w Z1 (${z1Hr.ifBlank { z2Hr }}), w pełni rekreacyjnie, bez kontroli tempa.",
                                zoneTag = "Z1 Trucht", targetKm = 3.5, targetElevM = if (surface == PlanSurface.TRAIL) 20 else null
                            )
                            else -> PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Aktywność zastępcza: Rower / Basen / Joga",
                                detail = "30–40 min ruchu bez obciążeń udarowych (lekki rower, pływanie lub joga dla biegaczy) na bardzo niskiej intensywności.",
                                zoneTag = "Cross Z1"
                            )
                        }
                    } else {
                        val progressAfterW1 = if (safeWeeks > 1) (w - 1).toDouble() / max(1, safeWeeks - 1) else 1.0
                        val gentleKm = roundHalfKm(((referenceWeekly * (0.28 + progressAfterW1 * 0.25)) / max(1, safeDays - 1)).coerceIn(3.5, 8.5), 3.5)
                        when {
                            slot == 1 && safeDays >= 3 -> PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Trening uzupełniający + stabilizacja",
                                detail = "35–45 min lekkiego roweru, basenu lub długiego spaceru + 15 min prostych ćwiczeń wzmacniających core i stopy.",
                                zoneTag = "Cross / Core"
                            )
                            isLastSlot -> {
                                val weekendKm = roundHalfKm(gentleKm * 1.4, 4.5)
                                PlannedWorkout(
                                    id = wId, dayLabel = dayLabel,
                                    title = if (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) "Rekreacyjna przebieżka po lesie / parku" else "Swobodny bieg dla przyjemności (Z1/Z2)",
                                    detail = "30–45 min biegu w Z1/Z2 ($z2Hr) bez patrzenia na zegarek. Ciesz się ruchem i wybieraj miękkie ścieżki.",
                                    zoneTag = "Z1/Z2 Luźno", targetKm = weekendKm,
                                    targetElevM = if (surface == PlanSurface.TRAIL) (weekendKm * 10).roundToInt() else if (surface == PlanSurface.MIXED) (weekendKm * 6).roundToInt() else null
                                )
                            }
                            else -> PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Krótki rozruch biegowy w Z1",
                                detail = "Spokojne $gentleKm km w tempie ok. ${formatPaceOrSec(z1PaceSec)} lub wolniej (${z1Hr.ifBlank { z2Hr }}).",
                                zoneTag = "Z1 Easy", targetKm = gentleKm,
                                targetElevM = if (surface == PlanSurface.TRAIL) (gentleKm * 6).roundToInt() else null
                            )
                        }
                    }
                }
                val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
                val phaseName = when {
                    w == 1 -> "Pełne wygaszenie obciążeń po sezonie"
                    w == safeWeeks -> "Łagodne przejście przed bazą tlenową"
                    else -> "Aktywny odpoczynek i ruch uzupełniający"
                }
                PlannedWeek(w, phaseName, isRecoveryWeek = true, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts)
            }
            return LocalTrainingPlan(
                id = planId, createdAt = createdAt, goalType = PlanGoalType.DETRAINING.wire, surface = surface.wire,
                distanceKm = (referenceWeekly * 0.35).roundToInt().toDouble(), distanceLabel = "Roztrenowanie",
                weeksCount = safeWeeks, daysPerWeek = safeDays, targetTimeStr = "Reset po sezonie",
                targetPaceLabel = "Bez limitu tempa (Z1)",
                assessmentSummary = "Roztrenowanie po sezonie: w 1. tygodniu niemal całkowite odpuszczenie biegania na rzecz spacerów i mobilności, a następnie łagodny powrót bez akcentów przed kolejną budową bazy.$vo2Note",
                gearAdvice = "Wygodne buty do chodzenia/regeneracji, mata do mobilności, wałek piankowy oraz opcjonalnie rower lub basen jako odciążenie stawów.",
                weeks = weeks
            )
        }

        // 4. ILLNESS RETURN
        if (goalType == PlanGoalType.ILLNESS_RETURN) {
            val safeWeeks = input.weeksCount.coerceIn(1, 3)
            val safeDays = input.daysPerWeek.coerceIn(2, 4)
            val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[3]!!
            val z1PaceSec = easyPaceSec + 25.0
            val referenceWeekly = if (recentWeekly > 8) recentWeekly else safeDays * 6.5

            val weeks = (1..safeWeeks).map { w ->
                val share = when (w) { 1 -> 0.38; 2 -> 0.56; else -> 0.72 }
                val targetWeekKm = roundHalfKm(max(safeDays * 3.0, referenceWeekly * share), safeDays * 2.5)
                val longKm = roundHalfKm(min(9.0, targetWeekKm * 0.36), 3.5)
                val remainingKm = max((safeDays - 1).toDouble(), targetWeekKm - longKm)
                val otherSlots = safeDays - 1

                val workouts = (0 until safeDays).map { slot ->
                    val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                    val wId = "w${w}_d${slot + 1}"
                    val slotKm = roundHalfKm(remainingKm / otherSlots, 3.0)
                    when {
                        w == 1 && slot == 0 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Testowy marszobieg kontrolny (Z1)",
                            detail = "20–25 min na przemian 4 min lekkiego truchtu i 2 min marszu w Z1 (${z1Hr.ifBlank { z2Hr }}). Jeśli tętno spoczynkowe rano lub wysiłkowe jest podwyższone o >8 bpm, zamień na sam spacer.",
                            zoneTag = "Z1 Test", targetKm = 3.0
                        )
                        slot == safeDays - 1 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = if (w == 1) "Spokojny bieg tlenowy Z1 (kontrola oddechu)" else "Spokojne wybieganie Z1/Z2",
                            detail = if (w == 1) "Krótki, równy bieg w Z1 (${z1Hr.ifBlank { z2Hr }}), tempo ok. ${formatPaceOrSec(z1PaceSec)} — oddychaj swobodnie przez nos/usta bez zadyszki."
                            else "Spokojny bieg w Z1/niskim Z2 ($z2Hr) po równej trasie (${if (surface == PlanSurface.TRAIL) "miękkie ścieżki bez dużych przewyższeń" else "płaska nawierzchnia"}).",
                            zoneTag = if (w == 1) "Z1 Oddech" else "Z1/Z2 Easy", targetKm = longKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (longKm * 5).roundToInt() else null
                        )
                        w == safeWeeks && safeWeeks >= 2 && slot == 0 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Bieg Z1/Z2 + 3 lekkie przebieżki (opcjonalnie)",
                            detail = "Spokojny bieg w Z2 ($z2Hr). Tylko przy 100% komforcie oddechowym i normalnym tętnie dorzuć 3 luźne przyspieszenia po 12–15 s na pełnym wypoczynku.",
                            zoneTag = "Z2 Rozruch", targetKm = slotKm
                        )
                        else -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Luźny trucht w Z1 (bez akcentów)",
                            detail = "Bardzo spokojny bieg w Z1 (${z1Hr.ifBlank { z2Hr }}), tempo ok. ${formatPaceOrSec(z1PaceSec)}. Daj układowi odpornościowemu i krążeniowemu czas na pełną adaptację.",
                            zoneTag = "Z1 Easy", targetKm = slotKm
                        )
                    }
                }
                val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
                val phaseName = when {
                    w == 1 -> "Tydzień kontrolny: adaptacja krążeniowo-oddechowa"
                    w == safeWeeks -> "Stabilizacja tętna i powrót do bazy"
                    else -> "Stopniowe wydłużanie wysiłku tlenowego"
                }
                PlannedWeek(w, phaseName, isRecoveryWeek = true, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts)
            }
            return LocalTrainingPlan(
                id = planId, createdAt = createdAt, goalType = PlanGoalType.ILLNESS_RETURN.wire, surface = surface.wire,
                distanceKm = (referenceWeekly * 0.55).roundToInt().toDouble(), distanceLabel = "Powrót po chorobie",
                weeksCount = safeWeeks, daysPerWeek = safeDays, targetTimeStr = "Kontrola HR i oddechu",
                targetPaceLabel = "${formatPaceOrSec(z1PaceSec)}+ (Z1)",
                assessmentSummary = "Bezpieczny powrót po infekcji (start od ~38% objętości). Rano przed biegiem sprawdzaj tętno spoczynkowe (Twoja baza: ${profile.hrRest} bpm) i trzymaj się strefy Z1/niskie Z2 bez wychodzenia w chłód bez osłony dróg oddechowych.$vo2Note",
                gearAdvice = "Oddychająca warstwa termoaktywna, komin/buff na szyję i drogi oddechowe w chłodne dni, wygodne buty amortyzowane oraz nawodnienie z elektrolitami.",
                weeks = weeks
            )
        }

        // 5. INJURY RETURN
        if (goalType == PlanGoalType.INJURY_RETURN) {
            val safeWeeks = input.weeksCount.coerceIn(2, 6)
            val safeDays = input.daysPerWeek.coerceIn(2, 4)
            val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[3]!!
            val z1PaceSec = easyPaceSec + 25.0

            val weeks = (1..safeWeeks).map { w ->
                val workouts = (0 until safeDays).map { slot ->
                    val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                    val wId = "w${w}_d${slot + 1}"
                    val isLastSlot = slot == safeDays - 1
                    when {
                        slot == 1 && safeDays >= 3 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Stabilizacja + wzmacnianie (łydki, biodra, stopy)",
                            detail = "25–30 min ćwiczeń bez uderzeń: wspięcia na palce (ekscentryka), odwodzenie bioder z gumą, równowaga na jednej nodze i core. Przerwij, jeśli ból przekracza 2/10.",
                            zoneTag = "Fizjo / Core"
                        )
                        w == 1 -> {
                            val reps = if (isLastSlot) 6 else 5
                            PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Marszobieg $reps × (2 min trucht / 2 min marsz)",
                                detail = "Płaska, miękka i równa nawierzchnia (szuter / park / bieżnia). Bardzo luźny trucht w Z1 (${z1Hr.ifBlank { z2Hr }}). Zachowaj min. 48 h przerwy przed kolejnym biegiem; ból maks. 0–2/10.",
                                zoneTag = "Marszobieg", targetKm = if (isLastSlot) 3.5 else 3.0
                            )
                        }
                        w == 2 -> {
                            val runMin = if (isLastSlot) 6 else 4
                            PlannedWorkout(
                                id = wId, dayLabel = dayLabel, title = "Marszobieg 4 × ($runMin min trucht / 90 s marsz)",
                                detail = "Kontynuuj po płaskim i miękkim podłożu w Z1 (${formatPaceOrSec(z1PaceSec)}). Jeśli następnego ranka pojawi się sztywność lub kłucie, wróć na tydzień do krótszych odcinków.",
                                zoneTag = "Marszobieg", targetKm = if (isLastSlot) 4.5 else 4.0
                            )
                        }
                        else -> {
                            val prog = if (safeWeeks > 2) (w - 2).toDouble() / max(1, safeWeeks - 2) else 1.0
                            val steadyKm = roundHalfKm(if (isLastSlot) 5.0 + prog * 3.0 else 4.0 + prog * 2.0, 4.0)
                            if (isLastSlot) {
                                PlannedWorkout(
                                    id = wId, dayLabel = dayLabel,
                                    title = if (w == safeWeeks) "Spokojny ciągły bieg kontrolny (Z1/Z2)" else "Wydłużony spokojny bieg po płaskim (Z1/Z2)",
                                    detail = "Ciągły, miękki krok w Z1/Z2 ($z2Hr) bez ostrych zbiegów i bez przyspieszeń. Skup się na wysokiej kadencji i cichym lądowaniu stopy.",
                                    zoneTag = "Z1/Z2 Płasko", targetKm = steadyKm,
                                    targetElevM = if (surface == PlanSurface.TRAIL) (steadyKm * 4).roundToInt() else null
                                )
                            } else {
                                PlannedWorkout(
                                    id = wId, dayLabel = dayLabel, title = "Spokojny bieg adaptacyjny Z1",
                                    detail = "Równy bieg w Z1 (${formatPaceOrSec(z1PaceSec)}, ${z1Hr.ifBlank { z2Hr }}) na równym podłożu + 10 min rozciągania i rolowania po zakończeniu.",
                                    zoneTag = "Z1 Adaptacja", targetKm = steadyKm
                                )
                            }
                        }
                    }
                }
                val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
                val phaseName = when {
                    w == 1 -> "Marszobiegi: minimalne obciążenie tkankowe"
                    w == 2 -> "Progresja odcinków biegowych (co min. 48 h)"
                    w == safeWeeks -> "Płynny bieg ciągły — gotowość do bazy tlenowej"
                    else -> "Odbudowa tolerancji ścięgien i stawów"
                }
                PlannedWeek(w, phaseName, isRecoveryWeek = w <= 2, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts)
            }
            return LocalTrainingPlan(
                id = planId, createdAt = createdAt, goalType = PlanGoalType.INJURY_RETURN.wire, surface = surface.wire,
                distanceKm = 18.0, distanceLabel = "Powrót po kontuzji", weeksCount = safeWeeks, daysPerWeek = safeDays,
                targetTimeStr = "Progresja bez bólu (0–2/10)", targetPaceLabel = "${formatPaceOrSec(z1PaceSec)}+ (Z1)",
                assessmentSummary = "Stopniowy powrót po urazie: najpierw marszobiegi i wzmocnienie stabilizacji z przerwami min. 48 h między sesjami biegowymi, bez zbiegów i bez akcentów szybkościowych. Zwiększaj objętość tylko przy braku bólu w trakcie i następnego ranka.$vo2Note",
                gearAdvice = "Buty z wysoką amortyzacją i dobrą stabilizacją, płaska równa nawierzchnia (unikaj pochyłych poboczy i kamienistych zbiegów), guma oporowa mini-band oraz wałek piankowy.",
                weeks = weeks
            )
        }

        // 6. RACE / DISTANCE PREPARATION
        val safeDist = input.distanceKm.coerceIn(3.0, 300.0)
        val safeDistLabel = input.distanceLabel.ifBlank { "$safeDist km" }
        val safeWeeks = input.weeksCount.coerceIn(4, 24)
        val safeDays = input.daysPerWeek.coerceIn(3, 6)
        val targetElev = when {
            (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) && (input.targetElevationM ?: 0) > 0 -> input.targetElevationM
            surface == PlanSurface.TRAIL -> (safeDist * 35).roundToInt()
            surface == PlanSurface.MIXED -> (safeDist * 14).roundToInt()
            else -> null
        }

        val predictedSec = (bestEffort.sec * (safeDist / bestEffort.distKm).pow(RunnerMath.riegelK(safeDist))).roundToInt()
        val trailTimePenalty = if (targetElev != null) ((targetElev / 100.0) * 320.0).roundToInt() else 0
        val predictedEffectiveSec = predictedSec + trailTimePenalty
        val parsedTargetSec = input.targetTimeStr?.trim()?.takeIf { it.isNotEmpty() }?.let { RunnerMath.timeStringToSeconds(it) } ?: 0
        val effectiveGoalSec = if (parsedTargetSec > 300) parsedTargetSec else predictedEffectiveSec
        val targetPaceSec = (effectiveGoalSec / safeDist).roundToInt()

        val z2PaceSec = max(easyPaceSec - 10, (targetPaceSec * if (safeDist <= 10) 1.24 else 1.15).roundToInt()).toDouble()
        val thresholdPaceSec = max(210, (predictedSec / bestEffort.distKm).roundToInt() + if (safeDist > 15) -5 else 8).toDouble()
        val intervalPaceSec = max(190.0, thresholdPaceSec - 24.0)
        val racePaceSec = targetPaceSec.toDouble()

        val deltaRatio = if (parsedTargetSec > 300) parsedTargetSec.toDouble() / max(1, predictedEffectiveSec) else 1.0
        val paceVerdict = if (parsedTargetSec > 300) {
            when {
                deltaRatio < 0.88 -> "Ambitny cel (${RunnerMath.secondsToTimeString(parsedTargetSec)} vs prognoza ${RunnerMath.secondsToTimeString(predictedEffectiveSec)}). Wymaga sumiennej realizacji bazy i akcentów bez pomijania regeneracji."
                deltaRatio <= 1.04 -> "Bardzo realistyczny cel (${RunnerMath.secondsToTimeString(parsedTargetSec)} — blisko aktualnej prognozy ${RunnerMath.secondsToTimeString(predictedEffectiveSec)})."
                else -> "Komfortowy cel (${RunnerMath.secondsToTimeString(parsedTargetSec)} przy prognozie ${RunnerMath.secondsToTimeString(predictedEffectiveSec)}) — spokojna kontrola tempa zapewni bezpieczny finisz."
            }
        } else {
            "Szacowany czas na bazie Twojej dyspozycji: ok. ${RunnerMath.secondsToTimeString(predictedEffectiveSec)} (${formatPaceOrSec(racePaceSec)})."
        }

        val gearAdvice = when (surface) {
            PlanSurface.MIXED -> "Buty hybrydowe (gravel/door-to-trail) lub rotacja dwóch par: asfaltowej na akcenty tempowe i trailowej na leśne wybiegania${if ((targetElev ?: 0) >= 600) ", lekka kamizelka z softflaskiem" else ""}."
            PlanSurface.TRAIL -> "Buty trailowe z agresywnym bieżnikiem (4–5 mm), kamizelka biegowa z softflaskami${if ((targetElev ?: 0) >= 1000) ", kije trekkingowe na strome podejścia" else ""} oraz lekka wiatrówka na grzbiety."
            PlanSurface.ROAD -> "Buty asfaltowe treningowe na co dzień${if (safeDist >= 21) " + para z większą amortyzacją lub startowa na długie tempa" else ""}, lekkie skarpety techniczne i pas/żel na biegi powyżej 75 min."
        }

        val minSafeStart = max(safeDays * 5.0, min(safeDist * 1.4, 22.0))
        val desiredPeak = when {
            safeDist <= 5 -> max(28.0, safeDays * 8.0)
            safeDist <= 10 -> max(36.0, safeDays * 9.5)
            safeDist <= 22 -> max(48.0, safeDays * 12.0)
            else -> max(62.0, safeDays * 14.5)
        }
        val startWeeklyKm = roundHalfKm(if (recentWeekly > 10) max(minSafeStart, min(desiredPeak * 0.8, recentWeekly * 1.05)) else minSafeStart)
        val peakWeeklyKm = roundHalfKm(max(startWeeklyKm * 1.28, desiredPeak))
        val dayNames = WEEKDAY_SCHEDULES[safeDays] ?: WEEKDAY_SCHEDULES[4]!!

        val weeks = (1..safeWeeks).map { w ->
            val progress = if (safeWeeks > 1) (w - 1).toDouble() / (safeWeeks - 1) else 1.0
            val isTaper = w == safeWeeks || (safeWeeks >= 8 && w == safeWeeks - 1 && safeDist >= 21)
            val isRecovery = !isTaper && w > 1 && w < safeWeeks && w % 4 == 0
            val isEvenWeek = w % 2 == 0

            val phaseName = when {
                isTaper -> "Tapering i świeżość startowa"
                progress >= 0.62 -> "Specyfika startowa"
                progress >= 0.30 -> when (surface) {
                    PlanSurface.TRAIL -> "Siła biegowa i przewyższenia"
                    PlanSurface.MIXED -> "Próg tempowy + siła w terenie"
                    PlanSurface.ROAD -> "Rozbudowa i próg"
                }
                else -> "Baza tlenowa i adaptacja"
            }

            var weekFactor = 0.72 + progress * 0.28
            if (isRecovery) weekFactor *= 0.78
            if (isTaper) weekFactor = if (w == safeWeeks) 0.55 else 0.72
            val targetWeekKm = roundHalfKm(startWeeklyKm + (peakWeeklyKm - startWeeklyKm) * min(1.0, weekFactor))

            val maxLongCap = when { safeDist <= 5 -> 14.0; safeDist <= 10 -> 18.0; safeDist <= 22 -> 24.0; else -> 33.0 }
            var longKm = roundHalfKm(min(maxLongCap, targetWeekKm * if (safeDist >= 21) 0.38 else 0.33))
            if (w == safeWeeks) longKm = roundHalfKm(safeDist)
            val remainingKm = max((safeDays - 1).toDouble(), targetWeekKm - longKm)
            val otherSlots = safeDays - 1

            val workouts = (0 until safeDays).map { slot ->
                val dayLabel = dayNames.getOrElse(slot) { "Dzień ${slot + 1}" }
                val wId = "w${w}_d${slot + 1}"
                val slotKm = roundHalfKm(remainingKm / otherSlots)

                when {
                    slot == safeDays - 1 -> if (w == safeWeeks) {
                        PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Start docelowy: $safeDistLabel",
                            detail = if (surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) {
                                "Dzień zawodów / testu ($safeDist km${if (targetElev != null) ", +$targetElev m" else ""}). Trzymaj równe tętno na początku, na trudniejszych fragmentach skracaj krok, pilnuj nawodnienia."
                            } else {
                                "Dzień startu ($safeDist km). Cel tempowy: ok. ${formatPaceOrSec(racePaceSec)} (równy bieg, bez zrywania pierwszego kilometra)."
                            },
                            zoneTag = "START", targetKm = safeDist, targetElevM = targetElev
                        )
                    } else {
                        val longElev = if ((surface == PlanSurface.TRAIL || surface == PlanSurface.MIXED) && targetElev != null) {
                            min(targetElev * 0.75, max(if (surface == PlanSurface.MIXED) 100.0 else 180.0, (targetElev.toDouble() / safeWeeks) * (1.1 + progress))).roundToInt()
                        } else null
                        val longTitle = when (surface) {
                            PlanSurface.TRAIL -> "Długie wybieganie w terenie"
                            PlanSurface.MIXED -> if (isEvenWeek) "Długie wybieganie (Trail / Szuter)" else "Długie wybieganie (Asfalt / Szuter)"
                            PlanSurface.ROAD -> "Długie wybieganie (Long Run)"
                        }
                        val longDetail = when {
                            surface == PlanSurface.TRAIL -> "Czas na nogach w Z2 ($z2Hr). Ćwicz jedzenie/picie w ruchu, sprawne zbiegi oraz podchodzenie na stromych ściankach."
                            surface == PlanSurface.MIXED && isEvenWeek -> "Bieg tlenowy po zróżnicowanej nawierzchni w Z2 ($z2Hr) — budujesz wytrzymałość zarówno pod twarde odcinki, jak i leśne ścieżki."
                            progress >= 0.6 && safeDist >= 21 -> "Pierwsze ${roundHalfKm(longKm * 0.7)} km w Z2 (${formatPaceOrSec(z2PaceSec)}), ostatnie ${roundHalfKm(longKm * 0.3)} km w tempie startowym (${formatPaceOrSec(racePaceSec)})."
                            else -> "Spokojny ciągły bieg tlenowy w Z2 ($z2Hr), tempo ok. ${formatPaceOrSec(z2PaceSec)}."
                        }
                        PlannedWorkout(id = wId, dayLabel = dayLabel, title = longTitle, detail = longDetail, zoneTag = "Z2 Long", targetKm = longKm, targetElevM = longElev)
                    }
                    slot == 0 && !isRecovery && w != safeWeeks -> when {
                        surface == PlanSurface.TRAIL || (surface == PlanSurface.MIXED && isEvenWeek) -> {
                            val reps = min(10, 5 + w / 2)
                            PlannedWorkout(
                                id = wId, dayLabel = dayLabel,
                                title = "${if (surface == PlanSurface.MIXED) "Trail: " else ""}${if (progress < 0.4) "Siła biegowa: Podbiegi" else "Podbiegi progowe w terenie"}",
                                detail = "Rozgrzewka 15 min Z1/Z2 + $reps × 60–90 s żwawego podbiegu w Z4 ($z4Hr), powrót truchtem + schłodzenie.",
                                zoneTag = "Z4 Podbiegi", targetKm = slotKm, targetElevM = reps * if (surface == PlanSurface.MIXED) 22 else 30
                            )
                        }
                        progress < 0.35 -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = "${if (surface == PlanSurface.MIXED) "Asfalt: " else ""}Bieg spokojny + Rytmy 6×100 m",
                            detail = "${roundHalfKm(slotKm * 0.85)} km w Z2 (${formatPaceOrSec(z2PaceSec)}), na koniec 6 żwawych przebieżek 100 m na pełnym wypoczynku.",
                            zoneTag = "Z2 + Rytmy", targetKm = slotKm
                        )
                        else -> {
                            val reps = if (safeDist <= 10) 6 else 5
                            val repDist = if (safeDist <= 5) "600 m" else "1000 m"
                            PlannedWorkout(
                                id = wId, dayLabel = dayLabel,
                                title = "${if (surface == PlanSurface.MIXED) "Asfalt: " else ""}Interwały VO2max ($reps × $repDist)",
                                detail = "2 km rozgrzewki + $reps × $repDist w tempie ${formatPaceOrSec(intervalPaceSec)} (Z5: $z5Hr) na przerwie 2–2:30 min truchtu + 1,5 km schłodzenia.",
                                zoneTag = "Z5 Interwał", targetKm = slotKm
                            )
                        }
                    }
                    (slot == 2 || (safeDays == 3 && slot == 1)) && !isRecovery -> when {
                        w == safeWeeks -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel, title = "Rozruch przedstartowy + 4 przebieżki",
                            detail = "Krótki luźny trucht w Z1/Z2 ($z2Hr) + 4 lekkie przyspieszenia po 15 s dla pobudzenia nóg.",
                            zoneTag = "Z1/Z2 Rozruch", targetKm = min(6.0, slotKm)
                        )
                        surface == PlanSurface.TRAIL || (surface == PlanSurface.MIXED && !isEvenWeek) -> PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = if (surface == PlanSurface.MIXED) "Fartlek szutrowo-terenowy Z2–Z4" else "Fartlek terenowy Z2–Z4",
                            detail = "Bieg po pofałdowanej ścieżce: co 6–8 min włączaj 2–3 min mocniejszego odcinka w Z3/Z4 ($z3Hr), pod górę utrzymuj równą kadencję.",
                            zoneTag = "Z3/Z4 Fartlek", targetKm = slotKm,
                            targetElevM = if (targetElev != null) (slotKm * if (surface == PlanSurface.MIXED) 14 else 25).roundToInt() else null
                        )
                        else -> {
                            val tempoBlock = roundHalfKm(max(3.0, slotKm * 0.55))
                            PlannedWorkout(
                                id = wId, dayLabel = dayLabel,
                                title = "${if (surface == PlanSurface.MIXED) "Asfalt: " else ""}Bieg progowy ($tempoBlock km)",
                                detail = "2 km rozgrzewki + $tempoBlock km ciągłego biegu progowego w tempie ${formatPaceOrSec(thresholdPaceSec)} (Z4: $z4Hr) + 1,5 km schłodzenia.",
                                zoneTag = "Z4 Próg", targetKm = slotKm
                            )
                        }
                    }
                    else -> {
                        val mixedTrailEasy = surface == PlanSurface.MIXED && slot % 2 == 1
                        PlannedWorkout(
                            id = wId, dayLabel = dayLabel,
                            title = when {
                                isRecovery -> "Spokojny bieg regeneracyjny"
                                mixedTrailEasy -> "Bieg tlenowy w terenie (Z2)"
                                else -> "Bieg tlenowy Easy (Z2)"
                            },
                            detail = if (surface == PlanSurface.TRAIL || mixedTrailEasy) {
                                "Swobodny bieg w terenie na samopoczucie w Z2 ($z2Hr) — budowanie bazy bez presji na tempo."
                            } else {
                                "Komfortowy bieg konwersacyjny w tempie ok. ${formatPaceOrSec(z2PaceSec)} (Z2: $z2Hr)."
                            },
                            zoneTag = "Z2 Easy", targetKm = slotKm,
                            targetElevM = if (surface == PlanSurface.TRAIL) (slotKm * 12).roundToInt() else if (mixedTrailEasy) (slotKm * 8).roundToInt() else null
                        )
                    }
                }
            }
            val totalKm = (workouts.sumOf { it.targetKm ?: 0.0 } * 10.0).roundToInt() / 10.0
            PlannedWeek(w, phaseName, isRecoveryWeek = isRecovery, totalKm = totalKm, totalElevM = sumWeekElevation(workouts), workouts = workouts)
        }

        return LocalTrainingPlan(
            id = planId, createdAt = createdAt, goalType = PlanGoalType.RACE.wire, surface = surface.wire,
            distanceKm = safeDist, distanceLabel = safeDistLabel, weeksCount = safeWeeks, daysPerWeek = safeDays,
            targetTimeStr = if (parsedTargetSec > 300) RunnerMath.secondsToTimeString(parsedTargetSec) else "Optymalny wynik",
            targetPaceLabel = formatPaceOrSec(racePaceSec), targetElevationM = targetElev,
            assessmentSummary = "$paceVerdict$vo2Note", gearAdvice = gearAdvice, weeks = weeks
        )
    }
}
