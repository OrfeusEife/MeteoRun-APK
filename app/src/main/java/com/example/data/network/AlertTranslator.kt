package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object AlertTranslator {
    private val memoryCache = ConcurrentHashMap<String, String>()

    private val POLISH_DIACRITICS = Regex("[ąćęłńóśźżĄĆĘŁŃÓŚŹŻ]")
    private val POLISH_KEYWORDS = Regex(
        "\\b(ostrzeżenie|ostrzezenie|stopnia|prawdopodobieństwo|prawdopodobienstwo|wiatr|mróz|mroz|opady|burze|oblodzenie|mgła|mgla|ważne|wazne|przebieg|zjawisko|zaleca się|instytut meteorologii)\\b",
        RegexOption.IGNORE_CASE
    )

    private val LOCAL_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("\\bextreme\\s+low\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): ekstremalnie niska temperatura",
        Regex("\\borange\\s+low\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): niska temperatura",
        Regex("\\byellow\\s+low\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): niska temperatura",
        Regex("\\bred\\s+low\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): niska temperatura",
        Regex("\\byellow\\s+high\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): wysoka temperatura / upał",
        Regex("\\borange\\s+high\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): silny upał",
        Regex("\\bred\\s+high\\s+temperature\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): ekstremalny upał",
        Regex("\\byellow\\s+snow\\s*/?\\s*ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): śnieg i oblodzenie",
        Regex("\\borange\\s+snow\\s*/?\\s*ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): śnieg i oblodzenie",
        Regex("\\bred\\s+snow\\s*/?\\s*ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): śnieżyce i oblodzenie",
        Regex("\\byellow\\s+ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): oblodzenie / gołoledź",
        Regex("\\borange\\s+ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): silne oblodzenie",
        Regex("\\bred\\s+ice\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): niebezpieczne oblodzenie",
        Regex("\\byellow\\s+fog\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): gęsta mgła",
        Regex("\\borange\\s+fog\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): bardzo gęsta mgła",
        Regex("\\byellow\\s+wind\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): silny wiatr",
        Regex("\\borange\\s+wind\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): bardzo silny wiatr",
        Regex("\\bred\\s+wind\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): huraganowy wiatr",
        Regex("\\byellow\\s+rain\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): intensywne opady deszczu",
        Regex("\\borange\\s+rain\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): ulewne opady deszczu",
        Regex("\\bred\\s+rain\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): nawalne opady deszczu",
        Regex("\\byellow\\s+thunderstorm\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte): burze",
        Regex("\\borange\\s+thunderstorm\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe): silne burze",
        Regex("\\bred\\s+thunderstorm\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony): gwałtowne burze",
        Regex("\\bsevere\\s+thunderstorm\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie przed silną burzą",
        Regex("\\bthunderstorm\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie przed burzą",
        Regex("\\bthunderstorm\\s+watch\\b", RegexOption.IGNORE_CASE) to "Możliwe burze",
        Regex("\\bhigh\\s+wind\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie przed silnym wiatrem",
        Regex("\\bwind\\s+advisory\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie przed silnym wiatrem",
        Regex("\\bstrong\\s+wind\\b", RegexOption.IGNORE_CASE) to "Silny wiatr",
        Regex("\\bwind\\s+gusts?\\b", RegexOption.IGNORE_CASE) to "porywy wiatru",
        Regex("\\blow\\s+temperature\\b", RegexOption.IGNORE_CASE) to "Niska temperatura",
        Regex("\\bhigh\\s+temperature\\b", RegexOption.IGNORE_CASE) to "Wysoka temperatura",
        Regex("\\bblack\\s+ice\\b", RegexOption.IGNORE_CASE) to "gołoledź (czarny lód)",
        Regex("\\bfreezing\\s+rain\\b", RegexOption.IGNORE_CASE) to "marznący deszcz",
        Regex("\\bfreezing\\s+drizzle\\b", RegexOption.IGNORE_CASE) to "marznąca mżawka",
        Regex("\\bglaze\\b", RegexOption.IGNORE_CASE) to "gołoledź",
        Regex("\\bicing\\b", RegexOption.IGNORE_CASE) to "oblodzenie",
        Regex("\\bslippery\\s+roads?\\b", RegexOption.IGNORE_CASE) to "śliskie drogi i chodniki",
        Regex("\\bheavy\\s+rain\\b", RegexOption.IGNORE_CASE) to "ulewny deszcz",
        Regex("\\bheavy\\s+snow\\b", RegexOption.IGNORE_CASE) to "obfite opady śniegu",
        Regex("\\bsnowfall\\b", RegexOption.IGNORE_CASE) to "opady śniegu",
        Regex("\\bblizzard\\b", RegexOption.IGNORE_CASE) to "zamieć śnieżna",
        Regex("\\bsleet\\b", RegexOption.IGNORE_CASE) to "deszcz ze śniegiem",
        Regex("\\bflood\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie powodziowe",
        Regex("\\bflash\\s+flood\\b", RegexOption.IGNORE_CASE) to "gwałtowne podtopienia",
        Regex("\\bheat\\s+advisory\\b", RegexOption.IGNORE_CASE) to "Upał",
        Regex("\\bexcessive\\s+heat\\b", RegexOption.IGNORE_CASE) to "Silny upał",
        Regex("\\bextreme\\s+cold\\b", RegexOption.IGNORE_CASE) to "Silny mróz",
        Regex("\\bfrost\\s+advisory\\b", RegexOption.IGNORE_CASE) to "Przymrozki",
        Regex("\\bground\\s+frost\\b", RegexOption.IGNORE_CASE) to "przymrozki przygruntowe",
        Regex("\\bdense\\s+fog\\b", RegexOption.IGNORE_CASE) to "gęsta mgła",
        Regex("\\bvisibility\\b", RegexOption.IGNORE_CASE) to "widoczność",
        Regex("\\bwinter\\s+storm\\b", RegexOption.IGNORE_CASE) to "Śnieżyca",
        Regex("\\bsnow\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie przed śniegiem",
        Regex("\\byellow\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 1° (żółte)",
        Regex("\\borange\\s+warning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie 2° (pomarańczowe)",
        Regex("\\bred\\s+warning\\b", RegexOption.IGNORE_CASE) to "Alarm 3° (czerwony)",
        Regex("\\btemperature\\s+drops?\\s+to\\b", RegexOption.IGNORE_CASE) to "temperatura spadnie do",
        Regex("\\bminimum\\s+temperature\\b", RegexOption.IGNORE_CASE) to "temperatura minimalna",
        Regex("\\bmaximum\\s+temperature\\b", RegexOption.IGNORE_CASE) to "temperatura maksymalna",
        Regex("\\bvalid\\s+from\\b", RegexOption.IGNORE_CASE) to "Obowiązuje od",
        Regex("\\bvalid\\s+until\\b", RegexOption.IGNORE_CASE) to "Obowiązuje do",
        Regex("\\bprobability\\b", RegexOption.IGNORE_CASE) to "Prawdopodobieństwo",
        Regex("\\bwarning\\b", RegexOption.IGNORE_CASE) to "Ostrzeżenie"
    )

    fun looksPolishText(text: String): Boolean {
        val s = text.trim()
        if (s.isEmpty()) return true
        return POLISH_DIACRITICS.containsMatchIn(s) || POLISH_KEYWORDS.containsMatchIn(s)
    }

    fun translateAlertTextLocalPl(text: String): String {
        val raw = text.trim()
        if (raw.isEmpty() || looksPolishText(raw)) return raw
        var out = raw
        for ((pattern, replacement) in LOCAL_REPLACEMENTS) {
            out = pattern.replace(out, replacement)
        }
        return out
    }

    suspend fun translateAlertToPolish(text: String): String = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty() || looksPolishText(clean)) return@withContext clean
        memoryCache[clean]?.let { return@withContext it }

        val gtx = tryTranslateGoogleGtx(clean)
        if (!gtx.isNullOrBlank() && gtx != clean) {
            memoryCache[clean] = gtx
            return@withContext gtx
        }
        val mm = tryTranslateMyMemory(clean)
        if (!mm.isNullOrBlank() && mm != clean) {
            memoryCache[clean] = mm
            return@withContext mm
        }
        translateAlertTextLocalPl(clean)
    }

    private fun tryTranslateGoogleGtx(text: String): String? {
        return try {
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=pl&dt=t&q=${URLEncoder.encode(text, "UTF-8")}"
            val req = Request.Builder().url(url).build()
            val body = WeatherNetworkService.httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()
            } ?: return null
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                sb.append(piece)
            }
            sb.toString().trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun tryTranslateMyMemory(text: String): String? {
        return try {
            val trimmed = text.take(480)
            val url = "https://api.mymemory.translated.net/get?q=${URLEncoder.encode(trimmed, "UTF-8")}&langpair=en|pl"
            val req = Request.Builder().url(url).build()
            val body = WeatherNetworkService.httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()
            } ?: return null
            val translated = JSONObject(body).optJSONObject("responseData")?.optString("translatedText")?.trim()
            if (translated.isNullOrBlank() || translated.uppercase().contains("MYMEMORY WARNING")) null else translated
        } catch (_: Exception) {
            null
        }
    }
}
