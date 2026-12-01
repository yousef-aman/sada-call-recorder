package app.sada.ui.monthly

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sada.R
import app.sada.ui.Format
import app.sada.ui.currentLocale
import app.sada.ui.settings.drawEchoMark
import java.time.format.TextStyle
import java.util.Locale

private const val LONG_VALUE_CHARS = 6

// With no end given the gradient spans the card's measured size, corner to corner
private val CardBrush = Brush.linearGradient(MonthPalette.gradient)

private class TileContent(val value: String, val label: String, val note: String?)

@Composable
fun MonthCard(stats: MonthlyStats, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val tiles = stats.tiles().map { tileContent(it, stats, locale) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(CardBrush)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(40.dp)) { drawEchoMark(center, size.minDimension / 2) }
            Text(
                stringResource(R.string.monthly_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        Text(
            Format.month(stats.month, locale),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tiles.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { StatTile(it, Modifier.weight(1f).fillMaxSize()) }
                }
            }
        }
        Text(
            stringResource(R.string.monthly_footer),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = MonthPalette.FOOTER_ALPHA),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StatTile(tile: TileContent, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = MonthPalette.TILE_ALPHA))
            .padding(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tile.value,
                fontSize = if (tile.value.length > LONG_VALUE_CHARS) 22.sp else 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                tile.label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            tile.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = MonthPalette.NOTE_ALPHA),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun tileContent(tile: Tile, stats: MonthlyStats, locale: Locale): TileContent = when (tile) {
    Tile.HOURS -> TileContent(Format.hours(stats.totalMs), stringResource(R.string.monthly_tile_hours), null)
    Tile.CALLS -> TileContent(
        stats.calls.toString(),
        stringResource(R.string.monthly_tile_calls),
        stringResource(R.string.monthly_calls_split, stats.incoming.toString(), stats.outgoing.toString()),
    )
    Tile.LONGEST -> TileContent(Format.duration(stats.longestMs), stringResource(R.string.monthly_tile_longest), null)
    Tile.AVERAGE -> TileContent(Format.duration(stats.averageMs), stringResource(R.string.monthly_tile_average), null)
    Tile.BUSIEST -> TileContent(
        stats.busiestDay?.getDisplayName(TextStyle.FULL, locale).orEmpty(),
        stringResource(R.string.monthly_tile_busiest),
        null,
    )
    Tile.LISTENER -> TileContent(
        stats.listenerCalls.toString(),
        stringResource(R.string.monthly_tile_listener),
        stats.averageSharePercent?.let { stringResource(R.string.monthly_listener_share, it.toString()) },
    )
}
