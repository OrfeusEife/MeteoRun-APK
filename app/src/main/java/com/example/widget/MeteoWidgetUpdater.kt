package com.example.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object MeteoWidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        runCatching {
            MeteoWeatherWidget().updateAll(context)
        }
        runCatching {
            MeteoRunnerWidget().updateAll(context)
        }
        runCatching { MeteoAirWidget().updateAll(context) }
        runCatching { MeteoMiniWidget().updateAll(context) }
        runCatching { MeteoRunWindowWidget().updateAll(context) }
        runCatching { MeteoRunWeekWidget().updateAll(context) }
    }
}
