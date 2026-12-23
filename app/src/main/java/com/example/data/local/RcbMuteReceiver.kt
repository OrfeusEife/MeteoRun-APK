package com.example.data.local

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RcbMuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MeteoSystemNotifier.ACTION_MUTE_RCB) return
        NotificationSoundPlayer.stopRcbAlertSound()
        val notificationId = intent.getIntExtra(MeteoSystemNotifier.EXTRA_NOTIFICATION_ID, -1)
        if (notificationId < 0) return
        val title = intent.getStringExtra(MeteoSystemNotifier.EXTRA_MUTE_TITLE).orEmpty()
        val message = intent.getStringExtra(MeteoSystemNotifier.EXTRA_MUTE_MESSAGE).orEmpty()
        val openTabWire = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_TAB)
        val alertKey = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_ALERT_KEY)
        val alertTitle = intent.getStringExtra(MeteoSystemNotifier.EXTRA_OPEN_ALERT_TITLE)
        val noticeTitle = intent.getStringExtra(MeteoSystemNotifier.EXTRA_NOTICE_TITLE)
        val noticeMessage = intent.getStringExtra(MeteoSystemNotifier.EXTRA_NOTICE_MESSAGE)
        MeteoSystemNotifier.silenceRcbNotification(
            context = context,
            notificationId = notificationId,
            title = title,
            message = message,
            openTabWire = openTabWire,
            alertKey = alertKey,
            alertTitle = alertTitle,
            noticeTitle = noticeTitle,
            noticeMessage = noticeMessage
        )
    }
}
