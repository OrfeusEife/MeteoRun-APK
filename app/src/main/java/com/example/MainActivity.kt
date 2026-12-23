package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.MeteoSystemNotifier
import com.example.data.local.NotificationSoundPlayer
import com.example.data.network.LayoutOrder
import com.example.domain.RunnerMath
import com.example.model.MobileTabId
import com.example.model.SurfaceStyle
import com.example.model.WeatherApiResponse
import com.example.model.WeatherMainWidgetId
import com.example.model.WeatherTelemetryWidgetId
import com.example.model.WarningsWidgetId
import com.example.model.SportWidgetId
import com.example.ui.AlertBadgeState
import com.example.ui.MeteoUiState
import com.example.ui.MeteoViewModel
import com.example.ui.components.ToastBanner
import com.example.ui.components.WeatherBackground
import com.example.ui.screens.ActivityImportModal
import com.example.ui.screens.BaseKmModal
import com.example.ui.screens.ConfirmModal
import com.example.ui.screens.HistoryModal
import com.example.ui.screens.NotificationCenterDialog
import com.example.ui.screens.OnboardingWizardDialog
import com.example.ui.screens.RaceModal
import com.example.ui.screens.RunModal
import com.example.ui.screens.RunnerHub
import com.example.ui.screens.SettingsDrawerDialog
import com.example.ui.screens.ShoeModal
import com.example.ui.screens.WarningsSection
import com.example.ui.screens.WeatherSection
import com.example.ui.theme.LocalMeteoTheme
import com.example.ui.theme.MeteoRunTheme
import com.example.ui.theme.ParticlePreset
import com.example.ui.theme.WeatherKind
import kotlin.math.roundToInt

private data class PendingExternalNav(
    val tabWire: String?,
    val scrollTop: Boolean,
    val alertKey: String?,
    val alertTitle: String?,
    val noticeTitle: String? = null,
    val noticeMessage: String? = null,
    val nonce: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {

    private val pendingExternalNav = mutableStateOf<PendingExternalNav?>(null)

    private fun extractNavFromIntent(intent: Intent?): PendingExternalNav? {
        intent ?: return null
        val tabWire = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_TAB)
        val scrollTop = intent.getBooleanExtra(MeteoSystemNotifier.EXTRA_SCROLL_TOP, false)
        val alertKey = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_ALERT_KEY)
        val alertTitle = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_ALERT_TITLE)
        val noticeTitle = intent.getStringExtra(MeteoSystemNotifier.EXTRA_NOTICE_TITLE)
        val noticeMessage = intent.getStringExtra(MeteoSystemNotifier.EXTRA_NOTICE_MESSAGE)
        if (tabWire.isNullOrBlank() && !scrollTop && alertKey.isNullOrBlank() && alertTitle.isNullOrBlank() && noticeTitle.isNullOrBlank()) {
            return null
        }
        return PendingExternalNav(
            tabWire = tabWire,
            scrollTop = scrollTop,
            alertKey = alertKey,
            alertTitle = alertTitle,
            noticeTitle = noticeTitle,
            noticeMessage = noticeMessage
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val defaultBg = if (systemNight) 0xFF0B1120.toInt() else 0xFFEEF4F9.toInt()
        val bootBg = getSharedPreferences("meteorun_boot_theme", Context.MODE_PRIVATE)
            .getInt("boot_bg_color", defaultBg)
        window.setBackgroundDrawable(ColorDrawable(bootBg))
        super.onCreate(savedInstanceState)
        pendingExternalNav.value = extractNavFromIntent(intent)
        enableEdgeToEdge()
        setContent {
            val vm: MeteoViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val requestedNav by pendingExternalNav
            LaunchedEffect(requestedNav) {
                val nav = requestedNav ?: return@LaunchedEffect
                NotificationSoundPlayer.stopRcbAlertSound()
                vm.handleExternalNavigation(
                    tabWire = nav.tabWire,
                    scrollTop = nav.scrollTop,
                    alertKey = nav.alertKey,
                    alertTitle = nav.alertTitle,
                    noticeTitle = nav.noticeTitle,
                    noticeMessage = nav.noticeMessage
                )
                pendingExternalNav.value = null
            }
            MeteoRunApp(state = state, viewModel = vm)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingExternalNav.value = extractNavFromIntent(intent)
    }
}

private data class AtmosphericSpec(
    val weatherKind: WeatherKind,
    val particlePreset: ParticlePreset,
    val windAngleOffset: Float,
    val isNightByAstro: Boolean
)

