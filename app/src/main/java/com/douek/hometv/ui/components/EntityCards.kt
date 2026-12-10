@file:OptIn(ExperimentalFoundationApi::class)

package com.douek.hometv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Blinds
import androidx.compose.material.icons.rounded.BlindsClosed
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.ToggleOff
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.formatHvacMode
import com.douek.hometv.data.formatTemp
import com.douek.hometv.ui.theme.TvPalette

private val HeroCardShape = RoundedCornerShape(22.dp)
private val HeroIconShape = RoundedCornerShape(14.dp)
private val ActionBtnShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(14.dp)
private val TileCardShape = RoundedCornerShape(20.dp)
private val StatusPillShape = RoundedCornerShape(10.dp)
private val ProgressBarShape = RoundedCornerShape(3.dp)

fun climateAccent(state: String): Pair<Color, Color> = when (state.lowercase()) {
    "cool" -> TvPalette.CoolBg to TvPalette.CoolAccent
    "heat" -> TvPalette.HeatBg to TvPalette.HeatAccent
    "dry" -> TvPalette.DryBg to TvPalette.DryAccent
    "fan_only" -> TvPalette.FanBg to TvPalette.FanAccent
    "auto", "heat_cool" -> TvPalette.ActiveGreenBg to TvPalette.ActiveGreen
    else -> TvPalette.SurfaceCard to TvPalette.TextSecondary
}

fun climateIcon(state: String): ImageVector = when (state.lowercase()) {
    "cool" -> Icons.Rounded.AcUnit
    "heat" -> Icons.Rounded.LocalFireDepartment
    "dry" -> Icons.Rounded.WaterDrop
    "fan_only" -> Icons.Rounded.Air
    "auto", "heat_cool" -> Icons.Rounded.AutoMode
    else -> Icons.Rounded.AcUnit
}

/**
 * Large, remote-friendly Climate Hero Card with direct inline Power, Temp -, Temp +,
 * and Full Controls buttons. Uses lightweight GPU-scaled focusables for 60fps TV performance.
 */
