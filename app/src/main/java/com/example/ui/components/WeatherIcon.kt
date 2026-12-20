package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.DecodeUtils
import coil.decode.Decoder
import coil.decode.ImageSource
import coil.decode.SvgDecoder
import coil.decode.isSvg
import coil.fetch.SourceResult
import coil.request.ImageRequest
import coil.request.Options
import coil.request.SuccessResult
import kotlinx.coroutines.withTimeoutOrNull
import com.example.model.IconSetMode
import com.example.model.WeatherConstants
import com.example.ui.theme.LocalMeteoTheme
import okio.Buffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SVG_DIP_REGEX = Regex("""(\d+(?:\.\d+)?)dip\b""")
private val SVG_FILTER_BLOCK_REGEX = Regex("""<filter\b[^>]*>[\s\S]*?</filter>""")
private val SVG_FILTER_ATTR_REGEX = Regex("""\s+filter\s*=\s*["']url\([^"']*\)["']""")

internal fun sanitizeSvgMarkup(rawSvg: String, lightSurface: Boolean = false): String {
    var cleaned = rawSvg
        .replace(SVG_DIP_REGEX, "$1px")
        .replace("fill-rule=\"evenOdd\"", "fill-rule=\"evenodd\"")
        .replace("clip-rule=\"evenOdd\"", "clip-rule=\"evenodd\"")
        .replace(SVG_FILTER_ATTR_REGEX, "")
        .replace(SVG_FILTER_BLOCK_REGEX, "")

    if (lightSurface && cleaned.contains("mr_cloudLight")) {
        cleaned = cleaned
            .replace(
                "<linearGradient id=\"mr_cloudLight\" x1=\"25%\" y1=\"0%\" x2=\"75%\" y2=\"100%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#FFFFFF\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"65%\" stop-color=\"#FFFFFF\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#CBD5E1\" stop-opacity=\"1\" />\n" +
                    "    </linearGradient>",
                "<linearGradient id=\"mr_cloudLight\" x1=\"25%\" y1=\"0%\" x2=\"75%\" y2=\"100%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#E2E8F0\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"55%\" stop-color=\"#CBD5E1\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#94A3B8\" stop-opacity=\"1\" />\n" +
                    "    </linearGradient>"
            )
            .replace(
                "<linearGradient id=\"mr_cloudMid\" x1=\"15%\" y1=\"5%\" x2=\"85%\" y2=\"95%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#CBD5E1\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#64748B\" stop-opacity=\"1\" />\n" +
                    "    </linearGradient>",
                "<linearGradient id=\"mr_cloudMid\" x1=\"15%\" y1=\"5%\" x2=\"85%\" y2=\"95%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#94A3B8\" stop-opacity=\"1\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#475569\" stop-opacity=\"1\" />\n" +
                    "    </linearGradient>"
            )
            .replace(
                "<radialGradient id=\"mr_moonRadial\" cx=\"30%\" cy=\"26%\" r=\"76%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#FFFFFF\" />\n" +
                    "      <stop offset=\"45%\" stop-color=\"#F1F5F9\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#A5B4FC\" />\n" +
                    "    </radialGradient>",
                "<radialGradient id=\"mr_moonRadial\" cx=\"30%\" cy=\"26%\" r=\"76%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#C7D2FE\" />\n" +
                    "      <stop offset=\"45%\" stop-color=\"#818CF8\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#4338CA\" />\n" +
                    "    </radialGradient>"
            )
            .replace(
                "<linearGradient id=\"mr_moonGrad\" x1=\"15%\" y1=\"10%\" x2=\"85%\" y2=\"90%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#F1F5F9\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#A5B4FC\" />\n" +
                    "    </linearGradient>",
                "<linearGradient id=\"mr_moonGrad\" x1=\"15%\" y1=\"10%\" x2=\"85%\" y2=\"90%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#818CF8\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#4338CA\" />\n" +
                    "    </linearGradient>"
            )
            .replace(
                "<linearGradient id=\"mr_sunGrad\" x1=\"20%\" y1=\"10%\" x2=\"85%\" y2=\"90%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#FCD34D\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#FB923C\" />\n" +
                    "    </linearGradient>",
                "<linearGradient id=\"mr_sunGrad\" x1=\"20%\" y1=\"10%\" x2=\"85%\" y2=\"90%\">\n" +
                    "      <stop offset=\"0%\" stop-color=\"#FBBF24\" />\n" +
                    "      <stop offset=\"100%\" stop-color=\"#EA580C\" />\n" +
                    "    </linearGradient>"
            )
            .replace("stroke=\"rgba(255,255,255,0.65)\" stroke-width=\"1.5\"", "stroke=\"#64748B\" stroke-opacity=\"0.75\" stroke-width=\"2.2\"")
            .replace("stroke=\"rgba(255,255,255,0.65)\"", "stroke=\"#64748B\" stroke-opacity=\"0.75\"")
            .replace("fill=\"#FCD34D\" fill-opacity=\"0.16\"", "fill=\"#F59E0B\" fill-opacity=\"0.24\"")
            .replace("fill=\"#F1F5F9\"", "fill=\"#6366F1\"")
            .replace("fill=\"#A5B4FC\"", "fill=\"#312E81\"")
            .replace("fill=\"#7DD3FC\"", "fill=\"#0284C7\"")
            .replace("stroke=\"#7DD3FC\"", "stroke=\"#0284C7\"")
            .replace("stroke=\"#FFFFFF\"", "stroke=\"#0284C7\"")
            .replace("fill=\"#94A3B8\"", "fill=\"#475569\"")
            .replace("stroke=\"#94A3B8\"", "stroke=\"#475569\"")
    }

    return cleaned
}

