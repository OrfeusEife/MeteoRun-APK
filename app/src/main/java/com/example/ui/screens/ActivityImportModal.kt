package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ActivityParser
import com.example.domain.ActivityTelemetryUpdate
import com.example.domain.BatchParseResult
import com.example.domain.FileParseFailure
import com.example.domain.RunnerMath
import com.example.model.ParsedActivityCandidate
import com.example.model.RunType
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.WeatherConstants
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private data class ReviewItem(
    val candidate: ParsedActivityCandidate,
    val selected: Boolean,
    val type: RunType,
    val title: String,
    val enrichRunId: String?
)

private fun candidateHasTelemetry(c: ParsedActivityCandidate): Boolean =
    !c.splits.isNullOrEmpty() || !c.trackPoints.isNullOrEmpty() || !c.hrSamples.isNullOrEmpty()

private fun runHasTelemetry(r: RunnerRun?): Boolean =
    r != null && (!r.splits.isNullOrEmpty() || !r.trackPoints.isNullOrEmpty() || !r.hrSamples.isNullOrEmpty())

@Composable
fun ActivityImportModal(
    runs: List<RunnerRun>,
    shoes: List<RunnerShoe>,
    onClose: () -> Unit,
    onParseUris: suspend (List<Uri>) -> BatchParseResult,
    onImport: (List<RunnerRun>, List<ActivityTelemetryUpdate>) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val scope = rememberCoroutineScope()

    var parsing by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<ReviewItem>>(emptyList()) }
    var failures by remember { mutableStateOf<List<FileParseFailure>>(emptyList()) }
    var defaultShoeId by remember { mutableStateOf("") }
    var skipDuplicates by remember { mutableStateOf(true) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            parsing = true
            try {
                val res = onParseUris(uris)
                failures = res.failures
                items = res.candidates.map { c ->
                    val matched = ActivityParser.findMatchingRun(c, runs)
                    val canEnrich = matched != null && !runHasTelemetry(matched) && candidateHasTelemetry(c)
                    ReviewItem(
                        candidate = c,
                        selected = c.isRunningSport && (canEnrich || !skipDuplicates || !c.isDuplicate),
                        type = matched?.runType ?: c.type,
                        title = matched?.title ?: c.title,
                        enrichRunId = if (canEnrich) matched?.id else null
                    )
                }
                if (res.candidates.isEmpty() && res.failures.isNotEmpty()) {
                    onNotify(res.failures.first().error)
                }
            } finally {
                parsing = false
            }
        }
    }

    val selectedItems = remember(items) { items.filter { it.selected } }
    val dupCount = remember(items) { items.count { it.candidate.isDuplicate && it.enrichRunId == null } }
    val enrichCount = remember(items) { items.count { it.enrichRunId != null } }
    val nonRunCount = remember(items) { items.count { !it.candidate.isRunningSport } }
    val activeShoes = remember(shoes) { shoes.filter { !it.retired } }

    MeteoDialogFrame(
        title = "Importuj aktywności z plików",
        subtitle = "Garmin Connect, Strava, Suunto — formaty GPX, TCX, FIT oraz CSV.",
        onDismiss = onClose,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                    Text("Anuluj")
                }
                Button(
                    enabled = selectedItems.isNotEmpty() && !parsing,
                    onClick = {
                        val newRuns = mutableListOf<RunnerRun>()
                        val updates = mutableListOf<ActivityTelemetryUpdate>()
                        for (it in selectedItems) {
                            val c = it.candidate
                            val resolvedTitle = it.title.trim().ifBlank { c.title }
                            if (it.enrichRunId != null) {
                                updates.add(
                                    ActivityTelemetryUpdate(
                                        existingRunId = it.enrichRunId,
                                        title = resolvedTitle,
                                        avgHr = c.avgHr,
                                        maxHr = c.maxHr,
                                        elevGainM = c.elevGainM,
                                        avgCadence = c.avgCadence,
                                        calories = c.calories,
                                        source = c.source.wire,
                                        importHash = c.importHash,
                                        splits = c.splits,
                                        trackPoints = c.trackPoints,
                                        hrSamples = c.hrSamples
                                    )
                                )
                            } else {
                                newRuns.add(
                                    RunnerRun(
                                        id = "run_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}",
                                        km = c.km,
                                        timeStr = c.timeStr,
                                        sec = c.sec,
                                        paceSec = c.paceSec,
                                        date = c.date,
                                        type = it.type.wire,
                                        shoeId = defaultShoeId,
                                        title = resolvedTitle,
                                        avgHr = c.avgHr,
                                        maxHr = c.maxHr,
                                        elevGainM = c.elevGainM,
                                        avgCadence = c.avgCadence,
                                        calories = c.calories,
                                        source = c.source.wire,
                                        importHash = c.importHash,
                                        splits = c.splits,
                                        trackPoints = c.trackPoints,
                                        hrSamples = c.hrSamples
                                    )
                                )
                            }
                        }
                        onImport(newRuns, updates)
                    },
                    modifier = Modifier.weight(1.4f).testTag("import_confirm_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importuj (${selectedItems.size})")
                }
            }
        }
    ) {
        // Picker box
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(palette.subcardRadius),
            color = palette.surfaceMuted,
            border = BorderStroke(1.5.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (parsing) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = palette.accent)
                    Text(
                        text = "Odczytywanie plików aktywności…",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.UploadFile,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "Wybierz pliki .GPX, .TCX, .FIT lub .CSV",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Możesz zaznaczyć jeden trening lub wiele plików naraz (eksport Garmin/Strava/Suunto).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                    Button(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("pick_activity_files_button")
                    ) {
                        Text("Wybierz pliki z pamięci telefonu")
                    }
                }
            }
        }

        if (failures.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = palette.statusDanger.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, palette.statusDanger.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = palette.statusDanger,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Błąd odczytu (${failures.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.statusDanger
                        )
                    }
                    failures.forEach { f ->
                        Text(
                            text = "${f.fileName}: ${f.error}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (items.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Rozpoznano: ${items.size}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    val notes = buildList {
                        if (enrichCount > 0) add("Uzupełni HR/mapę: $enrichCount")
                        if (dupCount > 0) add("Duplikaty: $dupCount")
                        if (nonRunCount > 0) add("Inne sporty: $nonRunCount")
                    }
                    if (notes.isNotEmpty()) {
                        Text(
                            text = notes.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }
                TextButton(
                    onClick = {
                        val selectAll = selectedItems.size < items.size
                        items = items.map { it.copy(selected = selectAll) }
                    }
                ) {
                    Text(if (selectedItems.size < items.size) "Zaznacz wszystkie" else "Odznacz wszystkie")
                }
            }

            if (dupCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Pomiń duplikaty automatycznie",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Switch(
                        checked = skipDuplicates,
                        onCheckedChange = { nextSkip ->
                            skipDuplicates = nextSkip
                            items = items.map { it ->
                                val sel = when {
                                    it.enrichRunId != null -> it.candidate.isRunningSport
                                    nextSkip && it.candidate.isDuplicate -> false
                                    it.candidate.isRunningSport -> true
                                    else -> it.selected
                                }
                                it.copy(selected = sel)
                            }
                        }
                    )
                }
            }

            if (activeShoes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Przypisz buty do importowanych treningów (opcjonalnie):",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = defaultShoeId.isBlank(),
                            onClick = { defaultShoeId = "" },
                            label = { Text("Bez butów") }
                        )
                        activeShoes.forEach { s ->
                            FilterChip(
                                selected = defaultShoeId == s.id,
                                onClick = { defaultShoeId = s.id },
                                label = { Text(s.name) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { idx, row ->
                    val c = row.candidate
                    val paceStr = if (c.paceSec > 0) "${RunnerMath.secondsToTimeString(c.paceSec)}/km" else "--:--/km"
                    MeteoSubcard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (row.selected) 1f else 0.65f),
                        contentPadding = PaddingValues(10.dp),
                        borderColorOverride = if (row.selected) palette.borderStrong else palette.borderSubtle
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = row.selected,
                                onCheckedChange = { checked ->
                                    items = items.mapIndexed { rIdx, item ->
                                        if (rIdx == idx) item.copy(selected = checked) else item
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = row.title,
                                    onValueChange = { nextTitle ->
                                        items = items.mapIndexed { rIdx, item ->
                                            if (rIdx == idx) item.copy(title = nextTitle) else item
                                        }
                                    },
                                    singleLine = true,
                                    placeholder = { Text("Nazwa biegu") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (row.enrichRunId != null) {
                                        ToneBadge("Uzupełni HR/mapę", tone = "good")
                                    } else if (c.isDuplicate) {
                                        ToneBadge("Już istnieje", tone = "warn")
                                    }
                                    if (!c.isRunningSport && !c.sportRaw.isNullOrBlank()) {
                                        ToneBadge("Sport: ${c.sportRaw}", tone = "neutral")
                                    }
                                    if (!c.hrSamples.isNullOrEmpty()) ToneBadge("HR", tone = "ok")
                                    if (!c.trackPoints.isNullOrEmpty()) ToneBadge("GPS", tone = "good")
                                    if (!c.splits.isNullOrEmpty()) ToneBadge("Splity", tone = "accent")
                                }

                                val details = buildList {
                                    add(c.date)
                                    add("${String.format(Locale.US, "%.2f", c.km).replace('.', ',')} km")
                                    add(c.timeStr)
                                    add(paceStr)
                                    c.avgHr?.let { add("♥ $it bpm") }
                                    c.elevGainM?.takeIf { it > 0 }?.let { add("↗ +$it m") }
                                    add(c.source.wire.uppercase(Locale.US))
                                }
                                Text(
                                    text = details.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )

                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    RunType.entries.forEach { rt ->
                                        FilterChip(
                                            selected = row.type == rt,
                                            onClick = {
                                                items = items.mapIndexed { rIdx, item ->
                                                    if (rIdx == idx) item.copy(type = rt) else item
                                                }
                                            },
                                            label = { Text(WeatherConstants.RUN_TYPE_META[rt]?.label ?: rt.wire) }
                                        )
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
