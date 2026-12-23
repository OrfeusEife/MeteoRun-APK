package com.example.data.local

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.util.Log
import com.example.R
import com.example.model.NotificationSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import android.content.Context
import android.media.RingtoneManager
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class NotificationSoundPreset(val wire: String, val label: String, val desc: String) {
    SYSTEM("system", "Domyślny Android", "Standardowy dźwięk telefonu"),
    CHIME("chime", "Dzwonek", "Klasyczny akord"),
    RADAR("radar", "Radar meteo", "Podwójny impuls"),
    BELL("bell", "Gong", "Czysty ton dzwonu"),
    ALERT("alert", "Alarm", "Wyraźny sygnał"),
    SOFT("soft", "Subtelny", "Cichy miękki ton");

    companion object {
        fun fromWire(wire: String?): NotificationSoundPreset =
            entries.firstOrNull { it.wire == wire } ?: SYSTEM
    }
}

object NotificationSoundPlayer {
    private const val TAG = "NotificationSoundPlayer"
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    @Volatile
    private var lastChimeAtMs = 0L

    @Volatile
    private var currentJob: Job? = null

    @Volatile
    private var activeRcbPlayer: MediaPlayer? = null

    private const val RCB_REPEAT_COUNT = 3

    private val _isRcbPlaying = MutableStateFlow(false)
    val isRcbPlaying: StateFlow<Boolean> = _isRcbPlaying.asStateFlow()

    fun stopRcbAlertSound() {
        currentJob?.cancel()
        currentJob = null
        runCatching {
            activeRcbPlayer?.stop()
            activeRcbPlayer?.release()
        }
        activeRcbPlayer = null
        _isRcbPlaying.value = false
    }

    fun playRcbAlertSound(context: Context? = appContext) {
        val ctx = context?.applicationContext ?: return
        stopRcbAlertSound()
        if (MeteoSystemNotifier.isSystemSilentOrDnd(ctx)) {
            return
        }
        _isRcbPlaying.value = true
        currentJob = scope.launch {
            try {
                val player = MediaPlayer()
                val resFd = ctx.resources.openRawResourceFd(R.raw.rcb_alert)
                if (resFd == null) {
                    player.release()
                    _isRcbPlaying.value = false
                    play(NotificationSoundPreset.ALERT, NotificationSeverity.DANGER, force = true)
                    return@launch
                }
                resFd.use { afd ->
                    player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                var remainingPlays = RCB_REPEAT_COUNT - 1
                player.setOnCompletionListener { mp ->
                    if (remainingPlays > 0 && activeRcbPlayer === mp) {
                        remainingPlays--
                        runCatching {
                            mp.seekTo(0)
                            mp.start()
                        }.onFailure {
                            runCatching { mp.release() }
                            if (activeRcbPlayer === mp) {
                                activeRcbPlayer = null
                                _isRcbPlaying.value = false
                            }
                        }
                    } else {
                        runCatching { mp.release() }
                        if (activeRcbPlayer === mp) {
                            activeRcbPlayer = null
                            _isRcbPlaying.value = false
                        }
                    }
                }
                player.setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (activeRcbPlayer === mp) {
                        activeRcbPlayer = null
                        _isRcbPlaying.value = false
                    }
                    true
                }
                if (!isActive) {
                    runCatching { player.release() }
                    _isRcbPlaying.value = false
                    return@launch
                }
                activeRcbPlayer = player
                player.prepare()
                if (!isActive) {
                    runCatching { player.release() }
                    if (activeRcbPlayer === player) activeRcbPlayer = null
                    _isRcbPlaying.value = false
                    return@launch
                }
                player.start()
            } catch (e: Exception) {
                Log.w(TAG, "RCB alert sound playback failed", e)
                stopRcbAlertSound()
                playFallbackTone(NotificationSeverity.DANGER)
            }
        }
    }

    private data class ToneNote(
        val freqHz: Double,
        val startSec: Double,
        val durationSec: Double,
        val peakAmp: Double,
        val isTriangle: Boolean = false
    )

