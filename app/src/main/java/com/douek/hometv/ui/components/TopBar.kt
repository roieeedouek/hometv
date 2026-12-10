@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.douek.hometv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.TabRowDefaults
import androidx.tv.material3.Text
import com.douek.hometv.R
import com.douek.hometv.data.ConnectionState
import com.douek.hometv.data.TabConfig
import com.douek.hometv.data.formatTemp
import com.douek.hometv.ui.theme.TvPalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun tabIconFor(key: String): ImageVector = when (key.lowercase()) {
    "living_room", "weekend" -> Icons.Rounded.Weekend
    "climate", "ac" -> Icons.Rounded.AcUnit
    "lights", "light" -> Icons.Rounded.Lightbulb
    "bedroom", "bed" -> Icons.Rounded.Bed
    "kitchen" -> Icons.Rounded.Kitchen
    "garden", "park" -> Icons.Rounded.Park
    "media", "tv" -> Icons.Rounded.Tv
    "star" -> Icons.Rounded.Star
    else -> Icons.Rounded.Home
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeTvTopBar(
    tabs: List<TabConfig>,
    selectedTabIndex: Int,
    connectionState: ConnectionState,
    outdoorTemp: Double?,
    onSelectTab: (Int) -> Unit,
    onOpenCustomize: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: Brand icon + wordmark + live dot
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_hometv_mark),
                contentDescription = "HomeTV",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Home",
                    color = TvPalette.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "TV",
                    color = TvPalette.AccentCyan,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            ConnectionDot(connectionState)
        }

        // Center: Pure dashboard tabs (no accidental Customize tab!)
        if (tabs.isNotEmpty()) {
            val safeIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex)
            TabRow(
                selectedTabIndex = safeIndex,
                modifier = Modifier.focusRestorer(),
                separator = { Spacer(Modifier.width(6.dp)) },
                indicator = { tabPositions, doesTabRowHaveFocus ->
                    TabRowDefaults.PillIndicator(
                        currentTabPosition = tabPositions[safeIndex.coerceIn(0, tabPositions.lastIndex)],
                        doesTabRowHaveFocus = doesTabRowHaveFocus,
                        activeColor = Color(0xFF0284C7),
                        inactiveColor = TvPalette.SurfacePill,
                    )
                },
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = safeIndex == index
                    Tab(
                        selected = selected,
                        onFocus = { onSelectTab(index) },
                        onClick = { onSelectTab(index) },
                        colors = TabDefaults.pillIndicatorTabColors(
                            contentColor = TvPalette.TextSecondary,
                            selectedContentColor = Color.White,
                            focusedContentColor = Color.White,
                            focusedSelectedContentColor = Color.White,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = tabIconFor(tab.icon),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tab.title,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Right: Outdoor temp + Clock + Explicit Customize button + Refresh button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (outdoorTemp != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(TvPalette.SurfacePill)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = TvPalette.LightOnAccent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${outdoorTemp.formatTemp()}°",
                        color = TvPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            TvClockText()

            TopBarIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Customize Dashboard",
                onClick = onOpenCustomize,
            )

            TopBarIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Refresh",
                onClick = onRefresh,
            )
        }
    }
}

@Composable
private fun TopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvPalette.SurfacePill,
            contentColor = TvPalette.TextSecondary,
            focusedContainerColor = TvPalette.AccentCyan,
            focusedContentColor = Color(0xFF06131E),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, TvPalette.FocusBorder), shape = CircleShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ConnectionDot(state: ConnectionState) {
    val (color, label) = when (state) {
        ConnectionState.Connected -> TvPalette.ActiveGreen to "Live"
        ConnectionState.Connecting -> TvPalette.LightOnAccent to "Syncing"
        ConnectionState.Disconnected -> TvPalette.TextMuted to "Offline"
        is ConnectionState.Error -> TvPalette.DangerRed to "Error"
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TvClockText() {
    var clockText by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatClock()
            delay(15_000)
        }
    }
    Text(
        text = clockText,
        color = TvPalette.TextPrimary,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

private fun formatClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
