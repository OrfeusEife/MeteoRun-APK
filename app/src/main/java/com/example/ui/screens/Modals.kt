package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.RunnerMath
import com.example.model.RunType
import com.example.model.RunnerRace
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.WeatherConstants
import com.example.ui.ConfirmDialogState
import com.example.ui.components.MeteoSubcard
import com.example.ui.theme.LocalMeteoTheme
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun MeteoDialogFrame(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalMeteoTheme.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 760.dp),
                shape = RoundedCornerShape(palette.cardRadius),
                color = palette.surfaceSolid,
                border = BorderStroke(1.dp, palette.borderSubtle),
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp).testTag("modal_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Zamknij okno",
                                tint = palette.textMuted
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                    if (footer != null) {
                        HorizontalDivider(color = palette.borderSubtle)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.surfaceMuted)
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            footer()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RunModal(
    editingRun: RunnerRun?,
    shoes: List<RunnerShoe>,
    runs: List<RunnerRun>,
    onClose: () -> Unit,
    onSave: (RunnerRun, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var title by remember(editingRun) { mutableStateOf(editingRun?.title.orEmpty()) }
    var kmStr by remember(editingRun) {
        mutableStateOf(if (editingRun != null) String.format(Locale.US, "%.2f", editingRun.km) else "")
    }
    var timeStr by remember(editingRun) {
        mutableStateOf(
            if (editingRun != null) editingRun.timeStr.ifBlank { RunnerMath.secondsToTimeString(editingRun.sec) } else ""
        )
    }
    var runType by remember(editingRun) { mutableStateOf(editingRun?.runType ?: RunType.EASY) }
    var shoeId by remember(editingRun) { mutableStateOf(editingRun?.shoeId.orEmpty()) }
    var date by remember(editingRun) { mutableStateOf(editingRun?.date?.ifBlank { RunnerMath.localDateStr() } ?: RunnerMath.localDateStr()) }
    var rpe by remember(editingRun) { mutableStateOf(editingRun?.rpe) }
    var avgHrStr by remember(editingRun) { mutableStateOf(editingRun?.avgHr?.toString().orEmpty()) }
    var elevStr by remember(editingRun) { mutableStateOf(editingRun?.elevGainM?.toString().orEmpty()) }
    var notes by remember(editingRun) { mutableStateOf(editingRun?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val activeShoes = remember(shoes) { shoes.filter { !it.retired } }
    val retiredShoes = remember(shoes) { shoes.filter { it.retired } }
    fun shoeKm(s: RunnerShoe): Double =
        s.initialKm + runs.filter { it.shoeId == s.id }.sumOf { it.km }

    MeteoDialogFrame(
        title = if (editingRun != null) "Edytuj bieg" else "Dodaj ukończony bieg",
        onDismiss = onClose,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Anuluj")
                }
                Button(
                    onClick = {
                        val km = kmStr.replace(',', '.').trim().toDoubleOrNull()
                        if (km == null || km <= 0.0) {
                            onNotify("Podaj prawidłowy dystans biegu!")
                            return@Button
                        }
                        val sec = RunnerMath.timeStringToSeconds(timeStr.trim())
                        val paceSec = if (sec > 0 && km > 0) (sec / km).roundToInt() else 0
                        val finalTimeStr = timeStr.trim().ifBlank {
                            if (sec > 0) RunnerMath.secondsToTimeString(sec) else "--:--"
                        }
                        val avgHrVal = avgHrStr.trim().toIntOrNull()?.takeIf { it in 40..235 }
                        val elevVal = elevStr.trim().toIntOrNull()?.takeIf { it >= 0 }
                        val saved = RunnerRun(
                            id = editingRun?.id ?: "run_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}",
                            km = (km * 100.0).roundToInt() / 100.0,
                            timeStr = finalTimeStr,
                            sec = sec,
                            paceSec = paceSec,
                            date = date.ifBlank { RunnerMath.localDateStr() },
                            type = runType.wire,
                            shoeId = shoeId,
                            title = title.trim().ifBlank { null },
                            rpe = rpe,
                            notes = notes.trim().ifBlank { null },
                            avgHr = avgHrVal,
                            maxHr = editingRun?.maxHr,
                            elevGainM = elevVal,
                            avgCadence = editingRun?.avgCadence,
                            calories = editingRun?.calories,
                            source = editingRun?.source ?: "manual",
                            importHash = editingRun?.importHash,
                            splits = editingRun?.splits,
                            trackPoints = editingRun?.trackPoints,
                            hrSamples = editingRun?.hrSamples
                        )
                        onSave(saved, editingRun != null)
                    },
                    modifier = Modifier.weight(1f).testTag("run_save_button")
                ) {
                    Text("Zapisz bieg")
                }
            }
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Nazwa biegu (opcjonalnie)") },
            placeholder = { Text("np. Rozbieganie poranne, Parkrun, Long Run") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("run_title_input")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = kmStr,
                onValueChange = { kmStr = it },
                label = { Text("Dystans (km)") },
                placeholder = { Text("10,5") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("run_km_input")
            )
            OutlinedTextField(
                value = timeStr,
                onValueChange = { timeStr = it },
                label = { Text("Czas (MM:SS / GG:MM:SS)") },
                placeholder = { Text("52:30") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("run_time_input")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Typ biegu",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RunType.entries.forEach { rt ->
                    val meta = WeatherConstants.RUN_TYPE_META[rt]
                    FilterChip(
                        selected = runType == rt,
                        onClick = { runType = rt },
                        label = { Text(meta?.label ?: rt.wire) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text("Data treningu (RRRR-MM-DD)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = "Wybierz datę z kalendarza")
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = avgHrStr,
                onValueChange = { avgHrStr = it },
                label = { Text("Śr. tętno (opcj.)") },
                placeholder = { Text("148") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = elevStr,
                onValueChange = { elevStr = it },
                label = { Text("Przewyższenie m (opcj.)") },
                placeholder = { Text("120") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }

        if (shoes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Użyte buty",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = shoeId.isBlank(),
                        onClick = { shoeId = "" },
                        label = { Text("Bez butów") }
                    )
                    activeShoes.forEach { s ->
                        FilterChip(
                            selected = shoeId == s.id,
                            onClick = { shoeId = s.id },
                            label = {
                                Text("${s.name} (${String.format(Locale.US, "%.0f", shoeKm(s))} km)")
                            }
                        )
                    }
                    retiredShoes.forEach { s ->
                        FilterChip(
                            selected = shoeId == s.id,
                            onClick = { shoeId = s.id },
                            label = { Text("[Wyc.] ${s.name}") }
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Odczuwany wysiłek — RPE (1–10)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = when {
                        rpe == null -> "Opcjonalnie"
                        rpe!! <= 3 -> "Lekki ($rpe/10)"
                        rpe!! <= 6 -> "Umiarkowany ($rpe/10)"
                        rpe!! <= 8 -> "Ciężki ($rpe/10)"
                        else -> "Maksymalny ($rpe/10)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = rpe == null,
                    onClick = { rpe = null },
                    label = { Text("—") }
                )
                (1..10).forEach { valRpe ->
                    FilterChip(
                        selected = rpe == valRpe,
                        onClick = { rpe = valRpe },
                        label = { Text(valRpe.toString()) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notatka po biegu (opcjonalnie)") },
            placeholder = { Text("Samopoczucie, nawierzchnia, pogoda, żel...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showDatePicker) {
        val initialMs = RunnerMath.parseRunDate(date)?.time ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            date = RunnerMath.localDateStr(Date(ms))
                        }
                        showDatePicker = false
                    }
                ) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Anuluj") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun ShoeModal(
    editingShoe: RunnerShoe?,
    onClose: () -> Unit,
    onSave: (RunnerShoe, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var name by remember(editingShoe) { mutableStateOf(editingShoe?.name.orEmpty()) }
    var surface by remember(editingShoe) { mutableStateOf(editingShoe?.surface ?: "Asfalt") }
    var retired by remember(editingShoe) { mutableStateOf(editingShoe?.retired ?: false) }
    var maxKmStr by remember(editingShoe) { mutableStateOf((editingShoe?.maxKm ?: 800).toString()) }
    var initialKmStr by remember(editingShoe) {
        mutableStateOf(
            if (editingShoe != null && editingShoe.initialKm > 0.0) {
                String.format(Locale.US, "%.1f", editingShoe.initialKm)
            } else "0"
        )
    }

    val surfaces = listOf("Asfalt", "Trail", "Mieszane", "Startowe")

    MeteoDialogFrame(
        title = if (editingShoe != null) "Edytuj parę butów" else "Dodaj parę butów",
        onDismiss = onClose,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                    Text("Anuluj")
                }
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            onNotify("Podaj nazwę lub model buta!")
                            return@Button
                        }
                        val maxKm = maxKmStr.trim().toIntOrNull()?.coerceIn(100, 3000) ?: 800
                        val initKm = initialKmStr.replace(',', '.').trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        onSave(
                            RunnerShoe(
                                id = editingShoe?.id ?: "shoe_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                                name = name.trim(),
                                surface = surface,
                                initialKm = initKm,
                                maxKm = maxKm,
                                retired = retired
                            ),
                            editingShoe != null
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("shoe_save_button")
                ) {
                    Text("Zapisz buty")
                }
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Model / Nazwa buta") },
            placeholder = { Text("np. Nike Pegasus 41") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("shoe_name_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Przeznaczenie",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                surfaces.forEach { surf ->
                    FilterChip(
                        selected = surface == surf,
                        onClick = { surface = surf },
                        label = { Text(surf) }
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = maxKmStr,
                onValueChange = { maxKmStr = it },
                label = { Text("Limit żywotności (km)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = initialKmStr,
                onValueChange = { initialKmStr = it },
                label = { Text("Przebieg pocz. (km)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Wycofane / Emerytura",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Przebieg początkowy to km przed dodaniem do MeteoRun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
            Switch(checked = retired, onCheckedChange = { retired = it })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaceModal(
    editingRace: RunnerRace?,
    onClose: () -> Unit,
    onSave: (RunnerRace, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val presets = listOf("5" to "5 km", "10" to "10 km", "21.097" to "Półmaraton", "42.195" to "Maraton", "custom" to "Inny")
    var name by remember(editingRace) { mutableStateOf(editingRace?.name.orEmpty()) }
    var preset by remember(editingRace) {
        val d = editingRace?.distKm?.toString()
        val match = presets.firstOrNull { it.first == d || (editingRace != null && kotlin.math.abs((it.first.toDoubleOrNull() ?: -1.0) - editingRace.distKm) < 0.05) }
        mutableStateOf(match?.first ?: if (editingRace != null) "custom" else "10")
    }
    var customKmStr by remember(editingRace) { mutableStateOf((editingRace?.distKm ?: 10.0).toString()) }
    var surfaceType by remember(editingRace) { mutableStateOf(editingRace?.type ?: "asfalt") }
    var paid by remember(editingRace) { mutableStateOf(editingRace?.paid ?: true) }
    var date by remember(editingRace) { mutableStateOf(editingRace?.date?.ifBlank { RunnerMath.localDateStr() } ?: RunnerMath.localDateStr()) }
    var target by remember(editingRace) { mutableStateOf(editingRace?.target.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val raceTypes = listOf("asfalt" to "Asfalt", "trail" to "Trail", "mieszany" to "Mieszany", "bieznia" to "Bieżnia LA")

    MeteoDialogFrame(
        title = if (editingRace != null) "Edytuj zawody" else "Zaplanuj start w zawodach",
        onDismiss = onClose,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                    Text("Anuluj")
                }
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            onNotify("Podaj nazwę zawodów!")
                            return@Button
                        }
                        val distKm = (if (preset == "custom") customKmStr else preset)
                            .replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 10.0
                        onSave(
                            RunnerRace(
                                id = editingRace?.id ?: "race_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                                name = name.trim(),
                                date = date.ifBlank { RunnerMath.localDateStr() },
                                distKm = distKm,
                                type = surfaceType,
                                paid = paid,
                                target = target.trim()
                            ),
                            editingRace != null
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("race_save_button")
                ) {
                    Text("Zapisz zawody")
                }
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nazwa imprezy / biegu") },
            placeholder = { Text("np. Półmaraton Warszawski") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("race_name_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Dystans",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { (key, label) ->
                    FilterChip(
                        selected = preset == key,
                        onClick = {
                            preset = key
                            if (key != "custom") customKmStr = key
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (preset == "custom") {
            OutlinedTextField(
                value = customKmStr,
                onValueChange = { customKmStr = it },
                label = { Text("Wpisz dystans (km)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Typ trasy",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                raceTypes.forEach { (key, label) ->
                    FilterChip(
                        selected = surfaceType == key,
                        onClick = { surfaceType = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text("Data startu") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = "Wybierz datę startu")
            }
        }

        OutlinedTextField(
            value = target,
            onValueChange = { target = it },
            label = { Text("Cel czasowy (opcjonalnie)") },
            placeholder = { Text("np. sub 45:00") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (paid) "Opłata startowa: Opłacony" else "Opłata startowa: Do opłacenia",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Switch(checked = paid, onCheckedChange = { paid = it })
        }
    }

    if (showDatePicker) {
        val initialMs = RunnerMath.parseRunDate(date)?.time ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            date = RunnerMath.localDateStr(Date(ms))
                        }
                        showDatePicker = false
                    }
                ) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Anuluj") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun HistoryModal(
    runs: List<RunnerRun>,
    shoes: List<RunnerShoe>,
    onClose: () -> Unit,
    onEditRun: (RunnerRun) -> Unit,
    onInspectTelemetry: (RunnerRun) -> Unit,
    onRequestDeleteRun: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    var query by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<RunType?>(null) }

    val filteredRuns = remember(runs, query, filterType) {
        val q = query.trim().lowercase(Locale.ROOT)
        runs.filter { r ->
            val typeOk = filterType == null || r.runType == filterType
            val textOk = q.isEmpty() ||
                r.title.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                r.date.lowercase(Locale.ROOT).contains(q) ||
                r.notes.orEmpty().lowercase(Locale.ROOT).contains(q)
            typeOk && textOk
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(max = 780.dp),
                shape = RoundedCornerShape(palette.cardRadius),
                color = palette.surfaceSolid,
                border = BorderStroke(1.dp, palette.borderSubtle),
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Historia Twoich Biegów",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Łącznie zapisanych: ${runs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted
                            )
                        }
                        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Zamknij historię", tint = palette.textMuted)
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Szukaj po nazwie, dacie lub notatce…") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = filterType == null,
                                onClick = { filterType = null },
                                label = { Text("Wszystkie") }
                            )
                            RunType.entries.forEach { rt ->
                                FilterChip(
                                    selected = filterType == rt,
                                    onClick = { filterType = rt },
                                    label = { Text(WeatherConstants.RUN_TYPE_META[rt]?.label ?: rt.wire) }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)

                    if (filteredRuns.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (runs.isEmpty()) "Brak zapisanych biegów." else "Brak biegów pasujących do filtra.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredRuns, key = { it.id }) { run ->
                                val meta = WeatherConstants.RUN_TYPE_META[run.runType]
                                val shoe = shoes.firstOrNull { it.id == run.shoeId }
                                val pace = if (run.paceSec > 0) "${RunnerMath.secondsToTimeString(run.paceSec)}/km" else ""
                                val hasTelemetry = !run.splits.isNullOrEmpty() || !run.trackPoints.isNullOrEmpty() || !run.hrSamples.isNullOrEmpty()

                                MeteoSubcard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(meta?.color ?: palette.accent)
                                                )
                                                Spacer(Modifier.width(7.dp))
                                                Text(
                                                    text = "${String.format(Locale.US, "%.2f", run.km).replace('.', ',')} km · ${run.timeStr}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.textPrimary
                                                )
                                                if (pace.isNotEmpty()) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "($pace)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.textMuted
                                                    )
                                                }
                                            }
                                            if (!run.title.isNullOrBlank()) {
                                                Text(
                                                    text = run.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = palette.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val metaParts = buildList {
                                                add(run.date.ifBlank { "Brak daty" })
                                                add(meta?.label ?: run.type)
                                                run.avgHr?.let { add("♥ $it bpm") }
                                                run.elevGainM?.takeIf { it > 0 }?.let { add("↗ +$it m") }
                                                run.avgCadence?.let { add("$it spm") }
                                                run.rpe?.let { add("RPE $it/10") }
                                                shoe?.let { add(it.name) }
                                                run.source?.takeIf { it != "manual" }?.let { add(it.uppercase(Locale.US)) }
                                            }
                                            Text(
                                                text = metaParts.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textMuted
                                            )
                                            if (!run.notes.isNullOrBlank()) {
                                                Text(
                                                    text = run.notes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.textSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Row {
                                                if (hasTelemetry) {
                                                    IconButton(
                                                        onClick = {
                                                            onInspectTelemetry(run)
                                                            onClose()
                                                        },
                                                        modifier = Modifier.size(40.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.QueryStats,
                                                            contentDescription = "Telemetria biegu",
                                                            tint = palette.accent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onEditRun(run) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = "Edytuj bieg",
                                                        tint = palette.textSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onRequestDeleteRun(run.id) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "Usuń bieg",
                                                        tint = palette.statusDanger,
                                                        modifier = Modifier.size(18.dp)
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
        }
    }
}

@Composable
fun BaseKmModal(
    baseYearlyKm: Map<Int, Double>,
    runs: List<RunnerRun>,
    onClose: () -> Unit,
    onSave: (Int, Double) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val currentYear = remember { java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) }
    var yearStr by remember { mutableStateOf(currentYear.toString()) }
    var valStr by remember { mutableStateOf((baseYearlyKm[currentYear] ?: 0.0).toString()) }

    val parsedYear = yearStr.trim().toIntOrNull()
    val parsedVal = valStr.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
    val runsKm = remember(runs, parsedYear) {
        if (parsedYear == null) 0.0
        else runs.filter { r ->
            val d = RunnerMath.parseRunDate(r.date) ?: return@filter false
            val cal = java.util.Calendar.getInstance().apply { time = d }
            cal.get(java.util.Calendar.YEAR) == parsedYear
        }.sumOf { it.km }
    }

    MeteoDialogFrame(
        title = "Startowy kilometraż roku",
        onDismiss = onClose,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                    Text("Anuluj")
                }
                Button(
                    onClick = {
                        if (parsedYear == null || parsedYear !in 2000..2100) {
                            onNotify("Podaj prawidłowy rok (2000–2100)!")
                            return@Button
                        }
                        if (parsedVal < 0.0) {
                            onNotify("Kilometraż nie może być ujemny!")
                            return@Button
                        }
                        onSave(parsedYear, parsedVal)
                        onClose()
                    },
                    modifier = Modifier.weight(1f).testTag("basekm_save_button")
                ) {
                    Text("Zapisz")
                }
            }
        }
    ) {
        Text(
            text = "Dodaj kilometry przebiegnięte w tym roku przed rozpoczęciem korzystania z aplikacji — zostaną doliczone do rocznego kilometrażu. Wpisz 0, aby wyczyścić wartość.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = yearStr,
                onValueChange = { next ->
                    yearStr = next
                    val y = next.trim().toIntOrNull()
                    if (y != null && baseYearlyKm[y] != null) {
                        valStr = baseYearlyKm[y].toString()
                    }
                },
                label = { Text("Rok") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = valStr,
                onValueChange = { valStr = it },
                label = { Text("Bazowy km") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
            if (parsedYear == null) {
                Text("Podaj prawidłowy rok.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
            } else {
                Text(
                    text = "Biegi w aplikacji ($parsedYear): ${String.format(Locale.US, "%.1f", runsKm).replace('.', ',')} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Text(
                    text = "Bazowy kilometraż: ${String.format(Locale.US, "%.1f", parsedVal).replace('.', ',')} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Razem rok $parsedYear: ${String.format(Locale.US, "%.1f", runsKm + parsedVal).replace('.', ',')} km",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent
                )
            }
        }
    }
}

@Composable
fun ConfirmModal(
    state: ConfirmDialogState,
    onCancel: () -> Unit
) {
    if (!state.open) return
    val palette = LocalMeteoTheme.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.surfaceSolid,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = state.onConfirm,
                colors = if (state.destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = palette.statusDanger,
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_ok_button")
            ) {
                Text(state.confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.testTag("confirm_cancel_button")
            ) {
                Text("Anuluj")
            }
        }
    )
}
