package com.example.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class RunType(val wire: String) {
    EASY("easy"),
    TEMPO("tempo"),
    RACE("race");

    companion object {
        fun fromWire(value: String?): RunType = entries.firstOrNull { it.wire == value } ?: EASY
    }
}

enum class StickyColor(val wire: String) {
    YELLOW("yellow"),
    MINT("mint"),
    BLUE("blue"),
    PINK("pink");

    companion object {
        fun fromWire(value: String?): StickyColor = entries.firstOrNull { it.wire == value } ?: YELLOW
    }
}

enum class IconSetMode(val wire: String) {
    LOCAL("local"),
    GOOGLE("google"),
    METEOCONS("meteocons"),
    METEOCONS_LINE("meteocons-line"),
    YRNO("yrno"),
    TOMORROW("tomorrow"),
    MAKIN("makin"),
    API("api");

    companion object {
        fun fromWire(value: String?): IconSetMode {
            if (value == "visualcrossing") return LOCAL
            return entries.firstOrNull { it.wire == value } ?: LOCAL
        }
    }
}

enum class LayoutMode(val wire: String) {
    CLASSIC("classic"),
    WEATHER_FIRST("weather-first"),
    SIDEBAR_LEFT("sidebar-left"),
    STACKED("stacked"),
    COMPACT("compact");

    companion object {
        fun fromWire(value: String?): LayoutMode = entries.firstOrNull { it.wire == value } ?: SIDEBAR_LEFT
    }
}

enum class SurfaceStyle(val wire: String) {
    MODERN("modern"),
    AERO("aero"),
    BENTO("bento"),
    HUD("hud"),
    SEGMENT("segment"),
    MINIMAL("minimal"),
    GLASS("glass");

    companion object {
        fun fromWire(value: String?): SurfaceStyle = entries.firstOrNull { it.wire == value } ?: BENTO
    }
}

enum class MobileViewMode(val wire: String) {
    AUTO("auto"),
    ALWAYS("always"),
    OFF("off");

    companion object {
        fun fromWire(value: String?): MobileViewMode = entries.firstOrNull { it.wire == value } ?: AUTO
    }
}

enum class MobileTabId(val wire: String) {
    WEATHER("weather"),
    SPORT("sport"),
    WARNINGS("warnings");

    companion object {
        fun fromWire(value: String?): MobileTabId = entries.firstOrNull { it.wire == value } ?: WEATHER
    }
}

enum class StartSectionId(val wire: String) {
    WEATHER("weather"),
    SPORT("sport");

    companion object {
        fun fromWire(value: String?): StartSectionId = entries.firstOrNull { it.wire == value } ?: WEATHER
    }
}

enum class TextScaleId(val wire: String, val multiplier: Float) {
    STANDARD("standard", 1.0f),
    LARGE("large", 1.125f),
    XLARGE("xlarge", 1.25f);

    companion object {
        fun fromWire(value: String?): TextScaleId = entries.firstOrNull { it.wire == value } ?: STANDARD
    }
}

enum class MainSectionId(val wire: String) {
    SPORT("sport"),
    WEATHER("weather"),
    WARNINGS("warnings");

    companion object {
        fun fromWire(value: String?): MainSectionId? = entries.firstOrNull { it.wire == value }
    }
}

enum class SportWidgetId(val wire: String, val titlePl: String) {
    PACE("pace", "Tempo i złote okno"),
    HYDRATION("hydration", "Nawodnienie"),
    GEAR("gear", "Ubiór biegowy"),
    MILEAGE("mileage", "Kilometraż"),
    TRAINING_PLANS("training_plans", "Plany treningowe"),
    ANALYSIS("analysis", "Analiza obciążenia i telemetria"),
    BESTS("bests", "Rekordy sezonu"),
    RACES_NOTES("races_notes", "Zawody i notatka"),
    SHOES("shoes", "Buty biegowe"),
    PREDICTOR("predictor", "Prognoza czasów"),
    HR_ZONES("hr_zones", "Strefy tętna");

    companion object {
        fun fromWire(value: String?): SportWidgetId? = entries.firstOrNull { it.wire == value }
    }
}

