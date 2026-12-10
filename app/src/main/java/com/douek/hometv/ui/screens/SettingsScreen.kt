@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.douek.hometv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.douek.hometv.data.CONTROLLABLE_DOMAINS
import com.douek.hometv.data.ConnectionState
import com.douek.hometv.data.DashboardConfig
import com.douek.hometv.data.DiscoveredHaInstance
import com.douek.hometv.data.HaArea
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.TabConfig
import com.douek.hometv.ui.components.QrCodeView
import com.douek.hometv.ui.components.TvPillButton
import com.douek.hometv.ui.components.tabIconFor
import com.douek.hometv.ui.theme.TvPalette

enum class SettingsSection {
    ENTITIES,
    WEB_SETUP,
    CONNECTION,
}

private val PRESET_NEW_TABS = listOf(
    "Bedroom" to "bedroom",
    "Kitchen" to "kitchen",
    "Garden" to "garden",
    "Favorites" to "star",
    "Media" to "media",
)

private val DOMAIN_FILTERS = listOf(
    null to "All Types",
    "light" to "Lights",
    "climate" to "Climate",
    "cover" to "Covers",
    "switch" to "Switches",
    "vacuum" to "Vacuum",
    "script" to "Scripts",
    "media_player" to "Media",
    "sensor" to "Sensors",
)

@Composable
fun SettingsScreen(
    config: DashboardConfig,
    entities: Map<String, HaEntity>,
    areas: List<HaArea>,
    discoveredInstances: List<DiscoveredHaInstance>,
    connectionState: ConnectionState,
    initialTabId: String?,
    initialSection: SettingsSection = SettingsSection.ENTITIES,
    localConfigUrl: String?,
    onToggleEntityInTab: (tabId: String, entityId: String) -> Unit,
    onAddTab: (title: String, icon: String) -> Unit,
    onDeleteTab: (tabId: String) -> Unit,
    onMoveTab: (tabId: String, delta: Int) -> Unit,
    onSetShowUnavailable: (Boolean) -> Unit,
    onUpdateConnection: (url: String, token: String) -> Unit,
    onResetDefaults: () -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var selectedTabId by remember(initialTabId, config.tabs) {
        mutableStateOf(
            initialTabId?.takeIf { id -> config.tabs.any { it.id == id } }
                ?: config.tabs.firstOrNull()?.id
                ?: "",
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Section switcher bar with explicit Back button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvPillButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Back",
                    containerColor = TvPalette.SurfaceCard,
                    contentColor = TvPalette.TextPrimary,
                    onClick = onClose,
                )
                TvPillButton(
                    icon = Icons.Rounded.Tune,
                    label = "What's Shown",
                    containerColor = if (section == SettingsSection.ENTITIES) TvPalette.AccentCyanSoft else TvPalette.SurfacePill,
                    contentColor = if (section == SettingsSection.ENTITIES) TvPalette.AccentCyan else TvPalette.TextPrimary,
                    onClick = { section = SettingsSection.ENTITIES },
                )
                TvPillButton(
                    icon = Icons.Rounded.PhonelinkSetup,
                    label = "Phone / PC Setup",
                    containerColor = if (section == SettingsSection.WEB_SETUP) TvPalette.AccentCyanSoft else TvPalette.SurfacePill,
                    contentColor = if (section == SettingsSection.WEB_SETUP) TvPalette.AccentCyan else TvPalette.TextPrimary,
                    onClick = { section = SettingsSection.WEB_SETUP },
                )
                TvPillButton(
                    icon = Icons.Rounded.Settings,
                    label = "Connection",
                    containerColor = if (section == SettingsSection.CONNECTION) TvPalette.AccentCyanSoft else TvPalette.SurfacePill,
                    contentColor = if (section == SettingsSection.CONNECTION) TvPalette.AccentCyan else TvPalette.TextPrimary,
                    onClick = { section = SettingsSection.CONNECTION },
                )
            }

            TvPillButton(
                icon = if (config.showUnavailable) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                label = if (config.showUnavailable) "Unavailable: Shown" else "Unavailable: Hidden",
                onClick = { onSetShowUnavailable(!config.showUnavailable) },
            )
        }

        when (section) {
            SettingsSection.ENTITIES -> EntityPickerSection(
                tabs = config.tabs,
                selectedTabId = selectedTabId,
                onSelectTabId = { selectedTabId = it },
                entities = entities,
                areas = areas,
                onToggleEntity = onToggleEntityInTab,
                onAddTab = onAddTab,
                onDeleteTab = onDeleteTab,
                onMoveTab = onMoveTab,
            )

            SettingsSection.WEB_SETUP -> WebSetupSection(
                localConfigUrl = localConfigUrl,
            )

            SettingsSection.CONNECTION -> ConnectionSection(
                config = config,
                discoveredInstances = discoveredInstances,
                connectionState = connectionState,
                entityCount = entities.size,
                areaCount = areas.size,
                onUpdateConnection = onUpdateConnection,
                onResetDefaults = onResetDefaults,
                onRefresh = onRefresh,
            )
        }
    }
}

