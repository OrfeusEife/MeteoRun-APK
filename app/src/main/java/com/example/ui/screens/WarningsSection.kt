package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.network.AlertTranslator
import com.example.data.network.LayoutOrder
import com.example.data.network.RsoService
import com.example.domain.RunnerMath
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertCategory
import com.example.model.RegionalAlertSeverity
import com.example.model.VoivodeshipId
import com.example.model.WarningsWidgetId
import com.example.model.WeatherAlert
import com.example.ui.AlertBadgeState
import com.example.ui.MeteoUiState
import com.example.ui.components.MeteoCard
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ReorderableWidgetWrapper
import com.example.ui.components.SectionHeader
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import java.util.Locale

internal fun matchesAlertFocus(
    alertId: String?,
    alertTitle: String?,
    focusKey: String?,
    focusTitle: String?
): Boolean {
    val fk = focusKey?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val ft = focusTitle?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (fk.isBlank() && ft.isBlank()) return false

    val id = alertId?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val title = alertTitle?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (id.isNotBlank() && fk.isNotBlank() && (fk == id || fk.startsWith("rso:$id:"))) {
        return true
    }
    if (title.isNotBlank()) {
        if (ft.isNotBlank() && (title == ft || title.contains(ft) || ft.contains(title))) {
            return true
        }
        if (fk.isNotBlank() && fk != "storm" && (title == fk || title.contains(fk) || fk.contains(title))) {
            return true
        }
    }
    return false
}