private fun resolveAtmosphericSpec(
    weather: WeatherApiResponse?,
    nowTick: Long = System.currentTimeMillis()
): AtmosphericSpec {
    if (weather == null) {
        return AtmosphericSpec(
            weatherKind = WeatherKind.CLEAR,
            particlePreset = ParticlePreset.NONE,
            windAngleOffset = 0f,
            isNightByAstro = false
        )
    }
    val cur = weather.current
    val isNight = RunnerMath.resolveIsNightByAstro(weather, nowTick)
    val code = cur.condition.code

    val snowHeavyCodes = setOf(1117, 1222, 1225, 1258, 1282)
    val snowLightCodes = setOf(1066, 1114, 1210, 1213, 1216, 1219, 1255, 1279)
    val rainHeavyCodes = setOf(1192, 1195, 1201, 1246, 1276)
    val rainModCodes = setOf(1087, 1186, 1189, 1207, 1243, 1252, 1273)
    val drizzleCodes = setOf(1072, 1150, 1153, 1168, 1171, 1180)
    val fogCodes = setOf(1030, 1135, 1147)

    val kind = when {
        code in snowHeavyCodes || code in snowLightCodes -> WeatherKind.SNOW
        code in rainHeavyCodes || code in rainModCodes || code in drizzleCodes ||
            code in setOf(1063, 1069, 1183, 1198, 1204, 1237, 1240, 1249, 1261, 1264) -> WeatherKind.RAIN
        code in fogCodes -> WeatherKind.FOG
        code == 1009 -> WeatherKind.OVERCAST
        code == 1006 -> WeatherKind.CLOUDY
        code == 1003 -> WeatherKind.PARTLY
        isNight -> WeatherKind.CLEAR_NIGHT
        else -> WeatherKind.CLEAR
    }

    val particles = when {
        code in snowHeavyCodes -> ParticlePreset.SNOW_HEAVY
        code in snowLightCodes -> ParticlePreset.SNOW_LIGHT
        code in rainHeavyCodes -> ParticlePreset.RAIN_HEAVY
        code in rainModCodes -> ParticlePreset.RAIN_MOD
        code in drizzleCodes -> ParticlePreset.DRIZZLE
        kind == WeatherKind.RAIN -> ParticlePreset.RAIN_LIGHT
        else -> ParticlePreset.NONE
    }

    val windSign = if ((cur.windDegree ?: 0) in 180..359) -1f else 1f
    val windOffset = ((cur.windKph / 50.0).toFloat().coerceIn(0f, 1f)) * windSign

    return AtmosphericSpec(
        weatherKind = kind,
        particlePreset = particles,
        windAngleOffset = windOffset,
        isNightByAstro = isNight
    )
}