enum class WeatherMainWidgetId(val wire: String, val titlePl: String) {
    HERO("hero", "Pogoda główna"),
    HOURLY("hourly", "Prognoza godzinowa"),
    DAILY("daily", "Prognoza długoterminowa"),
    TELEMETRY_GRID("telemetry_grid", "Siatka telemetrii");

    companion object {
        fun fromWire(value: String?): WeatherMainWidgetId? = entries.firstOrNull { it.wire == value }
    }
}

enum class WeatherTelemetryWidgetId(val wire: String, val titlePl: String) {
    WIND_ROSE("wind_rose", "Róża wiatrów"),
    PRESSURE("pressure", "Ciśnienie"),
    DAY_LENGTH("day_length", "Długość dnia"),
    AIR_QUALITY("air_quality", "Jakość powietrza"),
    MOON("moon", "Faza księżyca"),
    UV("uv", "Indeks UV"),
    VISIBILITY("visibility", "Widoczność"),
    TEMP_CHART("temp_chart", "Krzywa temperatury (24h)"),
    PRECIP_CHART("precip_chart", "Opady (24h)");

    companion object {
        fun fromWire(value: String?): WeatherTelemetryWidgetId? = entries.firstOrNull { it.wire == value }
    }
}

enum class WarningsWidgetId(val wire: String, val titlePl: String) {
    RSO_MAP("rso_map", "Mapa ostrzeżeń w Polsce"),
    METEO_ALERTS("meteo_alerts", "Alerty meteorologiczne"),
    AIR_QUALITY("air_quality", "Jakość powietrza / Smog"),
    MODEL_HINTS("model_hints", "Wskazówki z modeli (burza / lód)");

    companion object {
        fun fromWire(value: String?): WarningsWidgetId? = entries.firstOrNull { it.wire == value }
    }
}

enum class ThemeId(val wire: String) {
    AUTO("auto"),
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled");

    companion object {
        fun fromWire(value: String?): ThemeId {
            return when (value) {
                "auto", "light", "dark", "amoled" -> entries.first { it.wire == value }
                "matrix", "neon", "space", "galaxy" -> DARK
                else -> AUTO
            }
        }
    }
}

enum class HrZoneId(val wire: String) {
    Z1("Z1"),
    Z2("Z2"),
    Z3("Z3"),
    Z4("Z4"),
    Z5("Z5");

    companion object {
        fun fromWire(value: String?): HrZoneId = entries.firstOrNull { it.wire == value } ?: Z1
    }
}

enum class ActivitySource(val wire: String) {
    MANUAL("manual"),
    GPX("gpx"),
    TCX("tcx"),
    FIT("fit"),
    CSV("csv");

    companion object {
        fun fromWire(value: String?): ActivitySource = entries.firstOrNull { it.wire == value } ?: MANUAL
    }
}

enum class VoivodeshipId(val wire: String) {
    DOLNOSLASKIE("dolnoslaskie"),
    KUJAWSKO_POMORSKIE("kujawsko-pomorskie"),
    LUBELSKIE("lubelskie"),
    LUBUSKIE("lubuskie"),
    LODZKIE("lodzkie"),
    MALOPOLSKIE("malopolskie"),
    MAZOWIECKIE("mazowieckie"),
    OPOLSKIE("opolskie"),
    PODKARPACKIE("podkarpackie"),
    PODLASKIE("podlaskie"),
    POMORSKIE("pomorskie"),
    SLASKIE("slaskie"),
    SWIETOKRZYSKIE("swietokrzyskie"),
    WARMINSKO_MAZURSKIE("warminsko-mazurskie"),
    WIELKOPOLSKIE("wielkopolskie"),
    ZACHODNIOPOMORSKIE("zachodniopomorskie");

    companion object {
        fun fromWire(value: String?): VoivodeshipId? = entries.firstOrNull { it.wire == value }
    }
}

enum class RegionalAlertSeverity(val rank: Int, val labelPl: String) {
    INFO(1, "Komunikat RSO"),
    LOW(2, "Ostrzeżenie 1°"),
    MEDIUM(3, "Ostrzeżenie 2°"),
    HIGH(4, "Alarm / 3°")
}

enum class RegionalAlertCategory(val labelPl: String) {
    METEO("Meteorologiczne"),
    HYDRO("Hydrologiczne"),
    AIR("Jakość powietrza"),
    ROAD("Drogowe"),
    GENERAL("Ogólne / Bezpieczeństwo"),
    WATER("Woda pitna"),
    SECURITY("Bezpieczeństwo (RCB)")
}

