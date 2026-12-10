@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.douek.hometv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.formatHvacMode
import com.douek.hometv.data.formatTemp
import com.douek.hometv.ui.theme.TvPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntityControlOverlay(
    entity: HaEntity,
    onDismiss: () -> Unit,
    onStepClimateTemp: (Double) -> Unit,
    onSetClimateMode: (String) -> Unit,
    onSetClimateFan: (String) -> Unit,
    onToggleLight: () -> Unit,
    onSetLightBrightness: (Int) -> Unit,
    onSetLightColorTemp: (Int) -> Unit,
    onCoverAction: (String) -> Unit,
    onSetCoverPosition: (Int) -> Unit,
    onVacuumAction: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(entity.entityId) {
        runCatching { initialFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 540.dp, max = 720.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(TvPalette.BackgroundElevated)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = entity.friendlyName,
                        color = TvPalette.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = listOfNotNull(entity.areaName, entity.displayState()).joinToString(" · "),
                        color = TvPalette.TextSecondary,
                        fontSize = 15.sp,
                    )
                }
                TvPillButton(
                    icon = Icons.Rounded.Close,
                    label = "Done",
                    onClick = onDismiss,
                )
            }

            when (entity.domain) {
                "climate" -> ClimateModalContent(
                    entity = entity,
                    initialFocus = initialFocus,
                    onStepTemp = onStepClimateTemp,
                    onSetMode = onSetClimateMode,
                    onSetFan = onSetClimateFan,
                )
                "cover" -> CoverModalContent(
                    entity = entity,
                    initialFocus = initialFocus,
                    onCoverAction = onCoverAction,
                    onSetPosition = onSetCoverPosition,
                )
                "light" -> LightModalContent(
                    entity = entity,
                    initialFocus = initialFocus,
                    onToggle = onToggleLight,
                    onSetBrightness = onSetLightBrightness,
                    onSetColorTemp = onSetLightColorTemp,
                )
                "vacuum" -> VacuumModalContent(
                    entity = entity,
                    initialFocus = initialFocus,
                    onVacuumAction = onVacuumAction,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClimateModalContent(
    entity: HaEntity,
    initialFocus: FocusRequester,
    onStepTemp: (Double) -> Unit,
    onSetMode: (String) -> Unit,
    onSetFan: (String) -> Unit,
) {
    val (_, accent) = climateAccent(entity.state)

    // Temperature row
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(TvPalette.SurfaceCard)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BigCircleButton(
            icon = Icons.Rounded.Remove,
            contentDescription = "Decrease temperature",
            accent = accent,
            onClick = { onStepTemp(-entity.tempStep) },
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = entity.targetTemperature?.let { "${it.formatTemp()}°C" } ?: "--°C",
                color = TvPalette.TextPrimary,
                fontSize = 56.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            entity.currentTemperature?.let { curr ->
                Text(
                    text = "Current Room: ${curr.formatTemp()}°C",
                    color = TvPalette.TextSecondary,
                    fontSize = 15.sp,
                )
            }
        }

        BigCircleButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Increase temperature",
            accent = accent,
            modifier = Modifier.focusRequester(initialFocus),
            onClick = { onStepTemp(entity.tempStep) },
        )
    }

    // HVAC Modes
    if (entity.hvacModes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "MODE",
                color = TvPalette.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val orderedModes = listOf("off", "cool", "heat", "dry", "fan_only", "auto", "heat_cool")
                    .filter { it in entity.hvacModes } +
                    entity.hvacModes.filter { it !in setOf("off", "cool", "heat", "dry", "fan_only", "auto", "heat_cool") }

                orderedModes.forEach { mode ->
                    val isSelected = entity.state.equals(mode, ignoreCase = true)
                    val (_, modeAccent) = climateAccent(mode)
                    TvPillButton(
                        icon = if (mode == "off") Icons.Rounded.PowerSettingsNew else climateIcon(mode),
                        label = formatHvacMode(mode),
                        containerColor = if (isSelected) modeAccent.copy(alpha = 0.28f) else TvPalette.SurfacePill,
                        contentColor = if (isSelected) modeAccent else TvPalette.TextPrimary,
                        focusedContainerColor = if (mode == "off") TvPalette.DangerRed else modeAccent,
                        focusedContentColor = if (mode == "off") Color.White else Color(0xFF06131E),
                        onClick = { onSetMode(mode) },
                    )
                }
            }
        }
    }

    // Fan Modes
    if (entity.fanModes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "FAN SPEED",
                color = TvPalette.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                entity.fanModes.forEach { fan ->
                    val isSelected = entity.fanMode.equals(fan, ignoreCase = true)
                    TvPillButton(
                        label = fan.replace('_', ' ').replaceFirstChar { it.uppercaseChar() },
                        containerColor = if (isSelected) TvPalette.AccentCyanSoft else TvPalette.SurfacePill,
                        contentColor = if (isSelected) TvPalette.AccentCyan else TvPalette.TextPrimary,
                        onClick = { onSetFan(fan) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverModalContent(
    entity: HaEntity,
    initialFocus: FocusRequester,
    onCoverAction: (String) -> Unit,
    onSetPosition: (Int) -> Unit,
) {
    val pos = entity.currentPosition
    if (pos != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(TvPalette.SurfaceCard)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Shutter Position", color = TvPalette.TextSecondary, fontSize = 15.sp)
                Text("$pos% Open", color = TvPalette.ActiveGreen, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(TvPalette.SurfacePill),
            ) {
                Box(
                    modifier = Modifier
                        .height(12.dp)
                        .fillMaxWidth(pos.coerceIn(0, 100) / 100f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TvPalette.ActiveGreen),
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TvPillButton(
            icon = Icons.Rounded.ArrowUpward,
            label = "Open",
            focusedContainerColor = TvPalette.ActiveGreen,
            onClick = { onCoverAction("open_cover") },
            modifier = Modifier.weight(1f).focusRequester(initialFocus),
        )
        TvPillButton(
            icon = Icons.Rounded.Stop,
            label = "Stop",
            focusedContainerColor = TvPalette.LightOnAccent,
            onClick = { onCoverAction("stop_cover") },
            modifier = Modifier.weight(1f),
        )
        TvPillButton(
            icon = Icons.Rounded.ArrowDownward,
            label = "Close",
            focusedContainerColor = TvPalette.AccentCyan,
            onClick = { onCoverAction("close_cover") },
            modifier = Modifier.weight(1f),
        )
    }

    if (entity.supportsCoverPosition) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "QUICK POSITION",
                color = TvPalette.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0, 25, 50, 75, 100).forEach { pct ->
                    val active = pos != null && kotlin.math.abs(pos - pct) <= 5
                    TvPillButton(
                        label = "$pct%",
                        containerColor = if (active) TvPalette.ActiveGreenBg else TvPalette.SurfacePill,
                        contentColor = if (active) TvPalette.ActiveGreen else TvPalette.TextPrimary,
                        onClick = { onSetPosition(pct) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightModalContent(
    entity: HaEntity,
    initialFocus: FocusRequester,
    onToggle: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetColorTemp: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvPillButton(
            icon = Icons.Rounded.PowerSettingsNew,
            label = if (entity.isActive) "Turn Off" else "Turn On",
            containerColor = if (entity.isActive) TvPalette.LightOnBg else TvPalette.SurfacePill,
            contentColor = if (entity.isActive) TvPalette.LightOnAccent else TvPalette.TextPrimary,
            focusedContainerColor = TvPalette.LightOnAccent,
            onClick = onToggle,
            modifier = Modifier.focusRequester(initialFocus),
        )
    }

    if (entity.supportsBrightness) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("BRIGHTNESS", color = TvPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(10, 25, 50, 75, 100).forEach { pct ->
                    TvPillButton(
                        label = "$pct%",
                        focusedContainerColor = TvPalette.LightOnAccent,
                        onClick = { onSetBrightness(pct) },
                    )
                }
            }
        }
    }

    if (entity.supportsColorTemp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("COLOR TEMPERATURE", color = TvPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Warm" to 2700, "Soft" to 3500, "Daylight" to 5000, "Cool" to 6200).forEach { (name, k) ->
                    val clamped = k.coerceIn(entity.minColorTempKelvin, entity.maxColorTempKelvin)
                    TvPillButton(
                        label = name,
                        onClick = { onSetColorTemp(clamped) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VacuumModalContent(
    entity: HaEntity,
    initialFocus: FocusRequester,
    onVacuumAction: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TvPillButton(
            icon = Icons.Rounded.PlayArrow,
            label = "Start",
            focusedContainerColor = TvPalette.ActiveGreen,
            onClick = { onVacuumAction("start") },
            modifier = Modifier.weight(1f).focusRequester(initialFocus),
        )
        TvPillButton(
            icon = Icons.Rounded.Pause,
            label = "Pause",
            focusedContainerColor = TvPalette.LightOnAccent,
            onClick = { onVacuumAction("pause") },
            modifier = Modifier.weight(1f),
        )
        TvPillButton(
            icon = Icons.Rounded.Home,
            label = "Dock",
            focusedContainerColor = TvPalette.AccentCyan,
            onClick = { onVacuumAction("return_to_base") },
            modifier = Modifier.weight(1f),
        )
        TvPillButton(
            icon = Icons.Rounded.MyLocation,
            label = "Locate",
            onClick = { onVacuumAction("locate") },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BigCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvPalette.SurfacePill,
            contentColor = TvPalette.TextPrimary,
            focusedContainerColor = accent,
            focusedContentColor = Color(0xFF06131E),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, TvPalette.FocusBorder), shape = CircleShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
    ) {
        Box(
            modifier = Modifier.size(68.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}
