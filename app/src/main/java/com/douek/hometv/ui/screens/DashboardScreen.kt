@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.douek.hometv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.douek.hometv.data.ConnectionState
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.TabConfig
import com.douek.hometv.ui.components.EntityTileCard
import com.douek.hometv.ui.components.HeroClimateCard
import com.douek.hometv.ui.components.TvPillButton
import com.douek.hometv.ui.theme.TvPalette

@Composable
fun DashboardScreen(
    tab: TabConfig,
    entities: List<HaEntity>,
    connectionState: ConnectionState,
    isTabActive: Boolean = true,
    onEntityClick: (HaEntity) -> Unit,
    onEntityLongClick: (HaEntity) -> Unit,
    onToggleClimatePower: (HaEntity) -> Unit,
    onStepClimateTemp: (HaEntity, Double) -> Unit,
    onOpenDetails: (String) -> Unit,
    onTurnOffAllLights: () -> Unit,
    onTurnOffAllClimates: () -> Unit,
    onCustomizeTab: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeLightsCount = remember(entities) { entities.count { it.domain == "light" && it.isActive } }
    val activeClimatesCount = remember(entities) { entities.count { it.domain == "climate" && it.isActive } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp),
    ) {
        if (connectionState is ConnectionState.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(TvPalette.DangerBg)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Home Assistant connection issue: ${connectionState.message}",
                    color = TvPalette.TextPrimary,
                    fontSize = 14.sp,
                )
                TvPillButton(
                    icon = Icons.Rounded.Refresh,
                    label = "Retry",
                    interactive = isTabActive,
                    onClick = onRefresh,
                )
            }
        }

        // Room/Tab status header & quick actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = tab.title,
                    color = TvPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                val summary = buildString {
                    append("${entities.size} controls")
                    if (activeLightsCount > 0) append(" · $activeLightsCount light${if (activeLightsCount > 1) "s" else ""} on")
                    if (activeClimatesCount > 0) append(" · $activeClimatesCount AC active")
                }
                Text(
                    text = summary,
                    color = TvPalette.TextSecondary,
                    fontSize = 13.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (activeLightsCount > 0) {
                    TvPillButton(
                        icon = Icons.Outlined.Lightbulb,
                        label = "Lights Off ($activeLightsCount)",
                        containerColor = TvPalette.LightOnBg,
                        contentColor = TvPalette.LightOnAccent,
                        focusedContainerColor = TvPalette.LightOnAccent,
                        interactive = isTabActive,
                        onClick = onTurnOffAllLights,
                    )
                }
                if (activeClimatesCount > 0) {
                    TvPillButton(
                        icon = Icons.Rounded.AcUnit,
                        label = "ACs Off ($activeClimatesCount)",
                        containerColor = TvPalette.CoolBg,
                        contentColor = TvPalette.CoolAccent,
                        focusedContainerColor = TvPalette.CoolAccent,
                        interactive = isTabActive,
                        onClick = onTurnOffAllClimates,
                    )
                }
                TvPillButton(
                    icon = Icons.Rounded.Edit,
                    label = "Edit Tab",
                    interactive = isTabActive,
                    onClick = onCustomizeTab,
                )
            }
        }

        if (entities.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(TvPalette.BackgroundElevated)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val msg = if (connectionState == ConnectionState.Connecting) {
                        "Connecting to Home Assistant..."
                    } else if (tab.entityIds.isEmpty()) {
                        "No devices added to \"${tab.title}\" yet"
                    } else {
                        "Configured devices in \"${tab.title}\" are currently unavailable"
                    }
                    Text(
                        text = msg,
                        color = TvPalette.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Pick lights, ACs, shutters, or switches to show on this screen.",
                        color = TvPalette.TextSecondary,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    TvPillButton(
                        icon = Icons.Rounded.Add,
                        label = "Choose Devices",
                        containerColor = TvPalette.AccentCyanSoft,
                        contentColor = TvPalette.AccentCyan,
                        interactive = isTabActive,
                        onClick = onCustomizeTab,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = entities,
                    key = { "${tab.id}:${it.entityId}" },
                    contentType = { if (it.domain == "climate") "climate_hero" else "entity_tile" },
                    span = { entity ->
                        GridItemSpan(if (entity.domain == "climate") 2 else 1)
                    },
                ) { entity ->
                    if (entity.domain == "climate") {
                        HeroClimateCard(
                            entity = entity,
                            onTogglePower = { onToggleClimatePower(entity) },
                            onStepTemp = { delta -> onStepClimateTemp(entity, delta) },
                            onOpenDetails = { onOpenDetails(entity.entityId) },
                            interactive = isTabActive,
                        )
                    } else {
                        EntityTileCard(
                            entity = entity,
                            onClick = { onEntityClick(entity) },
                            onLongClick = { onEntityLongClick(entity) },
                            interactive = isTabActive,
                        )
                    }
                }
            }
        }
    }
}
