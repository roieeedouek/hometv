package com.douek.hometv.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ConfigRepository(
    private val configFile: File,
    private val defaultUrl: String,
    private val defaultToken: String,
) {
    constructor(context: Context, defaultUrl: String, defaultToken: String) : this(
        configFile = File(context.filesDir, "dashboard_config.json"),
        defaultUrl = defaultUrl,
        defaultToken = defaultToken,
    )

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): DashboardConfig {
        if (configFile.exists()) {
            runCatching {
                val parsed = json.decodeFromString<DashboardConfig>(configFile.readText())
                val effectiveUrl = parsed.haUrl.ifBlank { defaultUrl }
                val effectiveToken = parsed.haToken.ifBlank { defaultToken }
                return parsed.copy(
                    haUrl = effectiveUrl.trimEnd('/'),
                    haToken = effectiveToken.trim(),
                )
            }
        }
        return emptyDefaults().also { save(it) }
    }

    @Synchronized
    fun save(config: DashboardConfig) {
        val parent = configFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(configFile.parentFile, "${configFile.name}.tmp")
        tmp.writeText(json.encodeToString(config))
        if (!tmp.renameTo(configFile)) {
            configFile.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun emptyDefaults(): DashboardConfig = DashboardConfig(
        haUrl = defaultUrl.trimEnd('/'),
        haToken = defaultToken.trim(),
        tabs = emptyList(),
        showUnavailable = false,
        ambientWeatherEntityId = null,
        ambientOutdoorTempEntityId = null,
        autoDiscovered = false,
    )

    companion object {
        private val NOISY_SWITCH_PATTERNS = listOf(
            "_beep",
            "_beeper",
            "_frost_protection",
            "_self_clean",
            "_child_lock",
            "_indicator_light",
            "_do_not_disturb",
            "_query_log",
            "_safe_search",
            "_safe_browsing",
            "_parental_control",
            "_filtering",
            "_auto_",
            "_anti_direct_blow",
            "_power_save",
            "_light_sensor",
            "_health",
            "_turbo",
            "_quiet",
            "_sleep",
            "_x_fan",
            "_8degc",
            "tasmota_",
        )

        private val LIVING_AREA_HINTS = listOf("living", "salon", "lounge", "family", "main")

        /**
         * Auto-discovers a clean, ready-to-use set of tabs from ANY Home Assistant instance's
         * live entities and areas.
         */
        fun autoDiscoverTabs(
            entities: Map<String, HaEntity>,
            areas: List<HaArea>,
        ): List<TabConfig> {
            val available = entities.values.filter { !it.isUnavailable }
            if (available.isEmpty()) return emptyList()

            val tabs = mutableListOf<TabConfig>()

            val climates = available
                .filter { it.domain == "climate" }
                .sortedWith(compareBy({ areaPriority(it.areaName) }, { it.friendlyName }))

            val lights = available
                .filter { it.domain == "light" }
                .sortedWith(compareBy({ areaPriority(it.areaName) }, { it.areaName ?: "zzz" }, { it.friendlyName }))

            val covers = available
                .filter { it.domain == "cover" }
                .sortedBy { it.friendlyName }

            val vacuums = available
                .filter { it.domain == "vacuum" }
                .sortedBy { it.friendlyName }

            val fans = available
                .filter { it.domain == "fan" }
                .sortedBy { it.friendlyName }

            // Avoid switches that duplicate a light with the same friendly name or diagnostic toggles
            val lightNames = lights.map { it.friendlyName.lowercase() }.toSet()
            val cleanSwitches = available
                .filter { it.domain == "switch" || it.domain == "input_boolean" }
                .filter { sw ->
                    val id = sw.entityId.lowercase()
                    NOISY_SWITCH_PATTERNS.none { it in id } &&
                        sw.friendlyName.lowercase() !in lightNames
                }
                .sortedWith(compareBy({ areaPriority(it.areaName) }, { it.friendlyName }))

            val scriptsAndScenes = available
                .filter { it.domain == "scene" || it.domain == "script" }
                .sortedBy { it.friendlyName }

            // 1. Primary Room tab (prefer Living Room / Salon area, otherwise busiest area or "Home")
            val primaryArea = areas.firstOrNull { area ->
                val lower = area.name.lowercase()
                LIVING_AREA_HINTS.any { it in lower }
            } ?: areas.maxByOrNull { area ->
                available.count { it.areaId == area.areaId && it.domain in setOf("light", "climate", "cover") }
            }

            if (primaryArea != null) {
                val roomClimates = climates.filter { it.areaId == primaryArea.areaId }
                val roomLights = lights.filter { it.areaId == primaryArea.areaId }
                val roomCovers = covers.filter { it.areaId == primaryArea.areaId }
                val roomFans = fans.filter { it.areaId == primaryArea.areaId }
                val roomSwitches = cleanSwitches.filter { it.areaId == primaryArea.areaId }.take(3)
                val roomIds = (roomClimates + roomLights + roomCovers + roomFans + roomSwitches + vacuums.take(1))
                    .map { it.entityId }
                    .distinct()
                    .take(12)

                if (roomIds.isNotEmpty()) {
                    tabs += TabConfig(
                        id = "area_${primaryArea.areaId}",
                        title = primaryArea.name,
                        icon = iconForAreaName(primaryArea.name),
                        entityIds = roomIds,
                    )
                }
            } else {
                // No areas configured in HA -> create a "Home" overview tab
                val overviewIds = (climates.take(2) + lights.take(6) + covers.take(2) + vacuums.take(1))
                    .map { it.entityId }
                    .distinct()
                if (overviewIds.isNotEmpty()) {
                    tabs += TabConfig(
                        id = "home_overview",
                        title = "Home",
                        icon = "living_room",
                        entityIds = overviewIds,
                    )
                }
            }

            // 2. Climate tab (if user has climate entities)
            if (climates.isNotEmpty()) {
                tabs += TabConfig(
                    id = "climate",
                    title = "Climate",
                    icon = "climate",
                    entityIds = climates.map { it.entityId },
                )
            }

            // 3. Lights tab (if user has lights)
            if (lights.isNotEmpty()) {
                tabs += TabConfig(
                    id = "lights",
                    title = "Lights",
                    icon = "lights",
                    entityIds = lights.map { it.entityId },
                )
            }

            // 4. House / Controls tab (covers, fans, vacuums, switches, scenes/scripts)
            val houseIds = (covers + vacuums + fans + cleanSwitches.take(8) + scriptsAndScenes.take(6))
                .map { it.entityId }
                .distinct()
                .take(16)

            if (houseIds.isNotEmpty()) {
                tabs += TabConfig(
                    id = "house",
                    title = "House",
                    icon = "home",
                    entityIds = houseIds,
                )
            }

            // Fallback: if HA only had media players or sensors
            if (tabs.isEmpty()) {
                val fallbackIds = available
                    .filter { it.domain in CONTROLLABLE_DOMAINS }
                    .take(12)
                    .map { it.entityId }
                tabs += TabConfig(
                    id = "home",
                    title = "Home",
                    icon = "home",
                    entityIds = fallbackIds,
                )
            }

            return tabs
        }

        fun detectAmbientWeatherId(entities: Map<String, HaEntity>): String? =
            entities.values
                .firstOrNull { it.domain == "weather" && !it.isUnavailable }
                ?.entityId

        fun detectOutdoorTempSensorId(entities: Map<String, HaEntity>): String? =
            entities.values
                .filter { it.domain == "sensor" && !it.isUnavailable && it.state.toDoubleOrNull() != null }
                .firstOrNull { e ->
                    val id = e.entityId.lowercase()
                    val name = e.friendlyName.lowercase()
                    val isTemp = (e.attributes.str("device_class") == "temperature") || "temp" in id
                    val isOutdoor = "outdoor" in id || "outside" in id || "outdoor" in name || "outside" in name
                    isTemp && isOutdoor
                }?.entityId

        private fun areaPriority(areaName: String?): Int {
            val lower = areaName?.lowercase() ?: return 50
            return if (LIVING_AREA_HINTS.any { it in lower }) 0 else 10
        }

        private fun iconForAreaName(name: String): String {
            val lower = name.lowercase()
            return when {
                LIVING_AREA_HINTS.any { it in lower } -> "living_room"
                "bed" in lower -> "bedroom"
                "kitchen" in lower -> "kitchen"
                "garden" in lower || "patio" in lower || "yard" in lower -> "garden"
                else -> "home"
            }
        }
    }
}
