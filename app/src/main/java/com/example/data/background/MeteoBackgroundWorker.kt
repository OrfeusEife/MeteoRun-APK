package com.example.data.background

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.BackupManager
import com.example.data.local.MeteoLocalRepository
import com.example.data.local.MeteoSystemNotifier
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.data.network.RsoService
import com.example.data.network.StormService
import com.example.data.network.WeatherNetworkService
import com.example.domain.RunnerMath
import com.example.model.AppNotification
import com.example.model.ConvectiveStormTelemetry
import com.example.model.MobileTabId
import com.example.model.NotificationCategory
import com.example.model.NotificationSeverity
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertCategory
import com.example.model.RegionalAlertSeverity
import com.example.model.WeatherApiResponse
import com.example.model.WeatherHour
import com.example.widget.MeteoRunnerWidgetReceiver
import com.example.widget.MeteoWeatherWidgetReceiver
import com.example.widget.MeteoWidgetUpdater
import com.example.widget.WidgetAlertHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class BackgroundPushCandidate(
    val signature: String,
    val title: String,
    val message: String,
    val severity: NotificationSeverity,
    val urgent: Boolean,
    val targetTab: MobileTabId,
    val alertKey: String? = null,
    val alertTitle: String? = null,
    val noticeTitle: String? = null,
    val noticeMessage: String? = null,
    val isRcb: Boolean = false
)

object MeteoBackgroundEvaluator {

