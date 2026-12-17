package com.example.data.network

import com.example.model.DashboardOrderConfig
import com.example.model.LayoutMode
import com.example.model.MainSectionId
import com.example.model.SportWidgetId
import com.example.model.WarningsWidgetId
import com.example.model.WeatherMainWidgetId
import com.example.model.WeatherTelemetryWidgetId

object LayoutOrder {
    val DEFAULT_SECTION_ORDER_BY_LAYOUT: Map<LayoutMode, List<MainSectionId>> = mapOf(
        LayoutMode.CLASSIC to listOf(MainSectionId.SPORT, MainSectionId.WEATHER, MainSectionId.WARNINGS),
        LayoutMode.WEATHER_FIRST to listOf(MainSectionId.WEATHER, MainSectionId.WARNINGS, MainSectionId.SPORT),
        LayoutMode.SIDEBAR_LEFT to listOf(MainSectionId.WARNINGS, MainSectionId.WEATHER, MainSectionId.SPORT),
        LayoutMode.STACKED to listOf(MainSectionId.WEATHER, MainSectionId.SPORT, MainSectionId.WARNINGS),
        LayoutMode.COMPACT to listOf(MainSectionId.WEATHER, MainSectionId.WARNINGS, MainSectionId.SPORT)
    )

    val DEFAULT_SPORT_WIDGET_ORDER: List<SportWidgetId> = listOf(
        SportWidgetId.PACE,
        SportWidgetId.HYDRATION,
        SportWidgetId.GEAR,
        SportWidgetId.MILEAGE,
        SportWidgetId.TRAINING_PLANS,
        SportWidgetId.ANALYSIS,
        SportWidgetId.BESTS,
        SportWidgetId.RACES_NOTES,
        SportWidgetId.SHOES,
        SportWidgetId.PREDICTOR,
        SportWidgetId.HR_ZONES
    )

    val DEFAULT_WEATHER_MAIN_ORDER: List<WeatherMainWidgetId> = listOf(
        WeatherMainWidgetId.HERO,
        WeatherMainWidgetId.HOURLY,
        WeatherMainWidgetId.DAILY,
        WeatherMainWidgetId.TELEMETRY_GRID
    )

    val DEFAULT_WEATHER_TELEMETRY_ORDER: List<WeatherTelemetryWidgetId> = listOf(
        WeatherTelemetryWidgetId.WIND_ROSE,
        WeatherTelemetryWidgetId.PRESSURE,
        WeatherTelemetryWidgetId.DAY_LENGTH,
        WeatherTelemetryWidgetId.AIR_QUALITY,
        WeatherTelemetryWidgetId.MOON,
        WeatherTelemetryWidgetId.UV,
        WeatherTelemetryWidgetId.VISIBILITY,
        WeatherTelemetryWidgetId.TEMP_CHART,
        WeatherTelemetryWidgetId.PRECIP_CHART
    )

    val DEFAULT_WARNINGS_WIDGET_ORDER: List<WarningsWidgetId> = listOf(
        WarningsWidgetId.RSO_MAP,
        WarningsWidgetId.METEO_ALERTS,
        WarningsWidgetId.AIR_QUALITY,
        WarningsWidgetId.MODEL_HINTS
    )

    val DEFAULT_ORDER_CONFIG = DashboardOrderConfig(
        sections = null,
        sportWidgets = DEFAULT_SPORT_WIDGET_ORDER.map { it.wire },
        weatherMainWidgets = DEFAULT_WEATHER_MAIN_ORDER.map { it.wire },
        weatherTelemetryWidgets = DEFAULT_WEATHER_TELEMETRY_ORDER.map { it.wire },
        warningsWidgets = DEFAULT_WARNINGS_WIDGET_ORDER.map { it.wire }
    )

    private fun mergeWireOrder(saved: List<String>?, defaults: List<String>): List<String> {
        if (saved == null) return defaults
        val valid = defaults.toSet()
        val deduped = saved.filter { it in valid }.distinct().toMutableList()
        for (def in defaults) {
            if (def !in deduped) deduped.add(def)
        }
        return deduped
    }

    fun normalizeOrderConfig(raw: DashboardOrderConfig?): DashboardOrderConfig {
        if (raw == null) return DEFAULT_ORDER_CONFIG
        val allSections = MainSectionId.entries.map { it.wire }
        val sections = if (!raw.sections.isNullOrEmpty()) mergeWireOrder(raw.sections, allSections) else null
        return DashboardOrderConfig(
            sections = sections,
            sportWidgets = mergeWireOrder(raw.sportWidgets, DEFAULT_SPORT_WIDGET_ORDER.map { it.wire }),
            weatherMainWidgets = mergeWireOrder(raw.weatherMainWidgets, DEFAULT_WEATHER_MAIN_ORDER.map { it.wire }),
            weatherTelemetryWidgets = mergeWireOrder(raw.weatherTelemetryWidgets, DEFAULT_WEATHER_TELEMETRY_ORDER.map { it.wire }),
            warningsWidgets = mergeWireOrder(raw.warningsWidgets, DEFAULT_WARNINGS_WIDGET_ORDER.map { it.wire })
        )
    }

    fun <T> moveItem(list: List<T>, index: Int, direction: Int): List<T> {
        val target = index + direction
        if (index !in list.indices || target !in list.indices) return list
        val next = list.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        return next
    }
}
