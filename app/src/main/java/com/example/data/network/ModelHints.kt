package com.example.data.network

import java.util.Locale

enum class StormHintState { NOW, POSSIBLE, CONDUCIVE, NONE }
enum class SlipperyHintState { LIKELY, POSSIBLE, NONE }

data class StormHint(val state: StormHintState, val text: String)
data class SlipperyHint(val state: SlipperyHintState, val text: String)

object ModelHints {
    fun buildStormHint(
        isNow: Boolean,
        possible24h: Boolean,
        conducive: Boolean,
        nextWindowLabel: String?
    ): StormHint {
        if (isNow) {
            return StormHint(
                state = StormHintState.NOW,
                text = "Modele pokazują burzę lub wyładowania w okolicy teraz. Unikaj biegania w otwartym terenie i przy wysokich obiektach."
            )
        }
        if (possible24h) {
            val windowSuffix = if (!nextWindowLabel.isNullOrBlank()) " (najbliższe okno ok. $nextWindowLabel)" else ""
            return StormHint(
                state = StormHintState.POSSIBLE,
                text = "Modele wskazują możliwość burz w ciągu najbliższych 24 godzin$windowSuffix. Zaplanuj bieg poza tym oknem."
            )
        }
        if (conducive) {
            return StormHint(
                state = StormHintState.CONDUCIVE,
                text = "Atmosfera sprzyja rozwojowi burz, ale modele nie pokazują wyładowań w najbliższych 24 godzinach."
            )
        }
        return StormHint(
            state = StormHintState.NONE,
            text = "Brak sygnału burzowego w prognozach modelowych na najbliższe 24 godziny."
        )
    }

    private fun fmtTemp(t: Double): String = "${String.format(Locale.US, "%.1f", t).replace('.', ',')} °C"

    fun buildSlipperyHint(minTemp24h: Double?, hasWetFreeze: Boolean): SlipperyHint? {
        if (minTemp24h == null || !minTemp24h.isFinite()) return null
        if (minTemp24h <= 0.5 && hasWetFreeze) {
            return SlipperyHint(
                state = SlipperyHintState.LIKELY,
                text = "Temperatura spadnie do ${fmtTemp(minTemp24h)} przy wilgotnej nawierzchni: możliwe oblodzenie chodników i mostów. Skróć krok i wybierz buty z dobrą przyczepnością."
            )
        }
        if (minTemp24h <= 2.0) {
            return SlipperyHint(
                state = SlipperyHintState.POSSIBLE,
                text = "Temperatura spadnie do ${fmtTemp(minTemp24h)}: lokalnie możliwy szron i śliskie miejsca, zwłaszcza rano i po zmroku."
            )
        }
        return SlipperyHint(
            state = SlipperyHintState.NONE,
            text = "Brak ryzyka oblodzenia w prognozie na 24 godziny (minimum ${fmtTemp(minTemp24h)})."
        )
    }
}
