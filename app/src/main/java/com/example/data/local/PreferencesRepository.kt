package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.network.LayoutOrder
import com.example.model.DashboardOrderConfig
import com.example.model.IconSetMode
import com.example.model.LayoutMode
import com.example.model.MobileTabId
import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.StartSectionId
import com.example.model.StickyColor
import com.example.model.SurfaceStyle
import com.example.model.TextScaleId
import com.example.model.ThemeId
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

private val Context.meteoDataStore: DataStore<Preferences> by preferencesDataStore(name = "meteorun_prefs")

private val SECRET_WEATHER_API_KEY = stringPreferencesKey("meteoWeatherApiKey")

// Osobny plik wykluczony z kopii zapasowej (backup_rules.xml, data_extraction_rules.xml).
private val Context.secretsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "meteorun_secrets",
    produceMigrations = { context -> listOf(apiKeyMigration(context)) }
)

/** Przenosi klucz zapisany przez starsze wersje do osobnego magazynu. */
private fun apiKeyMigration(context: Context) = object : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        context.meteoDataStore.data.first().contains(SECRET_WEATHER_API_KEY)

    override suspend fun migrate(currentData: Preferences): Preferences {
        val old = context.meteoDataStore.data.first()[SECRET_WEATHER_API_KEY]
        if (old == null || currentData.contains(SECRET_WEATHER_API_KEY)) return currentData
        return currentData.toMutablePreferences().apply { this[SECRET_WEATHER_API_KEY] = old }.toPreferences()
    }

    override suspend fun cleanUp() {
        context.meteoDataStore.edit { it.remove(SECRET_WEATHER_API_KEY) }
    }
}

