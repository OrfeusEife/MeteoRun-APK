package com.example.domain

import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RunalyzeMetrics(
    val effectiveVo2max: Double? = null,
    val vo2maxLow: Double? = null,
    val vo2maxHigh: Double? = null,
    val vo2maxFromHr: Boolean = false,
    val historyDays: Int = 0,
    val hasEnoughHistory: Boolean = false,
    val marathonShapePct: Int = 0,
    val atl: Int = 0,
    val maxAtl: Int = 0,
    val atlPct: Int = 0,
    val ctl: Int = 0,
    val maxCtl: Int = 0,
    val ctlPct: Int = 0,
    val atlDelta7: Int = 0,
    val ctlDelta7: Int = 0,
    val tsb: Int = 0,
    val tsbPct: Int = 0,
    val acRatio: Double = 0.0,
    val acStatus: String = "none", // under, optimal, high, none
    val easyTrimpForTsbZero: Int = 0,
    val easyTrimpAcMin: Int = 0,
    val easyTrimpAcMax: Int = 0,
    val monotonyPct: Int = 0,
    val trainingStrain: Int = 0,
    val last7TrimpSum: Int = 0,
    val hasHrRunsCount: Int = 0,
    val totalRunsWithTrimp: Int = 0
)

data class RunalyzeTrendPoint(
    val dateStr: String,
    val shortDate: String,
    val atl: Double,
    val ctl: Double,
    val tsb: Double,
    val dayTrimp: Int,
    val vo2max: Double?
)

enum class TrainingModelId { NONE, BASE, POLARIZED, PYRAMIDAL, SWEETSPOT, HIIT, MIXED }

data class WeeklyTrainingModel(
    val id: TrainingModelId,
    val label: String,
    val description: String,
    val lowPct: Int,
    val modPct: Int,
    val highPct: Int,
    val lowMin: Int,
    val modMin: Int,
    val highMin: Int,
    val totalMin: Int,
    val totalKm: Double,
    val runsCount: Int,
    val usesHrData: Boolean,
    val usesHrSamples: Boolean
)

data class TrainingLoadSummary(
    val headline: String,
    val tone: String, // emerald, sky, amber, rose, neutral
    val metricsOverview: String,
    val advice: String
)

data class RaceVdot(val vdot: Double, val label: String)

object TrainingLoad {
    const val MIN_HISTORY_DAYS = 28
    private const val ALPHA_ATL = 2.0 / (7.0 + 1.0)
    private const val ALPHA_CTL = 2.0 / (42.0 + 1.0)

    fun calculateRunTrimp(run: RunnerRun, profile: RunnerProfile): Double {
        val km = run.km
        if (km <= 0.0) return 0.0
        val hrRest = profile.hrRest.coerceIn(35, 100)
        val hrMax = profile.hrMax.coerceIn(hrRest + 40, 225)
        val hrr = (hrMax - hrRest).toDouble()
        val k = if (profile.gender == "K") 1.67 else 1.92

        val easyPaceSec = RunnerMath.timeStringToSeconds(profile.easyPace.ifBlank { "05:30" }).takeIf { it > 0 } ?: 330
        val sec = if (run.sec > 0) run.sec else (km * easyPaceSec).roundToInt()
        val durMin = sec / 60.0
        if (durMin <= 0.0) return 0.0

        val samples = run.hrSamples
        if (!samples.isNullOrEmpty() && samples.size >= 2) {
            var total = 0.0
            for (i in 1 until samples.size) {
                val prev = samples[i - 1]
                val curr = samples[i]
                val dtMin = max(0.0, (curr.sec - prev.sec) / 60.0)
                if (dtMin <= 0.0 || dtMin > 15.0) continue
                val avgSegHr = (prev.hr + curr.hr) / 2.0
                val dHr = ((avgSegHr - hrRest) / hrr).coerceIn(0.05, 1.05)
                total += dtMin * dHr * 0.64 * exp(k * dHr)
            }
            if (total > 1.0) return total
        }

        val avgHr = run.avgHr
        val dHr = if (avgHr != null && avgHr > hrRest + 5) {
            ((avgHr - hrRest) / hrr).coerceIn(0.12, 1.05)
        } else {
            val baseByType = when (run.type) {
                "race" -> 0.88
                "tempo" -> 0.79
                else -> 0.64
            }
            val paceSec = if (run.paceSec > 0) run.paceSec.toDouble() else sec / km
            val paceAdj = if (paceSec > 0) ((easyPaceSec - paceSec) / 240.0).coerceIn(-0.08, 0.12) else 0.0
            val rpeAdj = run.rpe?.let { (it - 5) * 0.025 } ?: 0.0
            (baseByType + paceAdj + rpeAdj).coerceIn(0.45, 0.96)
        }
        return durMin * dHr * 0.64 * exp(k * dHr)
    }