    /** Najbliższe godziny prognozy liczone od „teraz” w strefie czasowej miejsca (nie telefonu). */
    private fun upcomingHours(weather: WeatherApiResponse, nowMs: Long, count: Int): List<WeatherHour> {
        val tzId = weather.location.tzId.trim()
        val tz = if (tzId.isNotBlank()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
        val nowPrefix = SimpleDateFormat("yyyy-MM-dd HH", Locale.US).apply { timeZone = tz }.format(Date(nowMs))
        return weather.forecastDays.flatMap { it.hour }
            .filter { it.time.replace('T', ' ').take(13) >= nowPrefix }
            .take(count)
    }

    fun evaluateAlertCandidate(
        weather: WeatherApiResponse,
        rsoAlerts: List<RegionalAlert>,
        storm: ConvectiveStormTelemetry?,
        nowTick: Long = System.currentTimeMillis(),
        rsoNotices: List<RegionalAlert> = emptyList()
    ): BackgroundPushCandidate? {
        val loc = weather.location
        val city = loc.name.ifBlank { "Twoja lokalizacja" }
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")

        // 0. Najwyższy priorytet: aktywne alerty RCB / bezpieczeństwa z obu list (alerts + notices)
        if (isPoland) {
            val rcbProvince = RsoService.resolveLocationVoivodeship(loc)
            if (rcbProvince != null) {
                val combinedRcb = RsoService.mergeAlertsAndRcbNotices(rsoAlerts, rsoNotices, nowTick)
                val topRcb = RsoService.filterAlertsForLocation(combinedRcb, loc)
                    .filter { RsoService.isActiveRcbAlarm(it, nowTick) }
                    .sortedWith(
                        compareByDescending<RegionalAlert> { it.category == RegionalAlertCategory.SECURITY }
                            .thenByDescending { RsoService.isAlertOngoing(it, nowTick) }
                            .thenByDescending { it.isRsoAlarm }
                    )
                    .firstOrNull()
                if (topRcb != null) {
                    val cleanTitle = RsoService.stripRedundantRcbPrefix(topRcb.title).ifBlank { topRcb.title }
                    return BackgroundPushCandidate(
                        signature = "rcb:${topRcb.id}:${rcbProvince.wire}",
                        title = "Alert RCB · $city",
                        message = cleanTitle,
                        severity = NotificationSeverity.DANGER,
                        urgent = true,
                        targetTab = MobileTabId.WARNINGS,
                        alertKey = topRcb.id,
                        alertTitle = topRcb.title,
                        isRcb = true
                    )
                }

                // 0b. Pozostałe pilne komunikaty RSO (hydrologia, woda pitna itp. ≥ MEDIUM)
                val topNotice = RsoService.filterAlertsForLocation(rsoNotices, loc)
                    .filter {
                        RsoService.isNoticeCurrent(it, nowTick) &&
                            !RsoService.isSecurityAllClear(it) &&
                            it.severity.rank >= RegionalAlertSeverity.MEDIUM.rank
                    }
                    .sortedByDescending { it.severity.rank }
                    .firstOrNull()
                if (topNotice != null) {
                    val body = listOf(topNotice.shortcut, topNotice.content).filter { it.isNotBlank() }.joinToString("\n\n")
                    return BackgroundPushCandidate(
                        signature = "rson:${topNotice.id}:${rcbProvince.wire}",
                        title = "Komunikat RSO · $city",
                        message = topNotice.title,
                        severity = NotificationSeverity.DANGER,
                        urgent = true,
                        targetTab = MobileTabId.WARNINGS,
                        noticeTitle = topNotice.title,
                        noticeMessage = body.take(1200).ifBlank { topNotice.title }
                    )
                }
            }
        }

        // 1. Active or upcoming RSO / regional warning for active location (powiat-narrowed)
        if (isPoland) {
            val province = RsoService.resolveLocationVoivodeship(loc)
            if (province != null) {
                val matching = RsoService.resolveAlertsForLocation(rsoAlerts, loc, nowTick)
                    .sortedByDescending { it.severity.rank }
                val top = matching.firstOrNull()
                if (top != null) {
                    val ongoing = RsoService.isAlertOngoing(top, nowTick)
                    val sev = when (top.severity) {
                        RegionalAlertSeverity.HIGH -> NotificationSeverity.DANGER
                        RegionalAlertSeverity.MEDIUM -> NotificationSeverity.WARN
                        else -> NotificationSeverity.INFO
                    }
                    val status = if (ongoing) "Aktywny alert" else "Nadchodzący alert"
                    return BackgroundPushCandidate(
                        signature = "rso:${top.id}:${province.wire}",
                        title = "$status · $city",
                        message = "${top.title} (${top.source})",
                        severity = sev,
                        urgent = top.severity.rank >= RegionalAlertSeverity.MEDIUM.rank,
                        targetTab = MobileTabId.WARNINGS,
                        alertKey = top.id,
                        alertTitle = top.title
                    )
                }
            }
        } else {
            val foreign = weather.alerts.firstOrNull {
                val m = RunnerMath.alertMatchesLocation(it, loc.name, loc.region)
                m == true || m == null
            }
            if (foreign != null) {
                val headline = (foreign.event ?: foreign.headline ?: "Alert pogodowy").trim()
                val urgent = Regex("severe|extreme", RegexOption.IGNORE_CASE).containsMatchIn(foreign.severity.orEmpty())
                return BackgroundPushCandidate(
                    signature = "wa:${loc.name}:$headline",
                    title = "Alert pogodowy · $city",
                    message = headline,
                    severity = if (urgent) NotificationSeverity.DANGER else NotificationSeverity.WARN,
                    urgent = urgent,
                    targetTab = MobileTabId.WARNINGS,
                    alertKey = headline,
                    alertTitle = headline
                )
            }
        }

        // 2. Convective storm risk / lightning telemetry
        if (storm != null && (storm.isStormNow || storm.convectiveRisk.equals("high", ignoreCase = true) || storm.convectiveRisk.equals("extreme", ignoreCase = true))) {
            val probLabel = if (storm.isStormNow) "Aktywna burza w pobliżu" else "Ryzyko burzy (${storm.stormProbabilityScore}%)"
            return BackgroundPushCandidate(
                signature = "storm:$city:${storm.convectiveRisk}",
                title = "Ostrzeżenie burzowe · $city",
                message = "$probLabel · CAPE ${storm.maxCape24h} J/kg. Rozważ przełożenie biegu.",
                severity = NotificationSeverity.DANGER,
                urgent = true,
                targetTab = MobileTabId.WARNINGS,
                alertKey = "storm",
                alertTitle = probLabel
            )
        }

        // 3. Heavy rain / strong wind / sudden snow within upcoming 3h
        val upcoming = upcomingHours(weather, nowTick, 4)
        val heavyRain = upcoming.firstOrNull { it.precipMm >= 2.5 }
        if (heavyRain != null) {
            val hh = heavyRain.time.split(' ', 'T').getOrNull(1)?.take(5) ?: "wkrótce"
            val mmStr = String.format(Locale.US, "%.1f", heavyRain.precipMm).replace('.', ',')
            return BackgroundPushCandidate(
                signature = "rain:$city:$hh",
                title = "Prognoza: silny opad · $city",
                message = "Model prognozy: około $hh opad $mmStr mm/h (${weather.current.tempC.roundToInt()}°C). To nie jest ostrzeżenie IMGW.",
                severity = NotificationSeverity.WARN,
                urgent = false,
                targetTab = MobileTabId.WEATHER,
                noticeTitle = "Prognoza: silny opad · $city",
                noticeMessage = "Model prognozy przewiduje około $hh opad $mmStr mm/h (${weather.current.tempC.roundToInt()}°C). Sprawdź prognozę godzinową i zdecyduj, czy przełożyć bieg." + "\n\nTo informacja wyliczona przez aplikację z modelu prognozy pogody, a nie oficjalne ostrzeżenie. Oficjalne komunikaty IMGW i RSO znajdziesz w zakładce Alerty."
            )
        }

        val strongWind = upcoming.firstOrNull { maxOf(it.windKph, it.gustKph ?: 0.0) >= 50.0 }
        if (strongWind != null) {
            val hh = strongWind.time.split(' ', 'T').getOrNull(1)?.take(5) ?: "wkrótce"
            val gust = maxOf(strongWind.windKph, strongWind.gustKph ?: 0.0).roundToInt()
            return BackgroundPushCandidate(
                signature = "wind:$city:$hh",
                title = "Prognoza: silny wiatr · $city",
                message = "Model prognozy: porywy do $gust km/h około $hh. To nie jest ostrzeżenie IMGW ani RSO.",
                severity = NotificationSeverity.WARN,
                urgent = false,
                targetTab = MobileTabId.WEATHER,
                noticeTitle = "Prognoza: silny wiatr · $city",
                noticeMessage = "Model prognozy przewiduje porywy do $gust km/h około $hh. Przy takim wietrze zachowaj ostrożność na trasie, zwłaszcza w otwartym terenie i w lesie." + "\n\nTo informacja wyliczona przez aplikację z modelu prognozy pogody, a nie oficjalne ostrzeżenie. Oficjalne komunikaty IMGW i RSO znajdziesz w zakładce Alerty."
            )
        }

        return null
    }
}

private const val FALLBACK_LOCATION_NAME = "Moja lokalizacja"

class MeteoBackgroundWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        MeteoSystemNotifier.ensureChannels(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, MeteoSystemNotifier.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle("MeteoRun")
            .setContentText("Aktualizacja pogody…")
            .setSilent(true)
            .setOngoing(true)
            .build()
        return ForegroundInfo(9421, notification)
    }

