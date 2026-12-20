package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.ModelHints
import com.example.data.network.ProvinceAlertSummary
import com.example.data.network.RsoService
import com.example.data.network.SlipperyHintState
import com.example.data.network.StormHintState
import com.example.data.network.StormService
import com.example.model.ConvectiveStormTelemetry
import com.example.model.PolandMapData
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertCategory
import com.example.model.RegionalAlertSeverity
import com.example.model.RegionalWarningsState
import com.example.model.VoivodeshipId
import com.example.model.WeatherApiResponse
import com.example.model.WeatherLocation
import com.example.ui.components.MeteoCard
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import java.util.Locale
import kotlin.math.min

@Composable
fun AlertHazardBadge(
    title: String,
    category: RegionalAlertCategory,
    severity: RegionalAlertSeverity,
    degree: Int?,
    modifier: Modifier = Modifier
) {
    val norm = title.lowercase()
    val icon: ImageVector = when {
        category == RegionalAlertCategory.SECURITY -> Icons.Default.Security
        norm.contains("burz") || norm.contains("thunder") -> Icons.Default.Thunderstorm
        norm.contains("oblodz") || norm.contains("szad") || norm.contains("gołoled") || norm.contains("ice") -> Icons.Default.AcUnit
        norm.contains("śnieg") || norm.contains("snieg") || norm.contains("zamie") -> Icons.Default.AcUnit
        norm.contains("mróz") || norm.contains("mroz") || norm.contains("upał") || norm.contains("upal") || norm.contains("temp") -> Icons.Default.Thermostat
        norm.contains("wiatr") || norm.contains("wichur") || norm.contains("wind") -> Icons.Default.Air
        norm.contains("deszcz") || norm.contains("opad") || norm.contains("rain") -> Icons.Default.WaterDrop
        norm.contains("mgł") || norm.contains("mgla") || norm.contains("fog") -> Icons.Default.VisibilityOff
        category == RegionalAlertCategory.HYDRO || norm.contains("wezbr") || norm.contains("rzek") -> Icons.Default.Waves
        category == RegionalAlertCategory.AIR || norm.contains("smog") || norm.contains("pm10") -> Icons.Default.Cloud
        category == RegionalAlertCategory.ROAD || norm.contains("drog") -> Icons.Default.DirectionsCar
        norm.contains("pożar") || norm.contains("pozar") -> Icons.Default.LocalFireDepartment
        else -> Icons.Default.Warning
    }

    val sevCol = when (severity) {
        RegionalAlertSeverity.HIGH -> Color(0xFFEF4444)
        RegionalAlertSeverity.MEDIUM -> Color(0xFFF97316)
        RegionalAlertSeverity.LOW -> Color(0xFFFACC15)
        RegionalAlertSeverity.INFO -> Color(0xFF38BDF8)
    }
    val degText = when {
        category == RegionalAlertCategory.SECURITY || (severity == RegionalAlertSeverity.HIGH && norm.contains("rcb")) -> "RCB"
        degree != null -> "${degree}°"
        severity == RegionalAlertSeverity.HIGH -> "3°"
        severity == RegionalAlertSeverity.MEDIUM -> "2°"
        severity == RegionalAlertSeverity.LOW -> "1°"
        else -> "i"
    }

    Box(modifier = modifier.size(44.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(sevCol.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = sevCol, modifier = Modifier.size(22.dp))
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomEnd),
            color = sevCol,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = degText,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun PolandRsoMapWidget(
    rsoState: RegionalWarningsState,
    activeProvince: VoivodeshipId?,
    isPoland: Boolean,
    location: WeatherLocation?,
    cityLat: Double?,
    cityLon: Double?,
    cityName: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val activeSummary = remember(rsoState.alerts, rsoState.notices, activeProvince, location, isPoland) {
        if (!isPoland || activeProvince == null) null
        else {
            val combined = RsoService.mergeAlertsAndRcbNotices(rsoState.alerts, rsoState.notices)
            val resolved = RsoService.resolveAlertsForLocation(combined, location)
            RsoService.summarizeAlertsByProvince(resolved)[activeProvince]
        }
    }
    val activeFeat = remember(activeProvince) {
        activeProvince?.let { PolandMapData.VOIVODESHIP_BY_ID[it] }
    }

    val parsedPaths = remember {
        PolandMapData.VOIVODESHIPS.associate { feat ->
            feat.id to PathParser().parsePathString(feat.path).toPath()
        }
    }

    val sourcesComplete = rsoState.rsoLoaded && rsoState.imgwLoaded

    fun colorForSeverity(sev: RegionalAlertSeverity?): Color = when (sev) {
        RegionalAlertSeverity.HIGH -> Color(0xFFEF4444)
        RegionalAlertSeverity.MEDIUM -> Color(0xFFF97316)
        RegionalAlertSeverity.LOW -> Color(0xFFFACC15)
        RegionalAlertSeverity.INFO -> Color(0xFF38BDF8)
        null -> (if (sourcesComplete) palette.statusGood else palette.textMuted).copy(alpha = 0.35f)
    }

    MeteoCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = if (activeFeat != null) "Mapa RSO · ${activeFeat.displayName}" else "Mapa RSO · Aktywna lokalizacja",
            icon = Icons.Default.Map,
            subtitle = if (rsoState.loading) "Odświeżanie RSO i IMGW-PIB…"
            else listOfNotNull(
                "Tylko aktywna lokalizacja",
                if (rsoState.imgwLoaded) "IMGW ✓" else null,
                if (rsoState.rsoLoaded) "RSO ✓" else null
            ).joinToString(" · "),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ToneBadge(text = "Aktywna", tone = "accent")
                    if (rsoState.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
                    } else {
                        IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Refresh, "Odśwież ostrzeżenia", tint = palette.accent)
                        }
                    }
                }
            }
        )

        Spacer(Modifier.height(10.dp))

        if (!isPoland) {
            MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Text(
                    text = if (!cityName.isNullOrBlank()) {
                        "Aktywna lokalizacja ($cityName) znajduje się poza Polską — mapa RSO i IMGW-PIB dotyczy wyłącznie aktywnej lokalizacji na terenie Polski."
                    } else {
                        "Wybrana lokalizacja znajduje się poza Polską — mapa RSO dotyczy wyłącznie aktywnej lokalizacji w Polsce."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            return@MeteoCard
        }

        if (activeProvince == null || activeFeat == null) {
            MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Text(
                    text = "Oczekiwanie na przypisanie aktywnej lokalizacji do województwa…",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            return@MeteoCard
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PolandMapData.VIEWBOX_WIDTH / PolandMapData.VIEWBOX_HEIGHT)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceMuted)
                .padding(6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale = min(size.width / PolandMapData.VIEWBOX_WIDTH, size.height / PolandMapData.VIEWBOX_HEIGHT)
                val offX = (size.width - PolandMapData.VIEWBOX_WIDTH * scale) / 2f
                val offY = (size.height - PolandMapData.VIEWBOX_HEIGHT * scale) / 2f

                withTransform({
                    translate(offX, offY)
                    scale(scale, scale, pivot = Offset.Zero)
                }) {
                    // Subtle neutral silhouette for non-active regions (no alert colors, no counts)
                    val neutralFill = if (palette.isDark) Color(0xFF1E293B).copy(alpha = 0.35f) else Color(0xFFCBD5E1).copy(alpha = 0.40f)
                    val neutralStroke = if (palette.isDark) Color(0xFF334155).copy(alpha = 0.6f) else Color(0xFF94A3B8).copy(alpha = 0.55f)
                    PolandMapData.VOIVODESHIPS.forEach { feat ->
                        if (feat.id == activeProvince) return@forEach
                        val p = parsedPaths[feat.id] ?: return@forEach
                        drawPath(path = p, color = neutralFill)
                        drawPath(
                            path = p,
                            color = neutralStroke,
                            style = Stroke(width = 0.85f, join = StrokeJoin.Round)
                        )
                    }

                    // Active location's province ONLY (no shortLabel or count text on map)
                    val activePath = parsedPaths[activeProvince]
                    if (activePath != null) {
                        val sev = activeSummary?.maxSeverity
                        val fillCol = colorForSeverity(sev)
                        drawPath(path = activePath, color = fillCol.copy(alpha = if (sev != null) 0.88f else 0.72f))
                        drawPath(
                            path = activePath,
                            color = palette.accent,
                            style = Stroke(width = 3.4f, join = StrokeJoin.Round)
                        )
                    }

                    // Active city location pin inside Poland
                    if (cityLat != null && cityLon != null) {
                        val (px, py) = PolandMapData.latLonToPolandMapPoint(cityLat, cityLon)
                        if (px in 0f..PolandMapData.VIEWBOX_WIDTH && py in 0f..PolandMapData.VIEWBOX_HEIGHT) {
                            drawCircle(palette.accent.copy(alpha = 0.28f), radius = 13f, center = Offset(px, py))
                            drawCircle(Color.White, radius = 7.5f, center = Offset(px, py))
                            drawCircle(palette.accent, radius = 5f, center = Offset(px, py))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot("3° Alarm", Color(0xFFEF4444))
            LegendDot("2° Ostrz.", Color(0xFFF97316))
            LegendDot("1° Ostrz.", Color(0xFFFACC15))
            LegendDot("Spokojnie", palette.statusGood)
        }

        Spacer(Modifier.height(8.dp))
        MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
            val countyLabel = location?.county?.takeIf { it.isNotBlank() }
            Text(
                text = buildString {
                    append("Aktywna lokalizacja: ")
                    if (!cityName.isNullOrBlank()) append("$cityName · ")
                    if (countyLabel != null) append("$countyLabel · ")
                    append("woj. ${activeFeat.displayName}")
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            val found = if (activeSummary != null && activeSummary.count > 0) {
                "Aktywne/nadchodzące alerty (${activeSummary.count}): " + activeSummary.alerts.joinToString(", ") { it.title }
            } else null
            val desc = when {
                rsoState.loading && found == null -> "Sprawdzanie ostrzeżeń…"
                !sourcesComplete -> listOfNotNull(found, "Nie udało się pobrać wszystkich źródeł.").joinToString(" ")
                else -> found ?: "Brak aktywnych ostrzeżeń meteorologicznych w Twojej lokalizacji."
            }
            Text(text = desc, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val palette = LocalMeteoTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SecurityAlertsCard(
    alerts: List<RegionalAlert>,
    activeProvince: VoivodeshipId?,
    location: WeatherLocation?,
    nowTick: Long,
    modifier: Modifier = Modifier,
    focusedAlertKey: String? = null,
    focusedAlertTitle: String? = null,
    focusedAlertToken: Long = 0L
) {
    val palette = LocalMeteoTheme.current
    val secAlerts = remember(alerts, activeProvince, location, nowTick) {
        if (activeProvince == null) emptyList()
        else RsoService.filterAlertsForLocation(alerts, location)
            .filter { a -> a.category == RegionalAlertCategory.SECURITY || a.isRsoAlarm }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<RegionalAlert> { !RsoService.isSecurityAllClear(it) }
                    .thenByDescending { RsoService.isAlertOngoing(it, nowTick) }
                    .thenByDescending { it.category == RegionalAlertCategory.SECURITY }
            )
    }
    if (secAlerts.isEmpty()) return
    val hasActiveRcb = secAlerts.any { !RsoService.isSecurityAllClear(it) }

    MeteoCard(
        modifier = modifier.fillMaxWidth(),
        borderColorOverride = if (hasActiveRcb) palette.statusDanger else palette.statusGood
    ) {
        SectionHeader(
            title = "Alerty RCB / bezpieczeństwo (${secAlerts.size})",
            icon = Icons.Default.Security,
            trailing = {
                ToneBadge(
                    text = if (hasActiveRcb) "ALERT RCB" else "Odwołane",
                    tone = if (hasActiveRcb) "bad" else "good"
                )
            }
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            secAlerts.forEach { a ->
                val isFocused = remember(a.id, a.title, focusedAlertKey, focusedAlertTitle) {
                    matchesAlertFocus(a.id, a.title, focusedAlertKey, focusedAlertTitle)
                }
                var expanded by remember(a.id) { mutableStateOf(isFocused) }
                val bringIntoView = remember(a.id) { BringIntoViewRequester() }
                LaunchedEffect(focusedAlertToken, isFocused) {
                    if (focusedAlertToken > 0L && isFocused) {
                        expanded = true
                        kotlinx.coroutines.delay(140L)
                        bringIntoView.bringIntoView()
                    }
                }
                val allClear = RsoService.isSecurityAllClear(a)
                val ongoing = RsoService.isAlertOngoing(a, nowTick)
                MeteoSubcard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(bringIntoView),
                    borderColorOverride = if (isFocused) palette.accent else null
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AlertHazardBadge(
                            title = a.title,
                            category = if (a.isRsoAlarm) RegionalAlertCategory.SECURITY else a.category,
                            severity = if (allClear) RegionalAlertSeverity.INFO else RegionalAlertSeverity.HIGH,
                            degree = if (allClear) null else a.degree
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                ToneBadge(
                                    text = when {
                                        allClear -> "Odwołanie"
                                        ongoing -> "Trwa teraz"
                                        else -> "Zapowiedź"
                                    },
                                    tone = if (allClear) "good" else "bad"
                                )
                                Text(a.source, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                text = "${RsoService.formatAlertDateTime(a.validFrom)} – ${RsoService.formatAlertDateTime(a.validTo)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted
                            )
                            if (expanded && a.content.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(a.content, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            if (a.content.isNotBlank()) {
                                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                                    Text(if (expanded) "Zwiń szczegóły" else "Rozwiń szczegóły")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RegionalNoticesCard(
    notices: List<RegionalAlert>,
    activeProvince: VoivodeshipId?,
    location: WeatherLocation?,
    nowTick: Long,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val relevant = remember(notices, activeProvince, location, nowTick) {
        if (activeProvince == null) emptyList()
        else RsoService.filterAlertsForLocation(notices, location).filter { n ->
            n.category != RegionalAlertCategory.SECURITY && !n.isRsoAlarm && RsoService.isNoticeCurrent(n, nowTick)
        }.sortedByDescending { it.severity.rank }
    }
    if (relevant.isEmpty()) return

    MeteoCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Komunikaty lokalne RSO (${relevant.size})",
            icon = Icons.Default.Shield,
            subtitle = "Alerty RCB, hydrologia, woda pitna, drogi i inne"
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            relevant.forEach { n ->
                var expanded by remember(n.id) { mutableStateOf(false) }
                MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AlertHazardBadge(n.title, n.category, n.severity, n.degree)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.category.labelPl, style = MaterialTheme.typography.labelSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                            Text(n.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            if (n.locationName != null || n.riverName != null) {
                                Text(listOfNotNull(n.locationName, n.riverName).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                            if (expanded && n.content.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(n.content, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            } else if (n.shortcut.isNotBlank()) {
                                Text(n.shortcut, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            if (n.content.isNotBlank()) {
                                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                                    Text(if (expanded) "Mniej" else "Więcej")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val VOIVODESHIP_LABELS = mapOf(
    "dolnoslaskie" to "dolnośląskie", "kujawsko-pomorskie" to "kujawsko-pomorskie",
    "lubelskie" to "lubelskie", "lubuskie" to "lubuskie", "lodzkie" to "łódzkie",
    "malopolskie" to "małopolskie", "mazowieckie" to "mazowieckie", "opolskie" to "opolskie",
    "podkarpackie" to "podkarpackie", "podlaskie" to "podlaskie", "pomorskie" to "pomorskie",
    "slaskie" to "śląskie", "swietokrzyskie" to "świętokrzyskie",
    "warminsko-mazurskie" to "warmińsko-mazurskie", "wielkopolskie" to "wielkopolskie",
    "zachodniopomorskie" to "zachodniopomorskie"
)

/** Wszystkie aktualne komunikaty RSO (w tym alerty RCB) z całej Polski, bez filtra lokalizacji i kategorii. */
@Composable
fun AllRsoNoticesCard(
    items: List<RegionalAlert>,
    nowTick: Long,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val current = remember(items, nowTick) {
        items.filter { RsoService.isNoticeCurrent(it, nowTick) }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<RegionalAlert> { it.category == RegionalAlertCategory.SECURITY }
                    .thenByDescending { it.isRsoAlarm }
                    .thenByDescending { it.severity.rank }
            )
    }
    if (current.isEmpty()) return
    var open by remember { mutableStateOf(false) }

    MeteoCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Wszystkie komunikaty RSO w Polsce (${current.size})",
            icon = Icons.Default.Shield,
            subtitle = "Alerty RCB i komunikaty ze wszystkich województw",
            trailing = {
                TextButton(onClick = { open = !open }) { Text(if (open) "Zwiń" else "Pokaż") }
            }
        )
        if (open) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                current.forEach { n ->
                    var expanded by remember(n.id) { mutableStateOf(false) }
                    val where = n.provinces.joinToString(", ") { VOIVODESHIP_LABELS[it.wire] ?: it.wire }
                    val isRcbItem = n.isRsoAlarm || n.category == RegionalAlertCategory.SECURITY
                    val isRcbActive = isRcbItem && !RsoService.isSecurityAllClear(n)
                    MeteoSubcard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColorOverride = if (isRcbActive) palette.statusDanger else null
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AlertHazardBadge(
                                title = n.title,
                                category = if (isRcbActive) RegionalAlertCategory.SECURITY else n.category,
                                severity = if (isRcbActive) RegionalAlertSeverity.HIGH else n.severity,
                                degree = n.degree
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRcbItem) "ALERT RCB · ${n.category.labelPl}" else n.category.labelPl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isRcbActive) palette.statusDanger else palette.accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(n.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(where, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                if (expanded && n.content.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(n.content, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                } else if (n.shortcut.isNotBlank()) {
                                    Text(n.shortcut, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                                if (n.content.isNotBlank()) {
                                    TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                                        Text(if (expanded) "Mniej" else "Więcej")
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModelHintsCard(
    weather: WeatherApiResponse?,
    stormTelemetry: ConvectiveStormTelemetry?,
    modifier: Modifier = Modifier,
    focusedAlertKey: String? = null,
    focusedAlertTitle: String? = null,
    focusedAlertToken: Long = 0L
) {
    val palette = LocalMeteoTheme.current
    val context = LocalContext.current

    val isStormFocused = remember(focusedAlertKey, focusedAlertTitle) {
        val k = focusedAlertKey?.lowercase(Locale.ROOT).orEmpty()
        val t = focusedAlertTitle?.lowercase(Locale.ROOT).orEmpty()
        k == "storm" || t.contains("burz") || t.contains("cape")
    }
    val stormBringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(focusedAlertToken, isStormFocused) {
        if (focusedAlertToken > 0L && isStormFocused) {
            kotlinx.coroutines.delay(140L)
            stormBringIntoView.bringIntoView()
        }
    }

    val nextHours = remember(weather) { weather?.forecastDays?.flatMap { it.hour }?.take(24).orEmpty() }
    val minTemp24h = remember(nextHours, weather) {
        nextHours.minOfOrNull { it.tempC } ?: weather?.forecastDays?.firstOrNull()?.day?.mintempC
    }
    val hasWetFreeze = remember(nextHours) {
        nextHours.any { h ->
            h.tempC <= 1.5 && (h.precipMm >= 0.1 || (h.chanceOfRain ?: 0) >= 45)
        }
    }

    val nextWindowLabel = remember(stormTelemetry) {
        stormTelemetry?.nextStormTimeIso?.let { iso ->
            iso.split('T', ' ').getOrNull(1)?.take(5)
        }
    }
    val stormHint = remember(stormTelemetry, nextWindowLabel) {
        val t = stormTelemetry
        ModelHints.buildStormHint(
            isNow = t?.isStormNow == true,
            possible24h = t != null && (t.hasWmoStorm24h || t.hasUnlockedConvection24h || t.stormProbabilityScore >= 62),
            conducive = t != null && (t.convectiveRisk == "moderate" || (t.maxCape24h >= 400 && !t.isCapped)),
            nextWindowLabel = nextWindowLabel
        )
    }
    val slipperyHint = remember(minTemp24h, hasWetFreeze) {
        ModelHints.buildSlipperyHint(minTemp24h, hasWetFreeze)
    }

    val stormTone = when (stormHint.state) {
        StormHintState.NOW -> "bad"
        StormHintState.POSSIBLE -> "orange"
        StormHintState.CONDUCIVE -> "warn"
        StormHintState.NONE -> "good"
    }

    MeteoCard(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(stormBringIntoView),
        borderColorOverride = if (isStormFocused) palette.accent else null
    ) {
        SectionHeader(
            title = "Wskazówki z modeli (burza / lód)",
            icon = Icons.Default.ElectricBolt,
            subtitle = "Analiza konwekcji Open-Meteo (CAPE / CIN / LPI)"
        )
        Spacer(Modifier.height(10.dp))

        MeteoSubcard(
            modifier = Modifier.fillMaxWidth(),
            borderColorOverride = if (isStormFocused) palette.accent else null
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Ryzyko burzowe (24h)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                ToneBadge(
                    text = when (stormHint.state) {
                        StormHintState.NOW -> "Burza teraz!"
                        StormHintState.POSSIBLE -> "Możliwe burze"
                        StormHintState.CONDUCIVE -> "Konwekcja"
                        StormHintState.NONE -> "Spokojnie"
                    },
                    tone = stormTone
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(stormHint.text, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            if (stormTelemetry != null && stormTelemetry.loaded) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "CAPE max: ${stormTelemetry.maxCape24h} J/kg · Szansa burzy: ${stormTelemetry.stormProbabilityScore}% · Max porywy: ${stormTelemetry.maxGusts24h} km/h",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val url = StormService.buildLightningMapsUrl(weather?.location?.lat, weather?.location?.lon)
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Radar wyładowań (LightningMaps)")
            }
        }

        if (slipperyHint != null) {
            Spacer(Modifier.height(8.dp))
            val iceTone = when (slipperyHint.state) {
                SlipperyHintState.LIKELY -> "bad"
                SlipperyHintState.POSSIBLE -> "warn"
                SlipperyHintState.NONE -> "good"
            }
            MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Śliska nawierzchnia / lód", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    ToneBadge(
                        text = when (slipperyHint.state) {
                            SlipperyHintState.LIKELY -> "Oblodzenie!"
                            SlipperyHintState.POSSIBLE -> "Możliwy szron"
                            SlipperyHintState.NONE -> "Bezpiecznie"
                        },
                        tone = iceTone
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(slipperyHint.text, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
    }
}
