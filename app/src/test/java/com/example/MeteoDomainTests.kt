package com.example

import com.example.domain.ActivityParser
import com.example.domain.PlanGenerator
import com.example.domain.PlanGeneratorInput
import com.example.domain.RunnerMath
import com.example.domain.TrainingLoad
import com.example.model.PlanGoalType
import com.example.model.PlanSurface
import com.example.model.RunnerProfile
import com.example.model.RunnerRecords
import com.example.model.RunnerRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteoDomainTests {

    private val defaultProfile = RunnerProfile(
        name = "Tester",
        gender = "M",
        weight = 72.0,
        height = 180.0,
        hrRest = 52,
        hrMax = 190,
        easyPace = "05:30"
    )

    @Test
    fun `runner math parses and formats times and pace accurately`() {
        assertEquals(2730, RunnerMath.timeStringToSeconds("45:30"))
        assertEquals(3900, RunnerMath.timeStringToSeconds("1:05:00"))
        assertEquals("45:30", RunnerMath.secondsToTimeString(2730))
        assertEquals("1:05:00", RunnerMath.secondsToTimeString(3900))
        assertEquals("5:00/km", RunnerMath.formatPace(3000, 10.0))
    }

    @Test
    fun `runner math computes Karvonen HR zones and Golden Hour`() {
        val zones = RunnerMath.calculateDefaultHrZones(50, 190)
        assertEquals(5, zones.size)
        // Z1: 50 + 140*0.5 = 120 .. 50 + 140*0.6 = 134
        assertEquals(120, zones[0].hrMin)
        assertEquals(134, zones[0].hrMax)
        assertEquals(190, zones[4].hrMax)

        val golden = RunnerMath.getGoldenHourWindow("06:00", "20:00")
        assertEquals("05:35–06:35", golden.dawnWindow)
        assertEquals("19:20–20:25", golden.duskWindow)
        assertEquals("14h 0m", golden.dayLengthLabel)
    }

    @Test
    fun `runner math computes hydration plan and VDOT`() {
        val cool = RunnerMath.calculateHydrationPlan(10.0, 6.0, 10.0, 70.0, 60, "easy", 60, 2.0, true)
        val hot = RunnerMath.calculateHydrationPlan(28.0, 19.0, 5.0, 70.0, 90, "tempo", 75, 7.0, true)
        assertTrue(hot.hourlyMl > cool.hourlyMl)
        assertTrue(hot.totalMl > cool.totalMl)
        assertTrue(hot.sodiumMg > 0)

        val vdot10k = RunnerMath.vdotFromRace(10.0, 2400) // 40:00 10k -> ~51.9 VDOT
        assertNotNull(vdot10k)
        assertTrue(vdot10k!! in 48.0..56.0)
        val backSec = RunnerMath.raceSecondsFromVdot(vdot10k, 10.0)
        assertTrue(kotlin.math.abs(backSec - 2400) <= 3)
    }

    @Test
    fun `training load computes TRIMP, ATL CTL TSB and 80-20 model`() {
        val today = RunnerMath.localDateStr()
        val run1 = RunnerRun(
            id = "r1",
            date = today,
            km = 10.0,
            sec = 3000,
            paceSec = 300,
            timeStr = "50:00",
            type = "easy",
            avgHr = 148
        )
        val run2 = RunnerRun(
            id = "r2",
            date = PlanGenerator.addDaysToIso(today, -3),
            km = 8.0,
            sec = 2160,
            paceSec = 270,
            timeStr = "36:00",
            type = "tempo",
            avgHr = 172
        )
        val trimp1 = TrainingLoad.calculateRunTrimp(run1, defaultProfile)
        val trimp2 = TrainingLoad.calculateRunTrimp(run2, defaultProfile)
        assertTrue(trimp1 > 20.0)
        assertTrue(trimp2 > 20.0)

        val (metrics, series) = TrainingLoad.calculateRunalyzeAnalysis(listOf(run1, run2), defaultProfile)
        assertEquals(2, metrics.totalRunsWithTrimp)
        assertEquals(2, metrics.hasHrRunsCount)
        assertTrue(metrics.atl > 0)
        assertTrue(metrics.ctl > 0)
        assertTrue(series.isNotEmpty())

        val weekly = TrainingLoad.calculateWeeklyTrainingModel(listOf(run1, run2), defaultProfile, 7)
        assertEquals(2, weekly.runsCount)
        assertEquals(100, weekly.lowPct + weekly.modPct + weekly.highPct)
    }

    @Test
    fun `plan generator builds plan, shifts dates and moves workouts`() {
        val start = "2026-05-04"
        val plan = PlanGenerator.generateLocalTrainingPlan(
            input = PlanGeneratorInput(
                goalType = PlanGoalType.RACE,
                surface = PlanSurface.MIXED,
                startDate = start,
                distanceKm = 21.097,
                distanceLabel = "Półmaraton",
                weeksCount = 6,
                daysPerWeek = 4,
                targetTimeStr = "1:40:00",
                targetElevationM = 350
            ),
            profile = defaultProfile,
            runs = emptyList(),
            records = RunnerRecords(d10k = "44:30"),
            runalyze = TrainingLoad.calculateRunalyzeAnalysis(emptyList(), defaultProfile).first
        )
        assertEquals(6, plan.weeks.size)
        assertEquals(start, plan.startDate)
        assertTrue(plan.weeks.all { it.workouts.size == 4 && it.totalKm > 0 })

        val shifted = PlanGenerator.shiftPlanStartDate(plan, "2026-05-11")
        assertEquals("2026-05-11", shifted.startDate)
        assertEquals("2026-05-11", shifted.weeks.first().startDate)

        val firstWorkout = shifted.weeks.first().workouts.first()
        val targetDate = "2026-05-13"
        val moved = PlanGenerator.moveWorkoutInPlan(shifted, 1, firstWorkout.id, targetDate)
        val movedBack = moved.weeks.first().workouts.firstOrNull { it.id == firstWorkout.id }
        assertNotNull(movedBack)
        assertEquals(targetDate, movedBack!!.date)
    }

    @Test
    fun `activity parser parses CSV and detects duplicates`() {
        val csv = """
            Activity Date,Activity Name,Activity Type,Distance,Moving Time,Average Heart Rate
            2026-05-02,Bieg testowy,Running,10.5,52:30,154
            2026-05-01,Poranny Bieg,Running,5.0,26:00,142
        """.trimIndent()
        val csvRes = ActivityParser.parseCsvContent(csv, "garmin.csv")
        assertEquals(2, csvRes.size)
        assertEquals(10.5, csvRes[0].km, 0.01)
        assertEquals(3150, csvRes[0].sec)
        assertEquals(154, csvRes[0].avgHr)

        val existing = listOf(
            RunnerRun(
                id = "e1",
                date = "2026-05-02",
                km = 10.5,
                sec = 3150,
                paceSec = 300,
                timeStr = "52:30",
                type = "easy"
            )
        )
        assertTrue(ActivityParser.isDuplicateRun(csvRes[0], existing))
        assertFalse(ActivityParser.isDuplicateRun(csvRes[1], existing))
    }

    @Test
    fun `rso service resolves active polish province and ignores foreign locations`() {
        val warsaw = com.example.model.WeatherLocation(
            name = "Warszawa",
            region = "Mazowieckie",
            country = "Poland",
            lat = 52.2297,
            lon = 21.0122
        )
        assertEquals(
            com.example.model.VoivodeshipId.MAZOWIECKIE,
            com.example.data.network.RsoService.resolveLocationVoivodeship(warsaw)
        )

        val gdanskByCoords = com.example.model.WeatherLocation(
            name = "Gdańsk",
            region = "",
            country = "Polska",
            lat = 54.352,
            lon = 18.6466
        )
        assertEquals(
            com.example.model.VoivodeshipId.POMORSKIE,
            com.example.data.network.RsoService.resolveLocationVoivodeship(gdanskByCoords)
        )

        val london = com.example.model.WeatherLocation(
            name = "London",
            region = "Greater London",
            country = "United Kingdom",
            lat = 51.5072,
            lon = -0.1276
        )
        assertEquals(null, com.example.data.network.RsoService.resolveLocationVoivodeship(london))

        assertEquals(
            com.example.data.local.NotificationSoundPreset.RADAR,
            com.example.data.local.NotificationSoundPreset.fromWire("radar")
        )
    }

    @Test
    fun `all 8 weather icon sets resolve authentic urls and sanitize svg markup`() {
        val cdnSample = "//cdn.weatherapi.com/weather/64x64/day/116.png"

        assertEquals(
            "file:///android_asset/weather-icons/day/116.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.LOCAL,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "file:///android_asset/weather-icons/night/113.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.LOCAL,
                1000,
                isDay = false
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/bignutty/google-weather-icons@main/icons/weather/flat/partly_cloudy_day.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.GOOGLE,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/npm/@bybas/weather-icons@2.0.0/production/fill/all/partly-cloudy-day.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.METEOCONS,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/npm/@bybas/weather-icons@2.0.0/production/line/all/partly-cloudy-night.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.METEOCONS_LINE,
                1003,
                isDay = false
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/metno/weathericons@main/weather/png/partlycloudy_day.png",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.YRNO,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/Tomorrow-IO-API/tomorrow-weather-codes@master/V2_icons/large/png/11010_partly_cloudy_large@2x.png",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.TOMORROW,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/Makin-Things/weather-icons@master/animated/cloudy-1-day.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.MAKIN,
                1003,
                isDay = true
            )
        )
        assertEquals(
            "https://cdn.weatherapi.com/weather/128x128/day/116.png",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.API,
                1003,
                isDay = true,
                cdnUrl = cdnSample
            )
        )

        // Fog/smog text override across external & local packs
        assertEquals(
            "https://cdn.jsdelivr.net/gh/bignutty/google-weather-icons@main/icons/weather/flat/haze_fog_dust_smoke.svg",
            com.example.ui.components.resolveWeatherIconPrimaryUrl(
                com.example.model.IconSetMode.GOOGLE,
                1000,
                isDay = true,
                text = "Gęsta mgła"
            )
        )
        assertEquals(
            "file:///android_asset/weather-icons/night/248.svg",
            com.example.ui.components.resolveLocalWeatherIconAssetUrl(
                code = 1000,
                isDay = false,
                text = "Smog / zadymienie"
            )
        )

        // SVG sanitization for Google dip units, evenOdd casing & drop shadow filter stripping
        val rawGoogleSvg = "<svg width=\"48.0dip\" height=\"48.0dip\"><defs><filter id=\"b\"><feGaussianBlur/></filter></defs><g filter=\"url(#b)\"><path fill-rule=\"evenOdd\"/></g></svg>"
        val cleaned = com.example.ui.components.sanitizeSvgMarkup(rawGoogleSvg)
        assertTrue(cleaned.contains("width=\"48.0px\""))
        assertTrue(cleaned.contains("fill-rule=\"evenodd\""))
        assertFalse(cleaned.contains("<filter"))
        assertFalse(cleaned.contains("filter=\"url(#b)\""))
    }

    @Test
    fun `system notifier formats status bar temp label and ongoing weather copy`() {
        assertEquals("14°", com.example.data.local.MeteoSystemNotifier.formatStatusTempLabel(14.4))
        assertEquals("-3°", com.example.data.local.MeteoSystemNotifier.formatStatusTempLabel(-2.7))

        val weather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(
                name = "Kraków",
                region = "Malopolskie",
                country = "Poland",
                lat = 50.06,
                lon = 19.94,
                localtime = "2026-06-10 14:25"
            ),
            current = com.example.model.WeatherCurrent(
                tempC = 21.6,
                feelslikeC = 20.9,
                windKph = 12.2,
                pressureMb = 1015.0,
                precipMm = 0.0,
                humidity = 54,
                uv = 5.0,
                isDay = 1,
                condition = com.example.model.WeatherCondition(code = 1000, text = "Sunny")
            ),
            forecastDays = emptyList()
        )
        assertEquals("Kraków · 22°C", com.example.data.local.MeteoSystemNotifier.formatOngoingTitle(weather))
        val body = com.example.data.local.MeteoSystemNotifier.formatOngoingBody(weather)
        assertTrue(body.contains("Odczuw. 21°C"))
        assertTrue(body.contains("12 km/h"))
    }

    @Test
    fun `background evaluator picks RSO alert, storm risk, heavy rain, and null when calm`() {
        val loc = com.example.model.WeatherLocation(
            name = "Warszawa",
            region = "Mazowieckie",
            country = "Poland",
            lat = 52.23,
            lon = 21.01,
            localtime = "2026-06-10 12:00"
        )
        val calmCurrent = com.example.model.WeatherCurrent(
            tempC = 19.0,
            feelslikeC = 19.0,
            windKph = 10.0,
            pressureMb = 1016.0,
            precipMm = 0.0,
            humidity = 50,
            uv = 4.0,
            isDay = 1,
            condition = com.example.model.WeatherCondition(code = 1000, text = "Clear")
        )
        val dryHours = listOf(
            com.example.model.WeatherHour(
                time = "2026-06-10 13:00",
                tempC = 20.0,
                feelslikeC = 20.0,
                windKph = 12.0,
                precipMm = 0.0,
                chanceOfRain = 10,
                humidity = 48,
                isDay = 1,
                condition = com.example.model.WeatherCondition(code = 1000, text = "Clear")
            )
        )
        val calmWeather = com.example.model.WeatherApiResponse(
            location = loc,
            current = calmCurrent,
            forecastDays = listOf(
                com.example.model.WeatherForecastDay(
                    date = "2026-06-10",
                    day = com.example.model.WeatherDaySummary(22.0, 14.0, 15.0, 0.0, 10, calmCurrent.condition),
                    astro = com.example.model.WeatherAstro("04:20", "20:55"),
                    hour = dryHours
                )
            )
        )

        val fixedNow = java.time.ZonedDateTime.of(2026, 6, 10, 12, 0, 0, 0, java.time.ZoneId.of("Europe/Warsaw"))
            .toInstant().toEpochMilli()

        // Calm -> null
        assertEquals(
            null,
            com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(calmWeather, emptyList(), null, fixedNow)
        )

        // Heavy rain -> rain candidate
        val rainWeather = calmWeather.copy(
            forecastDays = listOf(
                calmWeather.forecastDays.first().copy(
                    hour = listOf(dryHours.first().copy(precipMm = 4.2, chanceOfRain = 90))
                )
            )
        )
        val rainCandidate = com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(rainWeather, emptyList(), null, fixedNow)
        assertNotNull(rainCandidate)
        assertTrue(rainCandidate!!.signature.startsWith("rain:"))

        // Storm -> storm candidate beats rain
        val storm = com.example.model.ConvectiveStormTelemetry(
            loaded = true,
            isStormNow = false,
            stormProbabilityScore = 82,
            maxCape24h = 1650,
            convectiveRisk = "high"
        )
        val stormCandidate = com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(rainWeather, emptyList(), storm, fixedNow)
        assertNotNull(stormCandidate)
        assertTrue(stormCandidate!!.signature.startsWith("storm:"))
        assertTrue(stormCandidate.urgent)

        // RSO alert in active province beats storm/rain
        val rso = com.example.model.RegionalAlert(
            id = "rso_1",
            source = "IMGW-PIB",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Burze z gradem 2 stopnia",
            shortcut = "Burze",
            content = "Silne burze",
            severity = com.example.model.RegionalAlertSeverity.MEDIUM,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-11T00:00:00Z"
        )
        val rsoCandidate = com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(
            rainWeather,
            listOf(rso),
            storm,
            nowTick = 1781092800000L // 2026-06-10T12:00:00Z
        )
        assertNotNull(rsoCandidate)
        assertEquals("rso:rso_1:mazowieckie", rsoCandidate!!.signature)
    }

    @Test
    fun `ongoing notification formats warning under conditions with title and degree`() {
        val weather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(
                name = "Gdańsk",
                region = "Pomorskie",
                country = "Polska",
                lat = 54.35,
                lon = 18.65,
                localtime = "2026-06-10 15:30"
            ),
            current = com.example.model.WeatherCurrent(
                tempC = 18.0,
                feelslikeC = 17.0,
                windKph = 28.0,
                pressureMb = 1010.0,
                precipMm = 1.2,
                humidity = 75,
                uv = 3.0,
                isDay = 1,
                condition = com.example.model.WeatherCondition(code = 1063, text = "Przelotny deszcz")
            ),
            forecastDays = emptyList()
        )
        val alert = com.example.model.RegionalAlert(
            id = "alert_wind",
            source = "IMGW",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Silny wiatr",
            shortcut = "Wiatr",
            content = "Prognozuje się wystąpienie silnego wiatru o średniej prędkości do 65 km/h",
            severity = com.example.model.RegionalAlertSeverity.MEDIUM,
            degree = 2,
            provinces = listOf(com.example.model.VoivodeshipId.POMORSKIE),
            validFrom = "2026-06-10T12:00:00Z",
            validTo = "2026-06-10T22:00:00Z"
        )

        val shortLabel = com.example.data.local.MeteoSystemNotifier.extractActiveWarningShortLabel(
            weather = weather,
            rsoAlerts = listOf(alert),
            nowTick = 1781094000000L // 2026-06-10T12:20:00Z
        )
        assertEquals("Silny wiatr (2°)", shortLabel)

        val formattedBody = com.example.data.local.MeteoSystemNotifier.formatOngoingBody(weather, shortLabel)
        assertTrue(formattedBody.contains("Przelotne opady deszczu"))
        assertTrue(formattedBody.contains("\n⚠️ Silny wiatr (2°)"))
        // Confirms it only contains title and degree, not the full long content
        assertFalse(formattedBody.contains("Prognozuje się wystąpienie"))
    }

    @Test
    fun `runner hub removes umiarkowane warunki and keeps only actual assessment`() {
        val hours = (0..23).map { h ->
            com.example.model.WeatherHour(
                time = String.format(java.util.Locale.US, "2026-06-10 %02d:00", h),
                tempC = 29.0,
                feelslikeC = 31.0,
                windKph = 30.0,
                precipMm = 0.0,
                humidity = 60,
                isDay = 1,
                condition = com.example.model.WeatherCondition(code = 1000, text = "Upalnie")
            )
        }
        val days = listOf(
            com.example.model.WeatherForecastDay(
                date = "2026-06-10",
                day = com.example.model.WeatherDaySummary(30.0, 20.0, 35.0, 0.0, 10, com.example.model.WeatherCondition(1000, "Upalnie")),
                astro = com.example.model.WeatherAstro("04:30", "21:00"),
                hour = hours
            )
        )
        val window = com.example.domain.RunnerMath.findBestRunningWindow(
            hours = hours,
            days = days,
            aqi = 2,
            fallbackChance = 10,
            fallbackTotalMm = 0.0
        )
        // Badge is empty instead of "Umiarkowane warunki"
        assertEquals("", window.badge)
        assertFalse(window.badge.contains("Umiarkowane warunki"))
        // Text contains only the actual score assessment
        assertTrue(window.text.startsWith("Aktualna ocena:"))
    }

    @Test
    fun `default telemetry order places precip chart below temp chart`() {
        val order = com.example.data.network.LayoutOrder.DEFAULT_WEATHER_TELEMETRY_ORDER
        val tempIdx = order.indexOf(com.example.model.WeatherTelemetryWidgetId.TEMP_CHART)
        val precipIdx = order.indexOf(com.example.model.WeatherTelemetryWidgetId.PRECIP_CHART)

        assertTrue(tempIdx >= 0)
        assertTrue(precipIdx >= 0)
        assertTrue("Opady (24h) muszą być poniżej krzywej temperatur", precipIdx > tempIdx)
        assertEquals(com.example.data.local.NotificationSoundPreset.SYSTEM, com.example.data.local.NotificationSoundPreset.fromWire("system"))
    }

    @Test
    fun `weather providers catalog contains all keyless and keyed sources`() {
        val providers = com.example.model.WeatherConstants.WEATHER_PROVIDERS
        val ids = providers.map { it.id }
        assertTrue(ids.contains("open_meteo"))
        assertTrue(ids.contains("yr_no"))
        assertTrue(ids.contains("wttr_in"))
        assertTrue(ids.contains("bright_sky"))
        assertFalse(ids.contains("visual_crossing"))
        assertTrue(ids.contains("seven_timer"))
        assertTrue(ids.contains("weather_api"))
        val keylessCount = providers.count { !it.requiresKey }
        assertTrue("Powinno być co najmniej 5 dostawców bez wymaganego klucza API", keylessCount >= 5)
    }

    @Test
    fun `regional alerts narrow by powiat TERYT and preserve distinct powiats in same voivodeship`() {
        val warszawa = com.example.model.WeatherLocation(
            name = "Warszawa",
            region = "Mazowieckie",
            country = "Polska",
            lat = 52.2297,
            lon = 21.0122,
            county = "Warszawa",
            terytPowiat = "1465"
        )
        val piaseczno = com.example.model.WeatherLocation(
            name = "Piaseczno",
            region = "Mazowieckie",
            country = "Polska",
            lat = 52.0736,
            lon = 21.0269,
            county = "powiat piaseczyński",
            terytPowiat = "1418"
        )
        val now = 1781092800000L // 2026-06-10T12:00:00Z

        // Two alerts in the same voivodeship (Mazowieckie) for the same phenomenon ("Silny wiatr"),
        // targeting different powiats + one province-wide frost alert without powiat restriction
        val windPiasecznoOnly = com.example.model.RegionalAlert(
            id = "imgw-m-piaseczno",
            source = "IMGW-Meteo",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Silny wiatr",
            shortcut = "1 stopnia",
            content = "Silny wiatr w powiecie piaseczyńskim",
            severity = com.example.model.RegionalAlertSeverity.LOW,
            degree = 1,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-10T22:00:00Z",
            terytPowiats = listOf("1418")
        )
        val windWarszawaOnly = com.example.model.RegionalAlert(
            id = "imgw-m-warszawa",
            source = "IMGW-Meteo",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Silny wiatr",
            shortcut = "2 stopnia",
            content = "Silny wiatr w Warszawie",
            severity = com.example.model.RegionalAlertSeverity.MEDIUM,
            degree = 2,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-10T22:00:00Z",
            terytPowiats = listOf("1465")
        )
        val provinceWideHeat = com.example.model.RegionalAlert(
            id = "rso-wide",
            source = "RSO",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Upał",
            shortcut = "IMGW-PIB",
            content = "Dotyczy całego województwa mazowieckiego",
            severity = com.example.model.RegionalAlertSeverity.LOW,
            degree = 1,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-10T22:00:00Z"
        )

        val globalResolved = com.example.data.network.RsoService.resolveRegionalAlerts(
            listOf(windPiasecznoOnly, windWarszawaOnly, provinceWideHeat),
            now
        )
        assertEquals(3, globalResolved.size)

        val resolvedWarszawa = com.example.data.network.RsoService.resolveAlertsForLocation(
            globalResolved,
            warszawa,
            now
        )
        assertEquals(listOf("imgw-m-warszawa", "rso-wide"), resolvedWarszawa.map { it.id })

        val resolvedPiaseczno = com.example.data.network.RsoService.resolveAlertsForLocation(
            globalResolved,
            piaseczno,
            now
        )
        assertEquals(listOf("imgw-m-piaseczno", "rso-wide"), resolvedPiaseczno.map { it.id })

        // Background evaluator & Ongoing Notifier should NOT fire piaseczno-only alert for Warszawa
        val calmCurrent = com.example.model.WeatherCurrent(
            tempC = 20.0,
            feelslikeC = 20.0,
            windKph = 10.0,
            pressureMb = 1015.0,
            precipMm = 0.0,
            humidity = 50,
            uv = 3.0,
            isDay = 1,
            condition = com.example.model.WeatherCondition(1000, "Clear")
        )
        val warszawaWeather = com.example.model.WeatherApiResponse(
            location = warszawa,
            current = calmCurrent,
            forecastDays = emptyList()
        )
        assertEquals(
            null,
            com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(
                warszawaWeather,
                listOf(windPiasecznoOnly),
                null,
                now
            )
        )
        assertEquals(
            null,
            com.example.data.local.MeteoSystemNotifier.extractActiveWarningShortLabel(
                warszawaWeather,
                listOf(windPiasecznoOnly),
                now
            )
        )
    }

    @Test
    fun `rso powiat name matching handles Polish inflection and avoids wrong powiat`() {
        val zakopane = com.example.model.WeatherLocation(
            name = "Zakopane",
            region = "Małopolskie",
            country = "Polska",
            lat = 49.2992,
            lon = 19.9496,
            county = "powiat tatrzański"
        )
        val krakow = com.example.model.WeatherLocation(
            name = "Kraków",
            region = "Małopolskie",
            country = "Polska",
            lat = 50.0647,
            lon = 19.9450,
            county = "Kraków"
        )
        val tatryNotice = com.example.model.RegionalAlert(
            id = "rso-tatry",
            source = "RSO",
            category = com.example.model.RegionalAlertCategory.ROAD,
            title = "Utrudnienia w ruchu",
            shortcut = "Zamknięta droga w powiecie tatrzańskim",
            content = "Dotyczy powiatu tatrzańskiego.",
            severity = com.example.model.RegionalAlertSeverity.INFO,
            provinces = listOf(com.example.model.VoivodeshipId.MALOPOLSKIE),
            validFrom = "2026-06-10T08:00:00Z",
            validTo = "2026-06-10T20:00:00Z",
            powiatNames = listOf("tatrzanskiego")
        )
        assertTrue(com.example.data.network.RsoService.alertMatchesLocation(tatryNotice, zakopane))
        assertFalse(com.example.data.network.RsoService.alertMatchesLocation(tatryNotice, krakow))
    }

    @Test
    fun `widget icon mapper maps all condition codes and text fallbacks correctly`() {
        assertEquals(com.example.R.drawable.ic_weather_sun, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1000, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_moon, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1000, isDay = false))
        assertEquals(com.example.R.drawable.ic_weather_cloudy_day, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1003, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_cloudy_night, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1003, isDay = false))
        assertEquals(com.example.R.drawable.ic_weather_cloudy, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1006, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_overcast, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1009, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_fog, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1135, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_freezing_fog, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1147, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_drizzle, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1153, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_rain_day, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1186, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_rain_night, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1186, isDay = false))
        assertEquals(com.example.R.drawable.ic_weather_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1189, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_heavy_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1195, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_freezing_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1198, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_freezing_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1201, isDay = false))
        assertEquals(com.example.R.drawable.ic_weather_freezing_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1168, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_freezing_rain, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1072, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_sleet, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1204, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_snow_day, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1066, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_snow_night, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1066, isDay = false))
        assertEquals(com.example.R.drawable.ic_weather_snow, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1213, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_blizzard, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1117, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_hail, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1237, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_thunder, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1087, isDay = true))
        assertEquals(com.example.R.drawable.ic_weather_thunder_snow, com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1279, isDay = false))
        assertEquals(
            com.example.R.drawable.ic_weather_freezing_rain,
            com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(9999, isDay = true, condText = "Marznący deszcz")
        )
        assertEquals(
            com.example.R.drawable.ic_weather_freezing_rain,
            com.example.widget.WidgetIconMapper.mapConditionToGlanceIcon(1000, isDay = true, condText = "Marznący deszcz")
        )
    }

    @Test
    fun `widget opacity percent is constrained within 0 to 100 range`() {
        assertEquals(0, (-10).coerceIn(0, 100))
        assertEquals(50, 50.coerceIn(0, 100))
        assertEquals(100, 150.coerceIn(0, 100))
    }

    @Test
    fun `widget alert helper includes upcoming and active RSO warnings with proper priority`() {
        val warszawa = com.example.model.WeatherLocation(
            name = "Warszawa",
            region = "Mazowieckie",
            country = "Polska",
            lat = 52.2297,
            lon = 21.0122,
            terytPowiat = "1465"
        )
        val weather = com.example.model.WeatherApiResponse(
            location = warszawa,
            current = com.example.model.WeatherCurrent(
                tempC = 20.0,
                feelslikeC = 20.0,
                windKph = 15.0,
                pressureMb = 1014.0,
                precipMm = 0.0,
                humidity = 55,
                uv = 4.0,
                isDay = 1,
                condition = com.example.model.WeatherCondition(1000, "Clear")
            ),
            forecastDays = emptyList()
        )
        val now = 1781092800000L // 2026-06-10T12:00:00Z

        // 1. Only upcoming alert -> included with isUpcoming = true
        val upcomingStorm = com.example.model.RegionalAlert(
            id = "up-1",
            source = "IMGW-Meteo",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Burze",
            shortcut = "1 stopnia",
            content = "Nadchodzące burze",
            severity = com.example.model.RegionalAlertSeverity.LOW,
            degree = 1,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T16:00:00Z",
            validTo = "2026-06-10T23:00:00Z",
            terytPowiats = listOf("1465")
        )
        val upcomingRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(upcomingStorm), now)
        assertEquals(1, upcomingRes.level)
        assertTrue(upcomingRes.isUpcoming)
        assertEquals("Burze", upcomingRes.title)
        assertEquals("Wkrótce 1°", upcomingRes.badgeText)

        // 2. Active alert beats upcoming of equal degree
        val ongoingWind = upcomingStorm.copy(
            id = "on-1",
            title = "Silny wiatr",
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-10T18:00:00Z"
        )
        val equalTieRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(upcomingStorm, ongoingWind), now)
        assertEquals(1, equalTieRes.level)
        assertFalse(equalTieRes.isUpcoming)
        assertEquals("Silny wiatr", equalTieRes.title)
        assertEquals("1° Ostrz.", equalTieRes.badgeText)

        // 3. Higher-severity upcoming alert beats lower-severity ongoing alert
        val upcomingSevere = ongoingWind.copy(
            id = "up-3",
            title = "Nawałnice i grad",
            severity = com.example.model.RegionalAlertSeverity.HIGH,
            degree = 3,
            validFrom = "2026-06-10T15:00:00Z",
            validTo = "2026-06-11T00:00:00Z"
        )
        val higherUpcomingRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(ongoingWind, upcomingSevere), now)
        assertEquals(3, higherUpcomingRes.level)
        assertTrue(higherUpcomingRes.isUpcoming)
        assertEquals("Wkrótce 3°", higherUpcomingRes.badgeText)

        // 4. Info alert status resolves to level 4
        val infoRso = com.example.model.RegionalAlert(
            id = "info-1",
            source = "RSO",
            category = com.example.model.RegionalAlertCategory.HYDRO,
            title = "Komunikat hydrologiczny",
            shortcut = "Info",
            content = "Stan wód w normie",
            severity = com.example.model.RegionalAlertSeverity.INFO,
            degree = null,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T09:00:00Z",
            validTo = "2026-06-10T20:00:00Z"
        )
        val infoRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(infoRso), now)
        assertEquals(4, infoRes.level)
        assertFalse(infoRes.isUpcoming)
        assertEquals("Alert", infoRes.badgeText)

        // 5. Expired alert -> level 0 (calm)
        val expired = upcomingStorm.copy(
            id = "exp-1",
            validFrom = "2026-06-09T10:00:00Z",
            validTo = "2026-06-10T08:00:00Z"
        )
        val calmRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(expired), now)
        assertEquals(0, calmRes.level)
        assertFalse(calmRes.isUpcoming)
        assertEquals("Brak alertów", calmRes.badgeText)
    }

    @Test
    fun `active RCB alert always has highest priority across widgets and push evaluator`() {
        val weather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(
                name = "Warszawa",
                region = "Mazowieckie",
                country = "Poland",
                lat = 52.23,
                lon = 21.01
            ),
            current = com.example.model.WeatherCurrent(
                tempC = 18.0,
                feelslikeC = 18.0,
                humidity = 50,
                windKph = 12.0,
                pressureMb = 1015.0,
                precipMm = 0.0,
                cloud = 10,
                uv = 2.0,
                isDay = 1,
                condition = com.example.model.WeatherCondition(1000, "Clear")
            ),
            forecastDays = emptyList()
        )
        val now = 1781092800000L // 2026-06-10T12:00:00Z

        val meteo3 = com.example.model.RegionalAlert(
            id = "m-3",
            source = "IMGW-Meteo",
            category = com.example.model.RegionalAlertCategory.METEO,
            title = "Burze 3 stopnia",
            shortcut = "3 stopnia",
            content = "Ekstremalne burze",
            severity = com.example.model.RegionalAlertSeverity.HIGH,
            degree = 3,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T10:00:00Z",
            validTo = "2026-06-10T22:00:00Z"
        )
        val rcbLowDegree = meteo3.copy(
            id = "rcb-1",
            source = "RSO",
            title = "ALERT RCB: Silny wiatr",
            severity = com.example.model.RegionalAlertSeverity.LOW,
            degree = 1,
            isRsoAlarm = true
        )
        val rcbSecurityNotice = com.example.model.RegionalAlert(
            id = "rcb-sec",
            source = "RSO",
            category = com.example.model.RegionalAlertCategory.SECURITY,
            title = "Alert RCB: Alarm powietrzny",
            shortcut = "Uwaga zagrożenie",
            content = "Zachowaj ostrożność",
            severity = com.example.model.RegionalAlertSeverity.HIGH,
            degree = null,
            isRsoAlarm = true,
            provinces = listOf(com.example.model.VoivodeshipId.MAZOWIECKIE),
            validFrom = "2026-06-10T11:00:00Z",
            validTo = "2026-06-10T20:00:00Z"
        )
        val rcbAllClear = rcbSecurityNotice.copy(
            id = "rcb-clear",
            title = "Zakończenie alarmu powietrznego",
            shortcut = "Odwołanie alarmu"
        )

        // 1. rsoAlarm=true even with degree=1 beats regular 3° meteo warning
        val lowDegRcbRes = com.example.widget.WidgetAlertHelper.resolve(weather, listOf(meteo3, rcbLowDegree), now)
        assertEquals(com.example.widget.WidgetAlertHelper.LEVEL_RCB, lowDegRcbRes.level)
        assertEquals("ALERT RCB", lowDegRcbRes.badgeText)
        assertEquals("Silny wiatr", lowDegRcbRes.title)

        // 2. SECURITY notice from rsoNotices appears on widget with LEVEL_RCB
        val secNoticeRes = com.example.widget.WidgetAlertHelper.resolve(
            weather = weather,
            rsoAlerts = listOf(meteo3),
            nowMs = now,
            rsoNotices = listOf(rcbSecurityNotice)
        )
        assertEquals(com.example.widget.WidgetAlertHelper.LEVEL_RCB, secNoticeRes.level)
        assertEquals("Alarm powietrzny", secNoticeRes.title)

        // 3. All-clear notice does NOT trigger RCB alarm on widget or push
        val clearRes = com.example.widget.WidgetAlertHelper.resolve(
            weather = weather,
            rsoAlerts = emptyList(),
            nowMs = now,
            rsoNotices = listOf(rcbAllClear)
        )
        assertEquals(0, clearRes.level)

        // 4. Push evaluator picks active RCB from rsoAlerts with isRcb=true
        val push = com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(
            weather = weather,
            rsoAlerts = listOf(meteo3, rcbLowDegree),
            storm = null,
            nowTick = now,
            rsoNotices = emptyList()
        )
        assertNotNull(push)
        assertTrue(push!!.isRcb)
        assertTrue(push.urgent)
        assertEquals(com.example.model.NotificationSeverity.DANGER, push.severity)
        assertTrue(push.title.contains("Alert RCB", ignoreCase = true))

        // 5. Push evaluator ignores all-clear notice
        val pushClear = com.example.data.background.MeteoBackgroundEvaluator.evaluateAlertCandidate(
            weather = weather,
            rsoAlerts = emptyList(),
            storm = null,
            nowTick = now,
            rsoNotices = listOf(rcbAllClear)
        )
        org.junit.Assert.assertNull(pushClear)
    }

    @Test
    fun `widget background mapper snaps opacity to rounded drawable resources`() {
        assertEquals(com.example.R.drawable.widget_bg_round_0, com.example.widget.WidgetBackgroundMapper.drawableForOpacity(0))
        assertEquals(com.example.R.drawable.widget_bg_round_85, com.example.widget.WidgetBackgroundMapper.drawableForOpacity(84))
        assertEquals(com.example.R.drawable.widget_bg_round_100, com.example.widget.WidgetBackgroundMapper.drawableForOpacity(120))
    }

    @Test
    fun `weather api key normalizer strips quotes prefixes and query params`() {
        assertEquals("MY_SECRET_KEY", com.example.data.network.WeatherNetworkService.normalizeApiKey("  \"MY_SECRET_KEY\" \n "))
        assertEquals("MY_KEY_99", com.example.data.network.WeatherNetworkService.normalizeApiKey("API Key: `MY_KEY_99`\u200B"))
        assertEquals("ONLY_VALUE", com.example.data.network.WeatherNetworkService.normalizeApiKey("key=ONLY_VALUE"))
        assertEquals(
            "ABC123XYZ",
            com.example.data.network.WeatherNetworkService.normalizeApiKey(
                "https://api.weatherapi.com/v1/forecast.json?key=ABC123XYZ&q=Warsaw"
            )
        )
    }

    @Test
    fun `background scheduler enables periodic refresh when widgets are active even without notifications`() {
        assertFalse(
            com.example.data.background.MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                bgPushEnabled = false,
                ongoingStatusEnabled = false,
                statusBarTempEnabled = false,
                hasActiveWidgets = false
            )
        )
        assertTrue(
            com.example.data.background.MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                bgPushEnabled = false,
                ongoingStatusEnabled = false,
                statusBarTempEnabled = false,
                hasActiveWidgets = true
            )
        )
        assertTrue(
            com.example.data.background.MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                bgPushEnabled = true,
                ongoingStatusEnabled = false,
                statusBarTempEnabled = false,
                hasActiveWidgets = false
            )
        )
    }

    @Test
    fun `default user preferences use disabled background animations system sound and meteorun svg icons`() {
        val defaults = com.example.data.local.UserPreferencesState()
        assertFalse(defaults.bgAnim)
        assertEquals(com.example.data.local.NotificationSoundPreset.SYSTEM, defaults.notifySoundPreset)
        assertEquals(com.example.model.IconSetMode.LOCAL, defaults.iconMode)
        assertEquals(com.example.model.IconSetMode.LOCAL, com.example.model.IconSetMode.fromWire(null))
        assertTrue(
            com.example.data.background.MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                bgPushEnabled = false,
                ongoingStatusEnabled = false,
                statusBarTempEnabled = true,
                hasActiveWidgets = false
            )
        )
    }

    @Test
    fun `location details label formats municipality county and localized country without duplicates`() {
        val plLoc = com.example.model.WeatherLocation(
            name = "Piaseczno",
            region = "mazowieckie",
            country = "Poland",
            county = "powiat piaseczyński"
        )
        assertEquals(
            "Piaseczno, powiat piaseczyński, Polska",
            com.example.domain.RunnerMath.formatLocationDetailsLabel(plLoc)
        )

        val plRawPowiat = com.example.model.WeatherLocation(
            name = "Milanówek",
            region = "mazowieckie",
            country = "Poland",
            county = "grodziski"
        )
        assertEquals(
            "Milanówek, powiat grodziski, Polska",
            com.example.domain.RunnerMath.formatLocationDetailsLabel(plRawPowiat)
        )
    }

    @Test
    fun `meteorun svg sanitizer increases cloud and snow contrast for light theme`() {
        val sampleSvg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">
              <defs>
                <linearGradient id="mr_cloudLight" x1="25%" y1="0%" x2="75%" y2="100%">
                  <stop offset="0%" stop-color="#FFFFFF" stop-opacity="1" />
                  <stop offset="65%" stop-color="#FFFFFF" stop-opacity="1" />
                  <stop offset="100%" stop-color="#CBD5E1" stop-opacity="1" />
                </linearGradient>
              </defs>
              <path d="M0 0" fill="url(#mr_cloudLight)" stroke="rgba(255,255,255,0.65)" stroke-width="1.5" />
              <circle cx="10" cy="10" r="3" fill="#7DD3FC" />
              <path d="M1 1" fill="#F1F5F9" />
            </svg>
        """.trimIndent()

        val darkOut = com.example.ui.components.sanitizeSvgMarkup(sampleSvg, lightSurface = false)
        assertTrue(darkOut.contains("rgba(255,255,255,0.65)"))

        val lightOut = com.example.ui.components.sanitizeSvgMarkup(sampleSvg, lightSurface = true)
        assertFalse(lightOut.contains("rgba(255,255,255,0.65)"))
        assertTrue(lightOut.contains("stroke=\"#64748B\""))
        assertTrue(lightOut.contains("stop-color=\"#94A3B8\""))
        assertTrue(lightOut.contains("fill=\"#0284C7\""))
        assertTrue(lightOut.contains("fill=\"#6366F1\""))
    }

    @Test
    fun `astro day night overrides wrong provider isDay in winter afternoon`() {
        val tz = java.util.TimeZone.getTimeZone("Europe/Warsaw")
        val cal1630 = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 16, 16, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val cal1200 = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 16, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }

        val (sunrise, sunset) = com.example.domain.RunnerMath.computeSunTimes(
            lat = 52.2297,
            lon = 21.0122,
            dateStr = "2026-12-16",
            tzId = "Europe/Warsaw"
        )
        val srMin = com.example.domain.RunnerMath.parseClockMinutes(sunrise)!!
        val ssMin = com.example.domain.RunnerMath.parseClockMinutes(sunset)!!
        assertTrue("Expected winter sunrise around 07:00-08:15, got $sunrise", srMin in (7 * 60)..(8 * 60 + 15))
        assertTrue("Expected winter sunset around 15:00-15:50, got $sunset", ssMin in (15 * 60)..(15 * 60 + 50))

        val brokenProviderWeather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(
                name = "Warszawa",
                country = "Polska",
                lat = 52.2297,
                lon = 21.0122,
                tzId = "Europe/Warsaw"
            ),
            current = com.example.model.WeatherCurrent(
                tempC = 2.0,
                feelslikeC = 0.0,
                windKph = 10.0,
                pressureMb = 1015.0,
                precipMm = 0.0,
                humidity = 80,
                uv = 0.0,
                isDay = 1, // Wrongly reported as day by hardcoded 6..19 provider
                condition = com.example.model.WeatherCondition(
                    code = 1000,
                    text = "Słonecznie",
                    icon = "//cdn.weatherapi.com/weather/64x64/day/113.png"
                )
            ),
            forecastDays = listOf(
                com.example.model.WeatherForecastDay(
                    date = "2026-12-16",
                    day = com.example.model.WeatherDaySummary(
                        maxtempC = 4.0,
                        mintempC = -1.0,
                        maxwindKph = 14.0,
                        totalprecipMm = 0.0,
                        condition = com.example.model.WeatherCondition(1000, "Słonecznie")
                    ),
                    astro = com.example.model.WeatherAstro(sunrise = sunrise, sunset = sunset)
                )
            )
        )

        assertTrue(com.example.domain.RunnerMath.resolveIsNightByAstro(brokenProviderWeather, cal1630.timeInMillis))
        val fixedNight = com.example.domain.RunnerMath.withLiveDayNight(brokenProviderWeather, cal1630.timeInMillis)
        assertEquals(0, fixedNight.current.isDay)
        assertTrue(fixedNight.current.condition.icon.contains("/night/"))

        assertFalse(com.example.domain.RunnerMath.resolveIsNightByAstro(brokenProviderWeather, cal1200.timeInMillis))
        val fixedDay = com.example.domain.RunnerMath.withLiveDayNight(fixedNight, cal1200.timeInMillis)
        assertEquals(1, fixedDay.current.isDay)
        assertTrue(fixedDay.current.condition.icon.contains("/day/"))
    }

    @Test
    fun `network service reconcileDayNightWithAstro fixes dummy astro and hourly isDay`() {
        val tz = java.util.TimeZone.getTimeZone("Europe/Warsaw")
        val cal1645 = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 16, 16, 45, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val raw = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(
                name = "Warszawa",
                country = "Polska",
                lat = 52.2297,
                lon = 21.0122,
                tzId = "Europe/Warsaw"
            ),
            current = com.example.model.WeatherCurrent(
                tempC = 1.0,
                feelslikeC = -2.0,
                windKph = 12.0,
                pressureMb = 1018.0,
                precipMm = 0.0,
                humidity = 78,
                uv = 0.0,
                isDay = 1,
                condition = com.example.model.WeatherCondition(1000, "Słonecznie", "//cdn.weatherapi.com/weather/64x64/day/113.png")
            ),
            forecastDays = listOf(
                com.example.model.WeatherForecastDay(
                    date = "2026-12-16",
                    day = com.example.model.WeatherDaySummary(3.0, -2.0, 15.0, 0.0, condition = com.example.model.WeatherCondition(1000, "Słonecznie")),
                    astro = com.example.model.WeatherAstro(sunrise = "06:00", sunset = "20:00"),
                    hour = listOf(
                        com.example.model.WeatherHour("2026-12-16 07:00", -1.0, -3.0, 10.0, precipMm = 0.0, humidity = 80, isDay = 1, condition = com.example.model.WeatherCondition(1000, "Słonecznie", "//cdn.weatherapi.com/weather/64x64/day/113.png")),
                        com.example.model.WeatherHour("2026-12-16 12:00", 3.0, 1.0, 10.0, precipMm = 0.0, humidity = 70, isDay = 0, condition = com.example.model.WeatherCondition(1000, "Bezchmurnie", "//cdn.weatherapi.com/weather/64x64/night/113.png")),
                        com.example.model.WeatherHour("2026-12-16 17:00", 1.0, -1.0, 10.0, precipMm = 0.0, humidity = 78, isDay = 1, condition = com.example.model.WeatherCondition(1000, "Słonecznie", "//cdn.weatherapi.com/weather/64x64/day/113.png"))
                    )
                )
            )
        )

        val reconciled = com.example.data.network.WeatherNetworkService.reconcileDayNightWithAstro(raw, cal1645.timeInMillis)
        val astro = reconciled.forecastDays.first().astro
        assertFalse(astro.sunrise == "06:00" && astro.sunset == "20:00")
        assertEquals(0, reconciled.current.isDay)
        val hours = reconciled.forecastDays.first().hour
        assertEquals(0, hours[0].isDay) // 07:00 before winter sunrise
        assertEquals(1, hours[1].isDay) // 12:00 daytime
        assertEquals(0, hours[2].isDay) // 17:00 after winter sunset
        assertTrue(hours[2].condition.icon.contains("/night/"))
    }

    @Test
    fun `weather cache store checks freshness interval and target matching accurately`() {
        val sampleWeather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(name = "Gdynia", country = "Polska", lat = 54.5189, lon = 18.5305),
            current = com.example.model.WeatherCurrent(10.0, 8.0, 15.0, pressureMb = 1012.0, precipMm = 0.0, humidity = 70, uv = 1.0, isDay = 1, condition = com.example.model.WeatherCondition(1000, "Słonecznie")),
            forecastDays = emptyList()
        )
        val baseTime = 1_700_000_000_000L
        val record = com.example.data.local.CachedWeatherRecord(
            weather = sampleWeather,
            fetchedAtMs = baseTime,
            provider = "yr_no",
            queryKey = "54.5189,18.5305"
        )

        assertTrue(com.example.data.local.WeatherCacheStore.isFresh(record.fetchedAtMs, 60, baseTime + 30 * 60_000L))
        assertFalse(com.example.data.local.WeatherCacheStore.isFresh(record.fetchedAtMs, 60, baseTime + 61 * 60_000L))
        assertFalse(com.example.data.local.WeatherCacheStore.isFresh(0L, 60, baseTime))

        assertTrue(com.example.data.local.WeatherCacheStore.matchesTarget(record, "yr_no", "Gdynia", "54.5189,18.5305"))
        assertTrue(com.example.data.local.WeatherCacheStore.matchesTarget(record, "yr_no", "Gdynia", ""))
        assertFalse(com.example.data.local.WeatherCacheStore.matchesTarget(record, "open_meteo", "Gdynia", "54.5189,18.5305"))
        assertFalse(com.example.data.local.WeatherCacheStore.matchesTarget(record, "yr_no", "Kraków", "50.0647,19.9450"))
    }

    @Test
    fun `moon visual info computes illumination and phase label accurately`() {
        val full = com.example.domain.RunnerMath.getMoonVisualInfo(dateStr = null, phaseNameRaw = "Full Moon")
        assertEquals("Pełnia", full.labelPl)
        assertEquals(100, full.illuminationPct)

        val newMoon = com.example.domain.RunnerMath.getMoonVisualInfo(dateStr = null, phaseNameRaw = "New Moon")
        assertEquals("Nów", newMoon.labelPl)
        assertEquals(0, newMoon.illuminationPct)

        val firstQuarter = com.example.domain.RunnerMath.getMoonVisualInfo(dateStr = null, phaseNameRaw = "First Quarter")
        assertEquals("Pierwsza kwadra", firstQuarter.labelPl)
        assertEquals(50, firstQuarter.illuminationPct)

        val dated = com.example.domain.RunnerMath.getMoonVisualInfo(
            dateStr = "2026-12-17",
            tzId = "Europe/Warsaw",
            phaseNameRaw = "First Quarter"
        )
        assertEquals("Pierwsza kwadra", dated.labelPl)
        assertTrue("Expected illumination near 50% on 2026-12-17, got ${dated.illuminationPct}%", dated.illuminationPct in 45..65)
    }

    @Test
    fun `matchesAlertFocus matches RSO signature, alert id, and warning title accurately`() {
        assertTrue(
            com.example.ui.screens.matchesAlertFocus(
                alertId = "imgw-123",
                alertTitle = "Silny wiatr",
                focusKey = "rso:imgw-123:mazowieckie",
                focusTitle = null
            )
        )
        assertTrue(
            com.example.ui.screens.matchesAlertFocus(
                alertId = "imgw-123",
                alertTitle = "Silny wiatr",
                focusKey = "imgw-123",
                focusTitle = null
            )
        )
        assertTrue(
            com.example.ui.screens.matchesAlertFocus(
                alertId = "other-id",
                alertTitle = "Burze z gradem (2 stopnia)",
                focusKey = null,
                focusTitle = "Burze z gradem"
            )
        )
        assertFalse(
            com.example.ui.screens.matchesAlertFocus(
                alertId = "other-id",
                alertTitle = "Alert storm",
                focusKey = "storm",
                focusTitle = null
            )
        )
        assertFalse(
            com.example.ui.screens.matchesAlertFocus(
                alertId = "imgw-123",
                alertTitle = "Silny wiatr",
                focusKey = " ",
                focusTitle = ""
            )
        )
    }

    @Test
    fun `widget hourly helper slices upcoming hours and builds icons and precip hints`() {
        val tz = java.util.TimeZone.getTimeZone("Europe/Warsaw")
        val nowCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 17, 10, 25, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val hours = listOf(
            com.example.model.WeatherHour("2026-12-17 09:00", 1.0, -1.0, 10.0, precipMm = 0.0, chanceOfRain = 5, humidity = 80, isDay = 1, condition = com.example.model.WeatherCondition(1000, "Słonecznie")),
            com.example.model.WeatherHour("2026-12-17 10:00", 2.0, 0.0, 11.0, precipMm = 0.0, chanceOfRain = 10, humidity = 78, isDay = 1, condition = com.example.model.WeatherCondition(1003, "Częściowo pochmurno")),
            com.example.model.WeatherHour("2026-12-17 11:00", 3.4, 1.0, 12.0, precipMm = 0.0, chanceOfRain = 10, humidity = 75, isDay = 1, condition = com.example.model.WeatherCondition(1000, "Słonecznie")),
            com.example.model.WeatherHour("2026-12-17 12:00", 4.6, 2.0, 14.0, precipMm = 0.0, chanceOfRain = 60, humidity = 74, isDay = 1, condition = com.example.model.WeatherCondition(1063, "Przelotny deszcz")),
            com.example.model.WeatherHour("2026-12-17 13:00", 4.2, 2.0, 15.0, precipMm = 1.4, chanceOfRain = 85, humidity = 82, isDay = 1, condition = com.example.model.WeatherCondition(1189, "Deszcz")),
            com.example.model.WeatherHour("2026-12-17 16:00", 1.8, -1.0, 9.0, precipMm = 0.0, chanceOfRain = 15, humidity = 84, isDay = 0, condition = com.example.model.WeatherCondition(1000, "Bezchmurnie"))
        )
        val weather = com.example.model.WeatherApiResponse(
            location = com.example.model.WeatherLocation(name = "Warszawa", country = "Polska", lat = 52.23, lon = 21.01, tzId = "Europe/Warsaw"),
            current = com.example.model.WeatherCurrent(2.0, 0.0, 11.0, pressureMb = 1018.0, precipMm = 0.0, humidity = 78, uv = 1.0, isDay = 1, condition = com.example.model.WeatherCondition(1003, "Częściowo pochmurno")),
            forecastDays = listOf(
                com.example.model.WeatherForecastDay(
                    date = "2026-12-17",
                    day = com.example.model.WeatherDaySummary(5.0, 0.0, 15.0, 1.4, condition = com.example.model.WeatherCondition(1003, "Częściowo pochmurno")),
                    astro = com.example.model.WeatherAstro("07:40", "15:25"),
                    hour = hours
                )
            )
        )

        val slots = com.example.widget.WidgetHourlyHelper.extractUpcomingHours(weather, nowCal.timeInMillis, maxHours = 4)
        assertEquals(4, slots.size)
        assertEquals("11:00", slots[0].hourLabel)
        assertEquals(3, slots[0].tempC)
        assertEquals(com.example.R.drawable.ic_weather_sun, slots[0].iconRes)
        assertEquals("", slots[0].precipHint)

        assertEquals("12:00", slots[1].hourLabel)
        assertEquals(5, slots[1].tempC)
        assertEquals("60%", slots[1].precipHint)

        assertEquals("13:00", slots[2].hourLabel)
        assertEquals("1,4mm", slots[2].precipHint)

        assertEquals("16:00", slots[3].hourLabel)
        assertEquals(com.example.R.drawable.ic_weather_moon, slots[3].iconRes)
    }

    @Test
    fun `computeSolarHorizonInfo calculates day night lengths and smooth horizon crossings`() {
        val tz = java.util.TimeZone.getTimeZone("Europe/Warsaw")
        val winterNoonCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 17, 11, 32, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val winter = com.example.domain.RunnerMath.computeSolarHorizonInfo(
            sunriseStr = "07:40",
            sunsetStr = "15:25",
            tzId = "Europe/Warsaw",
            nowMs = winterNoonCal.timeInMillis
        )
        assertTrue(winter.hasValidTimes)
        assertTrue(winter.isDaytime)
        assertEquals("7h 45m", winter.dayLengthLabel)
        assertEquals("16h 15m", winter.nightLengthLabel)
        assertEquals("11:32", winter.solarNoonLabel)
        assertEquals("Do zachodu: 3h 53m", winter.remainingOrUntilLabel)
        assertEquals(0f, winter.solarElevationAt(winter.sunriseFrac), 0.01f)
        assertEquals(0f, winter.solarElevationAt(winter.sunsetFrac), 0.01f)
        assertTrue(winter.solarElevationAt(winter.noonFrac) > 0.4f)
        assertTrue(winter.solarElevationAt(0f) < -0.2f)

        val summerNightCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.JUNE, 21, 22, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val summer = com.example.domain.RunnerMath.computeSolarHorizonInfo(
            sunriseStr = "04:15",
            sunsetStr = "21:00",
            tzId = "Europe/Warsaw",
            nowMs = summerNightCal.timeInMillis
        )
        assertFalse(summer.isDaytime)
        assertEquals("16h 45m", summer.dayLengthLabel)
        assertEquals("7h 15m", summer.nightLengthLabel)
        assertEquals("Do wschodu: 6h 15m", summer.remainingOrUntilLabel)
        assertTrue(summer.solarElevationAt(summer.noonFrac) > winter.solarElevationAt(winter.noonFrac))
    }

    @Test
    fun `formatLocationHeader uses location timezone instead of device or Warsaw time`() {
        val ny = RunnerMath.formatLocationHeader(
            com.example.model.WeatherLocation(
                name = "Nowy Jork",
                country = "USA",
                tzId = "America/New_York"
            )
        )
        val tokyo = RunnerMath.formatLocationHeader(
            com.example.model.WeatherLocation(
                name = "Tokio",
                country = "Japonia",
                tzId = "Asia/Tokyo"
            )
        )
        val warsaw = RunnerMath.formatLocationHeader(
            com.example.model.WeatherLocation(
                name = "Warszawa",
                country = "Polska",
                tzId = "Europe/Warsaw"
            )
        )
        val fallback = RunnerMath.formatLocationHeader(
            com.example.model.WeatherLocation(
                name = "Sydney",
                country = "Australia",
                tzId = "",
                localtime = "2026-12-20T21:15"
            )
        )

        assertTrue(ny.subtitle.contains("czas lokalny "))
        assertTrue(tokyo.subtitle.contains("czas lokalny "))
        assertTrue(warsaw.subtitle.contains("czas lokalny "))
        org.junit.Assert.assertNotEquals(ny.subtitle.substringAfter("czas lokalny "), tokyo.subtitle.substringAfter("czas lokalny "))
        org.junit.Assert.assertNotEquals(warsaw.subtitle.substringAfter("czas lokalny "), tokyo.subtitle.substringAfter("czas lokalny "))
        assertEquals("Australia · czas lokalny 21:15", fallback.subtitle)
    }
}