@Composable
private fun EntityPickerSection(
    tabs: List<TabConfig>,
    selectedTabId: String,
    onSelectTabId: (String) -> Unit,
    entities: Map<String, HaEntity>,
    areas: List<HaArea>,
    onToggleEntity: (tabId: String, entityId: String) -> Unit,
    onAddTab: (title: String, icon: String) -> Unit,
    onDeleteTab: (tabId: String) -> Unit,
    onMoveTab: (tabId: String, delta: Int) -> Unit,
) {
    val activeTab = tabs.firstOrNull { it.id == selectedTabId } ?: tabs.firstOrNull()
    var domainFilter by remember { mutableStateOf<String?>(null) }
    var areaFilter by remember { mutableStateOf<String?>(null) }
    var onlySelected by remember { mutableStateOf(false) }
    var showAddTabRow by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row 1: Which Tab to edit + Tab Actions
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(tabs, key = { it.id }) { tab ->
                val isCurrent = tab.id == activeTab?.id
                TvPillButton(
                    icon = tabIconFor(tab.icon),
                    label = "${tab.title} (${tab.entityIds.size})",
                    containerColor = if (isCurrent) TvPalette.AccentCyanSoft else TvPalette.SurfaceCard,
                    contentColor = if (isCurrent) TvPalette.AccentCyan else TvPalette.TextPrimary,
                    onClick = { onSelectTabId(tab.id) },
                )
            }
            item {
                TvPillButton(
                    icon = Icons.Rounded.Add,
                    label = "Add Tab",
                    containerColor = TvPalette.ActiveGreenBg,
                    contentColor = TvPalette.ActiveGreen,
                    focusedContainerColor = TvPalette.ActiveGreen,
                    onClick = { showAddTabRow = !showAddTabRow },
                )
            }
            if (activeTab != null) {
                val idx = tabs.indexOfFirst { it.id == activeTab.id }
                if (idx > 0) {
                    item {
                        TvPillButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "Move Left",
                            onClick = { onMoveTab(activeTab.id, -1) },
                        )
                    }
                }
                if (idx in 0 until tabs.lastIndex) {
                    item {
                        TvPillButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            label = "Move Right",
                            onClick = { onMoveTab(activeTab.id, 1) },
                        )
                    }
                }
                if (tabs.size > 1) {
                    item {
                        TvPillButton(
                            icon = Icons.Rounded.Delete,
                            label = "Delete Tab",
                            containerColor = TvPalette.DangerBg,
                            contentColor = TvPalette.DangerRed,
                            focusedContainerColor = TvPalette.DangerRed,
                            focusedContentColor = Color.White,
                            onClick = { onDeleteTab(activeTab.id) },
                        )
                    }
                }
            }
        }

        // Quick Add Tab Presets (remote-friendly: 1 click to add a room tab!)
        if (showAddTabRow) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    Text(
                        text = "Quick add:",
                        color = TvPalette.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(PRESET_NEW_TABS) { (name, icon) ->
                    TvPillButton(
                        icon = tabIconFor(icon),
                        label = "+ $name",
                        onClick = {
                            onAddTab(name, icon)
                            showAddTabRow = false
                        },
                    )
                }
            }
        }

        // Row 2: Domain & Area Filters (remote-friendly browsing without typing!)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                TvPillButton(
                    label = if (onlySelected) "Showing: Selected" else "Selected Only",
                    containerColor = if (onlySelected) TvPalette.LightOnBg else TvPalette.SurfacePill,
                    contentColor = if (onlySelected) TvPalette.LightOnAccent else TvPalette.TextSecondary,
                    focusedContainerColor = TvPalette.LightOnAccent,
                    onClick = { onlySelected = !onlySelected },
                )
            }
            items(DOMAIN_FILTERS) { (dom, label) ->
                val active = domainFilter == dom
                TvPillButton(
                    label = label,
                    containerColor = if (active) TvPalette.AccentCyanSoft else TvPalette.SurfacePill,
                    contentColor = if (active) TvPalette.AccentCyan else TvPalette.TextSecondary,
                    onClick = { domainFilter = dom },
                )
            }
            if (areas.isNotEmpty()) {
                item { Spacer(Modifier.width(8.dp)) }
                item {
                    val active = areaFilter == null
                    TvPillButton(
                        label = "All Rooms",
                        containerColor = if (active) TvPalette.ActiveGreenBg else TvPalette.SurfacePill,
                        contentColor = if (active) TvPalette.ActiveGreen else TvPalette.TextSecondary,
                        focusedContainerColor = TvPalette.ActiveGreen,
                        onClick = { areaFilter = null },
                    )
                }
                items(areas, key = { it.areaId }) { area ->
                    val active = areaFilter == area.name
                    TvPillButton(
                        label = area.name,
                        containerColor = if (active) TvPalette.ActiveGreenBg else TvPalette.SurfacePill,
                        contentColor = if (active) TvPalette.ActiveGreen else TvPalette.TextSecondary,
                        focusedContainerColor = TvPalette.ActiveGreen,
                        onClick = { areaFilter = if (active) null else area.name },
                    )
                }
            }
        }

        // Grid of toggleable entities
        val selectedSet = activeTab?.entityIds?.toSet().orEmpty()
        val filtered = remember(entities, domainFilter, areaFilter, onlySelected, selectedSet) {
            entities.values
                .filter { it.domain in CONTROLLABLE_DOMAINS }
                .filter {
                    if (domainFilter == null) it.domain != "sensor" || it.entityId in selectedSet
                    else it.domain == domainFilter
                }
                .filter { areaFilter == null || it.areaName == areaFilter }
                .filter { !onlySelected || it.entityId in selectedSet }
                .sortedWith(
                    compareByDescending<HaEntity> { it.entityId in selectedSet }
                        .thenBy { it.isUnavailable }
                        .thenBy { it.areaName ?: "zzz" }
                        .thenBy { it.friendlyName },
                )
        }

        if (activeTab != null) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { "${activeTab.id}:${it.entityId}" }) { entity ->
                    val isChecked = entity.entityId in selectedSet
                    EntityPickerTile(
                        entity = entity,
                        checked = isChecked,
                        onToggle = { onToggleEntity(activeTab.id, entity.entityId) },
                    )
                }
            }
        }
    }
}

