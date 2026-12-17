package com.example.domain

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ActivitySource
import com.example.model.HrSample
import com.example.model.LapSplit
import com.example.model.ParsedActivityCandidate
import com.example.model.RunType
import com.example.model.RunnerRun
import com.example.model.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class FileParseFailure(
    val fileName: String,
    val error: String
)

data class BatchParseResult(
    val candidates: List<ParsedActivityCandidate>,
    val failures: List<FileParseFailure>
)

data class ActivityTelemetryUpdate(
    val existingRunId: String,
    val title: String?,
    val avgHr: Int?,
    val maxHr: Int?,
    val elevGainM: Int?,
    val avgCadence: Int?,
    val calories: Int?,
    val source: String?,
    val importHash: String?,
    val splits: List<LapSplit>?,
    val trackPoints: List<TrackPoint>?,
    val hrSamples: List<HrSample>?
)

object ActivityParser {

    private data class RawTelemetryPoint(
        val lat: Double? = null,
        val lon: Double? = null,
        val distKm: Double,
        val activeSec: Double,
        val ele: Double? = null,
        val hr: Double? = null,
        val timeMs: Long? = null
    )

    private fun normalizeText(s: String): String {
        val replaced = s.lowercase(Locale.ROOT).trim().replace('ł', 'l')
        val norm = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return norm.replace(Regex("[\\u0300-\\u036f]"), "")
    }

    private fun makeImportHash(
        source: ActivitySource,
        date: String,
        km: Double,
        sec: Int,
        title: String
    ): String {
        val raw = "${source.wire}|$date|${(km * 100.0).roundToInt()}|${(sec / 5.0).roundToInt()}|${normalizeText(title).take(28)}"
        var h: UInt = 2166136261u
        for (ch in raw) {
            h = h xor ch.code.toUInt()
            h *= 16777619u
        }
        return "imp_${h.toString(36)}"
    }

