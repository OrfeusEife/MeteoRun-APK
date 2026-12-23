package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferencesState
import com.example.data.local.WeatherCacheStore
import com.example.model.MobileTabId
import com.example.ui.components.loadWeatherIconBitmap
import com.example.ui.components.peekWeatherIconBitmap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

private data class HourlyWidgetData(
    val city: String,
    val bgRes: Int,
    val hours: List<WidgetHourlySlot>,
    val rsoLevel: Int,
    val rsoDot: Color,
    val rsoBadge: String
)

private suspend fun loadHourlyWidgetData(
    context: Context,
    prefs: UserPreferencesState,
    loadBitmaps: Boolean
): HourlyWidgetData {
    val cached = WeatherCacheStore.readWeather(context)
        ?.takeIf { WeatherCacheStore.matchesTarget(it, prefs.weatherProvider, prefs.lastCity, prefs.lastCoords) }
        ?.weather
    val rawHours = WidgetHourlyHelper.extractUpcomingHours(
        weather = cached,
        nowMs = System.currentTimeMillis(),
        maxHours = 6
    )
    val iconMode = prefs.iconMode
    val hours = if (!loadBitmaps) {
        rawHours.map { slot ->
            slot.copy(
                iconBitmap = peekWeatherIconBitmap(iconMode, slot.code, slot.isDay, slot.condText, slot.cdnUrl, 72)
            )
        }
    } else {
        coroutineScope {
            val bitmaps = rawHours.map { slot ->
                async {
                    loadWeatherIconBitmap(context, iconMode, slot.code, slot.isDay, slot.condText, slot.cdnUrl, 72)
                }
            }.awaitAll()
            rawHours.mapIndexed { idx, slot ->
                slot.copy(iconBitmap = bitmaps[idx] ?: slot.iconBitmap)
            }
        }
    }
    val rsoLevel = prefs.lastWeatherRsoLevel
    return HourlyWidgetData(
        city = prefs.lastCity.ifBlank { "Warszawa" },
        bgRes = WidgetBackgroundMapper.drawableForOpacity(prefs.widgetOpacityPercent.coerceIn(0, 100)),
        hours = hours,
        rsoLevel = rsoLevel,
        rsoDot = WidgetAlertHelper.dotColorForLevel(rsoLevel),
        rsoBadge = WidgetAlertHelper.formatBadge(rsoLevel, prefs.lastWeatherRsoUpcoming)
    )
}

/** Kompaktowy widget z prognozą na najbliższe godziny (domyślnie 4×1, skalowalny od 2×1). */
internal class MeteoHourlyWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PreferencesRepository(context)
        val initial = loadHourlyWidgetData(context, repo.preferencesFlow.first(), loadBitmaps = false)
        var isFirst = true
        val flow = repo.preferencesFlow
            .distinctUntilChanged(::sameWidgetRelevantPrefs)
            .flatMapLatest { prefs ->
                flow {
                    val fast = if (isFirst) {
                        isFirst = false
                        initial
                    } else {
                        loadHourlyWidgetData(context, prefs, loadBitmaps = false)
                    }
                    emit(fast)
                    val missingIcon = fast.hours.any { it.iconBitmap == null }
                    if (missingIcon) {
                        emit(loadHourlyWidgetData(context, prefs, loadBitmaps = true))
                    }
                }
            }
        provideContent {
            val data by flow.collectAsState(initial)
            HourlyWidgetContent(context, data, LocalSize.current)
        }
    }
}