private val PickerTileShape = RoundedCornerShape(16.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntityPickerTile(
    entity: HaEntity,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused && checked -> Color(0xFF183A57)
        focused -> TvPalette.SurfaceCardFocused
        checked -> Color(0xFF12283C)
        else -> TvPalette.SurfaceCard
    }
    val borderWidth = if (focused) 2.5.dp else 1.dp
    val borderColor = when {
        focused -> TvPalette.FocusBorder
        checked -> TvPalette.AccentCyan.copy(alpha = 0.6f)
        else -> TvPalette.Divider
    }

    Row(
        modifier = Modifier
            .graphicsLayer {
                val s = if (focused) 1.03f else 1f
                scaleX = s
                scaleY = s
            }
            .fillMaxWidth()
            .clip(PickerTileShape)
            .background(bg)
            .border(borderWidth, borderColor, PickerTileShape)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (checked) TvPalette.AccentCyan else TvPalette.TextMuted,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entity.friendlyName,
                color = TvPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(entity.areaName, entity.domain, entity.displayState()).joinToString(" · "),
                color = TvPalette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WebSetupSection(localConfigUrl: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(TvPalette.BackgroundElevated)
            .padding(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        if (localConfigUrl != null) {
            QrCodeView(content = localConfigUrl, size = 180.dp)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Configure from Phone or Computer",
                color = TvPalette.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Scan the QR code or open this address on any device connected to your home Wi-Fi to create custom tabs, search all Home Assistant entities, or update credentials.",
                color = TvPalette.TextSecondary,
                fontSize = 16.sp,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(TvPalette.AccentCyanSoft)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    text = localConfigUrl ?: "Connect TV to Wi-Fi / Ethernet to enable web setup",
                    color = TvPalette.AccentCyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "Changes saved from the web page appear immediately on your TV.",
                color = TvPalette.TextMuted,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun ConnectionSection(
    config: DashboardConfig,
    discoveredInstances: List<DiscoveredHaInstance>,
    connectionState: ConnectionState,
    entityCount: Int,
    areaCount: Int,
    onUpdateConnection: (url: String, token: String) -> Unit,
    onResetDefaults: () -> Unit,
    onRefresh: () -> Unit,
) {
    var urlInput by remember(config.haUrl) { mutableStateOf(config.haUrl) }
    var tokenInput by remember { mutableStateOf("") }
    var editingCreds by remember { mutableStateOf(config.haToken.isBlank()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(TvPalette.BackgroundElevated)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "Home Assistant Server",
            color = TvPalette.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Server URL", color = TvPalette.TextMuted, fontSize = 13.sp)
                Text(config.haUrl, color = TvPalette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Status", color = TvPalette.TextMuted, fontSize = 13.sp)
                val statusLabel = when (connectionState) {
                    ConnectionState.Connected -> "Connected · $entityCount entities · $areaCount areas"
                    ConnectionState.Connecting -> "Connecting..."
                    ConnectionState.Disconnected -> "Disconnected"
                    is ConnectionState.Error -> "Error: ${connectionState.message}"
                }
                Text(
                    text = statusLabel,
                    color = if (connectionState == ConnectionState.Connected) TvPalette.ActiveGreen else TvPalette.LightOnAccent,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (discoveredInstances.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Detected on Local Network", color = TvPalette.TextMuted, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(discoveredInstances, key = { it.url }) { inst ->
                        TvPillButton(
                            label = "${inst.name} (${inst.url})",
                            containerColor = TvPalette.ActiveGreenBg,
                            contentColor = TvPalette.ActiveGreen,
                            focusedContainerColor = TvPalette.ActiveGreen,
                            onClick = {
                                urlInput = inst.url
                                editingCreds = true
                            },
                        )
                    }
                }
            }
        }

        if (editingCreds) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TvPalette.TextPrimary,
                unfocusedTextColor = TvPalette.TextPrimary,
                focusedBorderColor = TvPalette.AccentCyan,
                unfocusedBorderColor = TvPalette.Divider,
            )
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Home Assistant URL", color = TvPalette.TextSecondary) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("New Long-Lived Access Token (leave blank to keep current)", color = TvPalette.TextSecondary) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvPillButton(
                    label = "Save & Reconnect",
                    containerColor = TvPalette.AccentCyanSoft,
                    contentColor = TvPalette.AccentCyan,
                    onClick = {
                        onUpdateConnection(urlInput, tokenInput)
                        tokenInput = ""
                        editingCreds = false
                    },
                )
                TvPillButton(
                    label = "Cancel",
                    onClick = { editingCreds = false },
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvPillButton(
                    icon = Icons.Rounded.Refresh,
                    label = "Reconnect Now",
                    containerColor = TvPalette.AccentCyanSoft,
                    contentColor = TvPalette.AccentCyan,
                    onClick = onRefresh,
                )
                TvPillButton(
                    icon = Icons.Rounded.Settings,
                    label = "Edit Server / Token",
                    onClick = { editingCreds = true },
                )
                TvPillButton(
                    icon = Icons.Rounded.RestartAlt,
                    label = "Auto-Discover Tabs",
                    containerColor = TvPalette.ActiveGreenBg,
                    contentColor = TvPalette.ActiveGreen,
                    focusedContainerColor = TvPalette.ActiveGreen,
                    onClick = onResetDefaults,
                )
            }
        }
    }
}
