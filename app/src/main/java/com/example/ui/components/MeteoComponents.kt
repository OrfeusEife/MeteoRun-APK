package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMeteoTheme

@Composable
fun MeteoCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    borderColorOverride: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalMeteoTheme.current
    val shape = RoundedCornerShape(palette.cardRadius)
    val borderCol = borderColorOverride ?: palette.borderSubtle
    val brush = if (palette.surface != palette.surfaceBottom) {
        Brush.verticalGradient(listOf(palette.surface, palette.surfaceBottom))
    } else {
        Brush.verticalGradient(listOf(palette.surface, palette.surface))
    }

    val cardModifier = modifier
        .then(
            if (palette.cardElevation > 0.dp) {
                Modifier.shadow(
                    elevation = palette.cardElevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.12f)
                )
            } else Modifier
        )
        .clip(shape)
        .background(brush = brush, shape = shape)
        .then(
            if (palette.cardBorderWidth > 0.dp && borderCol != Color.Transparent) {
                Modifier.border(palette.cardBorderWidth, borderCol, shape)
            } else Modifier
        )
        .then(
            if (palette.cardTopAccentWidth > 0.dp) {
                Modifier.drawBehind {
                    val strokePx = palette.cardTopAccentWidth.toPx()
                    drawLine(
                        color = palette.accent,
                        start = Offset(0f, strokePx / 2f),
                        end = Offset(size.width, strokePx / 2f),
                        strokeWidth = strokePx
                    )
                }
            } else Modifier
        )

    Column(
        modifier = cardModifier.padding(contentPadding),
        content = content
    )
}

@Composable
fun MeteoSubcard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    bgColorOverride: Color? = null,
    borderColorOverride: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalMeteoTheme.current
    val shape = RoundedCornerShape(palette.subcardRadius)
    val bg = bgColorOverride ?: when {
        palette.subcardBgIsTransparent -> Color.Transparent
        palette.cardBorderWidth == 0.dp -> palette.surfaceMuted
        else -> palette.surfaceMuted
    }
    val borderCol = borderColorOverride ?: palette.borderSubtle

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .then(
                if (palette.cardBorderWidth > 0.dp && borderCol != Color.Transparent) {
                    Modifier.border(1.dp, borderCol, shape)
                } else if (borderColorOverride != null && borderColorOverride != Color.Transparent) {
                    Modifier.border(1.dp, borderColorOverride, shape)
                } else Modifier
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun ToneBadge(
    text: String,
    tone: String = "accent",
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    val (bg, fg) = when (tone) {
        "lime" -> Color(0x264ADE80) to (if (palette.isDark) Color(0xFF4ADE80) else Color(0xFF15803D))
        "green" -> Color(0x2616A34A) to (if (palette.isDark) Color(0xFF22C55E) else Color(0xFF166534))
        "good", "emerald" -> Color(0x2210B981) to (if (palette.isDark) Color(0xFF34D399) else Color(0xFF047857))
        "ok", "sky" -> Color(0x220EA5E9) to (if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0369A1))
        "warn", "amber" -> Color(0x26F59E0B) to (if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFB45309))
        "orange" -> Color(0x26F97316) to (if (palette.isDark) Color(0xFFFB923C) else Color(0xFFC2410C))
        "darkred" -> Color(0x30B91C1C) to (if (palette.isDark) Color(0xFFEF4444) else Color(0xFF7F1D1D))
        "bad", "red", "rose", "danger" -> Color(0x26EF4444) to (if (palette.isDark) Color(0xFFF87171) else Color(0xFFB91C1C))
        "neutral" -> palette.surfaceMuted to palette.textSecondary
        else -> palette.accentSoft to palette.accent
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = if (palette.surfaceStyle == com.example.model.SurfaceStyle.GLASS) {
            BorderStroke(1.dp, fg.copy(alpha = 0.5f))
        } else null
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalMeteoTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                val glass = palette.surfaceStyle == com.example.model.SurfaceStyle.GLASS
                Box(
                    modifier = Modifier
                        .size(if (glass) 38.dp else 30.dp)
                        .then(
                            if (glass) {
                                Modifier.drawBehind {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(palette.accent.copy(alpha = 0.35f), Color.Transparent)
                                        ),
                                        radius = size.minDimension * 0.95f
                                    )
                                }
                            } else Modifier
                        )
                        .clip(if (glass) CircleShape else RoundedCornerShape(8.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun ReorderableWidgetWrapper(
    title: String,
    editMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalMeteoTheme.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (editMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                color = palette.accentSoft,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Przesuń wyżej",
                            tint = if (canMoveUp) palette.accent else palette.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Przesuń niżej",
                            tint = if (canMoveDown) palette.accent else palette.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        content()
    }
}

@Composable
fun ToastBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoTheme.current
    Surface(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .shadow(8.dp, RoundedCornerShape(14.dp)),
        color = palette.surfaceSolid,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.borderStrong)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}
