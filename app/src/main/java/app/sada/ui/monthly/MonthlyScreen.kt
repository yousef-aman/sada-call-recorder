package app.sada.ui.monthly

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sada.R
import app.sada.SadaApp
import app.sada.ui.Format
import app.sada.ui.currentLocale
import app.sada.ui.startSafely
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CARD_RATIO = 0.62f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as SadaApp).container }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }
    val recordings by remember { container.repository.observe() }.collectAsStateWithLifecycle(initialValue = null)
    val loaded = recordings

    val months = remember(loaded) { loaded?.let { MonthPicker.months(it, zone) }.orEmpty() }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val month = picked?.let(YearMonth::parse)?.takeIf { it in months } ?: MonthPicker.default(today, months)
    val stats = remember(loaded, month) { month?.let { MonthlyStats.of(loaded.orEmpty(), it, zone) } }

    LaunchedEffect(month) {
        month?.let { MonthPicker.openedKey(today, it) }?.let { container.prefs.monthlyOpened = it }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.monthly_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                loaded == null -> Unit
                stats == null || month == null -> MonthlyEmpty()
                else -> MonthlyContent(
                    stats = stats,
                    onPrevious = { MonthPicker.previous(month, months)?.let { picked = it.toString() } },
                    onNext = { MonthPicker.next(month, months)?.let { picked = it.toString() } },
                    hasPrevious = MonthPicker.previous(month, months) != null,
                    hasNext = MonthPicker.next(month, months) != null,
                )
            }
        }
    }
}

@Composable
private fun MonthlyContent(
    stats: MonthlyStats,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val chooserTitle = stringResource(R.string.monthly_share_chooser)
    val failed = stringResource(R.string.monthly_share_failed)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onPrevious, enabled = hasPrevious) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.monthly_prev))
            }
            Text(
                Format.month(stats.month, currentLocale()),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = onNext, enabled = hasNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.monthly_next))
            }
        }
        MonthCard(
            stats = stats,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .aspectRatio(CARD_RATIO)
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        )
        Button(
            onClick = {
                scope.launch {
                    runCatching {
                        val bitmap = layer.toImageBitmap().asAndroidBitmap()
                        withContext(Dispatchers.IO) { MonthlyShare.save(context, bitmap, stats.month) }
                    }.onSuccess { uri ->
                        context.startSafely(MonthlyShare.chooser(uri, chooserTitle))
                    }.onFailure {
                        Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.monthly_share))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MonthlyEmpty() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            rememberVectorPainter(Icons.Default.Star),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.monthly_empty_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.monthly_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