    private fun buildNotes(
        preset: NotificationSoundPreset,
        severity: NotificationSeverity
    ): List<ToneNote> {
        val isUrgent = severity == NotificationSeverity.DANGER || severity == NotificationSeverity.WARN
        return when (preset) {
            NotificationSoundPreset.RADAR -> {
                val freqs = if (isUrgent) listOf(880.0, 1174.66, 880.0, 1174.66) else listOf(698.46, 932.33)
                freqs.mapIndexed { idx, f -> ToneNote(f, idx * 0.11, 0.09, 0.72, isTriangle = true) }
            }
            NotificationSoundPreset.BELL -> {
                val base = if (isUrgent) 783.99 else 659.25
                listOf(
                    ToneNote(base, 0.0, 0.65, 0.78),
                    ToneNote(base * 2.0, 0.0, 0.55, 0.28)
                )
            }
            NotificationSoundPreset.ALERT -> {
                val seq = if (isUrgent) listOf(987.77, 783.99, 987.77) else listOf(783.99, 659.25)
                seq.mapIndexed { idx, f -> ToneNote(f, idx * 0.13, 0.11, 0.85, isTriangle = true) }
            }
            NotificationSoundPreset.SOFT -> {
                val seq = if (isUrgent) listOf(523.25, 659.25) else listOf(440.0, 554.37)
                seq.mapIndexed { idx, f -> ToneNote(f, idx * 0.10, 0.16, 0.55) }
            }
            NotificationSoundPreset.CHIME, NotificationSoundPreset.SYSTEM -> {
                val tones = when {
                    isUrgent -> listOf(783.99, 987.77, 1174.66)
                    severity == NotificationSeverity.SUCCESS -> listOf(659.25, 830.61, 987.77)
                    else -> listOf(587.33, 739.99, 880.0)
                }
                tones.mapIndexed { idx, f ->
                    ToneNote(f, idx * 0.09, if (idx == tones.lastIndex) 0.28 else 0.14, 0.74)
                }
            }
        }
    }

    private fun synthesizePcmWithTail(notes: List<ToneNote>): ShortArray {
        val toneSec = (notes.maxOfOrNull { it.startSec + it.durationSec } ?: 0.35) + 0.04
        val toneSamples = (toneSec * SAMPLE_RATE).roundToInt().coerceAtLeast(1)
        // Add 350ms trailing silence so Android audio HAL drains the entire melody before stop()
        val tailSamples = (0.35 * SAMPLE_RATE).roundToInt()
        val totalSamples = toneSamples + tailSamples
        val mix = DoubleArray(totalSamples)

        for (note in notes) {
            val sStart = (note.startSec * SAMPLE_RATE).roundToInt()
            val sEnd = min(toneSamples, ((note.startSec + note.durationSec) * SAMPLE_RATE).roundToInt())
            val attackSamples = (0.012 * SAMPLE_RATE).coerceAtLeast(1.0)
            for (i in sStart until sEnd) {
                val t = (i - sStart).toDouble() / SAMPLE_RATE
                val frac = (i - sStart).toDouble()
                val env = if (frac < attackSamples) {
                    frac / attackSamples
                } else {
                    exp(-4.8 * (t - 0.012) / note.durationSec.coerceAtLeast(0.05))
                }
                val phase = (t * note.freqHz) % 1.0
                val wave = if (note.isTriangle) {
                    4.0 * abs(phase - 0.5) - 1.0
                } else {
                    sin(2.0 * PI * note.freqHz * t)
                }
                mix[i] += wave * note.peakAmp * env
            }
        }

        return ShortArray(totalSamples) { i ->
            (mix[i].coerceIn(-0.96, 0.96) * Short.MAX_VALUE).roundToInt().toShort()
        }
    }

    private fun playFallbackTone(severity: NotificationSeverity) {
        var tg: ToneGenerator? = null
        try {
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            val toneType = if (severity == NotificationSeverity.DANGER || severity == NotificationSeverity.WARN) {
                ToneGenerator.TONE_PROP_BEEP2
            } else {
                ToneGenerator.TONE_PROP_ACK
            }
            tg.startTone(toneType, 220)
            Thread.sleep(280L)
        } catch (e: Exception) {
            Log.w(TAG, "Fallback ToneGenerator failed", e)
        } finally {
            runCatching { tg?.release() }
        }
    }

    fun play(
        preset: NotificationSoundPreset,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastChimeAtMs < 1200L) return
        lastChimeAtMs = now

        currentJob?.cancel()
        currentJob = scope.launch {
            if (preset == NotificationSoundPreset.SYSTEM) {
                val ctx = appContext
                if (ctx != null) {
                    try {
                        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        val ringtone = RingtoneManager.getRingtone(ctx, uri)
                        if (ringtone != null) {
                            ringtone.play()
                            return@launch
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "RingtoneManager system notification sound failed", e)
                    }
                }
            }

            var track: AudioTrack? = null
            var playedWithAudioTrack = false
            try {
                val pcm = synthesizePcmWithTail(buildNotes(preset, severity))
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf)
                    .build()

                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.play()
                    var offset = 0
                    val chunkSize = (minBuf / 2).coerceAtLeast(1024)
                    while (offset < pcm.size && isActive) {
                        val toWrite = min(chunkSize, pcm.size - offset)
                        val written = track.write(pcm, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) break
                        offset += written
                    }
                    if (isActive) {
                        delay(180L)
                        playedWithAudioTrack = offset > 0
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack playback failed, falling back to ToneGenerator", e)
            } finally {
                runCatching {
                    if (track?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                    track?.release()
                }
            }

            if (!playedWithAudioTrack && isActive) {
                playFallbackTone(severity)
            }
        }
    }
}
