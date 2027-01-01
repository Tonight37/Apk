package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RootStatus
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BackdropStyle
import com.example.ui.theme.CardStyle
import com.example.ui.theme.LocalAppAppearance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Draws a subtle dual-corner ambient aurora wash behind the entire app canvas
 * so screens share a rich, cohesive depth rather than flat solid backgrounds.
 */
@Composable
fun Modifier.ambientDeckBackdrop(darkTheme: Boolean): Modifier {
    val appearance = LocalAppAppearance.current
    val effectiveDark = appearance.isDark || darkTheme
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val base = MaterialTheme.colorScheme.background
    if (appearance.backdropStyle == BackdropStyle.FLAT) {
        return this.background(base)
    }
    val showGrid = appearance.backdropStyle == BackdropStyle.AURORA_GRID
    val isAmoled = appearance.themeMode == AppThemeMode.AMOLED
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = when {
            !effectiveDark -> 0.034f
            isAmoled -> 0.036f
            else -> 0.048f
        },
    )
    val topAlpha = when {
        !effectiveDark -> 0.085f
        isAmoled -> 0.11f
        else -> 0.15f
    }
    val sideAlpha = when {
        !effectiveDark -> 0.065f
        isAmoled -> 0.08f
        else -> 0.11f
    }
    return this
        .background(base)
        .drawWithCache {
            val w = size.width
            val h = size.height
            val maxDim = size.maxDimension
            val c1 = Offset(w * 0.12f, -h * 0.04f)
            val r1 = maxDim * 0.62f
            val b1 = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = topAlpha), Color.Transparent),
                center = c1,
                radius = r1,
            )
            val c2 = Offset(w * 0.96f, h * 0.28f)
            val r2 = maxDim * 0.56f
            val b2 = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = sideAlpha), Color.Transparent),
                center = c2,
                radius = r2,
            )
            val c3 = Offset(w * 0.1f, h * 0.98f)
            val r3 = maxDim * 0.52f
            val b3 = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = topAlpha * 0.5f), Color.Transparent),
                center = c3,
                radius = r3,
            )
            val dots = if (showGrid && w > 0f && h > 0f) {
                val step = 24.dp.toPx()
                val cols = ((w - step * 0.5f) / step).toInt().coerceAtLeast(0) + 1
                val rows = ((h - step * 0.5f) / step).toInt().coerceAtLeast(0) + 1
                ArrayList<Offset>(cols * rows).apply {
                    var y = step * 0.5f
                    while (y < h) {
                        var x = step * 0.5f
                        while (x < w) {
                            add(Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
            } else {
                emptyList()
            }
            val dotStroke = 2.dp.toPx()
            onDrawBehind {
                drawCircle(brush = b1, radius = r1, center = c1)
                drawCircle(brush = b2, radius = r2, center = c2)
                drawCircle(brush = b3, radius = r3, center = c3)
                if (dots.isNotEmpty()) {
                    drawPoints(
                        points = dots,
                        pointMode = PointMode.Points,
                        color = gridColor,
                        strokeWidth = dotStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
}

@Composable
fun PulseStatusDot(
    color: Color,
    active: Boolean,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val animate = active && !LocalAppAppearance.current.reducedMotion
    if (animate) {
        val transition = rememberInfiniteTransition(label = "pulse_dot")
        val haloScale by transition.animateFloat(
            initialValue = 1.15f,
            targetValue = 2.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dot_halo_scale",
        )
        val haloAlpha by transition.animateFloat(
            initialValue = 0.5f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dot_halo_alpha",
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.size(size),
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        scaleX = haloScale
                        scaleY = haloScale
                        alpha = haloAlpha
                    }
                    .clip(CircleShape)
                    .background(color),
            )
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .alpha(0.85f)
                .background(color),
        )
    }
}

@Composable
fun GlowHeroSurface(
    glowColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable BoxScope.() -> Unit,
) {
    val appearance = LocalAppAppearance.current
    val isFlat = appearance.cardStyle == CardStyle.OUTLINED
    val baseColor = MaterialTheme.colorScheme.surface
    val secondaryGlow = if (glowColor == Color.Transparent || isFlat) Color.Transparent else glowColor
    val surfaceTop = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isFlat) 0f else 0.28f)
    Surface(
        shape = shape,
        color = baseColor,
        tonalElevation = if (isFlat) 0.dp else 2.dp,
        shadowElevation = if (isFlat) 0.dp else 6.dp,
        border = BorderStroke(
            width = if (isFlat) 1.2.dp else 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    borderColor.copy(alpha = (borderColor.alpha * if (isFlat) 1.15f else 1.3f).coerceAtMost(0.95f)),
                    borderColor.copy(alpha = (borderColor.alpha * if (isFlat) 0.65f else 0.45f).coerceAtLeast(0.18f)),
                ),
            ),
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (isFlat) {
            Box(modifier = Modifier.fillMaxWidth(), content = content)
            return@Surface
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val maxDim = size.maxDimension
                    val topSheen = Brush.verticalGradient(
                        colors = listOf(surfaceTop, Color.Transparent),
                        startY = 0f,
                        endY = h * 0.55f,
                    )
                    val primaryRadius = maxDim * 0.85f
                    val primaryCenter = Offset(w * 0.1f, -h * 0.08f)
                    val primaryBrush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.26f),
                            glowColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = primaryCenter,
                        radius = primaryRadius,
                    )
                    val hasTrail = secondaryGlow != Color.Transparent
                    val trailRadius = maxDim * 0.58f
                    val trailCenter = Offset(w * 0.96f, h * 0.96f)
                    val trailBrush = if (hasTrail) {
                        Brush.radialGradient(
                            colors = listOf(
                                secondaryGlow.copy(alpha = 0.13f),
                                Color.Transparent,
                            ),
                            center = trailCenter,
                            radius = trailRadius,
                        )
                    } else null
                    val edgeBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f),
                            glowColor.copy(alpha = 0.26f),
                            Color.Transparent,
                        ),
                    )
                    val edgeStart = Offset(w * 0.06f, 1f)
                    val edgeEnd = Offset(w * 0.94f, 1f)
                    onDrawBehind {
                        drawRect(brush = topSheen)
                        drawCircle(brush = primaryBrush, radius = primaryRadius, center = primaryCenter)
                        if (trailBrush != null) {
                            drawCircle(brush = trailBrush, radius = trailRadius, center = trailCenter)
                        }
                        drawLine(
                            brush = edgeBrush,
                            start = edgeStart,
                            end = edgeEnd,
                            strokeWidth = 1.6f,
                        )
                    }
                },
            content = content,
        )
    }
}

