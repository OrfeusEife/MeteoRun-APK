package com.example.data.local

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.network.RsoService
import com.example.domain.RunnerMath
import com.example.model.RegionalAlert
import com.example.model.RegionalAlertSeverity
import com.example.model.WeatherApiResponse
import java.util.Locale
import kotlin.math.roundToInt

object MeteoSystemNotifier {

    const val CHANNEL_ONGOING = "meteorun_ongoing_weather"
    const val CHANNEL_PUSH_ALERTS = "meteorun_push_alerts"
    const val CHANNEL_RCB_CRITICAL = "meteorun_rcb_critical_v5"
    private const val LEGACY_CHANNEL_RCB_CRITICAL = "meteorun_rcb_critical"
    private const val LEGACY_CHANNEL_RCB_CRITICAL_V2 = "meteorun_rcb_critical_v2"
    private const val LEGACY_CHANNEL_RCB_CRITICAL_V3 = "meteorun_rcb_critical_v3"
    private const val LEGACY_CHANNEL_RCB_CRITICAL_V4 = "meteorun_rcb_critical_v4"

    const val ONGOING_NOTIFICATION_ID = 4101
    private const val PUSH_NOTIFICATION_BASE_ID = 4200

    const val ACTION_MUTE_RCB = "com.example.meteorun.ACTION_MUTE_RCB"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_MUTE_TITLE = "extra_mute_title"
    const val EXTRA_MUTE_MESSAGE = "extra_mute_message"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_SCROLL_TOP = "extra_scroll_top"
    const val EXTRA_OPEN_ALERT_KEY = "extra_open_alert_key"
    const val EXTRA_OPEN_ALERT_TITLE = "extra_open_alert_title"
    const val EXTRA_NOTICE_TITLE = "extra_notice_title"
    const val EXTRA_NOTICE_MESSAGE = "extra_notice_message"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isSystemSilentOrDnd(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        if (am != null) {
            if (am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL) return true
            if (am.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION) <= 0) return true
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        if (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
            filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
        ) {
            return true
        }
        return false
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Stała pogoda i pasek stanu",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Stałe powiadomienie z lokalizacją, temperaturą i opisem pogody oraz temperaturą obok zegara."
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_PUSH_ALERTS,
            "Powiadomienia push w tle",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerty pogodowe RSO, burze, intensywne opady oraz zmiany pogody sprawdzane w tle."
            enableVibration(true)
            val defaultSound = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(defaultSound, audioAttrs)
        }

        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RCB_CRITICAL) }
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RCB_CRITICAL_V2) }
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RCB_CRITICAL_V3) }
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RCB_CRITICAL_V4) }

        val rcbSoundUri = Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.rcb_alert}"
        )
        val rcbChannel = NotificationChannel(
            CHANNEL_RCB_CRITICAL,
            "Alerty RCB (syrena)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerty RCB z dedykowaną syreną i przyciskiem Wycisz — automatycznie wycisza się w trybie cichym i Nie przeszkadzać."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 800)
            setBypassDnd(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            val audioAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(rcbSoundUri, audioAttrs)
        }

        nm.createNotificationChannel(ongoingChannel)
        nm.createNotificationChannel(alertChannel)
        nm.createNotificationChannel(rcbChannel)
    }

    fun formatStatusTempLabel(tempC: Double): String {
        return "${tempC.roundToInt()}°"
    }

    fun formatOngoingTitle(weather: WeatherApiResponse): String {
        val tempRounded = weather.current.tempC.roundToInt()
        val city = weather.location.name.ifBlank { "MeteoRun" }
        return "$city · ${tempRounded}°C"
    }

    fun formatOngoingBody(
        weather: WeatherApiResponse,
        warningShortLabel: String? = null
    ): String {
        val cur = weather.current
        val cond = RunnerMath.translateWeatherCondition(
            cur.condition.code,
            cur.isDay == 1,
            cur.condition.text
        )
        val feels = cur.feelslikeC.roundToInt()
        val wind = cur.windKph.roundToInt()
        val condLine = "$cond · Odczuw. ${feels}°C · Wiatr $wind km/h"
        return if (!warningShortLabel.isNullOrBlank()) {
            "$condLine\n⚠️ $warningShortLabel"
        } else {
            condLine
        }
    }

    fun extractActiveWarningShortLabel(
        weather: WeatherApiResponse,
        rsoAlerts: List<RegionalAlert>,
        nowTick: Long = System.currentTimeMillis(),
        rsoNotices: List<RegionalAlert> = emptyList()
    ): String? {
        val loc = weather.location
        val countryNorm = loc.country.lowercase(Locale.ROOT).trim()
        val isPoland = countryNorm.isBlank() || countryNorm.contains("poland") || countryNorm.contains("polska")
        if (isPoland) {
            val province = RsoService.resolveLocationVoivodeship(loc)
            if (province != null) {
                val combined = RsoService.mergeAlertsAndRcbNotices(rsoAlerts, rsoNotices, nowTick)
                val matching = RsoService.resolveAlertsForLocation(combined, loc, nowTick)
                    .sortedWith(
                        compareByDescending<RegionalAlert> { RsoService.isActiveRcbAlarm(it, nowTick) }
                            .thenByDescending { it.severity.rank }
                    )
                val top = matching.firstOrNull()
                if (top != null) {
                    if (RsoService.isActiveRcbAlarm(top, nowTick)) {
                        val clean = RsoService.stripRedundantRcbPrefix(top.title).ifBlank { "Zagrożenie" }
                        return "ALERT RCB: $clean"
                    }
                    val degreeStr = when {
                        top.degree != null -> "${top.degree}°"
                        top.severity == RegionalAlertSeverity.HIGH -> "3°"
                        top.severity == RegionalAlertSeverity.MEDIUM -> "2°"
                        top.severity == RegionalAlertSeverity.LOW -> "1°"
                        else -> "Komunikat"
                    }
                    return "${top.title} ($degreeStr)"
                }
            }
        } else {
            val foreign = weather.alerts.firstOrNull {
                val m = RunnerMath.alertMatchesLocation(it, loc.name, loc.region)
                m == true || m == null
            }
            if (foreign != null) {
                val title = (foreign.event ?: foreign.headline ?: "Alert").trim()
                val sev = foreign.severity?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                return "$title$sev"
            }
        }
        return null
    }

    fun renderTemperatureStatusIcon(tempC: Double): IconCompat {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val label = formatStatusTempLabel(tempC)

        val textSize = when {
            label.length <= 2 -> 68f
            label.length == 3 -> 54f
            else -> 42f
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }
        val fm = paint.fontMetrics
        val baseline = size / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, size / 2f, baseline, paint)

        return IconCompat.createWithBitmap(bitmap)
    }

    private fun buildMainPendingIntent(
        context: Context,
        openTabWire: String? = null,
        alertKey: String? = null,
        alertTitle: String? = null,
        noticeTitle: String? = null,
        noticeMessage: String? = null
    ): PendingIntent {
        val hasAlertTarget = !alertKey.isNullOrBlank() || !alertTitle.isNullOrBlank()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.meteorun.OPEN_NOTIFICATION_${openTabWire.orEmpty()}_${alertKey.orEmpty()}"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!openTabWire.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_TAB, openTabWire)
            }
            putExtra(EXTRA_SCROLL_TOP, !hasAlertTarget)
            if (!alertKey.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_ALERT_KEY, alertKey)
            }
            if (!alertTitle.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_ALERT_TITLE, alertTitle)
            }
            if (!noticeTitle.isNullOrBlank()) {
                putExtra(EXTRA_NOTICE_TITLE, noticeTitle)
                putExtra(EXTRA_NOTICE_MESSAGE, noticeMessage.orEmpty())
            }
        }
        val reqCode = "${openTabWire.orEmpty()}:${alertKey.orEmpty()}:${alertTitle.orEmpty()}:${noticeTitle.orEmpty()}".hashCode()
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    fun showOngoingWeatherNotification(
        context: Context,
        weather: WeatherApiResponse,
        showOngoingDetails: Boolean = true,
        showTempInStatusBar: Boolean,
        activeWarningShortLabel: String? = null
    ) {
        if (!showOngoingDetails && !showTempInStatusBar) {
            cancelOngoingWeatherNotification(context)
            return
        }
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val title = formatOngoingTitle(weather)
        val body = formatOngoingBody(weather, activeWarningShortLabel)
        val timeLabel = weather.location.localtime?.split(' ', 'T')?.getOrNull(1)?.take(5)

        val contentText = if (!activeWarningShortLabel.isNullOrBlank()) {
            "${formatOngoingBody(weather)} · ⚠️ $activeWarningShortLabel"
        } else {
            body
        }

        val isRcbOngoing = !activeWarningShortLabel.isNullOrBlank() &&
            activeWarningShortLabel.startsWith("ALERT RCB", ignoreCase = true)

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(buildMainPendingIntent(context, openTabWire = if (isRcbOngoing) "warnings" else null))
            .setShowWhen(showOngoingDetails)

        if (showOngoingDetails) {
            builder
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_LOW)
            if (!timeLabel.isNullOrBlank()) {
                builder.setSubText("Pomiar $timeLabel")
            }
        } else {
            val locSummary = RunnerMath.formatLocationDetailsLabel(weather.location)
                .ifBlank { weather.location.name.ifBlank { "MeteoRun" } }
            val statusSummary = if (!activeWarningShortLabel.isNullOrBlank()) {
                "$locSummary · ⚠️ $activeWarningShortLabel"
            } else {
                locSummary
            }
            builder
                .setContentText(statusSummary)
                .setPriority(NotificationCompat.PRIORITY_MIN)
        }

        if (showTempInStatusBar) {
            builder.setSmallIcon(renderTemperatureStatusIcon(weather.current.tempC))
        } else {
            builder.setSmallIcon(R.drawable.ic_stat_weather)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(ONGOING_NOTIFICATION_ID, builder.build())
        }
    }

    fun cancelOngoingWeatherNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(ONGOING_NOTIFICATION_ID)
        }
    }

    @SuppressLint("MissingPermission")
    fun showPushAlertNotification(
        context: Context,
        signature: String,
        title: String,
        message: String,
        urgent: Boolean = false,
        openTabWire: String? = "warnings",
        soundEnabled: Boolean = true,
        alertKey: String? = null,
        alertTitle: String? = null,
        noticeTitle: String? = null,
        noticeMessage: String? = null,
        isRcb: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = PUSH_NOTIFICATION_BASE_ID + ((signature.hashCode() and 0x7FFF) % 500)
        val channelId = if (isRcb) CHANNEL_RCB_CRITICAL else CHANNEL_PUSH_ALERTS
        val playAudio = soundEnabled && !(isRcb && isSystemSilentOrDnd(context))

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setSilent(!playAudio)
            .setOnlyAlertOnce(!isRcb || !playAudio)
            .setPriority(if (urgent || isRcb) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (urgent && !isRcb) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(if (isRcb) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(buildMainPendingIntent(context, openTabWire, alertKey, alertTitle, noticeTitle, noticeMessage))

        if (isRcb && playAudio) {
            val rcbSoundUri = Uri.parse(
                "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.rcb_alert}"
            )
            builder.setSound(rcbSoundUri, android.media.AudioManager.STREAM_NOTIFICATION)

            val muteIntent = Intent(context, RcbMuteReceiver::class.java).apply {
                action = ACTION_MUTE_RCB
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(EXTRA_MUTE_TITLE, title)
                putExtra(EXTRA_MUTE_MESSAGE, message)
                putExtra(EXTRA_OPEN_TAB, openTabWire)
                putExtra(EXTRA_OPEN_ALERT_KEY, alertKey)
                putExtra(EXTRA_OPEN_ALERT_TITLE, alertTitle)
                putExtra(EXTRA_NOTICE_TITLE, noticeTitle)
                putExtra(EXTRA_NOTICE_MESSAGE, noticeMessage)
            }
            val mutePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId,
                muteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_stat_weather, "Wycisz", mutePendingIntent)
        }

        val notification = builder.build()
        if (isRcb && playAudio) {
            notification.flags = notification.flags or android.app.Notification.FLAG_INSISTENT
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    @SuppressLint("MissingPermission")
    fun silenceRcbNotification(
        context: Context,
        notificationId: Int,
        title: String,
        message: String,
        openTabWire: String? = "warnings",
        alertKey: String? = null,
        alertTitle: String? = null,
        noticeTitle: String? = null,
        noticeMessage: String? = null
    ) {
        val manager = NotificationManagerCompat.from(context)
        runCatching { manager.cancel(notificationId) }
        if (title.isBlank() || !hasNotificationPermission(context)) return
        ensureChannels(context)
        val silentNotification = NotificationCompat.Builder(context, CHANNEL_RCB_CRITICAL)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(buildMainPendingIntent(context, openTabWire, alertKey, alertTitle, noticeTitle, noticeMessage))
            .build()
        runCatching {
            manager.notify(notificationId, silentNotification)
        }
    }
}
