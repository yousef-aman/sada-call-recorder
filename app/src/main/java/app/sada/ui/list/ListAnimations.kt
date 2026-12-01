package app.sada.ui.list

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sada.R
import app.sada.ui.Format
import kotlinx.coroutines.delay

const val DELETE_ANIMATION_MS = 400

private val RingMaxRadius = 34.dp
private val RingStroke = 2.dp

private val LeadingCenterInset = 36.dp

// Alpha and rings are read in the draw phase only, so the animation never recomposes the row
@Composable
fun Modifier.deleteEcho(deleting: Boolean): Modifier {
    val progress = remember { Animatable(0f) }
    // A delete that failed or needs the system dialog brings the row back
    LaunchedEffect(deleting) {
        if (deleting) progress.animateTo(1f, tween(DELETE_ANIMATION_MS, easing = LinearEasing)) else progress.snapTo(0f)
    }
    val color = MaterialTheme.colorScheme.primary
    // The rings are drawn outside the fading layer, so they keep their own alpha
    return this
        .drawWithContent {
            drawContent()
            val p = progress.value
            if (p <= 0f) return@drawWithContent
            val inset = LeadingCenterInset.toPx()
            val center = Offset(if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset, size.height / 2)
            val maxRadius = RingMaxRadius.toPx()
            for (index in 0 until EchoRings.COUNT) {
                val alpha = EchoRings.alpha(p, index)
                if (alpha <= 0f) continue
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = maxRadius * EchoRings.radius(p, index),
                    center = center,
                    style = Stroke(RingStroke.toPx()),
                )
            }
        }
        .graphicsLayer { alpha = 1f - progress.value }
}

@Composable
fun RecordingNowRow(sinceElapsed: Long, modifier: Modifier = Modifier) {
    var elapsedMs by remember(sinceElapsed) { mutableLongStateOf(SystemClock.elapsedRealtime() - sinceElapsed) }
    LaunchedEffect(sinceElapsed) {
        while (true) {
            elapsedMs = SystemClock.elapsedRealtime() - sinceElapsed
            delay(1000)
        }
    }
    val pulse by rememberInfiniteTransition(label = "recording").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900), RepeatMode.Reverse),
        label = "pulse",
    )
    val title = stringResource(R.string.list_recording_now)
    val elapsed = Format.duration(elapsedMs)
    val description = stringResource(R.string.list_recording_now_description, elapsed)
    ListItem(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_waveform),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        alpha = pulse
                        scaleY = 0.8f + 0.2f * pulse
                    },
            )
        },
        headlineContent = { Text(title, color = MaterialTheme.colorScheme.error) },
        trailingContent = {
            Text(
                text = elapsed,
                style = TextStyle(fontFeatureSettings = "tnum").merge(MaterialTheme.typography.bodyLarge),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