    private fun isSamePlace(query: String, coords: String): Boolean {
        fun parse(s: String): Pair<Double, Double>? {
            val p = s.split(",").mapNotNull { it.trim().toDoubleOrNull() }
            return if (p.size == 2) p[0] to p[1] else null
        }
        val a = parse(query) ?: return false
        val c = parse(coords) ?: return false
        return kotlin.math.abs(a.first - c.first) < 0.1 && kotlin.math.abs(a.second - c.second) < 0.1
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveBestLocationQuery(
        fallbackCoords: String,
        fallbackCity: String,
        followDevice: Boolean
    ): String {
        // Miasto wybrane ręcznie: nie nadpisuj go lokalizacją GPS.
        if (!followDevice) {
            return fallbackCoords.ifBlank { fallbackCity.ifBlank { "auto:ip" } }
        }
        val hasCoarse = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCoarse || hasFine) {
            val fused = LocationServices.getFusedLocationProviderClient(applicationContext)
            val current = withTimeoutOrNull(8000L) {
                suspendCancellableCoroutine { cont ->
                    val cts = CancellationTokenSource()
                    cont.invokeOnCancellation { cts.cancel() }
                    fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                        .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            if (current != null) {
                return String.format(Locale.US, "%.4f,%.4f", current.latitude, current.longitude)
            }

            val last = withTimeoutOrNull(2000L) {
                suspendCancellableCoroutine { cont ->
                    fused.lastLocation
                        .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            if (last != null) {
                return String.format(Locale.US, "%.4f,%.4f", last.latitude, last.longitude)
            }
        }

        return fallbackCoords.ifBlank { fallbackCity.ifBlank { "auto:ip" } }
    }

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val prefs = prefsRepo.preferencesFlow.first()

        val hasActiveWidgets = MeteoBackgroundScheduler.hasActiveWidgets(applicationContext)
        val needsWeatherRefresh = MeteoBackgroundScheduler.shouldEnableBackgroundSync(
            bgPushEnabled = prefs.bgPushEnabled,
            ongoingStatusEnabled = prefs.ongoingStatusEnabled,
            statusBarTempEnabled = prefs.statusBarTempEnabled,
            hasActiveWidgets = hasActiveWidgets
        )
        if (!needsWeatherRefresh) {
            MeteoSystemNotifier.cancelOngoingWeatherNotification(applicationContext)
            return Result.success()
        }

        return try {
            val query = resolveBestLocationQuery(prefs.lastCoords, prefs.lastCity, prefs.followDeviceLocation)
            // Gdy nie uda się ustalić nazwy miejscowości (np. brak odpowiedzi geokodera),
            // zachowaj dotychczasową nazwę, jeśli to wciąż to samo miejsce.
            val keepName = prefs.lastCity.takeIf {
                it.isNotBlank() && it != FALLBACK_LOCATION_NAME && isSamePlace(query, prefs.lastCoords)
            }
            val weather = WeatherNetworkService.fetchForecastSmart(
                query,
                preferredDisplayName = keepName,
                apiKey = prefs.weatherApiKey,
                provider = prefs.weatherProvider
            )
            val savedName = weather.location.name.takeIf { it != FALLBACK_LOCATION_NAME }
                ?: prefs.lastCity.ifBlank { weather.location.name }
            val nowSyncMs = System.currentTimeMillis()
            val wLat = weather.location.lat
            val wLon = weather.location.lon
            val cacheQueryKey = if (wLat != null && wLon != null) {
                String.format(Locale.US, "%.4f,%.4f", wLat, wLon)
            } else {
                weather.location.name.ifBlank { query }
            }
            if (wLat != null && wLon != null) {
                prefsRepo.saveLastLocationSnapshot(savedName, wLat, wLon)
            } else if (weather.location.name.isNotBlank()) {
                prefsRepo.saveLastCity(savedName)
            }

            val cachedRso = WeatherCacheStore.readRso(applicationContext)
            suspend fun pushWidgetSnapshot(
                rsoAlerts: List<RegionalAlert>,
                rsoNotices: List<RegionalAlert>,
                sourcesComplete: Boolean
            ): Triple<Int, Boolean, String> {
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
                } else "17:00 – 19:00"

                val alertStatus = WidgetAlertHelper.resolve(
                    weather = weather,
                    rsoAlerts = rsoAlerts,
                    nowMs = System.currentTimeMillis(),
                    sourcesComplete = sourcesComplete,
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
                    weeklyKm = prefs.lastWeeklyKm,
                    weeklyRunsCount = prefs.lastWeeklyRunsCount
                )
                MeteoWidgetUpdater.updateAllWidgets(applicationContext)
                return Triple(alertStatus.level, alertStatus.isUpcoming, alertStatus.title)
            }

            val existingStorm = WeatherCacheStore.readWeather(applicationContext)
                ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, weather.location.name, cacheQueryKey) }
                ?.stormTelemetry
            WeatherCacheStore.saveWeather(
                context = applicationContext,
                weather = weather,
                stormTelemetry = existingStorm,
                fetchedAtMs = nowSyncMs,
                provider = prefs.weatherProvider,
                queryKey = cacheQueryKey
            )

            // Najpierw natychmiast odśwież widgety samą pogodą + zapisanym RSO, zanim powolne RSO/IMGW odpowie.
            val earlyAlertKey = runCatching {
                pushWidgetSnapshot(
                    rsoAlerts = cachedRso?.alerts.orEmpty(),
                    rsoNotices = cachedRso?.notices.orEmpty(),
                    sourcesComplete = cachedRso?.rsoLoaded == true && cachedRso.imgwLoaded
                )
            }.getOrNull()

            val rso = if (prefs.bgPushEnabled || prefs.ongoingStatusEnabled || prefs.statusBarTempEnabled || hasActiveWidgets) {
                runCatching { RsoService.fetchRegionalWarnings() }.getOrNull()
            } else null

            if (rso != null && rso.error == null) {
                WeatherCacheStore.saveRso(
                    context = applicationContext,
                    alerts = rso.alerts,
                    fetchedAtMs = nowSyncMs,
                    rsoLoaded = rso.rsoLoaded,
                    imgwLoaded = rso.imgwLoaded,
                    notices = rso.notices
                )
            }

            runCatching {
                if (rso != null) {
                    val freshKey = WidgetAlertHelper.resolve(
                        weather = weather,
                        rsoAlerts = rso.alerts,
                        nowMs = System.currentTimeMillis(),
                        sourcesComplete = rso.rsoLoaded && rso.imgwLoaded,
                        rsoNotices = rso.notices
                    ).let { Triple(it.level, it.isUpcoming, it.title) }
                    if (freshKey != earlyAlertKey) {
                        pushWidgetSnapshot(
                            rsoAlerts = rso.alerts,
                            rsoNotices = rso.notices,
                            sourcesComplete = rso.rsoLoaded && rso.imgwLoaded
                        )
                    }
                }
            }

            val warningLabel = rso?.let { res ->
                MeteoSystemNotifier.extractActiveWarningShortLabel(
                    weather = weather,
                    rsoAlerts = res.alerts,
                    rsoNotices = res.notices
                )
            }

            if (prefs.ongoingStatusEnabled || prefs.statusBarTempEnabled) {
                MeteoSystemNotifier.showOngoingWeatherNotification(
                    context = applicationContext,
                    weather = weather,
                    showOngoingDetails = prefs.ongoingStatusEnabled,
                    showTempInStatusBar = prefs.statusBarTempEnabled,
                    activeWarningShortLabel = warningLabel
                )
            } else {
                MeteoSystemNotifier.cancelOngoingWeatherNotification(applicationContext)
            }

            if (prefs.bgPushEnabled) {
                val storm = runCatching {
                    StormService.fetchConvectiveStormTelemetry(weather.location.lat, weather.location.lon)
                }.getOrNull()
                if (storm != null) {
                    WeatherCacheStore.updateWeatherStormTelemetry(applicationContext, storm)
                }

                val candidate = MeteoBackgroundEvaluator.evaluateAlertCandidate(
                    weather = weather,
                    rsoAlerts = rso?.alerts.orEmpty(),
                    storm = storm,
                    rsoNotices = rso?.notices.orEmpty()
                )

                if (candidate != null) {
                    val now = System.currentTimeMillis()
                    val cooldownMs = if (candidate.isRcb) 1 * 3_600_000L else 3 * 3_600_000L
                    val cooldownExpired = (now - prefs.lastPushTimestampMs) >= cooldownMs
                    if (candidate.signature != prefs.lastPushSignature || cooldownExpired) {
                        val repo = MeteoLocalRepository(AppDatabase.getInstance(applicationContext))
                        repo.pushNotification(
                            AppNotification(
                                id = "bg_${now}_${UUID.randomUUID().toString().take(5)}",
                                category = NotificationCategory.ALERT,
                                title = candidate.title,
                                message = candidate.message,
                                createdAt = BackupManager.nowIsoString(),
                                read = false,
                                severity = candidate.severity,
                                targetTab = candidate.targetTab
                            ),
                            replaceDuplicate = true
                        )
                        MeteoSystemNotifier.showPushAlertNotification(
                            context = applicationContext,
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
                        prefsRepo.saveLastPushRecord(candidate.signature, now)
                    }
                }
            }

            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            runCatching {
                val refreshedNeeds = MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                    bgPushEnabled = prefs.bgPushEnabled,
                    ongoingStatusEnabled = prefs.ongoingStatusEnabled,
                    statusBarTempEnabled = prefs.statusBarTempEnabled,
                    hasActiveWidgets = MeteoBackgroundScheduler.hasActiveWidgets(applicationContext)
                )
                if (refreshedNeeds) {
                    MeteoBackgroundScheduler.scheduleBackupAlarm(applicationContext, prefs.bgCheckIntervalMinutes)
                } else {
                    MeteoBackgroundScheduler.cancelBackupAlarm(applicationContext)
                }
            }
        }
    }
}

