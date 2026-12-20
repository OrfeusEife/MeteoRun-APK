package com.example.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.SurfaceStyle
import com.example.model.TextScaleId
import com.example.model.ThemeId

enum class WeatherKind {
    CLEAR, CLEAR_NIGHT, PARTLY, CLOUDY, OVERCAST, RAIN, SNOW, FOG
}

enum class ParticlePreset {
    NONE, DRIZZLE, RAIN_LIGHT, RAIN_MOD, RAIN_HEAVY, SNOW_LIGHT, SNOW_HEAVY
}

@Immutable
data class MeteoPalette(
    val themeId: ThemeId,
    val surfaceStyle: SurfaceStyle,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceBottom: Color,
    val surfaceSolid: Color,
    val surfaceMuted: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accentContrast: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val headerBg: Color,
    val headerTextPrimary: Color,
    val headerTextSecondary: Color,
    val headerSurfaceSolid: Color,
    val headerBorder: Color,
    val headerAccent: Color,
    val headerAccentContrast: Color,
    val cardRadius: Dp,
    val subcardRadius: Dp,
    val cardElevation: Dp,
    val cardBorderWidth: Dp,
    val cardTopAccentWidth: Dp,
    val subcardBgIsTransparent: Boolean,
    val statusGood: Color = Color(0xFF10B981),
    val statusWarn: Color = Color(0xFFF59E0B),
    val statusOrange: Color = Color(0xFFF97316),
    val statusDanger: Color = Color(0xFFEF4444),
    val statusInfo: Color = Color(0xFF0EA5E9)
)

val LocalMeteoTheme = staticCompositionLocalOf<MeteoPalette> {
    resolveMeteoPalette(ThemeId.AUTO, SurfaceStyle.BENTO, WeatherKind.CLEAR, isNightByAstro = false)
}

/**
 * Insets pasków systemowych i wycięcia ekranu z głównego okna Activity.
 * Na niektórych nakładkach (np. Xiaomi HyperOS / Redmi z nawigacją 3-przyciskową)
 * osobne okna Dialog z decorFitsSystemWindows = false otrzymują zerowy dolny inset.
 */
val LocalHostSystemBarPadding = compositionLocalOf<PaddingValues> {
    PaddingValues(0.dp)
}

/**
 * Stosuje maksimum z insetów okna głównego i lokalnego okna dialogu
 * (bez podwójnego odstępu na standardowych urządzeniach i przy otwartej klawiaturze).
 */
@Composable
fun hostAwareSystemBarsPadding(includeIme: Boolean = false): Modifier {
    val host = LocalHostSystemBarPadding.current
    val local = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val dir = LocalLayoutDirection.current
    val top = maxOf(host.calculateTopPadding(), local.calculateTopPadding())
    val baseBottom = maxOf(host.calculateBottomPadding(), local.calculateBottomPadding())
    val bottom = if (includeIme) {
        maxOf(baseBottom, WindowInsets.ime.asPaddingValues().calculateBottomPadding())
    } else {
        baseBottom
    }
    val start = maxOf(host.calculateStartPadding(dir), local.calculateStartPadding(dir))
    val end = maxOf(host.calculateEndPadding(dir), local.calculateEndPadding(dir))
    return Modifier.padding(start = start, top = top, end = end, bottom = bottom)
}

