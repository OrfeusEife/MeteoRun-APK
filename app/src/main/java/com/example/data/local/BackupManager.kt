package com.example.data.local

import android.content.ContentResolver
import android.net.Uri
import com.example.model.BackupPayload
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val backupAdapter by lazy { moshi.adapter(BackupPayload::class.java).indent("  ") }

    fun encodeBackup(payload: BackupPayload): String = backupAdapter.toJson(payload)

    fun decodeBackup(json: String): BackupPayload? = runCatching {
        backupAdapter.fromJson(json)
    }.getOrNull()

    suspend fun writeBackupToUri(
        cr: ContentResolver,
        uri: Uri,
        payload: BackupPayload
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = encodeBackup(payload)
            cr.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Nie udało się otworzyć pliku do zapisu.")
            Unit
        }
    }

    suspend fun readBackupFromUri(
        cr: ContentResolver,
        uri: Uri
    ): Result<BackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val json = cr.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Nie udało się odczytać wybranego pliku.")
            decodeBackup(json) ?: error("Nieprawidłowy format kopii zapasowej MeteoRun (.json).")
        }
    }

    fun formatBackupSummary(parsed: BackupPayload): String {
        val d = parsed.data
        val pbCount = listOfNotNull(
            d.records?.d1k?.takeIf { it.isNotBlank() },
            d.records?.d3k?.takeIf { it.isNotBlank() },
            d.records?.d5k?.takeIf { it.isNotBlank() },
            d.records?.d10k?.takeIf { it.isNotBlank() },
            d.records?.d21k?.takeIf { it.isNotBlank() },
            d.records?.d42k?.takeIf { it.isNotBlank() }
        ).size

        val exportedLabel = parsed.exportedAt.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                val fmtOut = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("pl", "PL"))
                val clean = raw.take(19).replace('T', ' ')
                val dParsed = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(clean)
                if (dParsed != null) fmtOut.format(dParsed) else raw
            }.getOrDefault(raw)
        } ?: "brak"

        return listOf(
            "Data eksportu: $exportedLabel",
            "Profil: ${d.profile?.name?.takeIf { it.isNotBlank() } ?: "brak imienia"}",
            "Rekordy PB: $pbCount / 6",
            "Buty: ${d.shoes?.size ?: 0}",
            "Zawody: ${d.races?.size ?: 0}",
            "Biegi: ${d.runs?.size ?: 0}",
            "Plany treningowe: ${d.trainingPlans?.size ?: 0}",
            "Bazowe km: ${d.baseKm?.size ?: 0} rok/lata",
            "Motyw: ${d.preferences?.theme ?: "auto"}"
        ).joinToString("\n")
    }

    fun nowIsoString(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
}