enum class NotificationCategory(val wire: String, val labelPl: String) {
    ALERT("alert", "Alerty"),
    WORKOUT("workout", "Trening"),
    GEAR("gear", "Sprzęt"),
    SYSTEM("system", "System"),
    AI("ai", "Wskazówki");

    companion object {
        fun fromWire(value: String?): NotificationCategory = entries.firstOrNull { it.wire == value } ?: SYSTEM
    }
}

enum class NotificationSeverity(val wire: String) {
    INFO("info"),
    SUCCESS("success"),
    WARN("warn"),
    DANGER("danger");

    companion object {
        fun fromWire(value: String?): NotificationSeverity = entries.firstOrNull { it.wire == value } ?: INFO
    }
}

enum class PlanSurface(val wire: String, val labelPl: String) {
    ROAD("road", "Asfalt"),
    TRAIL("trail", "Trail / Góry"),
    MIXED("mixed", "Teren mieszany");

    companion object {
        fun fromWire(value: String?): PlanSurface = entries.firstOrNull { it.wire == value } ?: ROAD
    }
}

enum class PlanGoalType(val wire: String, val labelPl: String) {
    RACE("race", "Start / Dystans"),
    BASE("base", "Budowa bazy tlenowej"),
    RECOVERY("recovery", "Regeneracja"),
    DETRAINING("detraining", "Roztrenowanie"),
    ILLNESS_RETURN("illness_return", "Powrót po chorobie"),
    INJURY_RETURN("injury_return", "Powrót po kontuzji");

    companion object {
        fun fromWire(value: String?): PlanGoalType = entries.firstOrNull { it.wire == value } ?: RACE
    }
}

@JsonClass(generateAdapter = true)
data class CustomHrZone(
    val id: String,
    val hrMin: Int,
    val hrMax: Int
)

@JsonClass(generateAdapter = true)
data class RunnerProfile(
    val name: String = "",
    val gender: String = "M",
    val weight: Double = 75.0,
    val height: Double = 180.0,
    val hrRest: Int = 55,
    val hrMax: Int = 185,
    val easyPace: String = "05:30",
    val customHrZones: List<CustomHrZone>? = null
)

@JsonClass(generateAdapter = true)
data class RunnerRecords(
    val d1k: String = "",
    val d3k: String = "",
    val d5k: String = "",
    val d10k: String = "",
    val d21k: String = "",
    val d42k: String = ""
)

@JsonClass(generateAdapter = true)
data class RunnerShoe(
    val id: String,
    val name: String,
    val surface: String = "Asfalt",
    val initialKm: Double = 0.0,
    val maxKm: Int = 800,
    val retired: Boolean = false
)

@JsonClass(generateAdapter = true)
data class RunnerRace(
    val id: String,
    val name: String,
    val date: String,
    val distKm: Double = 10.0,
    val type: String = "asfalt",
    val paid: Boolean = false,
    val target: String = ""
)

@JsonClass(generateAdapter = true)
data class LapSplit(
    val kmMarker: Double,
    val sec: Int,
    val paceSec: Int,
    val avgHr: Int? = null,
    val elevationGain: Int? = null,
    val elevationLoss: Int? = null
)

@JsonClass(generateAdapter = true)
data class TrackPoint(
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val hr: Int? = null,
    val timeMs: Long? = null,
    val distKm: Double? = null
)

@JsonClass(generateAdapter = true)
data class HrSample(
    val sec: Int,
    val km: Double? = null,
    val hr: Int,
    val ele: Double? = null
)

@JsonClass(generateAdapter = true)
data class RunnerRun(
    val id: String,
    val km: Double,
    val timeStr: String,
    val sec: Int,
    val paceSec: Int,
    val date: String,
    val type: String = "easy",
    val shoeId: String = "",
    val title: String? = null,
    val rpe: Int? = null,
    val notes: String? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val elevGainM: Int? = null,
    val avgCadence: Int? = null,
    val calories: Int? = null,
    val source: String? = null,
    val importHash: String? = null,
    val splits: List<LapSplit>? = null,
    val trackPoints: List<TrackPoint>? = null,
    val hrSamples: List<HrSample>? = null
) {
    val runType: RunType get() = RunType.fromWire(type)
    val activitySource: ActivitySource get() = ActivitySource.fromWire(source)
}

