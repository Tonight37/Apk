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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RootStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Draws a subtle dual-corner ambient aurora wash behind the entire app canvas
 * so screens share a rich, cohesive depth rather than flat solid backgrounds.
 */
@Composable
fun Modifier.ambientDeckBackdrop(darkTheme: Boolean): Modifier {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val base = MaterialTheme.colorScheme.background
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (darkTheme) 0.045f else 0.032f)
    return this
        .background(base)
        .drawBehind {
            val topAlpha = if (darkTheme) 0.14f else 0.08f
            val sideAlpha = if (darkTheme) 0.10f else 0.06f
            val r1 = size.maxDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = topAlpha), Color.Transparent),
                    center = Offset(size.width * 0.12f, -size.height * 0.04f),
                    radius = r1,
                ),
                radius = r1,
                center = Offset(size.width * 0.12f, -size.height * 0.04f),
            )
            val r2 = size.maxDimension * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = sideAlpha), Color.Transparent),
                    center = Offset(size.width * 0.96f, size.height * 0.28f),
                    radius = r2,
                ),
                radius = r2,
                center = Offset(size.width * 0.96f, size.height * 0.28f),
            )
            // Subtle bottom-left depth bloom
            val r3 = size.maxDimension * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = topAlpha * 0.5f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.98f),
                    radius = r3,
                ),
                radius = r3,
                center = Offset(size.width * 0.1f, size.height * 0.98f),
            )
            // Architectural dot matrix matching the Admin Console backdrop
            val step = 24.dp.toPx()
            val dotRadius = 1.dp.toPx()
            if (step > 0f && size.width > 0f && size.height > 0f) {
                var y = step * 0.5f
                while (y < size.height) {
                    var x = step * 0.5f
                    while (x < size.width) {
                        drawCircle(
                            color = gridColor,
                            radius = dotRadius,
                            center = Offset(x, y),
                        )
                        x += step
                    }
                    y += step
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
    if (active) {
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
                    .drawBehind {
                        drawCircle(
                            color = color.copy(alpha = haloAlpha),
                            radius = (this.size.minDimension / 2f) * haloScale,
                        )
                    },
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
    val baseColor = MaterialTheme.colorScheme.surface
    val secondaryGlow = if (glowColor == Color.Transparent) Color.Transparent else glowColor
    val surfaceTop = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    Surface(
        shape = shape,
        color = baseColor,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    borderColor.copy(alpha = (borderColor.alpha * 1.3f).coerceAtMost(0.95f)),
                    borderColor.copy(alpha = (borderColor.alpha * 0.45f).coerceAtLeast(0.14f)),
                ),
            ),
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    // Subtle vertical gradient depth sheen
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(surfaceTop, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f,
                        ),
                    )
                    val primaryRadius = size.maxDimension * 0.85f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.25f),
                                glowColor.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.1f, -size.height * 0.08f),
                            radius = primaryRadius,
                        ),
                        radius = primaryRadius,
                        center = Offset(size.width * 0.1f, -size.height * 0.08f),
                    )
                    if (secondaryGlow != Color.Transparent) {
                        val trailRadius = size.maxDimension * 0.58f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    secondaryGlow.copy(alpha = 0.12f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.96f, size.height * 0.96f),
                                radius = trailRadius,
                            ),
                            radius = trailRadius,
                            center = Offset(size.width * 0.96f, size.height * 0.96f),
                        )
                    }
                    // Machined top-edge specular sheen
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.16f),
                                glowColor.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                        ),
                        start = Offset(size.width * 0.06f, 1f),
                        end = Offset(size.width * 0.94f, 1f),
                        strokeWidth = 1.6f,
                    )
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