@Composable
fun WindowChromeDots(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color(0xFFFF5F57).copy(alpha = 0.85f)),
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color(0xFFFEBC2E).copy(alpha = 0.85f)),
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color(0xFF28C840).copy(alpha = 0.85f)),
        )
    }
}

@Composable
fun KillJobPillButton(
    isCancelling: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val error = MaterialTheme.colorScheme.error
    val container = if (isCancelling) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    Surface(
        onClick = { if (!isCancelling) onClick() },
        enabled = !isCancelling,
        shape = RoundedCornerShape(999.dp),
        color = container,
        border = BorderStroke(1.dp, error.copy(alpha = if (isCancelling) 0.4f else 0.72f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 11.dp else 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isCancelling) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = error,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Kill running command",
                    tint = error,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = if (isCancelling) "Killing…" else if (compact) "Stop" else "Kill Job",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    badge: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 15.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(accentColor, accentColor.copy(alpha = 0.45f)),
                        ),
                    ),
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.05.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.34f),
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            Color.Transparent,
                        )
                    )
                ),
        )
        if (!badge.isNullOrBlank()) {
            StatusBadge(label = badge, active = true, accentColor = accentColor)
        }
    }
}

@Composable
fun RootStatusPill(
    status: RootStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (label, dotColor, bgColor, fgColor) = when (status) {
        RootStatus.GRANTED -> Quad(
            "UID 0",
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        RootStatus.CHECKING -> Quad(
            "SU…",
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        RootStatus.DENIED, RootStatus.UNAVAILABLE -> Quad(
            "NO SU",
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        RootStatus.UNKNOWN -> Quad(
            "ROOT?",
            MaterialTheme.colorScheme.outline,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f)),
        shadowElevation = if (status == RootStatus.GRANTED) 2.dp else 0.dp,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            PulseStatusDot(
                color = dotColor,
                active = status == RootStatus.GRANTED || status == RootStatus.CHECKING,
                size = 7.dp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.45.sp,
                color = fgColor,
            )
        }
    }
}

@Composable
fun StatusBadge(
    label: String,
    active: Boolean,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val container = if (active) {
        accentColor.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val textColor = if (active) accentColor else inactiveColor
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
        border = BorderStroke(
            width = 0.85.dp,
            color = if (active) accentColor.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.5.dp, vertical = 3.dp),
        )
    }
}

fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(ms))
}

fun formatShortTime(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
}

fun formatBytes(bytes: Int): String = formatBytes(bytes.toLong())

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> "%.2f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000L -> "%.1f KB".format(bytes / 1_000.0)
    else -> "$bytes B"
}

@Composable
fun PasswordStrengthBar(
    password: String,
    modifier: Modifier = Modifier,
) {
    if (password.isEmpty()) return
    var score = 0
    if (password.length >= 4) score++
    if (password.length >= 8) score++
    if (password.length >= 12) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++

    val (fraction, label, barColor) = when {
        score <= 2 -> Triple(0.25f, "Weak password", MaterialTheme.colorScheme.error)
        score <= 3 -> Triple(0.52f, "Fair password", MaterialTheme.colorScheme.tertiary)
        score <= 4 -> Triple(0.78f, "Good password", MaterialTheme.colorScheme.secondary)
        else -> Triple(1.0f, "Strong password", MaterialTheme.colorScheme.primary)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = barColor,
            )
            Text(
                text = "${password.length} chars",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
