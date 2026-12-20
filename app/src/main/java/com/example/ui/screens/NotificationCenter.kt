package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.NotificationSoundPlayer
import com.example.data.local.NotificationSoundPreset
import com.example.model.AppNotification
import com.example.model.MobileTabId
import com.example.model.NotificationCategory
import com.example.model.NotificationSeverity
import com.example.ui.components.MeteoSubcard
import com.example.ui.components.ToneBadge
import com.example.ui.theme.LocalMeteoTheme
import com.example.ui.theme.hostAwareSystemBarsPadding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class NotificationFilter(val label: String) {
    ALL("Wszystkie"),
    ALERTS("Ostrzeżenia"),
    WORKOUTS("Treningi")
}

private fun formatRelTime(iso: String): String {
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss"
    )
    var ts: Long? = null
    for (p in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(p, Locale.US).apply {
                if (p.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
            }.parse(iso)?.time
        }.getOrNull()
        if (parsed != null) {
            ts = parsed
            break
        }
    }
    if (ts == null) return ""
    val diffMin = ((System.currentTimeMillis() - ts) / 60000L).coerceAtLeast(0L)
    if (diffMin < 1L) return "Przed chwilą"
    if (diffMin < 60L) return "$diffMin min temu"
    val diffH = diffMin / 60L
    if (diffH < 24L) return "$diffH godz. temu"
    return SimpleDateFormat("dd.MM, HH:mm", Locale("pl", "PL")).format(Date(ts))
}

@Composable
fun NotificationCenterDialog(
    notifications: List<AppNotification>,
    soundEnabled: Boolean,
    soundPreset: NotificationSoundPreset,
    onToggleSound: () -> Unit,
    onChangeSoundPreset: (NotificationSoundPreset) -> Unit,
    onMarkAllRead: () -> Unit,
    onMarkRead: (String) -> Unit,
    onClearAll: () -> Unit,
    onNavigateTab: (MobileTabId) -> Unit,
    onOpenNotification: ((AppNotification) -> Unit)? = null,
    onClose: () -> Unit
) {
    val palette = LocalMeteoTheme.current
    var filter by remember { mutableStateOf(NotificationFilter.ALL) }
    var showSoundPicker by remember { mutableStateOf(false) }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val visibleItems = remember(notifications, filter) {
        when (filter) {
            NotificationFilter.ALL -> notifications
            NotificationFilter.ALERTS -> notifications.filter { it.category == NotificationCategory.ALERT }
            NotificationFilter.WORKOUTS -> notifications.filter {
                it.category == NotificationCategory.WORKOUT ||
                    it.category == NotificationCategory.GEAR ||
                    it.category == NotificationCategory.AI
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .then(hostAwareSystemBarsPadding(includeIme = false))
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .heightIn(max = 720.dp),
                shape = RoundedCornerShape(palette.cardRadius),
                color = palette.surfaceSolid,
                border = BorderStroke(1.dp, palette.borderStrong),
                shadowElevation = 18.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceMuted)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Powiadomienia",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            if (unreadCount > 0) {
                                ToneBadge("$unreadCount nowe", tone = "accent")
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showSoundPicker = !showSoundPicker }) {
                                Text("Dźwięk")
                            }
                            IconButton(
                                onClick = onToggleSound,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = if (soundEnabled) "Wycisz dźwięk powiadomień" else "Włącz dźwięk powiadomień",
                                    tint = if (soundEnabled) palette.accent else palette.textMuted
                                )
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(44.dp).testTag("notifications_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Zamknij powiadomienia", tint = palette.textMuted)
                            }
                        }
                    }

                    if (showSoundPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.surfaceMuted.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Wybierz dźwięk powiadomienia",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                TextButton(
                                    onClick = {
                                        NotificationSoundPlayer.play(soundPreset, NotificationSeverity.WARN, force = true)
                                    }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Testuj")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NotificationSoundPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = soundPreset == preset,
                                        onClick = { onChangeSoundPreset(preset) },
                                        label = { Text(preset.label) }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = palette.borderSubtle)
                    }

                    // Filters & Actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NotificationFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = filter == f,
                                    onClick = { filter = f },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                        Row {
                            if (unreadCount > 0) {
                                IconButton(
                                    onClick = onMarkAllRead,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = "Oznacz wszystkie jako przeczytane",
                                        tint = palette.accent
                                    )
                                }
                            }
                            if (notifications.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearAll,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "Wyczyść powiadomienia",
                                        tint = palette.textMuted
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle)

                    if (visibleItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Brak powiadomień w tej kategorii. Tutaj pojawią się alerty pogodowe, importy treningów i zdarzenia w aplikacji.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleItems, key = { it.id }) { item ->
                                val icon = when (item.category) {
                                    NotificationCategory.ALERT -> Icons.Default.Warning
                                    NotificationCategory.WORKOUT -> Icons.Default.DirectionsRun
                                    NotificationCategory.GEAR -> Icons.Default.DirectionsWalk
                                    NotificationCategory.AI -> Icons.Default.TipsAndUpdates
                                    NotificationCategory.SYSTEM -> Icons.Default.Info
                                }
                                val iconTint = when {
                                    item.category == NotificationCategory.ALERT && item.severity == NotificationSeverity.DANGER -> palette.statusDanger
                                    item.category == NotificationCategory.ALERT && item.severity == NotificationSeverity.WARN -> palette.statusWarn
                                    item.category == NotificationCategory.WORKOUT -> palette.statusGood
                                    else -> palette.accent
                                }

                                MeteoSubcard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (onOpenNotification != null) {
                                                onOpenNotification(item)
                                            } else {
                                                onMarkRead(item.id)
                                                item.targetTab?.let(onNavigateTab)
                                            }
                                            onClose()
                                        },
                                    bgColorOverride = if (item.read) palette.surfaceMuted else palette.accentSoft,
                                    borderColorOverride = if (item.read) palette.borderSubtle else palette.accent.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (!item.read) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(palette.accent)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = item.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textSecondary
                                            )
                                            val rel = formatRelTime(item.createdAt)
                                            if (rel.isNotEmpty()) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = rel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.textMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
