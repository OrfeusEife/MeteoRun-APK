package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.IconSetMode
import com.example.model.RunnerProfile
import com.example.model.RunnerShoe
import com.example.model.ThemeId
import com.example.model.WeatherConstants
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ToneBadge
import com.example.ui.components.WeatherIcon
import com.example.ui.theme.LocalMeteoTheme
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun OnboardingWizardDialog(
    initialProfile: RunnerProfile,
    initialTheme: ThemeId,
    initialCity: String,
    initialIconMode: IconSetMode,
    initialProvider: String,
    notificationsEnabled: Boolean,
    locating: Boolean,
    onChangeTheme: (ThemeId) -> Unit,
    onChangeIconMode: (IconSetMode) -> Unit,
    onSelectProvider: (String) -> Unit,
    onEnableNotifications: () -> Unit,
    onUseGps: () -> Unit,
    onComplete: (RunnerProfile, String?, ThemeId, RunnerShoe?) -> Unit,
    onSkip: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(TextFieldValue(initialProfile.name, TextRange(initialProfile.name.length))) }
    var gender by remember { mutableStateOf(initialProfile.gender) }
    var weightStr by remember { mutableStateOf(TextFieldValue(initialProfile.weight.toString(), TextRange(initialProfile.weight.toString().length))) }
    var heightStr by remember { mutableStateOf(TextFieldValue(initialProfile.height.toString(), TextRange(initialProfile.height.toString().length))) }
    var hrRestStr by remember { mutableStateOf(TextFieldValue(initialProfile.hrRest.toString(), TextRange(initialProfile.hrRest.toString().length))) }
    var hrMaxStr by remember { mutableStateOf(TextFieldValue(initialProfile.hrMax.toString(), TextRange(initialProfile.hrMax.toString().length))) }
    val initPace = initialProfile.easyPace.ifBlank { "05:30" }
    var easyPace by remember { mutableStateOf(TextFieldValue(initPace, TextRange(initPace.length))) }
    var city by remember { mutableStateOf(TextFieldValue(initialCity, TextRange(initialCity.length))) }
    var lastAutoCity by remember { mutableStateOf(initialCity) }
    LaunchedEffect(initialCity) {
        if (initialCity.isNotBlank() && initialCity != lastAutoCity && (city.text.isBlank() || city.text == lastAutoCity)) {
            city = TextFieldValue(initialCity, TextRange(initialCity.length))
            lastAutoCity = initialCity
        }
    }
    var selectedTheme by remember(initialTheme) { mutableStateOf(initialTheme) }
    var ageStr by remember { mutableStateOf(TextFieldValue("")) }
    var selectedProvider by remember(initialProvider) { mutableStateOf(initialProvider) }
    var selectedIconMode by remember(initialIconMode) { mutableStateOf(initialIconMode) }

    var addShoe by remember { mutableStateOf(false) }
    var shoeName by remember { mutableStateOf(TextFieldValue("")) }
    var shoeSurface by remember { mutableStateOf("Asfalt") }
    var shoeInitialKmStr by remember { mutableStateOf(TextFieldValue("0", TextRange(1))) }
    var shoeMaxKmStr by remember { mutableStateOf(TextFieldValue("800", TextRange(3))) }

    val stepTitles = listOf(
        "Witaj w MeteoRun",
        "Twoje parametry",
        "Tętno i tempo Easy",
        "Motyw i obuwie",
        "Ikony pogody",
        "Źródło pogody",
        "Powiadomienia"
    )

    Dialog(
        onDismissRequest = onSkip,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 14.dp),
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
                shadowElevation = 20.dp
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = "KROK ${step + 1} Z ${stepTitles.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accent
                                )
                                Text(
                                    text = stepTitles[step],
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onSkip, modifier = Modifier.testTag("onboarding_skip_button")) {
                                Text("Pomiń")
                            }
                            IconButton(onClick = onSkip, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Zamknij kreator", tint = palette.textMuted)
                            }
                        }
                    }

                    // Progress indicator
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(stepTitles.size) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (idx <= step) palette.accent else palette.borderStrong)
                                    .clickable { step = idx }
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)

                    // Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (step) {
                            4 -> {
                                Text(
                                    text = "Wybierz styl ikon pogody. Widget na ekranie głównym użyje tego samego zestawu. Zmienisz go później w Ustawieniach → Wygląd.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                WeatherConstants.ICON_SET_OPTIONS.forEach { opt ->
                                    val selected = selectedIconMode == opt.value
                                    MeteoSubcard(
                                        modifier = Modifier.fillMaxWidth(),
                                        bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                                        borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                                        onClick = {
                                            selectedIconMode = opt.value
                                            onChangeIconMode(opt.value)
                                        }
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
                                                    Text(
                                                        text = opt.label,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selected) palette.accent else palette.textPrimary
                                                    )
                                                    Text(
                                                        text = opt.desc,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.textMuted
                                                    )
                                                }
                                            }
                                            if (selected) ToneBadge("Wybrany", tone = "accent")
                                        }
                                    }
                                }
                            }
                            5 -> {
                                Text(
                                    text = "Wybierz głównego dostawcę prognozy. Większość działa bez klucza API, a brakujące dni i jakość powietrza są dopełniane z Open-Meteo. Zawsze możesz to zmienić w Ustawieniach → Dane.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                WeatherConstants.WEATHER_PROVIDERS.filter { !it.requiresKey }.forEach { opt ->
                                    val selected = selectedProvider == opt.id
                                    MeteoSubcard(
                                        modifier = Modifier.fillMaxWidth(),
                                        bgColorOverride = if (selected) palette.accentSoft else palette.surfaceMuted,
                                        borderColorOverride = if (selected) palette.accent else palette.borderSubtle,
                                        onClick = {
                                            selectedProvider = opt.id
                                            onSelectProvider(opt.id)
                                        }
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
                                            if (selected) ToneBadge("Wybrany", tone = "accent")
                                        }
                                    }
                                }
                                Text(
                                    text = "WeatherAPI.com wymaga własnego klucza. Dodasz go później w Ustawieniach → Dane.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                            6 -> {
                                MeteoSubcard(
                                    modifier = Modifier.fillMaxWidth(),
                                    bgColorOverride = palette.accentSoft
                                ) {
                                    Text(
                                        text = "Powiadomienia w tle",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "MeteoRun sprawdza pogodę w tle i wyśle powiadomienie, gdy pojawi się ostrzeżenie IMGW lub RSO albo prognoza przewiduje silny wiatr lub opad. Przy pierwszym włączeniu Android poprosi o zgodę.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                if (notificationsEnabled) {
                                    ToneBadge("Powiadomienia włączone", tone = "good")
                                } else {
                                    Button(
                                        onClick = onEnableNotifications,
                                        modifier = Modifier.fillMaxWidth().testTag("onboarding_enable_notifications")
                                    ) {
                                        Text("Włącz powiadomienia")
                                    }
                                    Text(
                                        text = "Możesz to pominąć i włączyć później w Ustawieniach.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted
                                    )
                                }
                            }
                            0 -> {
                                MeteoSubcard(
                                    modifier = Modifier.fillMaxWidth(),
                                    bgColorOverride = palette.accentSoft
                                ) {
                                    Text(
                                        text = "Twój osobisty asystent pogody i treningu biegowego",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "MeteoRun dopasuje tempo Easy do temperatury, wiatru i punktu rosy, podpowie strój oraz nawodnienie i policzy obciążenie treningowe (VO2max, ATL, CTL, TSB). Wszystkie pola możesz uzupełnić teraz lub później w Ustawieniach.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }

                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Jak masz na imię? (opcjonalnie)") },
                                    placeholder = { Text("Np. Tomek") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = city,
                                        onValueChange = { city = it },
                                        label = { Text("Domyślne miasto dla pogody") },
                                        placeholder = { Text("Np. Warszawa") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = onUseGps,
                                        enabled = !locating,
                                        modifier = Modifier.height(52.dp)
                                    ) {
                                        if (locating) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Default.LocationOn, contentDescription = "Wykryj lokalizację przez GPS")
                                        }
                                    }
                                }
                            }

                            1 -> {
                                MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Parametry ciała (opcjonalnie): waga i płeć pomagają dokładniej wyliczyć zapotrzebowanie na płyny (ml/h), spalane kalorie i obciążenie TRIMP.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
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
                            }

                            2 -> {
                                MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Default.Favorite, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Strefy tętna i tempo Easy: na ich podstawie korygujemy tempo w upał/mróz oraz wyznaczamy strefy Z1–Z5 na wykresach treningów.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = easyPace,
                                    onValueChange = { easyPace = it },
                                    label = { Text("Tempo Easy (min/km)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = ageStr,
                                        onValueChange = { ageStr = it },
                                        label = { Text("Wiek") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.width(100.dp)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val age = ageStr.text.trim().toIntOrNull()
                                            if (age != null && age in 12..95) {
                                                val computed = (208.0 - 0.7 * age).roundToInt().toString()
                                                hrMaxStr = TextFieldValue(computed, TextRange(computed.length))
                                            }
                                        },
                                        enabled = ageStr.text.trim().toIntOrNull() in 12..95,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Wylicz HRmax (208 − 0,7 × wiek)")
                                    }
                                }
                            }

                            3 -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                    Text("Wybierz motyw wyglądu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                }
                                val pairs = WeatherConstants.THEMES.chunked(2)
                                pairs.forEach { row ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { t ->
                                            val sel = selectedTheme == t.value
                                            MeteoSubcard(
                                                modifier = Modifier.weight(1f),
                                                bgColorOverride = if (sel) palette.accentSoft else palette.surfaceMuted,
                                                borderColorOverride = if (sel) palette.accent else palette.borderSubtle,
                                                onClick = {
                                                    selectedTheme = t.value
                                                    onChangeTheme(t.value)
                                                }
                                            ) {
                                                Text("${t.emoji}  ${t.name}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (sel) palette.accent else palette.textPrimary)
                                            }
                                        }
                                    }
                                }

                                MeteoSubcard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.DirectionsWalk, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                            Text("Dodaj główną parę butów", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                        }
                                        Switch(checked = addShoe, onCheckedChange = { addShoe = it })
                                    }

                                    if (addShoe) {
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = shoeName,
                                            onValueChange = { shoeName = it },
                                            label = { Text("Nazwa / Model") },
                                            placeholder = { Text("Np. Asics Novablast 4") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf("Asfalt", "Trail", "Mieszane", "Startowe").forEach { s ->
                                                FilterChip(
                                                    selected = shoeSurface == s,
                                                    onClick = { shoeSurface = s },
                                                    label = { Text(s) }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            OutlinedTextField(
                                                value = shoeInitialKmStr,
                                                onValueChange = { shoeInitialKmStr = it },
                                                label = { Text("Przebieg (km)") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = shoeMaxKmStr,
                                                onValueChange = { shoeMaxKmStr = it },
                                                label = { Text("Limit (km)") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle)

                    // Footer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (step > 0) step-- },
                            enabled = step > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Wstecz")
                        }

                        if (step < stepTitles.size - 1) {
                            Button(
                                onClick = { step++ },
                                modifier = Modifier.testTag("onboarding_next_button")
                            ) {
                                Text("Dalej")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        } else {
                            Button(
                                onClick = {
                                    val w = (weightStr.text.replace(',', '.').toDoubleOrNull() ?: 75.0).coerceIn(35.0, 200.0)
                                    val h = (heightStr.text.replace(',', '.').toDoubleOrNull() ?: 180.0).coerceIn(120.0, 230.0)
                                    val r = (hrRestStr.text.toIntOrNull() ?: 55).coerceIn(30, 110)
                                    val m = (hrMaxStr.text.toIntOrNull() ?: 185).coerceIn(120, 230)
                                    val profile = initialProfile.copy(
                                        name = name.text.trim(),
                                        gender = gender,
                                        weight = w,
                                        height = h,
                                        hrRest = r,
                                        hrMax = m,
                                        easyPace = easyPace.text.trim().ifBlank { "05:30" }
                                    )
                                    val shoe = if (addShoe && shoeName.text.isNotBlank()) {
                                        RunnerShoe(
                                            id = "shoe_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                                            name = shoeName.text.trim(),
                                            surface = shoeSurface,
                                            initialKm = shoeInitialKmStr.text.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                            maxKm = shoeMaxKmStr.text.toIntOrNull()?.coerceIn(100, 3000) ?: 800,
                                            retired = false
                                        )
                                    } else null
                                    onComplete(profile, city.text.trim().ifBlank { null }, selectedTheme, shoe)
                                },
                                modifier = Modifier.testTag("onboarding_finish_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Zapisz i rozpocznij")
                            }
                        }
                    }
                }
            }
        }
    }
}
