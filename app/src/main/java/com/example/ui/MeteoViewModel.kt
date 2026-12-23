package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.background.MeteoBackgroundEvaluator
import com.example.data.background.MeteoBackgroundScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.BackupManager
import com.example.data.local.MeteoLocalRepository
import com.example.data.local.MeteoSystemNotifier
import com.example.data.local.NotificationSoundPlayer
import com.example.data.local.NotificationSoundPreset
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.data.network.LayoutOrder
import com.example.data.network.RsoService
import com.example.data.network.StormService
import com.example.data.network.WeatherNetworkService
import com.example.widget.MeteoWidgetUpdater
import com.example.widget.WidgetAlertHelper
import com.example.domain.ActivityParser
import com.example.domain.ActivityTelemetryUpdate
import com.example.domain.BatchParseResult
import com.example.domain.PlanGenerator
import com.example.domain.PlanGeneratorInput
import com.example.domain.RunalyzeMetrics
import com.example.domain.RunalyzeTrendPoint
import com.example.domain.RunnerMath
import com.example.domain.TrainingLoad
import com.example.domain.WeeklyTrainingModel
import com.example.model.AppNotification
import com.example.model.BackupData
import com.example.model.BackupPayload
import com.example.model.CitySuggestion
import com.example.model.ConvectiveStormTelemetry
import com.example.model.DashboardOrderConfig
import com.example.model.IconSetMode
import com.example.model.LayoutMode
import com.example.model.LocalTrainingPlan
import com.example.model.MobileTabId
import com.example.model.NotificationCategory
import com.example.model.NotificationSeverity
import com.example.model.PlanSurface
import com.example.model.PreferencesBackup
import com.example.model.RegionalAlertSeverity
import com.example.model.RegionalWarningsState
import com.example.model.RunnerProfile
import com.example.model.RunnerRace
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.StartSectionId
import com.example.model.StickyBackup
import com.example.model.StickyColor
import com.example.model.SurfaceStyle
import com.example.model.TextScaleId
import com.example.model.ThemeId
import com.example.model.WeatherApiResponse
import com.example.model.WeatherConstants
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SettingsTabId(val titlePl: String) {
    PROFILE("Profil"),
    RECORDS("Rekordy PB"),
    GEAR("Sprzęt"),
    APPEARANCE("Wygląd"),
    DATA("Dane")
}

data class AlertBadgeState(
    val count: Int = 0,
    val ongoingCount: Int = 0,
    val upcomingCount: Int = 0,
    val severe: Boolean = false
)

data class ConfirmDialogState(
    val open: Boolean = false,
    val title: String = "",
    val message: String = "",
    val confirmLabel: String = "Potwierdź",
    val destructive: Boolean = false,
    val onConfirm: () -> Unit = {}
)

data class WeatherTransientState(
    val cityQuery: String = "",
    val cityQuerySyncToken: Long = 0L,
    val suggestions: List<CitySuggestion> = emptyList(),
    val showSuggestions: Boolean = false,
    val loadingSuggestions: Boolean = false,
    val weather: WeatherApiResponse? = null,
    val loadingWeather: Boolean = false,
    val locating: Boolean = false,
    val weatherError: String? = null,
    val providerNotice: String? = null,
    val rsoState: RegionalWarningsState = RegionalWarningsState(),
    val stormTelemetry: ConvectiveStormTelemetry? = null,
    val nowTick: Long = System.currentTimeMillis()
)

data class UiOverlayState(
    val activeTab: MobileTabId = MobileTabId.WEATHER,
    val searchOpen: Boolean = false,
    val editLayoutMode: Boolean = false,
    val onboardingDismissedThisSession: Boolean = false,
    val forceOnboardingOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    val settingsTab: SettingsTabId = SettingsTabId.APPEARANCE,
    val notificationCenterOpen: Boolean = false,
    val runModalOpen: Boolean = false,
    val editingRun: RunnerRun? = null,
    val importModalOpen: Boolean = false,
    val historyOpen: Boolean = false,
    val baseKmOpen: Boolean = false,
    val shoeModalOpen: Boolean = false,
    val editingShoe: RunnerShoe? = null,
    val raceModalOpen: Boolean = false,
    val editingRace: RunnerRace? = null,
    val selectedRunForTelemetry: RunnerRun? = null,
    val pendingImportBackup: BackupPayload? = null,
    val confirmState: ConfirmDialogState = ConfirmDialogState(),
    val toastMsg: String? = null,
    val stickyStatus: String = "saved",
    val scrollToTopToken: Long = 0L,
    val focusedAlertKey: String? = null,
    val focusedAlertTitle: String? = null,
    val focusedAlertToken: Long = 0L,
    val forecastNoticeTitle: String? = null,
    val forecastNoticeMessage: String? = null
)

data class MeteoUiState(
    val prefs: UserPreferencesState = UserPreferencesState(),
    val runs: List<RunnerRun> = emptyList(),
    val shoes: List<RunnerShoe> = emptyList(),
    val races: List<RunnerRace> = emptyList(),
    val trainingPlans: List<LocalTrainingPlan> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val weatherState: WeatherTransientState = WeatherTransientState(),
    val overlay: UiOverlayState = UiOverlayState(),
    val runalyzeMetrics: RunalyzeMetrics = RunalyzeMetrics(),
    val runalyzeTrend: List<RunalyzeTrendPoint> = emptyList(),
    val weeklyTrainingModel: WeeklyTrainingModel = TrainingLoad.calculateWeeklyTrainingModel(emptyList(), RunnerProfile()),
    val alertBadge: AlertBadgeState = AlertBadgeState()
) {
    val isOnboardingOpen: Boolean
        get() = overlay.forceOnboardingOpen ||
            (prefs.loaded && !prefs.onboardingDone && !overlay.onboardingDismissedThisSession && runs.isEmpty() && prefs.profile.name.isBlank())
}

class MeteoViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val repo = MeteoLocalRepository(db)
    private val prefsRepo = PreferencesRepository(appContext)

    private val weatherState = MutableStateFlow(initialWeatherState())

    /**
     * Stan startowy z pamięci podręcznej na dysku. Dzięki temu po powrocie do aplikacji
     * (także gdy system zamknął jej proces w tle) od razu widać ostatnią pogodę i ostrzeżenia,
     * zamiast pustego ekranu do czasu wczytania danych.
     */
    private fun initialWeatherState(): WeatherTransientState {
        val now = System.currentTimeMillis()
        val cachedWeather = runCatching { WeatherCacheStore.readWeather(appContext) }.getOrNull()
        val cachedRso = runCatching { WeatherCacheStore.readRso(appContext) }.getOrNull()
        return WeatherTransientState(
            weather = cachedWeather?.weather,
            stormTelemetry = cachedWeather?.stormTelemetry,
            providerNotice = cachedWeather?.weather?.providerNotice,
            rsoState = if (cachedRso != null) {
                RegionalWarningsState(
                    alerts = RsoService.resolveRegionalAlerts(cachedRso.alerts, now),
                    notices = cachedRso.notices,
                    rsoLoaded = cachedRso.rsoLoaded,
                    imgwLoaded = cachedRso.imgwLoaded,
                    loading = false,
                    error = null
                )
            } else {
                RegionalWarningsState()
            },
            nowTick = now
        )
    }
    private val overlayState = MutableStateFlow(UiOverlayState())

    private var suggestionJob: Job? = null
    private var stickyDebounceJob: Job? = null
    private var toastClearJob: Job? = null
    private val seenAlertKeys = mutableSetOf<String>()
    private var initialCityLoaded = false
    private var initialTabApplied = false
    @Volatile
    private var lastWeatherSyncMs = 0L
    @Volatile
    private var lastRsoSyncMs = 0L
    @Volatile
    private var initialSetupDone = false

    private data class CoreDataBundle(
        val prefs: UserPreferencesState,
        val runs: List<RunnerRun>,
        val shoes: List<RunnerShoe>,
        val races: List<RunnerRace>,
        val plans: List<LocalTrainingPlan>,
        val notifications: List<AppNotification>
    )

    private val coreDataFlow = combine(
        prefsRepo.preferencesFlow,
        repo.runs,
        repo.shoes,
        repo.races,
        repo.trainingPlans
    ) { prefs, runs, shoes, races, plans ->
        CoreDataBundle(prefs, runs, shoes, races, plans, emptyList())
    }.combine(repo.notifications) { bundle, notifications ->
        bundle.copy(notifications = notifications)
    }

    val uiState: StateFlow<MeteoUiState> = combine(
        coreDataFlow,
        weatherState,
        overlayState
    ) { core, wState, ovState ->
        val liveWeather = wState.weather?.let { RunnerMath.withLiveDayNight(it, wState.nowTick) }
        val resolvedAlerts = RsoService.resolveRegionalAlerts(wState.rsoState.alerts, wState.nowTick)
        val resolvedRso = wState.rsoState.copy(alerts = resolvedAlerts)
        val resolvedWState = wState.copy(weather = liveWeather, rsoState = resolvedRso)

        val (metrics, trend) = TrainingLoad.calculateRunalyzeAnalysis(core.runs, core.prefs.profile)
        val weeklyModel = TrainingLoad.calculateWeeklyTrainingModel(core.runs, core.prefs.profile)
        val badge = computeAlertBadge(liveWeather, resolvedAlerts, wState.rsoState.notices, wState.nowTick)

        MeteoUiState(
            prefs = core.prefs,
            runs = core.runs,
            shoes = core.shoes,
            races = core.races,
            trainingPlans = core.plans.map { PlanGenerator.ensurePlanCalendarDates(it) },
            notifications = core.notifications,
            weatherState = resolvedWState,
            overlay = ovState,
            runalyzeMetrics = metrics,
            runalyzeTrend = trend,
            weeklyTrainingModel = weeklyModel,
            alertBadge = badge
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MeteoUiState()
    )

    init {
        MeteoSystemNotifier.ensureChannels(appContext)
        NotificationSoundPlayer.init(appContext)
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            syncBackgroundSchedule(prefs)
            if (!initialTabApplied) {
                initialTabApplied = true
                overlayState.update {
                    it.copy(
                        activeTab = if (prefs.startSection == StartSectionId.SPORT) MobileTabId.SPORT else MobileTabId.WEATHER
                    )
                }
            }
            if (!initialCityLoaded) {
                initialCityLoaded = true
                val now = System.currentTimeMillis()
                val intervalMin = prefs.bgCheckIntervalMinutes.coerceAtLeast(15)
                val (cachedWeather, cachedRso) = withContext(Dispatchers.IO) {
                    WeatherCacheStore.readWeather(appContext) to WeatherCacheStore.readRso(appContext)
                }

                if (cachedRso != null) {
                    lastRsoSyncMs = cachedRso.fetchedAtMs
                    weatherState.update {
                        it.copy(
                            rsoState = RegionalWarningsState(
                                alerts = RsoService.resolveRegionalAlerts(cachedRso.alerts, now),
                                notices = cachedRso.notices,
                    rsoLoaded = cachedRso.rsoLoaded,
                                imgwLoaded = cachedRso.imgwLoaded,
                                loading = false,
                                error = null
                            )
                        )
                    }
                }

                val weatherMatches = cachedWeather != null &&
                    WeatherCacheStore.matchesTarget(cachedWeather, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords)
                val weatherFresh = weatherMatches &&
                    WeatherCacheStore.isFresh(cachedWeather.fetchedAtMs, intervalMin, now)
                val rsoFresh = cachedRso != null && cachedRso.rsoLoaded && cachedRso.imgwLoaded &&
                    WeatherCacheStore.isFresh(cachedRso.fetchedAtMs, intervalMin, now)

                if (weatherMatches) {
                    val rec = cachedWeather
                    lastWeatherSyncMs = rec.fetchedAtMs
                    val liveW = RunnerMath.withLiveDayNight(rec.weather, now)
                    weatherState.update {
                        it.copy(
                            weather = rec.weather,
                            stormTelemetry = rec.stormTelemetry,
                            loadingWeather = false,
                            weatherError = null,
                            providerNotice = rec.weather.providerNotice,
                            nowTick = now
                        )
                    }
                    syncOngoingSystemNotification(weather = liveW, prefs = prefs)
                    if (!weatherFresh) {
                        refreshActiveWeatherLocation(prefs)
                    }
                } else {
                    when {
                        prefs.lastCity.isNotBlank() -> fetchWeather(prefs.lastCity)
                        prefs.lastCoords.isNotBlank() -> fetchWeather(prefs.lastCoords)
                        else -> refreshLocation(interactive = false)
                    }
                }

                if (!rsoFresh) {
                    refreshRsoWarnings()
                }
                initialSetupDone = true
            }
        }

        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val now = System.currentTimeMillis()
                weatherState.update { it.copy(nowTick = now) }
                val curPrefs = uiState.value.prefs
                val intervalMs = curPrefs.bgCheckIntervalMinutes.coerceAtLeast(15) * 60_000L
                if (lastWeatherSyncMs > 0L && now - lastWeatherSyncMs >= intervalMs && !weatherState.value.loadingWeather) {
                    refreshActiveWeatherLocation(curPrefs)
                }
                if ((lastRsoSyncMs == 0L || now - lastRsoSyncMs >= intervalMs) && !weatherState.value.rsoState.loading) {
                    refreshRsoWarnings()
                }
            }
        }
    }

    fun onAppResumed() {
        val now = System.currentTimeMillis()
        weatherState.update { it.copy(nowTick = now) }
        if (!initialSetupDone) return

        viewModelScope.launch {
            val curPrefs = prefsRepo.preferencesFlow.first()
            val intervalMs = curPrefs.bgCheckIntervalMinutes.coerceAtLeast(15) * 60_000L
            val (diskWeather, diskRso) = withContext(Dispatchers.IO) {
                WeatherCacheStore.readWeather(appContext) to WeatherCacheStore.readRso(appContext)
            }

            if (diskWeather != null &&
                diskWeather.fetchedAtMs > lastWeatherSyncMs &&
                WeatherCacheStore.matchesTarget(diskWeather, curPrefs.weatherProvider, curPrefs.lastCity, curPrefs.lastCoords)
            ) {
                lastWeatherSyncMs = diskWeather.fetchedAtMs
                weatherState.update {
                    it.copy(
                        weather = diskWeather.weather,
                        stormTelemetry = diskWeather.stormTelemetry ?: it.stormTelemetry,
                        weatherError = null,
                        providerNotice = diskWeather.weather.providerNotice
                    )
                }
            }

            if (diskRso != null && diskRso.fetchedAtMs > lastRsoSyncMs) {
                lastRsoSyncMs = diskRso.fetchedAtMs
                weatherState.update {
                    it.copy(
                        rsoState = RegionalWarningsState(
                            alerts = RsoService.resolveRegionalAlerts(diskRso.alerts, now),
                            notices = diskRso.notices,
                    rsoLoaded = diskRso.rsoLoaded,
                            imgwLoaded = diskRso.imgwLoaded,
                            loading = false,
                            error = null
                        )
                    )
                }
            }

            if (!weatherState.value.loadingWeather && !weatherState.value.locating &&
                (lastWeatherSyncMs == 0L || now - lastWeatherSyncMs >= intervalMs)
            ) {
                refreshActiveWeatherLocation(curPrefs)
            }
            if (!weatherState.value.rsoState.loading &&
                (lastRsoSyncMs == 0L || now - lastRsoSyncMs >= intervalMs)
            ) {
                refreshRsoWarnings()
            }
        }
    }

    private fun computeAlertBadge(
        weather: WeatherApiResponse?,
        alerts: List<com.example.model.RegionalAlert>,
        notices: List<com.example.model.RegionalAlert>,
        nowTick: Long
    ): AlertBadgeState {
        val loc = weather?.location ?: return AlertBadgeState()
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")

        val province = if (isPoland) RsoService.resolveLocationVoivodeship(loc) else null
        val combined = RsoService.mergeAlertsAndRcbNotices(alerts, notices, nowTick)
        val provinceAlerts = if (province != null) RsoService.resolveAlertsForLocation(combined, loc, nowTick) else emptyList()
        val foreignAlerts = if (!isPoland) {
            weather.alerts.filter {
                val m = RunnerMath.alertMatchesLocation(it, loc.name, loc.region)
                m == true || m == null
            }
        } else emptyList()

        val ongoingCount = provinceAlerts.count { RsoService.isAlertOngoing(it, nowTick) }
        val upcomingCount = if (isPoland) provinceAlerts.size - ongoingCount else 0
        val count = if (isPoland) provinceAlerts.size else foreignAlerts.size
        val severe = if (isPoland) {
            provinceAlerts.any {
                RsoService.isActiveRcbAlarm(it, nowTick) ||
                    it.severity == RegionalAlertSeverity.HIGH ||
                    it.severity == RegionalAlertSeverity.MEDIUM
            }
        } else {
            foreignAlerts.any { Regex("severe|extreme", RegexOption.IGNORE_CASE).containsMatchIn(it.severity.orEmpty()) }
        }
        return AlertBadgeState(count = count, ongoingCount = ongoingCount, upcomingCount = upcomingCount, severe = severe)
    }

    private fun evaluateAlertNotifications(
        weather: WeatherApiResponse,
        rsoAlerts: List<com.example.model.RegionalAlert>,
        rsoNotices: List<com.example.model.RegionalAlert> = emptyList()
    ) {
        val nowTick = System.currentTimeMillis()
        val loc = weather.location
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")
        val province = if (isPoland) RsoService.resolveLocationVoivodeship(loc) else null
        val combined = RsoService.mergeAlertsAndRcbNotices(rsoAlerts, rsoNotices, nowTick)
        val regional = if (province != null) RsoService.resolveAlertsForLocation(combined, loc, nowTick) else emptyList()

        var playedRcbSound = false
        for (a in regional) {
            val key = "rso:${a.id}:${province?.wire ?: "all"}:${RsoService.resolveLocationPowiatTeryt(loc).orEmpty()}"
            if (seenAlertKeys.add(key)) {
                val isRcb = RsoService.isActiveRcbAlarm(a, nowTick)
                val ongoing = RsoService.isAlertOngoing(a, nowTick)
                val title = when {
                    isRcb -> "Alert RCB · ${a.source}"
                    ongoing -> "Aktywne ostrzeżenie · ${a.source}"
                    else -> "Nadchodzące ostrzeżenie (wkrótce) · ${a.source}"
                }
                val sev = when {
                    isRcb || a.severity == RegionalAlertSeverity.HIGH -> NotificationSeverity.DANGER
                    a.severity == RegionalAlertSeverity.MEDIUM -> NotificationSeverity.WARN
                    else -> NotificationSeverity.INFO
                }
                val cleanMsg = if (isRcb) RsoService.stripRedundantRcbPrefix(a.title).ifBlank { a.title } else a.title
                pushNotification(
                    category = NotificationCategory.ALERT,
                    title = title,
                    message = cleanMsg,
                    severity = sev,
                    targetTab = MobileTabId.WARNINGS,
                    replaceDuplicate = true
                )
                showToast(if (isRcb) "ALERT RCB: $cleanMsg" else "$title: $cleanMsg")
                if (isRcb && !playedRcbSound && uiState.value.prefs.notifySoundEnabled) {
                    playedRcbSound = true
                    NotificationSoundPlayer.playRcbAlertSound(appContext)
                }
            }
        }

        if (!isPoland) {
            val foreign = weather.alerts.filter {
                val m = RunnerMath.alertMatchesLocation(it, loc.name, loc.region)
                m == true || m == null
            }
            for (a in foreign) {
                val label = (a.event ?: a.headline ?: "Ostrzeżenie meteo").trim()
                val key = "wa:${loc.name}:$label:${a.effective.orEmpty()}"
                if (seenAlertKeys.add(key)) {
                    val sevRaw = a.severity.orEmpty().lowercase(Locale.ROOT)
                    val sev = if (sevRaw == "severe" || sevRaw == "extreme") NotificationSeverity.DANGER else NotificationSeverity.WARN
                    pushNotification(
                        category = NotificationCategory.ALERT,
                        title = "Alert pogodowy · ${loc.name}",
                        message = label,
                        severity = sev,
                        targetTab = MobileTabId.WARNINGS,
                        replaceDuplicate = true
                    )
                    showToast("Alert pogodowy: $label")
                }
            }
        }

        maybeDispatchSystemAlertPush(weather, rsoAlerts, weatherState.value.stormTelemetry, weatherState.value.rsoState.notices)
    }

    private fun maybeDispatchSystemAlertPush(
        weather: WeatherApiResponse,
        rsoAlerts: List<com.example.model.RegionalAlert>,
        storm: ConvectiveStormTelemetry?,
        rsoNotices: List<com.example.model.RegionalAlert> = emptyList()
    ) {
        val prefs = uiState.value.prefs
        if (!prefs.bgPushEnabled || !hasPostNotificationPermission()) return
        val candidate = MeteoBackgroundEvaluator.evaluateAlertCandidate(weather, rsoAlerts, storm, rsoNotices = rsoNotices) ?: return
        val now = System.currentTimeMillis()
        val cooldownMs = if (candidate.isRcb) 1 * 3_600_000L else 3 * 3_600_000L
        val cooldownExpired = (now - prefs.lastPushTimestampMs) >= cooldownMs
        if (candidate.signature != prefs.lastPushSignature || cooldownExpired) {
            MeteoSystemNotifier.showPushAlertNotification(
                context = appContext,
                signature = candidate.signature,
                title = candidate.title,
                message = candidate.message,
                urgent = candidate.urgent,
                openTabWire = candidate.targetTab.wire,
                soundEnabled = prefs.notifySoundEnabled,
                alertKey = candidate.alertKey,
                alertTitle = candidate.alertTitle,
                noticeTitle = candidate.noticeTitle,
                noticeMessage = candidate.noticeMessage,
                isRcb = candidate.isRcb
            )
            viewModelScope.launch {
                prefsRepo.saveLastPushRecord(candidate.signature, now)
            }
        }
    }

    fun showToast(message: String) {
        overlayState.update { it.copy(toastMsg = message) }
        toastClearJob?.cancel()
        toastClearJob = viewModelScope.launch {
            delay(3200L)
            overlayState.update { it.copy(toastMsg = null) }
        }
    }

    fun pushNotification(
        category: NotificationCategory,
        title: String,
        message: String,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        targetTab: MobileTabId? = null,
        replaceDuplicate: Boolean = false,
        forceSound: Boolean = false
    ) {
        viewModelScope.launch {
            val nowIso = BackupManager.nowIsoString()
            val ntf = AppNotification(
                id = "ntf_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}",
                category = category,
                title = title,
                message = message,
                createdAt = nowIso,
                read = false,
                severity = severity,
                targetTab = targetTab
            )
            repo.pushNotification(ntf, replaceDuplicate = replaceDuplicate)
            val currentPrefs = uiState.value.prefs
            if (currentPrefs.notifySoundEnabled) {
                NotificationSoundPlayer.play(currentPrefs.notifySoundPreset, severity, force = forceSound)
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repo.markAllNotificationsRead() }
    }

    fun clearNotifications() {
        viewModelScope.launch { repo.clearNotifications() }
    }

    fun setCityQuery(query: String) {
        weatherState.update {
            it.copy(
                cityQuery = query,
                showSuggestions = query.trim().length >= 2
            )
        }
        suggestionJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            weatherState.update { it.copy(suggestions = emptyList(), loadingSuggestions = false) }
            return
        }
        suggestionJob = viewModelScope.launch {
            weatherState.update { it.copy(loadingSuggestions = true) }
            delay(240L)
            val list = WeatherNetworkService.searchCitySuggestions(trimmed)
            weatherState.update { it.copy(suggestions = list, loadingSuggestions = false) }
        }
    }

    fun dismissSuggestions() {
        weatherState.update { it.copy(showSuggestions = false) }
    }

    fun fetchWeather(query: String, preferredDisplayName: String? = null, followDevice: Boolean? = null) {
        viewModelScope.launch {
            followDevice?.let { prefsRepo.saveFollowDeviceLocation(it) }
            weatherState.update { it.copy(loadingWeather = true, weatherError = null, showSuggestions = false) }
            try {
                val prefs = prefsRepo.preferencesFlow.first()
                val data = WeatherNetworkService.fetchForecastSmart(
                    rawQuery = query,
                    preferredDisplayName = preferredDisplayName,
                    apiKey = prefs.weatherApiKey,
                    provider = prefs.weatherProvider
                )
                val wLat = data.location.lat
                val wLon = data.location.lon
                val cacheQueryKey = if (wLat != null && wLon != null) {
                    String.format(Locale.US, "%.4f,%.4f", wLat, wLon)
                } else {
                    data.location.name.ifBlank { query }
                }
                if (wLat != null && wLon != null) {
                    prefsRepo.saveLastLocationSnapshot(data.location.name, wLat, wLon)
                } else {
                    prefsRepo.saveLastCity(data.location.name)
                }
                val syncNow = System.currentTimeMillis()
                lastWeatherSyncMs = syncNow
                withContext(Dispatchers.IO) {
                    WeatherCacheStore.saveWeather(
                        context = appContext,
                        weather = data,
                        stormTelemetry = null,
                        fetchedAtMs = syncNow,
                        provider = prefs.weatherProvider,
                        queryKey = cacheQueryKey
                    )
                }
                weatherState.update {
                    it.copy(
                        weather = data,
                        loadingWeather = false,
                        weatherError = null,
                        providerNotice = data.providerNotice,
                        nowTick = syncNow
                    )
                }
                if (!data.providerNotice.isNullOrBlank()) {
                    showToast(data.providerNotice)
                }
                overlayState.update { it.copy(searchOpen = false) }
                syncOngoingSystemNotification(weather = data)
                syncWidgetSnapshot(weather = data)
                evaluateAlertNotifications(data, weatherState.value.rsoState.alerts, weatherState.value.rsoState.notices)

                val lat = data.location.lat
                val lon = data.location.lon
                val storm = StormService.fetchConvectiveStormTelemetry(lat, lon)
                withContext(Dispatchers.IO) {
                    WeatherCacheStore.updateWeatherStormTelemetry(appContext, storm)
                }
                weatherState.update { it.copy(stormTelemetry = storm) }
                maybeDispatchSystemAlertPush(data, weatherState.value.rsoState.alerts, storm, weatherState.value.rsoState.notices)
            } catch (e: Exception) {
                val msg = e.message ?: "Nieznany błąd API"
                weatherState.update { it.copy(loadingWeather = false, weatherError = msg) }
                showToast("Błąd pobierania pogody: $msg")
            }
        }
    }

    fun selectCitySuggestion(item: CitySuggestion) {
        weatherState.update {
            it.copy(
                cityQuery = item.name,
                cityQuerySyncToken = it.cityQuerySyncToken + 1L,
                showSuggestions = false
            )
        }
        fetchWeather("${item.lat},${item.lon}", preferredDisplayName = item.name, followDevice = false)
    }

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    fun refreshLocation(interactive: Boolean = true) {
        if (weatherState.value.locating) return
        weatherState.update { it.copy(locating = true) }

        if (!hasLocationPermission()) {
            fallbackToIpOrDefault(interactive, "Brak zgody na GPS — wykryto lokalizację z sieci.")
            return
        }

        val fused = LocationServices.getFusedLocationProviderClient(appContext)
        val cts = CancellationTokenSource()
        var settled = false

        viewModelScope.launch {
            delay(7000L)
            if (!settled) {
                settled = true
                cts.cancel()
                fallbackToIpOrDefault(interactive, "Przekroczono czas GPS — użyto lokalizacji z sieci.")
            }
        }

        try {
            fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (settled) return@addOnSuccessListener
                    settled = true
                    if (loc != null) {
                        weatherState.update {
                            it.copy(
                                locating = false,
                                cityQuery = "",
                                cityQuerySyncToken = it.cityQuerySyncToken + 1L
                            )
                        }
                        fetchWeather("${loc.latitude},${loc.longitude}", followDevice = true)
                        if (interactive) showToast("Pobrano prognozę dla Twojej lokalizacji GPS.")
                    } else {
                        fallbackToIpOrDefault(interactive, "GPS niedostępny — użyto lokalizacji z sieci.")
                    }
                }
                .addOnFailureListener {
                    if (settled) return@addOnFailureListener
                    settled = true
                    fallbackToIpOrDefault(interactive, "GPS niedostępny — użyto lokalizacji z sieci.")
                }
        } catch (_: Exception) {
            if (!settled) {
                settled = true
                fallbackToIpOrDefault(interactive, null)
            }
        }
    }

    private fun fallbackToIpOrDefault(interactive: Boolean, reason: String?) {
        viewModelScope.launch {
            prefsRepo.saveFollowDeviceLocation(true)
            try {
                val prefs = prefsRepo.preferencesFlow.first()
                val data = WeatherNetworkService.fetchForecastSmart(
                    rawQuery = "auto:ip",
                    apiKey = prefs.weatherApiKey,
                    provider = prefs.weatherProvider
                )
                val wLat = data.location.lat
                val wLon = data.location.lon
                val cacheQueryKey = if (wLat != null && wLon != null) {
                    String.format(Locale.US, "%.4f,%.4f", wLat, wLon)
                } else {
                    data.location.name.ifBlank { "auto:ip" }
                }
                if (wLat != null && wLon != null) {
                    prefsRepo.saveLastLocationSnapshot(data.location.name, wLat, wLon)
                } else {
                    prefsRepo.saveLastCity(data.location.name)
                }
                val syncNow = System.currentTimeMillis()
                lastWeatherSyncMs = syncNow
                withContext(Dispatchers.IO) {
                    WeatherCacheStore.saveWeather(
                        context = appContext,
                        weather = data,
                        stormTelemetry = null,
                        fetchedAtMs = syncNow,
                        provider = prefs.weatherProvider,
                        queryKey = cacheQueryKey
                    )
                }
                weatherState.update {
                    it.copy(
                        weather = data,
                        locating = false,
                        cityQuery = "",
                        cityQuerySyncToken = it.cityQuerySyncToken + 1L,
                        weatherError = null,
                        providerNotice = data.providerNotice,
                        nowTick = syncNow
                    )
                }
                if (!data.providerNotice.isNullOrBlank()) {
                    showToast(data.providerNotice)
                }
                syncOngoingSystemNotification(weather = data)
                evaluateAlertNotifications(data, weatherState.value.rsoState.alerts, weatherState.value.rsoState.notices)
                syncWidgetSnapshot(data)
                val storm = StormService.fetchConvectiveStormTelemetry(data.location.lat, data.location.lon)
                withContext(Dispatchers.IO) {
                    WeatherCacheStore.updateWeatherStormTelemetry(appContext, storm)
                }
                weatherState.update { it.copy(stormTelemetry = storm) }
                maybeDispatchSystemAlertPush(data, weatherState.value.rsoState.alerts, storm, weatherState.value.rsoState.notices)
                if (interactive) {
                    showToast(reason ?: "Wykryto przybliżoną lokalizację: ${data.location.name}.")
                }
            } catch (_: Exception) {
                weatherState.update { it.copy(locating = false) }
                val fallback = uiState.value.prefs.lastCity.ifBlank { "Warszawa" }
                fetchWeather(fallback)
            }
        }
    }

    fun refreshRsoWarnings() {
        viewModelScope.launch {
            weatherState.update { it.copy(rsoState = it.rsoState.copy(loading = true, error = null)) }
            val next = RsoService.fetchRegionalWarnings()
            if (next.error == null) {
                val rsoNow = System.currentTimeMillis()
                lastRsoSyncMs = rsoNow
                withContext(Dispatchers.IO) {
                    WeatherCacheStore.saveRso(appContext, next.alerts, rsoNow, next.rsoLoaded, next.imgwLoaded, next.notices)
                }
            }
            weatherState.update { it.copy(rsoState = next) }
            weatherState.value.weather?.let { w ->
                evaluateAlertNotifications(w, next.alerts, next.notices)
                syncOngoingSystemNotification(weather = w)
                syncWidgetSnapshot(w)
            }
        }
    }

    // ═══════════ NAVIGATION & OVERLAYS ═══════════
    fun selectTab(tab: MobileTabId) {
        overlayState.update {
            it.copy(
                activeTab = tab,
                scrollToTopToken = it.scrollToTopToken + 1L,
                focusedAlertKey = null,
                focusedAlertTitle = null
            )
        }
    }

    fun openRcbAlert(alertKey: String, alertTitle: String) {
        NotificationSoundPlayer.stopRcbAlertSound()
        overlayState.update { cur ->
            cur.copy(
                activeTab = MobileTabId.WARNINGS,
                focusedAlertKey = alertKey,
                focusedAlertTitle = alertTitle,
                focusedAlertToken = cur.focusedAlertToken + 1L
            )
        }
    }

    fun handleExternalNavigation(
        tabWire: String?,
        scrollTop: Boolean,
        alertKey: String?,
        alertTitle: String?,
        noticeTitle: String? = null,
        noticeMessage: String? = null
    ) {
        NotificationSoundPlayer.stopRcbAlertSound()
        if (!noticeTitle.isNullOrBlank()) {
            overlayState.update { cur ->
                cur.copy(
                    activeTab = MobileTabId.entries.firstOrNull { it.wire == tabWire } ?: MobileTabId.WEATHER,
                    forecastNoticeTitle = noticeTitle,
                    forecastNoticeMessage = noticeMessage.orEmpty(),
                    scrollToTopToken = cur.scrollToTopToken + 1L
                )
            }
            return
        }
        val hasAlertTarget = !alertKey.isNullOrBlank() || !alertTitle.isNullOrBlank()
        overlayState.update { cur ->
            val nextTab = when {
                !tabWire.isNullOrBlank() -> MobileTabId.fromWire(tabWire)
                hasAlertTarget -> MobileTabId.WARNINGS
                else -> cur.activeTab
            }
            if (hasAlertTarget) {
                cur.copy(
                    activeTab = nextTab,
                    focusedAlertKey = alertKey,
                    focusedAlertTitle = alertTitle,
                    focusedAlertToken = cur.focusedAlertToken + 1L
                )
            } else if (scrollTop || !tabWire.isNullOrBlank()) {
                cur.copy(
                    activeTab = nextTab,
                    scrollToTopToken = cur.scrollToTopToken + 1L,
                    focusedAlertKey = null,
                    focusedAlertTitle = null
                )
            } else {
                cur
            }
        }
    }

    fun dismissForecastNotice() {
        overlayState.update { it.copy(forecastNoticeTitle = null, forecastNoticeMessage = null) }
    }

    fun openNotificationTarget(item: AppNotification) {
        markNotificationRead(item.id)
        if (item.title.startsWith("Prognoza:")) {
            overlayState.update {
                it.copy(
                    activeTab = MobileTabId.WEATHER,
                    forecastNoticeTitle = item.title,
                    forecastNoticeMessage = item.message
                )
            }
            return
        }
        if (item.category == NotificationCategory.ALERT) {
            overlayState.update { cur ->
                cur.copy(
                    activeTab = item.targetTab ?: MobileTabId.WARNINGS,
                    focusedAlertKey = null,
                    focusedAlertTitle = item.message.ifBlank { item.title },
                    focusedAlertToken = cur.focusedAlertToken + 1L
                )
            }
        } else {
            val target = item.targetTab
            if (target != null) {
                selectTab(target)
            }
        }
    }

    fun toggleSearchOpen(open: Boolean? = null) {
        overlayState.update { it.copy(searchOpen = open ?: !it.searchOpen) }
    }

    fun toggleEditLayoutMode(enabled: Boolean? = null) {
        overlayState.update { it.copy(editLayoutMode = enabled ?: !it.editLayoutMode) }
    }

    fun openSettings(tab: SettingsTabId = SettingsTabId.APPEARANCE) {
        overlayState.update { it.copy(settingsOpen = true, settingsTab = tab) }
    }

    fun closeSettings() {
        overlayState.update { it.copy(settingsOpen = false) }
    }

    fun setSettingsTab(tab: SettingsTabId) {
        overlayState.update { it.copy(settingsTab = tab) }
    }

    fun setNotificationCenterOpen(open: Boolean) {
        overlayState.update { it.copy(notificationCenterOpen = open) }
    }

    fun openAddRun() {
        overlayState.update { it.copy(runModalOpen = true, editingRun = null) }
    }

    fun openEditRun(run: RunnerRun) {
        overlayState.update { it.copy(runModalOpen = true, editingRun = run) }
    }

    fun closeRunModal() {
        overlayState.update { it.copy(runModalOpen = false, editingRun = null) }
    }

    fun openImportActivities() {
        overlayState.update { it.copy(importModalOpen = true) }
    }

    fun closeImportActivities() {
        overlayState.update { it.copy(importModalOpen = false) }
    }

    fun openHistory() {
        overlayState.update { it.copy(historyOpen = true) }
    }

    fun closeHistory() {
        overlayState.update { it.copy(historyOpen = false) }
    }

    fun openBaseKm() {
        overlayState.update { it.copy(baseKmOpen = true) }
    }

    fun closeBaseKm() {
        overlayState.update { it.copy(baseKmOpen = false) }
    }

    fun openAddShoe() {
        overlayState.update { it.copy(shoeModalOpen = true, editingShoe = null) }
    }

    fun openEditShoe(shoe: RunnerShoe) {
        overlayState.update { it.copy(shoeModalOpen = true, editingShoe = shoe) }
    }

    fun closeShoeModal() {
        overlayState.update { it.copy(shoeModalOpen = false, editingShoe = null) }
    }

    fun openAddRace() {
        overlayState.update { it.copy(raceModalOpen = true, editingRace = null) }
    }

    fun openEditRace(race: RunnerRace) {
        overlayState.update { it.copy(raceModalOpen = true, editingRace = race) }
    }

    fun closeRaceModal() {
        overlayState.update { it.copy(raceModalOpen = false, editingRace = null) }
    }

    fun selectRunForTelemetry(run: RunnerRun?) {
        overlayState.update { it.copy(selectedRunForTelemetry = run) }
    }

    fun dismissConfirm() {
        overlayState.update { it.copy(confirmState = ConfirmDialogState()) }
    }

    // ═══════════ PROFILE / RECORDS / STICKY / PREFERENCES ═══════════
    fun saveProfile(profile: RunnerProfile) {
        viewModelScope.launch {
            prefsRepo.saveProfile(profile)
            showToast("Profil biegacza zapisany.")
            pushNotification(
                category = NotificationCategory.SYSTEM,
                title = "Profil biegacza zapisany",
                message = "${if (profile.name.isNotBlank()) "${profile.name} · " else ""}Tempo Easy ${profile.easyPace}/km, HRmax ${profile.hrMax} bpm.",
                severity = NotificationSeverity.INFO,
                targetTab = MobileTabId.SPORT
            )
        }
    }

    fun saveRecords(records: RunnerRecords) {
        viewModelScope.launch {
            prefsRepo.saveRecords(records)
            showToast("Rekordy życiowe zapisane.")
            pushNotification(
                category = NotificationCategory.WORKOUT,
                title = "Zaktualizowano rekordy życiowe (PB)",
                message = "Nowe czasy życiowe zostały zapisane i uwzględnione w prognozie wyników.",
                severity = NotificationSeverity.SUCCESS,
                targetTab = MobileTabId.SPORT
            )
        }
    }

    fun saveBaseKm(year: Int, value: Double) {
        viewModelScope.launch {
            val next = uiState.value.prefs.baseYearlyKm.toMutableMap()
            if (value <= 0.0) next.remove(year)
            else next[year] = (value * 10.0).roundToInt() / 10.0
            prefsRepo.saveBaseYearlyKm(next)
            showToast("Zapisano bazowy kilometraż dla roku $year.")
        }
    }

    fun updateStickyText(text: String) {
        overlayState.update { it.copy(stickyStatus = "saving") }
        stickyDebounceJob?.cancel()
        stickyDebounceJob = viewModelScope.launch {
            prefsRepo.saveStickyText(text)
            delay(350L)
            overlayState.update { it.copy(stickyStatus = "saved") }
        }
    }

    fun changeStickyColor(color: StickyColor) {
        viewModelScope.launch { prefsRepo.saveStickyColor(color) }
    }

    fun appendStickyTag(tag: String) {
        val cur = uiState.value.prefs.stickyText.trim()
        val next = if (cur.isNotEmpty()) "$cur\n• $tag" else "• $tag"
        updateStickyText(next)
    }

    fun requestClearSticky() {
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Wyczyść notatkę",
                    message = "Czy na pewno chcesz wyczyścić całą treść notatnika biegacza?",
                    confirmLabel = "Usuń zawartość",
                    destructive = true,
                    onConfirm = {
                        updateStickyText("")
                        dismissConfirm()
                    }
                )
            )
        }
    }

    fun changeTheme(theme: ThemeId) {
        viewModelScope.launch { prefsRepo.saveTheme(theme) }
    }

    fun changeSurfaceStyle(style: SurfaceStyle) {
        viewModelScope.launch { prefsRepo.saveSurfaceStyle(style) }
    }

    fun changeIconMode(mode: IconSetMode) {
        viewModelScope.launch {
            prefsRepo.saveIconMode(mode)
            MeteoWidgetUpdater.updateAllWidgets(appContext)
        }
    }

    fun changeTextScale(scale: TextScaleId) {
        viewModelScope.launch { prefsRepo.saveTextScale(scale) }
    }

    fun changeStartSection(section: StartSectionId) {
        viewModelScope.launch {
            prefsRepo.saveStartSection(section)
            showToast("Sekcja startowa ustawiona na: ${if (section == StartSectionId.SPORT) "Biegacz" else "Pogoda"}.")
        }
    }

    fun changeLayoutMode(mode: LayoutMode) {
        viewModelScope.launch { prefsRepo.saveLayoutMode(mode) }
    }

    fun changeWidgetOpacity(opacityPercent: Int) {
        viewModelScope.launch {
            prefsRepo.saveWidgetOpacity(opacityPercent)
            MeteoWidgetUpdater.updateAllWidgets(appContext)
            showToast("Krycie widżetu na pulpicie: ${opacityPercent}%")
        }
    }

    fun syncWidgetSnapshot(weather: WeatherApiResponse) {
        viewModelScope.launch {
            val cur = weather.current
            val today = weather.forecastDays.firstOrNull()
            val allHours = weather.forecastDays.flatMap { it.hour }
            val bestWin = if (allHours.size >= 2) {
                RunnerMath.findBestRunningWindow(
                    hours = allHours,
                    days = weather.forecastDays,
                    aqi = cur.airQuality?.usEpaIndex ?: 1,
                    fallbackChance = today?.day?.dailyChanceOfRain ?: 0,
                    fallbackTotalMm = today?.day?.totalprecipMm ?: 0.0
                ).text
            } else "17:00 – 19:00 (optymalne warunki)"

            val runs = uiState.value.runs
            val nowCal = java.util.Calendar.getInstance()
            val weekYear = nowCal.get(java.util.Calendar.WEEK_OF_YEAR)
            val thisYear = nowCal.get(java.util.Calendar.YEAR)
            val thisWeekRuns = runs.filter { r ->
                val d = RunnerMath.parseRunDate(r.date) ?: return@filter false
                val c = java.util.Calendar.getInstance().apply { time = d }
                c.get(java.util.Calendar.WEEK_OF_YEAR) == weekYear && c.get(java.util.Calendar.YEAR) == thisYear
            }
            val weekKm = thisWeekRuns.sumOf { it.km }
            val weekRuns = thisWeekRuns.size

            val rsoAlerts = weatherState.value.rsoState.alerts
            val rsoNotices = weatherState.value.rsoState.notices
            val alertStatus = WidgetAlertHelper.resolve(
                weather = weather,
                rsoAlerts = rsoAlerts,
                nowMs = System.currentTimeMillis(),
                sourcesComplete = weatherState.value.rsoState.let { it.rsoLoaded && it.imgwLoaded },
                rsoNotices = rsoNotices
            )

            prefsRepo.saveWeatherWidgetSnapshot(
                tempC = cur.tempC,
                feelsLikeC = cur.feelslikeC,
                condCode = cur.condition.code,
                condText = cur.condition.text,
                isDay = cur.isDay == 1,
                windKph = cur.windKph,
                precipMm = cur.precipMm,
                precipChance = today?.day?.dailyChanceOfRain ?: 0,
                humidity = cur.humidity,
                pressureMb = cur.pressureMb,
                rsoLevel = alertStatus.level,
                rsoUpcoming = alertStatus.isUpcoming,
                rsoTitle = alertStatus.title,
                bestRunWindow = bestWin,
                weeklyKm = weekKm,
                weeklyRunsCount = weekRuns
            )
            MeteoWidgetUpdater.updateAllWidgets(appContext)
        }
    }

    fun toggleBgAnim() {
        viewModelScope.launch { prefsRepo.saveBgAnim(!uiState.value.prefs.bgAnim) }
    }

    fun toggleNotifySound() {
        viewModelScope.launch {
            val next = !uiState.value.prefs.notifySoundEnabled
            prefsRepo.saveNotifySoundEnabled(next)
            if (next) {
                NotificationSoundPlayer.play(uiState.value.prefs.notifySoundPreset, NotificationSeverity.INFO, force = true)
            }
        }
    }

    fun changeNotifySoundPreset(preset: NotificationSoundPreset) {
        viewModelScope.launch {
            if (!uiState.value.prefs.notifySoundEnabled) {
                prefsRepo.saveNotifySoundEnabled(true)
            }
            prefsRepo.saveNotifySoundPreset(preset)
            NotificationSoundPlayer.play(preset, NotificationSeverity.INFO, force = true)
        }
    }

    fun hasPostNotificationPermission(): Boolean = MeteoSystemNotifier.hasNotificationPermission(appContext)

    private fun formatIntervalPl(minutes: Int): String = when (minutes) {
        15 -> "15 min"
        30 -> "30 min"
        60 -> "1 godz."
        180 -> "3 godz."
        else -> "$minutes min"
    }

    private fun syncOngoingSystemNotification(
        weather: WeatherApiResponse? = weatherState.value.weather,
        prefs: UserPreferencesState = uiState.value.prefs
    ) {
        if ((prefs.ongoingStatusEnabled || prefs.statusBarTempEnabled) && weather != null) {
            val warningLabel = MeteoSystemNotifier.extractActiveWarningShortLabel(
                weather = weather,
                rsoAlerts = weatherState.value.rsoState.alerts,
                nowTick = weatherState.value.nowTick,
                rsoNotices = weatherState.value.rsoState.notices
            )
            MeteoSystemNotifier.showOngoingWeatherNotification(
                context = appContext,
                weather = weather,
                showOngoingDetails = prefs.ongoingStatusEnabled,
                showTempInStatusBar = prefs.statusBarTempEnabled,
                activeWarningShortLabel = warningLabel
            )
        } else {
            MeteoSystemNotifier.cancelOngoingWeatherNotification(appContext)
        }
    }

    private fun syncBackgroundSchedule(prefs: UserPreferencesState) {
        MeteoBackgroundScheduler.syncForPreferences(appContext, prefs)
    }

    fun setBgPushEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.saveBgPushEnabled(enabled)
            val nextPrefs = uiState.value.prefs.copy(bgPushEnabled = enabled)
            syncBackgroundSchedule(nextPrefs)
            if (enabled) {
                MeteoBackgroundScheduler.triggerImmediateCheck(appContext)
                showToast("Powiadomienia push w tle włączone (co ${formatIntervalPl(nextPrefs.bgCheckIntervalMinutes)}).")
            } else {
                showToast("Powiadomienia push w tle wyłączone.")
            }
        }
    }

    fun changeBgCheckIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            val safe = minutes.coerceAtLeast(15)
            prefsRepo.saveBgCheckIntervalMinutes(safe)
            val nextPrefs = uiState.value.prefs.copy(bgCheckIntervalMinutes = safe)
            syncBackgroundSchedule(nextPrefs)
            showToast("Interwał odświeżania pogody i widżetu: ${formatIntervalPl(safe)}.")
        }
    }

    fun toggleOngoingStatus(enabled: Boolean) {
        viewModelScope.launch {
            val cur = uiState.value.prefs
            prefsRepo.saveOngoingStatusConfig(ongoingEnabled = enabled, statusBarTempEnabled = cur.statusBarTempEnabled)
            val nextPrefs = cur.copy(ongoingStatusEnabled = enabled)
            syncOngoingSystemNotification(weather = weatherState.value.weather, prefs = nextPrefs)
            syncBackgroundSchedule(nextPrefs)
            showToast(if (enabled) "Stałe powiadomienie z pogodą włączone." else "Stałe powiadomienie z pogodą wyłączone.")
        }
    }

    fun toggleStatusBarTemp(enabled: Boolean) {
        viewModelScope.launch {
            val cur = uiState.value.prefs
            prefsRepo.saveOngoingStatusConfig(ongoingEnabled = cur.ongoingStatusEnabled, statusBarTempEnabled = enabled)
            val nextPrefs = cur.copy(statusBarTempEnabled = enabled)
            syncOngoingSystemNotification(weather = weatherState.value.weather, prefs = nextPrefs)
            syncBackgroundSchedule(nextPrefs)
            showToast(if (enabled) "Temperatura obok zegara na pasku stanu włączona." else "Temperatura na pasku stanu wyłączona.")
        }
    }

    fun runBackgroundCheckNow() {
        MeteoBackgroundScheduler.triggerImmediateCheck(appContext)
        showToast("Uruchomiono odświeżenie lokalizacji i alertów w tle.")
    }

    private fun refreshActiveWeatherLocation(prefs: UserPreferencesState) {
        val w = weatherState.value.weather
        val lat = w?.location?.lat
        val lon = w?.location?.lon
        val query = when {
            lat != null && lon != null -> String.format(Locale.US, "%.4f,%.4f", lat, lon)
            prefs.lastCoords.isNotBlank() -> prefs.lastCoords
            else -> prefs.lastCity.ifBlank { "auto:ip" }
        }
        val preferredName = w?.location?.name?.takeIf { it.isNotBlank() } ?: prefs.lastCity.takeIf { it.isNotBlank() }
        fetchWeather(query, preferredDisplayName = preferredName)
    }

    fun saveWeatherApiKey(key: String) {
        viewModelScope.launch {
            val trimmed = WeatherNetworkService.normalizeApiKey(key)
            prefsRepo.saveWeatherApiKey(trimmed)
            if (trimmed.isNotBlank()) {
                prefsRepo.saveWeatherProvider("weather_api")
            }
            val nextPrefs = prefsRepo.preferencesFlow.first()
            showToast(if (trimmed.isNotBlank()) "Zapisano klucz WeatherAPI — sprawdzanie połączenia..." else "Wyczyszczono klucz WeatherAPI.")
            refreshActiveWeatherLocation(nextPrefs)
        }
    }

    fun saveWeatherProvider(provider: String) {
        viewModelScope.launch {
            prefsRepo.saveWeatherProvider(provider)
            val label = WeatherConstants.WEATHER_PROVIDERS.firstOrNull { it.id == provider }?.name ?: provider
            showToast("Dostawca pogody: $label")
            refreshActiveWeatherLocation(prefsRepo.preferencesFlow.first())
        }
    }

    fun sendTestPushNotification() {
        val w = weatherState.value.weather
        val title = if (w != null) {
            "Alert MeteoRun · ${w.location.name} (${w.current.tempC.roundToInt()}°C)"
        } else {
            "Test powiadomienia MeteoRun"
        }
        val body = if (w != null) {
            "${MeteoSystemNotifier.formatOngoingBody(w)}. Powiadomienia push działają poprawnie."
        } else {
            "Powiadomienia push w tle i alerty pogodowe działają poprawnie."
        }
        MeteoSystemNotifier.showPushAlertNotification(
            context = appContext,
            signature = "test_${System.currentTimeMillis()}",
            title = title,
            message = body,
            urgent = false,
            openTabWire = MobileTabId.WEATHER.wire,
            soundEnabled = uiState.value.prefs.notifySoundEnabled
        )
        pushNotification(
            category = NotificationCategory.SYSTEM,
            title = title,
            message = body,
            severity = NotificationSeverity.INFO,
            targetTab = MobileTabId.WEATHER,
            forceSound = true
        )
        syncOngoingSystemNotification()
        showToast("Wysłano testowe powiadomienie push.")
    }

    fun updateOrderConfig(updater: (DashboardOrderConfig) -> DashboardOrderConfig) {
        viewModelScope.launch {
            val next = LayoutOrder.normalizeOrderConfig(updater(uiState.value.prefs.orderConfig))
            prefsRepo.saveOrderConfig(next)
        }
    }

    fun resetOrderConfig() {
        viewModelScope.launch {
            prefsRepo.saveOrderConfig(LayoutOrder.DEFAULT_ORDER_CONFIG)
            showToast("Przywrócono domyślną kolejność sekcji i widgetów.")
        }
    }

    // ═══════════ ONBOARDING ═══════════
    fun openOnboardingManually() {
        overlayState.update { it.copy(forceOnboardingOpen = true, settingsOpen = false) }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            prefsRepo.saveOnboardingDone(true)
            overlayState.update { it.copy(forceOnboardingOpen = false, onboardingDismissedThisSession = true) }
        }
    }

    fun completeOnboarding(
        profile: RunnerProfile,
        city: String?,
        theme: ThemeId,
        newShoe: RunnerShoe?
    ) {
        viewModelScope.launch {
            prefsRepo.saveProfile(profile)
            prefsRepo.saveTheme(theme)
            prefsRepo.saveOnboardingDone(true)
            if (newShoe != null) {
                repo.upsertShoe(newShoe)
            }
            overlayState.update { it.copy(forceOnboardingOpen = false, onboardingDismissedThisSession = true) }
            if (!city.isNullOrBlank()) {
                weatherState.update {
                    it.copy(
                        cityQuery = city,
                        cityQuerySyncToken = it.cityQuerySyncToken + 1L
                    )
                }
                fetchWeather(city)
            }
            showToast("Konfiguracja zapisana! Powodzenia na trasie.")
        }
    }

    // ═══════════ RUNS / SHOES / RACES CRUD ═══════════
    fun saveRun(run: RunnerRun, isEdit: Boolean) {
        viewModelScope.launch {
            repo.upsertRun(run)
            closeRunModal()
            val summary = "${String.format(Locale.US, "%.1f", run.km)} km (${run.timeStr})"
            showToast(if (isEdit) "Zaktualizowano bieg." else "Dodano bieg do dziennika.")
            pushNotification(
                category = NotificationCategory.WORKOUT,
                title = if (isEdit) "Zaktualizowano trening" else "Dodano nowy bieg",
                message = "${if (!run.title.isNullOrBlank()) "${run.title} · " else ""}$summary · ${run.date}",
                severity = NotificationSeverity.SUCCESS,
                targetTab = MobileTabId.SPORT
            )
        }
    }

    fun requestDeleteRun(id: String) {
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Usuń trening",
                    message = "Czy na pewno chcesz usunąć ten trening z dziennika?",
                    confirmLabel = "Usuń",
                    destructive = true,
                    onConfirm = {
                        viewModelScope.launch {
                            repo.deleteRun(id)
                            if (overlayState.value.selectedRunForTelemetry?.id == id) {
                                selectRunForTelemetry(null)
                            }
                        }
                        dismissConfirm()
                        showToast("Trening usunięty.")
                    }
                )
            )
        }
    }

    suspend fun parseActivityUris(uris: List<Uri>): BatchParseResult {
        return ActivityParser.parseActivityUris(appContext.contentResolver, uris, uiState.value.runs)
    }

    fun importActivities(
        newRuns: List<RunnerRun>,
        updates: List<ActivityTelemetryUpdate>
    ) {
        if (newRuns.isEmpty() && updates.isEmpty()) return
        viewModelScope.launch {
            val currentMap = uiState.value.runs.associateBy { it.id }
            val mergedUpdates = updates.mapNotNull { u ->
                val base = currentMap[u.existingRunId] ?: return@mapNotNull null
                base.copy(
                    title = u.title ?: base.title,
                    avgHr = u.avgHr ?: base.avgHr,
                    maxHr = u.maxHr ?: base.maxHr,
                    elevGainM = u.elevGainM ?: base.elevGainM,
                    avgCadence = u.avgCadence ?: base.avgCadence,
                    calories = u.calories ?: base.calories,
                    source = u.source ?: base.source,
                    importHash = u.importHash ?: base.importHash,
                    splits = u.splits ?: base.splits,
                    trackPoints = u.trackPoints ?: base.trackPoints,
                    hrSamples = u.hrSamples ?: base.hrSamples
                )
            }
            repo.upsertRuns(newRuns + mergedUpdates)
            closeImportActivities()

            val n = newRuns.size
            val u = mergedUpdates.size
            val msg = when {
                n > 0 && u > 0 -> "Zaimportowano $n i uzupełniono dane $u biegów."
                u > 0 -> if (u == 1) "Uzupełniono międzyczasy, HR i mapę istniejącego biegu." else "Uzupełniono dane $u biegów."
                n == 1 -> "Zaimportowano 1 aktywność do dziennika."
                else -> "Zaimportowano $n aktywności do dziennika."
            }
            showToast(msg)
            pushNotification(
                category = NotificationCategory.WORKOUT,
                title = "Import treningów zakończony",
                message = msg,
                severity = NotificationSeverity.SUCCESS,
                targetTab = MobileTabId.SPORT
            )
        }
    }

    fun saveShoe(shoe: RunnerShoe, isEdit: Boolean) {
        viewModelScope.launch {
            repo.upsertShoe(shoe)
            closeShoeModal()
            showToast(if (isEdit) "Zaktualizowano obuwie." else "Dodano nową parę butów.")
            if (!isEdit) {
                pushNotification(
                    category = NotificationCategory.GEAR,
                    title = "Dodano nową parę butów",
                    message = "${shoe.name} (${shoe.surface}, limit ${shoe.maxKm} km).",
                    severity = NotificationSeverity.INFO,
                    targetTab = MobileTabId.SPORT
                )
            }
        }
    }

    fun toggleShoeRetire(id: String) {
        viewModelScope.launch {
            val shoe = uiState.value.shoes.firstOrNull { it.id == id } ?: return@launch
            repo.upsertShoe(shoe.copy(retired = !shoe.retired))
        }
    }

    fun requestDeleteShoe(id: String) {
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Usuń parę butów",
                    message = "Czy na pewno chcesz bezpowrotnie usunąć te buty z bazy?",
                    confirmLabel = "Usuń",
                    destructive = true,
                    onConfirm = {
                        viewModelScope.launch { repo.deleteShoe(id) }
                        dismissConfirm()
                        showToast("Buty usunięte.")
                    }
                )
            )
        }
    }

    fun saveRace(race: RunnerRace, isEdit: Boolean) {
        viewModelScope.launch {
            repo.upsertRace(race)
            closeRaceModal()
            showToast(if (isEdit) "Zaktualizowano start." else "Dodano zawody do kalendarza.")
        }
    }

    fun toggleRacePaid(id: String) {
        viewModelScope.launch {
            val race = uiState.value.races.firstOrNull { it.id == id } ?: return@launch
            repo.upsertRace(race.copy(paid = !race.paid))
        }
    }

    fun requestDeleteRace(id: String) {
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Usuń start",
                    message = "Czy na pewno chcesz usunąć ten start z kalendarza?",
                    confirmLabel = "Usuń",
                    destructive = true,
                    onConfirm = {
                        viewModelScope.launch { repo.deleteRace(id) }
                        dismissConfirm()
                        showToast("Start usunięty.")
                    }
                )
            )
        }
    }

    // ═══════════ TRAINING PLANS ═══════════
    fun createTrainingPlan(input: PlanGeneratorInput): String {
        val state = uiState.value
        val plan = PlanGenerator.generateLocalTrainingPlan(
            input = input,
            profile = state.prefs.profile,
            runs = state.runs,
            records = state.prefs.records,
            runalyze = state.runalyzeMetrics
        )
        viewModelScope.launch {
            repo.upsertTrainingPlan(plan)
            showToast("Utworzono nowy plan treningowy.")
            val surfLabel = PlanSurface.fromWire(plan.surface).labelPl
            pushNotification(
                category = NotificationCategory.WORKOUT,
                title = "Plan treningowy ($surfLabel)",
                message = "${plan.distanceLabel} · ${plan.weeksCount} tyg. · Cel: ${plan.targetTimeStr}",
                severity = NotificationSeverity.SUCCESS,
                targetTab = MobileTabId.SPORT
            )
        }
        return plan.id
    }

    fun togglePlanWorkout(planId: String, weekNumber: Int, workoutId: String) {
        viewModelScope.launch {
            val plan = uiState.value.trainingPlans.firstOrNull { it.id == planId } ?: return@launch
            val updated = plan.copy(
                weeks = plan.weeks.map { week ->
                    if (week.weekNumber != weekNumber) week
                    else week.copy(
                        workouts = week.workouts.map { wo ->
                            if (wo.id == workoutId) wo.copy(completed = !wo.completed) else wo
                        }
                    )
                }
            )
            repo.upsertTrainingPlan(updated)
        }
    }

    fun movePlanWorkout(planId: String, sourceWeekNumber: Int, workoutId: String, targetDate: String) {
        viewModelScope.launch {
            val plan = uiState.value.trainingPlans.firstOrNull { it.id == planId } ?: return@launch
            val updated = PlanGenerator.moveWorkoutInPlan(plan, sourceWeekNumber, workoutId, targetDate)
            repo.upsertTrainingPlan(updated)
            showToast("Przeniesiono trening na nowy dzień.")
        }
    }

    fun shiftPlanStartDate(planId: String, newStartDate: String) {
        viewModelScope.launch {
            val plan = uiState.value.trainingPlans.firstOrNull { it.id == planId } ?: return@launch
            val updated = PlanGenerator.shiftPlanStartDate(plan, newStartDate)
            repo.upsertTrainingPlan(updated)
            showToast("Zmieniono datę rozpoczęcia planu.")
        }
    }

    fun requestDeleteTrainingPlan(planId: String) {
        val target = uiState.value.trainingPlans.firstOrNull { it.id == planId }
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Usuń plan treningowy",
                    message = if (target != null) {
                        "Czy usunąć plan „${target.distanceLabel} · ${target.weeksCount} tyg.”?"
                    } else "Czy usunąć ten plan treningowy?",
                    confirmLabel = "Usuń",
                    destructive = true,
                    onConfirm = {
                        viewModelScope.launch { repo.deleteTrainingPlan(planId) }
                        dismissConfirm()
                        showToast("Usunięto plan treningowy.")
                    }
                )
            )
        }
    }

    // ═══════════ BACKUP & RESET ═══════════
    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val state = uiState.value
            val p = state.prefs
            val payload = BackupPayload(
                app = "MeteoRun",
                version = 2,
                exportedAt = BackupManager.nowIsoString(),
                data = BackupData(
                    profile = p.profile,
                    records = p.records,
                    shoes = state.shoes,
                    races = state.races,
                    runs = state.runs,
                    trainingPlans = state.trainingPlans,
                    baseKm = p.baseYearlyKm.mapKeys { it.key.toString() },
                    sticky = StickyBackup(p.stickyText, p.stickyColor.wire),
                    preferences = PreferencesBackup(
                        theme = p.themeId.wire,
                        iconSet = p.iconMode.wire,
                        layout = p.layoutMode.wire,
                        surfaceStyle = p.surfaceStyle.wire,
                        startSection = p.startSection.wire,
                        textScale = p.textScale.wire,
                        bgAnim = if (p.bgAnim) "1" else "0",
                        lastCity = p.lastCity,
                        orderConfig = p.orderConfig
                    )
                )
            )
            val res = BackupManager.writeBackupToUri(appContext.contentResolver, uri, payload)
            if (res.isSuccess) showToast("Kopia zapasowa wyeksportowana.")
            else showToast("Błąd eksportu: ${res.exceptionOrNull()?.message ?: "nieznany"}")
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = BackupManager.readBackupFromUri(appContext.contentResolver, uri)
            val parsed = res.getOrNull()
            if (parsed == null) {
                showToast(res.exceptionOrNull()?.message ?: "Nie udało się odczytać pliku kopii.")
                return@launch
            }
            val summary = BackupManager.formatBackupSummary(parsed)
            overlayState.update {
                it.copy(
                    confirmState = ConfirmDialogState(
                        open = true,
                        title = "Importuj kopię zapasową",
                        message = "Import zastąpi wszystkie obecne dane!\n\nZawartość pliku:\n$summary\n\nKontynuować?",
                        confirmLabel = "Importuj dane",
                        destructive = false,
                        onConfirm = {
                            applyImportedBackup(parsed)
                            dismissConfirm()
                        }
                    )
                )
            }
        }
    }

    private fun applyImportedBackup(parsed: BackupPayload) {
        viewModelScope.launch {
            val d = parsed.data
            d.profile?.let { prefsRepo.saveProfile(it) }
            d.records?.let { prefsRepo.saveRecords(it) }
            d.shoes?.let { list ->
                repo.replaceAllShoes(list.mapIndexed { idx, s ->
                    s.copy(id = s.id.ifBlank { "shoe_${System.currentTimeMillis()}_$idx" })
                })
            }
            d.races?.let { list ->
                repo.replaceAllRaces(list.mapIndexed { idx, r ->
                    r.copy(id = r.id.ifBlank { "race_${System.currentTimeMillis()}_$idx" })
                })
            }
            d.runs?.let { list ->
                repo.replaceAllRuns(list.mapIndexed { idx, r ->
                    r.copy(id = r.id.ifBlank { "${System.currentTimeMillis()}_$idx" })
                })
            }
            d.trainingPlans?.let { list ->
                repo.replaceAllTrainingPlans(list)
            }
            d.baseKm?.let { map ->
                val intMap = map.mapNotNull { (k, v) -> k.toIntOrNull()?.let { y -> y to v } }.toMap()
                prefsRepo.saveBaseYearlyKm(intMap)
            }
            d.sticky?.let { st ->
                prefsRepo.saveStickyText(st.text)
                prefsRepo.saveStickyColor(StickyColor.fromWire(st.color))
            }
            d.preferences?.let { pref ->
                pref.theme?.let { prefsRepo.saveTheme(ThemeId.fromWire(it)) }
                pref.iconSet?.let { prefsRepo.saveIconMode(IconSetMode.fromWire(it)) }
                pref.layout?.let { prefsRepo.saveLayoutMode(LayoutMode.fromWire(it)) }
                pref.surfaceStyle?.let { prefsRepo.saveSurfaceStyle(SurfaceStyle.fromWire(it)) }
                pref.startSection?.let { prefsRepo.saveStartSection(StartSectionId.fromWire(it)) }
                pref.textScale?.let { prefsRepo.saveTextScale(TextScaleId.fromWire(it)) }
                pref.bgAnim?.let { prefsRepo.saveBgAnim(it != "0" && it.lowercase() != "false") }
                pref.orderConfig?.let { prefsRepo.saveOrderConfig(LayoutOrder.normalizeOrderConfig(it)) }
                pref.lastCity?.takeIf { it.isNotBlank() }?.let { city ->
                    prefsRepo.saveLastCity(city)
                    fetchWeather(city)
                }
            }
            showToast("Import zakończony pomyślnie!")
        }
    }

    fun requestResetAllData() {
        overlayState.update {
            it.copy(
                confirmState = ConfirmDialogState(
                    open = true,
                    title = "Resetuj wszystkie dane",
                    message = "Usunie to trwale: profil, biegi, buty, zawody, rekordy PB, notatkę oraz ustawienia motywu. Czy kontynuować?",
                    confirmLabel = "Dalej",
                    destructive = true,
                    onConfirm = {
                        overlayState.update { inner ->
                            inner.copy(
                                confirmState = ConfirmDialogState(
                                    open = true,
                                    title = "Potwierdź ostatecznie",
                                    message = "Tej operacji nie można cofnąć. Czy na pewno wyczyścić całą bazę w aplikacji?",
                                    confirmLabel = "Usuń wszystko",
                                    destructive = true,
                                    onConfirm = {
                                        viewModelScope.launch {
                                            repo.clearAllUserData()
                                            prefsRepo.resetAllPreferences()
                                            MeteoSystemNotifier.cancelOngoingWeatherNotification(appContext)
                                            MeteoBackgroundScheduler.syncSchedule(
                                                appContext,
                                                MeteoBackgroundScheduler.hasActiveWidgets(appContext),
                                                60
                                            )
                                            overlayState.update { s ->
                                                s.copy(
                                                    confirmState = ConfirmDialogState(),
                                                    editLayoutMode = false,
                                                    activeTab = MobileTabId.WEATHER,
                                                    onboardingDismissedThisSession = true
                                                )
                                            }
                                            showToast("Wszystkie dane zostały zresetowane.")
                                        }
                                    }
                                )
                            )
                        }
                    }
                )
            )
        }
    }
}
