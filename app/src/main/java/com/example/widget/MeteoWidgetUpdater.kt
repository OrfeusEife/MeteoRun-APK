package com.example.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

object MeteoWidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        coroutineScope {
            launch { runCatching { MeteoWeatherWidget().updateAll(context) } }
            launch { runCatching { MeteoRunnerWidget().updateAll(context) } }
            launch { runCatching { MeteoAirWidget().updateAll(context) } }
            launch { runCatching { MeteoMiniWidget().updateAll(context) } }
            launch { runCatching { MeteoRunWindowWidget().updateAll(context) } }
            launch { runCatching { MeteoRunWeekWidget().updateAll(context) } }
            launch { runCatching { MeteoHourlyWidget().updateAll(context) } }
            launch { runCatching { MeteoDailyWidget().updateAll(context) } }
            launch { runCatching { MeteoSunWidget().updateAll(context) } }
        }
    }
}
