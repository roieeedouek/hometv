package com.douek.hometv

import com.douek.hometv.data.ConfigRepository
import com.douek.hometv.data.HaArea
import com.douek.hometv.data.HaEntity
import com.douek.hometv.data.TabConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelsAndConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun entity(
        id: String,
        state: String = "off",
        name: String = id.substringAfter('.'),
        areaId: String? = null,
        areaName: String? = null,
        extraAttrs: Map<String, JsonPrimitive> = emptyMap(),
    ): HaEntity = HaEntity(
        entityId = id,
        state = state,
        attributes = JsonObject(mapOf("friendly_name" to JsonPrimitive(name)) + extraAttrs),
        areaId = areaId,
        areaName = areaName,
    )

    @Test
    fun freshInstallLoadsGenericDefaultsWithEmptyTabsForAutoDiscovery() {
        val file = File(tempFolder.root, "config.json")
        val repo = ConfigRepository(file, "http://homeassistant.local:8123/", "test-token")

        val cfg = repo.load()
        assertEquals("http://homeassistant.local:8123", cfg.haUrl)
        assertEquals("test-token", cfg.haToken)
        assertTrue(cfg.tabs.isEmpty())
        assertFalse(cfg.autoDiscovered)
        assertFalse(cfg.showUnavailable)
    }

    @Test
    fun autoDiscoverTabsBuildsLivingRoomClimateLightsAndHouseFromLiveEntities() {
        val areas = listOf(
            HaArea("living", "Living Room"),
            HaArea("bed", "Bedroom"),
        )
        val entities = listOf(
            entity("climate.living_ac", "cool", "Living Room AC", "living", "Living Room"),
            entity("climate.bedroom_ac", "off", "Bedroom AC", "bed", "Bedroom"),
            entity("light.ceiling", "on", "Ceiling Light", "living", "Living Room"),
            entity("light.bedside", "off", "Bedside Lamp", "bed", "Bedroom"),
            entity("cover.living_blinds", "open", "Living Blinds", "living", "Living Room"),
            entity("vacuum.robot", "docked", "Robot Vacuum"),
            entity("switch.living_ac_beep", "off", "Living AC Beep", "living", "Living Room"),
            entity("switch.coffee_maker", "off", "Coffee Maker"),
            entity("weather.home", "sunny", "Home Weather", extraAttrs = mapOf("temperature" to JsonPrimitive(21.5))),
            entity(
                "sensor.outdoor_temperature",
                "19.2",
                "Outdoor Temperature",
                extraAttrs = mapOf("device_class" to JsonPrimitive("temperature")),
            ),
        ).associateBy { it.entityId }

        val tabs = ConfigRepository.autoDiscoverTabs(entities, areas)
        assertEquals(listOf("Living Room", "Climate", "Lights", "House"), tabs.map { it.title })
        assertTrue("climate.living_ac" in tabs[0].entityIds)
        assertTrue("light.ceiling" in tabs[0].entityIds)
        assertTrue("cover.living_blinds" in tabs[0].entityIds)
        // Noisy diagnostic AC switch filtered out
        assertFalse("switch.living_ac_beep" in tabs[0].entityIds)
        assertFalse("switch.living_ac_beep" in tabs[3].entityIds)
        assertTrue("switch.coffee_maker" in tabs[3].entityIds)

        assertEquals("weather.home", ConfigRepository.detectAmbientWeatherId(entities))
        assertEquals("sensor.outdoor_temperature", ConfigRepository.detectOutdoorTempSensorId(entities))
    }

    @Test
    fun saveAndReloadPersistsCustomTabsAndEntities() {
        val file = File(tempFolder.root, "config.json")
        val repo = ConfigRepository(file, "https://example.org:8123", "tok")

        val original = repo.load()
        val updated = original.copy(
            showUnavailable = true,
            autoDiscovered = true,
            tabs = listOf(
                TabConfig(
                    id = "custom_bedroom",
                    title = "Bedroom",
                    icon = "bedroom",
                    entityIds = listOf("light.bedroom_light", "climate.bedroom_ac"),
                ),
            ),
        )
        repo.save(updated)

        val reloaded = repo.load()
        assertTrue(reloaded.showUnavailable)
        assertTrue(reloaded.autoDiscovered)
        assertEquals(1, reloaded.tabs.size)
        assertEquals("Bedroom", reloaded.tabs.first().title)
        assertEquals(
            listOf("light.bedroom_light", "climate.bedroom_ac"),
            reloaded.tabs.first().entityIds,
        )
    }
}