fun resolveMeteoPalette(
    themeId: ThemeId,
    surfaceStyle: SurfaceStyle,
    weatherKind: WeatherKind,
    isNightByAstro: Boolean
): MeteoPalette {
    val isAmoled = themeId == ThemeId.AMOLED
    val isDark = when (themeId) {
        ThemeId.AUTO -> isNightByAstro
        ThemeId.LIGHT -> false
        ThemeId.DARK, ThemeId.AMOLED -> true
    }

    // Base Daylight / Dark defaults matching index.css :root and body.theme-dark
    var bgTop = if (isDark) Color(0xFF0B1120) else Color(0xFFF8FAFC)
    var bgMid = if (isDark) Color(0xFF0F172A) else Color(0xFFEEF4F9)
    var bgBottom = if (isDark) Color(0xFF162033) else Color(0xFFE2EBF4)

    var surface = if (isDark) Color(0xE60F172A) else Color(0xEBFDFEFF)
    var surfaceBottom = surface
    var surfaceSolid = if (isDark) Color(0xFF111B2E) else Color(0xFFFFFFFF)
    var surfaceMuted = if (isDark) Color(0xFF162238) else Color(0xFFF8FAFC)
    var borderSubtle = if (isDark) Color(0x2494A3B8) else Color(0x170F172A)
    var borderStrong = if (isDark) Color(0x3D94A3B8) else Color(0x290F172A)
    var textPrimary = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    var textSecondary = if (isDark) Color(0xFFCBD5E1) else Color(0xFF3B495D)
    var textMuted = if (isDark) Color(0xFF94A3B8) else Color(0xFF4F5E71)
    var accent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    var accentHover = if (isDark) Color(0xFF0EA5E9) else Color(0xFF0369A1)
    var accentSoft = if (isDark) Color(0x2438BDF8) else Color(0x1A0284C7)
    var accentContrast = if (isDark) Color(0xFF082F49) else Color(0xFFFFFFFF)
    var headerBg = if (isDark) Color(0xDB0B1120) else Color(0xD9FFFFFF)

    // Dynamic weather atmospheric canvas overrides in auto-day mode
    if (themeId == ThemeId.AUTO && !isNightByAstro) {
        when (weatherKind) {
            WeatherKind.CLEAR -> {
                bgTop = Color(0xFFF0F7FC); bgMid = Color(0xFFE1EFF9); bgBottom = Color(0xFFD2E7F5)
            }
            WeatherKind.PARTLY -> {
                bgTop = Color(0xFFF3F7FA); bgMid = Color(0xFFE5EEF5); bgBottom = Color(0xFFDAE5EE)
            }
            WeatherKind.CLOUDY -> {
                bgTop = Color(0xFFF1F4F7); bgMid = Color(0xFFE4E9EE); bgBottom = Color(0xFFD7DFE6)
            }
            WeatherKind.OVERCAST, WeatherKind.RAIN -> {
                bgTop = Color(0xFFE9EEF3); bgMid = Color(0xFFDCE3EB); bgBottom = Color(0xFFCFD8E3)
            }
            WeatherKind.SNOW -> {
                bgTop = Color(0xFFF5F9FC); bgMid = Color(0xFFEBF2F8); bgBottom = Color(0xFFE1ECF5)
            }
            WeatherKind.FOG -> {
                bgTop = Color(0xFFEFF2F5); bgMid = Color(0xFFE3E8EC); bgBottom = Color(0xFFD8DFE4)
            }
            WeatherKind.CLEAR_NIGHT -> {}
        }
    }

    var cardRadius = 16.dp
    var subcardRadius = 12.dp
    var cardElevation = 1.dp
    var cardBorderWidth = 1.dp
    var cardTopAccentWidth = 0.dp
    var subcardTransparent = false

    var headerTextPrimary = textPrimary
    var headerTextSecondary = textSecondary
    var headerSurfaceSolid = surfaceSolid
    var headerBorder = borderSubtle
    var headerAccent = accent
    var headerAccentContrast = accentContrast

    when (surfaceStyle) {
        SurfaceStyle.MODERN -> {
            if (!isDark) {
                bgTop = Color(0xFFF6F9FE); bgMid = Color(0xFFEBF2FC); bgBottom = Color(0xFFDFEAF9)
                surface = Color(0xF5FFFFFF); surfaceBottom = surface
                surfaceSolid = Color(0xFFFFFFFF); surfaceMuted = Color(0xFFF1F5FC)
                headerBg = Color(0xE6FFFFFF)
                borderSubtle = Color(0x1F2563EB); borderStrong = Color(0x422563EB)
                accent = Color(0xFF2563EB); accentHover = Color(0xFF1D4ED8)
                accentSoft = Color(0x1C2563EB); accentContrast = Color(0xFFFFFFFF)
            } else {
                bgTop = Color(0xFF0B1121); bgMid = Color(0xFF101930); bgBottom = Color(0xFF162240)
                surface = Color(0xF211192E); surfaceBottom = surface
                surfaceSolid = Color(0xFF11192E); surfaceMuted = Color(0xFF18233F)
                headerBg = Color(0xE60B1121)
                borderSubtle = Color(0x2960A5FA); borderStrong = Color(0x4D60A5FA)
                accent = Color(0xFF60A5FA); accentHover = Color(0xFF93C5FD)
                accentSoft = Color(0x2960A5FA); accentContrast = Color(0xFF081B3D)
            }
            cardRadius = 16.dp; subcardRadius = 12.dp; cardElevation = 3.dp
            headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid; headerBorder = borderSubtle
            headerAccent = accent; headerAccentContrast = accentContrast
        }

        SurfaceStyle.AERO -> {
            if (!isDark) {
                surface = Color(0x94FFFFFF); surfaceBottom = Color(0x48FFFFFF)
                surfaceSolid = Color(0x80FFFFFF); surfaceMuted = Color(0x4DFFFFFF)
                headerBg = Color(0x85FFFFFF)
                borderSubtle = Color(0xB8FFFFFF); borderStrong = Color(0xEBFFFFFF)
            } else {
                surface = Color(0xA30F172A); surfaceBottom = Color(0x5C0F172A)
                surfaceSolid = Color(0x80141F38); surfaceMuted = Color(0x5C1C2A4A)
                headerBg = Color(0x8C0B1120)
                borderSubtle = Color(0x36FFFFFF); borderStrong = Color(0x59FFFFFF)
            }
            cardRadius = 20.dp; subcardRadius = 14.dp; cardElevation = 6.dp; cardBorderWidth = 1.2.dp
            headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid; headerBorder = borderSubtle
            headerAccent = accent; headerAccentContrast = accentContrast
        }

        SurfaceStyle.GLASS -> {
            if (!isDark) {
                bgTop = Color(0xFFEAF4FF); bgMid = Color(0xFFDCEBFB); bgBottom = Color(0xFFEAF3FC)
                surface = Color(0xD1FFFFFF); surfaceBottom = Color(0xA8FFFFFF)
                surfaceSolid = Color(0xE6FFFFFF); surfaceMuted = Color(0x99FFFFFF)
                headerBg = Color(0xB8FFFFFF)
                borderSubtle = Color(0xCCFFFFFF); borderStrong = Color(0x660A7BD8)
                textPrimary = Color(0xFF0B1B33); textSecondary = Color(0xFF34455F); textMuted = Color(0xFF55657F)
                accent = Color(0xFF0A7BD8); accentHover = Color(0xFF0865B0)
                accentSoft = Color(0x1F0A7BD8); accentContrast = Color(0xFFFFFFFF)
            } else {
                bgTop = Color(0xFF04101F); bgMid = Color(0xFF071B35); bgBottom = Color(0xFF0A2748)
                surface = Color(0xA31B3A5E); surfaceBottom = Color(0xB80B1C34)
                surfaceSolid = Color(0xE60E2440); surfaceMuted = Color(0x6618395E)
                headerBg = Color(0xCC0A1E38)
                borderSubtle = Color(0x33A5C8F0); borderStrong = Color(0x6638BDF8)
                textPrimary = Color(0xFFF4F8FF); textSecondary = Color(0xFFC7D6EA); textMuted = Color(0xFF93A9C6)
                accent = Color(0xFF38BDF8); accentHover = Color(0xFF7DD3FC)
                accentSoft = Color(0x2938BDF8); accentContrast = Color(0xFF04223A)
            }
            cardRadius = 28.dp; subcardRadius = 18.dp; cardElevation = 8.dp; cardBorderWidth = 1.dp
            headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid; headerBorder = borderSubtle
            headerAccent = accent; headerAccentContrast = accentContrast
        }

        SurfaceStyle.BENTO -> {
            surface = surfaceSolid; surfaceBottom = surfaceSolid
            borderSubtle = Color.Transparent
            cardRadius = 22.dp; subcardRadius = 16.dp; cardElevation = 5.dp; cardBorderWidth = 0.dp
            headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid; headerBorder = Color(0x180F172A)
            headerAccent = accent; headerAccentContrast = accentContrast
        }

        SurfaceStyle.HUD -> {
            if (!isDark) {
                bgTop = Color(0xFFEFF4F9); bgMid = Color(0xFFE4ECF4); bgBottom = Color(0xFFD6E2EE)
                surface = Color(0xFFF7FAFC); surfaceBottom = surface
                surfaceSolid = Color(0xFFFFFFFF); surfaceMuted = Color(0xFFF1F6F9)
                borderSubtle = Color(0x210F172A); borderStrong = Color(0x3D0F172A)
                textPrimary = Color(0xFF0F172A); textSecondary = Color(0xFF334155); textMuted = Color(0xFF475569)
                accent = Color(0xFF0D7D73); accentHover = Color(0xFF0A665E)
                accentSoft = Color(0x1F0D9488); accentContrast = Color(0xFFFFFFFF)
                headerBg = Color(0xF51C2531)
                headerSurfaceSolid = Color(0xFF283444)
                headerTextPrimary = Color(0xFFF8FAFC)
                headerTextSecondary = Color(0xFFCBD5E1)
                headerAccent = Color(0xFF2DD4BF)
                headerAccentContrast = Color(0xFF042F2E)
            } else {
                bgTop = Color(0xFF0C1218); bgMid = Color(0xFF101923); bgBottom = Color(0xFF14212D)
                surface = Color(0xF7131C26); surfaceBottom = surface
                surfaceSolid = Color(0xFF131C26); surfaceMuted = Color(0xFF192532)
                borderSubtle = Color(0x2E2DD4BF); borderStrong = Color(0x522DD4BF)
                textPrimary = Color(0xFFF1F5F9); textSecondary = Color(0xFFCBD5E1); textMuted = Color(0xFF94A3B8)
                accent = Color(0xFF2DD4BF); accentHover = Color(0xFF5EEAD4)
                accentSoft = Color(0x292DD4BF); accentContrast = Color(0xFF042F2E)
                headerBg = Color(0xF00C1218)
                headerSurfaceSolid = surfaceSolid
                headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
                headerAccent = accent; headerAccentContrast = accentContrast
            }
            headerBorder = Color(0xFF14B8A6)
            cardRadius = 6.dp; subcardRadius = 4.dp; cardElevation = 2.dp
            cardTopAccentWidth = 2.5.dp
        }

        SurfaceStyle.SEGMENT -> {
            if (!isDark) {
                bgTop = Color(0xFFF7F8FA); bgMid = Color(0xFFEFF0F4); bgBottom = Color(0xFFE6E8EE)
                surface = Color(0xFAFFFFFF); surfaceBottom = surface
                surfaceSolid = Color(0xFFFFFFFF); surfaceMuted = Color(0xFFF5F5F7)
                borderSubtle = Color(0x1A18181B); borderStrong = Color(0x3818181B)
                textPrimary = Color(0xFF18181B); textSecondary = Color(0xFF3F3F46); textMuted = Color(0xFF52525B)
                accent = Color(0xFFD93E00); accentHover = Color(0xFFBF3600)
                accentSoft = Color(0x1CFC4C02); accentContrast = Color(0xFFFFFFFF)
                headerBg = Color(0xF7141417)
                headerSurfaceSolid = Color(0xFF232328)
                headerTextPrimary = Color(0xFFFAFAFA)
                headerTextSecondary = Color(0xFFD4D4D8)
                headerAccent = Color(0xFFFF5C1A)
                headerAccentContrast = Color(0xFF160702)
            } else {
                bgTop = Color(0xFF0E0E11); bgMid = Color(0xFF141418); bgBottom = Color(0xFF19191F)
                surface = Color(0xF71A1A1F); surfaceBottom = surface
                surfaceSolid = Color(0xFF1A1A1F); surfaceMuted = Color(0xFF23232A)
                borderSubtle = Color(0x1CFFFFFF); borderStrong = Color(0x61FF6B2B)
                textPrimary = Color(0xFFF4F4F5); textSecondary = Color(0xFFD4D4D8); textMuted = Color(0xFFA1A1AA)
                accent = Color(0xFFFF6B2B); accentHover = Color(0xFFFF8552)
                accentSoft = Color(0x2BFF6B2B); accentContrast = Color(0xFF190902)
                headerBg = Color(0xF50E0E11)
                headerSurfaceSolid = surfaceSolid
                headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
                headerAccent = accent; headerAccentContrast = accentContrast
            }
            headerBorder = Color(0xFFFC4C02)
            cardRadius = 12.dp; subcardRadius = 8.dp; cardElevation = 3.dp
        }

        SurfaceStyle.MINIMAL -> {
            if (!isDark) {
                bgTop = Color(0xFFF7F8F6); bgMid = Color(0xFFF2F4F1); bgBottom = Color(0xFFEFF1EE)
                surface = Color(0xFFFFFFFF); surfaceBottom = surface
                surfaceSolid = Color(0xFFFFFFFF); surfaceMuted = Color(0xFFF4F6F4)
                headerBg = Color(0xF7FFFFFF)
                borderSubtle = Color(0x2418181B); borderStrong = Color(0x6115803D)
                textPrimary = Color(0xFF141715); textSecondary = Color(0xFF363D38); textMuted = Color(0xFF4B554E)
                accent = Color(0xFF15803D); accentHover = Color(0xFF166534)
                accentSoft = Color(0x1A15803D); accentContrast = Color(0xFFFFFFFF)
            } else {
                bgTop = Color(0xFF101311); bgMid = Color(0xFF131614); bgBottom = Color(0xFF151916)
                surface = Color(0xFF181C19); surfaceBottom = surface
                surfaceSolid = Color(0xFF181C19); surfaceMuted = Color(0xFF202622)
                headerBg = Color(0xF5101311)
                borderSubtle = Color(0x3394A3B8); borderStrong = Color(0x5C4ADE80)
                textPrimary = Color(0xFFF0F4F1); textSecondary = Color(0xFFCBD5CE); textMuted = Color(0xFF93A197)
                accent = Color(0xFF4ADE80); accentHover = Color(0xFF86EFAC)
                accentSoft = Color(0x264ADE80); accentContrast = Color(0xFF052E16)
            }
            cardRadius = 6.dp; subcardRadius = 4.dp; cardElevation = 0.dp
            subcardTransparent = true
            headerTextPrimary = textPrimary; headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid; headerBorder = borderSubtle
            headerAccent = accent; headerAccentContrast = accentContrast
        }
    }

    // AMOLED UHD pitch-black overrides
    if (isAmoled) {
        bgTop = Color(0xFF000000); bgMid = Color(0xFF000000); bgBottom = Color(0xFF000000)
        textPrimary = Color(0xFFFFFFFF); textSecondary = Color(0xFFE2E8F0); textMuted = Color(0xFF9CA3AF)
        cardElevation = 0.dp
        when (surfaceStyle) {
            SurfaceStyle.AERO -> {
                surface = Color(0xB8121218); surfaceBottom = Color(0x8F040407)
                surfaceSolid = Color(0xCC0C0C10); surfaceMuted = Color(0xAD14141C)
                headerBg = Color(0xC7000000)
                borderSubtle = Color(0x38FFFFFF); borderStrong = Color(0x5CFFFFFF)
            }
            SurfaceStyle.BENTO -> {
                surface = Color(0xFF0A0A0E); surfaceBottom = Color(0xFF0A0A0E)
                surfaceSolid = Color(0xFF0A0A0E); surfaceMuted = Color(0xFF13131A)
                headerBg = Color(0xF0000000)
                borderSubtle = Color(0x1CFFFFFF); borderStrong = Color(0x33FFFFFF)
                cardBorderWidth = 1.dp
            }
            else -> {
                surface = Color(0xFA070709); surfaceBottom = surface
                surfaceSolid = Color(0xFF060608); surfaceMuted = Color(0xFF0E0E13)
                headerBg = Color(0xF0000000)
                borderSubtle = Color(0x24FFFFFF); borderStrong = Color(0x47FFFFFF)
            }
        }
        if (surfaceStyle != SurfaceStyle.HUD && surfaceStyle != SurfaceStyle.SEGMENT) {
            headerTextPrimary = textPrimary
            headerTextSecondary = textSecondary
            headerSurfaceSolid = surfaceSolid
            headerBorder = borderSubtle
        }
    }

    return MeteoPalette(
        themeId = themeId,
        surfaceStyle = surfaceStyle,
        isDark = isDark,
        isAmoled = isAmoled,
        bgTop = bgTop,
        bgMid = bgMid,
        bgBottom = bgBottom,
        surface = surface,
        surfaceBottom = surfaceBottom,
        surfaceSolid = surfaceSolid,
        surfaceMuted = surfaceMuted,
        borderSubtle = borderSubtle,
        borderStrong = borderStrong,
        accent = accent,
        accentHover = accentHover,
        accentSoft = accentSoft,
        accentContrast = accentContrast,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        headerBg = headerBg,
        headerTextPrimary = headerTextPrimary,
        headerTextSecondary = headerTextSecondary,
        headerSurfaceSolid = headerSurfaceSolid,
        headerBorder = headerBorder,
        headerAccent = headerAccent,
        headerAccentContrast = headerAccentContrast,
        cardRadius = cardRadius,
        subcardRadius = subcardRadius,
        cardElevation = cardElevation,
        cardBorderWidth = cardBorderWidth,
        cardTopAccentWidth = cardTopAccentWidth,
        subcardBgIsTransparent = subcardTransparent
    )
}