@Composable
fun HeroClimateCard(
    entity: HaEntity,
    onTogglePower: () -> Unit,
    onStepTemp: (Double) -> Unit,
    onOpenDetails: () -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val (bgColor, accent) = climateAccent(entity.state)
    val isActive = entity.isActive
    val brush = remember(bgColor, isActive) {
        Brush.horizontalGradient(
            colors = listOf(
                bgColor,
                if (isActive) bgColor.copy(alpha = 0.78f) else TvPalette.BackgroundElevated,
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(HeroCardShape)
            .background(brush)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Title, mode badge, target & room temp
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(HeroIconShape)
                            .background(accent.copy(alpha = if (isActive) 0.22f else 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = climateIcon(entity.state),
                            contentDescription = null,
                            tint = if (isActive) accent else TvPalette.TextSecondary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column {
                        Text(
                            text = entity.friendlyName,
                            color = TvPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = formatHvacMode(entity.state).uppercase(),
                                color = if (isActive) accent else TvPalette.TextMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            entity.fanMode?.let { fan ->
                                Text(
                                    text = "· Fan: ${fan.replace('_', ' ')}",
                                    color = TvPalette.TextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = entity.targetTemperature?.let { "${it.formatTemp()}°" } ?: "--°",
                        color = if (isActive) TvPalette.TextPrimary else TvPalette.TextSecondary,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    entity.currentTemperature?.let { curr ->
                        Column(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(
                                text = "Room",
                                color = TvPalette.TextMuted,
                                fontSize = 12.sp,
                            )
                            Text(
                                text = "${curr.formatTemp()}°C",
                                color = TvPalette.TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Right: Direct D-pad buttons (Power, -, +, Modes)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Decrease Temperature",
                        accent = accent,
                        interactive = interactive,
                        onClick = { onStepTemp(-entity.tempStep) },
                    )
                    TvActionButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Increase Temperature",
                        accent = accent,
                        interactive = interactive,
                        onClick = { onStepTemp(entity.tempStep) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillButton(
                        icon = Icons.Rounded.PowerSettingsNew,
                        label = if (isActive) "Off" else "On",
                        containerColor = if (isActive) accent.copy(alpha = 0.25f) else TvPalette.SurfacePill,
                        contentColor = if (isActive) accent else TvPalette.TextPrimary,
                        interactive = interactive,
                        onClick = onTogglePower,
                    )
                    TvPillButton(
                        icon = Icons.Rounded.Tune,
                        label = "Modes",
                        containerColor = TvPalette.SurfacePill,
                        contentColor = TvPalette.TextPrimary,
                        interactive = interactive,
                        onClick = onOpenDetails,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvActionButton(
    icon: ImageVector,
    contentDescription: String,
    accent: Color,
    interactive: Boolean = true,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val showFocused = focused && interactive
    val bg = if (showFocused) accent else TvPalette.SurfacePill
    val fg = if (showFocused) Color(0xFF06131E) else TvPalette.TextPrimary

    Box(
        modifier = Modifier
            .graphicsLayer {
                val s = if (showFocused) 1.07f else 1f
                scaleX = s
                scaleY = s
            }
            .size(width = 66.dp, height = 48.dp)
            .clip(ActionBtnShape)
            .background(bg)
            .then(
                if (showFocused) Modifier.border(2.5.dp, TvPalette.FocusBorder, ActionBtnShape)
                else Modifier,
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun TvPillButton(
    icon: ImageVector? = null,
    label: String,
    containerColor: Color = TvPalette.SurfacePill,
    contentColor: Color = TvPalette.TextPrimary,
    focusedContainerColor: Color = TvPalette.AccentCyan,
    focusedContentColor: Color = Color(0xFF06131E),
    interactive: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val showFocused = focused && interactive
    val bg = if (showFocused) focusedContainerColor else containerColor
    val fg = if (showFocused) focusedContentColor else contentColor

    Row(
        modifier = modifier
            .graphicsLayer {
                val s = if (showFocused) 1.05f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(PillShape)
            .background(bg)
            .then(
                if (showFocused) Modifier.border(2.5.dp, TvPalette.FocusBorder, PillShape)
                else Modifier,
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * Ultra-lean 10-foot tile for Lights, Switches, Covers, Vacuums, Scripts, Media, Sensors.
 * Zero per-card Transition/Animatable coroutine churn -> locked 60fps D-pad scrolling.
 */
@Composable
fun EntityTileCard(
    entity: HaEntity,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val showFocused = focused && interactive
    val isActive = entity.isActive
    val isUnavail = entity.isUnavailable

    val (containerBg, focusedBg, accent) = when {
        isUnavail -> Triple(TvPalette.BackgroundElevated, TvPalette.SurfaceCard, TvPalette.TextMuted)
        entity.domain == "light" && isActive ->
            Triple(TvPalette.LightOnBg, Color(0xFF3E3019), TvPalette.LightOnAccent)
        entity.domain == "climate" -> {
            val (cBg, cAcc) = climateAccent(entity.state)
            Triple(cBg, cBg.copy(alpha = 0.9f), cAcc)
        }
        entity.domain == "cover" && isActive ->
            Triple(TvPalette.ActiveGreenBg, Color(0xFF17382D), TvPalette.ActiveGreen)
        entity.domain == "switch" && isActive ->
            Triple(TvPalette.CoolBg, Color(0xFF16364F), TvPalette.AccentCyan)
        entity.domain == "vacuum" && isActive ->
            Triple(TvPalette.ActiveGreenBg, Color(0xFF17382D), TvPalette.ActiveGreen)
        else -> Triple(TvPalette.SurfaceCard, TvPalette.SurfaceCardFocused, TvPalette.TextSecondary)
    }

    val bg = if (showFocused) focusedBg else containerBg
    val borderWidth = if (showFocused) 3.dp else 1.dp
    val borderColor = when {
        showFocused -> if (isActive) accent else TvPalette.FocusBorder
        isActive && !isUnavail -> accent.copy(alpha = 0.45f)
        else -> TvPalette.Divider
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                val s = if (showFocused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .fillMaxWidth()
            .height(132.dp)
            .clip(TileCardShape)
            .background(bg)
            .border(borderWidth, borderColor, TileCardShape)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Row: Icon + Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive && !isUnavail) accent.copy(alpha = 0.22f)
                        else TvPalette.SurfacePill,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = iconForEntity(entity),
                    contentDescription = null,
                    tint = if (isActive && !isUnavail) accent else TvPalette.TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                modifier = Modifier
                    .clip(StatusPillShape)
                    .background(
                        if (isActive && !isUnavail) accent.copy(alpha = 0.22f)
                        else TvPalette.SurfacePill,
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = entity.displayState(),
                    color = if (isActive && !isUnavail) accent else TvPalette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // Bottom: Name + Area / Cover progress bar
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = entity.friendlyName,
                color = if (isUnavail) TvPalette.TextMuted else TvPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (entity.domain == "cover" && entity.currentPosition != null) {
                val pct = entity.currentPosition.coerceIn(0, 100) / 100f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(ProgressBarShape)
                        .background(TvPalette.SurfacePill),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(pct)
                            .clip(ProgressBarShape)
                            .background(TvPalette.ActiveGreen),
                    )
                }
            } else {
                val sub = entity.areaName
                    ?: entity.domain.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
                val hint = when {
                    entity.domain == "light" && entity.supportsBrightness -> "$sub · Hold for dim"
                    entity.domain in setOf("cover", "vacuum", "climate") -> "$sub · Press to control"
                    else -> sub
                }
                Text(
                    text = hint,
                    color = TvPalette.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun iconForEntity(entity: HaEntity): ImageVector = when (entity.domain) {
    "light" -> if (entity.isActive) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb
    "climate" -> climateIcon(entity.state)
    "cover" -> if (entity.isActive) Icons.Rounded.Blinds else Icons.Rounded.BlindsClosed
    "switch", "input_boolean" -> if (entity.isActive) Icons.Rounded.ToggleOn else Icons.Rounded.ToggleOff
    "fan" -> Icons.Rounded.Air
    "vacuum" -> Icons.Rounded.CleaningServices
    "script", "scene", "button" -> Icons.Rounded.PlayArrow
    "media_player" -> Icons.Rounded.Speaker
    else -> Icons.Rounded.Sensors
}