@Composable
fun WarningsSection(
    state: MeteoUiState,
    onMoveWarningsWidget: (Int, Int) -> Unit,
    onRefreshRso: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val weather = state.weatherState.weather
    val rsoState = state.weatherState.rsoState
    val nowTick = state.weatherState.nowTick
    val loc = weather?.location

    val isPoland = remember(loc) {
        val c = loc?.country?.lowercase(Locale.ROOT)?.trim().orEmpty()
        c.isBlank() || c.contains("poland") || c.contains("polska")
    }
    val activeProvince: VoivodeshipId? = remember(loc, isPoland) {
        if (isPoland) RsoService.resolveLocationVoivodeship(loc) else null
    }

    val warningsOrder = remember(state.prefs.orderConfig.warningsWidgets) {
        val parsed = state.prefs.orderConfig.warningsWidgets.mapNotNull { WarningsWidgetId.fromWire(it) }.distinct()
        parsed + LayoutOrder.DEFAULT_WARNINGS_WIDGET_ORDER.filter { it !in parsed }
    }

    val regionalMeteoAlerts = remember(rsoState.alerts, loc, activeProvince, isPoland, nowTick) {
        if (!isPoland || activeProvince == null) emptyList()
        else RsoService.resolveAlertsForLocation(rsoState.alerts, loc, nowTick)
            .filter { it.category != RegionalAlertCategory.SECURITY && !it.isRsoAlarm }
    }

    val foreignAlerts = remember(weather, loc, isPoland) {
        if (isPoland || weather == null || loc == null) emptyList()
        else weather.alerts.filter {
            val m = RunnerMath.alertMatchesLocation(it, loc.name, loc.region)
            m == true || m == null
        }
    }

    val badge = state.alertBadge

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Summary Status Header
        MeteoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alerty i ostrzeżenia",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = buildString {
                            val city = loc?.name?.takeIf { it.isNotBlank() }
                            val county = loc?.county?.takeIf { it.isNotBlank() }
                            if (city != null) {
                                append("Monitorowanie zagrożeń dla: $city")
                                if (county != null) append(" ($county)")
                            } else {
                                append("Ostrzeżenia IMGW-PIB, RSO oraz modele burzowe")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToneBadge(
                        text = when {
                            badge.count == 0 -> "Brak alertów"
                            badge.ongoingCount > 0 -> "Aktywne: ${badge.ongoingCount}"
                            else -> "Wkrótce: ${badge.upcomingCount}"
                        },
                        tone = when {
                            badge.severe -> "bad"
                            badge.count > 0 -> "warn"
                            else -> "good"
                        }
                    )
                    IconButton(onClick = onRefreshRso, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Refresh, "Odśwież RSO", tint = palette.accent)
                    }
                }
            }
        }

        val focusedAlertKey = state.overlay.focusedAlertKey
        val focusedAlertTitle = state.overlay.focusedAlertTitle
        val focusedAlertToken = state.overlay.focusedAlertToken

        // Security / RCB alerts card (strictly active powiat/province in Poland)
        if (isPoland && activeProvince != null) {
            SecurityAlertsCard(
                // komunikaty bezpieczeństwa / RCB trafiają do „notices”, więc łączymy obie listy
                alerts = rsoState.alerts + rsoState.notices,
                activeProvince = activeProvince,
                location = loc,
                nowTick = nowTick,
                focusedAlertKey = focusedAlertKey,
                focusedAlertTitle = focusedAlertTitle,
                focusedAlertToken = focusedAlertToken
            )
        }

        // 4 Reorderable Warning Widgets
        warningsOrder.forEachIndexed { idx, widgetId ->
            ReorderableWidgetWrapper(
                title = widgetId.titlePl,
                editMode = state.overlay.editLayoutMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < warningsOrder.lastIndex,
                onMoveUp = { onMoveWarningsWidget(idx, -1) },
                onMoveDown = { onMoveWarningsWidget(idx, 1) }
            ) {
                when (widgetId) {
                    WarningsWidgetId.RSO_MAP -> PolandRsoMapWidget(
                        rsoState = rsoState,
                        activeProvince = activeProvince,
                        isPoland = isPoland,
                        location = loc,
                        cityLat = loc?.lat,
                        cityLon = loc?.lon,
                        cityName = loc?.name,
                        onRefresh = onRefreshRso
                    )
                    WarningsWidgetId.METEO_ALERTS -> MeteoAlertsCard(
                        isPoland = isPoland,
                        locationName = loc?.name.orEmpty(),
                        countyName = loc?.county.orEmpty(),
                        regionalAlerts = regionalMeteoAlerts,
                        foreignAlerts = foreignAlerts,
                        nowTick = nowTick,
                        loading = rsoState.loading,
                        error = rsoState.error,
                        missingSources = listOfNotNull(
                            "RSO".takeIf { !rsoState.rsoLoaded },
                            "IMGW".takeIf { !rsoState.imgwLoaded }
                        ),
                        focusedAlertKey = focusedAlertKey,
                        focusedAlertTitle = focusedAlertTitle,
                        focusedAlertToken = focusedAlertToken
                    )
                    WarningsWidgetId.AIR_QUALITY -> SmogWarningsCard(weather = weather)
                    WarningsWidgetId.MODEL_HINTS -> ModelHintsCard(
                        weather = weather,
                        stormTelemetry = state.weatherState.stormTelemetry,
                        focusedAlertKey = focusedAlertKey,
                        focusedAlertTitle = focusedAlertTitle,
                        focusedAlertToken = focusedAlertToken
                    )
                }
            }
        }

        // Regional hydro / water / road notices (strictly active powiat/province in Poland)
        if (isPoland && activeProvince != null) {
            RegionalNoticesCard(
                notices = rsoState.notices,
                activeProvince = activeProvince,
                location = loc,
                nowTick = nowTick
            )
        }

        // Wszystkie komunikaty RSO w kraju (niezależnie od lokalizacji i kategorii)
        if (isPoland) {
            AllRsoNoticesCard(
                items = rsoState.notices + rsoState.alerts.filter { it.source == "RSO" },
                nowTick = nowTick
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MeteoAlertsCard(
    isPoland: Boolean,
    locationName: String,
    countyName: String,
    regionalAlerts: List<RegionalAlert>,
    foreignAlerts: List<WeatherAlert>,
    nowTick: Long,
    loading: Boolean,
    error: String?,
    missingSources: List<String>,
    focusedAlertKey: String? = null,
    focusedAlertTitle: String? = null,
    focusedAlertToken: Long = 0L
) {
    val palette = LocalMeteoTheme.current
    val cardBringIntoView = remember { BringIntoViewRequester() }
    val hasDirectRowMatch = remember(isPoland, regionalAlerts, foreignAlerts, focusedAlertKey, focusedAlertTitle) {
        if (isPoland) {
            regionalAlerts.any { matchesAlertFocus(it.id, it.title, focusedAlertKey, focusedAlertTitle) }
        } else {
            foreignAlerts.any { fa ->
                val raw = (fa.event ?: fa.headline ?: "Ostrzeżenie meteo").trim()
                val pl = AlertTranslator.translateAlertTextLocalPl(raw)
                matchesAlertFocus(raw, raw, focusedAlertKey, focusedAlertTitle) ||
                    matchesAlertFocus(null, pl, focusedAlertKey, focusedAlertTitle)
            }
        }
    }
    val isStormFocus = remember(focusedAlertKey, focusedAlertTitle) {
        val k = focusedAlertKey?.lowercase(Locale.ROOT).orEmpty()
        val t = focusedAlertTitle?.lowercase(Locale.ROOT).orEmpty()
        k == "storm" || t.contains("burz") || t.contains("cape")
    }
    LaunchedEffect(focusedAlertToken, hasDirectRowMatch, isStormFocus) {
        if (focusedAlertToken > 0L && (!focusedAlertKey.isNullOrBlank() || !focusedAlertTitle.isNullOrBlank()) &&
            !hasDirectRowMatch && !isStormFocus
        ) {
            kotlinx.coroutines.delay(140L)
            cardBringIntoView.bringIntoView()
        }
    }

    MeteoCard(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(cardBringIntoView)) {
        SectionHeader(
            title = if (isPoland) "Ostrzeżenia meteo i RSO" else "Alerty pogodowe ($locationName)",
            icon = Icons.Default.NotificationsActive,
            subtitle = if (isPoland) "IMGW-PIB i Regionalny System Ostrzegania" else "Ostrzeżenia z tłumaczeniem na język polski"
        )
        Spacer(Modifier.height(10.dp))

        if (isPoland) {
            val incomplete = !loading && missingSources.isNotEmpty()
            if (incomplete) {
                Text(
                    text = "Nie udało się pobrać: ${missingSources.joinToString(", ")}. Informacje mogą być niepełne.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(8.dp))
            }
            if (regionalAlerts.isEmpty()) {
                if (!incomplete) Text(
                    text = error ?: if (loading) "Sprawdzanie ostrzeżeń dla regionu…" else if (countyName.isNotBlank()) "Brak aktywnych ostrzeżeń meteorologicznych dla powiatu: $countyName." else "Brak aktywnych ostrzeżeń meteorologicznych dla Twojego powiatu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    regionalAlerts.forEach { a ->
                        RegionalAlertRow(
                            a = a,
                            nowTick = nowTick,
                            focusedAlertKey = focusedAlertKey,
                            focusedAlertTitle = focusedAlertTitle,
                            focusedAlertToken = focusedAlertToken
                        )
                    }
                }
            }
        } else {
            if (foreignAlerts.isEmpty()) {
                Text(
                    text = "Brak aktywnych ostrzeżeń pogodowych dla lokalizacji $locationName.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    foreignAlerts.forEachIndexed { idx, fa ->
                        ForeignAlertRow(
                            fa = fa,
                            idx = idx,
                            focusedAlertKey = focusedAlertKey,
                            focusedAlertTitle = focusedAlertTitle,
                            focusedAlertToken = focusedAlertToken
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RegionalAlertRow(
    a: RegionalAlert,
    nowTick: Long,
    focusedAlertKey: String? = null,
    focusedAlertTitle: String? = null,
    focusedAlertToken: Long = 0L
) {
    val palette = LocalMeteoTheme.current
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

    val ongoing = RsoService.isAlertOngoing(a, nowTick)
    val sevTone = when (a.severity) {
        RegionalAlertSeverity.HIGH -> "bad"
        RegionalAlertSeverity.MEDIUM -> "orange"
        RegionalAlertSeverity.LOW -> "warn"
        RegionalAlertSeverity.INFO -> "ok"
    }

    MeteoSubcard(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView),
        borderColorOverride = if (isFocused) palette.accent else null
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AlertHazardBadge(a.title, a.category, a.severity, a.degree)
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToneBadge(text = if (ongoing) "Trwa teraz" else "Wkrótce", tone = sevTone)
                    Text(a.source, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
                Spacer(Modifier.height(3.dp))
                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text(
                    text = "${RsoService.formatAlertDateTime(a.validFrom)} – ${RsoService.formatAlertDateTime(a.validTo)}" +
                        (a.probability?.let { " · Prawdop. $it%" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
                if (expanded && a.content.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(a.content, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                } else if (a.shortcut.isNotBlank()) {
                    Text(a.shortcut, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                if (a.content.isNotBlank()) {
                    TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (expanded) "Zwiń treść" else "Pełna treść")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ForeignAlertRow(
    fa: WeatherAlert,
    idx: Int,
    focusedAlertKey: String? = null,
    focusedAlertTitle: String? = null,
    focusedAlertToken: Long = 0L
) {
    val palette = LocalMeteoTheme.current
    val rawTitle = (fa.event ?: fa.headline ?: "Ostrzeżenie meteo").trim()
    val rawDesc = listOfNotNull(fa.desc, fa.instruction).joinToString("\n").trim()

    var titlePl by remember(rawTitle) { mutableStateOf(AlertTranslator.translateAlertTextLocalPl(rawTitle)) }
    var descPl by remember(rawDesc) { mutableStateOf(AlertTranslator.translateAlertTextLocalPl(rawDesc)) }
    val isFocused = remember(rawTitle, titlePl, focusedAlertKey, focusedAlertTitle) {
        matchesAlertFocus(rawTitle, rawTitle, focusedAlertKey, focusedAlertTitle) ||
            matchesAlertFocus(null, titlePl, focusedAlertKey, focusedAlertTitle)
    }
    var expanded by remember(idx, rawTitle) { mutableStateOf(isFocused) }
    val bringIntoView = remember(idx, rawTitle) { BringIntoViewRequester() }
    LaunchedEffect(focusedAlertToken, isFocused) {
        if (focusedAlertToken > 0L && isFocused) {
            expanded = true
            kotlinx.coroutines.delay(140L)
            bringIntoView.bringIntoView()
        }
    }

    LaunchedEffect(rawTitle, rawDesc) {
        if (!AlertTranslator.looksPolishText(rawTitle)) {
            titlePl = AlertTranslator.translateAlertToPolish(rawTitle)
        }
        if (rawDesc.isNotBlank() && !AlertTranslator.looksPolishText(rawDesc)) {
            descPl = AlertTranslator.translateAlertToPolish(rawDesc)
        }
    }

    val sevRaw = fa.severity.orEmpty().lowercase(Locale.ROOT)
    val sevEnum = when {
        sevRaw.contains("extreme") || sevRaw.contains("severe") -> RegionalAlertSeverity.HIGH
        sevRaw.contains("moderate") -> RegionalAlertSeverity.MEDIUM
        else -> RegionalAlertSeverity.LOW
    }

    MeteoSubcard(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView),
        borderColorOverride = if (isFocused) palette.accent else null
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AlertHazardBadge(titlePl, RegionalAlertCategory.METEO, sevEnum, null)
            Column(modifier = Modifier.weight(1f)) {
                Text(titlePl, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                if (!fa.effective.isNullOrBlank() || !fa.expires.isNullOrBlank()) {
                    Text(
                        text = "${RsoService.formatAlertDateTime(fa.effective)} – ${RsoService.formatAlertDateTime(fa.expires)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }
                if (descPl.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (expanded) descPl else descPl.take(180) + if (descPl.length > 180) "…" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    if (descPl.length > 180) {
                        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                            Text(if (expanded) "Zwiń" else "Więcej")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmogWarningsCard(weather: com.example.model.WeatherApiResponse?) {
    val palette = LocalMeteoTheme.current
    val aq = weather?.current?.airQuality
    val smog = remember(aq) {
        RunnerMath.getSmogWarning(aq?.usEpaIndex ?: 1, aq?.pm25, aq?.pm10)
    }

    MeteoCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Ostrzeżenie smogowe i pyły",
            icon = Icons.Default.Cloud,
            trailing = { ToneBadge(text = smog.titleStatus, tone = smog.tone) }
        )
        Spacer(Modifier.height(8.dp))
        Text(smog.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(smog.pm10RefLabel, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
    }
}
