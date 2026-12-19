package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.RunnerMath
import com.example.domain.TrainingZoneItem
import com.example.model.CustomHrZone
import com.example.model.HrZoneId
import com.example.model.LapSplit
import com.example.model.RunnerProfile
import com.example.model.RunnerRun
import com.example.model.TrackPoint
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class TelemetrySample(
    val sec: Int,
    val km: Double,
    val hr: Int?,
    val ele: Double?,
    val paceSec: Int?
)

private val HR_ZONE_COLORS = mapOf(
    HrZoneId.Z1 to Color(0xFF0EA5E9),
    HrZoneId.Z2 to Color(0xFF10B981),
    HrZoneId.Z3 to Color(0xFFF59E0B),
    HrZoneId.Z4 to Color(0xFFF97316),
    HrZoneId.Z5 to Color(0xFFEF4444)
)

private fun fmtPaceVal(paceSec: Int?): String {
    if (paceSec == null || paceSec <= 0) return "--:--"
    return "${paceSec / 60}:${String.format(Locale.US, "%02d", paceSec % 60)}/km"
}

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

private fun buildTelemetrySeries(run: RunnerRun): List<TelemetrySample> {
    val samples = run.hrSamples.orEmpty()
    val pts = run.trackPoints.orEmpty()
    val splits = run.splits.orEmpty()
    val maxKm = max(0.1, run.km)
    val totalSec = max(1, run.sec)

    fun paceFromSplits(km: Double): Int? {
        if (splits.isEmpty()) return run.paceSec.takeIf { it > 0 }
        val sp = splits.firstOrNull { km <= it.kmMarker + 0.01 } ?: splits.last()
        return sp.paceSec.takeIf { it > 0 }
    }

    if (samples.size >= 4) {
        val raw = samples.mapIndexed { idx, s ->
            val km = s.km ?: ((s.sec.toDouble() / totalSec) * maxKm)
            val prev = samples.getOrNull(max(0, idx - 3))
            val next = samples.getOrNull(min(samples.lastIndex, idx + 3))
            val pace = if (prev != null && next != null && prev !== next) {
                val pKm = prev.km ?: ((prev.sec.toDouble() / totalSec) * maxKm)
                val nKm = next.km ?: ((next.sec.toDouble() / totalSec) * maxKm)
                val dKm = nKm - pKm
                val dSec = next.sec - prev.sec
                if (dKm > 0.015 && dSec > 3) (dSec / dKm).roundToInt().coerceIn(135, 900) else paceFromSplits(km)
            } else paceFromSplits(km)

            TelemetrySample(
                sec = s.sec,
                km = km.coerceIn(0.0, maxKm),
                hr = s.hr.takeIf { it in 40..230 },
                ele = s.ele,
                paceSec = pace
            )
        }
        return downsampleTelemetry(raw, 140)
    }

    if (pts.size >= 4) {
        var cumKm = 0.0
        val startMs = pts.first().timeMs
        val raw = pts.mapIndexed { idx, p ->
            if (idx > 0) {
                val prev = pts[idx - 1]
                cumKm += haversineKm(prev.lat, prev.lon, p.lat, p.lon)
            }
            val km = p.distKm ?: cumKm
            val sec = if (startMs != null && p.timeMs != null) {
                ((p.timeMs - startMs) / 1000L).toInt().coerceAtLeast(0)
            } else {
                ((km / maxKm) * totalSec).roundToInt()
            }
            TelemetrySample(sec = sec, km = km, hr = p.hr, ele = p.ele, paceSec = paceFromSplits(km))
        }
        return downsampleTelemetry(raw, 140)
    }

    if (splits.isNotEmpty()) {
        var accSec = 0
        return splits.map { sp ->
            accSec += sp.sec
            TelemetrySample(
                sec = accSec,
                km = sp.kmMarker,
                hr = sp.avgHr ?: run.avgHr,
                ele = null,
                paceSec = sp.paceSec
            )
        }
    }

    return emptyList()
}

private fun downsampleTelemetry(list: List<TelemetrySample>, maxCount: Int): List<TelemetrySample> {
    if (list.size <= maxCount) return list
    val step = list.size.toDouble() / maxCount
    return List(maxCount) { i -> list[(i * step).toInt().coerceIn(0, list.lastIndex)] }
}

