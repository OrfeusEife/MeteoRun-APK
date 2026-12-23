package com.example.data.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MeteoRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isRefreshAlarm = action == MeteoBackgroundScheduler.ACTION_ALARM_REFRESH
        val isBootOrUpdate = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!isRefreshAlarm && !isBootOrUpdate) return

        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesRepository(appCtx).preferencesFlow.first()
                val enabled = MeteoBackgroundScheduler.shouldEnableBackgroundSync(
                    bgPushEnabled = prefs.bgPushEnabled,
                    ongoingStatusEnabled = prefs.ongoingStatusEnabled,
                    statusBarTempEnabled = prefs.statusBarTempEnabled,
                    hasActiveWidgets = MeteoBackgroundScheduler.hasActiveWidgets(appCtx)
                )
                MeteoBackgroundScheduler.syncSchedule(
                    context = appCtx,
                    enabled = enabled,
                    intervalMinutes = prefs.bgCheckIntervalMinutes
                )
                if (enabled) {
                    MeteoBackgroundScheduler.triggerImmediateCheck(appCtx)
                }
            } catch (_: Exception) {
                // Keep receiver crash-free on strict OEM background limits.
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