object MeteoBackgroundScheduler {

    private const val PERIODIC_WORK_NAME = "meteorun_background_weather_sync"
    private const val IMMEDIATE_WORK_NAME = "meteorun_background_weather_now"
    const val ACTION_ALARM_REFRESH = "com.example.meteorun.ACTION_ALARM_REFRESH"
    private const val ALARM_REQUEST_CODE = 7412

    val INTERVAL_OPTIONS_MIN = listOf(15, 30, 60, 180)

    fun hasBackgroundLocation(context: Context): Boolean {
        val hasForeground = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        if (!hasForeground) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, MeteoRefreshReceiver::class.java).apply {
            action = ACTION_ALARM_REFRESH
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleBackupAlarm(context: Context, intervalMinutes: Int) {
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val safeIntervalMs = intervalMinutes.coerceAtLeast(15).toLong() * 60_000L
        val triggerAtMs = SystemClock.elapsedRealtime() + safeIntervalMs
        val pi = buildAlarmPendingIntent(context)
        runCatching {
            am.cancel(pi)
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtMs, pi)
        }
    }

    fun cancelBackupAlarm(context: Context) {
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(buildAlarmPendingIntent(context)) }
    }

    fun hasActiveWidgets(context: Context): Boolean {
        val appWidgetManager = runCatching { AppWidgetManager.getInstance(context.applicationContext) }.getOrNull() ?: return false
        val weatherIds = runCatching {
            appWidgetManager.getAppWidgetIds(ComponentName(context.applicationContext, MeteoWeatherWidgetReceiver::class.java))
        }.getOrElse { IntArray(0) }
        val runnerIds = runCatching {
            appWidgetManager.getAppWidgetIds(ComponentName(context.applicationContext, MeteoRunnerWidgetReceiver::class.java))
        }.getOrElse { IntArray(0) }
        val extraIds = listOf(
            com.example.widget.MeteoAirWidgetReceiver::class.java,
            com.example.widget.MeteoMiniWidgetReceiver::class.java,
            com.example.widget.MeteoRunWindowWidgetReceiver::class.java,
            com.example.widget.MeteoRunWeekWidgetReceiver::class.java,
            com.example.widget.MeteoHourlyWidgetReceiver::class.java,
            com.example.widget.MeteoDailyWidgetReceiver::class.java,
            com.example.widget.MeteoSunWidgetReceiver::class.java
        ).any { receiver ->
            runCatching {
                appWidgetManager.getAppWidgetIds(ComponentName(context.applicationContext, receiver)).isNotEmpty()
            }.getOrDefault(false)
        }
        return weatherIds.isNotEmpty() || runnerIds.isNotEmpty() || extraIds
    }

    fun shouldEnableBackgroundSync(
        bgPushEnabled: Boolean,
        ongoingStatusEnabled: Boolean,
        statusBarTempEnabled: Boolean,
        hasActiveWidgets: Boolean
    ): Boolean = bgPushEnabled || ongoingStatusEnabled || statusBarTempEnabled || hasActiveWidgets

    fun syncForPreferences(context: Context, prefs: UserPreferencesState) {
        val enabled = shouldEnableBackgroundSync(
            bgPushEnabled = prefs.bgPushEnabled,
            ongoingStatusEnabled = prefs.ongoingStatusEnabled,
            statusBarTempEnabled = prefs.statusBarTempEnabled,
            hasActiveWidgets = hasActiveWidgets(context)
        )
        syncSchedule(
            context = context,
            enabled = enabled,
            intervalMinutes = prefs.bgCheckIntervalMinutes
        )
    }

    suspend fun syncFromPreferences(context: Context, triggerNow: Boolean = false) {
        val prefs = PreferencesRepository(context.applicationContext).preferencesFlow.first()
        syncForPreferences(context, prefs)
        if (triggerNow) {
            triggerImmediateCheck(context)
        }
    }

    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        intervalMinutes: Int
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            cancelBackupAlarm(context)
            return
        }

        val safeInterval = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MeteoBackgroundWorker>(
            safeInterval,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        scheduleBackupAlarm(context, intervalMinutes)
    }

    fun triggerImmediateCheck(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<MeteoBackgroundWorker>()
            .setConstraints(constraints)
            .build()

        wm.enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