@Composable
fun MeteoRunApp(
    state: MeteoUiState,
    viewModel: MeteoViewModel
) {
    val prefs = state.prefs
    val overlay = state.overlay
    val weather = state.weatherState.weather
    val nowTick = state.weatherState.nowTick
    val isRcbSoundPlaying by NotificationSoundPlayer.isRcbPlaying.collectAsStateWithLifecycle()
    val spec = remember(weather, nowTick) { resolveAtmosphericSpec(weather, nowTick) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLocation(interactive = true)
    }

    val requestGpsLocation: () -> Unit = {
        if (viewModel.hasLocationPermission()) {
            viewModel.refreshLocation(interactive = true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    var pendingNotifAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotifAction
        pendingNotifAction = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.showToast("Brak zgody na powiadomienia systemowe — włącz je w ustawieniach telefonu.")
        }
    }

    val runWithNotificationPermission: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || viewModel.hasPostNotificationPermission()) {
            action()
        } else {
            pendingNotifAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Back button behavior for overlays, edit mode, search, and non-default tabs
    BackHandler(
        enabled = overlay.searchOpen || overlay.editLayoutMode || overlay.activeTab != MobileTabId.WEATHER
    ) {
        when {
            overlay.searchOpen -> viewModel.toggleSearchOpen(false)
            overlay.editLayoutMode -> viewModel.toggleEditLayoutMode(false)
            overlay.activeTab != MobileTabId.WEATHER -> viewModel.selectTab(MobileTabId.WEATHER)
        }
    }

    MeteoRunTheme(
        themeId = prefs.themeId,
        surfaceStyle = prefs.surfaceStyle,
        textScale = prefs.textScale,
        weatherKind = spec.weatherKind,
        isNightByAstro = spec.isNightByAstro
    ) {
        val palette = LocalMeteoTheme.current
        val context = LocalContext.current
        val isHeaderDark = remember(palette.headerBg) { palette.headerBg.luminance() < 0.5f }
        LaunchedEffect(isHeaderDark, palette.isDark, palette.isAmoled) {
            val activity = context as? ComponentActivity ?: return@LaunchedEffect
            val bootColor = when {
                palette.isAmoled -> 0xFF000000.toInt()
                palette.isDark -> 0xFF0B1120.toInt()
                else -> 0xFFEEF4F9.toInt()
            }
            activity.getSharedPreferences("meteorun_boot_theme", Context.MODE_PRIVATE)
                .edit()
                .putInt("boot_bg_color", bootColor)
                .apply()
            activity.window.setBackgroundDrawable(ColorDrawable(bootColor))
            val barStyle = if (isHeaderDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
            activity.enableEdgeToEdge(
                statusBarStyle = barStyle,
                navigationBarStyle = barStyle
            )
        }
        val unreadNotifications = remember(state.notifications) { state.notifications.count { !it.read } }
        val urgentUnread = remember(state.notifications) {
            state.notifications.any {
                !it.read && (it.severity == com.example.model.NotificationSeverity.DANGER ||
                    it.severity == com.example.model.NotificationSeverity.WARN)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            WeatherBackground(
                weatherKind = spec.weatherKind,
                particlePreset = spec.particlePreset,
                windAngleOffset = spec.windAngleOffset,
                enabled = prefs.bgAnim
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        MeteoTopHeader(
                            cityName = weather?.location?.name?.ifBlank { null }
                                ?: prefs.lastCity.ifBlank { "Wybierz miasto" },
                            cityQuery = state.weatherState.cityQuery,
                            cityQuerySyncToken = state.weatherState.cityQuerySyncToken,
                            searchOpen = overlay.searchOpen,
                            locating = state.weatherState.locating,
                            editLayoutMode = overlay.editLayoutMode,
                            unreadNotifications = unreadNotifications,
                            urgentUnread = urgentUnread,
                            onToggleSearch = { viewModel.toggleSearchOpen() },
                            onQueryChange = { viewModel.setCityQuery(it) },
                            onSubmitCity = { q ->
                                if (q.isNotBlank()) viewModel.fetchWeather(q.trim(), followDevice = false)
                            },
                            onGpsClick = requestGpsLocation,
                            onOpenNotifications = { viewModel.setNotificationCenterOpen(true) },
                            onToggleEditLayout = { viewModel.toggleEditLayoutMode() },
                            onOpenSettings = { viewModel.openSettings() }
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            MeteoBottomNavBar(
                                activeTab = overlay.activeTab,
                                alertBadge = state.alertBadge,
                                onSelectTab = { viewModel.selectTab(it) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            MeteoSideNavRail(
                                activeTab = overlay.activeTab,
                                alertBadge = state.alertBadge,
                                onSelectTab = { viewModel.selectTab(it) }
                            )
                        }

                        val mainScrollState = rememberScrollState()
                        LaunchedEffect(overlay.activeTab, overlay.scrollToTopToken) {
                            if (overlay.focusedAlertKey.isNullOrBlank() && overlay.focusedAlertTitle.isNullOrBlank()) {
                                mainScrollState.scrollTo(0)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(mainScrollState)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 720.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (overlay.editLayoutMode) {
                                        EditLayoutBanner(
                                            onReset = { viewModel.resetOrderConfig() },
                                            onDone = { viewModel.toggleEditLayoutMode(false) }
                                        )
                                    }

                                    val activeRcbForBanner = remember(
                                        weather,
                                        state.weatherState.rsoState.alerts,
                                        state.weatherState.rsoState.notices,
                                        state.weatherState.nowTick
                                    ) {
                                        val loc = weather?.location ?: return@remember null
                                        val combined = com.example.data.network.RsoService.mergeAlertsAndRcbNotices(
                                            state.weatherState.rsoState.alerts,
                                            state.weatherState.rsoState.notices,
                                            state.weatherState.nowTick
                                        )
                                        com.example.data.network.RsoService.filterAlertsForLocation(combined, loc)
                                            .filter { com.example.data.network.RsoService.isActiveRcbAlarm(it, state.weatherState.nowTick) }
                                            .sortedWith(
                                                compareByDescending<com.example.model.RegionalAlert> {
                                                    it.category == com.example.model.RegionalAlertCategory.SECURITY
                                                }.thenByDescending {
                                                    com.example.data.network.RsoService.isAlertOngoing(it, state.weatherState.nowTick)
                                                }
                                            )
                                            .firstOrNull()
                                    }
                                    if (activeRcbForBanner != null && overlay.activeTab != MobileTabId.WARNINGS) {
                                        val rcbTitle = com.example.data.network.RsoService
                                            .stripRedundantRcbPrefix(activeRcbForBanner.title)
                                            .ifBlank { activeRcbForBanner.title }
                                        val rcbOngoing = com.example.data.network.RsoService
                                            .isAlertOngoing(activeRcbForBanner, state.weatherState.nowTick)
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("global_rcb_banner")
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    viewModel.openRcbAlert(activeRcbForBanner.id, activeRcbForBanner.title)
                                                },
                                            shape = RoundedCornerShape(14.dp),
                                            color = palette.statusDanger.copy(alpha = 0.18f),
                                            border = BorderStroke(1.5.dp, palette.statusDanger)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(palette.statusDanger),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Warning,
                                                        contentDescription = "Alert RCB",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (rcbOngoing) "ALERT RCB · PILNE" else "ALERT RCB · WKRÓTCE",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Black,
                                                        color = palette.statusDanger
                                                    )
                                                    Text(
                                                        text = rcbTitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.textPrimary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (isRcbSoundPlaying) {
                                                    Surface(
                                                        onClick = { NotificationSoundPlayer.stopRcbAlertSound() },
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = palette.statusDanger,
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("rcb_banner_mute_button")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.VolumeOff,
                                                                contentDescription = "Wycisz syrenę RCB",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = "Wycisz",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color.White
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Text(
                                                        text = "Zobacz",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.statusDanger
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    when (overlay.activeTab) {
                                        MobileTabId.WEATHER -> WeatherSection(
                                            weather = weather,
                                            loading = state.weatherState.loadingWeather,
                                            error = state.weatherState.weatherError,
                                            iconMode = prefs.iconMode,
                                            editLayoutMode = overlay.editLayoutMode,
                                            orderConfig = prefs.orderConfig,
                                            rsoAlerts = state.weatherState.rsoState.alerts,
                                            rsoNotices = state.weatherState.rsoState.notices,
                                            rsoComplete = state.weatherState.rsoState.rsoLoaded && state.weatherState.rsoState.imgwLoaded,
                                            onOpenAlert = { key, title -> viewModel.openRcbAlert(key, title) },
                                            onMoveMainWidget = { idx, dir ->
                                                viewModel.updateOrderConfig { cfg ->
                                                    val parsed = cfg.weatherMainWidgets
                                                        .mapNotNull { WeatherMainWidgetId.fromWire(it) }
                                                        .distinct()
                                                    val full = parsed + LayoutOrder.DEFAULT_WEATHER_MAIN_ORDER.filter { it !in parsed }
                                                    cfg.copy(
                                                        weatherMainWidgets = LayoutOrder.moveItem(full, idx, dir).map { it.wire }
                                                    )
                                                }
                                            },
                                            onMoveTelemetryWidget = { idx, dir ->
                                                viewModel.updateOrderConfig { cfg ->
                                                    val parsed = cfg.weatherTelemetryWidgets
                                                        .mapNotNull { WeatherTelemetryWidgetId.fromWire(it) }
                                                        .distinct()
                                                    val full = parsed + LayoutOrder.DEFAULT_WEATHER_TELEMETRY_ORDER.filter { it !in parsed }
                                                    cfg.copy(
                                                        weatherTelemetryWidgets = LayoutOrder.moveItem(full, idx, dir).map { it.wire }
                                                    )
                                                }
                                            },
                                            onRetryWeather = {
                                                val fallback = prefs.lastCity.ifBlank { "Warszawa" }
                                                viewModel.fetchWeather(fallback)
                                            }
                                        )

                                        MobileTabId.SPORT -> RunnerHub(
                                            state = state,
                                            onMoveSportWidget = { idx, dir ->
                                                viewModel.updateOrderConfig { cfg ->
                                                    val parsed = cfg.sportWidgets
                                                        .mapNotNull { SportWidgetId.fromWire(it) }
                                                        .distinct()
                                                    val full = parsed + LayoutOrder.DEFAULT_SPORT_WIDGET_ORDER.filter { it !in parsed }
                                                    cfg.copy(
                                                        sportWidgets = LayoutOrder.moveItem(full, idx, dir).map { it.wire }
                                                    )
                                                }
                                            },
                                            onOpenAddRun = { viewModel.openAddRun() },
                                            onOpenImport = { viewModel.openImportActivities() },
                                            onOpenHistory = { viewModel.openHistory() },
                                            onOpenBaseKm = { viewModel.openBaseKm() },
                                            onOpenAddShoe = { viewModel.openAddShoe() },
                                            onOpenEditShoe = { viewModel.openEditShoe(it) },
                                            onToggleShoeRetire = { viewModel.toggleShoeRetire(it) },
                                            onDeleteShoe = { viewModel.requestDeleteShoe(it) },
                                            onOpenAddRace = { viewModel.openAddRace() },
                                            onOpenEditRace = { viewModel.openEditRace(it) },
                                            onToggleRacePaid = { viewModel.toggleRacePaid(it) },
                                            onDeleteRace = { viewModel.requestDeleteRace(it) },
                                            onUpdateStickyText = { viewModel.updateStickyText(it) },
                                            onChangeStickyColor = { viewModel.changeStickyColor(it) },
                                            onAppendStickyTag = { viewModel.appendStickyTag(it) },
                                            onClearSticky = { viewModel.requestClearSticky() },
                                            onSaveProfile = { viewModel.saveProfile(it) },
                                            onSelectRunTelemetry = { viewModel.selectRunForTelemetry(it) },
                                            onCreatePlan = { viewModel.createTrainingPlan(it) },
                                            onTogglePlanWorkout = { pId, wNum, wId ->
                                                viewModel.togglePlanWorkout(pId, wNum, wId)
                                            },
                                            onMovePlanWorkout = { pId, wNum, wId, targetDate ->
                                                viewModel.movePlanWorkout(pId, wNum, wId, targetDate)
                                            },
                                            onShiftPlanStart = { pId, newDate ->
                                                viewModel.shiftPlanStartDate(pId, newDate)
                                            },
                                            onDeletePlan = { viewModel.requestDeleteTrainingPlan(it) },
                                            onOpenSettingsTab = { tab -> viewModel.openSettings(tab) }
                                        )

                                        MobileTabId.WARNINGS -> WarningsSection(
                                            state = state,
                                            onMoveWarningsWidget = { idx, dir ->
                                                viewModel.updateOrderConfig { cfg ->
                                                    val parsed = cfg.warningsWidgets
                                                        .mapNotNull { WarningsWidgetId.fromWire(it) }
                                                        .distinct()
                                                    val full = parsed + LayoutOrder.DEFAULT_WARNINGS_WIDGET_ORDER.filter { it !in parsed }
                                                    cfg.copy(
                                                        warningsWidgets = LayoutOrder.moveItem(full, idx, dir).map { it.wire }
                                                    )
                                                }
                                            },
                                            onRefreshRso = { viewModel.refreshRsoWarnings() }
                                        )
                                    }

                                    Spacer(Modifier.height(18.dp))
                                }
                            }

                            // City autocomplete dropdown overlay
                            if (overlay.searchOpen && state.weatherState.showSuggestions) {
                                CitySuggestionsOverlay(
                                    loading = state.weatherState.loadingSuggestions,
                                    suggestions = state.weatherState.suggestions,
                                    onSelect = { viewModel.selectCitySuggestion(it) },
                                    onDismiss = { viewModel.dismissSuggestions() },
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .widthIn(max = 600.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Toast Banner + RCB Mute Pill
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (useNavRail) 24.dp else 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = isRcbSoundPlaying,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            onClick = { NotificationSoundPlayer.stopRcbAlertSound() },
                            shape = CircleShape,
                            color = palette.statusDanger,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("rcb_floating_mute_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeOff,
                                    contentDescription = "Wycisz syrenę RCB",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Wycisz syrenę RCB",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = overlay.toastMsg != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        overlay.toastMsg?.let { msg ->
                            ToastBanner(message = msg)
                        }
                    }
                }
            }

            // Okno z komunikatem po kliknięciu w powiadomienie z prognozy
            overlay.forecastNoticeTitle?.let { noticeTitle ->
                AlertDialog(
                    onDismissRequest = { viewModel.dismissForecastNotice() },
                    title = { Text(noticeTitle) },
                    text = { Text(overlay.forecastNoticeMessage.orEmpty()) },
                    confirmButton = {
                        TextButton(onClick = { viewModel.dismissForecastNotice() }) { Text("Zamknij") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            viewModel.dismissForecastNotice()
                            viewModel.selectTab(MobileTabId.WEATHER)
                        }) { Text("Pokaż prognozę") }
                    }
                )
            }

            // Overlays / Drawers / Modals
            if (overlay.settingsOpen) {
                SettingsDrawerDialog(
                    state = state,
                    activeTab = overlay.settingsTab,
                    onChangeTab = { viewModel.setSettingsTab(it) },
                    onClose = { viewModel.closeSettings() },
                    onSaveProfile = { viewModel.saveProfile(it) },
                    onSaveRecords = { viewModel.saveRecords(it) },
                    onOpenAddShoe = { viewModel.openAddShoe() },
                    onOpenEditShoe = { viewModel.openEditShoe(it) },
                    onToggleShoeRetire = { viewModel.toggleShoeRetire(it) },
                    onRequestDeleteShoe = { viewModel.requestDeleteShoe(it) },
                    onOpenBaseKm = { viewModel.openBaseKm() },
                    onChangeTheme = { viewModel.changeTheme(it) },
                    onChangeSurfaceStyle = { viewModel.changeSurfaceStyle(it) },
                    onChangeIconMode = { viewModel.changeIconMode(it) },
                    onChangeTextScale = { viewModel.changeTextScale(it) },
                    onChangeStartSection = { viewModel.changeStartSection(it) },
                    onToggleBgAnim = { viewModel.toggleBgAnim() },
                    onToggleNotifySound = { viewModel.toggleNotifySound() },
                    onChangeNotifySoundPreset = { viewModel.changeNotifySoundPreset(it) },
                    onToggleBgPush = { enabled ->
                        if (enabled) {
                            runWithNotificationPermission { viewModel.setBgPushEnabled(true) }
                        } else {
                            viewModel.setBgPushEnabled(false)
                        }
                    },
                    onChangeBgInterval = { minutes -> viewModel.changeBgCheckIntervalMinutes(minutes) },
                    onToggleOngoingStatus = { enabled ->
                        if (enabled) {
                            runWithNotificationPermission { viewModel.toggleOngoingStatus(true) }
                        } else {
                            viewModel.toggleOngoingStatus(false)
                        }
                    },
                    onToggleStatusBarTemp = { enabled ->
                        if (enabled) {
                            runWithNotificationPermission { viewModel.toggleStatusBarTemp(true) }
                        } else {
                            viewModel.toggleStatusBarTemp(false)
                        }
                    },
                    onRunBackgroundCheckNow = {
                        runWithNotificationPermission { viewModel.runBackgroundCheckNow() }
                    },
                    onTestPushNotification = {
                        runWithNotificationPermission { viewModel.sendTestPushNotification() }
                    },
                    onOpenEditLayout = { viewModel.toggleEditLayoutMode(true) },
                    onResetOrder = { viewModel.resetOrderConfig() },
                    onOpenOnboarding = { viewModel.openOnboardingManually() },
                    onExportBackupUri = { viewModel.exportBackupToUri(it) },
                    onImportBackupUri = { viewModel.importBackupFromUri(it) },
                    onOpenImportActivities = { viewModel.openImportActivities() },
                    onRequestResetData = { viewModel.requestResetAllData() },
                    onSaveWeatherApiKey = { viewModel.saveWeatherApiKey(it) },
                    onSaveWeatherProvider = { viewModel.saveWeatherProvider(it) },
                    onChangeWidgetOpacity = { viewModel.changeWidgetOpacity(it) }
                )
            }

            if (overlay.notificationCenterOpen) {
                NotificationCenterDialog(
                    notifications = state.notifications,
                    soundEnabled = prefs.notifySoundEnabled,
                    soundPreset = prefs.notifySoundPreset,
                    onToggleSound = { viewModel.toggleNotifySound() },
                    onChangeSoundPreset = { viewModel.changeNotifySoundPreset(it) },
                    onMarkAllRead = { viewModel.markAllNotificationsRead() },
                    onMarkRead = { viewModel.markNotificationRead(it) },
                    onClearAll = { viewModel.clearNotifications() },
                    onNavigateTab = { viewModel.selectTab(it) },
                    onOpenNotification = { viewModel.openNotificationTarget(it) },
                    onClose = { viewModel.setNotificationCenterOpen(false) }
                )
            }

            if (overlay.runModalOpen) {
                RunModal(
                    editingRun = overlay.editingRun,
                    shoes = state.shoes,
                    runs = state.runs,
                    onClose = { viewModel.closeRunModal() },
                    onSave = { run, isEdit -> viewModel.saveRun(run, isEdit) },
                    onNotify = { viewModel.showToast(it) }
                )
            }

            if (overlay.importModalOpen) {
                ActivityImportModal(
                    runs = state.runs,
                    shoes = state.shoes,
                    onClose = { viewModel.closeImportActivities() },
                    onParseUris = { uris -> viewModel.parseActivityUris(uris) },
                    onImport = { newRuns, updates -> viewModel.importActivities(newRuns, updates) },
                    onNotify = { viewModel.showToast(it) }
                )
            }

            if (overlay.historyOpen) {
                HistoryModal(
                    runs = state.runs,
                    shoes = state.shoes,
                    onClose = { viewModel.closeHistory() },
                    onEditRun = { run ->
                        viewModel.closeHistory()
                        viewModel.openEditRun(run)
                    },
                    onInspectTelemetry = { run ->
                        viewModel.selectRunForTelemetry(run)
                    },
                    onRequestDeleteRun = { id -> viewModel.requestDeleteRun(id) }
                )
            }

            if (overlay.baseKmOpen) {
                BaseKmModal(
                    baseYearlyKm = prefs.baseYearlyKm,
                    runs = state.runs,
                    onClose = { viewModel.closeBaseKm() },
                    onSave = { year, value -> viewModel.saveBaseKm(year, value) },
                    onNotify = { viewModel.showToast(it) }
                )
            }

            if (overlay.shoeModalOpen) {
                ShoeModal(
                    editingShoe = overlay.editingShoe,
                    onClose = { viewModel.closeShoeModal() },
                    onSave = { shoe, isEdit -> viewModel.saveShoe(shoe, isEdit) },
                    onNotify = { viewModel.showToast(it) }
                )
            }

            if (overlay.raceModalOpen) {
                RaceModal(
                    editingRace = overlay.editingRace,
                    onClose = { viewModel.closeRaceModal() },
                    onSave = { race, isEdit -> viewModel.saveRace(race, isEdit) },
                    onNotify = { viewModel.showToast(it) }
                )
            }

            if (state.isOnboardingOpen) {
                OnboardingWizardDialog(
                    initialProfile = prefs.profile,
                    initialTheme = prefs.themeId,
                    initialCity = prefs.lastCity.ifBlank { weather?.location?.name.orEmpty() },
                    initialIconMode = prefs.iconMode,
                    initialProvider = prefs.weatherProvider,
                    notificationsEnabled = prefs.bgPushEnabled,
                    locating = state.weatherState.locating,
                    onChangeTheme = { viewModel.changeTheme(it) },
                    onChangeIconMode = { viewModel.changeIconMode(it) },
                    onSelectProvider = { viewModel.saveWeatherProvider(it) },
                    onEnableNotifications = { runWithNotificationPermission { viewModel.setBgPushEnabled(true) } },
                    onUseGps = requestGpsLocation,
                    onComplete = { profile, city, theme, newShoe ->
                        viewModel.completeOnboarding(profile, city, theme, newShoe)
                    },
                    onSkip = { viewModel.skipOnboarding() }
                )
            }

            ConfirmModal(
                state = overlay.confirmState,
                onCancel = { viewModel.dismissConfirm() }
            )
        }
    }
}

@Composable
private fun MeteoTopHeader(
    cityName: String,
    cityQuery: String,
    cityQuerySyncToken: Long,
    searchOpen: Boolean,
    locating: Boolean,
    editLayoutMode: Boolean,
    unreadNotifications: Int,
    urgentUnread: Boolean,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitCity: (String) -> Unit,
    onGpsClick: () -> Unit,
    onOpenNotifications: () -> Unit,
    onToggleEditLayout: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    var queryField by remember {
        mutableStateOf(TextFieldValue(cityQuery, TextRange(cityQuery.length)))
    }
    LaunchedEffect(cityQuerySyncToken) {
        if (queryField.text != cityQuery) {
            queryField = TextFieldValue(cityQuery, TextRange(cityQuery.length))
        }
    }
    val isAccentDivider = palette.surfaceStyle == SurfaceStyle.HUD || palette.surfaceStyle == SurfaceStyle.SEGMENT
    Surface(
        color = palette.headerBg,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand + City Chip
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MeteoRun",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.headerTextPrimary,
                        modifier = Modifier.padding(end = 4.dp)
                    )

                    Surface(
                        modifier = Modifier
                            .clickable(onClick = onToggleSearch)
                            .testTag("header_city_chip"),
                        color = palette.headerSurfaceSolid,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, palette.headerBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Szukaj miasta",
                                tint = palette.headerAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = cityName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.headerTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Action Icons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onGpsClick,
                        enabled = !locating,
                        modifier = Modifier.size(44.dp).testTag("header_gps_button")
                    ) {
                        if (locating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = palette.headerAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Lokalizacja GPS",
                                tint = palette.headerAccent
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.size(44.dp).testTag("header_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotifications > 0) {
                                    Badge(
                                        containerColor = if (urgentUnread) palette.statusDanger else palette.headerAccent,
                                        contentColor = Color.White
                                    ) {
                                        Text(if (unreadNotifications > 9) "9+" else unreadNotifications.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Powiadomienia",
                                tint = if (unreadNotifications > 0) palette.headerAccent else palette.headerTextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleEditLayout,
                        modifier = Modifier.size(44.dp).testTag("header_edit_layout_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = "Edytuj układ widgetów",
                            tint = if (editLayoutMode) palette.headerAccent else palette.headerTextSecondary
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(44.dp).testTag("header_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Ustawienia",
                            tint = palette.headerTextSecondary
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = queryField,
                        onValueChange = { next ->
                            queryField = next
                            if (next.text != cityQuery) {
                                onQueryChange(next.text)
                            }
                        },
                        placeholder = { Text("Wpisz miasto (np. Kraków, Zakopane)…") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitCity(queryField.text) }),
                        trailingIcon = {
                            if (queryField.text.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        queryField = TextFieldValue("")
                                        onQueryChange("")
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Wyczyść")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("city_search_input")
                    )
                    Button(
                        onClick = { onSubmitCity(queryField.text) },
                        enabled = queryField.text.trim().isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("city_search_submit")
                    ) {
                        Text("Szukaj")
                    }
                }
            }
            }
            HorizontalDivider(
                thickness = if (isAccentDivider) 2.dp else 1.dp,
                color = palette.headerBorder
            )
        }
    }
}

@Composable
private fun CitySuggestionsOverlay(
    loading: Boolean,
    suggestions: List<com.example.model.CitySuggestion>,
    onSelect: (com.example.model.CitySuggestion) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.surfaceSolid,
        border = BorderStroke(1.dp, palette.borderStrong),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceMuted)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (loading) "Wyszukiwanie miast…" else "Podpowiedzi miast",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Zamknij podpowiedzi", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                }
            }
            HorizontalDivider(color = palette.borderSubtle)
            if (suggestions.isEmpty() && !loading) {
                Text(
                    text = "Brak pasujących miejscowości — naciśnij „Szukaj”, aby sprawdzić bezpośrednio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.padding(14.dp)
                )
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    suggestions.forEachIndexed { idx, s ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(s) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                val sub = listOfNotNull(s.admin1, s.country).joinToString(", ")
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted
                                    )
                                }
                            }
                            s.population?.takeIf { it > 0 }?.let { pop ->
                                Text(
                                    text = "${(pop / 1000.0).roundToInt()} tys.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(color = palette.borderSubtle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditLayoutBanner(
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.accentSoft,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Edycja kolejności widgetów",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Użyj strzałek nad kartami, aby zmienić układ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
            TextButton(onClick = onReset) { Text("Reset") }
            Button(
                onClick = onDone,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Gotowe")
            }
        }
    }
}

@Composable
private fun MeteoBottomNavBar(
    activeTab: MobileTabId,
    alertBadge: AlertBadgeState,
    onSelectTab: (MobileTabId) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val isAccentDivider = palette.surfaceStyle == SurfaceStyle.HUD || palette.surfaceStyle == SurfaceStyle.SEGMENT
    val navItems: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        val itemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = palette.headerAccent,
            selectedTextColor = palette.headerAccent,
            indicatorColor = palette.headerAccent.copy(alpha = 0.16f),
            unselectedIconColor = palette.headerTextSecondary,
            unselectedTextColor = palette.headerTextSecondary
        )
        NavigationBarItem(
            selected = activeTab == MobileTabId.WEATHER,
            onClick = { onSelectTab(MobileTabId.WEATHER) },
            icon = { Icon(Icons.Default.Cloud, contentDescription = "Pogoda") },
            label = { Text("Pogoda") },
            colors = itemColors,
            modifier = Modifier.testTag("nav_tab_weather")
        )
        NavigationBarItem(
            selected = activeTab == MobileTabId.SPORT,
            onClick = { onSelectTab(MobileTabId.SPORT) },
            icon = { Icon(Icons.Default.DirectionsRun, contentDescription = "Biegacz") },
            label = { Text("Biegacz") },
            colors = itemColors,
            modifier = Modifier.testTag("nav_tab_sport")
        )
        NavigationBarItem(
            selected = activeTab == MobileTabId.WARNINGS,
            onClick = { onSelectTab(MobileTabId.WARNINGS) },
            icon = {
                BadgedBox(
                    badge = {
                        if (alertBadge.count > 0) {
                            Badge(
                                containerColor = if (alertBadge.severe) palette.statusDanger else palette.statusWarn,
                                contentColor = Color.White
                            ) {
                                Text(alertBadge.count.toString())
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.Warning, contentDescription = "Alerty")
                }
            },
            label = { Text("Alerty") },
            colors = itemColors,
            modifier = Modifier.testTag("nav_tab_warnings")
        )
    }
    if (palette.surfaceStyle == SurfaceStyle.GLASS) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Pełne, nieprzezroczyste tło: półprzezroczysty kolor z cieniem dawał jasny prostokąt pod ikonami.
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = palette.surfaceSolid.compositeOver(palette.bgBottom),
                border = BorderStroke(1.dp, palette.borderStrong.copy(alpha = 0.5f)),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    contentColor = palette.headerTextPrimary,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                    content = navItems
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = if (isAccentDivider) 1.5.dp else 1.dp,
                color = palette.headerBorder
            )
            NavigationBar(
                containerColor = palette.headerBg,
                contentColor = palette.headerTextPrimary,
                content = navItems
            )
        }
    }
}

@Composable
private fun MeteoSideNavRail(
    activeTab: MobileTabId,
    alertBadge: AlertBadgeState,
    onSelectTab: (MobileTabId) -> Unit
) {
    val palette = LocalMeteoTheme.current
    val isAccentDivider = palette.surfaceStyle == SurfaceStyle.HUD || palette.surfaceStyle == SurfaceStyle.SEGMENT
    Row(modifier = Modifier.fillMaxHeight()) {
        NavigationRail(
            containerColor = palette.headerBg,
            contentColor = palette.headerTextPrimary
        ) {
        val itemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = palette.headerAccent,
            selectedTextColor = palette.headerAccent,
            indicatorColor = palette.headerAccent.copy(alpha = 0.16f),
            unselectedIconColor = palette.headerTextSecondary,
            unselectedTextColor = palette.headerTextSecondary
        )
        Spacer(Modifier.height(12.dp))
        NavigationRailItem(
            selected = activeTab == MobileTabId.WEATHER,
            onClick = { onSelectTab(MobileTabId.WEATHER) },
            icon = { Icon(Icons.Default.Cloud, contentDescription = "Pogoda") },
            label = { Text("Pogoda") },
            colors = itemColors
        )
        NavigationRailItem(
            selected = activeTab == MobileTabId.SPORT,
            onClick = { onSelectTab(MobileTabId.SPORT) },
            icon = { Icon(Icons.Default.DirectionsRun, contentDescription = "Biegacz") },
            label = { Text("Biegacz") },
            colors = itemColors
        )
        NavigationRailItem(
            selected = activeTab == MobileTabId.WARNINGS,
            onClick = { onSelectTab(MobileTabId.WARNINGS) },
            icon = {
                BadgedBox(
                    badge = {
                        if (alertBadge.count > 0) {
                            Badge(
                                containerColor = if (alertBadge.severe) palette.statusDanger else palette.statusWarn,
                                contentColor = Color.White
                            ) {
                                Text(alertBadge.count.toString())
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.Warning, contentDescription = "Alerty")
                }
            },
            label = { Text("Alerty") },
            colors = itemColors
        )
        }
        VerticalDivider(
            thickness = if (isAccentDivider) 1.5.dp else 1.dp,
            color = palette.headerBorder
        )
    }
}