data class ParsedActivityCandidate(
    val tempId: String,
    val fileName: String,
    val title: String,
    val date: String,
    val km: Double,
    val timeStr: String,
    val sec: Int,
    val paceSec: Int,
    val type: RunType,
    val sportRaw: String? = null,
    val isRunningSport: Boolean = true,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val elevGainM: Int? = null,
    val avgCadence: Int? = null,
    val calories: Int? = null,
    val source: ActivitySource,
    val importHash: String,
    val isDuplicate: Boolean = false,
    val splits: List<LapSplit>? = null,
    val trackPoints: List<TrackPoint>? = null,
    val hrSamples: List<HrSample>? = null
)

@JsonClass(generateAdapter = true)
data class PlannedWorkout(
    val id: String,
    val dayLabel: String,
    val date: String? = null,
    val title: String,
    val detail: String,
    val zoneTag: String,
    val targetKm: Double? = null,
    val targetElevM: Int? = null,
    val completed: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PlannedWeek(
    val weekNumber: Int,
    val phaseName: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val isRecoveryWeek: Boolean = false,
    val totalKm: Double = 0.0,
    val totalElevM: Int? = null,
    val workouts: List<PlannedWorkout> = emptyList()
)

@JsonClass(generateAdapter = true)
data class LocalTrainingPlan(
    val id: String,
    val createdAt: String,
    val startDate: String? = null,
    val goalType: String? = "race",
    val surface: String = "road",
    val distanceKm: Double = 10.0,
    val distanceLabel: String = "10 km",
    val weeksCount: Int = 8,
    val daysPerWeek: Int = 4,
    val targetTimeStr: String = "",
    val targetPaceLabel: String = "",
    val targetElevationM: Int? = null,
    val assessmentSummary: String = "",
    val gearAdvice: String = "",
    val weeks: List<PlannedWeek> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DashboardOrderConfig(
    val sections: List<String>? = null,
    val sportWidgets: List<String> = emptyList(),
    val weatherMainWidgets: List<String> = emptyList(),
    val weatherTelemetryWidgets: List<String> = emptyList(),
    val warningsWidgets: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class StickyBackup(
    val text: String = "",
    val color: String = "yellow"
)

@JsonClass(generateAdapter = true)
data class PreferencesBackup(
    val theme: String? = null,
    val iconSet: String? = null,
    val layout: String? = null,
    val surfaceStyle: String? = null,
    val mobileView: String? = null,
    val startSection: String? = null,
    val textScale: String? = null,
    val bgAnim: String? = null,
    val lastCity: String? = null,
    val orderConfig: DashboardOrderConfig? = null
)

@JsonClass(generateAdapter = true)
data class BackupData(
    val profile: RunnerProfile? = null,
    val records: RunnerRecords? = null,
    val shoes: List<RunnerShoe>? = null,
    val races: List<RunnerRace>? = null,
    val runs: List<RunnerRun>? = null,
    val trainingPlans: List<LocalTrainingPlan>? = null,
    val baseKm: Map<String, Double>? = null,
    val sticky: StickyBackup? = null,
    val preferences: PreferencesBackup? = null
)

@JsonClass(generateAdapter = true)
data class BackupPayload(
    val app: String = "MeteoRun",
    val version: Int = 2,
    val exportedAt: String = "",
    val data: BackupData = BackupData()
)

data class WeatherCondition(
    val code: Int,
    val text: String,
    val icon: String = ""
)

data class WeatherAirQuality(
    val pm25: Double? = null,
    val pm10: Double? = null,
    val usEpaIndex: Int? = null
)

data class WeatherHour(
    val time: String,
    val tempC: Double,
    val feelslikeC: Double,
    val windKph: Double,
    val windDegree: Int? = null,
    val gustKph: Double? = null,
    val pressureMb: Double? = null,
    val precipMm: Double,
    val chanceOfRain: Int? = null,
    val humidity: Int,
    val dewpointC: Double? = null,
    val isDay: Int,
    val condition: WeatherCondition
)

data class WeatherAstro(
    val sunrise: String,
    val sunset: String,
    val moonPhase: String = "Waxing Crescent"
)

data class WeatherDaySummary(
    val maxtempC: Double,
    val mintempC: Double,
    val maxwindKph: Double,
    val totalprecipMm: Double,
    val dailyChanceOfRain: Int? = null,
    val condition: WeatherCondition
)

data class WeatherForecastDay(
    val date: String,
    val day: WeatherDaySummary,
    val astro: WeatherAstro,
    val hour: List<WeatherHour> = emptyList()
)

data class WeatherAlert(
    val headline: String? = null,
    val event: String? = null,
    val severity: String? = null,
    val areas: String? = null,
    val area: String? = null,
    val desc: String? = null,
    val note: String? = null,
    val instruction: String? = null,
    val effective: String? = null,
    val expires: String? = null
)

data class WeatherLocation(
    val name: String,
    val region: String = "",
    val country: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val tzId: String = "Europe/Warsaw",
    val localtime: String? = null,
    val county: String = "",
    val terytPowiat: String = ""
)

data class WeatherCurrent(
    val tempC: Double,
    val feelslikeC: Double,
    val windKph: Double,
    val windDegree: Int? = null,
    val gustKph: Double? = null,
    val pressureMb: Double,
    val precipMm: Double,
    val humidity: Int,
    val cloud: Int? = null,
    val visKm: Double? = null,
    val dewpointC: Double? = null,
    val uv: Double,
    val isDay: Int,
    val condition: WeatherCondition,
    val airQuality: WeatherAirQuality? = null
)

data class WeatherApiResponse(
    val location: WeatherLocation,
    val current: WeatherCurrent,
    val forecastDays: List<WeatherForecastDay>,
    val alerts: List<WeatherAlert> = emptyList(),
    val sourceLabel: String = "",
    val providerNotice: String? = null
)

data class WeatherProviderOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val requiresKey: Boolean = false
)

data class CitySuggestion(
    val id: String,
    val name: String,
    val admin1: String? = null,
    val country: String? = null,
    val lat: Double,
    val lon: Double,
    val population: Long? = null,
    val admin2: String? = null,
    val timezone: String? = null
)

data class RegionalAlert(
    val id: String,
    val source: String,
    val category: RegionalAlertCategory,
    val title: String,
    val shortcut: String,
    val content: String,
    val severity: RegionalAlertSeverity,
    val degree: Int? = null,
    val isRsoAlarm: Boolean = false,
    val provinces: List<VoivodeshipId>,
    val validFrom: String,
    val validTo: String,
    val probability: String? = null,
    val office: String? = null,
    val riverName: String? = null,
    val locationName: String? = null,
    val terytPowiats: List<String> = emptyList(),
    val powiatNames: List<String> = emptyList()
)

data class RegionalWarningsState(
    val alerts: List<RegionalAlert> = emptyList(),
    val notices: List<RegionalAlert> = emptyList(),
    val loading: Boolean = true,
    val fetchedAt: String? = null,
    val rsoLoaded: Boolean = false,
    val imgwLoaded: Boolean = false,
    val error: String? = null
)

data class AppNotification(
    val id: String,
    val category: NotificationCategory,
    val title: String,
    val message: String,
    val createdAt: String,
    val read: Boolean = false,
    val severity: NotificationSeverity = NotificationSeverity.INFO,
    val targetTab: MobileTabId? = null
)

data class ConvectiveStormTelemetry(
    val loaded: Boolean = false,
    val isStormNow: Boolean = false,
    val hasWmoStorm24h: Boolean = false,
    val hasUnlockedConvection24h: Boolean = false,
    val stormProbabilityScore: Int = 0,
    val currentWmoCode: Int? = null,
    val currentCape: Int = 0,
    val maxCape24h: Int = 0,
    val cinAtPeak: Int? = null,
    val liftedIndexBest: Double? = null,
    val maxLpi24h: Double? = null,
    val maxShowers24h: Double = 0.0,
    val dewPointNow: Double? = null,
    val windGustsNow: Int? = null,
    val maxGusts24h: Int = 0,
    val precipNowMm: Double = 0.0,
    val nextStormTimeIso: String? = null,
    val isCapped: Boolean = false,
    val isLowCapeDynamic: Boolean = false,
    val convectiveRisk: String = "low",
    val verdictSummary: String = ""
)