@Composable
fun MeteoRunTheme(
    themeId: ThemeId,
    surfaceStyle: SurfaceStyle,
    textScale: TextScaleId,
    weatherKind: WeatherKind,
    isNightByAstro: Boolean,
    content: @Composable () -> Unit
) {
    val palette = resolveMeteoPalette(themeId, surfaceStyle, weatherKind, isNightByAstro)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentContrast,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentHover,
            background = palette.bgTop,
            onBackground = palette.textPrimary,
            surface = palette.surfaceSolid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderStrong,
            outlineVariant = palette.borderSubtle,
            error = palette.statusDanger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentContrast,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentHover,
            background = palette.bgTop,
            onBackground = palette.textPrimary,
            surface = palette.surfaceSolid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderStrong,
            outlineVariant = palette.borderSubtle,
            error = palette.statusDanger
        )
    }

    val layoutDirection = LocalLayoutDirection.current
    val hostInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val hostSystemBarPadding = PaddingValues(
        start = hostInsets.calculateStartPadding(layoutDirection),
        top = hostInsets.calculateTopPadding(),
        end = hostInsets.calculateEndPadding(layoutDirection),
        bottom = hostInsets.calculateBottomPadding()
    )

    CompositionLocalProvider(
        LocalMeteoTheme provides palette,
        LocalHostSystemBarPadding provides hostSystemBarPadding
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = meteoTypography(textScale.multiplier),
            content = content
        )
    }
}
