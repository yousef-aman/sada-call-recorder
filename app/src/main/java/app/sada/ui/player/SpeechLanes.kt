package app.sada.ui.player

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sada.R
import app.sada.speech.Levels
import app.sada.speech.Segment
import app.sada.speech.SpeechProfile
import app.sada.speech.TalkMood
import app.sada.speech.TalkShare
import kotlin.math.max
import kotlin.math.min

sealed interface SpeechState {
    data object Loading : SpeechState

    class Ready(val profile: SpeechProfile) : SpeechState

    data object Unavailable : SpeechState
}

private val LaneHeight = 26.dp
private val LaneGap = 8.dp
private val LaneCorner = 6.dp
private val TapTolerance = 12.dp
private val BarStep = 3.dp
private val BarWidth = 2.dp
private val PlayheadWidth = 2.dp
private const val SEGMENT_ALPHA = 0.28f
private const val MIN_BAR = 0.25f
private const val BAR_FILL = 0.8f

@Composable
fun SpeechLanes(
    state: SpeechState,
    themLabel: String,
    positionMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
) {
    if (state is SpeechState.Unavailable) return
    val colors = MaterialTheme.colorScheme
    val youColor = colors.primary
    val themColor = colors.tertiary
    val description = stringResource(if (state is SpeechState.Ready) R.string.talk_lanes else R.string.talk_analysing)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) {
        Row(
            modifier = Modifier.padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LaneLabel(stringResource(R.string.talk_you), youColor, Modifier.weight(1f, fill = false))
            LaneLabel(themLabel, themColor, Modifier.weight(1f, fill = false))
        }
        val lanes = Modifier
            .fillMaxWidth()
            .padding(horizontal = ThumbWidth / 2)
            .height(LaneHeight * 2 + LaneGap)
        when (state) {
            SpeechState.Loading -> PlaceholderLanes(lanes)
            is SpeechState.Ready ->
                ProfileLanes(state.profile, positionMs, durationMs, youColor, themColor, onSeek, lanes)
            SpeechState.Unavailable -> Unit
        }
    }
}

@Composable
private fun LaneLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaceholderLanes(modifier: Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val pulse by rememberInfiniteTransition(label = "lanes").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900), RepeatMode.Reverse),
        label = "pulse",
    )
    val density = LocalDensity.current
    val laneHeight = with(density) { LaneHeight.toPx() }
    val gap = with(density) { LaneGap.toPx() }
    val corner = CornerRadius(with(density) { LaneCorner.toPx() })
    Canvas(modifier) {
        val color = track.copy(alpha = track.alpha * pulse)
        drawRoundRect(color, Offset.Zero, Size(size.width, laneHeight), corner)
        drawRoundRect(color, Offset(0f, laneHeight + gap), Size(size.width, laneHeight), corner)
    }
}

private class LaneBars(val segments: List<ClosedFloatingPointRange<Float>>, val bars: FloatArray, val heights: FloatArray)

// Each bar shows the loudest bin under it, drawn only where speech was found
private fun laneBars(segments: List<Segment>, levels: ByteArray, binMs: Int, totalMs: Long, width: Float, step: Float): LaneBars {
    val pxPerMs = width / totalMs
    val ranges = segments.map { (it.startMs * pxPerMs)..max(it.endMs * pxPerMs, it.startMs * pxPerMs + 2f) }
    val xs = ArrayList<Float>()
    val hs = ArrayList<Float>()
    for (range in ranges) {
        var x = range.start + step / 2
        while (x < range.endInclusive) {
            val from = ((x - step / 2) / pxPerMs / binMs).toInt().coerceIn(0, levels.size)
            val to = min(levels.size, ((x + step / 2) / pxPerMs / binMs).toInt() + 1)
            var loudest = 0f
            for (i in from until to) loudest = max(loudest, Levels.fraction(levels[i]))
            xs += x
            hs += MIN_BAR + (1 - MIN_BAR) * loudest
            x += step
        }
    }
    return LaneBars(ranges, xs.toFloatArray(), hs.toFloatArray())
}

@Composable
private fun ProfileLanes(
    profile: SpeechProfile,
    positionMs: () -> Long,
    durationMs: Long,
    youColor: Color,
    themColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val playhead = MaterialTheme.colorScheme.onSurface
    val totalMs = (if (durationMs > 0) durationMs else profile.durationMs).coerceAtLeast(1)
    val density = LocalDensity.current
    val laneHeight = with(density) { LaneHeight.toPx() }
    val gap = with(density) { LaneGap.toPx() }
    val corner = CornerRadius(with(density) { LaneCorner.toPx() })
    val step = with(density) { BarStep.toPx() }
    val barWidth = with(density) { BarWidth.toPx() }
    val playheadWidth = with(density) { PlayheadWidth.toPx() }
    val tolerance = with(density) { TapTolerance.toPx() }
    // pointerInput keeps its first lambda until its keys change
    val seek by rememberUpdatedState(onSeek)
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.toFloat()
        val you = remember(profile, totalMs, width) { laneBars(profile.you, profile.youLevels, profile.binMs, totalMs, width, step) }
        val them = remember(profile, totalMs, width) { laneBars(profile.them, profile.themLevels, profile.binMs, totalMs, width, step) }
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(profile, totalMs) {
                    detectTapGestures { offset ->
                        val lane = if (offset.y < laneHeight + gap / 2) profile.you else profile.them
                        val laneWidth = size.width.toFloat()
                        val tapMs = LaneTap.msAt(offset.x, laneWidth, totalMs)
                        seek(LaneTap.seekTarget(lane, tapMs, LaneTap.msAt(tolerance, laneWidth, totalMs)))
                    }
                },
        ) {
            drawLane(you, top = 0f, laneHeight, youColor, track, corner, barWidth)
            drawLane(them, top = laneHeight + gap, laneHeight, themColor, track, corner, barWidth)
            // Read only while drawing, so a position tick redraws the playhead without recomposing the lanes
            val x = (positionMs().coerceIn(0, totalMs).toFloat() / totalMs * size.width)
                .coerceIn(playheadWidth / 2, size.width - playheadWidth / 2)
            drawLine(playhead, Offset(x, 0f), Offset(x, size.height), playheadWidth, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawLane(
    lane: LaneBars,
    top: Float,
    height: Float,
    color: Color,
    track: Color,
    corner: CornerRadius,
    barWidth: Float,
) {
    drawRoundRect(track, Offset(0f, top), Size(size.width, height), corner)
    val block = color.copy(alpha = SEGMENT_ALPHA)
    for (range in lane.segments) {
        drawRoundRect(block, Offset(range.start, top), Size(range.endInclusive - range.start, height), corner)
    }
    val middle = top + height / 2
    for (i in lane.bars.indices) {
        val half = height * lane.heights[i] / 2 * BAR_FILL
        drawLine(color, Offset(lane.bars[i], middle - half), Offset(lane.bars[i], middle + half), barWidth, StrokeCap.Round)
    }
}

@StringRes
private fun moodText(mood: TalkMood): Int = when (mood) {
    TalkMood.LISTENER -> R.string.talk_listener
    TalkMood.BALANCED -> R.string.talk_balanced
    TalkMood.DOMINANT -> R.string.talk_dominant
}

@Composable
fun TalkSummary(share: TalkShare) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.talk_share, share.percent.toString()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "${stringResource(moodText(share.mood))} ${share.mood.emoji}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun TalkChip(share: TalkShare) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.talk_share, share.percent.toString()) + ". " + stringResource(moodText(share.mood))
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Text(
            text = stringResource(R.string.talk_percent, share.percent.toString()) + " " + share.mood.emoji,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
