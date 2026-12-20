package com.example.data.local

import android.content.Context
import com.example.model.ConvectiveStormTelemetry
import com.example.model.RegionalAlert
import com.example.model.WeatherApiResponse
import java.io.File
import java.util.Locale

data class CachedWeatherRecord(
    val weather: WeatherApiResponse,
    val stormTelemetry: ConvectiveStormTelemetry? = null,
    val fetchedAtMs: Long = 0L,
    val provider: String = "open_meteo",
    val queryKey: String = ""
)

data class CachedRsoRecord(
    val alerts: List<RegionalAlert> = emptyList(),
    val fetchedAtMs: Long = 0L,
    val rsoLoaded: Boolean = false,
    val imgwLoaded: Boolean = false,
    val notices: List<RegionalAlert> = emptyList()
)

object WeatherCacheStore {

    private const val WEATHER_CACHE_FILE = "meteorun_weather_cache_v1.json"
    private const val RSO_CACHE_FILE = "meteorun_rso_cache_v1.json"

    private val ioLock = Any()

    @Volatile
    private var memWeatherRecord: CachedWeatherRecord? = null

    @Volatile
    private var memWeatherStamp: Pair<Long, Long> = -1L to -1L

    private val weatherAdapter by lazy {
        BackupManager.moshi.adapter(CachedWeatherRecord::class.java)
    }

    private val rsoAdapter by lazy {
        BackupManager.moshi.adapter(CachedRsoRecord::class.java)
    }

    fun isFresh(
        fetchedAtMs: Long,
        intervalMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (fetchedAtMs <= 0L || nowMs < fetchedAtMs) return false
        val ttlMs = intervalMinutes.coerceAtLeast(15) * 60_000L
        return (nowMs - fetchedAtMs) < ttlMs
    }

    fun matchesTarget(
        record: CachedWeatherRecord,
        provider: String,
        lastCity: String,
        lastCoords: String
    ): Boolean {
        val normProvider = provider.trim().lowercase(Locale.ROOT).ifBlank { "open_meteo" }
        val recProvider = record.provider.trim().lowercase(Locale.ROOT).ifBlank { "open_meteo" }
        if (recProvider != normProvider) return false

        val cleanCity = lastCity.trim()
        val cleanCoords = lastCoords.trim()
        if (cleanCity.isBlank() && cleanCoords.isBlank()) return true

        if (cleanCoords.isNotBlank() && record.queryKey.trim().equals(cleanCoords, ignoreCase = true)) {
            return true
        }
        if (cleanCity.isNotBlank()) {
            if (record.queryKey.trim().equals(cleanCity, ignoreCase = true)) return true
            if (record.weather.location.name.trim().equals(cleanCity, ignoreCase = true)) return true
        }
        return false
    }

    fun readWeather(context: Context): CachedWeatherRecord? {
        synchronized(ioLock) {
            val file = File(context.applicationContext.filesDir, WEATHER_CACHE_FILE)
            if (!file.exists()) {
                memWeatherRecord = null
                memWeatherStamp = -1L to -1L
                return null
            }
            val stamp = file.lastModified() to file.length()
            val cached = memWeatherRecord
            if (cached != null && stamp == memWeatherStamp) {
                return cached
            }
            val parsed = runCatching {
                val json = file.readText(Charsets.UTF_8)
                weatherAdapter.fromJson(json)
            }.getOrNull()
            memWeatherRecord = parsed
            memWeatherStamp = stamp
            return parsed
        }
    }

    fun saveWeather(
        context: Context,
        weather: WeatherApiResponse,
        stormTelemetry: ConvectiveStormTelemetry? = null,
        fetchedAtMs: Long = System.currentTimeMillis(),
        provider: String,
        queryKey: String
    ) {
        synchronized(ioLock) {
            runCatching {
                val record = CachedWeatherRecord(
                    weather = weather,
                    stormTelemetry = stormTelemetry,
                    fetchedAtMs = fetchedAtMs,
                    provider = provider.trim().lowercase(Locale.ROOT).ifBlank { "open_meteo" },
                    queryKey = queryKey.trim()
                )
                val dir = context.applicationContext.filesDir
                val target = File(dir, WEATHER_CACHE_FILE)
                val tmp = File(dir, "$WEATHER_CACHE_FILE.tmp")
                tmp.writeText(weatherAdapter.toJson(record), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                }
                memWeatherRecord = record
                memWeatherStamp = target.lastModified() to target.length()
            }
        }
    }

    fun updateWeatherStormTelemetry(
        context: Context,
        stormTelemetry: ConvectiveStormTelemetry?
    ) {
        if (stormTelemetry == null) return
        synchronized(ioLock) {
            val existing = readWeather(context) ?: return
            saveWeather(
                context = context,
                weather = existing.weather,
                stormTelemetry = stormTelemetry,
                fetchedAtMs = existing.fetchedAtMs,
                provider = existing.provider,
                queryKey = existing.queryKey
            )
        }
    }

    fun readRso(context: Context): CachedRsoRecord? {
        synchronized(ioLock) {
            val file = File(context.applicationContext.filesDir, RSO_CACHE_FILE)
            if (!file.exists()) return null
            return runCatching {
                val json = file.readText(Charsets.UTF_8)
                rsoAdapter.fromJson(json)
            }.getOrNull()
        }
    }

    fun saveRso(
        context: Context,
        alerts: List<RegionalAlert>,
        fetchedAtMs: Long = System.currentTimeMillis(),
        rsoLoaded: Boolean = false,
        imgwLoaded: Boolean = false,
        notices: List<RegionalAlert> = emptyList()
    ) {
        synchronized(ioLock) {
            runCatching {
                val record = CachedRsoRecord(
                    alerts = alerts,
                    fetchedAtMs = fetchedAtMs,
                    rsoLoaded = rsoLoaded,
                    imgwLoaded = imgwLoaded,
                    notices = notices
                )
                val dir = context.applicationContext.filesDir
                val target = File(dir, RSO_CACHE_FILE)
                val tmp = File(dir, "$RSO_CACHE_FILE.tmp")
                tmp.writeText(rsoAdapter.toJson(record), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }
}
