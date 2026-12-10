@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.douek.hometv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.douek.hometv.data.DiscoveredHaInstance
import com.douek.hometv.ui.HomeTvViewModel
import com.douek.hometv.ui.components.EntityControlOverlay
import com.douek.hometv.ui.components.HomeTvTopBar
import com.douek.hometv.ui.components.QrCodeView
import com.douek.hometv.ui.components.TvPillButton
import com.douek.hometv.ui.screens.DashboardScreen
import com.douek.hometv.ui.screens.SettingsScreen
import com.douek.hometv.ui.screens.SettingsSection
import com.douek.hometv.ui.theme.HomeTvTheme
import com.douek.hometv.ui.theme.TvPalette
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: HomeTvViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                HomeTvTheme {
                    HomeTvApp(viewModel = viewModel)
                }
            }
        }
    }

    /**
     * TV-remote convenience: Channel Up / Down cycles cleanly through home tabs.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.activeDetailEntityId.value == null && !viewModel.isCustomizeOpen.value) {
            val totalTabs = viewModel.config.value.tabs.size
            if (totalTabs > 1) {
                when (keyCode) {
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        val next = (viewModel.selectedTabIndex.value + 1) % totalTabs
                        viewModel.selectTab(next)
                        return true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        val prev = (viewModel.selectedTabIndex.value - 1 + totalTabs) % totalTabs
                        viewModel.selectTab(prev)
                        return true
                    }
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

private val AppBackgroundBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF0D1522),
        TvPalette.Background,
    ),
)

@Composable
fun HomeTvApp(viewModel: HomeTvViewModel) {
    val config by viewModel.config.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val selectedTabIndex by viewModel.selectedTabIndex.collectAsState()
    val isCustomizeOpen by viewModel.isCustomizeOpen.collectAsState()
    val customizeTargetTabId by viewModel.customizeTargetTabId.collectAsState()
    val tabEntitiesMap by viewModel.tabEntitiesMap.collectAsState()
    val ambientOutdoorTemp by viewModel.ambientOutdoorTemp.collectAsState()
    val activeDetailEntityId by viewModel.activeDetailEntityId.collectAsState()
    val discoveredInstances by viewModel.discoveredInstances.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()

    var initialSettingsSection by remember { mutableStateOf(SettingsSection.ENTITIES) }

    // Compose only the active tab on frame 1 for fast cold start, then pre-warm the
    // remaining tabs offscreen 350ms later so tab switching is instant (~1 frame)!
    var warmAllTabs by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(350)
        warmAllTabs = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackgroundBrush),
    ) {
        when {
            isCustomizeOpen -> {
                val allEntities by viewModel.entities.collectAsState()
                val areas by viewModel.areas.collectAsState()
                SettingsScreen(
                    config = config,
                    entities = allEntities,
                    areas = areas,
                    discoveredInstances = discoveredInstances,
                    connectionState = connectionState,
                    initialTabId = customizeTargetTabId,
                    initialSection = initialSettingsSection,
                    localConfigUrl = viewModel.localConfigUrl,
                    onToggleEntityInTab = viewModel::toggleEntityInTab,
                    onAddTab = viewModel::addTab,
                    onDeleteTab = viewModel::deleteTab,
                    onMoveTab = viewModel::moveTab,
                    onSetShowUnavailable = viewModel::setShowUnavailable,
                    onUpdateConnection = viewModel::updateConnection,
                    onResetDefaults = viewModel::resetToDefaults,
                    onRefresh = viewModel::refresh,
                    onClose = {
                        initialSettingsSection = SettingsSection.ENTITIES
                        viewModel.closeCustomize()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            config.haToken.isBlank() -> {
                FirstRunSetupScreen(
                    localConfigUrl = viewModel.localConfigUrl,
                    discoveredInstances = discoveredInstances,
                    onOpenManualSetup = {
                        initialSettingsSection = SettingsSection.CONNECTION
                        viewModel.openCustomize()
                    },
                )
            }

            config.tabs.isEmpty() -> {
                DiscoveringScreen()
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    HomeTvTopBar(
                        tabs = config.tabs,
                        selectedTabIndex = selectedTabIndex,
                        connectionState = connectionState,
                        outdoorTemp = ambientOutdoorTemp,
                        onSelectTab = viewModel::selectTab,
                        onOpenCustomize = {
                            initialSettingsSection = SettingsSection.ENTITIES
                            viewModel.openCustomize()
                        },
                        onRefresh = viewModel::refresh,
                    )

                    val safeSelected = selectedTabIndex.coerceIn(0, (config.tabs.size - 1).coerceAtLeast(0))
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        config.tabs.forEachIndexed { index, tab ->
                            val isSelected = index == safeSelected
                            if (isSelected || warmAllTabs) {
                                key(tab.id) {
                                    DashboardScreen(
                                        tab = tab,
                                        entities = tabEntitiesMap[tab.id].orEmpty(),
                                        connectionState = connectionState,
                                        isTabActive = isSelected && activeDetailEntityId == null,
                                        onEntityClick = viewModel::onEntityPrimaryClick,
                                        onEntityLongClick = viewModel::onEntityLongClick,
                                        onToggleClimatePower = viewModel::toggleClimatePower,
                                        onStepClimateTemp = viewModel::stepClimateTemp,
                                        onOpenDetails = viewModel::openEntityDetail,
                                        onTurnOffAllLights = { viewModel.turnOffAllLightsInTab(tab) },
                                        onTurnOffAllClimates = { viewModel.turnOffAllClimatesInTab(tab) },
                                        onCustomizeTab = {
                                            initialSettingsSection = SettingsSection.ENTITIES
                                            viewModel.openCustomize(tab.id)
                                        },
                                        onRefresh = viewModel::refresh,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                layout(placeable.width, placeable.height) {
                                                    if (isSelected) {
                                                        placeable.place(0, 0)
                                                    }
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Entity Detail Control Modal (Climate / Cover / Light / Vacuum)
        if (activeDetailEntityId != null) {
            val allEntities by viewModel.entities.collectAsState()
            val detailEntity = activeDetailEntityId?.let { allEntities[it] }
            if (detailEntity != null) {
                EntityControlOverlay(
                    entity = detailEntity,
                    onDismiss = viewModel::closeEntityDetail,
                    onStepClimateTemp = { delta -> viewModel.stepClimateTemp(detailEntity, delta) },
                    onSetClimateMode = { mode -> viewModel.setClimateHvacMode(detailEntity.entityId, mode) },
                    onSetClimateFan = { fan -> viewModel.setClimateFanMode(detailEntity.entityId, fan) },
                    onToggleLight = { viewModel.toggleBinaryEntity(detailEntity) },
                    onSetLightBrightness = { pct -> viewModel.setLightBrightness(detailEntity.entityId, pct) },
                    onSetLightColorTemp = { k -> viewModel.setLightColorTemp(detailEntity.entityId, k) },
                    onCoverAction = { svc -> viewModel.coverAction(detailEntity.entityId, svc) },
                    onSetCoverPosition = { pos -> viewModel.setCoverPosition(detailEntity.entityId, pos) },
                    onVacuumAction = { svc -> viewModel.vacuumAction(detailEntity.entityId, svc) },
                )
            }
        }

        // Subtle floating TV toast confirmation
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 36.dp, bottom = 28.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEE18263A))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = toastMessage.orEmpty(),
                    color = TvPalette.AccentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun FirstRunSetupScreen(
    localConfigUrl: String?,
    discoveredInstances: List<DiscoveredHaInstance>,
    onOpenManualSetup: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(TvPalette.BackgroundElevated)
                .padding(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(36.dp),
        ) {
            if (localConfigUrl != null) {
                QrCodeView(content = localConfigUrl, size = 190.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_hometv_mark),
                        contentDescription = "HomeTV",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Text(
                        text = "Welcome to HomeTV",
                        color = TvPalette.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Text(
                    text = "Scan the QR code from your phone (or open the address below) to enter your Home Assistant URL and Long-Lived Access Token. Your rooms, lights, and ACs will be auto-discovered automatically.",
                    color = TvPalette.TextSecondary,
                    fontSize = 15.sp,
                )

                if (localConfigUrl != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(TvPalette.AccentCyanSoft)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = localConfigUrl,
                            color = TvPalette.AccentCyan,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (discoveredInstances.isNotEmpty()) {
                    Text(
                        text = "Detected on LAN: ${discoveredInstances.joinToString(", ") { it.url }}",
                        color = TvPalette.ActiveGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.height(4.dp))

                TvPillButton(
                    icon = Icons.Rounded.Settings,
                    label = "Enter URL & Token on TV",
                    containerColor = TvPalette.SurfacePill,
                    contentColor = TvPalette.TextPrimary,
                    onClick = onOpenManualSetup,
                )
            }
        }
    }
}

@Composable
private fun DiscoveringScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_hometv_mark),
                contentDescription = "HomeTV",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            Text(
                text = "Discovering your Home Assistant devices...",
                color = TvPalette.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Building your tabs automatically from your rooms, lights, and climate devices.",
                color = TvPalette.TextSecondary,
                fontSize = 15.sp,
            )
        }
    }
}