private fun zoneForHr(hr: Int, zones: List<TrainingZoneItem>): TrainingZoneItem {
    for (z in zones) {
        if (hr <= z.hrMax) return z
    }
    return zones.last()
}

@Composable
fun WorkoutTelemetryInspector(
    runs: List<RunnerRun>,
    profile: RunnerProfile,
    zones: List<TrainingZoneItem>,
    selectedRun: RunnerRun?,
    onSelectRun: (RunnerRun) -> Unit,
    onSaveProfile: (RunnerProfile) -> Unit,
    onOpenImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val sortedRuns = remember(runs) {
        runs.sortedWith(
            compareByDescending<RunnerRun> {
                (!it.hrSamples.isNullOrEmpty() || !it.splits.isNullOrEmpty() || !it.trackPoints.isNullOrEmpty())
            }.thenByDescending { it.date }
        )
    }

    val activeRun = remember(sortedRuns, selectedRun) {
        if (selectedRun != null && sortedRuns.any { it.id == selectedRun.id }) selectedRun
        else sortedRuns.firstOrNull()
    }

    var dropdownExpanded by remember { mutableStateOf(false) }
    var inspectedKm by remember(activeRun?.id) { mutableStateOf<Double?>(null) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = "Inspektor telemetrii treningu",
            icon = Icons.Default.Timeline,
            subtitle = "Wykres HR, tempa, wysokości, międzyczasy i mapa GPS",
            trailing = {
                if (activeRun != null) {
                    TextButton(onClick = onOpenImport) {
                        Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }
        )

        if (activeRun == null) {
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Brak zapisanych treningów do inspekcji. Zaimportuj plik GPX, TCX, FIT lub CSV, aby zobaczyć szczegółowe wykresy i trasę.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onOpenImport, modifier = Modifier.testTag("telemetry_import_button")) {
                    Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Importuj plik aktywności")
                }
            }
            return
        }

        val currentIdx = sortedRuns.indexOfFirst { it.id == activeRun.id }.coerceAtLeast(0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceMuted)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (currentIdx > 0) onSelectRun(sortedRuns[currentIdx - 1]) },
                enabled = currentIdx > 0
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Nowszy trening")
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { dropdownExpanded = true }
                    .padding(vertical = 8.dp)
            ) {
                val hasTel = !activeRun.hrSamples.isNullOrEmpty() || !activeRun.splits.isNullOrEmpty() || !activeRun.trackPoints.isNullOrEmpty()
                Column {
                    Text(
                        text = activeRun.title?.takeIf { it.isNotBlank() }
                            ?: "${activeRun.date} · ${String.format(Locale.US, "%.2f", activeRun.km)} km",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeRun.date} · ${activeRun.timeStr} · ${RunnerMath.formatPace(activeRun.paceSec, 1.0)}" +
                            if (hasTel) " · Telemetria ✓" else " · Brak szczegółów GPS/HR",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasTel) palette.accent else palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    sortedRuns.take(25).forEach { r ->
                        val label = "${r.date} · ${r.title?.takeIf { it.isNotBlank() } ?: "${r.km} km"} (${r.timeStr})"
                        DropdownMenuItem(
                            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                dropdownExpanded = false
                                onSelectRun(r)
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = { if (currentIdx < sortedRuns.lastIndex) onSelectRun(sortedRuns[currentIdx + 1]) },
                enabled = currentIdx < sortedRuns.lastIndex
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Starszy trening")
            }
        }

        // Summary metrics strip
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeteoSubcard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                Text("Dystans", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${String.format(Locale.US, "%.2f", activeRun.km)} km", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                Text("Czas", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(activeRun.timeStr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                Text("Śr. HR", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(activeRun.avgHr?.let { "$it bpm" } ?: "—", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            MeteoSubcard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                Text("Przewyż.", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text(activeRun.elevGainM?.let { "+$it m" } ?: "—", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
        }

        val series = remember(activeRun) { buildTelemetrySeries(activeRun) }
        val hasHrOrPace = series.any { it.hr != null || it.paceSec != null }
        val splits = activeRun.splits.orEmpty()
        val track = activeRun.trackPoints.orEmpty()

        if (!hasHrOrPace && splits.isEmpty() && track.isEmpty()) {
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Ten wpis nie zawiera zapisu próbek tętna, międzyczasów ani śladu GPS. Wybierz inny bieg powyżej lub zaimportuj plik z zegarka.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            return
        }

        if (hasHrOrPace) {
            HeartRateTelemetrySection(
                run = activeRun,
                series = series,
                profile = profile,
                zones = zones,
                inspectedKm = inspectedKm,
                onInspectKm = { inspectedKm = it },
                onSaveProfile = onSaveProfile
            )
        }

        if (splits.isNotEmpty()) {
            SplitsTelemetrySection(
                splits = splits,
                zones = zones,
                inspectedKm = inspectedKm,
                onSelectSplit = { sp ->
                    inspectedKm = if (inspectedKm != null && kotlin.math.abs(inspectedKm!! - sp.kmMarker) < 0.15) null else sp.kmMarker
                }
            )
        }

        if (track.size >= 2) {
            RouteMapTelemetrySection(
                track = track,
                zones = zones,
                inspectedKm = inspectedKm
            )
        }
    }
}