    private data class Vo2Estimate(val vo2: Double, val vo2Alt: Double, val hasRealHr: Boolean)

    private fun estimateSingleRunVo2(run: RunnerRun, hrRest: Int, hrMax: Int): Vo2Estimate? {
        val km = run.km
        val sec = run.sec
        if (km < 1.0 || sec <= 60) return null
        val tMin = sec / 60.0
        val v = (km * 1000.0) / tMin
        if (v < 80.0 || v > 450.0) return null
        val vo2Cost = -4.6 + 0.182258 * v + 0.000104 * v * v
        val avgHr = run.avgHr
        val hasRealHr = avgHr != null && avgHr > hrRest + 15 && hrMax > hrRest + 30

        val pctVo2max: Double
        var vo2Alt: Double? = null
        if (hasRealHr && avgHr != null) {
            val hrPct = (avgHr.toDouble() / hrMax).coerceIn(0.5, 1.02)
            pctVo2max = ((hrPct - 0.37182) / 0.6463).coerceIn(0.42, 1.0)
            val pctHrr = ((avgHr - hrRest).toDouble() / (hrMax - hrRest)).coerceIn(0.3, 1.0)
            vo2Alt = (vo2Cost - 3.5) / pctHrr + 3.5
        } else {
            pctVo2max = (0.8 + 0.1894393 * exp(-0.012778 * tMin) + 0.2989558 * exp(-0.1932605 * tMin))
                .coerceIn(0.5, 1.0)
        }
        val runVo2 = vo2Cost / pctVo2max
        if (runVo2 < 20.0 || runVo2 > 90.0) return null
        val alt = if (vo2Alt != null && vo2Alt in 20.0..90.0) vo2Alt else runVo2
        return Vo2Estimate(runVo2, alt, hasRealHr)
    }

