package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.widget.WidgetAlertHelper
import com.example.widget.WidgetIconMapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.painterResource
import com.example.R
import kotlin.math.roundToInt
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.background.MeteoBackgroundScheduler
import com.example.data.local.NotificationSoundPreset
import com.example.domain.RunnerMath
import com.example.model.CustomHrZone
import com.example.model.IconSetMode
import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.StartSectionId
import com.example.model.SurfaceStyle
import com.example.model.TextScaleId
import com.example.model.ThemeId
import com.example.model.WeatherConstants
import com.example.ui.MeteoUiState
import com.example.ui.SettingsTabId
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ToneBadge
import com.example.ui.components.WeatherIcon
import com.example.ui.theme.LocalMeteoTheme
import com.example.ui.theme.hostAwareSystemBarsPadding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsDrawerDialog(
    state: MeteoUiState,
    activeTab: SettingsTabId,
    onChangeTab: (SettingsTabId) -> Unit,
    onClose: () -> Unit,
    onSaveProfile: (RunnerProfile) -> Unit,
    onSaveRecords: (RunnerRecords) -> Unit,
    onOpenAddShoe: () -> Unit,
    onOpenEditShoe: (RunnerShoe) -> Unit,
    onToggleShoeRetire: (String) -> Unit,
    onRequestDeleteShoe: (String) -> Unit,
    onOpenBaseKm: () -> Unit,
    onChangeTheme: (ThemeId) -> Unit,
    onChangeSurfaceStyle: (SurfaceStyle) -> Unit,
    onChangeIconMode: (IconSetMode) -> Unit,
    onChangeTextScale: (TextScaleId) -> Unit,
    onChangeStartSection: (StartSectionId) -> Unit,
    onToggleBgAnim: () -> Unit,
    onToggleNotifySound: () -> Unit,
    onChangeNotifySoundPreset: (NotificationSoundPreset) -> Unit,
    onToggleBgPush: (Boolean) -> Unit,
    onChangeBgInterval: (Int) -> Unit,
    onToggleOngoingStatus: (Boolean) -> Unit,
    onToggleStatusBarTemp: (Boolean) -> Unit,
    onRunBackgroundCheckNow: () -> Unit,
    onTestPushNotification: () -> Unit,
    onOpenEditLayout: () -> Unit,
    onResetOrder: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onImportBackupUri: (Uri) -> Unit,
    onOpenImportActivities: () -> Unit,
    onRequestResetData: () -> Unit,
    onSaveWeatherApiKey: (String) -> Unit,
    onSaveWeatherProvider: (String) -> Unit,
    onChangeWidgetOpacity: (Int) -> Unit = {}
) {
    val palette = LocalMeteoTheme.current
    val prefs = state.prefs

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackupUri(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackupUri(uri)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .then(hostAwareSystemBarsPadding(includeIme = true))
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(max = 820.dp),
                shape = RoundedCornerShape(palette.cardRadius),
                color = palette.surfaceSolid,
                border = BorderStroke(1.dp, palette.borderSubtle),
                shadowElevation = 18.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Ustawienia",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(48.dp).testTag("settings_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Zamknij ustawienia", tint = palette.textMuted)
                        }
                    }

                    // 5 Tabs
                    ScrollableTabRow(
                        selectedTabIndex = SettingsTabId.entries.indexOf(activeTab),
                        containerColor = palette.surfaceMuted,
                        contentColor = palette.accent,
                        edgePadding = 8.dp
                    ) {
                        SettingsTabId.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = { onChangeTab(tab) },
                                text = {
                                    Text(
                                        text = tab.titlePl,
                                        fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (activeTab) {
                            SettingsTabId.PROFILE -> ProfileSettingsTab(
                                profile = prefs.profile,
                                onSaveProfile = onSaveProfile,
                                onOpenOnboarding = {
                                    onClose()
                                    onOpenOnboarding()
                                }
                            )

                            SettingsTabId.RECORDS -> RecordsSettingsTab(
                                records = prefs.records,
                                onSaveRecords = onSaveRecords
                            )

                            SettingsTabId.GEAR -> GearSettingsTab(
                                shoes = state.shoes,
                                runs = state.runs,
                                onOpenAddShoe = onOpenAddShoe,
                                onOpenEditShoe = onOpenEditShoe,
                                onToggleShoeRetire = onToggleShoeRetire,
                                onRequestDeleteShoe = onRequestDeleteShoe,
                                onOpenBaseKm = onOpenBaseKm
                            )

                            SettingsTabId.APPEARANCE -> AppearanceSettingsTab(
                                prefs = prefs,
                                onChangeTheme = onChangeTheme,
                                onChangeSurfaceStyle = onChangeSurfaceStyle,
                                onChangeIconMode = onChangeIconMode,
                                onChangeTextScale = onChangeTextScale,
                                onChangeStartSection = onChangeStartSection,
                                onToggleBgAnim = onToggleBgAnim,
                                onToggleNotifySound = onToggleNotifySound,
                                onChangeNotifySoundPreset = onChangeNotifySoundPreset,
                                onToggleBgPush = onToggleBgPush,
                                onChangeBgInterval = onChangeBgInterval,
                                onToggleOngoingStatus = onToggleOngoingStatus,
                                onToggleStatusBarTemp = onToggleStatusBarTemp,
                                onRunBackgroundCheckNow = onRunBackgroundCheckNow,
                                onTestPushNotification = onTestPushNotification,
                                onOpenEditLayout = {
                                    onClose()
                                    onOpenEditLayout()
                                },
                                onResetOrder = onResetOrder,
                                onChangeWidgetOpacity = onChangeWidgetOpacity
                            )

                            SettingsTabId.DATA -> DataSettingsTab(
                                weatherProvider = prefs.weatherProvider,
                                weatherApiKey = prefs.weatherApiKey,
                                weatherSourceLabel = state.weatherState.weather?.sourceLabel.orEmpty(),
                                providerNotice = state.weatherState.providerNotice,
                                onSaveWeatherProvider = onSaveWeatherProvider,
                                onSaveWeatherApiKey = onSaveWeatherApiKey,
                                onExport = {
                                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                    exportLauncher.launch("meteorun-backup-$stamp.json")
                                },
                                onImportBackup = {
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onOpenImportActivities = {
                                    onClose()
                                    onOpenImportActivities()
                                },
                                onRequestResetData = onRequestResetData
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileSettingsTab(
    profile: RunnerProfile,
    onSaveProfile: (RunnerProfile) -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    var lastSyncedProfile by remember { mutableStateOf(profile) }
    var name by remember { mutableStateOf(TextFieldValue(profile.name, TextRange(profile.name.length))) }
    var gender by remember { mutableStateOf(profile.gender) }
    var weightStr by remember { mutableStateOf(TextFieldValue(profile.weight.toString(), TextRange(profile.weight.toString().length))) }
    var heightStr by remember { mutableStateOf(TextFieldValue(profile.height.toString(), TextRange(profile.height.toString().length))) }
    var hrRestStr by remember { mutableStateOf(TextFieldValue(profile.hrRest.toString(), TextRange(profile.hrRest.toString().length))) }
    var hrMaxStr by remember { mutableStateOf(TextFieldValue(profile.hrMax.toString(), TextRange(profile.hrMax.toString().length))) }
    var easyPace by remember { mutableStateOf(TextFieldValue(profile.easyPace, TextRange(profile.easyPace.length))) }
    var ageStr by remember { mutableStateOf(TextFieldValue("")) }
    var customZones by remember {
        mutableStateOf(
            profile.customHrZones?.takeIf { it.size == 5 }?.map {
                Triple(
                    it.id,
                    TextFieldValue(it.hrMin.toString(), TextRange(it.hrMin.toString().length)),
                    TextFieldValue(it.hrMax.toString(), TextRange(it.hrMax.toString().length))
                )
            }
        )
    }

    LaunchedEffect(profile) {
        if (profile != lastSyncedProfile) {
            lastSyncedProfile = profile
            if (name.text != profile.name) name = TextFieldValue(profile.name, TextRange(profile.name.length))
            gender = profile.gender
            val w = profile.weight.toString()
            if (weightStr.text != w) weightStr = TextFieldValue(w, TextRange(w.length))
            val h = profile.height.toString()
            if (heightStr.text != h) heightStr = TextFieldValue(h, TextRange(h.length))
            val r = profile.hrRest.toString()
            if (hrRestStr.text != r) hrRestStr = TextFieldValue(r, TextRange(r.length))
            val m = profile.hrMax.toString()
            if (hrMaxStr.text != m) hrMaxStr = TextFieldValue(m, TextRange(m.length))
            if (easyPace.text != profile.easyPace) easyPace = TextFieldValue(profile.easyPace, TextRange(profile.easyPace.length))
            customZones = profile.customHrZones?.takeIf { it.size == 5 }?.map {
                Triple(
                    it.id,
                    TextFieldValue(it.hrMin.toString(), TextRange(it.hrMin.toString().length)),
                    TextFieldValue(it.hrMax.toString(), TextRange(it.hrMax.toString().length))
                )
            }
        }
    }

    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Imię") },
        placeholder = { Text("np. Tomek") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = gender == "M",
            onClick = { gender = "M" },
            label = { Text("Mężczyzna") },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = gender == "K",
            onClick = { gender = "K" },
            label = { Text("Kobieta") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = weightStr,
            onValueChange = { weightStr = it },
            label = { Text("Waga (kg)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = heightStr,
            onValueChange = { heightStr = it },
            label = { Text("Wzrost (cm)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = hrRestStr,
            onValueChange = { hrRestStr = it },
            label = { Text("HR spoczynkowe") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = hrMaxStr,
            onValueChange = { hrMaxStr = it },
            label = { Text("HR maksymalne") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }

    // Age HRmax estimator
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = ageStr,
            onValueChange = { ageStr = it },
            label = { Text("Wiek (opcj.)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(120.dp)
        )
        OutlinedButton(
            onClick = {
                val age = ageStr.text.trim().toIntOrNull()
                if (age != null && age in 12..95) {
                    val computed = kotlin.math.round(208.0 - 0.7 * age).toInt().toString()
                    hrMaxStr = TextFieldValue(computed, TextRange(computed.length))
                }
            },
            enabled = ageStr.text.trim().toIntOrNull() in 12..95,
            modifier = Modifier.weight(1f)
        ) {
            Text("Wylicz HRmax (208−0,7×w)")
        }
    }

    OutlinedTextField(
        value = easyPace,
        onValueChange = { easyPace = it },
        label = { Text("Twoje tempo EASY (min/km)") },
        placeholder = { Text("05:30") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    // HR Zones Z1–Z5 editor
    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Strefy tętna Z1–Z5 (bpm)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = if (customZones != null) "Tryb ręczny (własne progi)" else "Automatycznie wg wzoru Karvonena",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            if (customZones != null) {
                TextButton(onClick = { customZones = null }) {
                    Text("Przywróć Karvonen")
                }
            } else {
                TextButton(
                    onClick = {
                        val r = hrRestStr.text.toIntOrNull() ?: profile.hrRest
                        val m = hrMaxStr.text.toIntOrNull() ?: profile.hrMax
                        customZones = RunnerMath.calculateDefaultHrZones(r, m).map {
                            val mn = it.hrMin.toString()
                            val mx = it.hrMax.toString()
                            Triple(it.id, TextFieldValue(mn, TextRange(mn.length)), TextFieldValue(mx, TextRange(mx.length)))
                        }
                    }
                ) {
                    Text("Edytuj ręcznie")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val safeRest = hrRestStr.text.toIntOrNull() ?: profile.hrRest
        val safeMax = hrMaxStr.text.toIntOrNull() ?: profile.hrMax
        val zonesToShow = customZones ?: RunnerMath.calculateDefaultHrZones(safeRest, safeMax).map {
            Triple(it.id, TextFieldValue(it.hrMin.toString()), TextFieldValue(it.hrMax.toString()))
        }
        val zoneNames = listOf("Regeneracja", "Baza (Easy)", "Tempo / II zak.", "Próg (LT)", "VO2max")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            zonesToShow.forEachIndexed { idx, (zId, minFv, maxFv) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = zId,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        modifier = Modifier.width(26.dp)
                    )
                    Text(
                        text = zoneNames.getOrElse(idx) { "" },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minFv,
                        onValueChange = { next ->
                            customZones = customZones?.mapIndexed { i, t -> if (i == idx) t.copy(second = next) else t }
                        },
                        enabled = customZones != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(72.dp)
                    )
                    Text("–", color = palette.textMuted)
                    OutlinedTextField(
                        value = maxFv,
                        onValueChange = { next ->
                            customZones = customZones?.mapIndexed { i, t -> if (i == idx) t.copy(third = next) else t }
                        },
                        enabled = customZones != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(72.dp)
                    )
                }
            }
        }
    }

    Button(
        onClick = {
            val safeW = (weightStr.text.replace(',', '.').toDoubleOrNull() ?: 75.0).coerceIn(35.0, 200.0)
            val safeH = (heightStr.text.replace(',', '.').toDoubleOrNull() ?: 180.0).coerceIn(120.0, 230.0)
            val safeR = (hrRestStr.text.toIntOrNull() ?: 55).coerceIn(30, 110)
            val safeM = (hrMaxStr.text.toIntOrNull() ?: 185).coerceIn(120, 230)
            val defaults = RunnerMath.calculateDefaultHrZones(safeR, safeM)
            val resolvedZones = customZones?.mapIndexed { idx, (id, mn, mx) ->
                val fb = defaults[idx]
                CustomHrZone(
                    id = id,
                    hrMin = (mn.text.toIntOrNull() ?: fb.hrMin).coerceIn(40, 230),
                    hrMax = (mx.text.toIntOrNull() ?: fb.hrMax).coerceIn(40, 235)
                )
            }
            onSaveProfile(
                profile.copy(
                    name = name.text.trim(),
                    gender = gender,
                    weight = safeW,
                    height = safeH,
                    hrRest = safeR,
                    hrMax = safeM,
                    easyPace = easyPace.text.trim().ifBlank { "05:30" },
                    customHrZones = resolvedZones
                )
            )
        },
        modifier = Modifier.fillMaxWidth().testTag("save_profile_button")
    ) {
        Text("Zapisz profil")
    }

    OutlinedButton(
        onClick = onOpenOnboarding,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Uruchom kreator startowy")
    }
}

@Composable
private fun RecordsSettingsTab(
    records: RunnerRecords,
    onSaveRecords: (RunnerRecords) -> Unit
) {
    var lastSyncedRecords by remember { mutableStateOf(records) }
    var d1k by remember { mutableStateOf(TextFieldValue(records.d1k, TextRange(records.d1k.length))) }
    var d3k by remember { mutableStateOf(TextFieldValue(records.d3k, TextRange(records.d3k.length))) }
    var d5k by remember { mutableStateOf(TextFieldValue(records.d5k, TextRange(records.d5k.length))) }
    var d10k by remember { mutableStateOf(TextFieldValue(records.d10k, TextRange(records.d10k.length))) }
    var d21k by remember { mutableStateOf(TextFieldValue(records.d21k, TextRange(records.d21k.length))) }
    var d42k by remember { mutableStateOf(TextFieldValue(records.d42k, TextRange(records.d42k.length))) }

    LaunchedEffect(records) {
        if (records != lastSyncedRecords) {
            lastSyncedRecords = records
            if (d1k.text != records.d1k) d1k = TextFieldValue(records.d1k, TextRange(records.d1k.length))
            if (d3k.text != records.d3k) d3k = TextFieldValue(records.d3k, TextRange(records.d3k.length))
            if (d5k.text != records.d5k) d5k = TextFieldValue(records.d5k, TextRange(records.d5k.length))
            if (d10k.text != records.d10k) d10k = TextFieldValue(records.d10k, TextRange(records.d10k.length))
            if (d21k.text != records.d21k) d21k = TextFieldValue(records.d21k, TextRange(records.d21k.length))
            if (d42k.text != records.d42k) d42k = TextFieldValue(records.d42k, TextRange(records.d42k.length))
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = d1k, onValueChange = { d1k = it }, label = { Text("1 km (mm:ss)") }, placeholder = { Text("03:30") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = d3k, onValueChange = { d3k = it }, label = { Text("3 km (mm:ss)") }, placeholder = { Text("12:30") }, singleLine = true, modifier = Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = d5k, onValueChange = { d5k = it }, label = { Text("5 km (mm:ss)") }, placeholder = { Text("21:30") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = d10k, onValueChange = { d10k = it }, label = { Text("10 km (mm:ss)") }, placeholder = { Text("45:00") }, singleLine = true, modifier = Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = d21k, onValueChange = { d21k = it }, label = { Text("Półmaraton") }, placeholder = { Text("01:42:00") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = d42k, onValueChange = { d42k = it }, label = { Text("Maraton") }, placeholder = { Text("03:35:00") }, singleLine = true, modifier = Modifier.weight(1f))
    }

    Button(
        onClick = {
            onSaveRecords(
                RunnerRecords(
                    d1k = d1k.text.trim(),
                    d3k = d3k.text.trim(),
                    d5k = d5k.text.trim(),
                    d10k = d10k.text.trim(),
                    d21k = d21k.text.trim(),
                    d42k = d42k.text.trim()
                )
            )
        },
        modifier = Modifier.fillMaxWidth().testTag("save_records_button")
    ) {
        Text("Zapisz rekordy")
    }
}

@Composable
private fun GearSettingsTab(
    shoes: List<RunnerShoe>,
    runs: List<RunnerRun>,
    onOpenAddShoe: () -> Unit,
    onOpenEditShoe: (RunnerShoe) -> Unit,
    onToggleShoeRetire: (String) -> Unit,
    onRequestDeleteShoe: (String) -> Unit,
    onOpenBaseKm: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Twoje buty biegowe",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Button(onClick = onOpenAddShoe, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Dodaj parę")
        }
    }

    if (shoes.isEmpty()) {
        MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Brak dodanych butów.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shoes.forEach { shoe ->
                val km = shoe.initialKm + runs.filter { it.shoeId == shoe.id }.sumOf { it.km }
                MeteoSubcard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shoe.name + if (shoe.retired) " (Wycofane)" else "",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "${shoe.surface} · ${String.format(Locale.US, "%.1f", km).replace('.', ',')} / ${shoe.maxKm} km",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                        IconButton(onClick = { onOpenEditShoe(shoe) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Edytuj buty", tint = palette.textSecondary)
                        }
                        IconButton(onClick = { onToggleShoeRetire(shoe.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (shoe.retired) Icons.Default.Restore else Icons.Default.Archive,
                                contentDescription = if (shoe.retired) "Przywróć buty" else "Wycofaj buty",
                                tint = palette.textSecondary
                            )
                        }
                        IconButton(onClick = { onRequestDeleteShoe(shoe.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Usuń buty", tint = palette.statusDanger)
                        }
                    }
                }
            }
        }
    }

    HorizontalDivider(color = palette.borderSubtle)
    OutlinedButton(onClick = onOpenBaseKm, modifier = Modifier.fillMaxWidth()) {
        Text("Edytuj startowy kilometraż roku")
    }
}

@Composable
private fun AppearanceSettingsTab(
    prefs: com.example.data.local.UserPreferencesState,
    onChangeTheme: (ThemeId) -> Unit,
    onChangeSurfaceStyle: (SurfaceStyle) -> Unit,
    onChangeIconMode: (IconSetMode) -> Unit,
    onChangeTextScale: (TextScaleId) -> Unit,
    onChangeStartSection: (StartSectionId) -> Unit,
    onToggleBgAnim: () -> Unit,
    onToggleNotifySound: () -> Unit,
    onChangeNotifySoundPreset: (NotificationSoundPreset) -> Unit,
    onToggleBgPush: (Boolean) -> Unit,
    onChangeBgInterval: (Int) -> Unit,
    onToggleOngoingStatus: (Boolean) -> Unit,
    onToggleStatusBarTemp: (Boolean) -> Unit,
    onRunBackgroundCheckNow: () -> Unit,
    onTestPushNotification: () -> Unit,
    onOpenEditLayout: () -> Unit,
    onResetOrder: () -> Unit,
    onChangeWidgetOpacity: (Int) -> Unit = {}
) {
    val palette = LocalMeteoTheme.current

    // 1. Rozmiar tekstu
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rozmiar tekstu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WeatherConstants.TEXT_SCALE_OPTIONS.forEach { opt ->
                val selected = prefs.textScale == opt.value
                MeteoSubcard(
                    modifier = Modifier.weight(1f),
                    bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                    borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                    onClick = { onChangeTextScale(opt.value) }
                ) {
                    Text(opt.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (selected) palette.accent else palette.textPrimary)
                    Text(opt.desc, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
            }
        }
    }

    // 2. Styl interfejsu (6 styles)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Styl interfejsu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        val chunked = WeatherConstants.SURFACE_STYLE_OPTIONS.chunked(2)
        chunked.forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { opt ->
                    val selected = prefs.surfaceStyle == opt.value
                    MeteoSubcard(
                        modifier = Modifier.weight(1f),
                        bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                        borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                        onClick = { onChangeSurfaceStyle(opt.value) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) palette.accent else palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            opt.swatchHex?.let { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 20.dp, height = 10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(hex))
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(opt.desc, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                }
            }
        }
    }

    // 3. Motyw kolorystyczny (4 themes)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Wybierz motyw", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        WeatherConstants.THEMES.forEach { t ->
            val selected = prefs.themeId == t.value
            MeteoSubcard(
                modifier = Modifier.fillMaxWidth(),
                bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                onClick = { onChangeTheme(t.value) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${t.emoji}  ${t.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) palette.accent else palette.textPrimary
                    )
                    if (selected) ToneBadge("Aktywny", tone = "accent")
                }
            }
        }
    }

    // 4. Sekcja startowa
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sekcja startowa po uruchomieniu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WeatherConstants.START_SECTION_OPTIONS.forEach { opt ->
                val selected = prefs.startSection == opt.value
                MeteoSubcard(
                    modifier = Modifier.weight(1f),
                    bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                    borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                    onClick = { onChangeStartSection(opt.value) }
                ) {
                    Text(opt.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (selected) palette.accent else palette.textPrimary)
                    Text(opt.desc, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
            }
        }
    }

    // 5. Kolejność widgetów
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Układ i kolejność widgetów", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenEditLayout, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Przestawiaj widgety")
            }
            OutlinedButton(onClick = onResetOrder) {
                Icon(Icons.Default.RotateLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Domyślna")
            }
        }
    }

    // 5b. Widżety na pulpit (krycie tła i ikony pogodowe)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Widżety na pulpit telefonu",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = palette.textSecondary
        )
        Text(
            "Dostosuj krycie tła i przezroczystość widżetu pogodowego i biegowego na ekranie głównym.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )

        // Presety krycia tła
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val presets = listOf(
                100 to "100%",
                85 to "85% (Domyślne)",
                60 to "60% (Szkło)",
                30 to "30%",
                0 to "0% (Przezroczysty)"
            )
            presets.forEach { (pct, label) ->
                val selected = prefs.widgetOpacityPercent == pct
                FilterChip(
                    selected = selected,
                    onClick = { onChangeWidgetOpacity(pct) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("widget_opacity_${pct}_chip")
                )
            }
        }

        // Suwak dokładnej wartości krycia
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Slider(
                value = prefs.widgetOpacityPercent.toFloat(),
                onValueChange = { onChangeWidgetOpacity(it.roundToInt()) },
                valueRange = 0f..100f,
                steps = 19,
                modifier = Modifier.weight(1f).testTag("widget_opacity_slider")
            )
            Text(
                text = "${prefs.widgetOpacityPercent}%",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
                modifier = Modifier.width(44.dp)
            )
        }

        // Podgląd na żywo widżetu z wybranym kryciem
        val previewAlpha = prefs.widgetOpacityPercent.coerceIn(0, 100) / 100f
        val previewBg = Color(0xFF0F172A).copy(alpha = previewAlpha)
        val previewCond = RunnerMath.translateWeatherCondition(
            prefs.lastWeatherCondCode,
            prefs.lastWeatherIsDay,
            prefs.lastWeatherCondText.ifBlank { "Słonecznie" }
        )
        val previewPrecip = if (prefs.lastWeatherPrecipMm > 0.0) {
            String.format(Locale.US, "%.1f", prefs.lastWeatherPrecipMm).replace('.', ',') + " mm"
        } else {
            "${prefs.lastWeatherPrecipChance}%"
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(previewBg)
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)), RoundedCornerShape(28.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = prefs.lastCity.ifBlank { "Warszawa" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "MeteoRun",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF38BDF8)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val previewIcon = WidgetIconMapper.mapConditionToGlanceIcon(
                            prefs.lastWeatherCondCode,
                            prefs.lastWeatherIsDay,
                            previewCond
                        )
                        Image(
                            painter = painterResource(id = previewIcon),
                            contentDescription = null,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "${prefs.lastWeatherTempC.roundToInt()}°C",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = previewCond,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x401E293B))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${prefs.lastWeatherWindKph.roundToInt()} km/h · $previewPrecip",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1
                        )
                        Text(
                            text = "Wilg. ${prefs.lastWeatherHumidity}% · ${prefs.lastWeatherPressureMb.roundToInt()} hPa",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val previewDot = WidgetAlertHelper.dotColorForLevel(prefs.lastWeatherRsoLevel)
                    val previewBadge = WidgetAlertHelper.formatBadge(
                        prefs.lastWeatherRsoLevel,
                        prefs.lastWeatherRsoUpcoming
                    )
                    val previewStatusText = when (prefs.lastWeatherRsoLevel) {
                        0 -> "Brak aktywnych alertów"
                        WidgetAlertHelper.LEVEL_RCB -> {
                            val clean = com.example.data.network.RsoService
                                .stripRedundantRcbPrefix(prefs.lastWeatherRsoTitle)
                                .ifBlank { "Alert RCB" }
                            "$previewBadge · $clean"
                        }
                        else -> "$previewBadge · ${prefs.lastWeatherRsoTitle.ifBlank { "Alert" }}"
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(previewDot)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = previewStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (prefs.lastWeatherRsoLevel != 0) Color.White else Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // 6. Zestaw ikon pogody (8 modes with live WeatherIcon preview)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Zestaw ikon pogody (GitHub i lokalne)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textSecondary)
        WeatherConstants.ICON_SET_OPTIONS.forEach { opt ->
            val selected = prefs.iconMode == opt.value
            MeteoSubcard(
                modifier = Modifier.fillMaxWidth(),
                bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                onClick = { onChangeIconMode(opt.value) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WeatherIcon(
                            code = 1003,
                            isDay = true,
                            cdnUrl = "https://cdn.weatherapi.com/weather/64x64/day/116.png",
                            text = "Częściowe zachmurzenie",
                            mode = opt.value,
                            size = 32.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opt.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (selected) palette.accent else palette.textPrimary)
                            Text(opt.desc, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                    }
                    if (selected) ToneBadge("Aktywny", tone = "accent")
                }
            }
        }
    }

    // 7. Animacje i dźwięk
    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Animacje atmosfery w tle",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Switch(checked = prefs.bgAnim, onCheckedChange = { onToggleBgAnim() })
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.borderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Dźwięki powiadomień",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        com.example.data.local.NotificationSoundPlayer.play(
                            prefs.notifySoundPreset,
                            com.example.model.NotificationSeverity.WARN,
                            force = true
                        )
                    }
                ) {
                    Text("Testuj")
                }
                Switch(checked = prefs.notifySoundEnabled, onCheckedChange = { onToggleNotifySound() })
            }
        }
        Spacer(Modifier.height(6.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NotificationSoundPreset.entries.forEach { preset ->
                FilterChip(
                    selected = prefs.notifySoundPreset == preset,
                    onClick = { onChangeNotifySoundPreset(preset) },
                    label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }

    // 8. Powiadomienia push w tle, stałe powiadomienie oraz temperatura na pasku stanu
    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Powiadomienia systemowe i pasek stanu",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Powiadomienia push w tle",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Aktualizuje lokalizację w tle i wysyła alerty RSO, burze oraz ulewy.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            Switch(
                checked = prefs.bgPushEnabled,
                onCheckedChange = onToggleBgPush,
                modifier = Modifier.testTag("bg_push_switch")
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Interwał odświeżania pogody i widżetu",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
        )
        Text(
            text = "Automatycznie aktualizuje pogodę w aplikacji, alerty w tle oraz widżety na pulpicie.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted
        )
        Spacer(Modifier.height(4.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MeteoBackgroundScheduler.INTERVAL_OPTIONS_MIN.forEach { mins ->
                val label = when (mins) {
                    15 -> "15 min"
                    30 -> "30 min"
                    60 -> "1 godz."
                    else -> "3 godz."
                }
                FilterChip(
                    selected = prefs.bgCheckIntervalMinutes == mins,
                    onClick = { onChangeBgInterval(mins) },
                    label = {
                        Text(
                            text = label,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("bg_interval_${mins}_chip")
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = palette.borderSubtle)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Stałe powiadomienie z pogodą",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Pokazuje na stałe lokalizację, temperaturę i opis warunków.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            Switch(
                checked = prefs.ongoingStatusEnabled,
                onCheckedChange = onToggleOngoingStatus,
                modifier = Modifier.testTag("ongoing_weather_switch")
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Temperatura obok zegara (pasek stanu)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Działa niezależnie — wyświetla aktualną temperaturę na górnym pasku telefonu.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            Switch(
                checked = prefs.statusBarTempEnabled,
                onCheckedChange = onToggleStatusBarTemp,
                modifier = Modifier.testTag("status_bar_temp_switch")
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = palette.borderSubtle)

        val ctx = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var permTick by remember { mutableIntStateOf(0) }
        var showBgLocDisclosure by remember { mutableStateOf(false) }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    permTick++
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val hasFgLocation = remember(permTick) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        val hasBgLocation = remember(permTick) {
            MeteoBackgroundScheduler.hasBackgroundLocation(ctx)
        }
        val isIgnoringBatteryOpt = remember(permTick) {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
        }

        val openAppSettings = {
            runCatching {
                val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", ctx.packageName, null)
                }
                ctx.startActivity(i)
            }
        }

        val bgLocLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) {
            permTick++
        }

        val fgLocLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) {
            permTick++
            val fgNow = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fgNow && !MeteoBackgroundScheduler.hasBackgroundLocation(ctx)) {
                showBgLocDisclosure = true
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Stała lokalizacja w tle (widgety)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = when {
                        hasBgLocation -> "Aktywna (Zezwalaj zawsze) — widgety same zmieniają miasto po przemieszczeniu."
                        hasFgLocation -> "Tylko w aplikacji — włącz „Zezwalaj zawsze”, aby widgety aktualizowały miasto w tle."
                        else -> "Brak zgody na lokalizację — włącz, aby automatycznie dopasowywać miasto."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        hasBgLocation -> palette.statusGood
                        hasFgLocation -> palette.statusWarn
                        else -> palette.textMuted
                    }
                )
            }
            OutlinedButton(
                onClick = {
                    when {
                        hasBgLocation -> openAppSettings()
                        !hasFgLocation -> fgLocLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                        else -> showBgLocDisclosure = true
                    }
                },
                modifier = Modifier.testTag("bg_location_button")
            ) {
                Text(
                    text = when {
                        hasBgLocation -> "Ustawienia"
                        !hasFgLocation -> "Włącz"
                        else -> "Zezwól"
                    },
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Bateria i praca w tle (Android / Motorola)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = if (isIgnoringBatteryOpt) {
                        "Bez ograniczeń baterii. W Ustawieniach sprawdź też dane w tle i autostart."
                    } else {
                        "System ogranicza aplikację w tle — ustaw baterię na „Bez ograniczeń”, aby widgety nie zamarzały."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isIgnoringBatteryOpt) palette.statusGood else palette.statusWarn
                )
            }
            OutlinedButton(
                onClick = { openAppSettings() },
                modifier = Modifier.testTag("battery_settings_button")
            ) {
                Text("Bateria", maxLines = 1)
            }
        }

        if (showBgLocDisclosure) {
            AlertDialog(
                onDismissRequest = { showBgLocDisclosure = false },
                title = { Text("Lokalizacja w tle dla widgetów") },
                text = {
                    Text(
                        "MeteoRun pobiera przybliżoną lokalizację w tle tylko podczas okresowego odświeżania pogody i alertów RCB (co 15–180 min), aby widgety automatycznie zmieniały miejscowość podczas podróży. Lokalizacja nie jest śledzona w sposób ciągły ani udostępniana.\n\n" +
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                "W ustawieniach wybierz: Uprawnienia → Lokalizacja → Zezwalaj zawsze."
                            } else {
                                "W kolejnym oknie wybierz „Zezwalaj zawsze”."
                            }
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showBgLocDisclosure = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                bgLocLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            }
                        }
                    ) {
                        Text("Przejdź")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBgLocDisclosure = false }) {
                        Text("Anuluj")
                    }
                }
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRunBackgroundCheckNow,
                modifier = Modifier.weight(1f).testTag("bg_check_now_button")
            ) {
                Text("Sprawdź teraz", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onTestPushNotification,
                modifier = Modifier.weight(1f).testTag("test_push_button")
            ) {
                Text("Testuj push", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DataSettingsTab(
    weatherProvider: String,
    weatherApiKey: String,
    weatherSourceLabel: String,
    providerNotice: String?,
    onSaveWeatherProvider: (String) -> Unit,
    onSaveWeatherApiKey: (String) -> Unit,
    onExport: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenImportActivities: () -> Unit,
    onRequestResetData: () -> Unit
) {
    val palette = LocalMeteoTheme.current

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Źródło danych pogodowych", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Wybierz głównego dostawcę prognozy (większość działa bez żadnego klucza API). Dni wykraczające poza zakres oraz jakość powietrza są automatycznie dopełniane z Open-Meteo.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WeatherConstants.WEATHER_PROVIDERS.forEach { opt ->
                val selected = weatherProvider == opt.id
                MeteoSubcard(
                    modifier = Modifier.fillMaxWidth().testTag("weather_provider_${opt.id}"),
                    bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                    borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                    onClick = { onSaveWeatherProvider(opt.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = opt.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) palette.accent else palette.textPrimary
                            )
                            Text(
                                text = opt.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted
                            )
                        }
                        if (selected) {
                            ToneBadge("Aktywny", tone = "accent")
                        } else if (!opt.requiresKey) {
                            ToneBadge("Bez klucza", tone = "neutral")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val hasForeignAlerts = weatherProvider == "weather_api" && weatherApiKey.isNotBlank()
        MeteoSubcard(
            modifier = Modifier.fillMaxWidth(),
            bgColorOverride = if (hasForeignAlerts) palette.statusGood.copy(alpha = 0.12f) else palette.statusWarn.copy(alpha = 0.14f),
            borderColorOverride = if (hasForeignAlerts) palette.statusGood.copy(alpha = 0.45f) else palette.statusWarn.copy(alpha = 0.5f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (hasForeignAlerts) palette.statusGood else palette.statusWarn,
                    modifier = Modifier.size(18.dp).padding(top = 1.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (hasForeignAlerts) "Alerty poza Polską aktywne (WeatherAPI)" else "Alerty i ostrzeżenia poza Polską",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasForeignAlerts) palette.statusGood else palette.statusWarn
                    )
                    Text(
                        text = "W Polsce ostrzeżenia IMGW, RCB i RSO działają z każdym dostawcą. Poza granicami Polski alerty pogodowe wymagają wyboru WeatherAPI i wpisania własnego klucza API — bez niego ostrzeżenia zagraniczne nie będą dostępne.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Klucz WeatherAPI (alerty poza Polską)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Wpisz darmowy klucz z weatherapi.com, aby korzystać z WeatherAPI oraz otrzymywać ostrzeżenia i alerty pogodowe również poza Polską. Dalsze dni dopełniane są z Open-Meteo.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        if (weatherProvider == "weather_api" && (weatherSourceLabel.isNotBlank() || !providerNotice.isNullOrBlank())) {
            Spacer(Modifier.height(8.dp))
            val isError = !providerNotice.isNullOrBlank()
            MeteoSubcard(
                modifier = Modifier.fillMaxWidth(),
                bgColorOverride = if (isError) palette.statusDanger.copy(alpha = 0.14f) else palette.accentSoft,
                borderColorOverride = if (isError) palette.statusDanger.copy(alpha = 0.5f) else palette.accent.copy(alpha = 0.45f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (isError) providerNotice.orEmpty() else "Połączono poprawnie · $weatherSourceLabel",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) palette.statusDanger else palette.accent
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        var apiKeyInput by remember { mutableStateOf(TextFieldValue(weatherApiKey, TextRange(weatherApiKey.length))) }
        LaunchedEffect(weatherApiKey) {
            if (apiKeyInput.text != weatherApiKey) {
                apiKeyInput = TextFieldValue(weatherApiKey, TextRange(weatherApiKey.length))
            }
        }
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            label = { Text("Klucz API WeatherAPI") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("weather_api_key_input")
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onSaveWeatherApiKey(apiKeyInput.text.trim()) },
            modifier = Modifier.fillMaxWidth().testTag("save_weather_api_key_button")
        ) {
            Text("Zapisz i sprawdź klucz WeatherAPI")
        }
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Lokalna baza Room + DataStore", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Wszystkie dane (biegi, trasy GPS, plany treningowe, buty, zawody, rekordy, notatka oraz ustawienia) są trwale zapisywane na urządzeniu.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Eksportuj kopię zapasową (.json)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Zapisz pełną kopię wszystkich danych do pliku JSON kompatybilnego z webową wersją MeteoRun 2.0.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = onExport, modifier = Modifier.fillMaxWidth().testTag("export_backup_button")) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Eksportuj do pliku (.json)")
        }
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Importuj treningi z plików", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Wgraj pliki .gpx, .tcx, .fit lub .csv z zegarków Garmin, Suunto albo eksportu Strava.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onOpenImportActivities, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Importuj GPX / TCX / FIT / CSV")
        }
    }

    MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
        Text("Importuj kopię zapasową (.json)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Wgraj plik z kopią zapasową. Uwaga: import zastąpi wszystkie obecne dane w aplikacji.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.statusDanger
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onImportBackup, modifier = Modifier.fillMaxWidth().testTag("import_backup_button")) {
            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Wybierz plik kopii (.json)")
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(palette.subcardRadius),
        color = palette.statusDanger.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, palette.statusDanger.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Strefa niebezpieczna",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.statusDanger
            )
            Text(
                text = "Usuwa wszystkie dane z urządzenia (profil, biegi, plany treningowe, buty, zawody, rekordy, notatkę). Operacja jest nieodwracalna.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Button(
                onClick = onRequestResetData,
                colors = ButtonDefaults.buttonColors(containerColor = palette.statusDanger, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().testTag("reset_all_data_button")
            ) {
                Text("Resetuj wszystkie dane")
            }
        }
    }
}
