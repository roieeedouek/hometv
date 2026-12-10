package com.douek.hometv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.douek.hometv.BuildConfig
import com.douek.hometv.data.ConfigRepository
import com.douek.hometv.data.ConnectionState
import com.douek.hometv.data.DashboardConfig
import com.douek.hometv.data.DiscoveredHaInstance
import com.douek.hometv.data.HaArea
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.HaNetworkDiscovery
import com.douek.hometv.data.HomeAssistantClient
import com.douek.hometv.data.LocalConfigServer
import com.douek.hometv.data.TabConfig
import com.douek.hometv.data.formatTemp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.math.roundToInt

class HomeTvViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ConfigRepository(
        context = application,
        defaultUrl = BuildConfig.HA_DEFAULT_URL,
        defaultToken = BuildConfig.HA_DEFAULT_TOKEN,
    )

    private val haClient = HomeAssistantClient(
        scope = viewModelScope,
        cacheFile = File(application.filesDir, "ha_state_cache.json"),
    )

    private val networkDiscovery = HaNetworkDiscovery(application)

    private val _config = MutableStateFlow(repository.load())
    val config: StateFlow<DashboardConfig> = _config.asStateFlow()

    val entities: StateFlow<Map<String, HaEntity>> = haClient.entities
    val areas: StateFlow<List<HaArea>> = haClient.areas
    val connectionState: StateFlow<ConnectionState> = haClient.connectionState
    val discoveredInstances: StateFlow<List<DiscoveredHaInstance>> = networkDiscovery.discovered

    private val _selectedTabIndex = MutableStateFlow(0)
    val selectedTabIndex: StateFlow<Int> = _selectedTabIndex.asStateFlow()

    private val _isCustomizeOpen = MutableStateFlow(false)
    val isCustomizeOpen: StateFlow<Boolean> = _isCustomizeOpen.asStateFlow()

    private val _customizeTargetTabId = MutableStateFlow<String?>(null)
    val customizeTargetTabId: StateFlow<String?> = _customizeTargetTabId.asStateFlow()

    private val _activeDetailEntityId = MutableStateFlow<String?>(null)
    val activeDetailEntityId: StateFlow<String?> = _activeDetailEntityId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    /**
     * Per-tab scoped entity lists with distinctUntilChanged so each kept-alive tab
     * only recomposes when one of its own entities changes.
     */
    val tabEntitiesMap: StateFlow<Map<String, List<HaEntity>>> = combine(
        _config,
        haClient.entities,
    ) { cfg, allEntities ->
        val map = LinkedHashMap<String, List<HaEntity>>(cfg.tabs.size)
        for (tab in cfg.tabs) {
            val resolved = tab.entityIds
                .mapNotNull { allEntities[it] }
                .filter { cfg.showUnavailable || !it.isUnavailable }
            map[tab.id] = resolved.filter { it.domain == "climate" } +
                resolved.filter { it.domain != "climate" }
        }
        map
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val ambientOutdoorTemp: StateFlow<Double?> = combine(_config, haClient.entities) { cfg, all ->
        val sensorId = cfg.ambientOutdoorTempEntityId ?: ConfigRepository.detectOutdoorTempSensorId(all)
        val weatherId = cfg.ambientWeatherEntityId ?: ConfigRepository.detectAmbientWeatherId(all)
        sensorId?.let { all[it]?.state?.toDoubleOrNull() }
            ?: weatherId?.let { all[it]?.weatherTemperature }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val lastActiveClimateMode = mutableMapOf<String, String>()

    private val configServer = LocalConfigServer(
        port = 8765,
        getConfig = { _config.value },
        getEntities = { entities.value },
        getAreas = { areas.value },
        onSaveConfig = { updated ->
            applyConfig(updated, reconnectIfNeeded = true)
            showToast("Configuration updated from web")
        },
    )

    val localConfigUrl: String?
        get() = configServer.getServerUrl()

    init {
        val cfg = _config.value
        if (cfg.haToken.isNotBlank()) {
            haClient.connect(cfg.haUrl, cfg.haToken)
            // Defer local HTTP config server slightly so frame 1 & WebSocket handshake get full priority
            viewModelScope.launch {
                delay(1500)
                configServer.start()
            }
        } else {
            // Fresh install: start web setup server & mDNS Home Assistant discovery immediately
            configServer.start()
            networkDiscovery.start()
        }

        // Auto-discover tabs & ambient sensors once Home Assistant entities/areas arrive on a fresh install
        viewModelScope.launch {
            combine(haClient.entities, haClient.areas) { ents, areaList -> ents to areaList }
                .collect { (ents, areaList) ->
                    if (ents.isEmpty()) return@collect
                    val cur = _config.value
                    if (cur.tabs.isEmpty()) {
                        // Brief wait if areas haven't arrived yet so Living Room / primary area is detected
                        if (areaList.isEmpty()) {
                            delay(800)
                        }
                        val latestEnts = haClient.entities.value
                        val latestAreas = haClient.areas.value
                        if (_config.value.tabs.isEmpty() && latestEnts.isNotEmpty()) {
                            val discoveredTabs = ConfigRepository.autoDiscoverTabs(latestEnts, latestAreas)
                            if (discoveredTabs.isNotEmpty()) {
                                applyConfig(
                                    _config.value.copy(
                                        tabs = discoveredTabs,
                                        ambientWeatherEntityId = ConfigRepository.detectAmbientWeatherId(latestEnts),
                                        ambientOutdoorTempEntityId = ConfigRepository.detectOutdoorTempSensorId(latestEnts),
                                        autoDiscovered = true,
                                    ),
                                    reconnectIfNeeded = false,
                                )
                            }
                        }
                    }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkDiscovery.stop()
        configServer.stop()
        haClient.disconnect()
    }

    fun selectTab(index: Int) {
        val maxIndex = (_config.value.tabs.size - 1).coerceAtLeast(0)
        _selectedTabIndex.value = index.coerceIn(0, maxIndex)
    }

    fun openCustomize(targetTabId: String? = null) {
        configServer.start()
        networkDiscovery.start()
        val currentTab = _config.value.tabs.getOrNull(_selectedTabIndex.value)
        _customizeTargetTabId.value = targetTabId ?: currentTab?.id
        _isCustomizeOpen.value = true
    }

    fun closeCustomize() {
        if (_config.value.haToken.isNotBlank()) {
            networkDiscovery.stop()
        }
        _isCustomizeOpen.value = false
    }

    fun openEntityDetail(entityId: String) {
        _activeDetailEntityId.value = entityId
    }

    fun closeEntityDetail() {
        _activeDetailEntityId.value = null
    }

    fun refresh() {
        haClient.refreshNow()
        showToast("Refreshing Home Assistant...")
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2400)
            _toastMessage.value = null
        }
    }

    // --- Entity Control Actions ---

    fun onEntityPrimaryClick(entity: HaEntity) {
        when (entity.domain) {
            "light", "switch", "fan", "input_boolean" -> toggleBinaryEntity(entity)
            "climate", "cover", "vacuum" -> openEntityDetail(entity.entityId)
            "script" -> callAction("script", "turn_on", entity.entityId, "Running ${entity.friendlyName}")
            "scene" -> callAction("scene", "turn_on", entity.entityId, "Activated ${entity.friendlyName}")
            "button" -> callAction("button", "press", entity.entityId, "Pressed ${entity.friendlyName}")
            "media_player" -> {
                val svc = if (entity.state == "off") "turn_on" else "media_play_pause"
                callAction("media_player", svc, entity.entityId, "${entity.friendlyName}: ${svc.replace('_', ' ')}")
            }
            else -> showToast("${entity.friendlyName}: ${entity.displayState()}")
        }
    }

    fun onEntityLongClick(entity: HaEntity) {
        when (entity.domain) {
            "light", "climate", "cover", "vacuum" -> openEntityDetail(entity.entityId)
            else -> onEntityPrimaryClick(entity)
        }
    }

    fun toggleBinaryEntity(entity: HaEntity) {
        val nextState = if (entity.state == "on") "off" else "on"
        haClient.applyOptimisticState(entity.entityId, nextState)
        viewModelScope.launch {
            val res = haClient.callService(
                domain = entity.domain,
                service = "toggle",
                serviceData = mapOf("entity_id" to JsonPrimitive(entity.entityId)),
            )
            if (res.isFailure) {
                showToast("Failed to toggle ${entity.friendlyName}")
                haClient.refreshNow()
            }
        }
    }

    fun toggleClimatePower(entity: HaEntity) {
        val targetMode = if (entity.state == "off") {
            lastActiveClimateMode[entity.entityId]
                ?: pickSmartDefaultHvacMode(entity)
        } else {
            lastActiveClimateMode[entity.entityId] = entity.state
            "off"
        }
        setClimateHvacMode(entity.entityId, targetMode)
    }

    private fun pickSmartDefaultHvacMode(entity: HaEntity): String {
        val modes = entity.hvacModes
        val outdoor = ambientOutdoorTemp.value
        val preferred = if (outdoor != null && outdoor < 18.0) "heat" else "cool"
        return when {
            preferred in modes -> preferred
            "cool" in modes -> "cool"
            "heat" in modes -> "heat"
            "auto" in modes -> "auto"
            "heat_cool" in modes -> "heat_cool"
            else -> modes.firstOrNull { it != "off" } ?: "auto"
        }
    }

    fun stepClimateTemp(entity: HaEntity, delta: Double) {
        val base = entity.targetTemperature ?: 22.0
        val next = (base + delta).coerceIn(entity.minTemp, entity.maxTemp)
        setClimateTemp(entity.entityId, next)
    }

    fun setClimateTemp(entityId: String, temperature: Double) {
        val entity = entities.value[entityId]
        val clamped = if (entity != null) {
            temperature.coerceIn(entity.minTemp, entity.maxTemp)
        } else {
            temperature
        }
        haClient.applyOptimisticState(
            entityId = entityId,
            newState = entity?.state ?: "cool",
            attrUpdates = mapOf("temperature" to JsonPrimitive(clamped)),
        )
        viewModelScope.launch {
            val res = haClient.callService(
                domain = "climate",
                service = "set_temperature",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "temperature" to JsonPrimitive(clamped),
                ),
            )
            if (res.isFailure) {
                showToast("Failed to set temperature")
            } else {
                showToast("${entity?.friendlyName ?: "AC"} → ${clamped.formatTemp()}°C")
            }
        }
    }

    fun setClimateHvacMode(entityId: String, mode: String) {
        if (mode != "off") {
            lastActiveClimateMode[entityId] = mode
        }
        haClient.applyOptimisticState(entityId, mode)
        viewModelScope.launch {
            val res = haClient.callService(
                domain = "climate",
                service = "set_hvac_mode",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "hvac_mode" to JsonPrimitive(mode),
                ),
            )
            if (res.isFailure) {
                showToast("Failed to set AC mode")
                haClient.refreshNow()
            }
        }
    }

    fun setClimateFanMode(entityId: String, fanMode: String) {
        val currentState = entities.value[entityId]?.state ?: "cool"
        haClient.applyOptimisticState(
            entityId = entityId,
            newState = currentState,
            attrUpdates = mapOf("fan_mode" to JsonPrimitive(fanMode)),
        )
        viewModelScope.launch {
            val res = haClient.callService(
                domain = "climate",
                service = "set_fan_mode",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "fan_mode" to JsonPrimitive(fanMode),
                ),
            )
            if (res.isFailure) {
                showToast("Failed to set fan mode")
            }
        }
    }

    fun setLightBrightness(entityId: String, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        if (clamped == 0) {
            haClient.applyOptimisticState(entityId, "off")
            callAction("light", "turn_off", entityId)
            return
        }
        val raw = ((clamped / 100.0) * 255.0).roundToInt().coerceIn(1, 255)
        haClient.applyOptimisticState(
            entityId = entityId,
            newState = "on",
            attrUpdates = mapOf("brightness" to JsonPrimitive(raw)),
        )
        viewModelScope.launch {
            haClient.callService(
                domain = "light",
                service = "turn_on",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "brightness" to JsonPrimitive(raw),
                ),
            )
        }
    }

    fun setLightColorTemp(entityId: String, kelvin: Int) {
        haClient.applyOptimisticState(
            entityId = entityId,
            newState = "on",
            attrUpdates = mapOf("color_temp_kelvin" to JsonPrimitive(kelvin)),
        )
        viewModelScope.launch {
            haClient.callService(
                domain = "light",
                service = "turn_on",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "color_temp_kelvin" to JsonPrimitive(kelvin),
                ),
            )
        }
    }

    fun coverAction(entityId: String, service: String) {
        val optimistic = when (service) {
            "open_cover" -> "opening"
            "close_cover" -> "closing"
            else -> entities.value[entityId]?.state ?: "open"
        }
        haClient.applyOptimisticState(entityId, optimistic)
        callAction("cover", service, entityId, service.replace('_', ' ').replaceFirstChar { it.uppercaseChar() })
    }

    fun setCoverPosition(entityId: String, position: Int) {
        val clamped = position.coerceIn(0, 100)
        haClient.applyOptimisticState(
            entityId = entityId,
            newState = if (clamped == 0) "closed" else "open",
            attrUpdates = mapOf("current_position" to JsonPrimitive(clamped)),
        )
        viewModelScope.launch {
            haClient.callService(
                domain = "cover",
                service = "set_cover_position",
                serviceData = mapOf(
                    "entity_id" to JsonPrimitive(entityId),
                    "position" to JsonPrimitive(clamped),
                ),
            )
            showToast("Shutter → $clamped%")
        }
    }

    fun vacuumAction(entityId: String, service: String) {
        callAction("vacuum", service, entityId, "Vacuum: ${service.replace('_', ' ')}")
    }

    fun turnOffAllLightsInTab(tab: TabConfig) {
        val activeLights = tab.entityIds
            .mapNotNull { entities.value[it] }
            .filter { it.domain == "light" && it.state == "on" }
        if (activeLights.isEmpty()) {
            showToast("All lights are already off")
            return
        }
        activeLights.forEach { light ->
            haClient.applyOptimisticState(light.entityId, "off")
            viewModelScope.launch {
                haClient.callService("light", "turn_off", mapOf("entity_id" to JsonPrimitive(light.entityId)))
            }
        }
        showToast("Turned off ${activeLights.size} light(s)")
    }

    fun turnOffAllClimatesInTab(tab: TabConfig) {
        val activeAcs = tab.entityIds
            .mapNotNull { entities.value[it] }
            .filter { it.domain == "climate" && it.isActive }
        if (activeAcs.isEmpty()) {
            showToast("All ACs are already off")
            return
        }
        activeAcs.forEach { ac ->
            setClimateHvacMode(ac.entityId, "off")
        }
        showToast("Turned off ${activeAcs.size} AC(s)")
    }

    private fun callAction(domain: String, service: String, entityId: String, toast: String? = null) {
        viewModelScope.launch {
            val res = haClient.callService(
                domain = domain,
                service = service,
                serviceData = mapOf("entity_id" to JsonPrimitive(entityId)),
            )
            if (res.isFailure) {
                showToast("Action failed: ${res.exceptionOrNull()?.message ?: "error"}")
            } else if (toast != null) {
                showToast(toast)
            }
        }
    }

    // --- Customization Actions ---

    fun toggleEntityInTab(tabId: String, entityId: String) {
        val cur = _config.value
        val updatedTabs = cur.tabs.map { tab ->
            if (tab.id != tabId) tab
            else {
                val next = if (entityId in tab.entityIds) {
                    tab.entityIds - entityId
                } else {
                    tab.entityIds + entityId
                }
                tab.copy(entityIds = next)
            }
        }
        applyConfig(cur.copy(tabs = updatedTabs), reconnectIfNeeded = false)
    }

    fun addTab(title: String, icon: String = "star") {
        val clean = title.trim().ifBlank { "Tab ${_config.value.tabs.size + 1}" }
        val newTab = TabConfig(
            id = "tab_${System.currentTimeMillis()}",
            title = clean,
            icon = icon,
            entityIds = emptyList(),
        )
        applyConfig(_config.value.copy(tabs = _config.value.tabs + newTab), reconnectIfNeeded = false)
        showToast("Added tab \"$clean\"")
    }

    fun deleteTab(tabId: String) {
        val cur = _config.value
        if (cur.tabs.size <= 1) {
            showToast("At least one tab is required")
            return
        }
        val updated = cur.tabs.filterNot { it.id == tabId }
        applyConfig(cur.copy(tabs = updated), reconnectIfNeeded = false)
        if (_selectedTabIndex.value >= updated.size) {
            _selectedTabIndex.value = (updated.size - 1).coerceAtLeast(0)
        }
        showToast("Tab deleted")
    }

    fun moveTab(tabId: String, delta: Int) {
        val cur = _config.value
        val list = cur.tabs.toMutableList()
        val idx = list.indexOfFirst { it.id == tabId }
        val target = idx + delta
        if (idx >= 0 && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            applyConfig(cur.copy(tabs = list), reconnectIfNeeded = false)
        }
    }

    fun setShowUnavailable(show: Boolean) {
        applyConfig(_config.value.copy(showUnavailable = show), reconnectIfNeeded = false)
    }

    fun updateConnection(url: String, token: String) {
        val cur = _config.value
        val cleanUrl = url.trim().trimEnd('/').ifBlank { cur.haUrl }
        val cleanToken = token.trim().ifBlank { cur.haToken }
        applyConfig(cur.copy(haUrl = cleanUrl, haToken = cleanToken), reconnectIfNeeded = true)
        showToast("Reconnecting to $cleanUrl...")
    }

    fun resetToDefaults() {
        val cur = _config.value
        val ents = entities.value
        val areaList = areas.value
        val discovered = if (ents.isNotEmpty()) {
            ConfigRepository.autoDiscoverTabs(ents, areaList)
        } else {
            emptyList()
        }
        applyConfig(
            cur.copy(
                tabs = discovered,
                ambientWeatherEntityId = ConfigRepository.detectAmbientWeatherId(ents),
                ambientOutdoorTempEntityId = ConfigRepository.detectOutdoorTempSensorId(ents),
                autoDiscovered = discovered.isNotEmpty(),
            ),
            reconnectIfNeeded = false,
        )
        _selectedTabIndex.value = 0
        showToast("Auto-discovered ${discovered.size} tabs from Home Assistant")
    }

    private fun applyConfig(updated: DashboardConfig, reconnectIfNeeded: Boolean) {
        val prev = _config.value
        _config.value = updated
        repository.save(updated)
        if (reconnectIfNeeded && (prev.haUrl != updated.haUrl || prev.haToken != updated.haToken)) {
            haClient.connect(updated.haUrl, updated.haToken)
        }
    }
}
