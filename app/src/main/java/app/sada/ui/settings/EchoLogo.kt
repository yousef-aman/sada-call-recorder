package app.sada.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sada.R
import app.sada.ui.theme.BrandTeal

private const val TOTAL_MS = 1_200
private const val RING_COUNT = 3
private const val STAGGER_MS = 250
private const val RING_MS = TOTAL_MS - (RING_COUNT - 1) * STAGGER_MS

private val BAR_HALF_HEIGHTS = floatArrayOf(2f, 7f, 13f, 18f, 13f, 7f, 2f)

@Composable
fun EchoLogo(modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    val ringColor = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.settings_logo_description)

    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(TOTAL_MS, easing = LinearEasing))
    }

    Canvas(
        modifier = modifier
            .size(168.dp)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                taps++
            },
    ) {
        val center = Offset(size.width / 2, size.height / 2)
        val logoRadius = 36.dp.toPx()
        val maxRadius = size.minDimension / 2
        val elapsed = progress.value * TOTAL_MS

        for (ring in 0 until RING_COUNT) {
            val t = ((elapsed - ring * STAGGER_MS) / RING_MS).coerceIn(0f, 1f)
            if (t <= 0f || t >= 1f) continue
            val eased = 1f - (1f - t) * (1f - t)
            drawCircle(
                color = ringColor.copy(alpha = 0.55f * (1f - t)),
                radius = logoRadius + (maxRadius - logoRadius) * eased,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        drawEchoMark(center, logoRadius)
    }
}

fun DrawScope.drawEchoMark(center: Offset, radius: Float) {
    drawCircle(BrandTeal, radius = radius, center = center)
    val unit = radius / 36f
    val spacing = 5.5f * unit
    val stroke = 3.4f * unit
    BAR_HALF_HEIGHTS.forEachIndexed { i, half ->
        val x = center.x + (i - 3) * spacing
        val h = half * 1.35f * unit
        drawLine(
            color = Color.White,
            start = Offset(x, center.y - h),
            end = Offset(x, center.y + h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
