package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMeteoTheme
import com.example.ui.theme.ParticlePreset
import com.example.ui.theme.WeatherKind
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class BgParticle(
    var xNorm: Float,
    var yNorm: Float,
    val lenPx: Float,
    val speedNormPerSec: Float,
    val opacity: Float,
    var swingPhase: Float
)

@Composable
fun WeatherBackground(
    weatherKind: WeatherKind,
    particlePreset: ParticlePreset,
    windAngleOffset: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val bgBrush = Brush.verticalGradient(
        colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
    )

    Box(modifier = modifier.fillMaxSize().background(bgBrush)) {
        if (!enabled) return@Box

        val showSun = weatherKind == WeatherKind.CLEAR || weatherKind == WeatherKind.PARTLY
        val showStars = weatherKind == WeatherKind.CLEAR_NIGHT
        val showClouds = weatherKind == WeatherKind.PARTLY ||
            weatherKind == WeatherKind.CLOUDY ||
            weatherKind == WeatherKind.OVERCAST ||
            weatherKind == WeatherKind.RAIN ||
            weatherKind == WeatherKind.SNOW

        val infinite = rememberInfiniteTransition(label = "meteo_bg")
        val sunPulse by infinite.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sun_pulse"
        )
        val cloudDrift by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 90000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cloud_drift"
        )

        val particles = remember(particlePreset) {
            val count = when (particlePreset) {
                ParticlePreset.NONE -> 0
                ParticlePreset.DRIZZLE -> 40
                ParticlePreset.RAIN_LIGHT -> 65
                ParticlePreset.RAIN_MOD -> 95
                ParticlePreset.RAIN_HEAVY -> 130
                ParticlePreset.SNOW_LIGHT -> 55
                ParticlePreset.SNOW_HEAVY -> 95
            }
            val rng = Random(particlePreset.ordinal + 17)
            List(count) {
                val isSnow = particlePreset == ParticlePreset.SNOW_LIGHT || particlePreset == ParticlePreset.SNOW_HEAVY
                BgParticle(
                    xNorm = rng.nextFloat(),
                    yNorm = rng.nextFloat(),
                    lenPx = if (isSnow) (2.5f + rng.nextFloat() * 3.5f) else (14f + rng.nextFloat() * 18f),
                    speedNormPerSec = if (isSnow) (0.06f + rng.nextFloat() * 0.08f) else (0.55f + rng.nextFloat() * 0.45f),
                    opacity = if (isSnow) (0.35f + rng.nextFloat() * 0.45f) else (0.22f + rng.nextFloat() * 0.30f),
                    swingPhase = rng.nextFloat() * (2f * PI.toFloat())
                )
            }
        }

        var frameNanos by remember { mutableLongStateOf(0L) }
        if (particles.isNotEmpty()) {
            LaunchedEffect(particlePreset, enabled) {
                var last = 0L
                while (true) {
                    withFrameNanos { now ->
                        if (last != 0L) {
                            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                            val isSnow = particlePreset == ParticlePreset.SNOW_LIGHT || particlePreset == ParticlePreset.SNOW_HEAVY
                            for (p in particles) {
                                p.yNorm += p.speedNormPerSec * dt
                                if (isSnow) {
                                    p.swingPhase += dt * 1.8f
                                    p.xNorm += (sin(p.swingPhase) * 0.015f + windAngleOffset * 0.02f) * dt
                                } else {
                                    p.xNorm += windAngleOffset * 0.07f * dt
                                }
                                if (p.yNorm > 1.03f) {
                                    p.yNorm = -0.04f
                                    p.xNorm = Random.nextFloat()
                                }
                                if (p.xNorm > 1.02f) p.xNorm = -0.01f
                                if (p.xNorm < -0.02f) p.xNorm = 1.01f
                            }
                        }
                        last = now
                        frameNanos = now
                    }
                }
            }
        }

        val starPositions = remember {
            val rng = Random(42)
            List(48) { Triple(rng.nextFloat(), rng.nextFloat() * 0.72f, 1.2f + rng.nextFloat() * 1.6f) }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Read frameNanos so Canvas redraws on particle tick
            @Suppress("UNUSED_EXPRESSION")
            frameNanos

            if (showSun && !palette.isAmoled) {
                val center = Offset(w * 0.85f, h * 0.10f)
                val radius = minOf(w, h) * 0.48f * sunPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x47FBBF24),
                            Color(0x1AF59E0B),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }

            if (showStars) {
                for ((sx, sy, sr) in starPositions) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = sr.dp.toPx() * 0.55f,
                        center = Offset(sx * w, sy * h)
                    )
                }
            }

            if (showClouds) {
                val baseAlpha = when (weatherKind) {
                    WeatherKind.PARTLY -> 0.14f
                    WeatherKind.CLOUDY -> 0.22f
                    WeatherKind.OVERCAST -> 0.28f
                    WeatherKind.RAIN -> 0.26f
                    else -> 0.22f
                }
                val cloudColor = if (palette.isDark) Color(0xFF94A3B8) else Color.White
                val bands = listOf(0.08f to 0f, 0.26f to 0.35f, 0.48f to 0.68f)
                for ((yFrac, phase) in bands) {
                    val xProg = ((cloudDrift + phase) % 1f)
                    val cx = w * (1.25f - xProg * 1.6f)
                    val cy = h * yFrac
                    val r = w * 0.46f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cloudColor.copy(alpha = baseAlpha),
                                cloudColor.copy(alpha = baseAlpha * 0.3f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = r
                        ),
                        radius = r,
                        center = Offset(cx, cy)
                    )
                }
            }

            if (particles.isNotEmpty()) {
                val isSnow = particlePreset == ParticlePreset.SNOW_LIGHT || particlePreset == ParticlePreset.SNOW_HEAVY
                val strokeWidth = when (particlePreset) {
                    ParticlePreset.DRIZZLE -> 1.2f
                    ParticlePreset.RAIN_HEAVY -> 2.4f
                    else -> 1.8f
                }
                val particleBaseColor = when {
                    isSnow -> Color.White
                    palette.isDark -> Color(0xFF93C5FD)
                    else -> Color(0xFF3B82F6)
                }
                for (p in particles) {
                    val px = p.xNorm * w
                    val py = p.yNorm * h
                    val c = particleBaseColor.copy(alpha = p.opacity)
                    if (isSnow) {
                        drawCircle(color = c, radius = p.lenPx, center = Offset(px, py))
                    } else {
                        drawLine(
                            color = c,
                            start = Offset(px, py),
                            end = Offset(px + windAngleOffset * 8f, py + p.lenPx),
                            strokeWidth = strokeWidth
                        )
                    }
                }
            }
        }
    }
}
