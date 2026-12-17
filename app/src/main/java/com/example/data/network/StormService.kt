package com.example.data.network

import com.example.model.ConvectiveStormTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object StormService {
    private val WMO_THUNDER_CODES = setOf(95, 96, 99)
    private val WMO_SHOWER_CODES = setOf(80, 81, 82, 85, 86)

    private data class StepEvalInput(
        val timeIso: String?,
        val wmoCode: Int?,
        val cape: Int,
        val cin: Int?,
        val liftedIndex: Double?,
        val lpi: Double?,
        val showersMm: Double,
        val precipMm: Double,
        val precipProbPct: Int?,
        val gustsKmh: Int,
        val dewPointC: Double?,
        val is15MinStep: Boolean = false
    )

    private data class StepEvalResult(
        val score: Int,
        val isDirectStorm: Boolean,
        val isUnlockedStorm: Boolean,
        val isCappedStep: Boolean,
        val isLowCapeDynamicStep: Boolean
    )

    private data class HourlyCtx(
        val cin: Int?,
        val li: Double?,
        val dew: Double?,
        val prob: Int?
    )

    private fun evaluateConvectiveStep(step: StepEvalInput): StepEvalResult {
        val isWmoThunder = step.wmoCode != null && step.wmoCode in WMO_THUNDER_CODES
        val isWmoShower = step.wmoCode != null && step.wmoCode in WMO_SHOWER_CODES
        val cinAbs = step.cin?.let { abs(it) }
        val effectiveShowers = if (step.is15MinStep) step.showersMm * 2.5 else step.showersMm
        val effectivePrecip = if (step.is15MinStep) step.precipMm * 2.5 else step.precipMm

        if (isWmoThunder) {
            return StepEvalResult(
                score = min(100, 88 + (if (step.cape >= 400) 6 else 0) + (if (step.gustsKmh >= 55) 6 else 0)),
                isDirectStorm = true,
                isUnlockedStorm = true,
                isCappedStep = false,
                isLowCapeDynamicStep = step.cape < 350
            )
        }

        var score = 0.0
        val lpi = step.lpi
        if (lpi != null && lpi.isFinite()) {
            score += when {
                lpi >= 20 -> 58
                lpi >= 10 -> 42
                lpi >= 4 -> 26
                lpi >= 1 -> 10
                else -> 0
            }
        }

        val capFactor = when {
            cinAbs == null -> 1.0
            cinAbs >= 160 -> 0.15
            cinAbs >= 90 -> 0.40
            cinAbs >= 45 -> 0.72
            else -> 1.0
        }

        score += when {
            step.cape >= 1600 -> (30 * capFactor).roundToInt()
            step.cape >= 900 -> (23 * capFactor).roundToInt()
            step.cape >= 400 -> (14 * capFactor).roundToInt()
            step.cape >= 150 -> (6 * capFactor).roundToInt()
            else -> 0
        }

        val li = step.liftedIndex
        if (li != null && li.isFinite()) {
            score += when {
                li <= -5 -> 18
                li <= -3 -> 13
                li <= -1 -> 7
                li >= 2 -> -12
                else -> 0
            }
        }

        val hasConvectiveShower = effectiveShowers >= 0.25 || isWmoShower
        val hasRainTrigger = effectivePrecip >= 0.4 && ((step.precipProbPct ?: 100) >= 35 || effectiveShowers > 0)
        score += when {
            effectiveShowers >= 2.0 -> 30
            effectiveShowers >= 0.5 || isWmoShower -> 22
            effectiveShowers >= 0.15 -> 12
            hasRainTrigger && (step.cape >= 250 || (li != null && li <= -1)) -> 12
            else -> 0
        }

        val dew = step.dewPointC
        if (dew != null && dew.isFinite()) {
            if (dew >= 15 && step.cape >= 300) score += 6
            else if (dew < 5 && step.cape >= 200) score -= 8
        }

        val hasDynamicSquall = step.gustsKmh >= 60 && (hasConvectiveShower || effectivePrecip >= 0.5 || (lpi != null && lpi >= 3))
        score += when {
            step.gustsKmh >= 70 && (hasConvectiveShower || effectivePrecip >= 0.4) -> 22
            hasDynamicSquall -> 14
            step.gustsKmh >= 50 && hasConvectiveShower -> 8
            else -> 0
        }

        val hasAnyTrigger = hasConvectiveShower || hasRainTrigger || (lpi != null && lpi >= 4) || hasDynamicSquall
        val isCappedByCin = step.cape >= 400 && cinAbs != null && cinAbs >= 80 && !hasConvectiveShower && (lpi ?: 0.0) < 5
        val isDryStableCap = step.cape >= 400 && !hasAnyTrigger

        if (!hasAnyTrigger) {
            score = min(score, if (isCappedByCin) 24.0 else 36.0)
        } else if (isCappedByCin) {
            score = min(score, 44.0)
        }

        val finalScore = max(0, min(100, score.roundToInt()))
        val isDirectStorm = lpi != null && lpi >= 12 && (hasConvectiveShower || step.cape >= 200)
        val isUnlockedStorm = finalScore >= 62 && hasAnyTrigger && !isCappedByCin &&
            (step.cape >= 300 || (lpi != null && lpi >= 6) || (step.gustsKmh >= 60 && effectiveShowers >= 0.6))
        val isLowCapeDynamicStep = step.cape < 350 && (isDirectStorm || isUnlockedStorm || (hasDynamicSquall && finalScore >= 45))

        return StepEvalResult(
            score = finalScore,
            isDirectStorm = isDirectStorm,
            isUnlockedStorm = isUnlockedStorm,
            isCappedStep = (isCappedByCin || isDryStableCap) && !isDirectStorm && !isUnlockedStorm,
            isLowCapeDynamicStep = isLowCapeDynamicStep
        )
    }

    private fun optNum(obj: JSONObject, key: String): Double? =
        if (obj.has(key) && !obj.isNull(key)) obj.optDouble(key).takeIf { it.isFinite() } else null

    private fun optArrNum(arr: JSONArray?, idx: Int): Double? {
        if (arr == null || idx !in 0 until arr.length() || arr.isNull(idx)) return null
        return arr.optDouble(idx).takeIf { it.isFinite() }
    }

    suspend fun fetchConvectiveStormTelemetry(lat: Double?, lon: Double?): ConvectiveStormTelemetry? = withContext(Dispatchers.IO) {
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return@withContext null
        try {
            val url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=weather_code,cape,convective_inhibition,lifted_index,lightning_potential,wind_gusts_10m,precipitation,showers,dew_point_2m" +
                    "&minutely_15=weather_code,cape,lightning_potential,precipitation,showers,wind_gusts_10m" +
                    "&hourly=weather_code,cape,convective_inhibition,lifted_index,lightning_potential,wind_gusts_10m,precipitation,showers,precipitation_probability,dew_point_2m" +
                    "&forecast_days=2&timezone=auto",
                lat,
                lon
            )
            val req = Request.Builder().url(url).build()
            val body = WeatherNetworkService.httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()
            } ?: return@withContext null

            val root = JSONObject(body)
            val nowMs = System.currentTimeMillis()
            val horizonMs = nowMs + 24 * 3600 * 1000L

            val cur = root.optJSONObject("current") ?: JSONObject()
            val curWmo = optNum(cur, "weather_code")?.toInt()
            val curCape = (optNum(cur, "cape") ?: 0.0).roundToInt()
            val curCin = optNum(cur, "convective_inhibition")?.let { abs(it).roundToInt() }
            val curLi = optNum(cur, "lifted_index")
            val curLpi = optNum(cur, "lightning_potential")
            val gustsNow = optNum(cur, "wind_gusts_10m")?.roundToInt()
            val precipNow = optNum(cur, "precipitation") ?: 0.0
            val showersNow = optNum(cur, "showers") ?: 0.0
            val dewNow = optNum(cur, "dew_point_2m")?.let { (it * 10.0).roundToInt() / 10.0 }
            val curTime = cur.optString("time").takeIf { it.isNotBlank() }

            val curEval = evaluateConvectiveStep(
                StepEvalInput(curTime, curWmo, curCape, curCin, curLi, curLpi, showersNow, precipNow, null, gustsNow ?: 0, dewNow)
            )

            var isStormNow = curEval.isDirectStorm
            var hasWmoStorm24h = curWmo != null && curWmo in WMO_THUNDER_CODES
            var hasUnlockedConvection24h = curEval.isUnlockedStorm
            var isLowCapeDynamic = curEval.isLowCapeDynamicStep
            var maxScore24h = curEval.score
            var maxCape24h = curCape
            var cinAtMaxCape = curCin
            var cinAtPeakScore = curCin
            var liftedIndexBest = curLi
            var maxLpi24h = curLpi
            var maxShowers24h = (showersNow * 10.0).roundToInt() / 10.0
            var maxGusts24h = gustsNow ?: 0
            var nextStormTimeIso: String? = if ((curEval.isDirectStorm || curEval.isUnlockedStorm) && curTime != null) curTime else null
            var sawCappedHighCape = curEval.isCappedStep

            val hourly = root.optJSONObject("hourly")
            val hTimes = hourly?.optJSONArray("time")
            val hCodes = hourly?.optJSONArray("weather_code")
            val hCapes = hourly?.optJSONArray("cape")
            val hCins = hourly?.optJSONArray("convective_inhibition")
            val hLis = hourly?.optJSONArray("lifted_index")
            val hLpis = hourly?.optJSONArray("lightning_potential")
            val hGusts = hourly?.optJSONArray("wind_gusts_10m")
            val hPrecip = hourly?.optJSONArray("precipitation")
            val hShowers = hourly?.optJSONArray("showers")
            val hProb = hourly?.optJSONArray("precipitation_probability")
            val hDew = hourly?.optJSONArray("dew_point_2m")

            val hourlyCtx = mutableMapOf<String, HourlyCtx>()
            if (hTimes != null) {
                for (i in 0 until hTimes.length()) {
                    val tStr = hTimes.optString(i)
                    if (tStr.length < 13) continue
                    hourlyCtx[tStr.substring(0, 13)] = HourlyCtx(
                        cin = optArrNum(hCins, i)?.let { abs(it).roundToInt() },
                        li = optArrNum(hLis, i),
                        dew = optArrNum(hDew, i),
                        prob = optArrNum(hProb, i)?.roundToInt()
                    )
                }
            }

            val m15 = root.optJSONObject("minutely_15")
            val mTimes = m15?.optJSONArray("time")
            val mCodes = m15?.optJSONArray("weather_code")
            val mCapes = m15?.optJSONArray("cape")
            val mLpis = m15?.optJSONArray("lightning_potential")
            val mPrecip = m15?.optJSONArray("precipitation")
            val mShowers = m15?.optJSONArray("showers")
            val mGusts = m15?.optJSONArray("wind_gusts_10m")

            if (mTimes != null) {
                for (i in 0 until mTimes.length()) {
                    val tStr = mTimes.optString(i)
                    val ts = RsoService.parsePlDateTime(tStr) ?: continue
                    if (ts < nowMs - 30 * 60 * 1000L || ts > horizonMs) continue
                    val code = optArrNum(mCodes, i)?.toInt()
                    val cape = (optArrNum(mCapes, i) ?: 0.0).roundToInt()
                    val lpi = optArrNum(mLpis, i)
                    val precip = optArrNum(mPrecip, i) ?: 0.0
                    val showers = optArrNum(mShowers, i) ?: 0.0
                    val gust = (optArrNum(mGusts, i) ?: 0.0).roundToInt()
                    val ctx = hourlyCtx[tStr.take(13)]

                    if (cape > maxCape24h) {
                        maxCape24h = cape
                        if (ctx?.cin != null) cinAtMaxCape = ctx.cin
                    }
                    if (lpi != null && (maxLpi24h == null || lpi > maxLpi24h)) {
                        maxLpi24h = (lpi * 10.0).roundToInt() / 10.0
                    }
                    if (gust > maxGusts24h) maxGusts24h = gust

                    val ev = evaluateConvectiveStep(
                        StepEvalInput(tStr, code, cape, ctx?.cin, ctx?.li, lpi, showers, precip, ctx?.prob, gust, ctx?.dew, is15MinStep = true)
                    )
                    if (ev.score > maxScore24h) {
                        maxScore24h = ev.score
                        if (ctx?.cin != null) cinAtPeakScore = ctx.cin
                    }
                    if (code != null && code in WMO_THUNDER_CODES) {
                        hasWmoStorm24h = true
                        if (abs(ts - nowMs) <= 45 * 60 * 1000L) isStormNow = true
                    }
                    if (ev.isDirectStorm && abs(ts - nowMs) <= 45 * 60 * 1000L) isStormNow = true
                    if (ev.isUnlockedStorm) hasUnlockedConvection24h = true
                    if (ev.isLowCapeDynamicStep) isLowCapeDynamic = true
                    if (ev.isCappedStep) sawCappedHighCape = true
                    if ((ev.isDirectStorm || ev.isUnlockedStorm) && nextStormTimeIso == null) nextStormTimeIso = tStr
                }
            }

            if (hTimes != null) {
                for (i in 0 until hTimes.length()) {
                    val tStr = hTimes.optString(i)
                    val ts = RsoService.parsePlDateTime(tStr) ?: continue
                    if (ts < nowMs - 60 * 60 * 1000L || ts > horizonMs) continue
                    val code = optArrNum(hCodes, i)?.toInt()
                    val cape = (optArrNum(hCapes, i) ?: 0.0).roundToInt()
                    val cin = optArrNum(hCins, i)?.let { abs(it).roundToInt() }
                    val li = optArrNum(hLis, i)
                    val lpi = optArrNum(hLpis, i)
                    val gust = (optArrNum(hGusts, i) ?: 0.0).roundToInt()
                    val precip = optArrNum(hPrecip, i) ?: 0.0
                    val showers = optArrNum(hShowers, i) ?: 0.0
                    val prob = optArrNum(hProb, i)?.roundToInt()
                    val dew = optArrNum(hDew, i)

                    if (cape > maxCape24h) {
                        maxCape24h = cape
                        cinAtMaxCape = cin
                    }
                    if (li != null && (liftedIndexBest == null || li < liftedIndexBest)) {
                        liftedIndexBest = (li * 10.0).roundToInt() / 10.0
                    }
                    if (lpi != null && (maxLpi24h == null || lpi > maxLpi24h)) {
                        maxLpi24h = (lpi * 10.0).roundToInt() / 10.0
                    }
                    if (showers > maxShowers24h) maxShowers24h = (showers * 10.0).roundToInt() / 10.0
                    if (gust > maxGusts24h) maxGusts24h = gust

                    val ev = evaluateConvectiveStep(
                        StepEvalInput(tStr, code, cape, cin, li, lpi, showers, precip, prob, gust, dew)
                    )
                    if (ev.score > maxScore24h) {
                        maxScore24h = ev.score
                        cinAtPeakScore = cin
                    }
                    if (code != null && code in WMO_THUNDER_CODES) hasWmoStorm24h = true
                    if (ev.isUnlockedStorm) hasUnlockedConvection24h = true
                    if (ev.isLowCapeDynamicStep) isLowCapeDynamic = true
                    if (ev.isCappedStep) sawCappedHighCape = true
                    if ((ev.isDirectStorm || ev.isUnlockedStorm) && nextStormTimeIso == null) nextStormTimeIso = tStr
                }
            }

            val cinAtPeak = cinAtPeakScore ?: cinAtMaxCape
            val isCapped = !isStormNow && !hasWmoStorm24h && !hasUnlockedConvection24h && maxCape24h >= 400 &&
                (sawCappedHighCape || (cinAtPeak != null && cinAtPeak >= 75) || maxShowers24h < 0.2)

            val convectiveRisk = when {
                isStormNow || hasWmoStorm24h || hasUnlockedConvection24h || maxScore24h >= 62 -> "high"
                maxScore24h >= 38 -> "moderate"
                else -> "low"
            }

            val verdictSummary = when {
                isStormNow -> if (isLowCapeDynamic) {
                    "Aktywna burza dynamiczna/frontowa mimo umiarkowanego lub niskiego CAPE."
                } else {
                    "Aktywne zjawiska burzowe (kod WMO / wyładowania w modelu konwekcyjnym)."
                }
                convectiveRisk == "high" -> if (isLowCapeDynamic) {
                    "Burza adwekcyjna / szkwałowa przy niskim CAPE ($maxCape24h J/kg) — silne porywy ($maxGusts24h km/h) i opad konwekcyjny."
                } else {
                    "Odblokowana konwekcja: energia CAPE ($maxCape24h J/kg)${if (liftedIndexBest != null) ", LI $liftedIndexBest" else ""} zbiega się z opadem konwekcyjnym ($maxShowers24h mm/h) i niskim hamowaniem CIN."
                }
                isCapped -> "Energia CAPE sięga $maxCape24h J/kg, ale konwekcja jest zablokowana (${if (cinAtPeak != null && cinAtPeak >= 50) "CIN $cinAtPeak J/kg, " else ""}brak opadu konwekcyjnego i wyładowań) — małe ryzyko burzy."
                convectiveRisk == "moderate" -> "Umiarkowany potencjał konwekcyjny (indeks $maxScore24h%, opad konw. $maxShowers24h mm/h) — możliwe przelotne opady lub lokalny grzmot."
                else -> "Stabilny profil pionowy (brak wyładowań, opadu konwekcyjnego i istotnej niestabilności)."
            }

            ConvectiveStormTelemetry(
                loaded = true,
                isStormNow = isStormNow,
                hasWmoStorm24h = hasWmoStorm24h,
                hasUnlockedConvection24h = hasUnlockedConvection24h,
                stormProbabilityScore = maxScore24h,
                currentWmoCode = curWmo,
                currentCape = curCape,
                maxCape24h = maxCape24h,
                cinAtPeak = cinAtPeak,
                liftedIndexBest = liftedIndexBest,
                maxLpi24h = maxLpi24h,
                maxShowers24h = maxShowers24h,
                dewPointNow = dewNow,
                windGustsNow = gustsNow,
                maxGusts24h = maxGusts24h,
                precipNowMm = precipNow,
                nextStormTimeIso = nextStormTimeIso,
                isCapped = isCapped,
                isLowCapeDynamic = isLowCapeDynamic,
                convectiveRisk = convectiveRisk,
                verdictSummary = verdictSummary
            )
        } catch (_: Exception) {
            null
        }
    }

    fun buildLightningMapsUrl(lat: Double?, lon: Double?): String {
        return if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
            String.format(Locale.US, "https://www.lightningmaps.org/#m=oss;t=3;s=0;o=0;b=;ts=0;z=9;y=%.4f;x=%.4f;", lat, lon)
        } else {
            "https://www.lightningmaps.org/#m=oss;t=3;s=0;o=0;b=;ts=0;z=6;y=52.0;x=19.2;"
        }
    }
}
