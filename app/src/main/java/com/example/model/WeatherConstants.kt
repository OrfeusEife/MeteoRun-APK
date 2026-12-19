package com.example.model

import androidx.compose.ui.graphics.Color

data class ThemeOption(
    val name: String,
    val value: ThemeId,
    val emoji: String,
    val isDark: Boolean
)

data class RunTypeMeta(
    val label: String,
    val fullLabel: String,
    val mult: Double,
    val color: Color
)

data class AppearanceChoice<T>(
    val value: T,
    val label: String,
    val desc: String,
    val swatchHex: Long? = null
)

data class TextScaleChoice(
    val value: TextScaleId,
    val label: String,
    val desc: String
)

data class DayNightPair(
    val day: String,
    val night: String
)

object WeatherConstants {
    const val WEATHER_PROXY_BASE = "https://meteorun-weather-proxy.orfeuseife.workers.dev"

    val THEMES: List<ThemeOption> = listOf(
        ThemeOption("Domyślny (Auto)", ThemeId.AUTO, "🌓", false),
        ThemeOption("Jasny", ThemeId.LIGHT, "☀️", false),
        ThemeOption("Ciemny", ThemeId.DARK, "🌙", true),
        ThemeOption("Amoled UHD", ThemeId.AMOLED, "🖤", true)
    )

    val RUN_TYPE_META: Map<RunType, RunTypeMeta> = mapOf(
        RunType.EASY to RunTypeMeta("Easy", "Spokojny (Easy)", 1.15, Color(0xFF16A34A)),
        RunType.TEMPO to RunTypeMeta("Tempo", "Tempowy / Progowy", 1.05, Color(0xFFD97706)),
        RunType.RACE to RunTypeMeta("Start", "Start / Test na maksa", 1.0, Color(0xFFDC2626))
    )