data class UserPreferencesState(
    val profile: RunnerProfile = RunnerProfile(),
    val records: RunnerRecords = RunnerRecords(),
    val baseYearlyKm: Map<Int, Double> = emptyMap(),
    val stickyText: String = "",
    val stickyColor: StickyColor = StickyColor.YELLOW,
    val themeId: ThemeId = ThemeId.AUTO,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.BENTO,
    val iconMode: IconSetMode = IconSetMode.LOCAL,
    val textScale: TextScaleId = TextScaleId.STANDARD,
    val startSection: StartSectionId = StartSectionId.WEATHER,
    val layoutMode: LayoutMode = LayoutMode.SIDEBAR_LEFT,
    val bgAnim: Boolean = false,
    val orderConfig: DashboardOrderConfig = LayoutOrder.DEFAULT_ORDER_CONFIG,
    val lastCity: String = "",
    val lastCoords: String = "",
    val locationIsGps: Boolean = false,
    val widgetSyncNonce: Long = 0L,
    val onboardingDone: Boolean = false,
    val notifySoundEnabled: Boolean = true,
    val notifySoundPreset: NotificationSoundPreset = NotificationSoundPreset.SYSTEM,
    val bgPushEnabled: Boolean = false,
    val bgCheckIntervalMinutes: Int = 60,
    val ongoingStatusEnabled: Boolean = false,
    val statusBarTempEnabled: Boolean = false,
    val lastPushSignature: String = "",
    val lastPushTimestampMs: Long = 0L,
    val weatherApiKey: String = "",
    val weatherProvider: String = "open_meteo",
    val widgetOpacityPercent: Int = 85,
    val lastWeatherTempC: Double = 14.0,
    val lastWeatherFeelsLikeC: Double = 14.0,
    val lastWeatherCondCode: Int = 1000,
    val lastWeatherCondText: String = "Słonecznie",
    val lastWeatherIsDay: Boolean = true,
    val lastWeatherWindKph: Double = 12.0,
    val lastWeatherPrecipMm: Double = 0.0,
    val lastWeatherPrecipChance: Int = 0,
    val lastWeatherHumidity: Int = 50,
    val lastWeatherPressureMb: Double = 1013.0,
    val lastWeatherRsoLevel: Int = -1,
    val lastWeatherRsoUpcoming: Boolean = false,
    val lastWeatherRsoTitle: String = "Ostrzeżenia jeszcze niesprawdzone",
    val lastBestRunWindow: String = "17:00 – 19:00 (optymalne warunki)",
    val lastWeeklyKm: Double = 0.0,
    val lastWeeklyRunsCount: Int = 0,
    val loaded: Boolean = false
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val PROFILE = stringPreferencesKey("meteoProfile")
        val RECORDS = stringPreferencesKey("meteoRecords")
        val BASE_KM = stringPreferencesKey("meteoBaseKm")
        val STICKY_TEXT = stringPreferencesKey("meteoStickyNote")
        val STICKY_COLOR = stringPreferencesKey("meteoStickyColor")
        val THEME = stringPreferencesKey("meteoTheme")
        val SURFACE_STYLE = stringPreferencesKey("meteoSurfaceStyle")
        val ICON_SET = stringPreferencesKey("meteoIconSet")
        val TEXT_SCALE = stringPreferencesKey("meteoTextScale")
        val START_SECTION = stringPreferencesKey("meteoStartSection")
        val LAYOUT_MODE = stringPreferencesKey("meteoLayout")
        val BG_ANIM = booleanPreferencesKey("meteoBgAnim")
        val ORDER_CONFIG = stringPreferencesKey("meteoOrderConfig")
        val LAST_CITY = stringPreferencesKey("meteoLastCity")
        val LAST_COORDS = stringPreferencesKey("meteoLastCoords")
        val LOCATION_IS_GPS = booleanPreferencesKey("meteoLocationIsGps")
        val WIDGET_SYNC_NONCE = longPreferencesKey("meteoWidgetSyncNonce")
        val ONBOARDING_DONE = booleanPreferencesKey("meteoOnboardingDone")
        val NOTIFY_SOUND = booleanPreferencesKey("meteoNotifySound")
        val NOTIFY_PRESET = stringPreferencesKey("meteoNotifySoundPreset")
        val BG_PUSH_ENABLED = booleanPreferencesKey("meteoBgPushEnabled")
        val BG_CHECK_INTERVAL_MIN = intPreferencesKey("meteoBgCheckIntervalMin")
        val ONGOING_STATUS_ENABLED = booleanPreferencesKey("meteoOngoingStatusEnabled")
        val STATUS_BAR_TEMP_ENABLED = booleanPreferencesKey("meteoStatusBarTempEnabled")
        val LAST_PUSH_SIGNATURE = stringPreferencesKey("meteoLastPushSignature")
        val LAST_PUSH_TS = longPreferencesKey("meteoLastPushTs")
        val WEATHER_PROVIDER = stringPreferencesKey("meteoWeatherProvider")
        val WIDGET_OPACITY = intPreferencesKey("meteoWidgetOpacity")
        val LAST_WEATHER_TEMP = stringPreferencesKey("meteoLastWeatherTemp")
        val LAST_WEATHER_FEELS = stringPreferencesKey("meteoLastWeatherFeels")
        val LAST_WEATHER_CODE = intPreferencesKey("meteoLastWeatherCode")
        val LAST_WEATHER_TEXT = stringPreferencesKey("meteoLastWeatherText")
        val LAST_WEATHER_IS_DAY = booleanPreferencesKey("meteoLastWeatherIsDay")
        val LAST_WEATHER_WIND = stringPreferencesKey("meteoLastWeatherWind")
        val LAST_WEATHER_PRECIP = stringPreferencesKey("meteoLastWeatherPrecip")
        val LAST_WEATHER_RAIN_CHANCE = intPreferencesKey("meteoLastWeatherRainChance")
        val LAST_WEATHER_HUMIDITY = intPreferencesKey("meteoLastWeatherHumidity")
        val LAST_WEATHER_PRESSURE = stringPreferencesKey("meteoLastWeatherPressure")
        val LAST_WEATHER_RSO_LEVEL = intPreferencesKey("meteoLastWeatherRsoLevel")
        val LAST_WEATHER_RSO_UPCOMING = booleanPreferencesKey("meteoLastWeatherRsoUpcoming")
        val LAST_WEATHER_RSO_TITLE = stringPreferencesKey("meteoLastWeatherRsoTitle")
        val LAST_RUN_WINDOW = stringPreferencesKey("meteoLastRunWindow")
        val LAST_WEEKLY_KM = stringPreferencesKey("meteoLastWeeklyKm")
        val LAST_WEEKLY_RUNS = intPreferencesKey("meteoLastWeeklyRuns")
    }

    private val moshi = BackupManager.moshi
    private val profileAdapter = moshi.adapter(RunnerProfile::class.java)
    private val recordsAdapter = moshi.adapter(RunnerRecords::class.java)
    private val orderAdapter = moshi.adapter(DashboardOrderConfig::class.java)
    private val baseKmType = Types.newParameterizedType(Map::class.java, String::class.java, Double::class.javaObjectType)
    private val baseKmAdapter = moshi.adapter<Map<String, Double>>(baseKmType)

    val preferencesFlow: Flow<UserPreferencesState> = context.meteoDataStore.data.combine(context.secretsDataStore.data) { prefs, secrets ->
        val profile = prefs[Keys.PROFILE]?.let { runCatching { profileAdapter.fromJson(it) }.getOrNull() } ?: RunnerProfile()
        val records = prefs[Keys.RECORDS]?.let { runCatching { recordsAdapter.fromJson(it) }.getOrNull() } ?: RunnerRecords()
        val rawBaseMap = prefs[Keys.BASE_KM]?.let { runCatching { baseKmAdapter.fromJson(it) }.getOrNull() }.orEmpty()
        val baseKm = rawBaseMap.mapNotNull { (k, v) -> k.toIntOrNull()?.let { y -> y to v } }.toMap()
        val orderRaw = prefs[Keys.ORDER_CONFIG]?.let { runCatching { orderAdapter.fromJson(it) }.getOrNull() }
        val interval = (prefs[Keys.BG_CHECK_INTERVAL_MIN] ?: 60).coerceAtLeast(15)

        UserPreferencesState(
            profile = profile,
            records = records,
            baseYearlyKm = baseKm,
            stickyText = prefs[Keys.STICKY_TEXT].orEmpty(),
            stickyColor = StickyColor.fromWire(prefs[Keys.STICKY_COLOR]),
            themeId = ThemeId.fromWire(prefs[Keys.THEME]),
            surfaceStyle = SurfaceStyle.fromWire(prefs[Keys.SURFACE_STYLE]),
            iconMode = IconSetMode.fromWire(prefs[Keys.ICON_SET]),
            textScale = TextScaleId.fromWire(prefs[Keys.TEXT_SCALE]),
            startSection = StartSectionId.fromWire(prefs[Keys.START_SECTION]),
            layoutMode = LayoutMode.fromWire(prefs[Keys.LAYOUT_MODE]),
            bgAnim = prefs[Keys.BG_ANIM] ?: false,
            orderConfig = LayoutOrder.normalizeOrderConfig(orderRaw),
            lastCity = prefs[Keys.LAST_CITY].orEmpty(),
            lastCoords = prefs[Keys.LAST_COORDS].orEmpty(),
            locationIsGps = prefs[Keys.LOCATION_IS_GPS] ?: false,
            widgetSyncNonce = prefs[Keys.WIDGET_SYNC_NONCE] ?: 0L,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
            notifySoundEnabled = prefs[Keys.NOTIFY_SOUND] ?: true,
            notifySoundPreset = NotificationSoundPreset.fromWire(prefs[Keys.NOTIFY_PRESET]),
            bgPushEnabled = prefs[Keys.BG_PUSH_ENABLED] ?: false,
            bgCheckIntervalMinutes = interval,
            ongoingStatusEnabled = prefs[Keys.ONGOING_STATUS_ENABLED] ?: false,
            statusBarTempEnabled = prefs[Keys.STATUS_BAR_TEMP_ENABLED] ?: false,
            lastPushSignature = prefs[Keys.LAST_PUSH_SIGNATURE].orEmpty(),
            lastPushTimestampMs = prefs[Keys.LAST_PUSH_TS] ?: 0L,
            weatherApiKey = secrets[SECRET_WEATHER_API_KEY].orEmpty(),
            weatherProvider = prefs[Keys.WEATHER_PROVIDER]
                ?.takeUnless { it.equals("visual_crossing", ignoreCase = true) }
                ?: "open_meteo",
            widgetOpacityPercent = prefs[Keys.WIDGET_OPACITY] ?: 85,
            lastWeatherTempC = prefs[Keys.LAST_WEATHER_TEMP]?.toDoubleOrNull() ?: 14.0,
            lastWeatherFeelsLikeC = prefs[Keys.LAST_WEATHER_FEELS]?.toDoubleOrNull() ?: 14.0,
            lastWeatherCondCode = prefs[Keys.LAST_WEATHER_CODE] ?: 1000,
            lastWeatherCondText = prefs[Keys.LAST_WEATHER_TEXT] ?: "Słonecznie",
            lastWeatherIsDay = prefs[Keys.LAST_WEATHER_IS_DAY] ?: true,
            lastWeatherWindKph = prefs[Keys.LAST_WEATHER_WIND]?.toDoubleOrNull() ?: 12.0,
            lastWeatherPrecipMm = prefs[Keys.LAST_WEATHER_PRECIP]?.toDoubleOrNull() ?: 0.0,
            lastWeatherPrecipChance = prefs[Keys.LAST_WEATHER_RAIN_CHANCE] ?: 0,
            lastWeatherHumidity = prefs[Keys.LAST_WEATHER_HUMIDITY] ?: 50,
            lastWeatherPressureMb = prefs[Keys.LAST_WEATHER_PRESSURE]?.toDoubleOrNull() ?: 1013.0,
            lastWeatherRsoLevel = prefs[Keys.LAST_WEATHER_RSO_LEVEL] ?: -1,
            lastWeatherRsoUpcoming = prefs[Keys.LAST_WEATHER_RSO_UPCOMING] ?: false,
            lastWeatherRsoTitle = prefs[Keys.LAST_WEATHER_RSO_TITLE] ?: "Ostrzeżenia jeszcze niesprawdzone",
            lastBestRunWindow = prefs[Keys.LAST_RUN_WINDOW] ?: "17:00 – 19:00 (optymalne warunki)",
            lastWeeklyKm = prefs[Keys.LAST_WEEKLY_KM]?.toDoubleOrNull() ?: 0.0,
            lastWeeklyRunsCount = prefs[Keys.LAST_WEEKLY_RUNS] ?: 0,
            loaded = true
        )
    }

    suspend fun saveProfile(profile: RunnerProfile) {
        context.meteoDataStore.edit { it[Keys.PROFILE] = profileAdapter.toJson(profile) }
    }

    suspend fun saveRecords(records: RunnerRecords) {
        context.meteoDataStore.edit { it[Keys.RECORDS] = recordsAdapter.toJson(records) }
    }

    suspend fun saveBaseYearlyKm(map: Map<Int, Double>) {
        val wire = map.mapKeys { it.key.toString() }
        context.meteoDataStore.edit { it[Keys.BASE_KM] = baseKmAdapter.toJson(wire) }
    }

    suspend fun saveStickyText(text: String) {
        context.meteoDataStore.edit { it[Keys.STICKY_TEXT] = text }
    }

    suspend fun saveStickyColor(color: StickyColor) {
        context.meteoDataStore.edit { it[Keys.STICKY_COLOR] = color.wire }
    }

    suspend fun saveTheme(theme: ThemeId) {
        context.meteoDataStore.edit { it[Keys.THEME] = theme.wire }
    }

    suspend fun saveSurfaceStyle(style: SurfaceStyle) {
        context.meteoDataStore.edit { it[Keys.SURFACE_STYLE] = style.wire }
    }

    suspend fun saveIconMode(mode: IconSetMode) {
        context.meteoDataStore.edit { it[Keys.ICON_SET] = mode.wire }
    }

    suspend fun saveTextScale(scale: TextScaleId) {
        context.meteoDataStore.edit { it[Keys.TEXT_SCALE] = scale.wire }
    }

    suspend fun saveStartSection(section: StartSectionId) {
        context.meteoDataStore.edit { it[Keys.START_SECTION] = section.wire }
    }

    suspend fun saveLayoutMode(mode: LayoutMode) {
        context.meteoDataStore.edit { it[Keys.LAYOUT_MODE] = mode.wire }
    }

    suspend fun saveBgAnim(enabled: Boolean) {
        context.meteoDataStore.edit { it[Keys.BG_ANIM] = enabled }
    }

    suspend fun saveOrderConfig(config: DashboardOrderConfig) {
        context.meteoDataStore.edit { it[Keys.ORDER_CONFIG] = orderAdapter.toJson(config) }
    }

    suspend fun saveLastCity(city: String, isGps: Boolean? = null) {
        context.meteoDataStore.edit {
            it[Keys.LAST_CITY] = city
            if (isGps != null) it[Keys.LOCATION_IS_GPS] = isGps
        }
    }

    suspend fun saveLastLocationSnapshot(city: String, lat: Double, lon: Double, isGps: Boolean? = null) {
        val coords = String.format(java.util.Locale.US, "%.4f,%.4f", lat, lon)
        context.meteoDataStore.edit {
            it[Keys.LAST_CITY] = city
            it[Keys.LAST_COORDS] = coords
            if (isGps != null) it[Keys.LOCATION_IS_GPS] = isGps
        }
    }

    suspend fun saveOnboardingDone(done: Boolean) {
        context.meteoDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun saveNotifySoundEnabled(enabled: Boolean) {
        context.meteoDataStore.edit { it[Keys.NOTIFY_SOUND] = enabled }
    }

    suspend fun saveNotifySoundPreset(preset: NotificationSoundPreset) {
        context.meteoDataStore.edit { it[Keys.NOTIFY_PRESET] = preset.wire }
    }

    suspend fun saveBgPushEnabled(enabled: Boolean) {
        context.meteoDataStore.edit { it[Keys.BG_PUSH_ENABLED] = enabled }
    }

    suspend fun saveBgCheckIntervalMinutes(minutes: Int) {
        context.meteoDataStore.edit { it[Keys.BG_CHECK_INTERVAL_MIN] = minutes.coerceAtLeast(15) }
    }

    suspend fun saveOngoingStatusConfig(ongoingEnabled: Boolean, statusBarTempEnabled: Boolean) {
        context.meteoDataStore.edit {
            it[Keys.ONGOING_STATUS_ENABLED] = ongoingEnabled
            it[Keys.STATUS_BAR_TEMP_ENABLED] = statusBarTempEnabled
        }
    }

    suspend fun saveLastPushRecord(signature: String, timestampMs: Long) {
        context.meteoDataStore.edit {
            it[Keys.LAST_PUSH_SIGNATURE] = signature
            it[Keys.LAST_PUSH_TS] = timestampMs
        }
    }

    suspend fun saveWeatherApiKey(key: String) {
        context.secretsDataStore.edit { it[SECRET_WEATHER_API_KEY] = key.trim() }
    }

    suspend fun saveWeatherProvider(provider: String) {
        context.meteoDataStore.edit { it[Keys.WEATHER_PROVIDER] = provider.trim() }
    }

    suspend fun saveWidgetOpacity(opacityPercent: Int) {
        context.meteoDataStore.edit { it[Keys.WIDGET_OPACITY] = opacityPercent.coerceIn(0, 100) }
    }

    suspend fun saveWeatherWidgetSnapshot(
        city: String? = null,
        coords: String? = null,
        locationIsGps: Boolean? = null,
        tempC: Double,
        feelsLikeC: Double,
        condCode: Int,
        condText: String,
        isDay: Boolean,
        windKph: Double,
        precipMm: Double,
        precipChance: Int,
        humidity: Int,
        pressureMb: Double,
        rsoLevel: Int,
        rsoUpcoming: Boolean = false,
        rsoTitle: String,
        bestRunWindow: String,
        weeklyKm: Double,
        weeklyRunsCount: Int
    ) {
        context.meteoDataStore.edit {
            if (!city.isNullOrBlank()) it[Keys.LAST_CITY] = city
            if (!coords.isNullOrBlank()) it[Keys.LAST_COORDS] = coords
            if (locationIsGps != null) it[Keys.LOCATION_IS_GPS] = locationIsGps
            it[Keys.LAST_WEATHER_TEMP] = tempC.toString()
            it[Keys.LAST_WEATHER_FEELS] = feelsLikeC.toString()
            it[Keys.LAST_WEATHER_CODE] = condCode
            it[Keys.LAST_WEATHER_TEXT] = condText
            it[Keys.LAST_WEATHER_IS_DAY] = isDay
            it[Keys.LAST_WEATHER_WIND] = windKph.toString()
            it[Keys.LAST_WEATHER_PRECIP] = precipMm.toString()
            it[Keys.LAST_WEATHER_RAIN_CHANCE] = precipChance
            it[Keys.LAST_WEATHER_HUMIDITY] = humidity
            it[Keys.LAST_WEATHER_PRESSURE] = pressureMb.toString()
            it[Keys.LAST_WEATHER_RSO_LEVEL] = rsoLevel
            it[Keys.LAST_WEATHER_RSO_UPCOMING] = rsoUpcoming
            it[Keys.LAST_WEATHER_RSO_TITLE] = rsoTitle
            it[Keys.LAST_RUN_WINDOW] = bestRunWindow
            it[Keys.LAST_WEEKLY_KM] = weeklyKm.toString()
            it[Keys.LAST_WEEKLY_RUNS] = weeklyRunsCount
            it[Keys.WIDGET_SYNC_NONCE] = System.currentTimeMillis()
        }
    }

    suspend fun resetAllPreferences() {
        context.meteoDataStore.edit { it.clear() }
    }
}