@Composable
private fun HeartRateTelemetrySection(
    run: RunnerRun,
    series: List<TelemetrySample>,
    profile: RunnerProfile,
    zones: List<TrainingZoneItem>,
    inspectedKm: Double?,
    onInspectKm: (Double?) -> Unit,
    onSaveProfile: (RunnerProfile) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var showPace by remember { mutableStateOf(true) }
    var showEle by remember { mutableStateOf(true) }
    var xAxisMode by remember { mutableStateOf("km") } // km | time
    var editingZones by remember { mutableStateOf(false) }

    val hrPoints = series.mapNotNull { it.hr }
    val hasHr = hrPoints.size >= 2
    val hasEle = series.count { it.ele != null } >= 4
    val hasPace = series.count { it.paceSec != null } >= 2

    val minHr = max(70, (hrPoints.minOrNull() ?: 110) - 8)
    val maxHr = min(230, max(zones.last().hrMax + 5, (hrPoints.maxOrNull() ?: 185) + 6))
    val hrSpan = max(20, maxHr - minHr)

    val eles = series.mapNotNull { it.ele }
    val minEle = (eles.minOrNull() ?: 0.0) - 3.0
    val maxEle = (eles.maxOrNull() ?: 50.0) + 5.0
    val eleSpan = max(8.0, maxEle - minEle)

    val paces = series.mapNotNull { it.paceSec }
    val minPace = (paces.minOrNull() ?: 220) - 10 // faster = top
    val maxPace = (paces.maxOrNull() ?: 420) + 15
    val paceSpan = max(30, maxPace - minPace)

    val maxKm = max(0.2, series.lastOrNull()?.km ?: run.km)
    val maxSec = max(10, series.lastOrNull()?.sec ?: run.sec)

    val selectedSample = remember(series, inspectedKm) {
        val target = inspectedKm ?: return@remember null
        series.minByOrNull { kotlin.math.abs(it.km - target) }
    }

    val zoneDistribution = remember(series, zones) {
        val counts = MutableList(5) { 0 }
        var total = 0
        series.forEach { s ->
            val hr = s.hr ?: return@forEach
            val z = zoneForHr(hr, zones)
            val idx = zones.indexOfFirst { it.id == z.id }.coerceIn(0, 4)
            counts[idx]++
            total++
        }
        counts.mapIndexed { idx, c ->
            val pct = if (total > 0) ((c.toDouble() / total) * 100.0).roundToInt() else 0
            Triple(zones[idx], pct, ((c.toDouble() / max(1, total)) * (run.sec / 60.0)).roundToInt())
        }
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Favorite, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (hasHr) "Tętno, Tempo i Wysokość" else "Tempo i Wysokość",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
            }
            TextButton(onClick = { editingZones = !editingZones }) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (editingZones) "Zamknij strefy" else "Strefy HR")
            }
        }

        // Toggle pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasPace) {
                SmallTogglePill("Tempo", showPace) { showPace = !showPace }
            }
            if (hasEle) {
                SmallTogglePill("Wysokość", showEle) { showEle = !showEle }
            }
            Spacer(Modifier.weight(1f))
            SmallTogglePill(if (xAxisMode == "km") "Oś: km" else "Oś: czas", true) {
                xAxisMode = if (xAxisMode == "km") "time" else "km"
            }
        }

        if (selectedSample != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", selectedSample.km)} km · ${RunnerMath.secondsToTimeString(selectedSample.sec)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                selectedSample.hr?.let { hr ->
                    val z = zoneForHr(hr, zones)
                    Text(
                        text = "$hr bpm (${z.id.wire})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = HR_ZONE_COLORS[z.id] ?: palette.accent
                    )
                }
                selectedSample.paceSec?.let { p ->
                    Text(
                        text = fmtPaceVal(p),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                selectedSample.ele?.let { el ->
                    Text(
                        text = "${el.roundToInt()} m",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .pointerInput(series) {
                    detectTapGestures { offset ->
                        if (series.isNotEmpty()) {
                            val frac = (offset.x / size.width).coerceIn(0f, 1f)
                            onInspectKm(frac * maxKm)
                        }
                    }
                }
                .pointerInput(series) {
                    detectDragGestures { change, _ ->
                        if (series.isNotEmpty()) {
                            val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                            onInspectKm(frac * maxKm)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            fun xFor(s: TelemetrySample): Float {
                val frac = if (xAxisMode == "km") (s.km / maxKm).toFloat() else (s.sec.toFloat() / maxSec)
                return frac.coerceIn(0f, 1f) * w
            }
            fun yHr(hr: Int): Float = (h - ((hr - minHr).toFloat() / hrSpan) * h).coerceIn(4f, h - 4f)
            fun yEle(ele: Double): Float = (h - ((ele - minEle) / eleSpan).toFloat() * h * 0.65f).coerceIn(4f, h)
            fun yPace(p: Int): Float = (((p - minPace).toFloat() / paceSpan) * h).coerceIn(6f, h - 6f)

            // Zone horizontal background bands
            if (hasHr) {
                zones.forEach { z ->
                    val topY = yHr(min(maxHr, z.hrMax))
                    val botY = yHr(max(minHr, z.hrMin))
                    val col = HR_ZONE_COLORS[z.id] ?: palette.accent
                    if (botY > topY) {
                        drawRect(
                            color = col.copy(alpha = 0.08f),
                            topLeft = Offset(0f, topY),
                            size = Size(w, botY - topY)
                        )
                        drawLine(
                            color = col.copy(alpha = 0.30f),
                            start = Offset(0f, topY),
                            end = Offset(w, topY),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        )
                    }
                }
            }

            // Elevation filled area
            if (showEle && hasEle) {
                val eleSamples = series.filter { it.ele != null }
                val elePath = Path().apply {
                    moveTo(xFor(eleSamples.first()), h)
                    eleSamples.forEach { s -> lineTo(xFor(s), yEle(s.ele!!)) }
                    lineTo(xFor(eleSamples.last()), h)
                    close()
                }
                drawPath(elePath, color = Color(0xFF64748B).copy(alpha = 0.22f))
            }

            // Pace dashed curve
            if (showPace && hasPace) {
                val pSamples = series.filter { it.paceSec != null }
                val pacePath = Path().apply {
                    pSamples.forEachIndexed { idx, s ->
                        val x = xFor(s); val y = yPace(s.paceSec!!)
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = pacePath,
                    color = Color(0xFF38BDF8),
                    style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                )
            }

            // HR segmented zone-colored curve
            if (hasHr) {
                val hSamples = series.filter { it.hr != null }
                for (i in 1 until hSamples.size) {
                    val prev = hSamples[i - 1]
                    val curr = hSamples[i]
                    val z = zoneForHr(curr.hr!!, zones)
                    drawLine(
                        color = HR_ZONE_COLORS[z.id] ?: palette.accent,
                        start = Offset(xFor(prev), yHr(prev.hr!!)),
                        end = Offset(xFor(curr), yHr(curr.hr!!)),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Inspected crosshair
            if (selectedSample != null) {
                val sx = xFor(selectedSample)
                drawLine(palette.textPrimary.copy(alpha = 0.55f), Offset(sx, 0f), Offset(sx, h), strokeWidth = 1.2.dp.toPx())
                selectedSample.hr?.let { hr ->
                    drawCircle(palette.surfaceSolid, radius = 5.dp.toPx(), center = Offset(sx, yHr(hr)))
                    drawCircle(HR_ZONE_COLORS[zoneForHr(hr, zones).id] ?: palette.accent, radius = 3.5.dp.toPx(), center = Offset(sx, yHr(hr)))
                }
            }
        }

        if (hasHr) {
            Spacer(Modifier.height(10.dp))
            Text("Czas w strefach tętna", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = palette.textSecondary)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceSolid)
            ) {
                zoneDistribution.forEach { (z, pct, _) ->
                    if (pct > 0) {
                        Box(
                            modifier = Modifier
                                .weight(pct.toFloat())
                                .height(10.dp)
                                .background(HR_ZONE_COLORS[z.id] ?: palette.accent)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                zoneDistribution.forEach { (z, pct, mins) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(z.id.wire, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = HR_ZONE_COLORS[z.id] ?: palette.accent)
                        Text("$pct% (${mins}m)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                }
            }
        }

        if (editingZones) {
            Spacer(Modifier.height(10.dp))
            InlineHrZonesEditor(
                profile = profile,
                zones = zones,
                onSave = { updated ->
                    onSaveProfile(updated)
                    editingZones = false
                }
            )
        }
    }
}

@Composable
private fun InlineHrZonesEditor(
    profile: RunnerProfile,
    zones: List<TrainingZoneItem>,
    onSave: (RunnerProfile) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var drafts by remember(zones) {
        mutableStateOf(zones.map { CustomHrZone(it.id.wire, it.hrMin, it.hrMax) })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceSolid)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Edycja progów stref tętna (bpm)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        drafts.forEachIndexed { idx, z ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(z.id, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = HR_ZONE_COLORS[HrZoneId.fromWire(z.id)] ?: palette.accent, modifier = Modifier.width(26.dp))
                OutlinedTextField(
                    value = z.hrMin.toString(),
                    onValueChange = { v ->
                        val n = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                        drafts = drafts.toMutableList().also { it[idx] = z.copy(hrMin = n) }
                    },
                    label = { Text("Min") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = z.hrMax.toString(),
                    onValueChange = { v ->
                        val n = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                        drafts = drafts.toMutableList().also { it[idx] = z.copy(hrMax = n) }
                    },
                    label = { Text("Max") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onSave(profile.copy(customHrZones = null)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Karvonen (Auto)")
            }
            Button(
                onClick = { onSave(profile.copy(customHrZones = drafts)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Zapisz strefy")
            }
        }
    }
}

@Composable
private fun SmallTogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        color = if (active) palette.accentSoft else palette.surfaceSolid,
        shape = RoundedCornerShape(999.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (active) palette.accent else palette.textMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SplitsTelemetrySection(
    splits: List<LapSplit>,
    zones: List<TrainingZoneItem>,
    inspectedKm: Double?,
    onSelectSplit: (LapSplit) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val validPaces = splits.mapNotNull { it.paceSec.takeIf { p -> p > 0 } }
    val minPace = validPaces.minOrNull() ?: 240
    val maxPace = max(minPace + 30, validPaces.maxOrNull() ?: 420)

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Międzyczasy (Splits · ${splits.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("KM", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.width(38.dp))
            Text("Tempo", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.weight(1f))
            Text("HR", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.width(56.dp))
            Text("Elev", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.width(46.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            splits.forEach { sp ->
                val isSelected = inspectedKm != null && kotlin.math.abs(inspectedKm - sp.kmMarker) < 0.15
                val isFastest = sp.paceSec > 0 && sp.paceSec == minPace
                val barFrac = (1f - ((sp.paceSec - minPace).toFloat() / max(1, maxPace - minPace))).coerceIn(0.18f, 1f)
                val hrColor = sp.avgHr?.let { HR_ZONE_COLORS[zoneForHr(it, zones).id] } ?: palette.textSecondary

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) palette.accentSoft else Color.Transparent)
                        .clickable { onSelectSplit(sp) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sp.kmMarker % 1.0 == 0.0) "${sp.kmMarker.toInt()}" else String.format(Locale.US, "%.1f", sp.kmMarker),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        modifier = Modifier.width(38.dp)
                    )
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = fmtPaceVal(sp.paceSec) + if (isFastest) " ★" else "",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isFastest) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isFastest) palette.accent else palette.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFrac)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isFastest) palette.accent else Color(0xFF0EA5E9).copy(alpha = 0.7f))
                        )
                    }
                    Text(
                        text = sp.avgHr?.let { "$it" } ?: "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = hrColor,
                        modifier = Modifier.width(56.dp)
                    )
                    Text(
                        text = sp.elevationGain?.let { "+$it" } ?: "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        modifier = Modifier.width(46.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteMapTelemetrySection(
    track: List<TrackPoint>,
    zones: List<TrainingZoneItem>,
    inspectedKm: Double?
) {
    val palette = LocalMeteoTheme.current
    var colorMode by remember { mutableStateOf("route") } // route | hr | ele
    var zoomDelta by remember { mutableIntStateOf(0) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Wybór mapy: zapamiętywany na telefonie (osm | cyclosm | topo | custom)
    val mapContext = LocalContext.current
    val mapPrefs = remember { mapContext.getSharedPreferences("meteorun_map", android.content.Context.MODE_PRIVATE) }
    var mapSource by remember { mutableStateOf(mapPrefs.getString("source", "osm") ?: "osm") }
    var customUrl by remember { mutableStateOf(mapPrefs.getString("custom_url", "").orEmpty()) }
    var customDialogOpen by remember { mutableStateOf(false) }
    fun isValidTileUrl(u: String) =
        u.startsWith("https://") && u.contains("{z}") && u.contains("{x}") && u.contains("{y}")
    val activeSource = if (mapSource == "custom" && !isValidTileUrl(customUrl)) "osm" else mapSource
    val mapAttribution = when (activeSource) {
        "cyclosm" -> "© OpenStreetMap · CyclOSM"
        "topo" -> "© OpenStreetMap · SRTM · OpenTopoMap (CC-BY-SA)"
        "custom" -> "Mapa: własne źródło"
        else -> "© OpenStreetMap"
    }

    val hasHr = remember(track) { track.any { it.hr != null } }
    val hasEle = remember(track) { track.any { it.ele != null } }

    LaunchedEffect(track) {
        zoomDelta = 0
        panOffset = Offset.Zero
    }

    val bounds = remember(track) {
        val minLat = track.minOf { it.lat }
        val maxLat = track.maxOf { it.lat }
        val minLon = track.minOf { it.lon }
        val maxLon = track.maxOf { it.lon }
        val minEle = track.mapNotNull { it.ele }.minOrNull() ?: 0.0
        val maxEle = track.mapNotNull { it.ele }.maxOrNull() ?: 100.0
        Triple(minLat to maxLat, minLon to maxLon, minEle to max(minEle + 5.0, maxEle))
    }

    val kmMarkers = remember(track) {
        val out = mutableListOf<Pair<Int, TrackPoint>>()
        var acc = 0.0
        var nextKm = 1
        track.forEachIndexed { idx, pt ->
            if (idx > 0) acc += haversineKm(track[idx - 1].lat, track[idx - 1].lon, pt.lat, pt.lon)
            val d = pt.distKm ?: acc
            if (d >= nextKm) {
                out.add(nextKm to pt)
                nextKm++
            }
        }
        out
    }

    val inspectedPt = remember(track, inspectedKm) {
        val target = inspectedKm ?: return@remember null
        var acc = 0.0
        var bestPt = track.first()
        var bestDiff = Double.MAX_VALUE
        track.forEachIndexed { idx, pt ->
            if (idx > 0) acc += haversineKm(track[idx - 1].lat, track[idx - 1].lon, pt.lat, pt.lon)
            val d = pt.distKm ?: acc
            val diff = kotlin.math.abs(d - target)
            if (diff < bestDiff) {
                bestDiff = diff
                bestPt = pt
            }
        }
        bestPt
    }

    if (customDialogOpen) {
        var draft by remember { mutableStateOf(customUrl) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { customDialogOpen = false },
            title = { Text("Własna mapa (kafelki)") },
            text = {
                Column {
                    Text(
                        "Wklej adres kafelków z {z}, {x} i {y}, np. https://serwer/{z}/{x}/{y}.png. " +
                            "Klucz API wpisany w adresie zapisze się tylko na tym telefonie.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        isError = draft.isNotBlank() && !isValidTileUrl(draft.trim()),
                        label = { Text("Adres kafelków") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = isValidTileUrl(draft.trim()),
                    onClick = {
                        val d = draft.trim()
                        customUrl = d
                        mapSource = "custom"
                        mapPrefs.edit().putString("custom_url", d).putString("source", "custom").apply()
                        customDialogOpen = false
                    }
                ) { Text("Zapisz") }
            },
            dismissButton = { TextButton(onClick = { customDialogOpen = false }) { Text("Anuluj") } }
        )
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Map, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mapa trasy GPS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallTogglePill("Trasa", colorMode == "route") { colorMode = "route" }
                if (hasHr) SmallTogglePill("Wg HR", colorMode == "hr") { colorMode = "hr" }
                if (hasEle) SmallTogglePill("Wg wys.", colorMode == "ele") { colorMode = "ele" }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("osm" to "OSM", "cyclosm" to "Rower", "topo" to "Topo").forEach { (id, label) ->
                SmallTogglePill(label, activeSource == id) {
                    mapSource = id
                    mapPrefs.edit().putString("source", id).apply()
                }
            }
            SmallTogglePill("Własna", activeSource == "custom") { customDialogOpen = true }
        }

        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (palette.isDark) Color(0xFF0F172A) else Color(0xFFE2E8F0))
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                .clipToBounds()
                .pointerInput(zoomDelta) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (zoomDelta > 0) {
                            panOffset += dragAmount
                        }
                    }
                }
        ) {
            val boxW = constraints.maxWidth.toFloat()
            val boxH = constraints.maxHeight.toFloat()
            val (latPair, lonPair, elePair) = bounds

            fun lonToWorldX(lon: Double, z: Int): Double = ((lon + 180.0) / 360.0) * 256.0 * (1 shl z)
            fun latToWorldY(lat: Double, z: Int): Double {
                val sinLat = sin(Math.toRadians(lat.coerceIn(-85.0, 85.0)))
                val y = 0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)
                return y * 256.0 * (1 shl z)
            }

            // Pick auto zoom level fitting bounding box
            val baseZoom = remember(latPair, lonPair, boxW, boxH) {
                var chosen = 12
                for (z in 16 downTo 6) {
                    val wx = lonToWorldX(lonPair.second, z) - lonToWorldX(lonPair.first, z)
                    val wy = latToWorldY(latPair.first, z) - latToWorldY(latPair.second, z)
                    if (wx <= boxW * 0.78 && wy <= boxH * 0.78) {
                        chosen = z
                        break
                    }
                }
                chosen
            }
            val effZoom = (baseZoom + zoomDelta).coerceIn(6, 17)

            val centerWorldX = (lonToWorldX(lonPair.first, effZoom) + lonToWorldX(lonPair.second, effZoom)) / 2.0
            val centerWorldY = (latToWorldY(latPair.first, effZoom) + latToWorldY(latPair.second, effZoom)) / 2.0

            fun worldToScreen(wx: Double, wy: Double): Offset {
                val sx = (wx - centerWorldX + boxW / 2.0 + panOffset.x).toFloat()
                val sy = (wy - centerWorldY + boxH / 2.0 + panOffset.y).toFloat()
                return Offset(sx, sy)
            }

            // Render OSM tiles behind Canvas
            val tileSizeDp = with(LocalDensity.current) { 256f.toDp() }
            val startTileX = floor((centerWorldX - boxW / 2.0 - panOffset.x) / 256.0).toInt()
            val endTileX = floor((centerWorldX + boxW / 2.0 - panOffset.x) / 256.0).toInt()
            val startTileY = floor((centerWorldY - boxH / 2.0 - panOffset.y) / 256.0).toInt()
            val endTileY = floor((centerWorldY + boxH / 2.0 - panOffset.y) / 256.0).toInt()
            val maxTile = (1 shl effZoom)

            for (tx in startTileX..endTileX) {
                for (ty in startTileY..endTileY) {
                    if (ty < 0 || ty >= maxTile) continue
                    val normX = ((tx % maxTile) + maxTile) % maxTile
                    val pos = worldToScreen(tx * 256.0, ty * 256.0)
                    val url = when (activeSource) {
                        "cyclosm" -> "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/$effZoom/$normX/$ty.png"
                        "topo" -> "https://a.tile.opentopomap.org/$effZoom/$normX/$ty.png"
                        "custom" -> customUrl
                            .replace("{s}", "a")
                            .replace("{z}", effZoom.toString())
                            .replace("{x}", normX.toString())
                            .replace("{y}", ty.toString())
                        else -> "https://tile.openstreetmap.org/$effZoom/$normX/$ty.png"
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .setHeader("User-Agent", "MeteoRun-Android/2.0")
                            .crossfade(false)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                            .size(tileSizeDp),
                        alpha = if (palette.isDark) 0.58f else 0.92f
                    )
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val screenPts = track.map { pt ->
                    worldToScreen(lonToWorldX(pt.lon, effZoom), latToWorldY(pt.lat, effZoom))
                }
                if (screenPts.size >= 2) {
                    // Subtle halo
                    val fullPath = Path().apply {
                        screenPts.forEachIndexed { idx, p -> if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                    }
                    drawPath(
                        path = fullPath,
                        color = Color.White.copy(alpha = 0.85f),
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    if (colorMode == "route") {
                        drawPath(
                            path = fullPath,
                            color = palette.accent,
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    } else {
                        for (i in 1 until track.size) {
                            val pt = track[i]
                            val col = when {
                                colorMode == "hr" && pt.hr != null -> HR_ZONE_COLORS[zoneForHr(pt.hr, zones).id] ?: palette.accent
                                colorMode == "ele" && pt.ele != null -> {
                                    val t = ((pt.ele - elePair.first) / (elePair.second - elePair.first)).toFloat().coerceIn(0f, 1f)
                                    if (t < 0.5f) lerp(Color(0xFF10B981), Color(0xFFF59E0B), t * 2f)
                                    else lerp(Color(0xFFF59E0B), Color(0xFFEF4444), (t - 0.5f) * 2f)
                                }
                                else -> palette.accent
                            }
                            drawLine(
                                color = col,
                                start = screenPts[i - 1],
                                end = screenPts[i],
                                strokeWidth = 3.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Km dots
                    kmMarkers.forEach { (_, pt) ->
                        val p = worldToScreen(lonToWorldX(pt.lon, effZoom), latToWorldY(pt.lat, effZoom))
                        drawCircle(Color.White, radius = 4.dp.toPx(), center = p)
                        drawCircle(palette.accent, radius = 2.5.dp.toPx(), center = p)
                    }

                    // Start & Finish pins
                    val startP = screenPts.first()
                    val endP = screenPts.last()
                    drawCircle(Color.White, radius = 7.dp.toPx(), center = startP)
                    drawCircle(Color(0xFF10B981), radius = 5.dp.toPx(), center = startP)
                    drawCircle(Color.White, radius = 7.dp.toPx(), center = endP)
                    drawCircle(Color(0xFFEF4444), radius = 5.dp.toPx(), center = endP)

                    // Inspected sync cursor
                    inspectedPt?.let { ip ->
                        val p = worldToScreen(lonToWorldX(ip.lon, effZoom), latToWorldY(ip.lat, effZoom))
                        drawCircle(Color.White, radius = 8.dp.toPx(), center = p)
                        drawCircle(Color(0xFF0EA5E9), radius = 5.5.dp.toPx(), center = p)
                    }
                }
            }

            // Zoom controls overlay
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MapCtrlBtn(Icons.Default.Add, "Przybliż") { if (effZoom < 17) zoomDelta++ }
                MapCtrlBtn(Icons.Default.Remove, "Oddal") {
                    if (effZoom > 6) zoomDelta--
                    if (zoomDelta <= 0) panOffset = Offset.Zero
                }
                if (zoomDelta != 0 || panOffset != Offset.Zero) {
                    MapCtrlBtn(Icons.Default.MyLocation, "Resetuj widok") {
                        zoomDelta = 0
                        panOffset = Offset.Zero
                    }
                }
            }

            // Legend bottom-left
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                color = palette.surfaceSolid.copy(alpha = 0.9f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "● Start  ● Meta  $mapAttribution",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MapCtrlBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = palette.surfaceSolid.copy(alpha = 0.92f),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
        }
    }
}
