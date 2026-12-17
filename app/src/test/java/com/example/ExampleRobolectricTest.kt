package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WeatherCacheStore
import com.example.data.network.RsoService
import com.example.model.RegionalAlertCategory
import com.example.model.VoivodeshipId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("MeteoRun", appName)
  }

  @Test
  fun `rso service parses imgw meteo and hydro feeds including empty 404 and brak danych`() {
    val nowMs = 1_797_500_000_000L
    val validMeteoJson = """
        [
          {
            "id": "88412",
            "nazwa_zdarzenia": "Gęsta mgła",
            "stopien": "1",
            "prawdopodobienstwo": "80",
            "obowiazuje_od": "2026-12-17 02:00:00",
            "obowiazuje_do": "2099-12-17 10:00:00",
            "tresc": "Prognozuje się gęste mgły ograniczające widzialność poniżej 200 m.",
            "komentarz": null,
            "biuro": "Biuro Prognoz Meteorologicznych w Krakowie",
            "teryt": ["1418", "1465", "1261"]
          }
        ]
    """.trimIndent()

    val (alerts, loadedOk) = RsoService.parseImgwMeteoJson(validMeteoJson, 200, nowMs)
    assertTrue(loadedOk)
    assertEquals(1, alerts.size)
    assertEquals("Gęsta mgła", alerts[0].title)
    assertEquals(1, alerts[0].degree)
    assertTrue(VoivodeshipId.MAZOWIECKIE in alerts[0].provinces)
    assertTrue(VoivodeshipId.MALOPOLSKIE in alerts[0].provinces)
    assertTrue("1418" in alerts[0].terytPowiats)
    assertFalse(alerts[0].content.contains("null", ignoreCase = true))

    val (empty404, ok404) = RsoService.parseImgwMeteoJson(
      rawBody = """{"status":false,"message":"Brak danych"}""",
      httpCode = 404,
      nowMs = nowMs
    )
    assertTrue(ok404)
    assertTrue(empty404.isEmpty())

    val (emptyObj200, okObj200) = RsoService.parseImgwMeteoJson(
      rawBody = """{"status":false,"message":"Brak danych"}""",
      httpCode = 200,
      nowMs = nowMs
    )
    assertTrue(okObj200)
    assertTrue(emptyObj200.isEmpty())

    val (err500, ok500) = RsoService.parseImgwMeteoJson("Server Error", 500, nowMs)
    assertFalse(ok500)
    assertTrue(err500.isEmpty())

    val validHydroJson = """
        [
          {
            "numer": "217",
            "zdarzenie": "Wezbranie z przekroczeniem stanów ostrzegawczych",
            "stopień": "2",
            "prawdopodobienstwo": "90",
            "data_od": "2026-12-17 08:00:00",
            "data_do": "2099-12-18 12:00:00",
            "przebieg": "Spływ wód opadowo-roztopowych.",
            "komentarz": "Brak.",
            "obszary": [
              { "wojewodztwo": "małopolskie", "opis": "Wisła od Krakowa do Sandomierza" }
            ]
          }
        ]
    """.trimIndent()
    val hydro = RsoService.parseImgwHydroJson(validHydroJson, 200, nowMs)
    assertEquals(1, hydro.size)
    assertEquals("IMGW-Hydro", hydro[0].source)
    assertEquals(RegionalAlertCategory.HYDRO, hydro[0].category)
    assertEquals(2, hydro[0].degree)
    assertTrue(VoivodeshipId.MALOPOLSKIE in hydro[0].provinces)

    val context = ApplicationProvider.getApplicationContext<Context>()
    WeatherCacheStore.saveRso(
      context = context,
      alerts = alerts,
      notices = hydro,
      fetchedAtMs = nowMs,
      rsoLoaded = true,
      imgwLoaded = true
    )
    val cached = WeatherCacheStore.readRso(context)
    assertNotNull(cached)
    assertEquals(1, cached!!.alerts.size)
    assertEquals(1, cached.notices.size)
    assertEquals("imgw-m-88412", cached.alerts[0].id)
    assertTrue(cached.rsoLoaded && cached.imgwLoaded)
  }
}