private class SanitizingSvgDecoderFactory(
    private val context: Context,
    private val lightSurface: Boolean
) : Decoder.Factory {
    private val delegate = SvgDecoder.Factory()

    override fun create(
        result: SourceResult,
        options: Options,
        imageLoader: ImageLoader
    ): Decoder? {
        val isSvgStream = result.mimeType == "image/svg+xml" ||
            DecodeUtils.isSvg(result.source.source())
        if (!isSvgStream) return null

        val rawText = result.source.source().peek().readUtf8()
        val sanitized = sanitizeSvgMarkup(rawText, lightSurface = lightSurface)
        val buffer = Buffer().writeUtf8(sanitized)
        val rewrittenResult = SourceResult(
            source = ImageSource(source = buffer, context = context),
            mimeType = "image/svg+xml",
            dataSource = result.dataSource
        )
        return delegate.create(rewrittenResult, options, imageLoader)
    }
}

private object MeteoWeatherImageLoader {
    @Volatile
    private var darkInstance: ImageLoader? = null

    @Volatile
    private var lightInstance: ImageLoader? = null

    fun get(context: Context, lightSurface: Boolean = false): ImageLoader {
        return if (lightSurface) {
            lightInstance ?: synchronized(this) {
                lightInstance ?: ImageLoader.Builder(context.applicationContext)
                    .components {
                        add(SanitizingSvgDecoderFactory(context.applicationContext, lightSurface = true))
                    }
                    .crossfade(true)
                    .build()
                    .also { lightInstance = it }
            }
        } else {
            darkInstance ?: synchronized(this) {
                darkInstance ?: ImageLoader.Builder(context.applicationContext)
                    .components {
                        add(SanitizingSvgDecoderFactory(context.applicationContext, lightSurface = false))
                    }
                    .crossfade(true)
                    .build()
                    .also { darkInstance = it }
            }
        }
    }
}

private fun isFogOrSmogText(text: String): Boolean {
    val tl = text.lowercase()
    return tl.contains("zadymien") ||
        tl.contains("smoke") ||
        tl.contains("haze") ||
        tl.contains("smog") ||
        tl.contains("mgł") ||
        tl.contains("fog")
}

