package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.RunalyzeTrendPoint
import com.example.domain.RunnerMath
import com.example.model.RunType
import com.example.model.RunnerRun
import com.example.model.WeatherConstants
import com.example.model.WeatherHour
import com.example.ui.theme.LocalMeteoTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v).replace('.', ',')

@Composable
fun RunTypeDonutChart(
    runs: List<RunnerRun>,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val totals = remember(runs) {
        val map = mutableMapOf(RunType.EASY to 0.0, RunType.TEMPO to 0.0, RunType.RACE to 0.0)
        for (r in runs) {
            if (r.km > 0) {
                val rt = r.runType
                map[rt] = (map[rt] ?: 0.0) + r.km
            }
        }
        map
    }
    val totalKm = totals.values.sum()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(96.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(90.dp)) {
                val strokeWidth = 14.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                if (totalKm <= 0.01) {
                    drawArc(
                        color = palette.borderStrong.copy(alpha = 0.35f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(strokeWidth)
                    )
                } else {
                    var startAngle = -90f
                    RunType.entries.forEach { rt ->
                        val km = totals[rt] ?: 0.0
                        if (km > 0.0) {
                            val sweep = ((km / totalKm) * 360.0).toFloat()
                            val col = WeatherConstants.RUN_TYPE_META[rt]?.color ?: palette.accent
                            drawArc(
                                color = col,
                                startAngle = startAngle,
                                sweepAngle = max(2f, sweep - 2f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(strokeWidth, cap = StrokeCap.Butt)
                            )
                            startAngle += sweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = fmt1(totalKm),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "km",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RunType.entries.forEach { rt ->
                val meta = WeatherConstants.RUN_TYPE_META[rt]!!
                val km = totals[rt] ?: 0.0
                val pct = if (totalKm > 0.01) ((km / totalKm) * 100.0).roundToInt() else 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(meta.color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = meta.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                    Text(
                        text = "${fmt1(km)} km ($pct%)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}

private data class MileageBucket(
    val label: String,
    val fullDateLabel: String,
    val easyKm: Double,
    val tempoKm: Double,
    val raceKm: Double
) {
    val totalKm: Double get() = easyKm + tempoKm + raceKm
}

@Composable
fun MileageSparklineChart(
    runs: List<RunnerRun>,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    var mode by remember { mutableStateOf("week") } // week | month
    var periodOffset by remember { mutableIntStateOf(0) }
    var selectedIdx by remember { mutableIntStateOf(-1) }

    val (periodTitle, buckets) = remember(runs, mode, periodOffset) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayFmt = SimpleDateFormat("dd.MM", Locale("pl", "PL"))
        val monthFmt = SimpleDateFormat("LLLL yyyy", Locale("pl", "PL"))
        val dowNames = arrayOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd")

        if (mode == "week") {
            cal.firstDayOfWeek = Calendar.MONDAY
            val dow = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
            cal.add(Calendar.DAY_OF_MONTH, -dow + periodOffset * 7)
            val startCal = cal.clone() as Calendar
            val endCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }
            val title = "${dayFmt.format(startCal.time)} – ${dayFmt.format(endCal.time)}"

            val list = (0 until 7).map { offset ->
                val c = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
                val key = RunnerMath.localDateStr(c.time)
                val dayRuns = runs.filter { it.date.startsWith(key) }
                MileageBucket(
                    label = dowNames[offset],
                    fullDateLabel = "${dowNames[offset]} ${dayFmt.format(c.time)}",
                    easyKm = dayRuns.filter { it.runType == RunType.EASY }.sumOf { it.km },
                    tempoKm = dayRuns.filter { it.runType == RunType.TEMPO }.sumOf { it.km },
                    raceKm = dayRuns.filter { it.runType == RunType.RACE }.sumOf { it.km }
                )
            }
            title to list
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, periodOffset)
            val title = monthFmt.format(cal.time).replaceFirstChar { it.titlecase(Locale("pl", "PL")) }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val list = (1..maxDay).map { day ->
                val c = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
                val key = RunnerMath.localDateStr(c.time)
                val dayRuns = runs.filter { it.date.startsWith(key) }
                MileageBucket(
                    label = if (day == 1 || day % 5 == 0 || day == maxDay) day.toString() else "",
                    fullDateLabel = dayFmt.format(c.time),
                    easyKm = dayRuns.filter { it.runType == RunType.EASY }.sumOf { it.km },
                    tempoKm = dayRuns.filter { it.runType == RunType.TEMPO }.sumOf { it.km },
                    raceKm = dayRuns.filter { it.runType == RunType.RACE }.sumOf { it.km }
                )
            }
            title to list
        }
    }

    val periodTotal = buckets.sumOf { it.totalKm }
    val maxKm = max(5.0, buckets.maxOfOrNull { it.totalKm } ?: 5.0)
    val easyColor = WeatherConstants.RUN_TYPE_META[RunType.EASY]!!.color
    val tempoColor = WeatherConstants.RUN_TYPE_META[RunType.TEMPO]!!.color
    val raceColor = WeatherConstants.RUN_TYPE_META[RunType.RACE]!!.color

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceMuted)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("week" to "Tydzień", "month" to "Miesiąc").forEach { (id, lbl) ->
                    val active = mode == id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.accent else Color.Transparent)
                            .clickable {
                                mode = id
                                periodOffset = 0
                                selectedIdx = -1
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) palette.accentContrast else palette.textSecondary
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { periodOffset--; selectedIdx = -1 },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Poprzedni okres", tint = palette.textSecondary)
                }
                Text(
                    text = "$periodTitle · ${fmt1(periodTotal)} km",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = { if (periodOffset < 0) { periodOffset++; selectedIdx = -1 } },
                    enabled = periodOffset < 0,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        "Następny okres",
                        tint = if (periodOffset < 0) palette.textSecondary else palette.textMuted.copy(alpha = 0.35f)
                    )
                }
            }
        }

        if (selectedIdx in buckets.indices) {
            val b = buckets[selectedIdx]
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                color = palette.accentSoft,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${b.fullDateLabel}: ${fmt1(b.totalKm)} km" +
                        if (b.totalKm > 0) " (Easy ${fmt1(b.easyKm)} · Tempo ${fmt1(b.tempoKm)} · Start ${fmt1(b.raceKm)})" else " — dzień wolny",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .pointerInput(buckets) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty()) {
                            val idx = ((offset.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                            selectedIdx = if (selectedIdx == idx) -1 else idx
                        }
                    }
                }
        ) {
            val padTop = 8.dp.toPx()
            val padBottom = 8.dp.toPx()
            val chartH = size.height - padTop - padBottom
            val count = max(1, buckets.size)
            val slotW = size.width / count
            val barW = (slotW * if (count <= 7) 0.56f else 0.72f).coerceAtLeast(3f)

            // subtle baseline & midpoint
            drawLine(
                color = palette.borderSubtle,
                start = Offset(0f, size.height - padBottom),
                end = Offset(size.width, size.height - padBottom),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = palette.borderSubtle.copy(alpha = 0.5f),
                start = Offset(0f, padTop + chartH * 0.5f),
                end = Offset(size.width, padTop + chartH * 0.5f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            )

            buckets.forEachIndexed { idx, b ->
                val cx = idx * slotW + slotW / 2f
                val left = cx - barW / 2f
                val isSel = idx == selectedIdx
                if (isSel) {
                    drawRect(
                        color = palette.accent.copy(alpha = 0.14f),
                        topLeft = Offset(idx * slotW, 0f),
                        size = Size(slotW, size.height)
                    )
                }
                if (b.totalKm > 0.0) {
                    var currentBottom = size.height - padBottom
                    val segments = listOf(
                        b.easyKm to easyColor,
                        b.tempoKm to tempoColor,
                        b.raceKm to raceColor
                    )
                    segments.forEach { (km, col) ->
                        if (km > 0.0) {
                            val h = ((km / maxKm) * chartH).toFloat().coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = col,
                                topLeft = Offset(left, currentBottom - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                            currentBottom -= h
                        }
                    }
                } else {
                    drawRoundRect(
                        color = palette.borderSubtle.copy(alpha = 0.5f),
                        topLeft = Offset(left, size.height - padBottom - 2.dp.toPx()),
                        size = Size(barW, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (mode == "week") {
                buckets.forEach { b ->
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }
            } else {
                buckets.filter { it.label.isNotEmpty() }.forEach { b ->
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }
            }
        }
    }
}

@Composable
fun Temperature24hChart(
    hours: List<WeatherHour>,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val slice = remember(hours) { hours.take(24) }
    var selectedIdx by remember(slice) { mutableIntStateOf(-1) }

    if (slice.size < 2) {
        Text("Brak danych godzinowych", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        return
    }

    val minT = slice.minOf { min(it.tempC, it.feelslikeC) } - 1.5
    val maxT = slice.maxOf { max(it.tempC, it.feelslikeC) } + 1.5
    val span = max(4.0, maxT - minT)

    Column(modifier = modifier.fillMaxWidth()) {
        if (selectedIdx in slice.indices) {
            val h = slice[selectedIdx]
            val hh = h.time.split(' ', 'T').getOrNull(1)?.take(5) ?: h.time
            Surface(
                color = palette.accentSoft,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = "$hh · Temp: ${fmt1(h.tempC)}°C · Odczuw.: ${fmt1(h.feelslikeC)}°C",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .pointerInput(slice) {
                    detectTapGestures { offset ->
                        val idx = ((offset.x / size.width) * (slice.size - 1)).roundToInt().coerceIn(0, slice.lastIndex)
                        selectedIdx = if (selectedIdx == idx) -1 else idx
                    }
                }
                .pointerInput(slice) {
                    detectDragGestures { change, _ ->
                        val idx = ((change.position.x / size.width) * (slice.size - 1)).roundToInt().coerceIn(0, slice.lastIndex)
                        selectedIdx = idx
                    }
                }
        ) {
            val padTop = 10.dp.toPx()
            val padBot = 10.dp.toPx()
            val h = size.height - padTop - padBot
            val w = size.width

            fun yFor(t: Double): Float = padTop + ((maxT - t) / span).toFloat() * h
            fun xFor(i: Int): Float = (i.toFloat() / (slice.size - 1)) * w

            // Horizontal guide lines
            for (step in 0..2) {
                val y = padTop + h * (step / 2f)
                drawLine(
                    color = palette.borderSubtle,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (step == 1) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null
                )
            }

            // Area under actual temp
            val fillPath = Path().apply {
                moveTo(xFor(0), size.height - padBot)
                slice.forEachIndexed { idx, item ->
                    lineTo(xFor(idx), yFor(item.tempC))
                }
                lineTo(xFor(slice.lastIndex), size.height - padBot)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.28f), palette.accent.copy(alpha = 0.02f))
                )
            )

            // Feels-like dashed curve
            val feelsPath = Path().apply {
                slice.forEachIndexed { idx, item ->
                    val x = xFor(idx); val y = yFor(item.feelslikeC)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = feelsPath,
                color = palette.statusWarn.copy(alpha = 0.75f),
                style = Stroke(width = 1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            )

            // Temp line
            val tempPath = Path().apply {
                slice.forEachIndexed { idx, item ->
                    val x = xFor(idx); val y = yFor(item.tempC)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = tempPath,
                color = palette.accent,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (selectedIdx in slice.indices) {
                val sx = xFor(selectedIdx)
                val sy = yFor(slice[selectedIdx].tempC)
                drawLine(palette.accent.copy(alpha = 0.6f), Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.2.dp.toPx())
                drawCircle(palette.surfaceSolid, radius = 5.5.dp.toPx(), center = Offset(sx, sy))
                drawCircle(palette.accent, radius = 4.dp.toPx(), center = Offset(sx, sy))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val marks = listOf(0, slice.size / 3, (slice.size * 2) / 3, slice.lastIndex).distinct()
            marks.forEach { idx ->
                val item = slice[idx]
                val hh = item.time.split(' ', 'T').getOrNull(1)?.take(5) ?: ""
                Text(
                    text = "$hh (${item.tempC.roundToInt()}°)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }
    }
}

@Composable
fun Precipitation24hChart(
    hours: List<WeatherHour>,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val slice = remember(hours) { hours.take(24) }
    var selectedIdx by remember(slice) { mutableIntStateOf(-1) }

    if (slice.isEmpty()) {
        Text("Brak danych o opadach", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        return
    }

    val rawMaxMm = slice.maxOf { it.precipMm }
    val axisMaxMm = when {
        rawMaxMm <= 2.0 -> 2.0
        rawMaxMm <= 5.0 -> 5.0
        rawMaxMm <= 10.0 -> 10.0
        rawMaxMm <= 20.0 -> 20.0
        else -> ((rawMaxMm / 10.0).toInt() + 1) * 10.0
    }
    val totalMm = slice.sumOf { it.precipMm }
    val maxProb = slice.maxOf { it.chanceOfRain ?: 0 }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Suma 24h: ${fmt1(totalMm)} mm · Szansa maks.: $maxProb%",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            if (selectedIdx in slice.indices) {
                val h = slice[selectedIdx]
                val hh = h.time.split(' ', 'T').getOrNull(1)?.take(5) ?: ""
                Text(
                    text = "$hh · ${fmt1(h.precipMm)} mm (${h.chanceOfRain ?: 0}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF0EA5E9))
                )
                Text("Opad (mm)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accent)
                )
                Text("Szansa (%)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceMuted.copy(alpha = 0.6f))
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-axis scale (mm)
            Column(
                modifier = Modifier
                    .height(114.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("${fmt1(axisMaxMm)} mm", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("${fmt1(axisMaxMm / 2.0)} mm", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("0 mm", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }

            // Plot Canvas
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(114.dp)
                    .pointerInput(slice) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width) * slice.size).toInt().coerceIn(0, slice.lastIndex)
                            selectedIdx = if (selectedIdx == idx) -1 else idx
                        }
                    }
                    .pointerInput(slice) {
                        detectDragGestures { change, _ ->
                            val idx = ((change.position.x / size.width) * slice.size).toInt().coerceIn(0, slice.lastIndex)
                            selectedIdx = idx
                        }
                    }
            ) {
                val padTop = 8.dp.toPx()
                val padBot = 8.dp.toPx()
                val h = size.height - padTop - padBot
                val w = size.width
                val slotW = w / slice.size
                val barW = (slotW * 0.56f).coerceIn(3.dp.toPx(), 16.dp.toPx())

                // Horizontal grid lines (0%, 50%, 100%)
                for (step in 0..2) {
                    val y = padTop + h * (step / 2f)
                    drawLine(
                        color = palette.borderStrong.copy(alpha = if (step == 2) 0.7f else 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (step < 2) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null
                    )
                }

                // Vertical 6h guide lines
                val gridIndices = listOf(0, slice.size / 4, slice.size / 2, (slice.size * 3) / 4, slice.lastIndex).distinct()
                gridIndices.forEach { gi ->
                    val gx = gi * slotW + slotW / 2f
                    drawLine(
                        color = palette.borderSubtle.copy(alpha = 0.5f),
                        start = Offset(gx, padTop),
                        end = Offset(gx, size.height - padBot),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }

                // Selection column highlight
                if (selectedIdx in slice.indices) {
                    drawRect(
                        color = palette.accent.copy(alpha = 0.16f),
                        topLeft = Offset(selectedIdx * slotW, 0f),
                        size = Size(slotW, size.height)
                    )
                }

                // Probability curve area & line (0..100%)
                val probFill = Path().apply {
                    moveTo(slotW / 2f, size.height - padBot)
                    slice.forEachIndexed { idx, item ->
                        val cx = idx * slotW + slotW / 2f
                        val frac = ((item.chanceOfRain ?: 0) / 100f).coerceIn(0f, 1f)
                        val py = size.height - padBot - frac * h
                        lineTo(cx, py)
                    }
                    lineTo((slice.lastIndex * slotW) + slotW / 2f, size.height - padBot)
                    close()
                }
                drawPath(
                    path = probFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.20f), palette.accent.copy(alpha = 0.02f))
                    )
                )

                val probLine = Path().apply {
                    slice.forEachIndexed { idx, item ->
                        val cx = idx * slotW + slotW / 2f
                        val frac = ((item.chanceOfRain ?: 0) / 100f).coerceIn(0f, 1f)
                        val py = size.height - padBot - frac * h
                        if (idx == 0) moveTo(cx, py) else lineTo(cx, py)
                    }
                }
                drawPath(
                    path = probLine,
                    color = palette.accent.copy(alpha = 0.85f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Precipitation mm bars + baseline ticks
                slice.forEachIndexed { idx, item ->
                    val cx = idx * slotW + slotW / 2f
                    val left = cx - barW / 2f
                    if (item.precipMm > 0.01) {
                        val barH = ((item.precipMm / axisMaxMm) * h).toFloat().coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            color = Color(0xFF0EA5E9),
                            topLeft = Offset(left, size.height - padBot - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    } else {
                        drawLine(
                            color = palette.textMuted.copy(alpha = 0.35f),
                            start = Offset(cx, size.height - padBot),
                            end = Offset(cx, size.height - padBot - 2.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Selected marker dot on probability curve
                if (selectedIdx in slice.indices) {
                    val sx = selectedIdx * slotW + slotW / 2f
                    val frac = ((slice[selectedIdx].chanceOfRain ?: 0) / 100f).coerceIn(0f, 1f)
                    val sy = size.height - padBot - frac * h
                    drawCircle(palette.surfaceSolid, radius = 4.5.dp.toPx(), center = Offset(sx, sy))
                    drawCircle(palette.accent, radius = 3.dp.toPx(), center = Offset(sx, sy))
                }
            }

            // Right Y-axis scale (%)
            Column(
                modifier = Modifier
                    .height(114.dp)
                    .padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start
            ) {
                Text("100%", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                Text("50%", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Text("0%", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 46.dp, end = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val marks = listOf(0, slice.size / 4, slice.size / 2, (slice.size * 3) / 4, slice.lastIndex).distinct()
            marks.forEach { idx ->
                val hh = slice[idx].time.split(' ', 'T').getOrNull(1)?.take(5) ?: ""
                Text(text = hh, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
        }
    }
}

@Composable
fun TrainingLoadChart(
    trend: List<RunalyzeTrendPoint>,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    var windowDays by remember { mutableIntStateOf(60) }
    val slice = remember(trend, windowDays) { trend.takeLast(windowDays) }
    var inspectedIdx by remember(slice) { mutableIntStateOf(-1) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Przebieg CTL / ATL / TSB",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceMuted)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(60, 90).forEach { d ->
                    val active = windowDays == d
                    Box(
                        modifier = Modifier
                            .testTag("load_days_$d")
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.accent else Color.Transparent)
                            .clickable { windowDays = d; inspectedIdx = -1 }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${d}d",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) palette.accentContrast else palette.textSecondary
                        )
                    }
                }
            }
        }

        if (slice.size < 2) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Dodaj lub zaimportuj treningi, aby zobaczyć wykres formy CTL, zmęczenia ATL i świeżości TSB.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            return
        }

        val activePt = if (inspectedIdx in slice.indices) slice[inspectedIdx] else slice.last()
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surfaceMuted)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = activePt.shortDate,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Text(
                text = "CTL ${activePt.ctl.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF3B82F6)
            )
            Text(
                text = "ATL ${activePt.atl.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF97316)
            )
            val tsbSign = if (activePt.tsb > 0) "+${activePt.tsb.roundToInt()}" else activePt.tsb.roundToInt().toString()
            Text(
                text = "TSB $tsbSign",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (activePt.tsb >= 0) Color(0xFF10B981) else Color(0xFFEF4444)
            )
            if (activePt.dayTrimp > 0) {
                Text(
                    text = "TRIMP ${activePt.dayTrimp}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        val maxVal = max(25.0, slice.maxOf { max(max(it.ctl, it.atl), it.tsb) } * 1.08)
        val minVal = min(-10.0, slice.minOf { min(0.0, it.tsb) } * 1.12)
        val span = max(10.0, maxVal - minVal)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(155.dp)
                .pointerInput(slice) {
                    detectTapGestures { offset ->
                        val idx = ((offset.x / size.width) * (slice.size - 1)).roundToInt().coerceIn(0, slice.lastIndex)
                        inspectedIdx = idx
                    }
                }
                .pointerInput(slice) {
                    detectDragGestures { change, _ ->
                        val idx = ((change.position.x / size.width) * (slice.size - 1)).roundToInt().coerceIn(0, slice.lastIndex)
                        inspectedIdx = idx
                    }
                }
        ) {
            val padTop = 8.dp.toPx()
            val padBot = 8.dp.toPx()
            val chartH = size.height - padTop - padBot
            val w = size.width

            fun yFor(v: Double): Float = padTop + ((maxVal - v) / span).toFloat() * chartH
            fun xFor(i: Int): Float = (i.toFloat() / (slice.size - 1)) * w

            val zeroY = yFor(0.0)
            drawLine(
                color = palette.borderStrong,
                start = Offset(0f, zeroY),
                end = Offset(w, zeroY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            )

            // TSB area
            val tsbArea = Path().apply {
                moveTo(xFor(0), zeroY)
                slice.forEachIndexed { idx, pt -> lineTo(xFor(idx), yFor(pt.tsb)) }
                lineTo(xFor(slice.lastIndex), zeroY)
                close()
            }
            drawPath(tsbArea, color = Color(0xFF10B981).copy(alpha = 0.14f))

            // Daily TRIMP vertical ticks along zero line
            val maxDayTrimp = max(80, slice.maxOf { it.dayTrimp })
            slice.forEachIndexed { idx, pt ->
                if (pt.dayTrimp > 0) {
                    val x = xFor(idx)
                    val tickH = (pt.dayTrimp.toFloat() / maxDayTrimp) * (chartH * 0.25f)
                    drawLine(
                        color = palette.textMuted.copy(alpha = 0.28f),
                        start = Offset(x, zeroY),
                        end = Offset(x, zeroY - tickH),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Lines: TSB, ATL, CTL
            fun drawSeries(color: Color, widthDp: Float, selector: (RunalyzeTrendPoint) -> Double) {
                val p = Path().apply {
                    slice.forEachIndexed { idx, pt ->
                        val x = xFor(idx); val y = yFor(selector(pt))
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(p, color = color, style = Stroke(width = widthDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            drawSeries(Color(0xFF10B981), 1.6f) { it.tsb }
            drawSeries(Color(0xFFF97316), 2.1f) { it.atl }
            drawSeries(Color(0xFF3B82F6), 2.6f) { it.ctl }

            if (inspectedIdx in slice.indices) {
                val x = xFor(inspectedIdx)
                drawLine(palette.textMuted.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                drawCircle(Color(0xFF3B82F6), radius = 4.dp.toPx(), center = Offset(x, yFor(activePt.ctl)))
                drawCircle(Color(0xFFF97316), radius = 4.dp.toPx(), center = Offset(x, yFor(activePt.atl)))
                drawCircle(Color(0xFF10B981), radius = 3.5.dp.toPx(), center = Offset(x, yFor(activePt.tsb)))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(slice.first().shortDate, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text(slice[slice.size / 2].shortDate, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text(slice.last().shortDate, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        }
    }
}