@Composable
private fun HourlyWidgetContent(context: Context, d: HourlyWidgetData, size: DpSize) {
    val maxSlots = when {
        size.width < 165.dp -> 3
        size.width < 225.dp -> 4
        size.width < 300.dp -> 5
        else -> 6
    }
    val visibleHours = d.hours.take(maxSlots)
    val showHeader = size.height >= 80.dp
    val showPrecip = size.height >= 64.dp
    val roomy = size.height >= 108.dp
    val iconDp = when {
        roomy -> 28
        size.height < 64.dp -> 20
        else -> 24
    }
    val dotColor = ColorProvider(d.rsoDot, d.rsoDot)

    GlanceTheme {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(22.dp)
                .background(ImageProvider(d.bgRes))
                .padding(horizontal = if (size.width < 165.dp) 8.dp else 11.dp, vertical = if (showHeader) 8.dp else 6.dp)
                .clickable(actionStartActivity(buildWidgetLaunchIntent(context, MobileTabId.WEATHER))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            if (showHeader) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = if (size.width >= 200.dp) "MeteoRun · ${d.city}" else d.city,
                        style = TextStyle(
                            color = COLOR_BRAND_ACCENT,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    if (d.rsoLevel > 0 || size.width >= 210.dp) {
                        val isRcb = d.rsoLevel == WidgetAlertHelper.LEVEL_RCB
                        val pillMod = if (isRcb) {
                            GlanceModifier
                                .cornerRadius(8.dp)
                                .background(ColorProvider(Color(0x52EF4444), Color(0x52EF4444)))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        } else {
                            GlanceModifier
                                .cornerRadius(0.dp)
                                .background(ColorProvider(Color.Transparent, Color.Transparent))
                                .padding(horizontal = 0.dp, vertical = 0.dp)
                        }
                        Row(modifier = pillMod, verticalAlignment = Alignment.Vertical.CenterVertically) {
                            Box(modifier = GlanceModifier.size(7.dp).background(dotColor).cornerRadius(4.dp)) {}
                            if (size.width >= 210.dp) {
                                Spacer(GlanceModifier.width(4.dp))
                                Text(
                                    text = d.rsoBadge,
                                    style = TextStyle(
                                        color = if (d.rsoLevel > 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                                        fontSize = 9.sp,
                                        fontWeight = if (d.rsoLevel > 0) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(GlanceModifier.width(5.dp))
                    }
                    Box(modifier = GlanceModifier.padding(2.dp).clickable(actionRunCallback<RefreshWidgetAction>())) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_refresh),
                            contentDescription = "Odśwież",
                            modifier = GlanceModifier.size(13.dp)
                        )
                    }
                }
                Spacer(GlanceModifier.height(if (roomy) 6.dp else 4.dp))
            }

            if (visibleHours.isEmpty()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically,
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally
                ) {
                    Text(
                        text = "Brak prognozy godzinowej",
                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 11.sp),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Box(modifier = GlanceModifier.padding(2.dp).clickable(actionRunCallback<RefreshWidgetAction>())) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_refresh),
                            contentDescription = "Odśwież",
                            modifier = GlanceModifier.size(13.dp)
                        )
                    }
                }
            } else {
                val stripContent: @Composable () -> Unit = {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        visibleHours.forEach { slot ->
                            Column(
                                modifier = GlanceModifier.defaultWeight(),
                                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Text(
                                    text = slot.hourLabel,
                                    style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 9.sp),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.height(if (roomy) 3.dp else 1.dp))
                                Image(
                                    provider = if (slot.iconBitmap != null) {
                                        ImageProvider(slot.iconBitmap)
                                    } else {
                                        ImageProvider(slot.iconRes)
                                    },
                                    contentDescription = slot.condText,
                                    modifier = GlanceModifier.size(iconDp.dp)
                                )
                                Spacer(GlanceModifier.height(if (roomy) 2.dp else 1.dp))
                                Text(
                                    text = "${slot.tempC}°",
                                    style = TextStyle(
                                        color = COLOR_TEXT_PRIMARY,
                                        fontSize = if (roomy) 13.sp else 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                                if (showPrecip && slot.precipHint.isNotBlank()) {
                                    Text(
                                        text = slot.precipHint,
                                        style = TextStyle(color = COLOR_BRAND_ACCENT, fontSize = 8.sp),
                                        maxLines = 1
                                    )
                                }
                                if (roomy && slot.windKph > 0) {
                                    Text(
                                        text = "${slot.windKph} km/h",
                                        style = TextStyle(color = COLOR_TEXT_MUTED, fontSize = 8.sp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (roomy) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .cornerRadius(14.dp)
                            .background(COLOR_PILL_BG)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        stripContent()
                    }
                } else {
                    stripContent()
                }
            }
        }
    }
}

class MeteoHourlyWidgetReceiver : MeteoWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = MeteoHourlyWidget()
}