fun resolveLocalWeatherIconAssetUrl(
    code: Int,
    isDay: Boolean,
    text: String = ""
): String {
    val sub = if (isDay) "day" else "night"
    val file = if (isFogOrSmogText(text)) {
        "248.svg"
    } else {
        val pair = WeatherConstants.LOCAL_WEATHER_ICONS[code]
            ?: WeatherConstants.LOCAL_WEATHER_ICONS[1000]!!
        if (isDay) pair.day else pair.night
    }
    return "file:///android_asset/weather-icons/$sub/$file"
}

fun resolveExternalWeatherIconUrl(
    mode: IconSetMode,
    code: Int,
    isDay: Boolean,
    text: String = "",
    cdnUrl: String = ""
): String? {
    val isFogOrSmog = isFogOrSmogText(text)

    return when (mode) {
        IconSetMode.LOCAL -> null

        IconSetMode.GOOGLE -> {
            val file = if (isFogOrSmog) {
                "haze_fog_dust_smoke.svg"
            } else {
                val pair = WeatherConstants.GOOGLE_WEATHER_ICONS[code]
                    ?: WeatherConstants.GOOGLE_WEATHER_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/gh/bignutty/google-weather-icons@main/icons/weather/flat/$file"
        }

        IconSetMode.METEOCONS -> {
            val file = if (isFogOrSmog) {
                if (isDay) "fog-day.svg" else "fog-night.svg"
            } else {
                val pair = WeatherConstants.METEOCONS_ICONS[code]
                    ?: WeatherConstants.METEOCONS_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/npm/@bybas/weather-icons@2.0.0/production/fill/all/$file"
        }

        IconSetMode.METEOCONS_LINE -> {
            val file = if (isFogOrSmog) {
                if (isDay) "fog-day.svg" else "fog-night.svg"
            } else {
                val pair = WeatherConstants.METEOCONS_ICONS[code]
                    ?: WeatherConstants.METEOCONS_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/npm/@bybas/weather-icons@2.0.0/production/line/all/$file"
        }

        IconSetMode.YRNO -> {
            val file = if (isFogOrSmog) {
                "fog.png"
            } else {
                val pair = WeatherConstants.YRNO_ICONS[code]
                    ?: WeatherConstants.YRNO_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/gh/metno/weathericons@main/weather/png/$file"
        }

        IconSetMode.TOMORROW -> {
            val file = if (isFogOrSmog) {
                "20000_fog_large@2x.png"
            } else {
                val pair = WeatherConstants.TOMORROW_ICONS[code]
                    ?: WeatherConstants.TOMORROW_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/gh/Tomorrow-IO-API/tomorrow-weather-codes@master/V2_icons/large/png/$file"
        }

        IconSetMode.MAKIN -> {
            val file = if (isFogOrSmog) {
                if (isDay) "fog-day.svg" else "fog-night.svg"
            } else {
                val pair = WeatherConstants.MAKIN_ICONS[code]
                    ?: WeatherConstants.MAKIN_ICONS[1000]!!
                if (isDay) pair.day else pair.night
            }
            "https://cdn.jsdelivr.net/gh/Makin-Things/weather-icons@master/animated/$file"
        }

        IconSetMode.API -> {
            if (cdnUrl.isNotBlank()) {
                val base = if (cdnUrl.startsWith("//")) "https:$cdnUrl" else cdnUrl
                base.replace("/64x64/", "/128x128/")
            } else {
                val num = WeatherConstants.WEATHER_PNG_CODE_MAP[code] ?: "113"
                val sub = if (isDay) "day" else "night"
                "https://cdn.weatherapi.com/weather/128x128/$sub/$num.png"
            }
        }
    }
}

fun resolveWeatherIconPrimaryUrl(
    mode: IconSetMode,
    code: Int,
    isDay: Boolean,
    text: String = "",
    cdnUrl: String = ""
): String {
    return resolveExternalWeatherIconUrl(mode, code, isDay, text, cdnUrl)
        ?: resolveLocalWeatherIconAssetUrl(code, isDay, text)
}

private val widgetIconBitmapCache = android.util.LruCache<String, Bitmap>(36)

private fun widgetIconCacheKey(mode: IconSetMode, code: Int, isDay: Boolean, text: String, cdnUrl: String, sizePx: Int): String =
    "${mode.wire}|$code|$isDay|${isFogOrSmogText(text)}|$cdnUrl|$sizePx"

fun peekWeatherIconBitmap(
    mode: IconSetMode,
    code: Int,
    isDay: Boolean,
    text: String,
    cdnUrl: String,
    sizePx: Int
): Bitmap? {
    val key = widgetIconCacheKey(mode, code, isDay, text, cdnUrl, sizePx)
    return synchronized(widgetIconBitmapCache) {
        widgetIconBitmapCache.get(key)?.takeUnless { it.isRecycled }
    }
}

/**
 * Wczytuje tę samą ikonę, którą aplikacja pokazuje dla wybranego zestawu (IconSetMode),
 * jako bitmapę dla widżetu. Gdy zestaw zewnętrzny jest niedostępny, użyje ikon lokalnych.
 * Zwraca null, jeśli nic nie udało się wczytać (widżet użyje wtedy ikony zapasowej).
 */
suspend fun loadWeatherIconBitmap(
    context: Context,
    mode: IconSetMode,
    code: Int,
    isDay: Boolean,
    text: String,
    cdnUrl: String,
    sizePx: Int,
    timeoutMs: Long = 1_800L
): Bitmap? {
    val cacheKey = widgetIconCacheKey(mode, code, isDay, text, cdnUrl, sizePx)
    synchronized(widgetIconBitmapCache) {
        widgetIconBitmapCache.get(cacheKey)?.takeUnless { it.isRecycled }?.let { return it }
    }
    val loader = MeteoWeatherImageLoader.get(context, lightSurface = false)
    val urls = listOfNotNull(
        resolveExternalWeatherIconUrl(mode, code, isDay, text, cdnUrl),
        resolveLocalWeatherIconAssetUrl(code, isDay, text)
    )
    for (url in urls) {
        val result = withTimeoutOrNull(timeoutMs) {
            try {
                loader.execute(
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(sizePx)
                        .allowHardware(false)
                        .build()
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val drawable = (result as? SuccessResult)?.drawable ?: continue
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(android.graphics.Canvas(bitmap))
        synchronized(widgetIconBitmapCache) {
            widgetIconBitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }
    return null
}

@Composable
fun WeatherIcon(
    code: Int,
    isDay: Boolean,
    text: String = "",
    cdnUrl: String = "",
    mode: IconSetMode = IconSetMode.LOCAL,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalMeteoTheme.current
    val lightSurface = !palette.isDark
    val imageLoader = remember(context, lightSurface) {
        MeteoWeatherImageLoader.get(context, lightSurface = lightSurface)
    }

    val externalUrl = remember(mode, code, isDay, text, cdnUrl) {
        resolveExternalWeatherIconUrl(mode, code, isDay, text, cdnUrl)
    }
    val localUrl = remember(code, isDay, text) {
        resolveLocalWeatherIconAssetUrl(code, isDay, text)
    }
    val defaultLocalUrl = remember(isDay) {
        val sub = if (isDay) "day" else "night"
        "file:///android_asset/weather-icons/$sub/143.svg"
    }

    var fallbackLevel by remember(mode, code, isDay, text, cdnUrl, lightSurface) {
        mutableIntStateOf(0)
    }

    val activeUrl = when {
        externalUrl != null && fallbackLevel == 0 -> externalUrl
        fallbackLevel == 0 -> localUrl
        fallbackLevel == 1 -> if (externalUrl != null) localUrl else defaultLocalUrl
        else -> null
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (activeUrl != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(activeUrl)
                    .memoryCacheKey("$activeUrl|light=$lightSurface")
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = text.ifBlank { "Ikona pogody" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size),
                onError = {
                    if (fallbackLevel < 2) {
                        fallbackLevel += 1
                    }
                },
                loading = {
                    VectorWeatherGlyph(code = code, isDay = isDay, text = text, mode = mode, size = size)
                },
                error = {
                    VectorWeatherGlyph(code = code, isDay = isDay, text = text, mode = mode, size = size)
                }
            )
        } else {
            VectorWeatherGlyph(code = code, isDay = isDay, text = text, mode = mode, size = size)
        }
    }
}

@Composable
fun VectorWeatherGlyph(
    code: Int,
    isDay: Boolean,
    text: String,
    mode: IconSetMode,
    size: Dp
) {
    val palette = LocalMeteoTheme.current
    val tl = text.lowercase()
    val isLineOnly = mode == IconSetMode.METEOCONS_LINE
    val isStorm = code in listOf(1087, 1273, 1276, 1279, 1282) || tl.contains("burz")
    val isSnow = code in listOf(1066, 1069, 1114, 1117, 1204, 1207, 1210, 1213, 1216, 1219, 1222, 1225, 1237, 1249, 1252, 1255, 1258, 1261, 1264) || tl.contains("śnieg")
    val isRain = !isSnow && (code in listOf(1063, 1072, 1150, 1153, 1168, 1171, 1180, 1183, 1186, 1189, 1192, 1195, 1198, 1201, 1240, 1243, 1246) || tl.contains("deszcz") || tl.contains("mżawk"))
    val isFog = code in listOf(1030, 1135, 1147) || tl.contains("mgł") || tl.contains("smog")
    val isClear = code == 1000 && !isFog && !isRain && !isSnow && !isStorm
    val isPartly = code == 1003

    val sunColor = when (mode) {
        IconSetMode.GOOGLE -> Color(0xFFFBBC04)
        IconSetMode.YRNO -> Color(0xFFFFB300)
        else -> Color(0xFFF59E0B)
    }
    val moonColor = if (palette.isDark) Color(0xFFE2E8F0) else Color(0xFF4F46E5)
    val cloudColor = when {
        isLineOnly -> palette.accent
        isStorm || code == 1009 -> if (palette.isDark) Color(0xFF64748B) else Color(0xFF64748B)
        palette.isDark -> Color(0xFFCBD5E1)
        else -> Color(0xFFE2E8F0)
    }
    val cloudStrokeColor = if (palette.isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val rainColor = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.06f).coerceIn(2f, 6f)

        fun drawSun(cx: Float, cy: Float, r: Float) {
            if (isLineOnly) {
                drawCircle(sunColor, radius = r, center = Offset(cx, cy), style = Stroke(strokeW))
            } else {
                drawCircle(sunColor.copy(alpha = 0.22f), radius = r * 1.45f, center = Offset(cx, cy))
                drawCircle(sunColor, radius = r, center = Offset(cx, cy))
            }
            for (i in 0 until 8) {
                val ang = (i * 45.0) * PI / 180.0
                val x1 = cx + cos(ang).toFloat() * (r * 1.28f)
                val y1 = cy + sin(ang).toFloat() * (r * 1.28f)
                val x2 = cx + cos(ang).toFloat() * (r * 1.65f)
                val y2 = cy + sin(ang).toFloat() * (r * 1.65f)
                drawLine(sunColor, Offset(x1, y1), Offset(x2, y2), strokeWidth = strokeW * 0.85f, cap = StrokeCap.Round)
            }
        }

        fun drawMoon(cx: Float, cy: Float, r: Float) {
            val p = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
            drawPath(p, color = moonColor.copy(alpha = if (isLineOnly) 0f else 0.9f))
            if (isLineOnly) {
                drawCircle(moonColor, radius = r, center = Offset(cx, cy), style = Stroke(strokeW))
            }
            drawCircle(
                color = palette.surfaceSolid,
                radius = r * 0.72f,
                center = Offset(cx + r * 0.42f, cy - r * 0.25f)
            )
        }

        fun drawCloud(cx: Float, cy: Float, scale: Float = 1f) {
            val cw = w * 0.62f * scale
            val ch = h * 0.26f * scale
            val left = cx - cw / 2f
            val bottom = cy + ch / 2f
            if (!isLineOnly) {
                drawRoundRect(
                    color = cloudColor,
                    topLeft = Offset(left, bottom - ch),
                    size = Size(cw, ch),
                    cornerRadius = CornerRadius(ch / 2f, ch / 2f)
                )
                drawCircle(cloudColor, radius = cw * 0.26f, center = Offset(cx - cw * 0.14f, bottom - ch))
                drawCircle(cloudColor, radius = cw * 0.20f, center = Offset(cx + cw * 0.18f, bottom - ch * 0.82f))
            }
            drawRoundRect(
                color = if (isLineOnly) cloudColor else cloudStrokeColor.copy(alpha = if (palette.isDark) 0.45f else 0.78f),
                topLeft = Offset(left, bottom - ch),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(ch / 2f, ch / 2f),
                style = Stroke(strokeW * if (isLineOnly) 1f else 0.72f)
            )
        }

        if (isClear) {
            if (isDay) drawSun(w * 0.5f, h * 0.5f, w * 0.21f)
            else drawMoon(w * 0.5f, h * 0.5f, w * 0.25f)
            return@Canvas
        }

        if (isPartly) {
            if (isDay) drawSun(w * 0.64f, h * 0.34f, w * 0.15f)
            else drawMoon(w * 0.64f, h * 0.34f, w * 0.17f)
            drawCloud(w * 0.47f, h * 0.56f, scale = 0.96f)
            return@Canvas
        }

        if (isFog) {
            drawCloud(w * 0.5f, h * 0.38f, scale = 0.85f)
            for (row in 0..2) {
                val y = h * (0.64f + row * 0.11f)
                drawLine(
                    color = cloudStrokeColor.copy(alpha = 0.75f),
                    start = Offset(w * 0.22f, y),
                    end = Offset(w * 0.78f, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
            return@Canvas
        }

        drawCloud(w * 0.5f, if (isRain || isSnow || isStorm) h * 0.40f else h * 0.52f, scale = 1.0f)

        if (isStorm) {
            val bolt = Path().apply {
                moveTo(w * 0.52f, h * 0.54f)
                lineTo(w * 0.41f, h * 0.72f)
                lineTo(w * 0.51f, h * 0.72f)
                lineTo(w * 0.44f, h * 0.90f)
                lineTo(w * 0.61f, h * 0.67f)
                lineTo(w * 0.50f, h * 0.67f)
                close()
            }
            drawPath(bolt, color = Color(0xFFFBBF24))
            drawPath(bolt, color = Color(0xFFD97706), style = Stroke(strokeW * 0.45f, join = StrokeJoin.Round))
        } else if (isRain) {
            for (i in -1..1) {
                val x = w * (0.5f + i * 0.16f)
                drawLine(
                    color = rainColor,
                    start = Offset(x, h * 0.62f),
                    end = Offset(x - w * 0.05f, h * 0.80f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        } else if (isSnow) {
            for (i in -1..1) {
                val x = w * (0.5f + i * 0.17f)
                val y = h * (if (i == 0) 0.76f else 0.67f)
                drawCircle(
                    color = if (palette.isDark) Color(0xFFBAE6FD) else Color(0xFF0284C7),
                    radius = strokeW * 0.9f,
                    center = Offset(x, y)
                )
            }
        }
    }
}
