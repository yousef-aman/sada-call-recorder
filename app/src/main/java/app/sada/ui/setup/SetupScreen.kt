package app.sada.ui.setup

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sada.R
import app.sada.recorder.EngineStartResult
import app.sada.recorder.EngineStartText
import app.sada.ui.layoutTextDirection

private enum class StepState { DONE, CURRENT, PENDING }

private class StepCopy(@param:StringRes val title: Int, @param:StringRes val body: Int, @param:StringRes val action: Int)

private val BadgeSize = 32.dp
private val BadgeGap = 16.dp

@Composable
fun SetupScreen(
    status: SetupStatus,
    starting: Boolean,
    lastResult: EngineStartResult?,
    onPermissions: () -> Unit,
    onBattery: () -> Unit,
    onDeveloperOptions: () -> Unit,
    onPairing: () -> Unit,
    onEngine: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SetupHeader()
        Spacer(Modifier.height(12.dp))
        SetupStep.entries.forEachIndexed { index, step ->
            val state = when {
                status.isDone(step) -> StepState.DONE
                step == status.currentStep -> StepState.CURRENT
                else -> StepState.PENDING
            }
            StepCard(
                number = index + 1,
                copy = copyOf(step, status, lastResult),
                state = state,
                busy = step == SetupStep.ENGINE && starting,
                onAction = when (step) {
                    SetupStep.PERMISSIONS -> onPermissions
                    SetupStep.BATTERY -> onBattery
                    SetupStep.DEVELOPER_OPTIONS -> onDeveloperOptions
                    SetupStep.PAIRING -> onPairing
                    SetupStep.ENGINE -> onEngine
                },
            )
        }
        AnimatedVisibility(visible = status.complete) {
            ReadyCard(onDone)
        }
    }
}

private fun copyOf(step: SetupStep, status: SetupStatus, lastResult: EngineStartResult?): StepCopy = when (step) {
    SetupStep.PERMISSIONS -> StepCopy(
        R.string.setup_permissions_title,
        R.string.setup_permissions_body,
        R.string.setup_permissions_action,
    )
    SetupStep.BATTERY -> StepCopy(
        R.string.setup_battery_title,
        R.string.setup_battery_body,
        R.string.setup_battery_action,
    )
    SetupStep.DEVELOPER_OPTIONS -> StepCopy(
        R.string.setup_developer_title,
        R.string.setup_developer_body,
        if (status.developerOptions) R.string.setup_developer_usb_action else R.string.setup_developer_action,
    )
    SetupStep.PAIRING -> StepCopy(
        R.string.setup_pairing_title,
        R.string.setup_pairing_body,
        R.string.setup_pairing_action,
    )
    SetupStep.ENGINE -> StepCopy(
        R.string.setup_engine_title,
        EngineStartText.forEngineStep(lastResult),
        R.string.setup_engine_action,
    )
}

@Composable
private fun SetupHeader() {
    val colors = MaterialTheme.colorScheme
    Column {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.setup_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.setup_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun StepCard(number: Int, copy: StepCopy, state: StepState, busy: Boolean, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val current = state == StepState.CURRENT
    val alpha by animateFloatAsState(if (state == StepState.PENDING) 0.5f else 1f, label = "stepAlpha")
    val container by animateColorAsState(
        if (current) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        label = "stepContainer",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(alpha),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
        border = if (current) BorderStroke(1.dp, colors.primary) else null,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBadge(number, state)
                Spacer(Modifier.width(BadgeGap))
                Text(
                    text = stringResource(copy.title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            }
            AnimatedVisibility(visible = current) {
                Column(Modifier.padding(start = BadgeSize + BadgeGap, top = 8.dp)) {
                    Text(
                        text = stringResource(copy.body),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = layoutTextDirection()),
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onAction,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.engine_starting_short))
                        } else {
                            Text(stringResource(copy.action))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepBadge(number: Int, state: StepState) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (state) {
        StepState.DONE -> colors.primaryContainer to colors.onPrimaryContainer
        StepState.CURRENT -> colors.primary to colors.onPrimary
        StepState.PENDING -> Color.Transparent to colors.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(BadgeSize)
            .clip(CircleShape)
            .background(container)
            .then(if (state == StepState.PENDING) Modifier.border(1.5.dp, colors.outline, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (state == StepState.DONE) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = stringResource(R.string.setup_step_done),
                tint = content,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Text(text = number.toString(), style = MaterialTheme.typography.titleSmall, color = content)
        }
    }
}

@Composable
private fun ReadyCard(onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.setup_ready_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onPrimaryContainer,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.setup_ready_action))
            }
        }
    }
}