    private fun isRunningSportName(sportRaw: String?): Boolean {
        if (sportRaw.isNullOrBlank()) return true
        val s = normalizeText(sportRaw)
        if (s.isEmpty() || s == "running" || s == "run" || s == "bieganie" || s == "bieg") return true
        if (Regex("(run|trail|treadmill|biez|track|jog|marathon|half|cross_country|bieg)", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
            return true
        }
        if (Regex("(cycl|bike|ride|row|swim|walk|hike|spacer|kolar|plyw|wedr|joga|yoga|strength|silown|gym|ski|narty)", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
            return false
        }
        return true
    }

    private fun classifyRunType(title: String, sportRaw: String?, paceSec: Int, avgHr: Int?): RunType {
        val hint = "${normalizeText(title)} ${normalizeText(sportRaw.orEmpty())}"
        if (Regex("(race|zawody|start|parkrun|marathon|maraton|polmaraton|half|5k|10k|pb|test|zawod)", RegexOption.IGNORE_CASE).containsMatchIn(hint)) {
            return RunType.RACE
        }
        if (Regex("(tempo|interval|interwal|threshold|prog|fartlek|rytm|szybk|akcent|vo2|track|repeat)", RegexOption.IGNORE_CASE).containsMatchIn(hint)) {
            return RunType.TEMPO
        }
        if (avgHr != null && avgHr >= 165) return RunType.TEMPO
        if (paceSec in 1..255) return RunType.TEMPO
        return RunType.EASY
    }

    private fun parseIsoTimestampMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd"
        )
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    isLenient = false
                    if (p.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(s)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private val PL_MONTHS = mapOf(
        "sty" to 0, "lut" to 1, "mar" to 2, "kwi" to 3,
        "maj" to 4, "cze" to 5, "lip" to 6, "sie" to 7,
        "wrz" to 8, "paz" to 9, "lis" to 10, "gru" to 11
    )

    private fun formatDateFromAny(dateMs: Long? = null, raw: String? = null, fitEpochSec: Long? = null): String {
        if (dateMs != null && dateMs > 0L) {
            return RunnerMath.localDateStr(Date(dateMs))
        }
        if (fitEpochSec != null && fitEpochSec > 0L) {
            val fitBaseMs = 631065600000L // UTC 1989-12-31T00:00:00Z
            return RunnerMath.localDateStr(Date(fitBaseMs + fitEpochSec * 1000L))
        }
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return RunnerMath.localDateStr(Date())

        Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})").find(s)?.let { m ->
            val y = m.groupValues[1]
            val mo = m.groupValues[2].padStart(2, '0')
            val d = m.groupValues[3].padStart(2, '0')
            return "$y-$mo-$d"
        }
        Regex("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})").find(s)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            return "$y-$mo-$d"
        }
        Regex("^(\\d{1,2})\\s+([a-z]{3,})\\s+(\\d{4})").find(normalizeText(s))?.let { m ->
            val mKey = m.groupValues[2].take(3)
            val mIdx = PL_MONTHS[mKey]
            if (mIdx != null) {
                val cal = Calendar.getInstance().apply {
                    set(m.groupValues[3].toInt(), mIdx, m.groupValues[1].toInt(), 12, 0, 0)
                }
                return RunnerMath.localDateStr(cal.time)
            }
        }
        parseIsoTimestampMs(s)?.let { return RunnerMath.localDateStr(Date(it)) }
        return RunnerMath.localDateStr(Date())
    }

    private fun isValidCoord(lat: Double, lon: Double): Boolean {
        return lat.isFinite() && lon.isFinite() &&
            abs(lat) <= 90.0 && abs(lon) <= 180.0 &&
            (abs(lat) > 0.001 || abs(lon) > 0.001)
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLon = (lon2 - lon1) * PI / 180.0
        val rLat1 = lat1 * PI / 180.0
        val rLat2 = lat2 * PI / 180.0
        val a = sin(dLat / 2.0).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)
        return 2.0 * 6371.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }

    private fun computeElevationMetrics(altitudes: List<Double>): Pair<Int?, Int?> {
        if (altitudes.size < 2) return null to null
        var gain = 0.0
        var loss = 0.0
        var lastValid = altitudes[0]
        val threshold = 1.8
        for (i in 1 until altitudes.size) {
            val ele = altitudes[i]
            val diff = ele - lastValid
            if (diff >= threshold) {
                gain += diff
                lastValid = ele
            } else if (diff <= -threshold) {
                loss += abs(diff)
                lastValid = ele
            }
        }
        return gain.roundToInt() to loss.roundToInt()
    }

    private fun normalizeCadence(raw: Double?): Int? {
        if (raw == null || !raw.isFinite() || raw <= 0.0) return null
        val rounded = if (raw <= 125.0) (raw * 2.0).roundToInt() else raw.roundToInt()
        return if (rounded in 100..240) rounded else null
    }

    private fun downsampleTrackPoints(points: List<RawTelemetryPoint>, maxPoints: Int = 240): List<TrackPoint> {
        val gps = points.filter { it.lat != null && it.lon != null && isValidCoord(it.lat, it.lon) }
        if (gps.isEmpty()) return emptyList()

        fun toTrackPoint(p: RawTelemetryPoint): TrackPoint = TrackPoint(
            lat = ((p.lat!! * 100000.0).roundToInt()) / 100000.0,
            lon = ((p.lon!! * 100000.0).roundToInt()) / 100000.0,
            ele = p.ele?.let { (it * 10.0).roundToInt() / 10.0 },
            hr = p.hr?.takeIf { it > 30.0 }?.roundToInt(),
            timeMs = p.timeMs,
            distKm = (p.distKm * 1000.0).roundToInt() / 1000.0
        )

        if (gps.size <= maxPoints) return gps.map(::toTrackPoint)
        val step = (gps.size - 1).toDouble() / (maxPoints - 1)
        return List(maxPoints) { i ->
            val idx = if (i == maxPoints - 1) gps.size - 1 else (i * step).roundToInt()
            toTrackPoint(gps[idx])
        }
    }

    private fun downsampleHrSamples(points: List<RawTelemetryPoint>, maxPoints: Int = 150): List<HrSample> {
        val withHr = points.filter { it.hr != null && it.hr > 30.0 && it.hr < 240.0 }
        if (withHr.size < 2) return emptyList()

        fun toSample(p: RawTelemetryPoint): HrSample = HrSample(
            sec = p.activeSec.roundToInt(),
            km = if (p.distKm > 0.0) (p.distKm * 100.0).roundToInt() / 100.0 else null,
            hr = p.hr!!.roundToInt(),
            ele = p.ele?.let { (it * 10.0).roundToInt() / 10.0 }
        )

        if (withHr.size <= maxPoints) return withHr.map(::toSample)
        val step = (withHr.size - 1).toDouble() / (maxPoints - 1)
        return List(maxPoints) { i ->
            val idx = if (i == maxPoints - 1) withHr.size - 1 else (i * step).roundToInt()
            toSample(withHr[idx])
        }
    }

    private fun generateKmSplitsFromSeries(
        points: List<RawTelemetryPoint>,
        totalKm: Double,
        totalSec: Double
    ): List<LapSplit> {
        val maxPointKm = points.lastOrNull()?.distKm ?: 0.0
        if (points.size < 5 || maxPointKm < 0.2) {
            if (totalKm <= 0.2 || totalSec <= 0.0) return emptyList()
            val splits = mutableListOf<LapSplit>()
            val fullKm = floor(totalKm).toInt()
            val avgPace = (totalSec / totalKm).roundToInt()
            for (k in 1..fullKm) {
                splits.add(LapSplit(kmMarker = k.toDouble(), sec = avgPace, paceSec = avgPace))
            }
            val rem = totalKm - fullKm
            if (rem >= 0.05) {
                splits.add(
                    LapSplit(
                        kmMarker = ((fullKm + rem) * 100.0).roundToInt() / 100.0,
                        sec = max(5, (avgPace * rem).roundToInt()),
                        paceSec = avgPace
                    )
                )
            }
            return splits
        }

        val splits = mutableListOf<LapSplit>()
        var nextKmTarget = 1.0
        var segStartDist = 0.0
        var segStartSec = points[0].activeSec
        var hrSum = 0.0
        var hrCount = 0
        var segAlts = mutableListOf<Double>().apply { points[0].ele?.let { add(it) } }

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            if (curr.hr != null && curr.hr > 30.0 && curr.hr < 240.0) {
                hrSum += curr.hr
                hrCount++
            }
            if (curr.ele != null) segAlts.add(curr.ele)

            while (curr.distKm >= nextKmTarget) {
                val spanDist = curr.distKm - prev.distKm
                val ratio = if (spanDist > 0.0) (nextKmTarget - prev.distKm) / spanDist else 1.0
                val clampedRatio = ratio.coerceIn(0.0, 1.0)
                val crossingSec = prev.activeSec + clampedRatio * (curr.activeSec - prev.activeSec)
                val splitSec = max(5, (crossingSec - segStartSec).roundToInt())
                val splitDist = nextKmTarget - segStartDist
                val paceSec = if (splitDist > 0.0) (splitSec / splitDist).roundToInt() else splitSec
                val (gain, loss) = computeElevationMetrics(segAlts)

                splits.add(
                    LapSplit(
                        kmMarker = nextKmTarget,
                        sec = splitSec,
                        paceSec = paceSec,
                        avgHr = if (hrCount > 0) (hrSum / hrCount).roundToInt() else null,
                        elevationGain = gain,
                        elevationLoss = loss
                    )
                )

                segStartDist = nextKmTarget
                segStartSec = crossingSec
                hrSum = 0.0
                hrCount = 0
                val crossingEle = if (curr.ele != null && prev.ele != null) {
                    prev.ele + clampedRatio * (curr.ele - prev.ele)
                } else curr.ele
                segAlts = mutableListOf<Double>().apply { crossingEle?.let { add(it) } }
                nextKmTarget += 1.0
            }
        }

        val last = points.last()
        val remDist = last.distKm - segStartDist
        if (remDist >= 0.05) {
            val remSec = max(5, (last.activeSec - segStartSec).roundToInt())
            val paceSec = (remSec / remDist).roundToInt()
            val (gain, loss) = computeElevationMetrics(segAlts)
            splits.add(
                LapSplit(
                    kmMarker = (last.distKm * 100.0).roundToInt() / 100.0,
                    sec = remSec,
                    paceSec = paceSec,
                    avgHr = if (hrCount > 0) (hrSum / hrCount).roundToInt() else null,
                    elevationGain = gain,
                    elevationLoss = loss
                )
            )
        }
        return splits
    }

    private fun buildCandidate(
        fileName: String,
        title: String,
        date: String,
        kmRaw: Double,
        secRaw: Double,
        sportRaw: String? = null,
        avgHr: Double? = null,
        maxHr: Double? = null,
        elevGainM: Double? = null,
        avgCadence: Int? = null,
        calories: Double? = null,
        source: ActivitySource,
        trackPoints: List<TrackPoint>? = null,
        hrSamples: List<HrSample>? = null,
        splits: List<LapSplit>? = null,
        idx: Int = 0
    ): ParsedActivityCandidate? {
        val km = (kmRaw * 100.0).roundToInt() / 100.0
        val sec = max(0, secRaw.roundToInt())
        if (km <= 0.05) return null

        val paceSec = if (sec > 0 && km > 0) (sec / km).roundToInt() else 0
        val finalTitle = title.trim().ifBlank { "Trening (${source.wire.uppercase(Locale.US)})" }
        val isRunningSport = isRunningSportName(sportRaw)
        val type = classifyRunType(finalTitle, sportRaw, paceSec, avgHr?.roundToInt())
        val importHash = makeImportHash(source, date, km, sec, finalTitle)

        return ParsedActivityCandidate(
            tempId = "${importHash}_${idx}_${UUID.randomUUID().toString().take(4)}",
            fileName = fileName,
            title = finalTitle,
            date = date,
            km = km,
            timeStr = if (sec > 0) RunnerMath.secondsToTimeString(sec) else "--:--",
            sec = sec,
            paceSec = paceSec,
            type = type,
            sportRaw = sportRaw,
            isRunningSport = isRunningSport,
            avgHr = avgHr?.takeIf { it > 30 }?.roundToInt(),
            maxHr = maxHr?.takeIf { it > 30 }?.roundToInt(),
            elevGainM = elevGainM?.let { max(0, it.roundToInt()) },
            avgCadence = avgCadence,
            calories = calories?.takeIf { it > 0 }?.roundToInt(),
            source = source,
            importHash = importHash,
            isDuplicate = false,
            splits = splits?.takeIf { it.isNotEmpty() },
            trackPoints = trackPoints?.takeIf { it.isNotEmpty() },
            hrSamples = hrSamples?.takeIf { it.isNotEmpty() }
        )
    }

    // ═══════════ GPX PARSER (XmlPullParser) ═══════════
    fun parseGpxContent(xmlText: String, fileName: String): List<ParsedActivityCandidate> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlText))

        var metaTime = ""
        data class GpxPoint(
            val lat: Double, val lon: Double, val ele: Double?, val hr: Double?,
            val cad: Double?, val timeMs: Long?
        )
        data class GpxTrack(
            var name: String = "", var type: String = "", val pts: MutableList<GpxPoint> = mutableListOf()
        )

        val tracks = mutableListOf<GpxTrack>()
        val fallbackTrack = GpxTrack()
        var currentTrack: GpxTrack? = null
        var inMetadata = false
        var inPoint = false
        var ptLat = Double.NaN
        var ptLon = Double.NaN
        var ptEle: Double? = null
        var ptHr: Double? = null
        var ptCad: Double? = null
        var ptTimeMs: Long? = null
        val stack = mutableListOf<String>()
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = (parser.name ?: "").lowercase(Locale.ROOT)
                    stack.add(tag)
                    textBuf.clear()
                    when (tag) {
                        "metadata" -> inMetadata = true
                        "trk", "rte" -> {
                            currentTrack = GpxTrack()
                            tracks.add(currentTrack)
                        }
                        "trkpt", "rtept" -> {
                            inPoint = true
                            ptLat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: Double.NaN
                            ptLon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: Double.NaN
                            ptEle = null
                            ptHr = null
                            ptCad = null
                            ptTimeMs = null
                        }
                    }
                }
                XmlPullParser.TEXT -> textBuf.append(parser.text ?: "")
                XmlPullParser.END_TAG -> {
                    val tag = (parser.name ?: "").lowercase(Locale.ROOT)
                    val txt = textBuf.toString().trim()
                    val parent = if (stack.size >= 2) stack[stack.size - 2] else ""
                    if (inPoint) {
                        when (tag) {
                            "ele" -> ptEle = txt.toDoubleOrNull()
                            "time" -> ptTimeMs = parseIsoTimestampMs(txt)
                            "hr" -> ptHr = txt.toDoubleOrNull()
                            "cad" -> ptCad = txt.toDoubleOrNull()
                            "trkpt", "rtept" -> {
                                val gp = GpxPoint(ptLat, ptLon, ptEle, ptHr, ptCad, ptTimeMs)
                                (currentTrack ?: fallbackTrack).pts.add(gp)
                                inPoint = false
                            }
                        }
                    } else if (inMetadata) {
                        if (tag == "time" && metaTime.isEmpty()) metaTime = txt
                        if (tag == "metadata") inMetadata = false
                    } else if (currentTrack != null) {
                        if (tag == "name" && parent in listOf("trk", "rte") && currentTrack.name.isEmpty()) {
                            currentTrack.name = txt
                        } else if (tag == "type" && parent in listOf("trk", "rte") && currentTrack.type.isEmpty()) {
                            currentTrack.type = txt
                        } else if (tag == "trk" || tag == "rte") {
                            currentTrack = null
                        }
                    }
                    if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                }
            }
            event = parser.next()
        }

        val containers = if (tracks.isNotEmpty()) tracks else listOf(fallbackTrack)
        val results = mutableListOf<ParsedActivityCandidate>()
        containers.forEachIndexed { idx, trk ->
            if (trk.pts.isEmpty()) return@forEachIndexed
            val title = trk.name.ifBlank { fileName.replace(Regex("\\.gpx$", RegexOption.IGNORE_CASE), "") }
            val sportRaw = trk.type.takeIf { it.isNotBlank() }

            var distKm = 0.0
            var prevLat: Double? = null
            var prevLon: Double? = null
            var prevTimeMs: Long? = null
            var firstTimeMs: Long? = null
            var lastTimeMs: Long? = null
            var movingSec = 0.0

            val altitudes = mutableListOf<Double>()
            val rawPoints = mutableListOf<RawTelemetryPoint>()
            var hrSum = 0.0
            var hrCnt = 0
            var hrMax = 0.0
            var cadSum = 0.0
            var cadCnt = 0

            for (pt in trk.pts) {
                val hasCoord = isValidCoord(pt.lat, pt.lon)
                val dtSec = if (pt.timeMs != null && prevTimeMs != null) (pt.timeMs - prevTimeMs) / 1000.0 else Double.NaN
                if (dtSec.isFinite() && dtSec > 0.0 && dtSec <= 120.0) {
                    movingSec += dtSec
                }
                if (hasCoord) {
                    if (prevLat != null && prevLon != null) {
                        val stepKm = haversineKm(prevLat, prevLon, pt.lat, pt.lon)
                        if (!(dtSec.isFinite() && dtSec > 0 && dtSec <= 2.0 && stepKm > 0.25)) {
                            distKm += stepKm
                        }
                    }
                    prevLat = pt.lat
                    prevLon = pt.lon
                }
                if (pt.timeMs != null) {
                    if (firstTimeMs == null) firstTimeMs = pt.timeMs
                    lastTimeMs = pt.timeMs
                    prevTimeMs = pt.timeMs
                }
                if (pt.ele != null && pt.ele.isFinite()) altitudes.add(pt.ele)
                val validHr = pt.hr?.takeIf { it > 30.0 && it < 240.0 }
                if (validHr != null) {
                    hrSum += validHr
                    hrCnt++
                    if (validHr > hrMax) hrMax = validHr
                }
                val activeSec = when {
                    movingSec > 0.0 -> movingSec
                    firstTimeMs != null && pt.timeMs != null -> (pt.timeMs - firstTimeMs) / 1000.0
                    else -> rawPoints.size.toDouble()
                }
                rawPoints.add(
                    RawTelemetryPoint(
                        lat = if (hasCoord) pt.lat else null,
                        lon = if (hasCoord) pt.lon else null,
                        distKm = distKm,
                        activeSec = activeSec,
                        ele = pt.ele,
                        hr = validHr,
                        timeMs = pt.timeMs
                    )
                )
                if (pt.cad != null && pt.cad > 0.0) {
                    cadSum += pt.cad
                    cadCnt++
                }
            }

            val elapsedSec = if (firstTimeMs != null && lastTimeMs != null && lastTimeMs > firstTimeMs) {
                (lastTimeMs - firstTimeMs) / 1000.0
            } else 0.0
            val finalSec = if (movingSec > 0.0) movingSec else elapsedSec
            val date = formatDateFromAny(dateMs = firstTimeMs, raw = metaTime)
            val (elevGain, _) = computeElevationMetrics(altitudes)

            val cand = buildCandidate(
                fileName = fileName,
                title = title,
                date = date,
                kmRaw = distKm,
                secRaw = finalSec,
                sportRaw = sportRaw,
                avgHr = if (hrCnt > 0) hrSum / hrCnt else null,
                maxHr = if (hrMax > 0) hrMax else null,
                elevGainM = elevGain?.toDouble(),
                avgCadence = if (cadCnt > 0) normalizeCadence(cadSum / cadCnt) else null,
                source = ActivitySource.GPX,
                trackPoints = downsampleTrackPoints(rawPoints, 240),
                hrSamples = downsampleHrSamples(rawPoints, 150),
                splits = generateKmSplitsFromSeries(rawPoints, distKm, finalSec),
                idx = idx
            )
            if (cand != null) results.add(cand)
        }

        if (results.isEmpty()) {
            throw IllegalArgumentException("Nie znaleziono punktów trasy z prawidłowym dystansem w pliku GPX.")
        }
        return results
    }

    // ═══════════ TCX PARSER (XmlPullParser) ═══════════
    fun parseTcxContent(xmlText: String, fileName: String): List<ParsedActivityCandidate> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlText))

        data class TcxTp(
            val timeMs: Long?, val lat: Double?, val lon: Double?,
            val ele: Double?, val distM: Double?, val hr: Double?, val cad: Double?
        )
        data class TcxLap(
            var timeSec: Double = 0.0, var distM: Double = 0.0, var cal: Double = 0.0,
            var avgHr: Double? = null, var maxHr: Double? = null, var cad: Double? = null,
            val tps: MutableList<TcxTp> = mutableListOf()
        )
        data class TcxActivity(
            var sport: String? = null, var id: String = "", var notes: String = "",
            val laps: MutableList<TcxLap> = mutableListOf()
        )

        val activities = mutableListOf<TcxActivity>()
        var curAct: TcxActivity? = null
        var curLap: TcxLap? = null
        var inTp = false
        var tpTimeMs: Long? = null
        var tpLat: Double? = null
        var tpLon: Double? = null
        var tpEle: Double? = null
        var tpDistM: Double? = null
        var tpHr: Double? = null
        var tpCad: Double? = null
        val stack = mutableListOf<String>()
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = (parser.name ?: "").lowercase(Locale.ROOT)
                    stack.add(tag)
                    textBuf.clear()
                    when (tag) {
                        "activity" -> {
                            curAct = TcxActivity(sport = parser.getAttributeValue(null, "Sport"))
                            activities.add(curAct)
                        }
                        "lap" -> {
                            curLap = TcxLap()
                            curAct?.laps?.add(curLap)
                        }
                        "trackpoint" -> {
                            inTp = true
                            tpTimeMs = null; tpLat = null; tpLon = null
                            tpEle = null; tpDistM = null; tpHr = null; tpCad = null
                        }
                    }
                }
                XmlPullParser.TEXT -> textBuf.append(parser.text ?: "")
                XmlPullParser.END_TAG -> {
                    val tag = (parser.name ?: "").lowercase(Locale.ROOT)
                    val txt = textBuf.toString().trim()
                    val parent = if (stack.size >= 2) stack[stack.size - 2] else ""
                    if (inTp) {
                        when (tag) {
                            "time" -> tpTimeMs = parseIsoTimestampMs(txt)
                            "latitudedegrees" -> tpLat = txt.toDoubleOrNull()
                            "longitudedegrees" -> tpLon = txt.toDoubleOrNull()
                            "altitudemeters" -> tpEle = txt.toDoubleOrNull()
                            "distancemeters" -> tpDistM = txt.toDoubleOrNull()
                            "value" -> if (parent == "heartratebpm") tpHr = txt.toDoubleOrNull()
                            "runcadence", "cadence" -> tpCad = txt.toDoubleOrNull()
                            "trackpoint" -> {
                                curLap?.tps?.add(TcxTp(tpTimeMs, tpLat, tpLon, tpEle, tpDistM, tpHr, tpCad))
                                inTp = false
                            }
                        }
                    } else if (curLap != null) {
                        when (tag) {
                            "totaltimeseconds" -> curLap.timeSec = txt.toDoubleOrNull() ?: 0.0
                            "distancemeters" -> curLap.distM = txt.toDoubleOrNull() ?: 0.0
                            "calories" -> curLap.cal = txt.toDoubleOrNull() ?: 0.0
                            "value" -> {
                                if (parent == "averageheartratebpm") curLap.avgHr = txt.toDoubleOrNull()
                                if (parent == "maximumheartratebpm") curLap.maxHr = txt.toDoubleOrNull()
                            }
                            "runcadence", "cadence" -> if (curLap.cad == null) curLap.cad = txt.toDoubleOrNull()
                            "lap" -> curLap = null
                        }
                    } else if (curAct != null) {
                        when (tag) {
                            "id" -> if (curAct.id.isEmpty()) curAct.id = txt
                            "notes" -> if (curAct.notes.isEmpty()) curAct.notes = txt
                            "activity" -> curAct = null
                        }
                    }
                    if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                }
            }
            event = parser.next()
        }

        if (activities.isEmpty()) {
            throw IllegalArgumentException("Brak aktywności (<Activity>) w pliku TCX.")
        }

        val results = mutableListOf<ParsedActivityCandidate>()
        activities.forEachIndexed { idx, act ->
            var totalTimeSec = 0.0
            var totalDistM = 0.0
            var totalCal = 0.0
            var lapHrWeighted = 0.0
            var lapHrWeight = 0.0
            var maxHr = 0.0
            var lapCadWeighted = 0.0
            var lapCadWeight = 0.0
            val lapSplits = mutableListOf<LapSplit>()
            var cumLapKm = 0.0

            val allTps = mutableListOf<TcxTp>()
            for (lap in act.laps) {
                totalTimeSec += lap.timeSec
                totalDistM += lap.distM
                totalCal += lap.cal
                allTps.addAll(lap.tps)

                val avgHrVal = lap.avgHr
                if (avgHrVal != null && avgHrVal > 30.0) {
                    val weight = if (lap.timeSec > 0.0) lap.timeSec else 1.0
                    lapHrWeighted += avgHrVal * weight
                    lapHrWeight += weight
                }
                val maxHrVal = lap.maxHr
                if (maxHrVal != null && maxHrVal > maxHr) maxHr = maxHrVal

                val lapKm = if (lap.distM > 0.0) lap.distM / 1000.0 else 0.0
                if (lapKm > 0.02 && lap.timeSec > 0.0) {
                    cumLapKm += lapKm
                    val lapElev = lap.tps.mapNotNull { it.ele }
                    val (gain, loss) = computeElevationMetrics(lapElev)
                    lapSplits.add(
                        LapSplit(
                            kmMarker = (cumLapKm * 100.0).roundToInt() / 100.0,
                            sec = lap.timeSec.roundToInt(),
                            paceSec = (lap.timeSec / lapKm).roundToInt(),
                            avgHr = if (avgHrVal != null && avgHrVal > 30.0) avgHrVal.roundToInt() else null,
                            elevationGain = gain,
                            elevationLoss = loss
                        )
                    )
                }
                if (lap.cad != null && lap.cad!! > 0.0) {
                    val weight = if (lap.timeSec > 0.0) lap.timeSec else 1.0
                    lapCadWeighted += lap.cad!! * weight
                    lapCadWeight += weight
                }
            }

            val altitudes = mutableListOf<Double>()
            val rawPoints = mutableListOf<RawTelemetryPoint>()
            var tpHrSum = 0.0
            var tpHrCnt = 0
            var tpCadSum = 0.0
            var tpCadCnt = 0
            var maxTpDistM = 0.0
            var haversineKmAcc = 0.0
            var prevLat: Double? = null
            var prevLon: Double? = null
            var firstTpTime: Long? = null
            var prevTpTime: Long? = null
            var lastTpTime: Long? = null
            var movingSec = 0.0

            for (tp in allTps) {
                tp.ele?.let { altitudes.add(it) }
                if (tp.distM != null && tp.distM > maxTpDistM) maxTpDistM = tp.distM
                if (tp.timeMs != null) {
                    if (firstTpTime == null) firstTpTime = tp.timeMs
                    if (prevTpTime != null) {
                        val dt = (tp.timeMs - prevTpTime) / 1000.0
                        if (dt > 0.0 && dt <= 120.0) movingSec += dt
                    }
                    prevTpTime = tp.timeMs
                    lastTpTime = tp.timeMs
                }
                val validHr = tp.hr?.takeIf { it > 30.0 && it < 240.0 }
                if (validHr != null) {
                    tpHrSum += validHr
                    tpHrCnt++
                    if (validHr > maxHr) maxHr = validHr
                }
                val hasCoord = tp.lat != null && tp.lon != null && isValidCoord(tp.lat, tp.lon)
                if (hasCoord) {
                    if (prevLat != null && prevLon != null) {
                        haversineKmAcc += haversineKm(prevLat, prevLon, tp.lat!!, tp.lon!!)
                    }
                    prevLat = tp.lat
                    prevLon = tp.lon
                }
                val distKm = when {
                    tp.distM != null && tp.distM > 0.0 -> tp.distM / 1000.0
                    maxTpDistM > 0.0 -> maxTpDistM / 1000.0
                    else -> haversineKmAcc
                }
                val activeSec = when {
                    movingSec > 0.0 -> movingSec
                    firstTpTime != null && tp.timeMs != null -> (tp.timeMs - firstTpTime) / 1000.0
                    else -> rawPoints.size.toDouble()
                }
                rawPoints.add(
                    RawTelemetryPoint(
                        lat = if (hasCoord) tp.lat else null,
                        lon = if (hasCoord) tp.lon else null,
                        distKm = distKm,
                        activeSec = activeSec,
                        ele = tp.ele,
                        hr = validHr,
                        timeMs = tp.timeMs
                    )
                )
                if (tp.cad != null && tp.cad > 0.0) {
                    tpCadSum += tp.cad
                    tpCadCnt++
                }
            }

            val finalDistKm = ((if (totalDistM > 0.0) totalDistM else maxTpDistM) / 1000.0).takeIf { it > 0.0 } ?: haversineKmAcc
            val finalTimeSec = when {
                totalTimeSec > 0.0 -> totalTimeSec
                movingSec > 0.0 -> movingSec
                firstTpTime != null && lastTpTime != null && lastTpTime > firstTpTime -> (lastTpTime - firstTpTime) / 1000.0
                else -> 0.0
            }
            val avgHr = when {
                lapHrWeight > 0.0 -> lapHrWeighted / lapHrWeight
                tpHrCnt > 0 -> tpHrSum / tpHrCnt
                else -> null
            }
            val avgCadRaw = when {
                lapCadWeight > 0.0 -> lapCadWeighted / lapCadWeight
                tpCadCnt > 0 -> tpCadSum / tpCadCnt
                else -> null
            }
            val date = formatDateFromAny(dateMs = firstTpTime, raw = act.id)
            val title = act.notes.ifBlank { fileName.replace(Regex("\\.tcx$", RegexOption.IGNORE_CASE), "") }
            val (elevGain, _) = computeElevationMetrics(altitudes)

            val generatedSplits = generateKmSplitsFromSeries(rawPoints, finalDistKm, finalTimeSec)
            val finalSplits = if (lapSplits.size > 1) lapSplits else if (generatedSplits.isNotEmpty()) generatedSplits else lapSplits

            val cand = buildCandidate(
                fileName = fileName,
                title = title,
                date = date,
                kmRaw = finalDistKm,
                secRaw = finalTimeSec,
                sportRaw = act.sport,
                avgHr = avgHr,
                maxHr = if (maxHr > 0.0) maxHr else null,
                elevGainM = elevGain?.toDouble(),
                avgCadence = normalizeCadence(avgCadRaw),
                calories = if (totalCal > 0.0) totalCal else null,
                source = ActivitySource.TCX,
                trackPoints = downsampleTrackPoints(rawPoints, 240),
                hrSamples = downsampleHrSamples(rawPoints, 150),
                splits = finalSplits,
                idx = idx
            )
            if (cand != null) results.add(cand)
        }

        if (results.isEmpty()) {
            throw IllegalArgumentException("Nie znaleziono prawidłowego dystansu w pliku TCX.")
        }
        return results
    }

    // ═══════════ NATIVE BINARY GARMIN FIT PARSER ═══════════
    private data class FitFieldDef(val num: Int, val size: Int, val baseType: Int)
    private data class FitMsgDef(
        val littleEndian: Boolean,
        val globalMsgNum: Int,
        val fields: List<FitFieldDef>,
        val devFieldBytes: Int
    )

    private fun fitSportName(sportId: Int?): String? = when (sportId) {
        1 -> "running"
        2 -> "cycling"
        5 -> "swimming"
        11 -> "walking"
        17 -> "hiking"
        else -> null
    }

    private fun readFitFieldNumber(buf: ByteBuffer, offset: Int, size: Int, baseType: Int, le: Boolean): Double? {
        buf.order(if (le) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        val bt = baseType and 0x1F
        return when (bt) {
            0, 2, 10 -> { // enum, uint8, uint8z
                val v = buf.get(offset).toInt() and 0xFF
                if ((bt == 2 && v == 0xFF) || (bt == 10 && v == 0)) null else v.toDouble()
            }
            1 -> { // sint8
                val v = buf.get(offset).toInt()
                if (v == 0x7F) null else v.toDouble()
            }
            3 -> { // sint16
                if (size < 2) null else buf.getShort(offset).toInt().takeIf { it != 0x7FFF }?.toDouble()
            }
            4, 11 -> { // uint16, uint16z
                if (size < 2) null else {
                    val v = buf.getShort(offset).toInt() and 0xFFFF
                    if ((bt == 4 && v == 0xFFFF) || (bt == 11 && v == 0)) null else v.toDouble()
                }
            }
            5 -> { // sint32
                if (size < 4) null else buf.getInt(offset).takeIf { it != 0x7FFFFFFF }?.toDouble()
            }
            6, 12 -> { // uint32, uint32z
                if (size < 4) null else {
                    val v = buf.getInt(offset).toLong() and 0xFFFFFFFFL
                    if ((bt == 6 && v == 0xFFFFFFFFL) || (bt == 12 && v == 0L)) null else v.toDouble()
                }
            }
            8 -> { // float32
                if (size < 4) null else buf.getFloat(offset).toDouble().takeIf { it.isFinite() }
            }
            9 -> { // float64
                if (size < 8) null else buf.getDouble(offset).takeIf { it.isFinite() }
            }
            else -> null
        }
    }

    fun parseFitContent(bytes: ByteArray, fileName: String): List<ParsedActivityCandidate> {
        if (bytes.size < 14) {
            throw IllegalArgumentException("Plik nie posiada poprawnego nagłówka Garmin FIT.")
        }
        val headerSize = bytes[0].toInt() and 0xFF
        if (headerSize < 12 || headerSize >= bytes.size) {
            throw IllegalArgumentException("Plik nie posiada poprawnego nagłówka Garmin FIT.")
        }
        if (bytes[8].toInt().toChar() != '.' || bytes[9].toInt().toChar() != 'F' ||
            bytes[10].toInt().toChar() != 'I' || bytes[11].toInt().toChar() != 'T'
        ) {
            throw IllegalArgumentException("Plik nie posiada poprawnego nagłówka Garmin FIT.")
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val dataSize = buf.getInt(4).toLong() and 0xFFFFFFFFL
        val dataEnd = min(bytes.size, headerSize + dataSize.toInt())

        val defs = mutableMapOf<Int, FitMsgDef>()
        var lastTimeSec: Long = 0L

        data class FitSession(
            var startSec: Long? = null,
            var timestampSec: Long? = null,
            var sportId: Int? = null,
            var totalElapsedSec: Double = 0.0,
            var totalTimerSec: Double = 0.0,
            var totalDistM: Double = 0.0,
            var totalCalories: Double? = null,
            var avgHr: Double? = null,
            var maxHr: Double? = null,
            var avgCadence: Double? = null,
            var totalAscent: Double? = null
        )

        data class FitLap(
            var startSec: Long? = null,
            var timestampSec: Long? = null,
            var totalElapsedSec: Double = 0.0,
            var totalTimerSec: Double = 0.0,
            var totalDistM: Double = 0.0,
            var avgHr: Double? = null,
            var maxHr: Double? = null,
            var totalAscent: Double? = null,
            var totalDescent: Double? = null
        )

        data class FitRecord(
            var timeSec: Long? = null,
            var latDeg: Double? = null,
            var lonDeg: Double? = null,
            var eleM: Double? = null,
            var hr: Double? = null,
            var distM: Double? = null
        )

        val sessions = mutableListOf<FitSession>()
        val laps = mutableListOf<FitLap>()
        val records = mutableListOf<FitRecord>()

        var pos = headerSize
        while (pos < dataEnd) {
            val hdr = bytes[pos].toInt() and 0xFF
            pos++
            val isCompressedTs = (hdr and 0x80) != 0
            if (isCompressedTs) {
                val localNum = (hdr shr 5) and 0x03
                val timeOffset = hdr and 0x1F
                val base = lastTimeSec and 0x1FL.inv()
                var ts = base + timeOffset
                if (timeOffset < (lastTimeSec and 0x1FL)) ts += 32L
                lastTimeSec = ts
                val def = defs[localNum] ?: break
                val fieldsTotal = def.fields.sumOf { it.size } + def.devFieldBytes
                if (pos + fieldsTotal > dataEnd) break
                if (def.globalMsgNum == 20) {
                    val rec = FitRecord(timeSec = ts)
                    var cur = pos
                    for (f in def.fields) {
                        val v = readFitFieldNumber(buf, cur, f.size, f.baseType, def.littleEndian)
                        if (v != null) {
                            when (f.num) {
                                0 -> rec.latDeg = v * (180.0 / 2147483648.0)
                                1 -> rec.lonDeg = v * (180.0 / 2147483648.0)
                                2 -> if (rec.eleM == null) rec.eleM = v / 5.0 - 500.0
                                78 -> rec.eleM = v / 5.0 - 500.0
                                3 -> rec.hr = v
                                5 -> rec.distM = v / 100.0
                                253 -> rec.timeSec = v.toLong()
                            }
                        }
                        cur += f.size
                    }
                    records.add(rec)
                }
                pos += fieldsTotal
                continue
            }

            val isDefinition = (hdr and 0x40) != 0
            val hasDevData = (hdr and 0x20) != 0
            val localNum = hdr and 0x0F

            if (isDefinition) {
                if (pos + 5 > dataEnd) break
                // byte 0 reserved, byte 1 architecture (0=LE, 1=BE)
                val le = (bytes[pos + 1].toInt() and 0xFF) == 0
                val gmn = if (le) {
                    (bytes[pos + 2].toInt() and 0xFF) or ((bytes[pos + 3].toInt() and 0xFF) shl 8)
                } else {
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or (bytes[pos + 3].toInt() and 0xFF)
                }
                val numFields = bytes[pos + 4].toInt() and 0xFF
                pos += 5
                val fList = mutableListOf<FitFieldDef>()
                for (i in 0 until numFields) {
                    if (pos + 3 > dataEnd) break
                    val fNum = bytes[pos].toInt() and 0xFF
                    val fSize = bytes[pos + 1].toInt() and 0xFF
                    val fType = bytes[pos + 2].toInt() and 0xFF
                    fList.add(FitFieldDef(fNum, fSize, fType))
                    pos += 3
                }
                var devBytes = 0
                if (hasDevData && pos < dataEnd) {
                    val numDev = bytes[pos].toInt() and 0xFF
                    pos++
                    for (i in 0 until numDev) {
                        if (pos + 3 > dataEnd) break
                        devBytes += bytes[pos + 1].toInt() and 0xFF
                        pos += 3
                    }
                }
                defs[localNum] = FitMsgDef(le, gmn, fList, devBytes)
            } else {
                val def = defs[localNum] ?: break
                val totalBytes = def.fields.sumOf { it.size } + def.devFieldBytes
                if (pos + totalBytes > dataEnd) break

                when (def.globalMsgNum) {
                    18 -> {
                        val s = FitSession()
                        var cur = pos
                        for (f in def.fields) {
                            val v = readFitFieldNumber(buf, cur, f.size, f.baseType, def.littleEndian)
                            if (v != null) {
                                when (f.num) {
                                    2 -> s.startSec = v.toLong()
                                    5 -> s.sportId = v.toInt()
                                    7 -> s.totalElapsedSec = v / 1000.0
                                    8 -> s.totalTimerSec = v / 1000.0
                                    9 -> s.totalDistM = v / 100.0
                                    11 -> s.totalCalories = v
                                    16 -> s.avgHr = v
                                    17 -> s.maxHr = v
                                    18 -> if (s.avgCadence == null) s.avgCadence = v
                                    105 -> s.avgCadence = v
                                    22 -> s.totalAscent = v
                                    253 -> {
                                        s.timestampSec = v.toLong()
                                        lastTimeSec = v.toLong()
                                    }
                                }
                            }
                            cur += f.size
                        }
                        sessions.add(s)
                    }
                    19 -> {
                        val l = FitLap()
                        var cur = pos
                        for (f in def.fields) {
                            val v = readFitFieldNumber(buf, cur, f.size, f.baseType, def.littleEndian)
                            if (v != null) {
                                when (f.num) {
                                    2 -> l.startSec = v.toLong()
                                    7 -> l.totalElapsedSec = v / 1000.0
                                    8 -> l.totalTimerSec = v / 1000.0
                                    9 -> l.totalDistM = v / 100.0
                                    15 -> l.avgHr = v
                                    16 -> l.maxHr = v
                                    21 -> l.totalAscent = v
                                    22 -> l.totalDescent = v
                                    253 -> {
                                        l.timestampSec = v.toLong()
                                        lastTimeSec = v.toLong()
                                    }
                                }
                            }
                            cur += f.size
                        }
                        laps.add(l)
                    }
                    20 -> {
                        val r = FitRecord()
                        var cur = pos
                        for (f in def.fields) {
                            val v = readFitFieldNumber(buf, cur, f.size, f.baseType, def.littleEndian)
                            if (v != null) {
                                when (f.num) {
                                    0 -> r.latDeg = v * (180.0 / 2147483648.0)
                                    1 -> r.lonDeg = v * (180.0 / 2147483648.0)
                                    2 -> if (r.eleM == null) r.eleM = v / 5.0 - 500.0
                                    78 -> r.eleM = v / 5.0 - 500.0
                                    3 -> r.hr = v
                                    5 -> r.distM = v / 100.0
                                    253 -> {
                                        r.timeSec = v.toLong()
                                        lastTimeSec = v.toLong()
                                    }
                                }
                            }
                            cur += f.size
                        }
                        records.add(r)
                    }
                }
                pos += totalBytes
            }
        }

        val fitBaseMs = 631065600000L
        val allRawPoints = mutableListOf<RawTelemetryPoint>()
        var prevLat: Double? = null
        var prevLon: Double? = null
        var prevTimeMs: Long? = null
        var movingSec = 0.0
        var haversineKmAcc = 0.0

        for (rec in records) {
            val hasCoord = rec.latDeg != null && rec.lonDeg != null && isValidCoord(rec.latDeg!!, rec.lonDeg!!)
            if (hasCoord) {
                if (prevLat != null && prevLon != null) {
                    haversineKmAcc += haversineKm(prevLat, prevLon, rec.latDeg!!, rec.lonDeg!!)
                }
                prevLat = rec.latDeg
                prevLon = rec.lonDeg
            }
            val timeMs = rec.timeSec?.takeIf { it > 0 }?.let { fitBaseMs + it * 1000L }
            if (timeMs != null && prevTimeMs != null) {
                val dt = (timeMs - prevTimeMs) / 1000.0
                if (dt > 0.0 && dt <= 120.0) movingSec += dt
            }
            if (timeMs != null) prevTimeMs = timeMs

            val distKm = if (rec.distM != null && rec.distM!! >= 0.0) rec.distM!! / 1000.0 else haversineKmAcc
            val hr = rec.hr?.takeIf { it > 30.0 && it < 240.0 }
            val ele = rec.eleM?.takeIf { it > -500.0 && it < 9000.0 }

            if (hasCoord || hr != null || ele != null || distKm > 0.0) {
                allRawPoints.add(
                    RawTelemetryPoint(
                        lat = if (hasCoord) rec.latDeg else null,
                        lon = if (hasCoord) rec.lonDeg else null,
                        distKm = distKm,
                        activeSec = if (movingSec > 0.0) movingSec else allRawPoints.size.toDouble(),
                        ele = ele,
                        hr = hr,
                        timeMs = timeMs
                    )
                )
            }
        }

        fun buildFitLapSplits(lapsToUse: List<FitLap>): List<LapSplit> {
            var cumKm = 0.0
            val out = mutableListOf<LapSplit>()
            for (lap in lapsToUse) {
                val distKm = lap.totalDistM / 1000.0
                val tSec = if (lap.totalTimerSec > 0.0) lap.totalTimerSec else lap.totalElapsedSec
                if (distKm <= 0.02 || tSec <= 0.0) continue
                cumKm += distKm
                out.add(
                    LapSplit(
                        kmMarker = (cumKm * 100.0).roundToInt() / 100.0,
                        sec = tSec.roundToInt(),
                        paceSec = (tSec / distKm).roundToInt(),
                        avgHr = lap.avgHr?.takeIf { it > 30.0 }?.roundToInt(),
                        elevationGain = lap.totalAscent?.takeIf { it >= 0.0 }?.roundToInt(),
                        elevationLoss = lap.totalDescent?.takeIf { it >= 0.0 }?.roundToInt()
                    )
                )
            }
            return out
        }

        val baseTitle = fileName.replace(Regex("\\.fit$", RegexOption.IGNORE_CASE), "")
        val results = mutableListOf<ParsedActivityCandidate>()

        if (sessions.isNotEmpty()) {
            sessions.forEachIndexed { idx, sess ->
                val timerSec = if (sess.totalTimerSec > 0.0) sess.totalTimerSec else sess.totalElapsedSec
                val date = formatDateFromAny(fitEpochSec = sess.startSec ?: sess.timestampSec)

                var sessPoints: List<RawTelemetryPoint> = allRawPoints
                var sessLaps: List<FitLap> = laps
                if (sessions.size > 1 && sess.startSec != null) {
                    val startMs = fitBaseMs + sess.startSec!! * 1000L
                    val elapsedMs = ((if (sess.totalElapsedSec > 0) sess.totalElapsedSec else timerSec) * 1000.0).toLong()
                    val endMs = startMs + elapsedMs + 5000L
                    val sliced = allRawPoints.filter { it.timeMs != null && it.timeMs in (startMs - 2000L)..endMs }
                    if (sliced.size >= 2) {
                        val baseDist = sliced[0].distKm
                        val baseSec = sliced[0].activeSec
                        sessPoints = sliced.map {
                            it.copy(distKm = max(0.0, it.distKm - baseDist), activeSec = max(0.0, it.activeSec - baseSec))
                        }
                    }
                    sessLaps = laps.filter { l ->
                        val lt = (l.startSec ?: l.timestampSec)?.let { fitBaseMs + it * 1000L } ?: return@filter false
                        lt in (startMs - 2000L)..endMs
                    }
                }

                val lapSplits = buildFitLapSplits(sessLaps)
                val kmVal = sess.totalDistM / 1000.0
                val recordSplits = generateKmSplitsFromSeries(sessPoints, kmVal, timerSec)
                val finalSplits = if (lapSplits.size > 1) lapSplits else if (recordSplits.isNotEmpty()) recordSplits else lapSplits

                val cand = buildCandidate(
                    fileName = fileName,
                    title = if (sessions.size > 1) "$baseTitle (${idx + 1})" else baseTitle,
                    date = date,
                    kmRaw = kmVal,
                    secRaw = timerSec,
                    sportRaw = fitSportName(sess.sportId),
                    avgHr = sess.avgHr,
                    maxHr = sess.maxHr,
                    elevGainM = sess.totalAscent,
                    avgCadence = normalizeCadence(sess.avgCadence),
                    calories = sess.totalCalories,
                    source = ActivitySource.FIT,
                    trackPoints = downsampleTrackPoints(sessPoints, 240),
                    hrSamples = downsampleHrSamples(sessPoints, 150),
                    splits = finalSplits,
                    idx = idx
                )
                if (cand != null) results.add(cand)
            }
        } else {
            var distM = 0.0
            var sec = 0.0
            var ascent = 0.0
            var dateEpoch: Long? = null
            if (laps.isNotEmpty()) {
                dateEpoch = laps.first().startSec ?: laps.first().timestampSec
                for (l in laps) {
                    distM += l.totalDistM
                    sec += if (l.totalTimerSec > 0.0) l.totalTimerSec else l.totalElapsedSec
                    ascent += l.totalAscent ?: 0.0
                }
            } else if (records.isNotEmpty()) {
                dateEpoch = records.first().timeSec
                val lastRec = records.last()
                distM = lastRec.distM ?: ((allRawPoints.lastOrNull()?.distKm ?: 0.0) * 1000.0)
                if (records.first().timeSec != null && lastRec.timeSec != null) {
                    sec = (lastRec.timeSec!! - records.first().timeSec!!).toDouble()
                }
            }
            val lapSplits = buildFitLapSplits(laps)
            val kmVal = distM / 1000.0
            val recordSplits = generateKmSplitsFromSeries(allRawPoints, kmVal, sec)
            val finalSplits = if (lapSplits.size > 1) lapSplits else if (recordSplits.isNotEmpty()) recordSplits else lapSplits

            val cand = buildCandidate(
                fileName = fileName,
                title = baseTitle,
                date = formatDateFromAny(fitEpochSec = dateEpoch),
                kmRaw = kmVal,
                secRaw = sec,
                elevGainM = if (ascent > 0) ascent else null,
                source = ActivitySource.FIT,
                trackPoints = downsampleTrackPoints(allRawPoints, 240),
                hrSamples = downsampleHrSamples(allRawPoints, 150),
                splits = finalSplits,
                idx = 0
            )
            if (cand != null) results.add(cand)
        }

        if (results.isEmpty()) {
            throw IllegalArgumentException("Brak zapisanych danych dystansu w pliku FIT.")
        }
        return results
    }

    // ═══════════ CSV PARSER ═══════════
    private fun detectCsvDelimiter(headerLine: String): Char {
        val commas = headerLine.count { it == ',' }
        val semis = headerLine.count { it == ';' }
        val tabs = headerLine.count { it == '\t' }
        return when {
            semis > commas && semis >= tabs -> ';'
            tabs > commas && tabs > semis -> '\t'
            else -> ','
        }
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val clean = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        val firstNl = clean.indexOf('\n')
        val firstLine = if (firstNl >= 0) clean.substring(0, firstNl) else clean
        val sep = detectCsvDelimiter(firstLine)

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < clean.length && clean[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    sep -> {
                        row.add(cell.toString().trim())
                        cell.clear()
                    }
                    '\n' -> {
                        row.add(cell.toString().trim())
                        if (row.any { it.isNotEmpty() }) rows.add(row)
                        row = mutableListOf()
                        cell.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        row.add(cell.toString().trim())
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }

    private fun parseLocaleNumber(valStr: String?): Double {
        if (valStr.isNullOrBlank()) return Double.NaN
        val trimmed = valStr.trim()
        if (trimmed == "--" || trimmed == "-") return Double.NaN
        var s = trimmed.replace(Regex("[\\s\\u00A0]"), "")
        if (s.contains(',') && s.contains('.')) {
            s = if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                s.replace(".", "").replace(',', '.')
            } else {
                s.replace(",", "")
            }
        } else if (s.contains(',')) {
            s = s.replace(',', '.')
        }
        return s.toDoubleOrNull() ?: Double.NaN
    }

    private fun parseCsvDurationSec(raw: String?, treatPlainNumberAsSeconds: Boolean): Int {
        if (raw.isNullOrBlank()) return 0
        val s = raw.trim()
        if (s == "--") return 0
        if (s.contains(':')) {
            return RunnerMath.timeStringToSeconds(s.substringBefore('.'))
        }
        val n = parseLocaleNumber(s)
        if (!n.isFinite() || n <= 0.0) return 0
        return if (treatPlainNumberAsSeconds) n.roundToInt() else (n * 60.0).roundToInt()
    }

    fun parseCsvContent(text: String, fileName: String): List<ParsedActivityCandidate> {
        val rows = parseCsvRows(text)
        if (rows.size < 2) {
            throw IllegalArgumentException("Plik CSV nie zawiera wierszy z danymi aktywności.")
        }
        val headers = rows[0].map { normalizeText(it) }
        fun findCol(aliases: List<String>): Int {
            for (alias in aliases) {
                val idx = headers.indexOfFirst { it == alias }
                if (idx >= 0) return idx
            }
            for (alias in aliases) {
                val idx = headers.indexOfFirst { it.contains(alias) }
                if (idx >= 0) return idx
            }
            return -1
        }

        val colDate = findCol(listOf("activity date", "data", "date", "start time", "data rozpoczecia"))
        val colTitle = findCol(listOf("activity name", "tytul", "title", "nazwa aktywnosci", "name"))
        val colSport = findCol(listOf("activity type", "typ aktywnosci", "sport", "typ"))
        val colDist = findCol(listOf("distance", "dystans", "odleglosc"))
        val colMovingTime = findCol(listOf("moving time", "czas ruchu", "czas", "time", "elapsed time", "czas trwania"))
        val colElapsedTime = findCol(listOf("elapsed time", "calkowity czas"))
        val colElev = findCol(listOf("elevation gain", "calkowity wznios", "wznios", "total ascent", "ascent"))
        val colAvgHr = findCol(listOf("average heart rate", "srednie tetno", "avg hr", "srednie hr"))
        val colMaxHr = findCol(listOf("max heart rate", "maksymalne tetno", "max hr", "maks. tetno"))
        val colCadence = findCol(listOf("average cadence", "sr. rytm biegu", "avg run cadence", "cadence", "kadencja"))
        val colCalories = findCol(listOf("calories", "kalorie"))

        if (colDist < 0) {
            throw IllegalArgumentException("Nie rozpoznano kolumny dystansu (Distance / Dystans) w pliku CSV.")
        }

        val distHeader = headers.getOrElse(colDist) { "" }
        val movingHeader = if (colMovingTime >= 0) headers.getOrElse(colMovingTime) { "" } else ""
        val timeIsSecondsByHeader = movingHeader.contains("moving time") ||
            movingHeader.contains("elapsed time") ||
            movingHeader.contains("(s)") ||
            movingHeader.contains("sec")

        val results = mutableListOf<ParsedActivityCandidate>()
        for (r in 1 until rows.size) {
            val row = rows[r]
            if (row.isEmpty()) continue
            var km = parseLocaleNumber(row.getOrNull(colDist))
            if (!km.isFinite() || km <= 0.0) continue

            val rawMoving = if (colMovingTime >= 0) row.getOrNull(colMovingTime).orEmpty() else ""
            val rawElapsed = if (colElapsedTime >= 0) row.getOrNull(colElapsedTime).orEmpty() else ""
            var sec = parseCsvDurationSec(rawMoving, timeIsSecondsByHeader || !rawMoving.contains(':'))
            if (sec <= 0 && rawElapsed.isNotEmpty()) {
                sec = parseCsvDurationSec(rawElapsed, true)
            }
            if (distHeader.contains("(m)") || distHeader.contains("meters") || (km > 250.0 && sec > 0 && sec / (km / 1000.0) >= 120.0)) {
                km /= 1000.0
            }

            val sportRaw = if (colSport >= 0) row.getOrNull(colSport)?.takeIf { it.isNotBlank() } else null
            val title = (if (colTitle >= 0) row.getOrNull(colTitle) else null)?.takeIf { it.isNotBlank() }
                ?: sportRaw ?: "Aktywność #$r"
            val date = formatDateFromAny(raw = if (colDate >= 0) row.getOrNull(colDate) else null)
            val avgHr = if (colAvgHr >= 0) parseLocaleNumber(row.getOrNull(colAvgHr)) else Double.NaN
            val maxHr = if (colMaxHr >= 0) parseLocaleNumber(row.getOrNull(colMaxHr)) else Double.NaN
            val elev = if (colElev >= 0) parseLocaleNumber(row.getOrNull(colElev)) else Double.NaN
            val cad = if (colCadence >= 0) parseLocaleNumber(row.getOrNull(colCadence)) else Double.NaN
            val cal = if (colCalories >= 0) parseLocaleNumber(row.getOrNull(colCalories)) else Double.NaN

            val cand = buildCandidate(
                fileName = fileName,
                title = title,
                date = date,
                kmRaw = km,
                secRaw = sec.toDouble(),
                sportRaw = sportRaw,
                avgHr = avgHr.takeIf { it.isFinite() && it > 30.0 },
                maxHr = maxHr.takeIf { it.isFinite() && it > 30.0 },
                elevGainM = elev.takeIf { it.isFinite() && it >= 0.0 },
                avgCadence = if (cad.isFinite()) normalizeCadence(cad) else null,
                calories = cal.takeIf { it.isFinite() && it > 0.0 },
                source = ActivitySource.CSV,
                idx = r
            )
            if (cand != null) results.add(cand)
        }

        if (results.isEmpty()) {
            throw IllegalArgumentException("Nie znaleziono ważnych aktywności w pliku CSV.")
        }
        return results
    }

    fun findMatchingRun(candidate: ParsedActivityCandidate, existingRuns: List<RunnerRun>): RunnerRun? {
        return existingRuns.firstOrNull { r ->
            if (!r.importHash.isNullOrBlank() && r.importHash == candidate.importHash) return@firstOrNull true
            val kmDiff = abs(r.km - candidate.km)
            val secDiff = abs(r.sec - candidate.sec)
            r.date == candidate.date && kmDiff <= 0.08 && secDiff <= 15
        }
    }

    fun isDuplicateRun(candidate: ParsedActivityCandidate, existingRuns: List<RunnerRun>): Boolean =
        findMatchingRun(candidate, existingRuns) != null

    fun parseActivityBytes(
        files: List<Pair<String, ByteArray>>,
        existingRuns: List<RunnerRun>
    ): BatchParseResult {
        val allCandidates = mutableListOf<ParsedActivityCandidate>()
        val failures = mutableListOf<FileParseFailure>()

        for ((fileName, bytes) in files) {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            try {
                val parsed = when (ext) {
                    "fit" -> parseFitContent(bytes, fileName)
                    "gpx" -> parseGpxContent(bytes.toString(Charsets.UTF_8), fileName)
                    "tcx" -> parseTcxContent(bytes.toString(Charsets.UTF_8), fileName)
                    "csv" -> parseCsvContent(bytes.toString(Charsets.UTF_8), fileName)
                    else -> throw IllegalArgumentException("Nieobsługiwane rozszerzenie (.${ext.ifBlank { "?" }}). Użyj GPX, TCX, FIT lub CSV.")
                }
                allCandidates.addAll(parsed)
            } catch (e: Exception) {
                failures.add(
                    FileParseFailure(
                        fileName = fileName,
                        error = e.message ?: "Nieznany błąd odczytu pliku."
                    )
                )
            }
        }

        val seenKeys = mutableSetOf<String>()
        val annotated = allCandidates.map { cand ->
            val batchKey = "${cand.date}|${(cand.km * 10.0).roundToInt()}|${(cand.sec / 15.0).roundToInt()}"
            val dupExisting = isDuplicateRun(cand, existingRuns)
            val dupBatch = seenKeys.contains(batchKey)
            seenKeys.add(batchKey)
            cand.copy(isDuplicate = dupExisting || dupBatch)
        }.sortedByDescending { it.date }

        return BatchParseResult(candidates = annotated, failures = failures)
    }

    private fun queryDisplayName(cr: ContentResolver, uri: Uri): String {
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "activity.gpx"
    }

    suspend fun parseActivityUris(
        cr: ContentResolver,
        uris: List<Uri>,
        existingRuns: List<RunnerRun>
    ): BatchParseResult = withContext(Dispatchers.IO) {
        val loaded = mutableListOf<Pair<String, ByteArray>>()
        val readFailures = mutableListOf<FileParseFailure>()
        for (uri in uris) {
            val name = queryDisplayName(cr, uri)
            try {
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Nie udało się otworzyć strumienia pliku.")
                loaded.add(name to bytes)
            } catch (e: Exception) {
                readFailures.add(FileParseFailure(name, e.message ?: "Błąd odczytu pliku."))
            }
        }
        val parsed = parseActivityBytes(loaded, existingRuns)
        parsed.copy(failures = readFailures + parsed.failures)
    }
}