    val WEATHER_CODE_TRANSLATIONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("Słonecznie", "Bezchmurnie"),
        1003 to DayNightPair("Częściowe zachmurzenie", "Częściowe zachmurzenie"),
        1006 to DayNightPair("Pochmurno", "Pochmurno"),
        1009 to DayNightPair("Zachmurzenie całkowite", "Zachmurzenie całkowite"),
        1030 to DayNightPair("Lekka mgła", "Lekka mgła"),
        1135 to DayNightPair("Mgła", "Mgła"),
        1147 to DayNightPair("Marznąca mgła/Szadź", "Marznąca mgła/Szadź"),
        1063 to DayNightPair("Przelotne opady deszczu", "Przelotne opady deszczu"),
        1072 to DayNightPair("Przelotna marznąca mżawka", "Przelotna marznąca mżawka"),
        1150 to DayNightPair("Przelotna mżawka", "Przelotna mżawka"),
        1153 to DayNightPair("Lekka mżawka", "Lekka mżawka"),
        1168 to DayNightPair("Marznąca mżawka", "Marznąca mżawka"),
        1171 to DayNightPair("Silna marznąca mżawka", "Silna marznąca mżawka"),
        1180 to DayNightPair("Miejscowy lekki deszcz", "Miejscowy lekki deszcz"),
        1183 to DayNightPair("Lekki deszcz", "Lekki deszcz"),
        1186 to DayNightPair("Umiarkowany deszcz, przejaśnienia", "Umiarkowany deszcz, przejaśnienia"),
        1189 to DayNightPair("Umiarkowany deszcz", "Umiarkowany deszcz"),
        1192 to DayNightPair("Ulewny deszcz, przejaśnienia", "Ulewny deszcz, przejaśnienia"),
        1195 to DayNightPair("Ulewny deszcz", "Ulewny deszcz"),
        1198 to DayNightPair("Lekki marznący deszcz", "Lekki marznący deszcz"),
        1201 to DayNightPair("Umiarkowany/mocny marznący deszcz", "Umiarkowany/mocny marznący deszcz"),
        1240 to DayNightPair("Lekki przelotny deszcz", "Lekki przelotny deszcz"),
        1243 to DayNightPair("Umiarkowany/mocny przelotny deszcz", "Umiarkowany/mocny przelotny deszcz"),
        1246 to DayNightPair("Gwałtowna ulewa", "Gwałtowna ulewa"),
        1066 to DayNightPair("Przelotne opady śniegu", "Przelotne opady śniegu"),
        1114 to DayNightPair("Zawieja śnieżna", "Zawieja śnieżna"),
        1117 to DayNightPair("Zamieć śnieżna", "Zamieć śnieżna"),
        1210 to DayNightPair("Przelotny lekki śnieg", "Przelotny lekki śnieg"),
        1213 to DayNightPair("Lekki śnieg", "Lekki śnieg"),
        1216 to DayNightPair("Przelotny umiarkowany śnieg", "Przelotny umiarkowany śnieg"),
        1219 to DayNightPair("Umiarkowany śnieg", "Umiarkowany śnieg"),
        1222 to DayNightPair("Przelotny obfity śnieg", "Przelotny obfity śnieg"),
        1225 to DayNightPair("Obfity śnieg", "Obfity śnieg"),
        1255 to DayNightPair("Lekkie opady śniegu", "Lekkie opady śniegu"),
        1258 to DayNightPair("Umiarkowane/obfite opady śniegu", "Umiarkowane/obfite opady śniegu"),
        1069 to DayNightPair("Przelotny deszcz ze śniegiem", "Przelotny deszcz ze śniegiem"),
        1204 to DayNightPair("Lekki deszcz ze śniegiem", "Lekki deszcz ze śniegiem"),
        1207 to DayNightPair("Umiarkowany/obfity deszcz ze śniegiem", "Umiarkowany/obfity deszcz ze śniegiem"),
        1249 to DayNightPair("Lekkie opady deszczu ze śniegiem", "Lekkie opady deszczu ze śniegiem"),
        1252 to DayNightPair("Umiarkowane/obfite opady deszczu ze śniegiem", "Umiarkowane/obfite opady deszczu ze śniegiem"),
        1237 to DayNightPair("Grad", "Grad"),
        1261 to DayNightPair("Lekkie opady gradu", "Lekkie opady gradu"),
        1264 to DayNightPair("Umiarkowane/obfite opady gradu", "Umiarkowane/obfite opady gradu"),
        1087 to DayNightPair("Możliwe burze", "Możliwe burze"),
        1273 to DayNightPair("Lekki deszcz z burzą", "Lekki deszcz z burzą"),
        1276 to DayNightPair("Umiarkowany/obfity deszcz z burzą", "Umiarkowany/obfity deszcz z burzą"),
        1279 to DayNightPair("Lekki śnieg z burzą", "Lekki śnieg z burzą"),
        1282 to DayNightPair("Umiarkowany/obfity śnieg z burzą", "Umiarkowany/obfity śnieg z burzą")
    )

    val MOON_PHASES: Map<String, DayNightPair> = mapOf(
        "new moon" to DayNightPair("Nów", "🌑"),
        "waxing crescent" to DayNightPair("Przybywający sierp", "🌒"),
        "first quarter" to DayNightPair("Pierwsza kwadra", "🌓"),
        "waxing gibbous" to DayNightPair("Przybywający garb", "🌔"),
        "full moon" to DayNightPair("Pełnia", "🌕"),
        "waning gibbous" to DayNightPair("Ubywający garb", "🌖"),
        "last quarter" to DayNightPair("Ostatnia kwadra", "🌗"),
        "third quarter" to DayNightPair("Trzecia kwadra", "🌗"),
        "waning crescent" to DayNightPair("Ubywający sierp", "🌘")
    )

    val REGION_ALIASES: Map<String, List<String>> = mapOf(
        "małopolskie" to listOf("lesser poland", "malopolskie", "małopolskie"),
        "mazowieckie" to listOf("masovia", "mazovian", "mazowieckie"),
        "pomorskie" to listOf("pomerania", "pomorskie"),
        "śląskie" to listOf("silesia", "silesian", "slaskie", "śląskie"),
        "wielkopolskie" to listOf("greater poland", "wielkopolskie"),
        "dolnośląskie" to listOf("lower silesia", "dolnoslaskie", "dolnośląskie"),
        "kujawsko-pomorskie" to listOf("kuyavian-pomeranian", "kuyavian-pomerania", "kujawsko-pomorskie"),
        "lubelskie" to listOf("lublin", "lubelskie"),
        "lubuskie" to listOf("lubusz", "lubuskie"),
        "łódzkie" to listOf("lodz", "lodzkie", "łódzkie"),
        "opolskie" to listOf("opole", "opolskie"),
        "podkarpackie" to listOf("subcarpathian", "podkarpackie"),
        "podlaskie" to listOf("podlachia", "podlaskie"),
        "świętokrzyskie" to listOf("swietokrzyskie", "holy cross", "świętokrzyskie"),
        "warmińsko-mazurskie" to listOf("warmian-masurian", "warminsko-mazurskie", "warmińsko-mazurskie"),
        "zachodniopomorskie" to listOf("west pomeranian", "west pomerania", "zachodniopomorskie")
    )

    val ALERT_SEVERITY_PL: Map<String, String> = mapOf(
        "minor" to "niski (żółty)",
        "moderate" to "umiarkowany (pomarańczowy)",
        "severe" to "wysoki (czerwony)",
        "extreme" to "ekstremalny (czerwony)"
    )

    val ICON_SET_OPTIONS: List<AppearanceChoice<IconSetMode>> = listOf(
        AppearanceChoice(IconSetMode.LOCAL, "MeteoRun SVG", "Wbudowane ikony Soft Editorial (offline)"),
        AppearanceChoice(IconSetMode.TOMORROW, "Tomorrow.io (GitHub)", "Ikony V2 tomorrow-io-api/tomorrow-weather-codes"),
        AppearanceChoice(IconSetMode.GOOGLE, "Google Weather (GitHub)", "Kolorowe ikony płaskie Google Weather"),
        AppearanceChoice(IconSetMode.METEOCONS, "Meteocons Fill (GitHub)", "Wektorowe ikony @bybas/meteocons (Fill)"),
        AppearanceChoice(IconSetMode.METEOCONS_LINE, "Meteocons Line (GitHub)", "Minimalistyczne kontury @bybas/meteocons"),
        AppearanceChoice(IconSetMode.YRNO, "Yr.no / MET Norway", "Skandynawskie ikony metno/weathericons"),
        AppearanceChoice(IconSetMode.MAKIN, "Animated Flat (GitHub)", "Makin-Things/weather-icons (SVG)"),
        AppearanceChoice(IconSetMode.API, "WeatherAPI", "Klasyczne ikony serwisu pogodowego")
    )

    val SURFACE_STYLE_OPTIONS: List<AppearanceChoice<SurfaceStyle>> = listOf(
        AppearanceChoice(SurfaceStyle.MODERN, "Nowoczesny", "Karty 16 dp, królewski kobalt i czysty kontrast", 0xFF2563EB),
        AppearanceChoice(SurfaceStyle.AERO, "Aero Glass", "Przezroczyste szkło, delikatny blask i świetlista krawędź", 0xFF38BDF8),
        AppearanceChoice(SurfaceStyle.BENTO, "Bento Soft", "Duże zaokrąglenia 24 dp, brak ramek i miękki cień", 0xFF0EA5E9),
        AppearanceChoice(SurfaceStyle.HUD, "Analityka Lab", "Ciemny nagłówek grafitowy, ostre karty 6 dp i morski akcent", 0xFF0D9488),
        AppearanceChoice(SurfaceStyle.SEGMENT, "Segment Pro", "Karbonowy nagłówek, sportowe karty 12 dp i żywy pomarańcz", 0xFFFC4C02),
        AppearanceChoice(SurfaceStyle.MINIMAL, "Minimal / Flat", "Papierowa prostota bez cieni, linia 1 dp i leśna zieleń", 0xFF15803D),
        AppearanceChoice(SurfaceStyle.GLASS, "Glass Pro", "Matowe szkło, karty 28 dp, świecące ikony, kapsułki i pływający pasek", 0xFF0A7BD8)
    )

    val START_SECTION_OPTIONS: List<AppearanceChoice<StartSectionId>> = listOf(
        AppearanceChoice(StartSectionId.WEATHER, "Pogoda", "Najpierw prognoza pogody i telemetria"),
        AppearanceChoice(StartSectionId.SPORT, "Biegacz", "Najpierw panel biegacza, tempo i treningi")
    )

    val TEXT_SCALE_OPTIONS: List<TextScaleChoice> = listOf(
        TextScaleChoice(TextScaleId.STANDARD, "Standardowy", "100%"),
        TextScaleChoice(TextScaleId.LARGE, "Większy", "112,5%"),
        TextScaleChoice(TextScaleId.XLARGE, "Największy", "125%")
    )

    val WEATHER_PNG_CODE_MAP: Map<Int, String> = mapOf(
        1000 to "113", 1003 to "116", 1006 to "119", 1009 to "122", 1030 to "143",
        1063 to "176", 1066 to "179", 1069 to "182", 1072 to "185", 1087 to "200",
        1114 to "227", 1117 to "230", 1135 to "248", 1147 to "260", 1150 to "263",
        1153 to "266", 1168 to "281", 1171 to "284", 1180 to "293", 1183 to "296",
        1186 to "299", 1189 to "302", 1192 to "305", 1195 to "308", 1198 to "311",
        1201 to "314", 1204 to "317", 1207 to "320", 1210 to "323", 1213 to "326",
        1216 to "329", 1219 to "332", 1222 to "335", 1225 to "338", 1237 to "350",
        1240 to "353", 1243 to "356", 1246 to "359", 1249 to "362", 1252 to "365",
        1255 to "368", 1258 to "371", 1261 to "374", 1264 to "377", 1273 to "386",
        1276 to "389", 1279 to "392", 1282 to "395"
    )

    val TOMORROW_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("10000_clear_large@2x.png", "10001_clear_large@2x.png"),
        1003 to DayNightPair("11010_partly_cloudy_large@2x.png", "11011_partly_cloudy_large@2x.png"),
        1006 to DayNightPair("11020_mostly_cloudy_large@2x.png", "11021_mostly_cloudy_large@2x.png"),
        1009 to DayNightPair("10010_cloudy_large@2x.png", "10010_cloudy_large@2x.png"),
        1030 to DayNightPair("21000_fog_light_large@2x.png", "21000_fog_light_large@2x.png"),
        1063 to DayNightPair("42140_rain_light_partly_cloudy_large@2x.png", "42141_rain_light_partly_cloudy_large@2x.png"),
        1066 to DayNightPair("51030_snow_light_partly_cloudy_large@2x.png", "51031_snow_light_partly_cloudy_large@2x.png"),
        1069 to DayNightPair("51080_wintry_mix_large@2x.png", "51080_wintry_mix_large@2x.png"),
        1072 to DayNightPair("60020_freezing_rain_drizzle_partly_cloudy_large@2x.png", "60021_freezing_rain_drizzle_partly_cloudy_large@2x.png"),
        1087 to DayNightPair("80030_tstorm_partly_cloudy_large@2x.png", "80031_tstorm_partly_cloudy_large@2x.png"),
        1114 to DayNightPair("50010_flurries_large@2x.png", "50010_flurries_large@2x.png"),
        1117 to DayNightPair("51010_snow_heavy_large@2x.png", "51010_snow_heavy_large@2x.png"),
        1135 to DayNightPair("20000_fog_large@2x.png", "20000_fog_large@2x.png"),
        1147 to DayNightPair("20000_fog_large@2x.png", "20000_fog_large@2x.png"),
        1150 to DayNightPair("42040_drizzle_partly_cloudy_large@2x.png", "42041_drizzle_partly_cloudy_large@2x.png"),
        1153 to DayNightPair("40000_drizzle_large@2x.png", "40000_drizzle_large@2x.png"),
        1168 to DayNightPair("60000_freezing_rain_drizzle_large@2x.png", "60000_freezing_rain_drizzle_large@2x.png"),
        1171 to DayNightPair("60010_freezing_rain_large@2x.png", "60010_freezing_rain_large@2x.png"),
        1180 to DayNightPair("42130_rain_light_mostly_clear_large@2x.png", "42131_rain_light_mostly_clear_large@2x.png"),
        1183 to DayNightPair("42000_rain_light_large@2x.png", "42000_rain_light_large@2x.png"),
        1186 to DayNightPair("42080_rain_partly_cloudy_large@2x.png", "42081_rain_partly_cloudy_large@2x.png"),
        1189 to DayNightPair("40010_rain_large@2x.png", "40010_rain_large@2x.png"),
        1192 to DayNightPair("42020_rain_heavy_partly_cloudy_large@2x.png", "42021_rain_heavy_partly_cloudy_large@2x.png"),
        1195 to DayNightPair("42010_rain_heavy_large@2x.png", "42010_rain_heavy_large@2x.png"),
        1198 to DayNightPair("62000_freezing_rain_light_large@2x.png", "62000_freezing_rain_light_large@2x.png"),
        1201 to DayNightPair("62010_freezing_rain_heavy_large@2x.png", "62010_freezing_rain_heavy_large@2x.png"),
        1204 to DayNightPair("51080_wintry_mix_large@2x.png", "51080_wintry_mix_large@2x.png"),
        1207 to DayNightPair("51100_wintry_mix_large@2x.png", "51100_wintry_mix_large@2x.png"),
        1210 to DayNightPair("51020_snow_light_mostly_clear_large@2x.png", "51021_snow_light_mostly_clear_large@2x.png"),
        1213 to DayNightPair("51000_snow_light_large@2x.png", "51000_snow_light_large@2x.png"),
        1216 to DayNightPair("51060_snow_partly_cloudy_large@2x.png", "51061_snow_partly_cloudy_large@2x.png"),
        1219 to DayNightPair("50000_snow_large@2x.png", "50000_snow_large@2x.png"),
        1222 to DayNightPair("51200_snow_heavy_partly_cloudy_large@2x.png", "51201_snow_heavy_partly_cloudy_large@2x.png"),
        1225 to DayNightPair("51010_snow_heavy_large@2x.png", "51010_snow_heavy_large@2x.png"),
        1237 to DayNightPair("70000_ice_pellets_large@2x.png", "70000_ice_pellets_large@2x.png"),
        1240 to DayNightPair("42140_rain_light_partly_cloudy_large@2x.png", "42141_rain_light_partly_cloudy_large@2x.png"),
        1243 to DayNightPair("42100_rain_mostly_cloudy_large@2x.png", "42101_rain_mostly_cloudy_large@2x.png"),
        1246 to DayNightPair("42010_rain_heavy_large@2x.png", "42010_rain_heavy_large@2x.png"),
        1249 to DayNightPair("51080_wintry_mix_large@2x.png", "51080_wintry_mix_large@2x.png"),
        1252 to DayNightPair("51120_wintry_mix_large@2x.png", "51120_wintry_mix_large@2x.png"),
        1255 to DayNightPair("51030_snow_light_partly_cloudy_large@2x.png", "51031_snow_light_partly_cloudy_large@2x.png"),
        1258 to DayNightPair("51210_snow_heavy_mostly_cloudy_large@2x.png", "51211_snow_heavy_mostly_cloudy_large@2x.png"),
        1261 to DayNightPair("71020_ice_pellets_light_large@2x.png", "71020_ice_pellets_light_large@2x.png"),
        1264 to DayNightPair("71010_ice_pellets_heavy_large@2x.png", "71010_ice_pellets_heavy_large@2x.png"),
        1273 to DayNightPair("80030_tstorm_partly_cloudy_large@2x.png", "80031_tstorm_partly_cloudy_large@2x.png"),
        1276 to DayNightPair("80000_tstorm_large@2x.png", "80000_tstorm_large@2x.png"),
        1279 to DayNightPair("80030_tstorm_partly_cloudy_large@2x.png", "80031_tstorm_partly_cloudy_large@2x.png"),
        1282 to DayNightPair("80000_tstorm_large@2x.png", "80000_tstorm_large@2x.png")
    )

    val LOCAL_WEATHER_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("113.svg", "113.svg"),
        1003 to DayNightPair("116.svg", "116.svg"),
        1006 to DayNightPair("119.svg", "119.svg"),
        1009 to DayNightPair("122.svg", "122.svg"),
        1030 to DayNightPair("143.svg", "143.svg"),
        1063 to DayNightPair("176.svg", "176.svg"),
        1066 to DayNightPair("179.svg", "179.svg"),
        1069 to DayNightPair("182.svg", "182.svg"),
        1072 to DayNightPair("185.svg", "185.svg"),
        1087 to DayNightPair("200.svg", "200.svg"),
        1114 to DayNightPair("227.svg", "227.svg"),
        1117 to DayNightPair("230.svg", "230.svg"),
        1135 to DayNightPair("248.svg", "248.svg"),
        1147 to DayNightPair("260.svg", "260.svg"),
        1150 to DayNightPair("263.svg", "263.svg"),
        1153 to DayNightPair("266.svg", "266.svg"),
        1168 to DayNightPair("281.svg", "281.svg"),
        1171 to DayNightPair("284.svg", "284.svg"),
        1180 to DayNightPair("293.svg", "293.svg"),
        1183 to DayNightPair("296.svg", "296.svg"),
        1186 to DayNightPair("299.svg", "299.svg"),
        1189 to DayNightPair("302.svg", "302.svg"),
        1192 to DayNightPair("305.svg", "305.svg"),
        1195 to DayNightPair("308.svg", "308.svg"),
        1198 to DayNightPair("311.svg", "311.svg"),
        1201 to DayNightPair("314.svg", "314.svg"),
        1204 to DayNightPair("317.svg", "317.svg"),
        1207 to DayNightPair("320.svg", "320.svg"),
        1210 to DayNightPair("323.svg", "323.svg"),
        1213 to DayNightPair("326.svg", "326.svg"),
        1216 to DayNightPair("329.svg", "329.svg"),
        1219 to DayNightPair("332.svg", "332.svg"),
        1222 to DayNightPair("335.svg", "335.svg"),
        1225 to DayNightPair("338.svg", "338.svg"),
        1237 to DayNightPair("350.svg", "350.svg"),
        1240 to DayNightPair("353.svg", "353.svg"),
        1243 to DayNightPair("356.svg", "356.svg"),
        1246 to DayNightPair("359.svg", "359.svg"),
        1249 to DayNightPair("362.svg", "362.svg"),
        1252 to DayNightPair("365.svg", "365.svg"),
        1255 to DayNightPair("368.svg", "368.svg"),
        1258 to DayNightPair("371.svg", "371.svg"),
        1261 to DayNightPair("374.svg", "374.svg"),
        1264 to DayNightPair("377.svg", "377.svg"),
        1273 to DayNightPair("386.svg", "386.svg"),
        1276 to DayNightPair("389.svg", "389.svg"),
        1279 to DayNightPair("392.svg", "392.svg"),
        1282 to DayNightPair("395.svg", "395.svg")
    )

    val GOOGLE_WEATHER_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("clear_day.svg", "clear_night.svg"),
        1003 to DayNightPair("partly_cloudy_day.svg", "partly_cloudy_night.svg"),
        1006 to DayNightPair("mostly_cloudy_day.svg", "mostly_cloudy_night.svg"),
        1009 to DayNightPair("cloudy.svg", "cloudy.svg"),
        1030 to DayNightPair("haze_fog_dust_smoke.svg", "haze_fog_dust_smoke.svg"),
        1063 to DayNightPair("scattered_showers_day.svg", "scattered_showers_night.svg"),
        1066 to DayNightPair("scattered_snow_showers_day.svg", "scattered_snow_showers_night.svg"),
        1069 to DayNightPair("mixed_rain_snow.svg", "mixed_rain_snow.svg"),
        1072 to DayNightPair("icy.svg", "icy.svg"),
        1087 to DayNightPair("isolated_scattered_thunderstorms_day.svg", "isolated_scattered_thunderstorms_night.svg"),
        1114 to DayNightPair("blowing_snow.svg", "blowing_snow.svg"),
        1117 to DayNightPair("blizzard.svg", "blizzard.svg"),
        1135 to DayNightPair("haze_fog_dust_smoke.svg", "haze_fog_dust_smoke.svg"),
        1147 to DayNightPair("haze_fog_dust_smoke.svg", "haze_fog_dust_smoke.svg"),
        1150 to DayNightPair("drizzle.svg", "drizzle.svg"),
        1153 to DayNightPair("drizzle.svg", "drizzle.svg"),
        1168 to DayNightPair("icy.svg", "icy.svg"),
        1171 to DayNightPair("icy.svg", "icy.svg"),
        1180 to DayNightPair("scattered_showers_day.svg", "scattered_showers_night.svg"),
        1183 to DayNightPair("showers_rain.svg", "showers_rain.svg"),
        1186 to DayNightPair("scattered_showers_day.svg", "scattered_showers_night.svg"),
        1189 to DayNightPair("showers_rain.svg", "showers_rain.svg"),
        1192 to DayNightPair("heavy_rain.svg", "heavy_rain.svg"),
        1195 to DayNightPair("heavy_rain.svg", "heavy_rain.svg"),
        1198 to DayNightPair("mixed_rain_hail_rain_sleet.svg", "mixed_rain_hail_rain_sleet.svg"),
        1201 to DayNightPair("mixed_rain_hail_rain_sleet.svg", "mixed_rain_hail_rain_sleet.svg"),
        1204 to DayNightPair("mixed_rain_snow.svg", "mixed_rain_snow.svg"),
        1207 to DayNightPair("mixed_rain_snow.svg", "mixed_rain_snow.svg"),
        1210 to DayNightPair("scattered_snow_showers_day.svg", "scattered_snow_showers_night.svg"),
        1213 to DayNightPair("flurries.svg", "flurries.svg"),
        1216 to DayNightPair("scattered_snow_showers_day.svg", "scattered_snow_showers_night.svg"),
        1219 to DayNightPair("showers_snow.svg", "showers_snow.svg"),
        1222 to DayNightPair("heavy_snow.svg", "heavy_snow.svg"),
        1225 to DayNightPair("heavy_snow.svg", "heavy_snow.svg"),
        1237 to DayNightPair("sleet_hail.svg", "sleet_hail.svg"),
        1240 to DayNightPair("scattered_showers_day.svg", "scattered_showers_night.svg"),
        1243 to DayNightPair("showers_rain.svg", "showers_rain.svg"),
        1246 to DayNightPair("heavy_rain.svg", "heavy_rain.svg"),
        1249 to DayNightPair("mixed_rain_snow.svg", "mixed_rain_snow.svg"),
        1252 to DayNightPair("mixed_rain_snow.svg", "mixed_rain_snow.svg"),
        1255 to DayNightPair("scattered_snow_showers_day.svg", "scattered_snow_showers_night.svg"),
        1258 to DayNightPair("heavy_snow.svg", "heavy_snow.svg"),
        1261 to DayNightPair("sleet_hail.svg", "sleet_hail.svg"),
        1264 to DayNightPair("sleet_hail.svg", "sleet_hail.svg"),
        1273 to DayNightPair("isolated_scattered_thunderstorms_day.svg", "isolated_scattered_thunderstorms_night.svg"),
        1276 to DayNightPair("strong_thunderstorms.svg", "strong_thunderstorms.svg"),
        1279 to DayNightPair("isolated_scattered_thunderstorms_day.svg", "isolated_scattered_thunderstorms_night.svg"),
        1282 to DayNightPair("strong_thunderstorms.svg", "strong_thunderstorms.svg")
    )

    val METEOCONS_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("clear-day.svg", "clear-night.svg"),
        1003 to DayNightPair("partly-cloudy-day.svg", "partly-cloudy-night.svg"),
        1006 to DayNightPair("cloudy.svg", "cloudy.svg"),
        1009 to DayNightPair("overcast-day.svg", "overcast-night.svg"),
        1030 to DayNightPair("mist.svg", "mist.svg"),
        1063 to DayNightPair("partly-cloudy-day-rain.svg", "partly-cloudy-night-rain.svg"),
        1066 to DayNightPair("partly-cloudy-day-snow.svg", "partly-cloudy-night-snow.svg"),
        1069 to DayNightPair("partly-cloudy-day-sleet.svg", "partly-cloudy-night-sleet.svg"),
        1072 to DayNightPair("partly-cloudy-day-drizzle.svg", "partly-cloudy-night-drizzle.svg"),
        1087 to DayNightPair("thunderstorms-day.svg", "thunderstorms-night.svg"),
        1114 to DayNightPair("snow.svg", "snow.svg"),
        1117 to DayNightPair("snow.svg", "snow.svg"),
        1135 to DayNightPair("fog-day.svg", "fog-night.svg"),
        1147 to DayNightPair("fog.svg", "fog.svg"),
        1150 to DayNightPair("partly-cloudy-day-drizzle.svg", "partly-cloudy-night-drizzle.svg"),
        1153 to DayNightPair("drizzle.svg", "drizzle.svg"),
        1168 to DayNightPair("drizzle.svg", "drizzle.svg"),
        1171 to DayNightPair("drizzle.svg", "drizzle.svg"),
        1180 to DayNightPair("partly-cloudy-day-rain.svg", "partly-cloudy-night-rain.svg"),
        1183 to DayNightPair("rain.svg", "rain.svg"),
        1186 to DayNightPair("partly-cloudy-day-rain.svg", "partly-cloudy-night-rain.svg"),
        1189 to DayNightPair("rain.svg", "rain.svg"),
        1192 to DayNightPair("rain.svg", "rain.svg"),
        1195 to DayNightPair("rain.svg", "rain.svg"),
        1198 to DayNightPair("sleet.svg", "sleet.svg"),
        1201 to DayNightPair("sleet.svg", "sleet.svg"),
        1204 to DayNightPair("sleet.svg", "sleet.svg"),
        1207 to DayNightPair("sleet.svg", "sleet.svg"),
        1210 to DayNightPair("partly-cloudy-day-snow.svg", "partly-cloudy-night-snow.svg"),
        1213 to DayNightPair("snow.svg", "snow.svg"),
        1216 to DayNightPair("partly-cloudy-day-snow.svg", "partly-cloudy-night-snow.svg"),
        1219 to DayNightPair("snow.svg", "snow.svg"),
        1222 to DayNightPair("snow.svg", "snow.svg"),
        1225 to DayNightPair("snow.svg", "snow.svg"),
        1237 to DayNightPair("hail.svg", "hail.svg"),
        1240 to DayNightPair("partly-cloudy-day-rain.svg", "partly-cloudy-night-rain.svg"),
        1243 to DayNightPair("rain.svg", "rain.svg"),
        1246 to DayNightPair("rain.svg", "rain.svg"),
        1249 to DayNightPair("partly-cloudy-day-sleet.svg", "partly-cloudy-night-sleet.svg"),
        1252 to DayNightPair("sleet.svg", "sleet.svg"),
        1255 to DayNightPair("partly-cloudy-day-snow.svg", "partly-cloudy-night-snow.svg"),
        1258 to DayNightPair("snow.svg", "snow.svg"),
        1261 to DayNightPair("partly-cloudy-day-hail.svg", "partly-cloudy-night-hail.svg"),
        1264 to DayNightPair("hail.svg", "hail.svg"),
        1273 to DayNightPair("thunderstorms-day-rain.svg", "thunderstorms-night-rain.svg"),
        1276 to DayNightPair("thunderstorms-rain.svg", "thunderstorms-rain.svg"),
        1279 to DayNightPair("thunderstorms-day-snow.svg", "thunderstorms-night-snow.svg"),
        1282 to DayNightPair("thunderstorms-snow.svg", "thunderstorms-snow.svg")
    )

    val YRNO_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("clearsky_day.png", "clearsky_night.png"),
        1003 to DayNightPair("partlycloudy_day.png", "partlycloudy_night.png"),
        1006 to DayNightPair("fair_day.png", "fair_night.png"),
        1009 to DayNightPair("cloudy.png", "cloudy.png"),
        1030 to DayNightPair("fog.png", "fog.png"),
        1063 to DayNightPair("lightrainshowers_day.png", "lightrainshowers_night.png"),
        1066 to DayNightPair("lightsnowshowers_day.png", "lightsnowshowers_night.png"),
        1069 to DayNightPair("lightsleetshowers_day.png", "lightsleetshowers_night.png"),
        1072 to DayNightPair("lightsleet.png", "lightsleet.png"),
        1087 to DayNightPair("rainshowersandthunder_day.png", "rainshowersandthunder_night.png"),
        1114 to DayNightPair("heavysnow.png", "heavysnow.png"),
        1117 to DayNightPair("heavysnow.png", "heavysnow.png"),
        1135 to DayNightPair("fog.png", "fog.png"),
        1147 to DayNightPair("fog.png", "fog.png"),
        1150 to DayNightPair("lightrainshowers_day.png", "lightrainshowers_night.png"),
        1153 to DayNightPair("lightrain.png", "lightrain.png"),
        1168 to DayNightPair("lightsleet.png", "lightsleet.png"),
        1171 to DayNightPair("heavysleet.png", "heavysleet.png"),
        1180 to DayNightPair("lightrainshowers_day.png", "lightrainshowers_night.png"),
        1183 to DayNightPair("lightrain.png", "lightrain.png"),
        1186 to DayNightPair("rainshowers_day.png", "rainshowers_night.png"),
        1189 to DayNightPair("rain.png", "rain.png"),
        1192 to DayNightPair("heavyrainshowers_day.png", "heavyrainshowers_night.png"),
        1195 to DayNightPair("heavyrain.png", "heavyrain.png"),
        1198 to DayNightPair("lightsleet.png", "lightsleet.png"),
        1201 to DayNightPair("heavysleet.png", "heavysleet.png"),
        1204 to DayNightPair("lightsleet.png", "lightsleet.png"),
        1207 to DayNightPair("heavysleet.png", "heavysleet.png"),
        1210 to DayNightPair("lightsnowshowers_day.png", "lightsnowshowers_night.png"),
        1213 to DayNightPair("lightsnow.png", "lightsnow.png"),
        1216 to DayNightPair("snowshowers_day.png", "snowshowers_night.png"),
        1219 to DayNightPair("snow.png", "snow.png"),
        1222 to DayNightPair("heavysnowshowers_day.png", "heavysnowshowers_night.png"),
        1225 to DayNightPair("heavysnow.png", "heavysnow.png"),
        1237 to DayNightPair("heavysleet.png", "heavysleet.png"),
        1240 to DayNightPair("lightrainshowers_day.png", "lightrainshowers_night.png"),
        1243 to DayNightPair("rainshowers_day.png", "rainshowers_night.png"),
        1246 to DayNightPair("heavyrainshowers_day.png", "heavyrainshowers_night.png"),
        1249 to DayNightPair("lightsleetshowers_day.png", "lightsleetshowers_night.png"),
        1252 to DayNightPair("heavysleetshowers_day.png", "heavysleetshowers_night.png"),
        1255 to DayNightPair("lightsnowshowers_day.png", "lightsnowshowers_night.png"),
        1258 to DayNightPair("heavysnowshowers_day.png", "heavysnowshowers_night.png"),
        1261 to DayNightPair("lightsleetshowers_day.png", "lightsleetshowers_night.png"),
        1264 to DayNightPair("heavysleetshowers_day.png", "heavysleetshowers_night.png"),
        1273 to DayNightPair("lightrainshowersandthunder_day.png", "lightrainshowersandthunder_night.png"),
        1276 to DayNightPair("heavyrainandthunder.png", "heavyrainandthunder.png"),
        1279 to DayNightPair("lightssnowshowersandthunder_day.png", "lightssnowshowersandthunder_night.png"),
        1282 to DayNightPair("heavysnowandthunder.png", "heavysnowandthunder.png")
    )

    val MAKIN_ICONS: Map<Int, DayNightPair> = mapOf(
        1000 to DayNightPair("clear-day.svg", "clear-night.svg"),
        1003 to DayNightPair("cloudy-1-day.svg", "cloudy-1-night.svg"),
        1006 to DayNightPair("cloudy-2-day.svg", "cloudy-2-night.svg"),
        1009 to DayNightPair("cloudy.svg", "cloudy.svg"),
        1030 to DayNightPair("haze-day.svg", "haze-night.svg"),
        1063 to DayNightPair("rainy-1-day.svg", "rainy-1-night.svg"),
        1066 to DayNightPair("snowy-1-day.svg", "snowy-1-night.svg"),
        1069 to DayNightPair("rain-and-sleet-mix.svg", "rain-and-sleet-mix.svg"),
        1072 to DayNightPair("frost-day.svg", "frost-night.svg"),
        1087 to DayNightPair("isolated-thunderstorms-day.svg", "isolated-thunderstorms-night.svg"),
        1114 to DayNightPair("snowy-3.svg", "snowy-3.svg"),
        1117 to DayNightPair("snowy-3.svg", "snowy-3.svg"),
        1135 to DayNightPair("fog-day.svg", "fog-night.svg"),
        1147 to DayNightPair("fog.svg", "fog.svg"),
        1150 to DayNightPair("rainy-1-day.svg", "rainy-1-night.svg"),
        1153 to DayNightPair("rainy-1.svg", "rainy-1.svg"),
        1168 to DayNightPair("frost.svg", "frost.svg"),
        1171 to DayNightPair("frost.svg", "frost.svg"),
        1180 to DayNightPair("rainy-1-day.svg", "rainy-1-night.svg"),
        1183 to DayNightPair("rainy-1.svg", "rainy-1.svg"),
        1186 to DayNightPair("rainy-2-day.svg", "rainy-2-night.svg"),
        1189 to DayNightPair("rainy-2.svg", "rainy-2.svg"),
        1192 to DayNightPair("rainy-3-day.svg", "rainy-3-night.svg"),
        1195 to DayNightPair("rainy-3.svg", "rainy-3.svg"),
        1198 to DayNightPair("rain-and-sleet-mix.svg", "rain-and-sleet-mix.svg"),
        1201 to DayNightPair("rain-and-sleet-mix.svg", "rain-and-sleet-mix.svg"),
        1204 to DayNightPair("rain-and-snow-mix.svg", "rain-and-snow-mix.svg"),
        1207 to DayNightPair("snow-and-sleet-mix.svg", "snow-and-sleet-mix.svg"),
        1210 to DayNightPair("snowy-1-day.svg", "snowy-1-night.svg"),
        1213 to DayNightPair("snowy-1.svg", "snowy-1.svg"),
        1216 to DayNightPair("snowy-2-day.svg", "snowy-2-night.svg"),
        1219 to DayNightPair("snowy-2.svg", "snowy-2.svg"),
        1222 to DayNightPair("snowy-3-day.svg", "snowy-3-night.svg"),
        1225 to DayNightPair("snowy-3.svg", "snowy-3.svg"),
        1237 to DayNightPair("hail.svg", "hail.svg"),
        1240 to DayNightPair("rainy-1-day.svg", "rainy-1-night.svg"),
        1243 to DayNightPair("rainy-2-day.svg", "rainy-2-night.svg"),
        1246 to DayNightPair("rainy-3.svg", "rainy-3.svg"),
        1249 to DayNightPair("rain-and-sleet-mix.svg", "rain-and-sleet-mix.svg"),
        1252 to DayNightPair("rain-and-sleet-mix.svg", "rain-and-sleet-mix.svg"),
        1255 to DayNightPair("snowy-1-day.svg", "snowy-1-night.svg"),
        1258 to DayNightPair("snowy-3-day.svg", "snowy-3-night.svg"),
        1261 to DayNightPair("hail.svg", "hail.svg"),
        1264 to DayNightPair("hail.svg", "hail.svg"),
        1273 to DayNightPair("scattered-thunderstorms-day.svg", "scattered-thunderstorms-night.svg"),
        1276 to DayNightPair("thunderstorms.svg", "thunderstorms.svg"),
        1279 to DayNightPair("scattered-thunderstorms-day.svg", "scattered-thunderstorms-night.svg"),
        1282 to DayNightPair("severe-thunderstorm.svg", "severe-thunderstorm.svg")
    )

    fun mapWmoToWeatherApiCode(wmo: Int): Int = when (wmo) {
        0 -> 1000
        1, 2 -> 1003
        3 -> 1006
        45 -> 1135
        48 -> 1147
        51, 53, 55 -> 1153
        56, 57 -> 1168
        61 -> 1183
        63 -> 1189
        65 -> 1195
        66, 67 -> 1198
        71 -> 1213
        73 -> 1219
        75 -> 1225
        77 -> 1237
        80 -> 1240
        81 -> 1243
        82 -> 1246
        85 -> 1255
        86 -> 1258
        95 -> 1273
        96, 99 -> 1276
        else -> 1006
    }

    val WEATHER_PROVIDERS: List<WeatherProviderOption> = listOf(
        WeatherProviderOption(
            id = "open_meteo",
            name = "Open-Meteo",
            subtitle = "Bez klucza · ECMWF / ICON · 11 dni + jakość powietrza"
        ),
        WeatherProviderOption(
            id = "yr_no",
            name = "yr.no (MET Norway)",
            subtitle = "Bez klucza · CC BY 4.0 · Norweski Instytut Meteo + Open-Meteo"
        ),
        WeatherProviderOption(
            id = "wttr_in",
            name = "wttr.in",
            subtitle = "Bez klucza · JSON j1 · prognoza + dopełnienie Open-Meteo"
        ),
        WeatherProviderOption(
            id = "bright_sky",
            name = "Bright Sky (DWD)",
            subtitle = "Bez klucza · Niemiecka Służba Meteo (MOSMIX) + Open-Meteo"
        ),
        WeatherProviderOption(
            id = "seven_timer",
            name = "7Timer! (NOAA/GFS)",
            subtitle = "Bez klucza · Globalny model GFS + dopełnienie Open-Meteo"
        ),
        WeatherProviderOption(
            id = "weather_api",
            name = "WeatherAPI.com",
            subtitle = "Wymaga własnego klucza API + dopełnienie Open-Meteo",
            requiresKey = true
        )
    )
}