    private fun noonMillis(date: Date): Long {
        val cal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun calculateRunalyzeAnalysis(
        runs: List<RunnerRun>,
        profile: RunnerProfile,
        trendDays: Int = 90
    ): Pair<RunalyzeMetrics, List<RunalyzeTrendPoint>> {
        val hrRest = profile.hrRest.coerceIn(35, 100)
        val hrMax = profile.hrMax.coerceIn(hrRest + 40, 225)
        val todayMs = noonMillis(Date())
        val todayStr = RunnerMath.localDateStr(Date(todayMs))

        val dailyTrimpMap = mutableMapOf<String, Double>()
        val dailyVo2Map = mutableMapOf<String, Pair<Double, Double>>()

        var earliestMs = todayMs - max(90, trendDays) * 86400000L
        var hasHrRunsCount = 0
        var totalRunsWithTrimp = 0

        var vo2WeightedSum = 0.0
        var vo2AltWeightedSum = 0.0
        var vo2WeightTotal = 0.0
        var firstRunMs = Long.MAX_VALUE
        var kmLast42Days = 0.0
        var longestRunLast70Days = 0.0

        for (r in runs) {
            if (r.km <= 0.0) continue
            val rd = RunnerMath.parseRunDate(r.date) ?: continue
            val runDateStr = RunnerMath.localDateStr(rd)
            val runMs = noonMillis(rd)
            if (runMs > todayMs + 86400000L) continue

            if (runMs < firstRunMs) firstRunMs = runMs

            val trimp = calculateRunTrimp(r, profile)
            if (trimp > 0.0) {
                dailyTrimpMap[runDateStr] = (dailyTrimpMap[runDateStr] ?: 0.0) + trimp
                totalRunsWithTrimp++
                if ((r.avgHr ?: 0) > 30) hasHrRunsCount++
                if (runMs < earliestMs) earliestMs = runMs
            }

            val ageDays = max(0.0, (todayMs - runMs) / 86400000.0)
            if (ageDays <= 42.0) kmLast42Days += r.km
            if (ageDays <= 70.0 && r.km > longestRunLast70Days) longestRunLast70Days = r.km

            val vo2Est = estimateSingleRunVo2(r, hrRest, hrMax)
            if (vo2Est != null) {
                val recencyWeight = exp(-ageDays / 35.0)
                val qualityWeight = if (vo2Est.hasRealHr) 1.5 else if (r.type == "race") 1.3 else 0.7
                val w = recencyWeight * qualityWeight
                vo2WeightedSum += vo2Est.vo2 * w
                vo2AltWeightedSum += vo2Est.vo2Alt * w
                vo2WeightTotal += w

                val cur = dailyVo2Map[runDateStr] ?: (0.0 to 0.0)
                dailyVo2Map[runDateStr] = (cur.first + vo2Est.vo2 * qualityWeight) to (cur.second + qualityWeight)
            }
        }

        var atl = 0.0
        var ctl = 0.0
        var maxAtl = 0.0
        var maxCtl = 0.0
        val last7DailyTrimps = mutableListOf<Double>()
        val fullSeries = mutableListOf<RunalyzeTrendPoint>()

        val cursor = Calendar.getInstance().apply {
            timeInMillis = earliestMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var ewmaVo2: Double? = null

        while (cursor.timeInMillis <= todayMs + 1000L) {
            val key = RunnerMath.localDateStr(cursor.time)
            val dayTrimp = dailyTrimpMap[key] ?: 0.0
            atl = atl * (1.0 - ALPHA_ATL) + dayTrimp * ALPHA_ATL
            ctl = ctl * (1.0 - ALPHA_CTL) + dayTrimp * ALPHA_CTL
            if (atl > maxAtl) maxAtl = atl
            if (ctl > maxCtl) maxCtl = ctl

            val vo2Day = dailyVo2Map[key]
            if (vo2Day != null && vo2Day.second > 0.0) {
                val dayVal = vo2Day.first / vo2Day.second
                ewmaVo2 = if (ewmaVo2 == null) dayVal else ewmaVo2 * 0.8 + dayVal * 0.2
            }

            val daysFromToday = ((todayMs - cursor.timeInMillis) / 86400000.0).roundToInt()
            if (daysFromToday in 0 until 7) {
                last7DailyTrimps.add(dayTrimp)
            }
            if (daysFromToday in 0 until trendDays) {
                val dd = String.format(Locale.US, "%02d", cursor.get(Calendar.DAY_OF_MONTH))
                val mm = String.format(Locale.US, "%02d", cursor.get(Calendar.MONTH) + 1)
                fullSeries.add(
                    RunalyzeTrendPoint(
                        dateStr = key,
                        shortDate = "$dd.$mm",
                        atl = (atl * 10.0).roundToInt() / 10.0,
                        ctl = (ctl * 10.0).roundToInt() / 10.0,
                        tsb = ((ctl - atl) * 10.0).roundToInt() / 10.0,
                        dayTrimp = dayTrimp.roundToInt(),
                        vo2max = ewmaVo2?.let { (it * 100.0).roundToInt() / 100.0 }
                    )
                )
            }
            if (key == todayStr) break
            cursor.add(Calendar.DAY_OF_MONTH, 1)
        }

        while (last7DailyTrimps.size < 7) last7DailyTrimps.add(0, 0.0)

        val atlRounded = atl.roundToInt()
        val ctlRounded = ctl.roundToInt()
        val maxAtlRounded = maxAtl.roundToInt()
        val maxCtlRounded = maxCtl.roundToInt()

        val lastPt = fullSeries.lastOrNull()
        val prev7Pt = fullSeries.getOrNull(max(0, fullSeries.size - 8))
        val atlDelta7 = if (lastPt != null && prev7Pt != null) (lastPt.atl - prev7Pt.atl).roundToInt() else 0
        val ctlDelta7 = if (lastPt != null && prev7Pt != null) (lastPt.ctl - prev7Pt.ctl).roundToInt() else 0

        val atlPct = if (maxAtl > 0.5) min(100, ((atl / maxAtl) * 100.0).roundToInt()) else 0
        val ctlPct = if (maxCtl > 0.5) min(100, ((ctl / maxCtl) * 100.0).roundToInt()) else 0

        val tsb = (ctl - atl).roundToInt()
        val tsbPct = if (ctl > 0.5) (((ctl - atl) / ctl) * 100.0).roundToInt() else 0
        val acRatio = if (ctl > 0.5) ((atl / ctl) * 100.0).roundToInt() / 100.0 else 0.0
        val acStatus = when {
            ctl < 1.0 -> "none"
            acRatio < 0.8 -> "under"
            acRatio <= 1.3 -> "optimal"
            else -> "high"
        }

        val rawTsbZero = ((1.0 - ALPHA_CTL) * ctl - (1.0 - ALPHA_ATL) * atl) / (ALPHA_ATL - ALPHA_CTL)
        val rawAcMin = (0.8 * (1.0 - ALPHA_CTL) * ctl - (1.0 - ALPHA_ATL) * atl) / (ALPHA_ATL - 0.8 * ALPHA_CTL)
        val rawAcMax = (1.3 * (1.0 - ALPHA_CTL) * ctl - (1.0 - ALPHA_ATL) * atl) / (ALPHA_ATL - 1.3 * ALPHA_CTL)

        val easyTrimpForTsbZero = max(0, rawTsbZero.roundToInt())
        val easyTrimpAcMin = max(0, rawAcMin.roundToInt())
        val easyTrimpAcMax = max(easyTrimpAcMin, rawAcMax.roundToInt())

        val last7TrimpSum = last7DailyTrimps.sum()
        val avg7 = last7TrimpSum / 7.0
        val variance7 = last7DailyTrimps.sumOf { (it - avg7) * (it - avg7) } / 7.0
        val sd7 = sqrt(variance7)
        val monotonyDec = when {
            last7TrimpSum <= 0.0 -> 0.0
            sd7 > 0.001 -> min(3.0, avg7 / sd7)
            else -> 2.5
        }
        val monotonyPct = (monotonyDec * 100.0).roundToInt()
        val trainingStrain = (last7TrimpSum * monotonyDec).roundToInt()

        val effectiveVo2max = if (vo2WeightTotal > 0) ((vo2WeightedSum / vo2WeightTotal) * 100.0).roundToInt() / 100.0 else null
        val vo2Mean = if (vo2WeightTotal > 0) vo2WeightedSum / vo2WeightTotal else null
        val vo2AltMean = if (vo2WeightTotal > 0) vo2AltWeightedSum / vo2WeightTotal else null
        val vo2maxLow = if (vo2Mean != null && vo2AltMean != null) (min(vo2Mean, vo2AltMean) * 100.0).roundToInt() / 100.0 else null
        val vo2maxHigh = if (vo2Mean != null && vo2AltMean != null) (max(vo2Mean, vo2AltMean) * 100.0).roundToInt() / 100.0 else null
        val historyDays = if (firstRunMs < Long.MAX_VALUE) max(0, ((todayMs - firstRunMs) / 86400000.0).roundToInt()) else 0

        val vo2Ref = effectiveVo2max ?: 45.0
        val targetWeeklyKm = (vo2Ref * 1.4).coerceIn(40.0, 110.0)
        val weeklyKm42Avg = kmLast42Days / 6.0
        val mileageFactor = min(1.0, weeklyKm42Avg / targetWeeklyKm)
        val longRunFactor = min(1.0, longestRunLast70Days / 32.0)
        val marathonShapePct = if (kmLast42Days > 0) min(100, ((0.67 * mileageFactor + 0.33 * longRunFactor) * 100.0).roundToInt()) else 0

        return RunalyzeMetrics(
            effectiveVo2max = effectiveVo2max,
            vo2maxLow = vo2maxLow,
            vo2maxHigh = vo2maxHigh,
            vo2maxFromHr = hasHrRunsCount > 0,
            historyDays = historyDays,
            hasEnoughHistory = historyDays >= MIN_HISTORY_DAYS,
            marathonShapePct = marathonShapePct,
            atl = atlRounded,
            maxAtl = maxAtlRounded,
            atlPct = atlPct,
            ctl = ctlRounded,
            maxCtl = maxCtlRounded,
            ctlPct = ctlPct,
            atlDelta7 = atlDelta7,
            ctlDelta7 = ctlDelta7,
            tsb = tsb,
            tsbPct = tsbPct,
            acRatio = acRatio,
            acStatus = acStatus,
            easyTrimpForTsbZero = easyTrimpForTsbZero,
            easyTrimpAcMin = easyTrimpAcMin,
            easyTrimpAcMax = easyTrimpAcMax,
            monotonyPct = monotonyPct,
            trainingStrain = trainingStrain,
            last7TrimpSum = last7TrimpSum.roundToInt(),
            hasHrRunsCount = hasHrRunsCount,
            totalRunsWithTrimp = totalRunsWithTrimp
        ) to fullSeries
    }

    fun getRaceVdot(runs: List<RunnerRun>, records: RunnerRecords?): RaceVdot? {
        val candidates = mutableListOf<RaceVdot>()
        val nowMs = System.currentTimeMillis()
        for (r in runs) {
            if (r.type != "race") continue
            val sec = if (r.sec > 0) r.sec else RunnerMath.timeStringToSeconds(r.timeStr)
            val rd = RunnerMath.parseRunDate(r.date) ?: continue
            if (r.km <= 0.0 || sec <= 0 || nowMs - rd.time > 365L * 86400000L) continue
            val v = RunnerMath.vdotFromRace(r.km, sec)
            if (v != null) candidates.add(RaceVdot(v, "start ${(r.km * 10.0).roundToInt() / 10.0} km ${RunnerMath.secondsToTimeString(sec)}"))
        }
        if (records != null) {
            listOf(
                Triple(records.d5k, 5.0, "5 km"),
                Triple(records.d10k, 10.0, "10 km"),
                Triple(records.d21k, 21.097, "półmaraton"),
                Triple(records.d42k, 42.195, "maraton")
            ).forEach { (str, d, name) ->
                val sec = RunnerMath.timeStringToSeconds(str)
                if (sec > 0) {
                    val v = RunnerMath.vdotFromRace(d, sec)
                    if (v != null) candidates.add(RaceVdot(v, "rekord: $name $str"))
                }
            }
        }
        return candidates.maxByOrNull { it.vdot }
    }

    fun calculateWeeklyTrainingModel(
        runs: List<RunnerRun>,
        profile: RunnerProfile,
        windowDays: Int = 7
    ): WeeklyTrainingModel {
        val hrRest = profile.hrRest.coerceIn(35, 100)
        val hrMax = profile.hrMax.coerceIn(hrRest + 40, 225)
        val defaultZones = RunnerMath.calculateDefaultHrZones(hrRest, hrMax)
        val customList = profile.customHrZones?.takeIf { it.size == 5 }
        val z3Min = (customList?.firstOrNull { it.id == "Z3" } ?: defaultZones[2]).hrMin
        val z5Min = (customList?.firstOrNull { it.id == "Z5" } ?: defaultZones[4]).hrMin

        val easyPaceSec = RunnerMath.timeStringToSeconds(profile.easyPace.ifBlank { "05:30" }).takeIf { it > 0 } ?: 330
        val todayMs = noonMillis(Date())

        var lowMin = 0.0
        var modMin = 0.0
        var highMin = 0.0
        var totalKm = 0.0
        var runsCount = 0
        var usesHrData = false
        var usesHrSamples = false

        for (r in runs) {
            if (r.km <= 0.0) continue
            val rd = RunnerMath.parseRunDate(r.date) ?: continue
            val runMs = noonMillis(rd)
            val daysFromToday = ((todayMs - runMs) / 86400000.0).roundToInt()
            if (daysFromToday < 0 || daysFromToday >= windowDays) continue

            runsCount++
            totalKm += r.km
            val sec = if (r.sec > 0) r.sec else (r.km * easyPaceSec).roundToInt()
            val durMin = max(1.0, sec / 60.0)

            val samples = r.hrSamples
            if (!samples.isNullOrEmpty() && samples.size >= 2) {
                var sLow = 0.0
                var sMod = 0.0
                var sHigh = 0.0
                for (i in 1 until samples.size) {
                    val prev = samples[i - 1]
                    val curr = samples[i]
                    val dtMin = max(0.0, (curr.sec - prev.sec) / 60.0)
                    if (dtMin <= 0.0 || dtMin > 15.0) continue
                    val hr = (prev.hr + curr.hr) / 2.0
                    when {
                        hr < z3Min -> sLow += dtMin
                        hr < z5Min -> sMod += dtMin
                        else -> sHigh += dtMin
                    }
                }
                if (sLow + sMod + sHigh > 1.0) {
                    usesHrData = true
                    usesHrSamples = true
                    lowMin += sLow
                    modMin += sMod
                    highMin += sHigh
                    continue
                }
            }

            val avgHr = r.avgHr
            if (avgHr != null && avgHr > hrRest + 5) {
                usesHrData = true
                when {
                    avgHr < z3Min -> lowMin += durMin
                    avgHr < z5Min -> if (r.type == "tempo") {
                        lowMin += durMin * 0.2
                        modMin += durMin * 0.8
                    } else modMin += durMin
                    else -> {
                        lowMin += durMin * 0.15
                        modMin += durMin * 0.25
                        highMin += durMin * 0.6
                    }
                }
                continue
            }

            val paceSec = if (r.paceSec > 0) r.paceSec.toDouble() else sec / r.km
            when {
                r.type == "race" -> {
                    lowMin += durMin * 0.15
                    modMin += durMin * 0.45
                    highMin += durMin * 0.4
                }
                r.type == "tempo" -> {
                    lowMin += durMin * 0.25
                    modMin += durMin * 0.65
                    highMin += durMin * 0.1
                }
                paceSec > 0 && paceSec < easyPaceSec * 0.85 -> {
                    lowMin += durMin * 0.35
                    modMin += durMin * 0.55
                    highMin += durMin * 0.1
                }
                paceSec > 0 && paceSec < easyPaceSec * 0.93 -> {
                    lowMin += durMin * 0.65
                    modMin += durMin * 0.35
                }
                else -> lowMin += durMin
            }
        }

        val totalMin = lowMin + modMin + highMin
        if (runsCount == 0 || totalMin < 1.0) {
            return WeeklyTrainingModel(
                id = TrainingModelId.NONE,
                label = "Brak aktywności",
                description = "W ostatnich 7 dniach nie zapisano biegów — spokojny rozruch w Z2 pomoże odbudować rytm.",
                lowPct = 0, modPct = 0, highPct = 0,
                lowMin = 0, modMin = 0, highMin = 0,
                totalMin = 0, totalKm = 0.0, runsCount = 0,
                usesHrData = false, usesHrSamples = false
            )
        }

        var lowPct = ((lowMin / totalMin) * 100.0).roundToInt()
        var modPct = ((modMin / totalMin) * 100.0).roundToInt()
        var highPct = max(0, 100 - lowPct - modPct)
        if (lowPct + modPct > 100) {
            if (lowPct >= modPct) lowPct = 100 - modPct else modPct = 100 - lowPct
            highPct = 0
        }

        var id = TrainingModelId.MIXED
        var label = "Mieszany"
        var description = if (highPct >= 3) {
            "Równomierny podział czasu pomiędzy strefę tlenową, progową oraz odcinki wysokiej intensywności."
        } else {
            "Czas rozłożony między strefę tlenową (Z1–Z2) i środkową (Z3–Z4), bez pracy w Z5."
        }

        when {
            lowPct >= 86 && modPct <= 12 && highPct <= 5 -> {
                id = TrainingModelId.BASE
                label = "Baza tlenowa (Z1–Z2)"
                description = "Zdecydowana przewaga spokojnego biegania tlenowego. Wzmacnia wydolność bazową i przygotowuje aparat ruchu pod większą objętość."
            }
            lowPct >= 70 && highPct >= 10 && highPct >= modPct -> {
                id = TrainingModelId.POLARIZED
                label = "Spolaryzowany (80/20)"
                description = "Dużo lekkiego biegania w Z1–Z2 połączone z wyraźnymi bodźcami w Z5 i niewielką strefą środkową — mocny impuls dla VO2max."
            }
            lowPct >= 62 && modPct >= 10 && modPct >= highPct -> {
                id = TrainingModelId.PYRAMIDAL
                label = "Piramidalny"
                description = "Szeroka baza tlenowa w Z1–Z2 ($lowPct%) i solidna warstwa tempowa w Z3–Z4 ($modPct%)${
                    if (highPct >= 3) ", z niewielkim dodatkiem szybkości w Z5 ($highPct%)" else ", bez pracy w Z5"
                } — klasyczny, zrównoważony układ."
            }
            modPct >= 28 && modPct >= highPct -> {
                id = TrainingModelId.SWEETSPOT
                label = "Sweet Spot / Progowy"
                description = "Duży udział strefy Z3–Z4 (tempo maratońskie i próg). Skutecznie podnosi wytrzymałość tempową, ale kontroluj zmęczenie między akcentami."
            }
            highPct >= 22 || modPct + highPct >= 52 -> {
                id = TrainingModelId.HIIT
                label = "Wysokiej intensywności (HIIT)"
                description = "Duże zagęszczenie szybkich odcinków lub startów w tym tygodniu — zaplanuj 1–2 lekkie rozbiegania regeneracyjne w Z1–Z2."
            }
        }

        return WeeklyTrainingModel(
            id = id,
            label = label,
            description = description,
            lowPct = lowPct,
            modPct = modPct,
            highPct = highPct,
            lowMin = lowMin.roundToInt(),
            modMin = modMin.roundToInt(),
            highMin = highMin.roundToInt(),
            totalMin = totalMin.roundToInt(),
            totalKm = (totalKm * 10.0).roundToInt() / 10.0,
            runsCount = runsCount,
            usesHrData = usesHrData,
            usesHrSamples = usesHrSamples
        )
    }

    private fun formatSigned(n: Int): String = if (n > 0) "+$n" else n.toString()

    fun buildTrainingLoadSummary(metrics: RunalyzeMetrics, weeklyModel: WeeklyTrainingModel): TrainingLoadSummary {
        if (!metrics.hasEnoughHistory) {
            val days = metrics.historyDays
            return TrainingLoadSummary(
                headline = "Za mało danych na ocenę obciążenia",
                tone = "neutral",
                metricsOverview = "Masz $days ${if (days == 1) "dzień" else "dni"} historii treningów, a wiarygodna ocena wymaga co najmniej $MIN_HISTORY_DAYS. Wskaźniki ATL i CTL liczą się od zera, więc TSB i A:C byłyby teraz zawyżone i niczego nie mówiły o realnym przeciążeniu. Obciążenie z ostatnich 7 dni to ${metrics.atl} (wstępnie).",
                advice = if (weeklyModel.runsCount == 0) {
                    "Zacznij od 30–45 min spokojnego biegu w strefie Z2, aby łagodnie rozpocząć budowanie bazy."
                } else {
                    "Biegaj regularnie 2–3 razy w tygodniu, głównie spokojnie w Z2. Ocena obciążenia (A:C, TSB) pojawi się po 4 tygodniach historii."
                }
            )
        }

        val trimpRange = if (metrics.easyTrimpAcMax > 0) "${metrics.easyTrimpAcMin}–${metrics.easyTrimpAcMax} TRIMP" else null
        val (headline, tone) = when {
            metrics.ctl < 5 && metrics.atl < 5 -> "Budowanie podstawowej regularności" to "neutral"
            metrics.acStatus == "high" -> "Uwaga: gwałtowny skok obciążenia (A:C > 1,30)" to "rose"
            metrics.tsb < -15 -> "Faza dużego obciążenia (TSB mocno ujemne)" to "amber"
            metrics.tsb >= 5 && metrics.ctl >= 12 -> "Świeżość startowa i wysoka gotowość" to "emerald"
            metrics.acStatus == "under" -> "Faza regeneracji lub lżejszy tydzień" to "sky"
            else -> "Optymalny balans formy i obciążenia" to "emerald"
        }

        val ctlTrend = if (metrics.ctlDelta7 == 0) "bez zmian w 7 dni" else "${formatSigned(metrics.ctlDelta7)} w 7 dni"
        val atlTrend = if (metrics.atlDelta7 == 0) "bez zmian w 7 dni" else "${formatSigned(metrics.atlDelta7)} w 7 dni"
        val tsbStr = formatSigned(metrics.tsb)
        val tsbMeaning = when {
            metrics.tsb >= 8 -> "Dodatnie TSB ($tsbStr) oznacza wysoką świeżość — dobry moment na sprawdzian, zawody lub mocny akcent."
            metrics.tsb >= 0 -> "Lekko dodatnie TSB ($tsbStr) daje komfortową świeżość przy zachowaniu rytmu treningowego."
            metrics.tsb >= -12 -> "Umiarkowanie ujemne TSB ($tsbStr) to zdrowa strefa produktywnego budowania wytrzymałości."
            metrics.tsb >= -22 -> "Wyraźnie ujemne TSB ($tsbStr) pokazuje kumulację zmęczenia z ostatnich treningów."
            else -> "Głęboko ujemne TSB ($tsbStr) sygnalizuje wysokie obciążenie — potrzebujesz lżejszych dni na superkompensację."
        }
        val metricsOverview = "Wytrenowanie CTL wynosi ${metrics.ctl} ($ctlTrend, ${metrics.ctlPct}% Twojego szczytu), a zmęczenie z 7 dni ATL to ${metrics.atl} ($atlTrend). $tsbMeaning"

        val advice = when {
            weeklyModel.runsCount == 0 -> "Zacznij od 30–45 min spokojnego biegu w strefie Z2, aby łagodnie pobudzić ATL bez przeciążenia."
            metrics.acStatus == "high" -> "Zmęczenie (ATL) urosło zbyt szybko względem bazy CTL (A:C ${String.format(Locale.US, "%.2f", metrics.acRatio).replace('.', ',')}). ${if (trimpRange != null) "Przez 1–2 dni postaw na odpoczynek lub krótki bieg Z1–Z2 poniżej ${metrics.easyTrimpAcMax} TRIMP." else "Przez 1–2 dni postaw na odpoczynek lub bardzo lekki, krótki trucht w Z1."}"
            metrics.tsb < -18 -> "Zaplanuj 1–2 dni lekkiego rozbiegania${if (metrics.easyTrimpAcMin > 0) " w okolicach ${metrics.easyTrimpAcMin} TRIMP" else ""} lub dzień wolny, aby TSB wróciło bliżej zakresu -10…0."
            metrics.monotonyPct >= 200 -> "Wysoka monotonia (${metrics.monotonyPct}%) oznacza bardzo podobne treningi dzień po dniu — zróżnicuj długość lub tempo jednostek, żeby zmniejszyć ryzyko przeciążeń."
            metrics.tsb >= 6 && metrics.ctl >= 12 -> "Świeżość sprzyja mocniejszemu bodźcowi. Jeśli nie startujesz w tym tygodniu, utrzymaj rytm${if (trimpRange != null) " jednostkami w przedziale $trimpRange" else " spokojnymi jednostkami"}."
            metrics.acStatus == "under" -> "Wskaźnik A:C (${String.format(Locale.US, "%.2f", metrics.acRatio).replace('.', ',')}) jest poniżej 0,80 — jeśli nie jesteś w taperingu przed startem, dołóż spokojną jednostkę${if (trimpRange != null) " $trimpRange" else ""} w Z2."
            weeklyModel.id == TrainingModelId.SWEETSPOT || weeklyModel.id == TrainingModelId.HIIT -> "Tydzień miał sporo mocniejszej pracy (${weeklyModel.modPct + weeklyModel.highPct}% w Z3–Z5). Kolejne 1–2 biegi wykonaj spokojnie w Z2${if (trimpRange != null) " ($trimpRange)" else ""}, by utrwalić adaptację."
            else -> "Obciążenie mieści się w bezpiecznym zakresie A:C (0,80–1,30). ${if (trimpRange != null) "Kolejna jednostka ok. $trimpRange pozwoli dalej stabilnie budować CTL." else "Utrzymuj regularny rytm, aby stabilnie budować CTL."}"
        }
        return TrainingLoadSummary(headline, tone, metricsOverview, advice)
    }
}
